package com.camiyoca.app.match;

import android.view.View;

import com.camiyoca.app.R;
import com.camiyoca.app.game.Zone;
import com.camiyoca.app.ui.DesignLayout;

/** Menempatkan titik Runner di dalam zona. Di zona kecil titik merapat ke tepi agar tidak menumpuk. */
final class RadarMarkers {
    private static final int[] IDS = {
            R.id.posisi_runner_1, R.id.posisi_runner_2, R.id.posisi_runner_3,
            R.id.posisi_runner_4, R.id.posisi_runner_5};
    private static final float[][] NORMAL = {
            {-.74f, -.17f}, {.63f, -.16f}, {-.27f, -.57f}, {.56f, .65f}, {-.48f, .48f}};
    private static final float[][] COMPACT = {
            {-.89f, -.22f}, {.91f, -.08f}, {-.19f, -.69f}, {.78f, .52f}, {-.82f, .56f}};

    private RadarMarkers() {
    }

    static void place(DesignLayout view, Zone.Circle zone) {
        float size = Math.min(40, Math.round(.24f * zone.radius + 10));
        float squeeze = clamp((98 - zone.radius) / 55, 0, 1);
        for (int i = 0; i < IDS.length; i++) {
            View marker = view.findViewById(IDS[i]);
            if (marker == null) continue;
            float x = NORMAL[i][0] + (COMPACT[i][0] - NORMAL[i][0]) * squeeze;
            float y = NORMAL[i][1] + (COMPACT[i][1] - NORMAL[i][1]) * squeeze;
            if (i == 4) x = clamp(-(40 + size / 2) / zone.radius, -.87f, -.48f);
            // Ujung bawah pin menunjuk posisi Runner.
            view.place(marker, zone.x + x * zone.radius - size * .5f,
                    zone.y + y * zone.radius - size * 1.14f, size, size * 1.25f);
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
