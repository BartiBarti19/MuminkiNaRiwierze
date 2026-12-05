package com.connectr.app.mesh;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Binary alert frame (big-endian), 32 bytes header + 0..64 bytes signature.
 *
 *  off len field
 *   0   1  version (=1)
 *   1   1  ttl            (NOT covered by signature - changes on every hop)
 *   2   1  category
 *   3   1  severity
 *   4   8  msgId          (random, dedupe key)
 *  12   4  senderId       (random per install)
 *  16   4  timestamp      (unix seconds, unsigned)
 *  20   4  latE7          (degrees * 1e7, signed)
 *  24   4  lonE7
 *  28   2  radiusM        (unsigned)
 *  30   1  keyId          (which group key / public key signed it)
 *  31   1  sigLen
 *  32  sigLen signature
 */
public final class Frame {
    public static final int VERSION = 1;
    public static final int HEADER_SIZE = 32;
    public static final int MAX_SIGNATURE = 64;
    public static final int MAX_SIZE = HEADER_SIZE + MAX_SIGNATURE;

    public final int ttl, category, severity, senderId, latE7, lonE7, radiusM, keyId;
    public final long timestamp; // unix seconds
    private final byte[] msgId;
    private final byte[] signature;

    public Frame(int ttl, int category, int severity, byte[] msgId, int senderId, long timestamp,
                 int latE7, int lonE7, int radiusM, int keyId, byte[] signature) {
        if (msgId == null || msgId.length != 8) throw new IllegalArgumentException("msgId must be 8 bytes");
        if (signature == null || signature.length > MAX_SIGNATURE) throw new IllegalArgumentException("bad signature length");
        if (ttl < 0 || ttl > 255 || category < 0 || category > 255 || severity < 0 || severity > 255
                || radiusM < 0 || radiusM > 65535 || keyId < 0 || keyId > 255)
            throw new IllegalArgumentException("field out of range");
        if (latE7 < -900_000_000 || latE7 > 900_000_000 || lonE7 < -1_800_000_000 || lonE7 > 1_800_000_000)
            throw new IllegalArgumentException("coordinates out of range");
        this.ttl = ttl; this.category = category; this.severity = severity;
        this.msgId = msgId.clone(); this.senderId = senderId; this.timestamp = timestamp & 0xFFFFFFFFL;
        this.latE7 = latE7; this.lonE7 = lonE7; this.radiusM = radiusM; this.keyId = keyId;
        this.signature = signature.clone();
    }

    public byte[] msgId() { return msgId.clone(); }
    public byte[] signature() { return signature.clone(); }
    public long idLong() { return ByteBuffer.wrap(msgId).getLong(); }
    public String idHex() { return hex(msgId); }
    public double lat() { return latE7 / 1e7; }
    public double lon() { return lonE7 / 1e7; }

    public Frame withTtl(int newTtl) {
        return new Frame(newTtl, category, severity, msgId, senderId, timestamp, latE7, lonE7, radiusM, keyId, signature);
    }

    public Frame withSignature(byte[] sig) {
        return new Frame(ttl, category, severity, msgId, senderId, timestamp, latE7, lonE7, radiusM, keyId, sig);
    }

    /** Bytes that get signed: whole header with ttl=0 and sigLen=0, no signature. */
    public byte[] signedBytes() { return write(0, new byte[0]); }

    public byte[] encode() { return write(ttl, signature); }

    private byte[] write(int ttlValue, byte[] sig) {
        ByteBuffer b = ByteBuffer.allocate(HEADER_SIZE + sig.length);
        b.put((byte) VERSION).put((byte) ttlValue).put((byte) category).put((byte) severity);
        b.put(msgId).putInt(senderId).putInt((int) timestamp);
        b.putInt(latE7).putInt(lonE7).putShort((short) radiusM).put((byte) keyId).put((byte) sig.length);
        b.put(sig);
        return b.array();
    }

    public static Frame decode(byte[] raw) throws FrameException {
        if (raw == null || raw.length < HEADER_SIZE || raw.length > MAX_SIZE) throw new FrameException("bad length");
        ByteBuffer b = ByteBuffer.wrap(raw);
        int version = b.get() & 0xFF;
        if (version != VERSION) throw new FrameException("unsupported version " + version);
        int ttl = b.get() & 0xFF, category = b.get() & 0xFF, severity = b.get() & 0xFF;
        byte[] id = new byte[8]; b.get(id);
        int sender = b.getInt();
        long ts = b.getInt() & 0xFFFFFFFFL;
        int lat = b.getInt(), lon = b.getInt();
        int radius = b.getShort() & 0xFFFF, keyId = b.get() & 0xFF, sigLen = b.get() & 0xFF;
        if (sigLen > MAX_SIGNATURE || raw.length != HEADER_SIZE + sigLen) throw new FrameException("bad sigLen");
        byte[] sig = new byte[sigLen]; b.get(sig);
        try {
            return new Frame(ttl, category, severity, id, sender, ts, lat, lon, radius, keyId, sig);
        } catch (IllegalArgumentException e) {
            throw new FrameException(e.getMessage());
        }
    }

    public static String hex(byte[] a) {
        StringBuilder sb = new StringBuilder();
        for (byte x : a) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    @Override public boolean equals(Object o) {
        return o instanceof Frame && Arrays.equals(((Frame) o).encode(), encode());
    }
    @Override public int hashCode() { return Arrays.hashCode(encode()); }
}
