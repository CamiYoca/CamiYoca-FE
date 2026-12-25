package com.camiyoca.app.game;

import java.util.Random;

/** Membagikan satu avatar ikan yang berbeda untuk tiap pemain selama room berjalan. */
public final class Seats {
    public static final int MAX_PLAYERS = 6;

    private Seats() {
    }

    public static int[] deal(int players, Random random) {
        if (players < 0 || players > MAX_PLAYERS) {
            throw new IllegalArgumentException("Room berisi paling banyak " + MAX_PLAYERS + " pemain");
        }
        int[] pool = shuffled(MAX_PLAYERS, random);
        int[] seats = new int[players];
        System.arraycopy(pool, 0, seats, 0, players);
        return seats;
    }

    static int[] shuffled(int size, Random random) {
        int[] values = new int[size];
        for (int i = 0; i < size; i++) values[i] = i;
        for (int i = size - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int held = values[i];
            values[i] = values[j];
            values[j] = held;
        }
        return values;
    }
}
