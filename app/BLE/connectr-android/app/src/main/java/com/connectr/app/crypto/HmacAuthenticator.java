package com.connectr.app.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Default authenticator: HMAC-SHA256 truncated to 16 bytes, shared group key per keyId. */
public final class HmacAuthenticator implements FrameAuthenticator {
    public interface KeyProvider {
        byte[] getKey(int keyId);
        int activeKeyId();
    }

    public static final int TAG_LEN = 16;
    private static final byte[] DOMAIN = "CONNECTR-FRAME-V1".getBytes(StandardCharsets.US_ASCII);
    private final KeyProvider keys;

    public HmacAuthenticator(KeyProvider keys) { this.keys = keys; }

    @Override public int activeKeyId() { return keys.activeKeyId(); }

    @Override public byte[] sign(int keyId, byte[] data) throws GeneralSecurityException {
        byte[] key = keys.getKey(keyId);
        if (key == null) throw new GeneralSecurityException("NO_KEY");
        return Arrays.copyOf(mac(key, data), TAG_LEN);
    }

    @Override public boolean verify(int keyId, byte[] data, byte[] signature) {
        byte[] key = keys.getKey(keyId);
        if (key == null || signature == null || signature.length != TAG_LEN) return false;
        try {
            return MessageDigest.isEqual(Arrays.copyOf(mac(key, data), TAG_LEN), signature);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    private static byte[] mac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(key, "HmacSHA256"));
        m.update(DOMAIN);
        return m.doFinal(data);
    }
}
