package com.camiyoca.app.game;

/** Jeda Radar milik pemain ini: siap lagi 30 detik setelah ditekan, sudah termasuk 5 detik aktif. */
public final class RadarTimer {
    public static final long ACTIVE_MS = 5_000;
    public static final long COOLDOWN_MS = 30_000;

    private long readyAt;

    /** Menyalakan Radar. Mengembalikan false selama jeda belum selesai. */
    public boolean press(long now) {
        if (!isReady(now)) return false;
        readyAt = now + COOLDOWN_MS;
        return true;
    }

    public boolean isReady(long now) {
        return now >= readyAt;
    }

    public long readyIn(long now) {
        return Math.max(0, readyAt - now);
    }
}
