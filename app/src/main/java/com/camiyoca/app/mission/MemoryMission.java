package com.camiyoca.app.mission;

import android.view.View;
import android.widget.TextView;

import com.camiyoca.app.R;

import java.util.Arrays;

/** Ingat urutan empat lampu, lalu ketuk ulang. */
final class MemoryMission extends Mission {
    private static final int[] PATTERN = {2, 0, 3, 1};
    private static final int[] SLOTS = {
            R.id.langkah_0, R.id.langkah_1, R.id.langkah_2, R.id.langkah_3};
    private static final long FIRST_MS = 250, STEP_MS = 700, LIT_MS = 500, END_MS = 3_020;

    private final int[] taps = new int[PATTERN.length];
    private int count;
    private boolean watched;

    @Override
    protected void onPick(int index) {
        if (!watched) {
            replay();
            return;
        }
        if (count == PATTERN.length) return;
        view.<TextView>requireViewById(SLOTS[count]).setText(String.valueOf(index + 1));
        taps[count++] = index;
        if (count == PATTERN.length) {
            setAction(R.string.memory_check);
            say(R.string.memory_check_hint);
        }
    }

    @Override
    protected void onCheck() {
        if (count < PATTERN.length) {
            replay();
            return;
        }
        super.onCheck();
        if (isSolved()) return;
        clear();
        setAction(R.string.memory_replay);
    }

    private void replay() {
        watched = true;
        clear();
        setInputsEnabled(false);
        setAction(R.string.memory_watch);
        say(R.string.memory_hint);
        for (int i = 0; i < PATTERN.length; i++) {
            int lamp = PATTERN[i];
            View button = choices.get(lamp);
            host.later(FIRST_MS + i * STEP_MS, () -> {
                button.setBackgroundResource(R.drawable.mark_lamp);
                say(R.string.memory_lamp, lamp + 1);
            });
            host.later(FIRST_MS + LIT_MS + i * STEP_MS,
                    () -> button.setBackgroundResource(R.drawable.hotspot));
        }
        host.later(END_MS, () -> {
            setInputsEnabled(true);
            setAction(R.string.memory_replay);
            say(R.string.memory_turn);
        });
    }

    private void clear() {
        count = 0;
        for (int slot : SLOTS) view.<TextView>requireViewById(slot).setText(R.string.memory_empty);
    }

    @Override
    protected boolean isCorrect() {
        return count == PATTERN.length && Arrays.equals(taps, PATTERN);
    }

    @Override
    protected int wrongMessage() {
        return R.string.memory_wrong;
    }
}
