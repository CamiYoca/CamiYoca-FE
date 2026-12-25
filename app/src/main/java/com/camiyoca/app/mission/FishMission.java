package com.camiyoca.app.mission;

import com.camiyoca.app.R;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Pilih tiga ikan berbadan biru. */
final class FishMission extends Mission {
    private static final Set<Integer> BLUE = new HashSet<>(Arrays.asList(0, 4, 5));

    private final Set<Integer> caught = new HashSet<>();

    @Override
    protected void onPick(int index) {
        if (!caught.remove(index)) {
            if (caught.size() == BLUE.size()) {
                fail(R.string.fish_limit);
                return;
            }
            caught.add(index);
        }
        mark(index, caught.contains(index));
        say(R.string.fish_progress, caught.size());
    }

    @Override
    protected boolean isCorrect() {
        return caught.equals(BLUE);
    }

    @Override
    protected int wrongMessage() {
        return R.string.fish_wrong;
    }
}
