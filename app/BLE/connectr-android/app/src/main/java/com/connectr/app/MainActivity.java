package com.connectr.app;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.ViewGroup;
import android.webkit.*;

import androidx.webkit.WebViewAssetLoader;

import com.connectr.app.bridge.MapPackStore;
import com.connectr.app.bridge.MeshBridge;
import com.connectr.app.service.MeshRuntime;
import com.connectr.app.service.MeshService;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Hosts Developer 2's React build (app/src/main/assets/www/, served from https://appassets.androidplatform.net/assets/www/).
 * Offline map packs are served from https://appassets.androidplatform.net/maps/<file>.pmtiles with Range support.
 */
public final class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final int REQ_PERMS = 10, REQ_BT = 11;

    private WebView web;
    private MeshRuntime runtime;
    private MeshBridge bridge;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        runtime = MeshRuntime.get(this);
        MapPackStore maps = new MapPackStore(this);

        web = new WebView(this);
        setContentView(web, new ViewGroup.LayoutParams(-1, -1));
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // IndexedDB / localStorage for Developer 2's alert DB
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(true);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .setDomain(HOST)
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!HOST.equals(u.getHost())) // total network isolation: nothing but our own origin
                    return new WebResourceResponse("text/plain", "utf-8", 403, "Blocked", null, new ByteArrayInputStream(new byte[0]));
                String p = u.getPath() == null ? "" : u.getPath();
                if (p.startsWith("/maps/")) return maps.serve(p.substring(6), r.getRequestHeaders().get("Range"));
                return loader.shouldInterceptRequest(u);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return !HOST.equals(r.getUrl().getHost());
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                cb.invoke(origin, checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED, false);
            }
        });

        bridge = new MeshBridge(this, web, runtime, maps);
        web.addJavascriptInterface(bridge, "ConnectrNative");
        web.loadUrl("https://" + HOST + "/assets/www/index.html");

        ensurePermissionsAndStart();
    }

    @Override protected void onStart() { super.onStart(); runtime.addSink(bridge); }
    @Override protected void onStop() { runtime.removeSink(bridge); super.onStop(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); }
    @Override protected void onPause() { web.onPause(); super.onPause(); }

    @Override public void onBackPressed() { moveTaskToBack(true); } // keep the mesh service alive, don't kill the UI state

    // ---- permissions / start ----
    private List<String> missingPermissions() {
        List<String> need = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            need.add(Manifest.permission.BLUETOOTH_SCAN);
            need.add(Manifest.permission.BLUETOOTH_ADVERTISE);
            need.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        need.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.POST_NOTIFICATIONS);
        List<String> missing = new ArrayList<>();
        for (String p : need) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        return missing;
    }

    public void ensurePermissionsAndStart() {
        List<String> missing = missingPermissions();
        if (!missing.isEmpty()) { requestPermissions(missing.toArray(new String[0]), REQ_PERMS); return; }
        BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null) { emitError("NO_BLUETOOTH", "This device has no Bluetooth"); return; }
        if (!ad.isEnabled()) { startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQ_BT); return; }
        MeshService.start(this);
    }

    public void stopMeshService() { MeshService.stop(this); }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_PERMS) return;
        List<String> still = missingPermissions();
        // notifications are optional, everything else is required
        still.remove(Manifest.permission.POST_NOTIFICATIONS);
        if (still.isEmpty()) ensurePermissionsAndStart();
        else emitError("PERMISSIONS_DENIED", still.toString());
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_BT) {
            if (res == RESULT_OK) ensurePermissionsAndStart(); else emitError("BT_OFF", "Bluetooth must be enabled");
        }
    }

    public void requestBatteryExemption() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm.isIgnoringBatteryOptimizations(getPackageName())) return;
        startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
    }

    private void emitError(String code, String msg) {
        try { runtime.emit("error", new JSONObject().put("code", code).put("message", msg).toString()); } catch (Exception ignored) { }
    }
}
