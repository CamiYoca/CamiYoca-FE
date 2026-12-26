package com.camiyoca.app.ui;

import android.app.ActivityOptions;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.annotation.IdRes;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;

import com.camiyoca.app.CamiYocaApp;
import com.camiyoca.app.R;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Dasar tiap activity: satu activity memegang beberapa layar, mengurus transisi,
 * hitungan waktu layar, tombol kembali, dan sheet.
 */
public abstract class ScreenActivity extends AppCompatActivity {
    private static final long TICK_MS = 50;
    private static final long FRAME_MS = 16;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = this::tick;

    private ScreenHost host;
    private DesignLayout view;
    private Screen screen;
    private long deadline;
    private int serial;
    private boolean started;
    private Held held;

    /** Data untuk bindText, bindVisible, dan avatar. */
    protected abstract ScreenData data();

    /** Memasang tombol dan isi dinamis setelah layout dibuat. */
    protected abstract void onShow(Screen screen, DesignLayout view, boolean resumed);

    /** Tombol kembali. Mengembalikan false bila activity boleh ditutup. */
    protected abstract boolean onBack(Screen screen);

    /** Dipanggil tepat satu kali saat waktu layar habis. */
    protected void onTimeout(Screen screen) {
    }

    /** Pembaruan berkala. leftMs bernilai 0 untuk layar tanpa batas waktu. */
    protected void onTick(Screen screen, DesignLayout view, long now, long leftMs) {
    }

    /** true bila layar tanpa batas waktu tetap memerlukan onTick. */
    protected boolean needsTicks(Screen screen) {
        return false;
    }

    /** true selama ada gerakan yang harus mulus. */
    protected boolean isMoving() {
        return false;
    }

    protected long durationOf(Screen screen) {
        return screen.durationMs;
    }

