package com.camiyoca.app.impostor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public class MissionDealerTest {
    @Test
    public void everyCrewGetsFiveMissionsWithoutRepeats() {
        for (int seed = 0; seed < 500; seed++) {
            List<List<Integer>> decks = MissionDealer.deal(new Random(seed));
            assertEquals(5, decks.size());
            Set<Set<Integer>> combinations = new HashSet<>();
            for (List<Integer> deck : decks) {
                assertEquals(5, deck.size());
                Set<Integer> missions = new HashSet<>(deck);
                assertEquals(5, missions.size());
                for (int mission : missions) assertTrue(mission >= 0 && mission < 10);
                assertTrue("Susunan misi sama", combinations.add(missions));
            }
        }
    }
}
