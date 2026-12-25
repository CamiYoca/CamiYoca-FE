package com.camiyoca.app.ui;

/** Jenis perpindahan layar beserta lamanya. */
public enum Motion {
    NONE(0),
    FORWARD(260),
    BACK(260),
    UP(270),
    DOWN(230),
    UPDATE(180),
    FADE(190),
    REVEAL(240);

    public static final long SHEET_IN_MS = 290;
    public static final long SHEET_OUT_MS = 220;

    final long ms;

    Motion(long ms) {
        this.ms = ms;
    }
}
