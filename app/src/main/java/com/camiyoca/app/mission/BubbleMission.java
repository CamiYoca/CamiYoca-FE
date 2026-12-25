package com.camiyoca.app.mission;

import com.camiyoca.app.R;

/** Pecahkan gelembung dari angka terkecil. */
final class BubbleMission extends Mission {
    /** Angka di tiap gelembung sesuai urutan pilihan. */
    private static final int[] NUMBERS = {4, 2, 3, 1, 5};

    private int popped;

    @Override
    protected void onPick(int index) {
        if (NUMBERS[index] != popped + 1) {
            fail(R.string.bubble_first, popped + 1);
            return;
        }
        popped++;
        choices.get(index).setBackgroundResource(R.drawable.mark_popped);
        choices.get(index).setEnabled(false);
        if (popped == NUMBERS.length) say(R.string.bubble_all);
        else say(R.string.bubble_next, popped + 1);
    }

    @Override
    protected boolean isCorrect() {
        return popped == NUMBERS.length;
    }

    @Override
    protected int wrongMessage() {
        return R.string.bubble_wrong;
    }
}
