package com.camiyoca.app.game;

import androidx.annotation.StringRes;

import com.camiyoca.app.R;

/** Jarak tag yang dapat dipilih host. */
public enum TagRange {
    NEAR(R.string.range_near),
    MID(R.string.range_mid),
    FAR(R.string.range_far);

    @StringRes public final int label;

    TagRange(int label) {
        this.label = label;
    }
}
