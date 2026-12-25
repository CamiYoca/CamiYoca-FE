package com.camiyoca.app.mission;

import androidx.annotation.StringRes;

import com.camiyoca.app.R;

/** Misi dengan satu jawaban benar: sinyal, frekuensi, dan ikan yang berbeda. */
final class ChoiceMission extends Mission {
    private final int answer;
    @StringRes private final int wrong;
    private int selected = -1;

    ChoiceMission(int answer, @StringRes int wrong) {
        this.answer = answer;
        this.wrong = wrong;
    }

    @Override
    protected void onPick(int index) {
        if (selected >= 0) mark(selected, false);
        selected = index;
        mark(index, true);
        say(R.string.mission_choice_marked);
    }

    @Override
    protected boolean isCorrect() {
        return selected == answer;
    }

    @Override
    protected int wrongMessage() {
        return wrong;
    }
}
