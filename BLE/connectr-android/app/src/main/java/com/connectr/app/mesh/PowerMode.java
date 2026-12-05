package com.connectr.app.mesh;

/** Radio duty-cycle profile. `level` 0 = most aggressive, 2 = most frugal (mapped to BLE modes in BleTransport). */
public enum PowerMode {
    PERFORMANCE(0, 30, 200),
    BALANCED(1, 60, 400),
    SAVER(2, 150, 800);

    public final int level;
    public final int jitterMinMs, jitterMaxMs;

    PowerMode(int level, int jitterMinMs, int jitterMaxMs) {
        this.level = level; this.jitterMinMs = jitterMinMs; this.jitterMaxMs = jitterMaxMs;
    }
}
