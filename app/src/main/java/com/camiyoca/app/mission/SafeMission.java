package com.camiyoca.app.mission;

import android.widget.TextView;

import com.camiyoca.app.R;
import com.camiyoca.app.ui.Effects;

import java.util.Arrays;

/** Putar tiga roda sampai sama dengan kode. */
final class SafeMission extends Mission {
    private static final int[] CODE = {4, 1, 7};
    private static final int[] WHEELS = {R.id.roda_0, R.id.roda_1, R.id.roda_2};

    private final int[] digits = {3, 0, 8};

    /** Pilihan genap menambah angka, pilihan ganjil mengurangi. */
    @Override
    protected void onPick(int index) {
        int wheel = index / 2;
        boolean up = index % 2 == 0;
        digits[wheel] = (digits[wheel] + (up ? 1 : 9)) % 10;
        TextView label = view.requireViewById(WHEELS[wheel]);
        label.setText(String.valueOf(digits[wheel]));
        Effects.roll(view, label, up);
        say(R.string.safe_code, digits[0], digits[1], digits[2]);
    }

    @Override
    protected boolean isCorrect() {
        return Arrays.equals(digits, CODE);
    }

    @Override
    protected int wrongMessage() {
        return R.string.safe_wrong;
    }
}
