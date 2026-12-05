package com.connectr.app.ble;

import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.ParcelUuid;
import android.util.Log;

import com.connectr.app.mesh.PowerMode;
import com.connectr.app.mesh.Transport;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * BLE mesh link layer. Every phone is BOTH:
 *  - GATT server + advertiser (service BleConstants.SERVICE_UUID) - peers connect to us,
 *  - scanner + GATT client - we connect to peers we discover.
 * Each link is full duplex: the client WRITES frames to the characteristic, the server NOTIFIES frames back.
 * Link keys: "c:&lt;addr&gt;" (we are client) / "s:&lt;addr&gt;" (we are server). Duplicate links are harmless:
 * the engine deduplicates by msgId.
 * Everything runs on a single HandlerThread, so no locking is needed inside.
 */
@SuppressLint("MissingPermission")
public final class BleTransport implements Transport {
    private static final String TAG = "BleTransport";
    private static final int MAX_CLIENT_LINKS = 5;
    private static final int MAX_TOTAL_LINKS = 7;
    private static final int REQUESTED_MTU = 247;
    private static final long IO_TIMEOUT_MS = 3000;
    private static final long CONNECT_TIMEOUT_MS = 10_000;
    private static final long RECONNECT_COOLDOWN_MS = 5000;
    private static final byte[] ENABLE = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;

    private final Context ctx;
    private final Random rnd = new Random();
    private final Map<String, Link> links = new ConcurrentHashMap<>();
    private final Map<String, Long> cooldown = new HashMap<>();

    private volatile Callback cb;
    private volatile boolean running;
    private volatile PowerMode mode = PowerMode.BALANCED;

    private HandlerThread thread;
    private Handler h;
    private BluetoothAdapter adapter;
    private BluetoothManager manager;
    private BluetoothLeScanner scanner;
    private BluetoothLeAdvertiser advertiser;
    private BluetoothGattServer server;
    private BluetoothGattCharacteristic serverChar;
    private boolean scanning, advertising;

    public BleTransport(Context c) { this.ctx = c.getApplicationContext(); }

    // ================= Transport API =================
    @Override public void setCallback(Callback cb) { this.cb = cb; }
    @Override public boolean isRunning() { return running; }

    @Override public int peerCount() {
        int n = 0;
        for (Link l : links.values()) if (l.ready) n++;
        return n;
    }

