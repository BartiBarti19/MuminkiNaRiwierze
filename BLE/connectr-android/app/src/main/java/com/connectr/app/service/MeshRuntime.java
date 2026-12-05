package com.connectr.app.service;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;

import com.connectr.app.ble.BleTransport;
import com.connectr.app.bridge.AlertInbox;
import com.connectr.app.crypto.GroupKeyStore;
import com.connectr.app.crypto.HmacAuthenticator;
import com.connectr.app.mesh.Frame;
import com.connectr.app.mesh.MeshEngine;
import com.connectr.app.mesh.PowerMode;

import org.json.JSONException;
import org.json.JSONObject;

import java.security.SecureRandom;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Process-wide singleton shared by MeshService and the JS bridge (both live in the same process). */
public final class MeshRuntime {
    public interface EventSink { void onEvent(String type, String json); }

    private static volatile MeshRuntime instance;

    public static MeshRuntime get(Context c) {
        if (instance == null) synchronized (MeshRuntime.class) {
            if (instance == null) instance = new MeshRuntime(c.getApplicationContext());
        }
        return instance;
    }

    private final Context app;
    private final SharedPreferences prefs;
    public final GroupKeyStore keys;
    public final AlertInbox inbox;
    public final MeshEngine engine;
    private final List<EventSink> sinks = new CopyOnWriteArrayList<>();
    private volatile String powerPolicy;   // auto | performance | balanced | saver
    private volatile boolean meshRunning;

    private MeshRuntime(Context app) {
        this.app = app;
        prefs = app.getSharedPreferences("connectr_runtime", Context.MODE_PRIVATE);
        int sid = prefs.getInt("senderId", 0);
        if (sid == 0) { sid = new SecureRandom().nextInt() | 1; prefs.edit().putInt("senderId", sid).apply(); }
        powerPolicy = prefs.getString("powerPolicy", "auto");
        keys = new GroupKeyStore(app);
        inbox = new AlertInbox(app);
        engine = new MeshEngine(new BleTransport(app), new HmacAuthenticator(keys), sid, new MeshEngine.Listener() {
            @Override public void onAlert(Frame f) {
                JSONObject j = alertJson(f);
                inbox.add(j);
                emit("alert", j.toString());
            }
            @Override public void onPeersChanged(int peers) { emit("status", statusJson().toString()); }
            @Override public void onError(String code, String message) {
                try { emit("error", new JSONObject().put("code", code).put("message", message).toString()); }
                catch (JSONException ignored) { }
            }
        });
    }

    // ---- sinks / events ----
    public void addSink(EventSink s) { sinks.add(s); }
    public void removeSink(EventSink s) { sinks.remove(s); }
    public void emit(String type, String json) { for (EventSink s : sinks) s.onEvent(type, json); }

    // ---- lifecycle ----
    public synchronized void startMesh() {
        if (meshRunning && engine.isRunning()) return;
        engine.start(effectiveMode());
        meshRunning = true;
        emit("status", statusJson().toString());
    }

    public synchronized void stopMesh() {
        meshRunning = false;
        engine.stop();
        emit("status", statusJson().toString());
    }

    public boolean isMeshRequested() { return meshRunning; }

    // ---- power ----
    public String powerPolicy() { return powerPolicy; }

    public void setPowerPolicy(String policy) {
        if (!policy.equals("auto") && !policy.equals("performance") && !policy.equals("balanced") && !policy.equals("saver"))
            throw new IllegalArgumentException("policy must be auto|performance|balanced|saver");
        powerPolicy = policy;
        prefs.edit().putString("powerPolicy", policy).apply();
        refreshPower();
    }

    /** Called on policy change and on every battery change. */
    public void refreshPower() {
        engine.setPowerMode(effectiveMode());
        emit("status", statusJson().toString());
    }

    public PowerMode effectiveMode() {
        switch (powerPolicy) {
            case "performance": return PowerMode.PERFORMANCE;
            case "saver": return PowerMode.SAVER;
            case "balanced": return PowerMode.BALANCED;
            default: { // auto: save energy below 20% unless charging
                int[] b = battery();
                return (b[0] <= 20 && b[1] == 0) ? PowerMode.SAVER : PowerMode.BALANCED;
            }
        }
    }

    /** @return {percent, charging(0/1)} */
    public int[] battery() {
        Intent i = app.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return new int[]{100, 0};
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100), scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
        return new int[]{scale <= 0 ? 100 : level * 100 / scale, charging ? 1 : 0};
    }

    // ---- JSON ----
    public static JSONObject alertJson(Frame f) {
        try {
            return new JSONObject()
                    .put("id", f.idHex())
                    .put("senderId", String.format("%08x", f.senderId))
                    .put("timestamp", f.timestamp)              // unix seconds
                    .put("lat", f.lat()).put("lon", f.lon())
                    .put("category", f.category).put("severity", f.severity)
                    .put("radiusM", f.radiusM)
                    .put("ttl", f.ttl).put("keyId", f.keyId)
                    .put("receivedAt", System.currentTimeMillis());
        } catch (JSONException e) { throw new RuntimeException(e); }
    }

    public JSONObject statusJson() {
        try {
            BluetoothManager bm = (BluetoothManager) app.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
            int[] bat = battery();
            return new JSONObject()
                    .put("running", engine.isRunning())
                    .put("bluetoothEnabled", ad != null && ad.isEnabled())
                    .put("peers", engine.peerCount())
                    .put("powerPolicy", powerPolicy)
                    .put("powerMode", effectiveMode().name())
                    .put("hasKey", keys.activeKeyId() >= 0)
                    .put("activeKeyId", keys.activeKeyId())
                    .put("deviceId", String.format("%08x", engine.senderId()))
                    .put("battery", bat[0]).put("charging", bat[1] == 1)
                    .put("seen", engine.seenCount())
                    .put("stats", new JSONObject()
                            .put("rx", engine.rx.get()).put("tx", engine.tx.get()).put("relayed", engine.relayed.get())
                            .put("duplicates", engine.duplicates.get()).put("rejected", engine.rejected.get())
                            .put("malformed", engine.malformed.get()).put("stale", engine.stale.get()));
        } catch (JSONException e) { throw new RuntimeException(e); }
    }
}
