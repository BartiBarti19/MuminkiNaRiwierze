package com.connectr.app.bridge;

import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import com.connectr.app.MainActivity;
import com.connectr.app.mesh.Frame;
import com.connectr.app.service.MeshRuntime;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/**
 * Exposed to React as window.ConnectrNative. JavascriptInterface only allows primitives/Strings,
 * so every method takes and returns JSON strings. Use the wrapper in docs/connectr-mesh.js instead of calling this directly.
 * Native -> JS events are delivered through window.__connectrNativeEvent(type, payload).
 */
public final class MeshBridge implements MeshRuntime.EventSink {
    private final MainActivity activity;
    private final WebView web;
    private final MeshRuntime runtime;
    private final MapPackStore maps;

    public MeshBridge(MainActivity activity, WebView web, MeshRuntime runtime, MapPackStore maps) {
        this.activity = activity; this.web = web; this.runtime = runtime; this.maps = maps;
    }

    // ---------- native -> JS ----------
    @Override public void onEvent(String type, String json) {
        final String js = "window.__connectrNativeEvent&&window.__connectrNativeEvent(" + JSONObject.quote(type) + "," + json + ")";
        web.post(() -> web.evaluateJavascript(js, null));
    }

    // ---------- JS -> native ----------
    @JavascriptInterface public String getStatus() { return runtime.statusJson().toString(); }

    /** Asks for permissions if needed, then starts the foreground service. Result arrives as a "status" or "error" event. */
    @JavascriptInterface public void startMesh() { activity.runOnUiThread(activity::ensurePermissionsAndStart); }

    @JavascriptInterface public void stopMesh() { activity.runOnUiThread(activity::stopMeshService); }

    /** json: {lat, lon, category, severity, radiusM?, ttl?}  ->  {ok, id, timestamp, ttl} | {ok:false, error} */
    @JavascriptInterface public String sendAlert(String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (!runtime.engine.isRunning()) return err("MESH_NOT_RUNNING");
            Frame f = runtime.engine.sendAlert(o.getDouble("lat"), o.getDouble("lon"), o.getInt("category"),
                    o.getInt("severity"), o.optInt("radiusM", 0), o.optInt("ttl", 0));
            return new JSONObject().put("ok", true).put("id", f.idHex()).put("timestamp", f.timestamp)
                    .put("ttl", f.ttl).put("senderId", String.format("%08x", f.senderId)).toString();
        } catch (IllegalStateException e) { return err(String.valueOf(e.getMessage())); }
        catch (IllegalArgumentException e) { return err("BAD_ARGUMENT: " + e.getMessage()); }
        catch (Exception e) { return err("SEND_FAILED: " + e.getMessage()); }
    }

    /** "auto" | "performance" | "balanced" | "saver" */
    @JavascriptInterface public String setPowerMode(String policy) {
        try { runtime.setPowerPolicy(policy); return ok(); } catch (Exception e) { return err(e.getMessage()); }
    }

    /** Installs a group key delivered by the backend. keyBase64 = raw key bytes, >= 16 bytes. */
    @JavascriptInterface public String setGroupKey(int keyId, String keyBase64, boolean makeActive) {
        try {
            runtime.keys.setKey(keyId, android.util.Base64.decode(keyBase64, android.util.Base64.DEFAULT), makeActive);
            runtime.emit("status", runtime.statusJson().toString());
            return ok();
        } catch (Exception e) { return err(e.getMessage()); }
    }

    /** Alerts received natively but not yet acknowledged by React (e.g. while the WebView was paused). */
    @JavascriptInterface public String drainPending() { return runtime.inbox.pending().toString(); }

    @JavascriptInterface public void ackPending(String idsJson) {
        try {
            JSONArray a = new JSONArray(idsJson);
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < a.length(); i++) ids.add(a.getString(i));
            runtime.inbox.ack(ids);
        } catch (Exception ignored) { }
    }

    @JavascriptInterface public void requestBatteryExemption() { activity.runOnUiThread(activity::requestBatteryExemption); }

    @JavascriptInterface public String getConstants() {
        return "{\"categories\":{\"OTHER\":0,\"CROWD_CRUSH\":1,\"FIRE\":2,\"VIOLENCE\":3,\"MEDICAL\":4,\"BLOCKED_ROUTE\":5,"
                + "\"HAZARD\":6,\"SUSPICIOUS\":7,\"SAFE_POINT\":8,\"STATUS\":9},"
                + "\"severities\":{\"INFO\":0,\"CAUTION\":1,\"DANGER\":2,\"CRITICAL\":3},"
                + "\"defaultTtl\":" + com.connectr.app.mesh.MeshEngine.DEFAULT_TTL + ",\"maxAgeSeconds\":" + com.connectr.app.mesh.MeshEngine.MAX_AGE_S + "}";
    }

    // ---- offline map packs ----
    @JavascriptInterface public String listMapPacks() { return maps.listJson(); }
    @JavascriptInterface public String deleteMapPack(String name) { return maps.delete(name) ? ok() : err("NOT_FOUND"); }

    /** Async. Emits "mapProgress" {name,bytes,total} and "mapDone" {name,ok,error?}. */
    @JavascriptInterface public String downloadMapPack(String url, String name, String sha256) {
        if (!MapPackStore.validName(name)) return err("BAD_NAME");
        maps.download(url, name, sha256, this::onEvent);
        return ok();
    }

    private static String ok() { return "{\"ok\":true}"; }
    private static String err(String m) { return "{\"ok\":false,\"error\":" + JSONObject.quote(m) + "}"; }
}
