package com.camiyoca.app.mission;

import com.camiyoca.app.R;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.WireView;

/** Hubungkan ujung kiri dan kanan yang hurufnya sama. */
final class WireMission extends Mission {
    /** Huruf tiap ujung: kiri 0-2, kanan 3-5. */
    private static final String ENDS = "ABCCAB";
    private static final int[] COLORS = {R.color.wire_a, R.color.wire_b, R.color.wire_c};

    private final boolean[] connected = new boolean[ENDS.length()];
    private WireView wires;
    private int held = -1;
    private int pairs;

    @Override
    protected void onAttach() {
        wires = new WireView(view.getContext());
        view.addAt(wires, view.indexOfChild(choices.get(0)), 0, 0,
                DesignLayout.DESIGN_WIDTH, DesignLayout.DESIGN_HEIGHT);
    }

    @Override
    protected void onPick(int index) {
        if (connected[index]) return;
        if (held < 0 || held / 3 == index / 3) {
            if (held >= 0) mark(held, false);
            held = index;
            mark(index, true);
            say(R.string.wire_pick_other, String.valueOf(ENDS.charAt(index)));
            return;
        }
        int other = held;
        held = -1;
        if (ENDS.charAt(other) != ENDS.charAt(index)) {
            mark(other, false);
            fail(R.string.wire_mismatch);
            return;
        }
        connected[other] = connected[index] = true;
        markCorrect(other);
        markCorrect(index);
        pairs++;
        int left = Math.min(other, index), right = Math.max(other, index) - 3;
        wires.connect(left, right, view.getContext().getColor(COLORS[left]));
        say(R.string.wire_progress, pairs);
    }

    @Override
    protected boolean isCorrect() {
        return pairs == 3;
    }

    @Override
    protected int wrongMessage() {
        return R.string.wire_incomplete;
    }
}
