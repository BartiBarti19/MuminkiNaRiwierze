package com.connectr.app.mesh;

import com.connectr.app.crypto.FrameAuthenticator;

import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Mesh logic: validation, deduplication, signature check, TTL decrement, jittered relay,
 * and store-and-forward replay to newly connected peers. All state lives on one executor thread.
 */
public final class MeshEngine implements Transport.Callback {
    public interface Listener {
        void onAlert(Frame frame);
        void onPeersChanged(int peers);
        void onError(String code, String message);
    }

    public static final int DEFAULT_TTL = 6;
    public static final long MAX_AGE_S = 2 * 60 * 60;       // reject frames older than 2 h
    public static final long MAX_FUTURE_SKEW_S = 5 * 60;    // clock drift tolerance
    private static final long REPLAY_MAX_AGE_S = 15 * 60;   // re-offer frames to new peers for 15 min
    private static final int REPLAY_MAX = 32;

    private final Transport transport;
    private final FrameAuthenticator auth;
    private final Listener listener;
    private final int senderId;
    private final SeenCache seen = new SeenCache(4096, MAX_AGE_S * 1000 + 60_000);
    private final Deque<Frame> replay = new ArrayDeque<>();
    private final Map<Long, Pending> pending = new HashMap<>();
    private final ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "mesh-engine"); t.setDaemon(true); return t;
    });
    private final SecureRandom rnd = new SecureRandom();
    private volatile PowerMode mode = PowerMode.BALANCED;

    public final AtomicLong rx = new AtomicLong(), tx = new AtomicLong(), relayed = new AtomicLong(),
            duplicates = new AtomicLong(), rejected = new AtomicLong(), malformed = new AtomicLong(),
            stale = new AtomicLong();

    private static final class Pending { ScheduledFuture<?> task; final Set<String> except = new HashSet<>(); }

    public MeshEngine(Transport transport, FrameAuthenticator auth, int senderId, Listener listener) {
        this.transport = transport; this.auth = auth; this.senderId = senderId; this.listener = listener;
        transport.setCallback(this);
    }

    public void start(PowerMode m) { mode = m; transport.start(m); }
    public void stop() {
        transport.stop();
        exec.execute(() -> { for (Pending p : pending.values()) p.task.cancel(false); pending.clear(); });
    }
    public void setPowerMode(PowerMode m) { mode = m; transport.setPowerMode(m); }
    public int peerCount() { return transport.peerCount(); }
    public boolean isRunning() { return transport.isRunning(); }
    public int seenCount() { return seen.size(); }
    public int senderId() { return senderId; }

    /** Creates, signs, stores and broadcasts a new alert. Throws IllegalStateException("NO_KEY") without a key. */
    public Frame sendAlert(double lat, double lon, int category, int severity, int radiusM, int ttl) throws Exception {
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180 || Double.isNaN(lat) || Double.isNaN(lon))
            throw new IllegalArgumentException("BAD_COORDINATES");
        final int t = ttl <= 0 ? DEFAULT_TTL : Math.min(ttl, 15);
        Future<Frame> f = exec.submit(() -> {
            int keyId = auth.activeKeyId();
            if (keyId < 0) throw new IllegalStateException("NO_KEY");
            byte[] id = new byte[8]; rnd.nextBytes(id);
            Frame unsigned = new Frame(t, category, severity, id, senderId, System.currentTimeMillis() / 1000,
                    (int) Math.round(lat * 1e7), (int) Math.round(lon * 1e7), radiusM, keyId, new byte[0]);
            Frame signed = unsigned.withSignature(auth.sign(keyId, unsigned.signedBytes()));
            seen.add(signed.idLong(), System.currentTimeMillis());
            remember(signed);
            transport.broadcast(signed.encode(), Collections.<String>emptySet());
            tx.incrementAndGet();
            return signed;
        });
        try { return f.get(3, TimeUnit.SECONDS); }
        catch (ExecutionException e) { if (e.getCause() instanceof Exception) throw (Exception) e.getCause(); throw e; }
    }

    // ---- Transport.Callback (called from the BLE thread) ----
    @Override public void onFrame(byte[] data, String peerId) { exec.execute(() -> handleIncoming(data, peerId)); }

    @Override public void onPeerReady(String peerId) {
        listener.onPeersChanged(transport.peerCount());
        exec.execute(() -> {
            long nowS = System.currentTimeMillis() / 1000;
            long delay = 400;
            for (Frame f : new ArrayList<>(replay)) {
                if (nowS - f.timestamp > REPLAY_MAX_AGE_S) continue;
                final byte[] bytes = f.encode();
                exec.schedule(() -> transport.send(peerId, bytes), delay, TimeUnit.MILLISECONDS);
                delay += 150 + rnd.nextInt(100);
            }
        });
    }

    @Override public void onPeerLost(String peerId) { listener.onPeersChanged(transport.peerCount()); }
    @Override public void onError(String code, String message) { listener.onError(code, message); }

    // ---- internals (engine thread) ----
    private void handleIncoming(byte[] raw, String from) {
        final Frame f;
        try { f = Frame.decode(raw); } catch (FrameException e) { malformed.incrementAndGet(); return; }

        long nowMs = System.currentTimeMillis(), nowS = nowMs / 1000;
        if (f.timestamp > nowS + MAX_FUTURE_SKEW_S || nowS - f.timestamp > MAX_AGE_S) { stale.incrementAndGet(); return; }

        long id = f.idLong();
        if (seen.contains(id, nowMs)) {
            duplicates.incrementAndGet();
            Pending p = pending.get(id);
            if (p != null) p.except.add(from);   // that neighbour already has it, don't send it back
            return;
        }
        // verify BEFORE marking as seen, so a forged frame can't block the genuine one
        if (!auth.verify(f.keyId, f.signedBytes(), f.signature())) { rejected.incrementAndGet(); return; }

        seen.add(id, nowMs);
        rx.incrementAndGet();
        listener.onAlert(f);

        if (f.ttl > 1) {
            final Frame out = f.withTtl(f.ttl - 1);
            remember(out);
            scheduleRelay(out, from);
        }
    }

    private void scheduleRelay(Frame out, String from) {
        final long id = out.idLong();
        final Pending p = new Pending();
        p.except.add(from);
        PowerMode m = mode;
        long delay = m.jitterMinMs + rnd.nextInt(Math.max(1, m.jitterMaxMs - m.jitterMinMs));
        p.task = exec.schedule(() -> {
            pending.remove(id);
            transport.broadcast(out.encode(), p.except);
            relayed.incrementAndGet();
        }, delay, TimeUnit.MILLISECONDS);
        pending.put(id, p);
    }

    private void remember(Frame outgoingForm) {
        long nowS = System.currentTimeMillis() / 1000;
        while (!replay.isEmpty() && (replay.size() >= REPLAY_MAX || nowS - replay.peekFirst().timestamp > REPLAY_MAX_AGE_S))
            replay.pollFirst();
        replay.addLast(outgoingForm);
    }
}
