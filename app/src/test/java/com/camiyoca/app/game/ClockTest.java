package com.camiyoca.app.game;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ClockTest {
    @Test
    public void remainingTimeRoundsUp() {
        assertEquals("00:01", Clock.formatMs(1));
        assertEquals("00:00", Clock.formatMs(0));
        assertEquals("00:00", Clock.formatMs(-500));
        assertEquals("10:00", Clock.formatMs(600_000));
    }

    @Test
    public void readsTimeFromLayout() {
        assertEquals(548, Clock.parse("09:08"));
    }
}
