package com.camiyoca.app.match;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.camiyoca.app.R;

import org.junit.Test;

public class RoundTest {
    @Test
    public void clockNeverGoesBackUp() {
        Round round = new Round(false);
        assertEquals(526, round.capClock(526));
        assertEquals("Jam layar berikutnya lebih besar", 526, round.capClock(529));
        assertEquals(525, round.capClock(525));
    }

    @Test
    public void resultIsSavedOnce() {
        Round round = new Round(true);
        assertTrue(round.close());
        assertFalse(round.close());
    }

    @Test
    public void eliminatedRunnerDoesNotWinWithTheTeam() {
        Round round = new Round(false);
        assertTrue(round.isWon(false));
        round.selfFate = R.string.fate_zone;
        assertFalse(round.isWon(false));
    }
}
