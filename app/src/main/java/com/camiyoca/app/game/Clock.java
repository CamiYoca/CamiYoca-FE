package com.camiyoca.app.game;

import java.util.Locale;

/** Format waktu mm:ss. Sisa waktu dibulatkan ke atas supaya 00:00 berarti habis. */
public final class Clock {
    private Clock() {
    }

    public static int seconds(long ms) {
        return (int) ((Math.max(0, ms) + 999) / 1000);
    }

    public static String format(int seconds) {
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    public static String formatMs(long ms) {
        return format(seconds(ms));
    }

    /** Membaca mm:ss, dipakai untuk waktu awal yang tertulis di layout. */
    public static int parse(CharSequence text) {
        String[] parts = text.toString().split(":");
        return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
    }
}
