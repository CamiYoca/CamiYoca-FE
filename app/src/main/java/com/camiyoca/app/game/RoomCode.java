package com.camiyoca.app.game;

import java.util.Locale;

public final class RoomCode {
    public static final int LENGTH = 4;

    private RoomCode() {}

    public static String parse(String raw) {
        if (raw == null) return null;
        String code = raw.trim();
        return code.matches("[a-zA-Z]{4}") ? code.toUpperCase(Locale.ROOT) : null;
    }
}
