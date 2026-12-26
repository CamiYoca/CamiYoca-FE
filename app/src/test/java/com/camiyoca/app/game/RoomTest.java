package com.camiyoca.app.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

public class RoomTest {
    private final Room room = new Room();

    @Test
    public void everySeatGetsItsOwnAvatar() {
        for (int seed = 0; seed < 200; seed++) {
            Set<Integer> avatars = new HashSet<>();
            for (int avatar : Seats.deal(6, new Random(seed))) avatars.add(avatar);
            assertEquals(6, avatars.size());
        }
    }

    @Test
    public void seventhPlayerIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> Seats.deal(7, new Random(1)));
    }

    @Test
    public void avatarsStayUntilTheRoomCloses() {
        room.takeSeats();
        int[] before = new int[6];
        for (int i = 0; i < 6; i++) before[i] = room.avatarOf(i);
        room.swapStarter();
        room.takeSeats();
        for (int i = 0; i < 6; i++) assertEquals(before[i], room.avatarOf(i));
        room.leaveSeats();
        for (int i = 0; i < 6; i++) assertEquals(i, room.avatarOf(i));
    }

    @Test
    public void shuffleAlwaysChangesTheMode() {
        for (int i = 0; i < 100; i++) {
            GameMode before = room.mode;
            room.shuffleMode();
            assertNotEquals(before, room.mode);
            assertTrue(room.shuffled);
        }
    }

    @Test
    public void hostTakesTurnsButGuestAlwaysRuns() {
        room.open(true);
        assertTrue(room.startsAsHunter());
        room.swapStarter();
        assertFalse(room.startsAsHunter());
        room.open(false);
        assertFalse(room.startsAsHunter());
    }

    @Test
    public void roomCodeResults() {
        assertEquals(null, RoomCode.parse("KIT"));
        assertEquals(null, RoomCode.parse(null));
        assertEquals(null, RoomCode.parse("https://example.org"));
        assertEquals(null, RoomCode.parse("AB12"));
        assertEquals("LAUT", RoomCode.parse(" laut "));
        assertEquals("IKAN", RoomCode.parse("IKAN"));
    }

    @Test
    public void onlyBlackoutHasNoRadar() {
        for (GameMode mode : GameMode.values()) {
            assertEquals(mode != GameMode.BLACKOUT, mode.hasRadar());
        }
    }
}
