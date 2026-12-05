package com.connectr.app.bridge;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Native safety net: alerts received while the WebView is paused/destroyed (screen off, app swiped away,
 * service still alive) are kept here until the React layer confirms it stored them in its own DB (ackPending).
 */
public final class AlertInbox {
    private static final int MAX = 500;
    private final SharedPreferences prefs;
    private final LinkedHashMap<String, JSONObject> items = new LinkedHashMap<>();

    public AlertInbox(Context c) {
        prefs = c.getSharedPreferences("connectr_inbox", Context.MODE_PRIVATE);
        try {
            JSONArray a = new JSONArray(prefs.getString("pending", "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); items.put(o.getString("id"), o); }
        } catch (Exception ignored) { }
    }

    public synchronized void add(JSONObject alert) {
        try {
            items.put(alert.getString("id"), alert);
            while (items.size() > MAX) { String first = items.keySet().iterator().next(); items.remove(first); }
            persist();
        } catch (Exception ignored) { }
    }

    public synchronized JSONArray pending() {
        JSONArray a = new JSONArray();
        for (Map.Entry<String, JSONObject> e : items.entrySet()) a.put(e.getValue());
        return a;
    }

    public synchronized void ack(Set<String> ids) {
        for (String id : ids) items.remove(id);
        persist();
    }

    private void persist() { prefs.edit().putString("pending", pending().toString()).apply(); }
}
