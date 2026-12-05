package com.connectr.app;

import static org.junit.Assert.*;

import com.connectr.app.crypto.HmacAuthenticator;
import com.connectr.app.mesh.*;

import org.junit.Test;

import java.util.Arrays;

public class MeshCoreTest {
    private static Frame sample(byte[] sig) {
        return new Frame(6, 2, 3, new byte[]{1, 2, 3, 4, 5, 6, 7, 8}, 0xCAFEBABE, 1_800_000_000L,
                522_297_000, 210_122_000, 50, 1, sig);
    }

    @Test public void roundTrip() throws Exception {
        Frame f = sample(new byte[16]);
        Frame d = Frame.decode(f.encode());
        assertEquals(f, d);
        assertEquals(52.2297, d.lat(), 1e-6);
        assertEquals(Frame.HEADER_SIZE + 16, f.encode().length);
    }

    @Test public void rejectsGarbage() {
        for (byte[] bad : new byte[][]{new byte[0], new byte[31], new byte[200]}) {
            try { Frame.decode(bad); fail(); } catch (FrameException expected) { }
        }
        byte[] wrongLen = sample(new byte[16]).encode();
        wrongLen[31] = 8; // sigLen no longer matches the buffer
        try { Frame.decode(wrongLen); fail(); } catch (FrameException expected) { }
    }

    @Test public void ttlIsNotSigned() {
        Frame f = sample(new byte[0]);
        assertArrayEquals(f.signedBytes(), f.withTtl(1).signedBytes());
    }

    @Test public void hmacSignVerifyAndTamper() throws Exception {
        final byte[] key = new byte[32]; Arrays.fill(key, (byte) 7);
        HmacAuthenticator a = new HmacAuthenticator(new HmacAuthenticator.KeyProvider() {
            public byte[] getKey(int id) { return id == 1 ? key : null; }
            public int activeKeyId() { return 1; }
        });
        Frame u = sample(new byte[0]);
        Frame s = u.withSignature(a.sign(1, u.signedBytes()));
        assertTrue(a.verify(1, s.signedBytes(), s.signature()));
        // relaying (ttl change) keeps the signature valid
        Frame relayed = Frame.decode(s.withTtl(3).encode());
        assertTrue(a.verify(1, relayed.signedBytes(), relayed.signature()));
        // moved location -> invalid
        Frame moved = new Frame(6, 2, 3, s.msgId(), s.senderId, s.timestamp, s.latE7 + 1, s.lonE7, 50, 1, s.signature());
        assertFalse(a.verify(1, moved.signedBytes(), moved.signature()));
        // unknown key id -> invalid
        assertFalse(a.verify(2, s.signedBytes(), s.signature()));
    }

    @Test public void seenCacheDedupeAndExpiry() {
        SeenCache c = new SeenCache(2, 1000);
        c.add(1, 0);
        assertTrue(c.contains(1, 500));
        assertFalse(c.contains(1, 2000));   // expired
        c.add(1, 0); c.add(2, 0); c.add(3, 0);
        assertFalse(c.contains(1, 0));      // evicted by capacity
        assertTrue(c.contains(3, 0));
    }
}
