package com.camiyoca.app.live;

import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.appcompat.view.ContextThemeWrapper;

import com.camiyoca.app.R;
import com.camiyoca.app.mission.Mission;
import com.camiyoca.app.mission.MissionType;
import com.camiyoca.app.ui.DesignLayout;

/** Keep the puzzle alive across location updates, without pausing the live round. */
final class LiveMission extends Dialog implements Mission.Host {
    final int id;
    private final Runnable solved;
    private final FrameLayout panel;
    private TextView timer;
    private String remaining;

    LiveMission(Context context, int id, String role, String status, String time, Runnable solved) {
        super(context, android.R.style.Theme_Material_Light_NoActionBar);
        this.id = id;
        this.solved = solved;
        this.remaining = time;
        panel = new FrameLayout(context);
        panel.setFitsSystemWindows(true);
        panel.setBackgroundResource(R.color.surface);
        setContentView(panel);
        Window window = getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        panel.addOnLayoutChangeListener((v, left, top, right, bottom, l, t, r, b) -> {
            if (timer == null && right > left && bottom > top) inflatePuzzle(role, status);
        });
    }

    private void inflatePuzzle(String role, String status) {
        int width = panel.getWidth() - panel.getPaddingLeft() - panel.getPaddingRight();
        int height = panel.getHeight() - panel.getPaddingTop() - panel.getPaddingBottom();
        Configuration config = new Configuration(getContext().getResources().getConfiguration());
        float scale = Math.min(width / (float) DesignLayout.DESIGN_WIDTH,
                height / (float) DesignLayout.DESIGN_HEIGHT);
        config.densityDpi = Math.max(1, (int) (scale * 160));
        Context scaled = new ContextThemeWrapper(getContext().createConfigurationContext(config),
                R.style.Theme_CamiYoca);
        LayoutInflater inflater = getLayoutInflater().cloneInContext(scaled);
        int layout = "ghost".equals(status) ? R.layout.screen_mission_spirit
                : "impostor".equals(role) ? R.layout.screen_mission_impostor : R.layout.screen_mission_crew;
        DesignLayout board = (DesignLayout) inflater.inflate(layout, panel, false);
        MissionType type = MissionType.values()[id - 1];
        inflater.inflate(type.layout, board, true);
        timer = board.requireViewById(R.id.jam_impostor);
        timer.setText(remaining);
        board.requireViewById(R.id.btn_kembali).setOnClickListener(v -> dismiss());
        type.create().attach(board, this);
        panel.addView(board, new FrameLayout.LayoutParams(Math.round(board.dp(DesignLayout.DESIGN_WIDTH)),
                Math.round(board.dp(DesignLayout.DESIGN_HEIGHT)), Gravity.CENTER));
    }

    void updateTime(String remaining) {
        this.remaining = remaining;
        if (timer != null) timer.setText(remaining);
    }

    @Override
    public void later(long delayMs, Runnable action) {
        panel.postDelayed(() -> {
            if (isShowing()) action.run();
        }, delayMs);
    }

    @Override
    public void onMissionSolved() {
        dismiss();
        solved.run();
    }
}
