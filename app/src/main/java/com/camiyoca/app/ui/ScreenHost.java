package com.camiyoca.app.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowMetrics;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

import androidx.annotation.LayoutRes;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.core.view.ViewCompat;

import com.camiyoca.app.R;

/** Wadah layar: menghitung skala desain, menjalankan transisi, dan menampilkan sheet. */
public final class ScreenHost extends FrameLayout {
    /** Ruang status bar dan home indicator yang sudah ada di desain. */
    private static final float DESIGN_STATUS = 47;
    private static final float DESIGN_NAVIGATION = 38;

    private static final PathInterpolator EASE = new PathInterpolator(.24f, .78f, .24f, 1f);
    private static final PathInterpolator EASE_IN = new PathInterpolator(.42f, 0f, .85f, .56f);

    private LayoutInflater inflater;
    private float offsetX, offsetY, sheetInset, designScale = 1f;

    private DesignLayout current;
    private View leaving;
    private Animator running;

    private View scrim;
    private DesignLayout sheet;

    public ScreenHost(Activity activity) {
        super(activity);
        setClipChildren(false);
        setBackgroundColor(activity.getColor(R.color.surface));
        updateMetrics(activity);
        ViewCompat.setOnApplyWindowInsetsListener(this, (view, insets) -> {
            avoidKeyboard(insets.toWindowInsets());
            return insets;
        });
    }

    /** Menghitung ulang skala, misalnya setelah jendela berubah ukuran. */
    void updateMetrics(Activity activity) {
        WindowMetrics metrics = activity.getWindowManager().getCurrentWindowMetrics();
        Rect bounds = metrics.getBounds();
        Insets bars = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        float scale = Math.min(
                bounds.width() / (float) DesignLayout.DESIGN_WIDTH,
                bounds.height() / (float) DesignLayout.DESIGN_HEIGHT);
        float extra = Math.max(0, bars.top / scale - DESIGN_STATUS)
                + Math.max(0, bars.bottom / scale - DESIGN_NAVIGATION);
        scale = Math.min(scale, bounds.height() / (DesignLayout.DESIGN_HEIGHT + extra));

        Configuration design = new Configuration(activity.getResources().getConfiguration());
        design.densityDpi = Math.max(1, (int) (scale * 160));
        scale = design.densityDpi / 160f;
        designScale = scale;
        Context scaled = new ContextThemeWrapper(
                activity.createConfigurationContext(design), R.style.Theme_CamiYoca);
        inflater = activity.getLayoutInflater().cloneInContext(scaled);

        offsetX = (bounds.width() - DesignLayout.DESIGN_WIDTH * scale) / 2;
        offsetY = Math.max(0, bars.top - DESIGN_STATUS * scale);
        sheetInset = Math.max(0, bars.bottom - DESIGN_NAVIGATION * scale);
    }

    public void setTransparentBackdrop(boolean transparent) {
        setBackgroundColor(transparent ? android.graphics.Color.TRANSPARENT : getContext().getColor(R.color.surface));
    }

    public float screenX(float designX) {
        return offsetX + designX * designScale;
    }

    public float screenY(float designY) {
        return offsetY + designY * designScale;
    }

    public float designScale() {
        return designScale;
    }

    DesignLayout inflate(@LayoutRes int layout) {
        DesignLayout view = (DesignLayout) inflater.inflate(layout, this, false);
        view.setOffset(offsetX, offsetY);
        return view;
    }

    void inflateInto(@LayoutRes int layout, DesignLayout parent) {
        inflater.inflate(layout, parent, true);
    }

