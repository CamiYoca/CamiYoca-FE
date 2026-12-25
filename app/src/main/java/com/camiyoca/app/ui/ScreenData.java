package com.camiyoca.app.ui;

/** Sumber nilai untuk atribut bindText dan bindVisible di layout. */
public interface ScreenData {
    CharSequence text(String key);

    boolean flag(String key);

    /** Nomor avatar milik pemain 0-5 di room yang sedang dibuka. */
    int avatarOf(int player);
}
