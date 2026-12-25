package com.camiyoca.app.match;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.camiyoca.app.game.GameMode;
import com.camiyoca.app.game.Room;
import com.camiyoca.app.ui.Screen;

import org.junit.Test;

public class ZoneMotionTest {
    private final Room room = new Room();

    @Test
    public void closingNetShrinksOnceDuringTheHunt() {
        room.choose(GameMode.CLOSING_NET);
        ZoneMotion zone = new ZoneMotion(room);
        zone.enter(Screen.HUNT, false, 0);
        assertFalse(zone.isMoving(1_000));
        assertEquals(148, zone.at(1_000).radius, 0);
        assertTrue(zone.isMoving(12_000));
        assertEquals(118, zone.at(15_000).radius, 0);
        assertFalse(zone.isMoving(15_000));
    }

    /** Menekan Radar tidak boleh mengulang penyusutan yang sudah berjalan. */
    @Test
    public void radarKeepsTheZoneMoving() {
        room.choose(GameMode.CLOSING_NET);
        ZoneMotion zone = new ZoneMotion(room);
        zone.enter(Screen.HUNT, false, 0);
        float before = zone.at(12_500).radius;
        zone.enter(Screen.WAVE, false, 12_500);
        assertEquals(before, zone.at(12_500).radius, 0);
    }

    @Test
    public void classicZoneNeverMoves() {
        room.choose(GameMode.CLASSIC);
        ZoneMotion zone = new ZoneMotion(room);
        for (Screen screen : new Screen[]{Screen.HUNT, Screen.WAVE, Screen.LAST, Screen.FREE}) {
            zone.enter(screen, false, 0);
            assertFalse(zone.isMoving(12_000));
            assertEquals(148, zone.at(20_000).radius, 0);
        }
    }
}
