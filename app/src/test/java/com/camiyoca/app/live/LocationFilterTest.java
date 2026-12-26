package com.camiyoca.app.live;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocationFilterTest {
    private static final double LAT = -6.1965;
    private static final double LNG = 106.8294;

    @Test
    public void rejectsCoarseNetworkSpikesDuringMatch() {
        LocationFilter.Sample coarse = new LocationFilter.Sample(LAT, LNG, 65f, 10_000L);
        assertFalse(LocationFilter.accept(coarse, null, true, 10_500L));
        // Allowed for initial zone preview centering only (<= 80 m)
        assertTrue(LocationFilter.accept(coarse, null, false, 10_500L));
        LocationFilter.Sample tower = new LocationFilter.Sample(LAT, LNG, 150f, 10_000L);
        assertFalse(LocationFilter.accept(tower, null, false, 10_500L));
    }

    @Test
    public void rejectsStaleAndOutOfOrderFixes() {
        LocationFilter.Sample stale = new LocationFilter.Sample(LAT, LNG, 5f, 1_000L);
        assertFalse(LocationFilter.accept(stale, null, true, 12_000L));

        LocationFilter.Sample prev = new LocationFilter.Sample(LAT, LNG, 5f, 20_000L);
        LocationFilter.Sample older = new LocationFilter.Sample(LAT, LNG, 5f, 19_500L);
        assertFalse(LocationFilter.accept(older, prev, true, 20_500L));
    }

    @Test
    public void rejectsNoisyDowngradeAndTeleportSpikeButAllowsRecovery() {
        LocationFilter.Sample crisp = new LocationFilter.Sample(LAT, LNG, 5f, 20_000L);
        // Noisy 28 m fix right after crisp 5 m fix -> rejected
        LocationFilter.Sample noisy = new LocationFilter.Sample(LAT, LNG, 28f, 21_500L);
        assertFalse(LocationFilter.accept(noisy, crisp, true, 21_600L));

        // Realistic sprint (~6 m in 1 s) -> accepted
        LocationFilter.Sample sprint = new LocationFilter.Sample(LAT + 0.000055, LNG, 6f, 21_000L);
        assertTrue(LocationFilter.accept(sprint, crisp, true, 21_100L));

        // Teleport spike (~220 m in 1 s) with similar accuracy -> rejected
        LocationFilter.Sample spike = new LocationFilter.Sample(LAT + 0.002, LNG, 12f, 21_000L);
        assertFalse(LocationFilter.accept(spike, crisp, true, 21_100L));

        // Recovery when previous fix was coarse (30 m) and new fix is crisp (5 m) -> accepted
        LocationFilter.Sample roughPrev = new LocationFilter.Sample(LAT, LNG, 30f, 20_000L);
        LocationFilter.Sample sharpRecovery = new LocationFilter.Sample(LAT + 0.0008, LNG, 5f, 21_000L);
        assertTrue(LocationFilter.accept(sharpRecovery, roughPrev, true, 21_100L));
    }

    @Test
    public void missionReachMatchesBackendTolerance() {
        assertEquals(5.0f, LocationFilter.missionReachMeters(0f), 0.01f);
        assertEquals(8.9f, LocationFilter.missionReachMeters(6f), 0.05f);
        assertEquals(9.0f, LocationFilter.missionReachMeters(50f), 0.01f);
    }
}
