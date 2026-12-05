package com.connectr.app.mesh;

import java.util.LinkedHashMap;
import java.util.Map;

/** Bounded, time-limited set of already seen message ids (deduplication). */
public final class SeenCache {
    private final LinkedHashMap<Long, Long> map;
    private final long ttlMs;

    public SeenCache(final int capacity, long ttlMs) {
        this.ttlMs = ttlMs;
        this.map = new LinkedHashMap<Long, Long>(capacity + 1, 0.75f, false) {
            @Override protected boolean removeEldestEntry(Map.Entry<Long, Long> e) { return size() > capacity; }
        };
    }

    public synchronized boolean contains(long id, long nowMs) {
        Long t = map.get(id);
        if (t == null) return false;
        if (nowMs - t > ttlMs) { map.remove(id); return false; }
        return true;
    }

    public synchronized void add(long id, long nowMs) { map.put(id, nowMs); }
    public synchronized int size() { return map.size(); }
    public synchronized void clear() { map.clear(); }
}
