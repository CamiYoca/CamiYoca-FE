package com.camiyoca.app.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.camiyoca.app.ui.Screen;

import org.junit.Test;

public class RadarTimerTest {
    private final RadarTimer radar = new RadarTimer();

    @Test
    public void everyRadarScreenLastsFiveSeconds() {
        assertEquals(5_000, Screen.WAVE.durationMs);
        assertEquals(5_000, Screen.LAST_SCAN.durationMs);
        assertEquals(5_000, Screen.WARN.durationMs);
    }

    @Test
    public void cooldownCountsFromThePress() {
        assertTrue(radar.press(1_000));
        assertFalse(radar.press(30_999));
        assertEquals(25_000, radar.readyIn(6_000));
        assertTrue(radar.press(31_000));
    }

    @Test
    public void hiddenScreenFillsTheRestOfTheCooldown() {
        radar.press(0);
        assertEquals(radar.readyIn(Screen.WAVE.durationMs), Screen.HIDDEN.durationMs);
    }
}
