package com.camiyoca.app.impostor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Membagikan 5 dari 10 misi untuk tiap Kru. Tidak ada dua Kru dengan susunan yang sama. */
public final class MissionDealer {
    public static final int CREW = 5;
    public static final int PER_CREW = 5;
    public static final int MISSIONS = 10;

    private MissionDealer() {
    }

    public static List<List<Integer>> deal(Random random) {
        Set<Set<Integer>> taken = new HashSet<>();
        List<List<Integer>> decks = new ArrayList<>();
        for (int crew = 0; crew < CREW; crew++) {
            List<Integer> pool = new ArrayList<>();
            for (int i = 0; i < MISSIONS; i++) pool.add(i);
            Collections.shuffle(pool, random);
            while (!taken.add(new HashSet<>(pool.subList(0, PER_CREW)))) {
                Collections.rotate(pool, -1);
            }
            decks.add(new ArrayList<>(pool.subList(0, PER_CREW)));
        }
        return decks;
    }
}
