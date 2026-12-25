package com.camiyoca.app.impostor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.camiyoca.app.game.Player;
import com.camiyoca.app.ui.Screen;

import org.junit.Test;

import java.util.Arrays;

public class ImpostorGameTest {
    private static ImpostorGame game(Player impostor) {
        return new ImpostorGame(impostor, Arrays.asList(3, 1, 7, 0, 9), false);
    }

    private static void finishMission(ImpostorGame game, long now) {
        game.arrive(now);
        game.openMission();
        game.completeMission();
    }

    @Test
    public void tagIsLockedForTwoMinutes() {
        ImpostorGame game = game(Player.YOU);
        assertEquals(Screen.IMP_LOCK, game.start(0));
        assertNull(game.interrupt(Screen.IMP_LOCK, 119_999));
        assertEquals(Screen.IMP_HUNT, game.interrupt(Screen.IMP_LOCK, 120_000));
    }

    @Test
    public void threeTagsWinForTheImpostor() {
        ImpostorGame game = game(Player.YOU);
        game.start(0);
        assertEquals(Screen.IMP_HIT, game.tag(false, 121_000));
        assertNull(game.interrupt(Screen.IMP_REST, 165_999));
        assertEquals(Screen.IMP_TWO, game.interrupt(Screen.IMP_REST, 166_000));
        assertEquals(Screen.IMP_SECOND, game.tag(false, 167_000));
        assertEquals(Screen.IMP_THREE, game.interrupt(Screen.IMP_WAIT, 212_000));
        assertEquals(Screen.IMP_THIRD, game.tag(false, 213_000));
        assertTrue(game.isWon(Screen.IMP_WIN));
        assertFalse(game.isWon(Screen.CREW_WIN));
    }

    @Test
    public void witnessedTagStartsAMeeting() {
        ImpostorGame game = game(Player.YOU);
        game.start(0);
        assertFalse(game.isWatched(121_000));
        assertTrue(game.isWatched(127_000));
        assertEquals(Screen.MEETING, game.tag(true, 128_000));
        assertEquals(Screen.IMP_VOTED, game.vote(Player.DITO));
    }

    @Test
    public void crewFinishesAllMissionsBeforeASlowImpostorWins() {
        ImpostorGame game = game(Player.YOU);
        game.start(0);
        assertEquals(Screen.CREW_WIN, game.interrupt(Screen.IMP_HUNT, 450_000));
        assertEquals(25, game.tasks());
    }

    @Test
    public void missionOnlyOpensAfterWalkingToIt() {
        ImpostorGame game = game(Player.MIRA);
        assertEquals(Screen.CREW_MAP, game.start(0));
        assertEquals(Screen.CREW_MAP, game.openMission());
        assertEquals(Screen.CREW_READY, game.arrive(5_000));
        assertEquals(Screen.CREW_MISSION, game.openMission());
        assertEquals(3, game.currentMission());
        assertEquals(Screen.CREW_NEXT, game.completeMission());
        assertEquals(1, game.currentMission());
    }

    @Test
    public void firstReportComesOnceAfterOneMission() {
        ImpostorGame game = game(Player.MIRA);
        game.start(0);
        finishMission(game, 5_000);
        assertEquals(Screen.CREW_REPORT, game.arrive(20_000));
        assertEquals(1, game.tags());
        assertEquals(480, game.secondsLeft(20_000));
        assertEquals(Screen.VOTE_TIE, game.vote(Player.SARI));
        assertEquals(Screen.CREW_NEXT, game.resumeAfterVote(40_000));
        assertEquals(Screen.CREW_READY_NEXT, game.arrive(45_000));
    }

    @Test
    public void taggedCrewKeepsWalkingToMissionsAsASpirit() {
        ImpostorGame game = game(Player.MIRA);
        game.start(0);
        finishMission(game, 5_000);
        game.arrive(20_000);
        game.resumeAfterVote(40_000);
        assertNull(game.interrupt(Screen.CREW_NEXT, 84_999));
        assertEquals(Screen.CREW_TAGGED, game.interrupt(Screen.CREW_NEXT, 85_000));
        assertEquals(2, game.tags());
        assertEquals(Screen.SPIRIT_MAP, game.openMission());
        assertEquals(Screen.SPIRIT_READY, game.arrive(90_000));
        assertEquals(Screen.SPIRIT_MISSION, game.openMission());
        for (int i = 0; i < 3; i++) {
            assertEquals(Screen.SPIRIT_MAP, game.completeMission());
            game.arrive(100_000);
        }
        assertEquals(Screen.SPIRIT_WATCH, game.completeMission());
        assertEquals(24, game.tasks());
    }

    @Test
    public void votingOutTheImpostorWins() {
        ImpostorGame game = game(Player.MIRA);
        assertEquals(Screen.VOTE_SKIPPED, game.vote(null));
        assertEquals(Screen.VOTE_TIE, game.vote(Player.DITO));
        assertEquals(Screen.IMP_VOTED, game.vote(Player.MIRA));
        assertTrue(game.isWon(Screen.IMP_VOTED));
    }

    @Test
    public void nayaAsImpostorIsNeverTheVictim() {
        for (Player impostor : Player.values()) {
            ImpostorGame game = game(impostor);
            assertTrue(game.victim() != impostor);
            if (!game.isCrew()) continue;
            Player[] suspects = game.suspects();
            assertTrue(suspects[0] != suspects[1]);
            assertTrue(suspects[0] != game.victim() && suspects[1] != game.victim());
        }
    }

    @Test
    public void timeOutIsAWinForTheCrew() {
        ImpostorGame game = game(Player.RAKA);
        game.start(0);
        assertEquals(Screen.CREW_WIN, game.interrupt(Screen.CREW_READY, 600_000));
        assertTrue(game.timedOut());
        assertTrue(game.isWon(Screen.CREW_WIN));
    }
}
