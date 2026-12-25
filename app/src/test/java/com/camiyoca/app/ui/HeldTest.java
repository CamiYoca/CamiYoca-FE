package com.camiyoca.app.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HeldTest {
    @Test
    public void ordinaryScreenPauses() {
        Held held = new Held(Screen.FREE, 10_000, 4_000);
        assertEquals(56_000, held.deadlineAt(50_000));
        assertFalse(held.expired(50_000));
    }

    @Test
    public void escapeTimeKeepsRunningBehindTheMap() {
        Held held = new Held(Screen.RUN, 60_000, 4_000);
        assertEquals(60_000, held.deadlineAt(50_000));
        assertTrue(held.expired(60_000));
    }

    @Test
    public void screenWithoutTimerStaysUntimed() {
        Held held = new Held(Screen.SCORE, 0, 4_000);
        assertEquals(0, held.deadlineAt(50_000));
        assertFalse(held.expired(50_000));
    }
}
