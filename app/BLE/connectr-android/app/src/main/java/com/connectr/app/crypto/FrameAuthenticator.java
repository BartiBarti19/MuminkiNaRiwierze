package com.connectr.app.crypto;

import java.security.GeneralSecurityException;

/**
 * Plug-in point for Developer 3's crypto decision (HMAC group key vs Ed25519).
 * {@code signedBytes} = Frame.signedBytes() (ttl is excluded, so relays keep the signature valid).
 */
public interface FrameAuthenticator {
    /** Key used for signing outgoing frames, or -1 when the device has no key yet. */
    int activeKeyId();
    byte[] sign(int keyId, byte[] signedBytes) throws GeneralSecurityException;
    boolean verify(int keyId, byte[] signedBytes, byte[] signature);
}
