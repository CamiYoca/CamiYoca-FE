package com.camiyoca.app.live;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** Utilitas jarak GPS dan pencarian nama area secara asinkron tanpa nama lokasi fiktif. */
final class LiveLocation {
    private LiveLocation() {}

    static Location point(JSONObject json) {
        Location point = new Location("arena");
        point.setLatitude(json.optDouble("lat"));
        point.setLongitude(json.optDouble("lng"));
        return point;
    }

    static Location of(double lat, double lng) {
        Location point = new Location("arena");
        point.setLatitude(lat);
        point.setLongitude(lng);
        return point;
    }

    static float distanceMeters(Location a, Location b) {
        if (a == null || b == null) return Float.NaN;
        return a.distanceTo(b);
    }

    static String key(double lat, double lng) {
        return String.format(Locale.ROOT, "%.4f,%.4f", lat, lng);
    }

    static void lookupArea(Context context, Executor executor, double lat, double lng,
                           Consumer<String> onResult) {
        if (!Geocoder.isPresent()) {
            onResult.accept(formatCoords(lat, lng));
            return;
        }
        Handler main = new Handler(Looper.getMainLooper());
        executor.execute(() -> {
            String label = null;
            try {
                Geocoder geocoder = new Geocoder(context, new Locale("id", "ID"));
                @SuppressWarnings("deprecation")
                List<Address> list = geocoder.getFromLocation(lat, lng, 1);
                if (list != null && !list.isEmpty()) {
                    label = pickLabel(list.get(0));
                }
            } catch (Exception ignored) {
                // Gunakan label cadangan jika layanan geocoder tidak terjangkau.
            }
            final String resolved = (label == null || label.isEmpty()) ? formatCoords(lat, lng) : label;
            main.post(() -> onResult.accept(resolved));
        });
    }

    private static String pickLabel(Address a) {
        String[] candidates = {
                a.getFeatureName(),
                a.getThoroughfare(),
                a.getSubLocality(),
                a.getLocality(),
                a.getSubAdminArea()
        };
        for (String c : candidates) {
            if (c == null) continue;
            String clean = c.trim();
            if (clean.isEmpty()) continue;
            // Abaikan nomor rumah atau plus-code pendek sebagai satu-satunya judul.
            if (clean.matches("[0-9\\-A-Za-z]{1,4}") || clean.contains("+")) continue;
            if (clean.length() > 24) clean = clean.substring(0, 23).trim() + "…";
            return clean;
        }
        return null;
    }

    private static String formatCoords(double lat, double lng) {
        return String.format(Locale.ROOT, "%.4f, %.4f", lat, lng);
    }
}
