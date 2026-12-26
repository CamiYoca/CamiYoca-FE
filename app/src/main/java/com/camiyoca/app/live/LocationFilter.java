package com.camiyoca.app.live;

import android.location.Location;

/**
 * Menyaring lonjakan lokasi BTS/Wi-Fi berakurasi rendah, fix basi, dan teleportasi
 * mendadak agar tidak memicu eliminasi zona palsu atau memutus kontak Tag di lapangan.
 */
final class LocationFilter {
    static final float MAX_MATCH_ACCURACY_M = 35f;
    static final float MAX_PREVIEW_ACCURACY_M = 80f;
    static final long MAX_INCOMING_AGE_MS = 10_000L;
    static final long FRESH_FIX_MS = 6_000L;
    private static final double EARTH_RADIUS_M = 6_371_000.0;

    static final class Sample {
        final double lat;
        final double lng;
        final float accuracy;
        final long elapsedMs;

        Sample(double lat, double lng, float accuracy, long elapsedMs) {
            this.lat = lat;
            this.lng = lng;
            this.accuracy = accuracy;
            this.elapsedMs = elapsedMs;
        }

        static Sample from(Location location) {
            float acc = location.hasAccuracy() ? location.getAccuracy() : 0f;
            return new Sample(location.getLatitude(), location.getLongitude(),
                    acc, location.getElapsedRealtimeNanos() / 1_000_000L);
        }
    }

    private LocationFilter() {}

    static boolean accept(Location candidate, Location previous, boolean inMatch, long nowElapsedNanos) {
        if (candidate == null) return false;
        return accept(Sample.from(candidate),
                previous == null ? null : Sample.from(previous),
                inMatch,
                nowElapsedNanos / 1_000_000L);
    }

    static boolean accept(Sample candidate, Sample previous, boolean inMatch, long nowElapsedMs) {
        if (candidate == null) return false;
        if (Double.isNaN(candidate.lat) || Double.isNaN(candidate.lng)
                || Double.isInfinite(candidate.lat) || Double.isInfinite(candidate.lng)) {
            return false;
        }
        if (Math.abs(candidate.lat) > 90.0 || Math.abs(candidate.lng) > 180.0) return false;
        if (candidate.lat == 0.0 && candidate.lng == 0.0) return false;
        if (candidate.accuracy < 0f || Float.isNaN(candidate.accuracy) || Float.isInfinite(candidate.accuracy)) {
            return false;
        }
        if (nowElapsedMs - candidate.elapsedMs > MAX_INCOMING_AGE_MS) return false;

        float maxAccuracy = inMatch ? MAX_MATCH_ACCURACY_M : MAX_PREVIEW_ACCURACY_M;
        if (candidate.accuracy > maxAccuracy) return false;

        if (previous == null) return true;

        long deltaMs = candidate.elapsedMs - previous.elapsedMs;
        if (deltaMs < 0L) return false;

        // Jangan ganti fix GPS tajam (< 15 m, < 3 dtk) dengan fix jaringan yang jauh lebih kabur.
        if (previous.accuracy > 0f && previous.accuracy <= 15f && deltaMs < 3_000L
                && candidate.accuracy > Math.max(25f, previous.accuracy * 2f)) {
            return false;
        }

        // Tolak lonjakan teleportasi mendadak saat ronde berlangsung, kecuali akurasi membaik tajam.
        if (inMatch && deltaMs < 10_000L) {
            double jumped = distanceMeters(previous.lat, previous.lng, candidate.lat, candidate.lng);
            double allowed = Math.max(25.0, (deltaMs / 1000.0) * 18.0 + candidate.accuracy + previous.accuracy);
            boolean muchSharper = previous.accuracy > 0f && candidate.accuracy < previous.accuracy * 0.5f;
            if (jumped > allowed && !muchSharper) return false;
        }

        return true;
    }

    /** Sama persis dengan toleransi misi di backend (5 m + batas toleransi akurasi 4 m). */
    static float missionReachMeters(float accuracyMeters) {
        float clamped = Math.min(Math.max(accuracyMeters, 0f), 10f);
        return 5f + Math.min(4f, clamped * 0.65f);
    }

    static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);
        double dLat = rLat2 - rLat1;
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(rLat1) * Math.cos(rLat2) * Math.sin(dLng / 2.0) * Math.sin(dLng / 2.0);
        return 2.0 * EARTH_RADIUS_M * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }
}
