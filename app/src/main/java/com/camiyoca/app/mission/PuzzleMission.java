package com.camiyoca.app.mission;

import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import com.camiyoca.app.R;

/** Tukar dua potongan sampai gambar utuh. */
final class PuzzleMission extends Mission {
    private static final int[] PIECES = {
            R.id.potongan_0, R.id.potongan_1, R.id.potongan_2, R.id.potongan_3};

    private final int[] order = {2, 0, 3, 1};
    private int held = -1;

    @Override
    protected void onPick(int index) {
        if (held < 0) {
            held = index;
            mark(index, true);
            say(R.string.puzzle_second);
            return;
        }
        int other = held;
        held = -1;
        mark(other, false);
        int number = order[index];
        order[index] = order[other];
        order[other] = number;
        ImageView a = view.requireViewById(PIECES[index]), b = view.requireViewById(PIECES[other]);
        Drawable image = a.getDrawable();
        a.setImageDrawable(b.getDrawable());
        b.setImageDrawable(image);
        say(R.string.puzzle_check);
    }

    @Override
    protected boolean isCorrect() {
        for (int i = 0; i < order.length; i++) {
            if (order[i] != i) return false;
        }
        return true;
    }

    @Override
    protected int wrongMessage() {
        return R.string.puzzle_wrong;
    }
}