    protected View createBackdrop(Bundle state) {
        return null;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        SystemBarStyle bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT);
        EdgeToEdge.enable(this, bars, bars);
        getWindow().setNavigationBarContrastEnforced(false);
        host = new ScreenHost(this);
        View backdrop = createBackdrop(state);
        if (backdrop != null) {
            android.widget.FrameLayout root = new android.widget.FrameLayout(this);
            root.setBackgroundColor(getColor(R.color.surface));
            root.addView(backdrop, new android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT));
            root.addView(host, new android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT));
            setContentView(root);
        } else {
            setContentView(host);
        }
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (host.hasSheet()) closeSheet();
                else if (screen == null || !onBack(screen)) finish();
            }
        });
    }

    protected final ScreenHost screenHost() {
        return host;
    }

    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        tick();
    }

    @Override
    protected void onStop() {
        started = false;
        handler.removeCallbacks(ticker);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration config) {
        super.onConfigurationChanged(config);
        if (host.hasSheet()) closeSheet();
        host.updateMetrics(this);
        if (screen != null) enter(screen, Motion.NONE, deadline, true);
    }

    protected final CamiYocaApp app() {
        return (CamiYocaApp) getApplication();
    }

    protected static long now() {
        return SystemClock.elapsedRealtime();
    }

    protected final Screen screen() {
        return screen;
    }

    protected final DesignLayout view() {
        return view;
    }

    protected final void show(Screen next, Motion motion) {
        long length = durationOf(next);
        held = null;
        enter(next, motion, length == 0 ? 0 : now() + length, false);
    }

    /** Membuka layar di atas layar sekarang. Kembali dengan returnToHeld. */
    protected final void showOver(Screen next, Motion motion) {
        Held under = new Held(screen, deadline, now());
        show(next, motion);
        held = under;
    }

    protected final void returnToHeld(Motion motion) {
        Held under = held;
        held = null;
        long now = now();
        if (under.expired(now)) {
            screen = under.screen;
            onTimeout(under.screen);
        } else {
            enter(under.screen, motion, under.deadlineAt(now), true);
        }
    }

    private void enter(Screen next, Motion motion, long until, boolean resumed) {
        int turn = ++serial;
        screen = next;
        deadline = until;
        view = createView(next);
        view.bind(data());
        onShow(next, view, resumed);
        if (turn != serial) return;
        nameScreen();
        host.present(view, motion);
        tick();
    }

    /** Layar misi menambahkan papan permainan ke layout kepala. */
    protected DesignLayout createView(Screen next) {
        return host.inflate(next.layout);
    }

    protected final void addBoard(@LayoutRes int layout, DesignLayout parent) {
        host.inflateInto(layout, parent);
    }

    /** Pembaca layar menyebut judul setiap kali layar berganti. */
    private void nameScreen() {
        for (int i = 0; i < view.getChildCount(); i++) {
            View child = view.getChildAt(i);
            if (child.isAccessibilityHeading() && child.getContentDescription() != null) {
                ViewCompat.setAccessibilityPaneTitle(view, child.getContentDescription());
                return;
            }
        }
    }

    protected final void setDeadline(long until) {
        deadline = until;
    }

    /** Menjalankan aksi hanya bila layar belum berganti. */
    protected final void later(long delayMs, Runnable action) {
        int turn = serial;
        handler.postDelayed(() -> {
            if (turn == serial && !isDestroyed()) action.run();
        }, delayMs);
    }

    protected final DesignLayout openSheet(@LayoutRes int layout) {
        held = new Held(screen, deadline, now());
        deadline = 0;
        handler.removeCallbacks(ticker);
        onSheet(true);
        return host.openSheet(layout, this::closeSheet);
    }

    protected final void closeSheet() {
        Held under = held;
        held = null;
        host.closeSheet();
        long now = now();
        if (under.expired(now)) {
            onTimeout(under.screen);
        } else {
            deadline = under.deadlineAt(now);
            onSheet(false);
            tick();
        }
    }

    /** Dipanggil saat sheet menutupi layar, lalu saat layar dilanjutkan. */
    protected void onSheet(boolean open) {
    }

    protected final boolean hasSheet() {
        return host.hasSheet();
    }

    private void tick() {
        handler.removeCallbacks(ticker);
        if (!started || screen == null || host.hasSheet()) return;
        if (deadline == 0 && !needsTicks(screen)) return;
        int turn = serial;
        long now = now();
        long left = deadline == 0 ? 0 : Math.max(0, deadline - now);
        onTick(screen, view, now, left);
        if (turn != serial) return;
        if (deadline != 0 && left == 0) {
            deadline = 0;
            onTimeout(screen);
            return;
        }
        handler.postDelayed(ticker, isMoving() ? FRAME_MS : TICK_MS);
    }

    protected final <T extends View> T find(@IdRes int id) {
        return view.findViewById(id);
    }

    protected final void click(@IdRes int id, Runnable action) {
        view.requireViewById(id).setOnClickListener(v -> action.run());
    }

    protected final void click(View parent, @IdRes int id, Runnable action) {
        parent.requireViewById(id).setOnClickListener(v -> action.run());
    }

    protected final void setText(@IdRes int id, CharSequence text) {
        TextView label = view.findViewById(id);
        if (label != null && !text.toString().contentEquals(label.getText())) label.setText(text);
    }

    protected final void openFrom(Class<? extends ScreenActivity> target) {
        startActivity(new Intent(this, target), fade());
        finish();
    }

    protected final Bundle fade() {
        return ActivityOptions.makeCustomAnimation(
                this, android.R.anim.fade_in, android.R.anim.fade_out).toBundle();
    }

    /** Mengerjakan tugas berat di latar, lalu memakai hasilnya bila layar belum berganti. */
    protected final <T> void inBackground(Supplier<T> work, Consumer<T> then) {
        int turn = serial;
        app().background().execute(() -> {
            T result = work.get();
            handler.post(() -> {
                if (turn == serial && !isDestroyed()) then.accept(result);
            });
        });
    }
}
