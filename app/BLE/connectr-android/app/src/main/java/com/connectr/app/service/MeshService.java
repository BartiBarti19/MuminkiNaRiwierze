package com.connectr.app.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.connectr.app.MainActivity;

/** Foreground service that keeps the BLE mesh alive with the screen off. */
public final class MeshService extends Service {
    public static final String ACTION_STOP = "com.connectr.app.STOP_MESH";
    private static final String CHANNEL = "mesh";
    private static final int NOTIF_ID = 1001;

    private MeshRuntime runtime;
    private final MeshRuntime.EventSink sink = (type, json) -> { if (type.equals("status")) updateNotification(); };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_BATTERY_CHANGED.equals(a) && runtime.isMeshRequested()) {
                runtime.refreshPower();
            } else if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(a)) {
                int st = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1);
                if (st == BluetoothAdapter.STATE_OFF) { runtime.engine.stop(); runtime.emit("status", runtime.statusJson().toString()); }
                else if (st == BluetoothAdapter.STATE_ON && runtime.isMeshRequested()) { runtime.engine.start(runtime.effectiveMode()); }
            }
        }
    };

    public static void start(Context c) {
        ContextCompat.startForegroundService(c, new Intent(c, MeshService.class));
    }

    public static void stop(Context c) {
        c.startService(new Intent(c, MeshService.class).setAction(ACTION_STOP));
    }

    @Override public void onCreate() {
        super.onCreate();
        runtime = MeshRuntime.get(this);
        createChannel();
        IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        registerReceiver(receiver, f);
        runtime.addSink(sink);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            runtime.stopMesh();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        else startForeground(NOTIF_ID, n);
        runtime.startMesh();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        runtime.removeSink(sink);
        unregisterReceiver(receiver);
        runtime.stopMesh();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Mesh", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    private Notification buildNotification() {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, MeshService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle("Connectr mesh aktywny")
                .setContentText("Połączeni: " + runtime.engine.peerCount() + " · tryb: " + runtime.effectiveMode().name())
                .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
                .addAction(0, "Zatrzymaj", stop).build();
    }

    private void updateNotification() {
        getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotification());
    }
}
