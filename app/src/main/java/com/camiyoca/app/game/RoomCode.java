package com.camiyoca.app.game;

/** Pemeriksaan kode room. Belum ada server, jadi dua kode contoh dari desain dipakai. */
public final class RoomCode {
    public static final int LENGTH = 4;
    public static final String OPEN = "KITA";
    public static final String FULL = "IKAN";

    public enum Result { OK, ROOM_FULL, NOT_FOUND, INCOMPLETE }

    private RoomCode() {
    }

    public static Result check(String code) {
        if (code.length() != LENGTH) return Result.INCOMPLETE;
        if (code.equals(OPEN)) return Result.OK;
        return code.equals(FULL) ? Result.ROOM_FULL : Result.NOT_FOUND;
    }
}
