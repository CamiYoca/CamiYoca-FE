package com.camiyoca.app.match;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.camiyoca.app.R;
import com.camiyoca.app.game.GameMode;
import com.camiyoca.app.game.Room;
import com.camiyoca.app.ui.Screen;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class MatchFlowTest {
    private final Room room = new Room();
    private Round round;

    /** Menjalankan ronde sampai layar hasil dan mencatat semua layar yang dilewati. */
    private List<Screen> play(GameMode mode, boolean asHunter, boolean swap) {
        room.open(true);
        room.choose(mode);
        room.swapRoles = swap;
        room.hostHunts = asHunter;
        round = new Round(room.startsAsHunter());
        List<Screen> path = new ArrayList<>();
        Screen screen = MatchFlow.first(room);
        path.add(screen);
        while (screen != Screen.SCORE && screen != Screen.ESCAPED) {
            screen = MatchFlow.next(screen, room, round);
            path.add(screen);
            assertTrue("Alur berputar di " + mode + ": " + path, path.size() < 40);
        }
        return path;
    }

    @Test
    public void everyModeReachesAResult() {
        for (GameMode mode : GameMode.values()) {
            for (boolean hunter : new boolean[]{true, false}) {
                for (boolean swap : new boolean[]{true, false}) play(mode, hunter, swap);
            }
        }
    }

    @Test
    public void bothRolesAlwaysGetTheSixtySecondEscape() {
        assertEquals(60_000, Screen.RUN.durationMs);
        assertEquals(60_000, Screen.HOLD.durationMs);
        for (GameMode mode : GameMode.values()) {
            assertTrue(play(mode, true, false).contains(Screen.HOLD));
            assertTrue(play(mode, false, false).contains(Screen.RUN));
        }
    }

    @Test
    public void tagTakesTwoSeconds() {
        assertEquals(2_000, Screen.NEAR.durationMs);
        assertEquals(2_000, Screen.LAST_NEAR.durationMs);
    }

    @Test
    public void hunterTagsAllFiveRunners() {
        play(GameMode.CLASSIC, true, false);
        assertEquals(5, round.myTags);
        assertTrue(round.isWon(true));
    }

    @Test
    public void blackoutNeverUsesRadar() {
        for (boolean hunter : new boolean[]{true, false}) {
            for (boolean swap : new boolean[]{true, false}) {
                List<Screen> path = play(GameMode.BLACKOUT, hunter, swap);
                assertFalse(path.contains(Screen.WAVE));
                assertFalse(path.contains(Screen.WARN));
                assertFalse(path.contains(Screen.LAST_SCAN));
            }
        }
    }

    @Test
    public void taggedRunnerInClassicLosesEvenWhenFriendsEscape() {
        List<Screen> path = play(GameMode.CLASSIC, false, false);
        assertTrue(path.contains(Screen.OUT));
        assertEquals(R.string.fate_out, round.selfFate);
        assertFalse(round.isWon(false));
    }

    @Test
    public void leavingTheRoyaleZoneEliminates() {
        List<Screen> path = play(GameMode.BATTLE_ROYALE, false, false);
        assertTrue(path.contains(Screen.ZONE_OUT));
        assertFalse(round.isWon(false));
    }

    @Test
    public void frozenRunnerIsFreedAndEscapes() {
        List<Screen> path = play(GameMode.FREEZE_TAG, false, false);
        assertTrue(path.contains(Screen.THAW));
        assertTrue(path.contains(Screen.SAFE));
        assertTrue(round.isWon(false));
    }

    @Test
    public void infectedRunnerJoinsTheHunters() {
        play(GameMode.INFECTION, false, false);
        assertTrue(round.hunter);
        assertTrue(round.isWon(true));
    }

    @Test
    public void statisticsAreSavedOnce() {
        Round fresh = new Round(true);
        assertTrue(fresh.close());
        assertFalse(fresh.close());
    }
}