    void present(DesignLayout next, Motion motion) {
        settle();
        removeSheet();
        DesignLayout old = current;
        current = next;
        setTranslationY(0);
        addView(next, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        if (old == null || motion == Motion.NONE) {
            if (old != null) removeView(old);
            return;
        }
        old.setFrozen(true);
        leaving = old;
        float width = getWidth(), height = getHeight();
        AnimatorSet set = new AnimatorSet();
        switch (motion) {
            case FORWARD:
            case BACK:
                float from = motion == Motion.FORWARD ? width : -width;
                set.playTogether(slideX(old, 0, -from), slideX(next, from, 0));
                set.setInterpolator(EASE);
                break;
            case UP:
                set.play(slideY(next, height, 0));
                set.setInterpolator(EASE);
                break;
            case DOWN:
                old.bringToFront();
                set.play(slideY(old, 0, height));
                set.setInterpolator(EASE_IN);
                break;
            default:
                set.play(ObjectAnimator.ofFloat(next, View.ALPHA, 0, 1));
                break;
        }
        if (motion == Motion.REVEAL) Effects.popArt(next, motion.ms + 110);
        run(set, motion.ms);
    }

    DesignLayout openSheet(@LayoutRes int layout, Runnable onDismiss) {
        settle();
        removeSheet();
        scrim = new View(getContext());
        scrim.setBackgroundResource(R.color.scrim);
        scrim.setContentDescription(getContext().getString(R.string.tutup));
        scrim.setOnClickListener(v -> onDismiss.run());
        addView(scrim, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        sheet = (DesignLayout) inflater.inflate(layout, this, false);
        sheet.setOffset(offsetX, 0);
        ViewGroup.LayoutParams size = sheet.getLayoutParams();
        int height = size.height + Math.round(sheetInset);
        addView(sheet, new LayoutParams(LayoutParams.MATCH_PARENT, height, Gravity.BOTTOM));
        sheet.setClickable(true);
        current.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        AnimatorSet set = new AnimatorSet();
        set.playTogether(ObjectAnimator.ofFloat(scrim, View.ALPHA, 0, 1), slideY(sheet, height, 0));
        set.setInterpolator(EASE);
        run(set, Motion.SHEET_IN_MS);
        return sheet;
    }

    boolean hasSheet() {
        return sheet != null;
    }

    void closeSheet() {
        if (sheet == null) return;
        settle();
        View panel = sheet, shade = scrim;
        sheet = null;
        scrim = null;
        shade.setClickable(false);
        current.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        AnimatorSet set = new AnimatorSet();
        set.playTogether(ObjectAnimator.ofFloat(shade, View.ALPHA, 1, 0),
                slideY(panel, 0, panel.getHeight()));
        set.setInterpolator(EASE_IN);
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                removeView(shade);
                removeView(panel);
            }
        });
        run(set, Motion.SHEET_OUT_MS);
    }

    private void removeSheet() {
        if (sheet == null) return;
        removeView(scrim);
        removeView(sheet);
        sheet = null;
        scrim = null;
    }

    private void run(AnimatorSet set, long ms) {
        set.setDuration(ms);
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (leaving != null) removeView(leaving);
                leaving = null;
                running = null;
            }
        });
        running = set;
        set.start();
    }

    /** Menuntaskan transisi yang masih berjalan sebelum layar berikutnya masuk. */
    private void settle() {
        if (running != null) running.end();
    }

    private static Animator slideX(View view, float from, float to) {
        view.setTranslationX(from);
        return ObjectAnimator.ofFloat(view, View.TRANSLATION_X, from, to);
    }

    private static Animator slideY(View view, float from, float to) {
        view.setTranslationY(from);
        return ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, from, to);
    }

    /** Menggeser layar ke atas secukupnya supaya kolom aktif tidak tertutup keyboard. */
    private void avoidKeyboard(WindowInsets insets) {
        int keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom;
        View focus = findFocus();
        float shift = 0;
        if (keyboard > 0 && focus != null && current != null) {
            Rect field = new Rect();
            focus.getDrawingRect(field);
            offsetDescendantRectToMyCoords(focus, field);
            float gap = current.dp(24);
            shift = Math.min(0, getHeight() - keyboard - gap - field.bottom);
        }
        animate().translationY(shift).setDuration(180).start();
    }
}
