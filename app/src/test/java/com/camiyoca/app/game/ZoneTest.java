package com.camiyoca.app.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ZoneTest {
    private static final int[] STAGES = {Zone.FULL, Zone.SHRUNK, Zone.FINAL, Zone.ROYALE};
    private final Zone zone = new Zone();

    @Test
    public void centerStaysInsideTheLimits() {
        zone.moveCenter(0, 0);
        assertEquals(Zone.MIN_X, zone.centerX());
        assertEquals(Zone.MIN_Y, zone.centerY());
        zone.moveCenter(999, 999);
        assertEquals(Zone.MAX_X, zone.centerX());
        assertEquals(Zone.MAX_Y, zone.centerY());
    }

    /** Lingkaran berikutnya harus berada di dalam lingkaran awal, di mana pun pusatnya. */
    @Test
    public void smallerStagesFitInsideTheFullZone() {
        int[][] corners = {{0, 0}, {999, 0}, {0, 999}, {999, 999}, {195, 389}};
        for (int meters : new int[]{50, 75, 100}) {
            zone.setMeters(meters);
            for (int[] corner : corners) {
                zone.moveCenter(corner[0], corner[1]);
                Zone.Circle full = zone.circle(Zone.FULL);
                assertTrue(full.x - full.radius >= 0 && full.x + full.radius <= 390);
                for (int stage : STAGES) {
                    Zone.Circle inner = zone.circle(stage);
                    double apart = Math.hypot(inner.x - full.x, inner.y - full.y);
                    assertTrue(apart + inner.radius <= full.radius + .01);
                }
            }
        }
    }

    @Test
    public void onlyThreeRadiusOptions() {
        assertThrows(IllegalArgumentException.class, () -> zone.setMeters(60));
    }
}
