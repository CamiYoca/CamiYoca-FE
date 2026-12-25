package com.camiyoca.app.game;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.camiyoca.app.R;

/** Enam pemain di room. Urutannya sama dengan atribut person di layout. */
public enum Player {
    YOU(R.string.you, R.drawable.nama_pemain_kamu),
    NAYA(R.string.player_naya, R.drawable.nama_pemain_naya),
    RAKA(R.string.player_raka, R.drawable.nama_pemain_raka),
    MIRA(R.string.player_mira, R.drawable.nama_pemain_mira),
    DITO(R.string.player_dito, R.drawable.nama_pemain_dito),
    SARI(R.string.player_sari, R.drawable.nama_pemain_sari);

    private static final int[] AVATARS = {
            R.drawable.avatar_pelaut, R.drawable.avatar_melati, R.drawable.avatar_kilat,
            R.drawable.avatar_pita, R.drawable.avatar_topi, R.drawable.avatar_raja};
    private static final int[] PINS = {
            R.drawable.pin_0, R.drawable.pin_1, R.drawable.pin_2,
            R.drawable.pin_3, R.drawable.pin_4, R.drawable.pin_5};

    @StringRes public final int label;
    @DrawableRes public final int title;

    Player(int label, int title) {
        this.label = label;
        this.title = title;
    }

    @DrawableRes
    public static int avatar(int index) {
        return AVATARS[index];
    }

    @DrawableRes
    public static int pin(int index) {
        return PINS[index];
    }
}
