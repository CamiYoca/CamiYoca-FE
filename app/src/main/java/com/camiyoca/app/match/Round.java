package com.camiyoca.app.match;

import androidx.annotation.StringRes;

import com.camiyoca.app.R;
import com.camiyoca.app.game.Player;
import com.camiyoca.app.game.RadarTimer;

/** Keadaan satu ronde kejar-kejaran dari sudut pandang pemain ini. */
public final class Round {
    public final RadarTimer radar = new RadarTimer();

    /** Peran sekarang. Bisa berubah karena Tukar peran atau Infection. */
    public boolean hunter;
    /** Hunter awal yang tercatat di layar hasil. */
    public boolean youStartedHunting;
    /** Runner terakhir yang dikejar. */
    public Player opponent = Player.RAKA;
    public int myTags;
    /** Batas akhir ronde pada jam perangkat, 0 bila belum dimulai. */
    public long endsAt;
    private boolean closed;
    private int shownSeconds = Integer.MAX_VALUE;

    @StringRes public int selfFate = R.string.fate_escaped;
    @StringRes public int friendFate = R.string.fate_escaped;
    @StringRes public int firstFate = R.string.fate_out;
    @StringRes public int restFate = R.string.fate_out;
    /** Lama ronde dalam detik untuk layar Hunter menang. */
    public int playedSeconds = 9 * 60 + 24;

    public Round(boolean asHunter) {
        setHunter(asHunter);
        youStartedHunting = asHunter;
    }

    public void setHunter(boolean asHunter) {
        hunter = asHunter;
    }

    /** Tiap layar punya jam awal dari desain. Jam yang terlihat pemain tidak pernah bertambah lagi. */
    public int capClock(int seconds) {
        shownSeconds = Math.min(shownSeconds, seconds);
        return shownSeconds;
    }

    /** Menutup ronde sekali saja supaya statistik tidak terhitung ganda. */
    public boolean close() {
        if (closed) return false;
        closed = true;
        return true;
    }

    /** Menang bila sisi pemain menang dan ia sendiri tidak tereliminasi. */
    public boolean isWon(boolean hunterSideWon) {
        boolean eliminated = selfFate == R.string.fate_out || selfFate == R.string.fate_zone;
        return hunter == hunterSideWon && !eliminated;
    }
}
