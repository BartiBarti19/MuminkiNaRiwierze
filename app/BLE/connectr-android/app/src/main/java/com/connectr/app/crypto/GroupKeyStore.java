package com.connectr.app.crypto;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

/**
 * Stores group keys delivered by the backend (Developer 3).
 * TODO(security): wrap keys with an Android Keystore key once Developer 3 fixes the key format.
 */
public final class GroupKeyStore implements HmacAuthenticator.KeyProvider {
    private final SharedPreferences prefs;

    public GroupKeyStore(Context c) {
        prefs = c.getSharedPreferences("connectr_keys", Context.MODE_PRIVATE);
    }

    public synchronized void setKey(int keyId, byte[] key, boolean makeActive) {
        if (keyId < 0 || keyId > 255) throw new IllegalArgumentException("keyId 0..255");
        if (key == null || key.length < 16) throw new IllegalArgumentException("key must be >= 16 bytes");
        SharedPreferences.Editor e = prefs.edit().putString("k" + keyId, Base64.encodeToString(key, Base64.NO_WRAP));
        if (makeActive || prefs.getInt("active", -1) < 0) e.putInt("active", keyId);
        e.apply();
    }

    @Override public synchronized byte[] getKey(int keyId) {
        String s = prefs.getString("k" + keyId, null);
        return s == null ? null : Base64.decode(s, Base64.NO_WRAP);
    }

    @Override public synchronized int activeKeyId() { return prefs.getInt("active", -1); }

    public synchronized void clear() { prefs.edit().clear().apply(); }
}
