package com.camiyoca.app.game;

import androidx.annotation.StringRes;

import com.camiyoca.app.R;

/** Tujuh mode kejar-kejaran. Impostor punya alur sendiri di paket impostor. */
public enum GameMode {
    CLASSIC(R.string.mode_classic, R.string.rule_classic, R.string.end_tagged),
    INFECTION(R.string.mode_infection, R.string.rule_infection, R.string.end_infected),
    FREEZE_TAG(R.string.mode_freeze_tag, R.string.rule_freeze_tag, R.string.end_frozen),
    CLOSING_NET(R.string.mode_closing_net, R.string.rule_closing_net, R.string.end_tagged),
    BATTLE_ROYALE(R.string.mode_battle_royale, R.string.rule_battle_royale, R.string.end_tagged),
    VIP_ESCORT(R.string.mode_vip_escort, R.string.rule_vip_escort, R.string.end_vip),
    BLACKOUT(R.string.mode_blackout, R.string.rule_blackout, R.string.end_tagged);

    @StringRes public final int label;
    @StringRes public final int rule;
    @StringRes public final int endReason;

    GameMode(int label, int rule, int endReason) {
        this.label = label;
        this.rule = rule;
        this.endReason = endReason;
    }

    /** Blackout adalah satu-satunya mode tanpa Radar. */
    public boolean hasRadar() {
        return this != BLACKOUT;
    }

    /** Zona hanya bergerak di Closing Net dan Battle Royale. */
    public boolean zoneMoves() {
        return this == CLOSING_NET || this == BATTLE_ROYALE;
    }
}
