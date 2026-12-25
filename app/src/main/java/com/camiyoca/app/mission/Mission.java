package com.camiyoca.app.mission;

import android.view.View;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.StringRes;

import com.camiyoca.app.R;
import com.camiyoca.app.ui.DesignLayout;
import com.camiyoca.app.ui.Effects;

import java.util.ArrayList;
import java.util.List;

/** Bagian yang sama di semua misi: pilihan, tombol periksa, dan teks status. */
public abstract class Mission {
    private static final int[] CHOICES = {
            R.id.pilihan_0, R.id.pilihan_1, R.id.pilihan_2,
            R.id.pilihan_3, R.id.pilihan_4, R.id.pilihan_5};
    private static final long SUCCESS_MS = 650;

    /** Layar yang menampung misi. */
    public interface Host {
        /** Aksi batal sendiri bila layar sudah berganti. */
        void later(long delayMs, Runnable action);

        void onMissionSolved();
    }

    protected DesignLayout view;
    protected final List<View> choices = new ArrayList<>();
    protected Host host;
    private TextView status;
    private TextView action;
    private View check;
    private boolean solved;

    public final void attach(DesignLayout view, Host host) {
        this.view = view;
        this.host = host;
        status = view.requireViewById(R.id.status_jawaban);
        action = view.requireViewById(R.id.aksi);
        check = view.requireViewById(R.id.btn_periksa);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        for (int id : CHOICES) {
            View choice = view.findViewById(id);
            if (choice == null) continue;
            int index = choices.size();
            choices.add(choice);
            choice.setOnClickListener(v -> {
                if (!solved) onPick(index);
            });
        }
        check.setOnClickListener(v -> {
            if (!solved) onCheck();
        });
        onAttach();
    }

    protected void onAttach() {
    }

    protected abstract void onPick(int index);

    protected abstract boolean isCorrect();

    @StringRes
    protected abstract int wrongMessage();

    protected void onCheck() {
        if (isCorrect()) succeed();
        else fail(wrongMessage());
    }

    protected final boolean isSolved() {
        return solved;
    }

    private void succeed() {
        solved = true;
        write(text(R.string.mission_done), R.color.success);
        setAction(R.string.mission_done_action);
        check.setEnabled(false);
        host.later(SUCCESS_MS, host::onMissionSolved);
    }

    protected final void say(@StringRes int message, Object... args) {
        write(text(message, args), R.color.ink_soft);
    }

    protected final void fail(@StringRes int message, Object... args) {
        write(text(message, args), R.color.error);
        Effects.shake(view, status);
    }

    protected final void setAction(@StringRes int label) {
        action.setText(label);
        check.setContentDescription(action.getText());
    }

    protected final void setInputsEnabled(boolean enabled) {
        for (View choice : choices) choice.setEnabled(enabled);
        check.setEnabled(enabled);
    }

    protected final void mark(int index, boolean on) {
        View choice = choices.get(index);
        choice.setSelected(on);
        choice.setBackgroundResource(on ? R.drawable.mark_selected : R.drawable.hotspot);
    }

    protected final void markCorrect(int index) {
        View choice = choices.get(index);
        choice.setSelected(true);
        choice.setBackgroundResource(R.drawable.mark_correct);
    }

    private void write(String message, @ColorRes int color) {
        status.setText(message);
        status.setTextColor(status.getContext().getColor(color));
    }

    private String text(@StringRes int id, Object... args) {
        return view.getResources().getString(id, args);
    }
}
