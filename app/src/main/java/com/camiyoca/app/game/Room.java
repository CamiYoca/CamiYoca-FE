package com.camiyoca.app.game;

import java.util.Random;

/** Pengaturan room yang sedang dibuka: mode, jarak tag, zona, dan kursi pemain. */
public final class Room {
    private final Random random = new Random();

    public GameMode mode = GameMode.CLOSING_NET;
    public TagRange tagRange = TagRange.MID;
    public Zone zone = new Zone();
    public String code = "";
    public boolean host = true;
    public boolean shuffled;
    public boolean swapRoles;
    /** Host mulai sebagai Hunter, lalu bergantian tiap ronde. */
    public boolean hostHunts = true;

    private int[] seats;

    /** Dipanggil saat pemain memilih Buat room atau Gabung room. */
    public void open(boolean asHost) {
        host = asHost;
        code = "";
        swapRoles = false;
        hostHunts = true;
        leaveSeats();
    }

    public void choose(GameMode chosen) {
        mode = chosen;
        shuffled = false;
    }

    /** Shuffle selalu memberi mode yang berbeda dari mode sekarang. */
    public void shuffleMode() {
        GameMode[] all = GameMode.values();
        int next = random.nextInt(all.length - 1);
        if (next >= mode.ordinal()) next++;
        mode = all[next];
        shuffled = true;
    }

    /** Kursi dibagikan sekali saat lobi dibuka dan tidak berubah sampai room ditutup. */
    public void takeSeats() {
        if (seats == null) seats = Seats.deal(Seats.MAX_PLAYERS, random);
    }

    public void leaveSeats() {
        seats = null;
    }

    /** Nomor avatar untuk pemain 0-5. */
    public int avatarOf(int player) {
        return seats == null ? player : seats[player];
    }

    public boolean startsAsHunter() {
        return host && hostHunts;
    }

    public void swapStarter() {
        hostHunts = !hostHunts;
    }
}