    @Override public synchronized void start(PowerMode m) {
        if (running) return;
        manager = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null || !adapter.isEnabled()) { error("BT_OFF", "Bluetooth is off or unavailable"); return; }
        if (!adapter.isMultipleAdvertisementSupported()) { error("NO_ADVERTISING", "Device cannot advertise over BLE"); return; }
        mode = m;
        running = true;
        thread = new HandlerThread("ble-mesh");
        thread.start();
        h = new Handler(thread.getLooper());
        h.post(this::openServer);
    }

    @Override public synchronized void stop() {
        if (!running) return;
        running = false;
        final HandlerThread t = thread;
        h.post(() -> { teardown(); t.quitSafely(); });
    }

    @Override public void setPowerMode(PowerMode m) {
        if (m == mode) return;
        mode = m;
        if (running) h.post(() -> { stopScan(); stopAdvertising(); h.postDelayed(() -> { startAdvertising(); startScan(); }, 1000); });
    }

    @Override public void broadcast(byte[] data, Set<String> except) {
        if (!running) return;
        h.post(() -> {
            for (Link l : links.values()) if (l.ready && (except == null || !except.contains(l.key))) l.enqueue(data);
        });
    }

    @Override public void send(String peerId, byte[] data) {
        if (!running) return;
        h.post(() -> { Link l = links.get(peerId); if (l != null && l.ready) l.enqueue(data); });
    }

    // ================= GATT server + advertising =================
    private void openServer() {
        server = manager.openGattServer(ctx, serverCb);
        if (server == null) { error("GATT_SERVER", "openGattServer failed"); return; }
        BluetoothGattService svc = new BluetoothGattService(BleConstants.SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY);
        serverChar = new BluetoothGattCharacteristic(BleConstants.FRAME_CHAR_UUID,
                BluetoothGattCharacteristic.PROPERTY_WRITE | BluetoothGattCharacteristic.PROPERTY_NOTIFY,
                BluetoothGattCharacteristic.PERMISSION_WRITE);
        serverChar.addDescriptor(new BluetoothGattDescriptor(BleConstants.CCCD_UUID,
                BluetoothGattDescriptor.PERMISSION_READ | BluetoothGattDescriptor.PERMISSION_WRITE));
        svc.addCharacteristic(serverChar);
        server.addService(svc);
    }

    private final BluetoothGattServerCallback serverCb = new BluetoothGattServerCallback() {
        @Override public void onServiceAdded(int status, BluetoothGattService service) {
            h.post(() -> {
                if (!running) return;
                if (status != BluetoothGatt.GATT_SUCCESS) { error("GATT_SERVICE", "addService status " + status); return; }
                startAdvertising();
                startScan();
            });
        }

        @Override public void onConnectionStateChange(BluetoothDevice device, int status, int newState) {
            h.post(() -> {
                String key = "s:" + device.getAddress();
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    if (links.size() >= MAX_TOTAL_LINKS) { server.cancelConnection(device); return; }
                    links.put(key, new Link(key, device, false));
                } else {
                    dropLink(key);
                }
            });
        }

        @Override public void onMtuChanged(BluetoothDevice device, int mtu) {
            h.post(() -> { Link l = links.get("s:" + device.getAddress()); if (l != null) l.mtu = mtu; });
        }

        @Override public void onCharacteristicWriteRequest(BluetoothDevice device, int requestId, BluetoothGattCharacteristic ch,
                                                           boolean preparedWrite, boolean responseNeeded, int offset, byte[] value) {
            if (responseNeeded) server.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value);
            if (value == null || preparedWrite) return;
            final byte[] copy = value.clone();
            h.post(() -> { Callback c = cb; if (c != null) c.onFrame(copy, "s:" + device.getAddress()); });
        }

        @Override public void onDescriptorWriteRequest(BluetoothDevice device, int requestId, BluetoothGattDescriptor d,
                                                       boolean preparedWrite, boolean responseNeeded, int offset, byte[] value) {
            if (responseNeeded) server.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value);
            if (!BleConstants.CCCD_UUID.equals(d.getUuid())) return;
            final boolean enable = Arrays.equals(value, ENABLE);
            h.post(() -> {
                Link l = links.get("s:" + device.getAddress());
                if (l == null) return;
                if (enable && !l.ready) { l.ready = true; Callback c = cb; if (c != null) c.onPeerReady(l.key); }
                else if (!enable && l.ready) { l.ready = false; Callback c = cb; if (c != null) c.onPeerLost(l.key); }
            });
        }

        @Override public void onNotificationSent(BluetoothDevice device, int status) {
            h.post(() -> { Link l = links.get("s:" + device.getAddress()); if (l != null) l.done(); });
        }
    };

    private final AdvertiseCallback advCb = new AdvertiseCallback() {
        @Override public void onStartSuccess(AdvertiseSettings s) { advertising = true; }
        @Override public void onStartFailure(int code) {
            advertising = false;
            error("ADVERTISE_FAILED", "code " + code);
            if (running && code != ADVERTISE_FAILED_FEATURE_UNSUPPORTED) h.postDelayed(BleTransport.this::startAdvertising, 5000);
        }
    };

    private void startAdvertising() {
        if (!running || advertising) return;
        advertiser = adapter.getBluetoothLeAdvertiser();
        if (advertiser == null) { error("NO_ADVERTISER", "BLE advertiser unavailable"); return; }
        int advMode, tx;
        switch (mode) {
            case PERFORMANCE: advMode = AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY; tx = AdvertiseSettings.ADVERTISE_TX_POWER_HIGH; break;
            case SAVER: advMode = AdvertiseSettings.ADVERTISE_MODE_LOW_POWER; tx = AdvertiseSettings.ADVERTISE_TX_POWER_LOW; break;
            default: advMode = AdvertiseSettings.ADVERTISE_MODE_BALANCED; tx = AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM;
        }
        AdvertiseSettings s = new AdvertiseSettings.Builder().setAdvertiseMode(advMode).setTxPowerLevel(tx)
                .setConnectable(true).setTimeout(0).build();
        AdvertiseData d = new AdvertiseData.Builder().setIncludeDeviceName(false).setIncludeTxPowerLevel(false)
                .addServiceUuid(new ParcelUuid(BleConstants.SERVICE_UUID)).build();
        advertiser.startAdvertising(s, d, advCb);
    }

    private void stopAdvertising() {
        if (advertiser != null && advertising) advertiser.stopAdvertising(advCb);
        advertising = false;
    }

    // ================= Scanning + GATT client =================
    private final ScanCallback scanCb = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult r) { final BluetoothDevice d = r.getDevice(); h.post(() -> maybeConnect(d)); }
        @Override public void onScanFailed(int code) {
            scanning = false;
            error("SCAN_FAILED", "code " + code);
            if (running) h.postDelayed(BleTransport.this::startScan, 6000);
        }
    };

    private void startScan() {
        if (!running || scanning) return;
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) { error("NO_SCANNER", "BLE scanner unavailable"); return; }
        int sm;
        switch (mode) {
            case PERFORMANCE: sm = ScanSettings.SCAN_MODE_LOW_LATENCY; break;
            case SAVER: sm = ScanSettings.SCAN_MODE_LOW_POWER; break;
            default: sm = ScanSettings.SCAN_MODE_BALANCED;
        }
        // A service-UUID filter is mandatory for scanning to keep working with the screen off.
        List<ScanFilter> filters = Collections.singletonList(
                new ScanFilter.Builder().setServiceUuid(new ParcelUuid(BleConstants.SERVICE_UUID)).build());
        scanner.startScan(filters, new ScanSettings.Builder().setScanMode(sm).build(), scanCb);
        scanning = true;
    }

    private void stopScan() {
        if (scanner != null && scanning) scanner.stopScan(scanCb);
        scanning = false;
    }

    private boolean canConnect(String addr) {
        if (!running || links.containsKey("c:" + addr) || links.containsKey("s:" + addr)) return false;
        if (links.size() >= MAX_TOTAL_LINKS) return false;
        int clients = 0;
        for (Link l : links.values()) if (l.client) clients++;
        if (clients >= MAX_CLIENT_LINKS) return false;
        Long until = cooldown.get(addr);
        return until == null || System.currentTimeMillis() >= until;
    }

    private void maybeConnect(BluetoothDevice d) {
        if (!canConnect(d.getAddress())) return;
        // random delay so two phones that see each other don't both connect at the same instant
        h.postDelayed(() -> doConnect(d), rnd.nextInt(700));
    }

    private void doConnect(BluetoothDevice d) {
        final String key = "c:" + d.getAddress();
        if (!canConnect(d.getAddress())) return;
        Link l = new Link(key, d, true);
        links.put(key, l);
        l.gatt = d.connectGatt(ctx, false, gattCb, BluetoothDevice.TRANSPORT_LE);
        if (l.gatt == null) { dropLink(key); return; }
        h.postDelayed(() -> { Link x = links.get(key); if (x != null && !x.ready) dropLink(key); }, CONNECT_TIMEOUT_MS);
    }

    private final BluetoothGattCallback gattCb = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
            h.post(() -> {
                String key = "c:" + gatt.getDevice().getAddress();
                Link l = links.get(key);
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS && l != null) {
                    if (!gatt.requestMtu(REQUESTED_MTU)) gatt.discoverServices();
                } else if (l != null) {
                    dropLink(key);
                } else {
                    gatt.close();
                }
            });
        }

        @Override public void onMtuChanged(BluetoothGatt gatt, int mtu, int status) {
            h.post(() -> {
                Link l = links.get("c:" + gatt.getDevice().getAddress());
                if (l == null) return;
                l.mtu = status == BluetoothGatt.GATT_SUCCESS ? mtu : 23;
                gatt.discoverServices();
            });
        }

        @Override public void onServicesDiscovered(BluetoothGatt gatt, int status) {
            h.post(() -> {
                String key = "c:" + gatt.getDevice().getAddress();
                Link l = links.get(key);
                if (l == null) return;
                BluetoothGattService svc = gatt.getService(BleConstants.SERVICE_UUID);
                BluetoothGattCharacteristic ch = svc == null ? null : svc.getCharacteristic(BleConstants.FRAME_CHAR_UUID);
                BluetoothGattDescriptor d = ch == null ? null : ch.getDescriptor(BleConstants.CCCD_UUID);
                if (status != BluetoothGatt.GATT_SUCCESS || d == null) { dropLink(key); return; }
                l.ch = ch;
                gatt.setCharacteristicNotification(ch, true);
                boolean ok;
                if (Build.VERSION.SDK_INT >= 33) ok = gatt.writeDescriptor(d, ENABLE) == BluetoothStatusCodes.SUCCESS;
                else { d.setValue(ENABLE); ok = gatt.writeDescriptor(d); }
                if (!ok) dropLink(key);
            });
        }

        @Override public void onDescriptorWrite(BluetoothGatt gatt, BluetoothGattDescriptor d, int status) {
            h.post(() -> {
                String key = "c:" + gatt.getDevice().getAddress();
                Link l = links.get(key);
                if (l == null) return;
                if (status != BluetoothGatt.GATT_SUCCESS) { dropLink(key); return; }
                l.ready = true;
                Callback c = cb; if (c != null) c.onPeerReady(key);
            });
        }

        @Override public void onCharacteristicWrite(BluetoothGatt gatt, BluetoothGattCharacteristic ch, int status) {
            h.post(() -> { Link l = links.get("c:" + gatt.getDevice().getAddress()); if (l != null) l.done(); });
        }

        // API < 33
        @Override @SuppressWarnings("deprecation")
        public void onCharacteristicChanged(BluetoothGatt gatt, BluetoothGattCharacteristic ch) {
            deliver(gatt, ch.getValue());
        }

        // API >= 33
        @Override public void onCharacteristicChanged(BluetoothGatt gatt, BluetoothGattCharacteristic ch, byte[] value) {
            deliver(gatt, value);
        }

        private void deliver(BluetoothGatt gatt, byte[] value) {
            if (value == null) return;
            final byte[] copy = value.clone();
            final String key = "c:" + gatt.getDevice().getAddress();
            h.post(() -> { Callback c = cb; if (c != null) c.onFrame(copy, key); });
        }
    };

    // ================= Link =================
    private final class Link {
        final String key; final BluetoothDevice device; final boolean client;
        BluetoothGatt gatt; BluetoothGattCharacteristic ch;
        int mtu = 23; volatile boolean ready; boolean busy; Runnable timeout;
        final ArrayDeque<byte[]> queue = new ArrayDeque<>();

        Link(String key, BluetoothDevice device, boolean client) { this.key = key; this.device = device; this.client = client; }

        void enqueue(byte[] data) {
            if (data.length > mtu - 3) { error("FRAME_TOO_BIG", "frame " + data.length + "B > MTU " + mtu + " on " + key); return; }
            if (queue.size() >= 64) queue.poll();
            queue.add(data);
            pump();
        }

        void pump() {
            if (!ready || busy) return;
            byte[] d = queue.poll();
            if (d == null) return;
            busy = true;
            boolean ok = client ? write(d) : notifyPeer(d);
            if (!ok) { busy = false; h.post(this::pump); return; }
            timeout = () -> { busy = false; pump(); };
            h.postDelayed(timeout, IO_TIMEOUT_MS);
        }

        void done() {
            busy = false;
            if (timeout != null) h.removeCallbacks(timeout);
            pump();
        }

        private boolean write(byte[] d) {
            if (gatt == null || ch == null) return false;
            if (Build.VERSION.SDK_INT >= 33)
                return gatt.writeCharacteristic(ch, d, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS;
            ch.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
            ch.setValue(d);
            return gatt.writeCharacteristic(ch);
        }

        private boolean notifyPeer(byte[] d) {
            if (server == null || serverChar == null) return false;
            if (Build.VERSION.SDK_INT >= 33)
                return server.notifyCharacteristicChanged(device, serverChar, false, d) == BluetoothStatusCodes.SUCCESS;
            serverChar.setValue(d);
            return server.notifyCharacteristicChanged(device, serverChar, false);
        }
    }

    private void dropLink(String key) {
        Link l = links.remove(key);
        if (l == null) return;
        if (l.timeout != null) h.removeCallbacks(l.timeout);
        boolean wasReady = l.ready;
        l.ready = false;
        if (l.client) {
            cooldown.put(l.device.getAddress(), System.currentTimeMillis() + RECONNECT_COOLDOWN_MS);
            if (l.gatt != null) { l.gatt.disconnect(); l.gatt.close(); }
        } else if (server != null) {
            server.cancelConnection(l.device);
        }
        if (wasReady) { Callback c = cb; if (c != null) c.onPeerLost(key); }
    }

    private void teardown() {
        stopScan();
        stopAdvertising();
        for (String k : new ArrayList<>(links.keySet())) dropLink(k);
        if (server != null) { server.close(); server = null; }
        h.removeCallbacksAndMessages(null);
    }

    private void error(String code, String msg) {
        Log.w(TAG, code + ": " + msg);
        Callback c = cb; if (c != null) c.onError(code, msg);
    }
}
