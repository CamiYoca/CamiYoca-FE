package com.camiyoca.app.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.Keyframe;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.util.Property;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;

import com.camiyoca.app.R;

/** Animasi kecil di dalam layar. Semuanya mengikuti pengaturan animasi perangkat. */
public final class Effects {
    private Effects() {
    }

    /** Ledakan komik di belakang avatar, teksnya menyusul, dan ikan yang kena tag berputar masuk. */
    public static void burst(DesignLayout screen) {
        for (View part : screen.group("burst")) {
            screen.setPivot(part, 195, 374);
            burst(part, 0);
        }
        for (View part : screen.group("burst_text")) {
            screen.setPivot(part, 195, 547);
            burst(part, 100);
        }
        View fish = screen.findViewById(R.id.ikan_tag);
        if (fish != null) tagged(fish);
    }

    private static void burst(View view, long delay) {
        play(view, 285, delay,
                frames(View.SCALE_X, .64f, 1.055f, .69f, 1),
                frames(View.SCALE_Y, .64f, 1.055f, .69f, 1),
                frames(View.ALPHA, 0, 1, .69f, 1));
    }

    private static void tagged(View fish) {
        play(fish, 320, 0,
                frames(View.SCALE_X, .56f, 1.08f, .62f, 1),
                frames(View.SCALE_Y, .56f, 1.08f, .62f, 1),
                frames(View.ROTATION, -20, 5, .62f, 0));
    }

    /** Gambar utama layar membesar sekali saat hasil dibuka. */
    static void popArt(DesignLayout screen, long ms) {
        for (View art : screen.group("art")) {
            play(art, ms, 0,
                    frames(View.SCALE_X, .84f, 1.035f, .7f, 1),
                    frames(View.SCALE_Y, .84f, 1.035f, .7f, 1),
                    frames(View.ALPHA, 0, 1, .7f, 1));
        }
    }

    /** Kartu kabar turun dari atas. */
    public static void dropIn(DesignLayout screen, Iterable<View> views) {
        for (View view : views) {
            play(view, 240, 0,
                    PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, -screen.dp(12), 0),
                    PropertyValuesHolder.ofFloat(View.ALPHA, 0, 1));
        }
    }

    public static void fadeIn(Iterable<View> views) {
        for (View view : views) {
            play(view, 165, 0, PropertyValuesHolder.ofFloat(View.ALPHA, 0, 1));
        }
    }

    /** Angka hitung mundur berdenyut tiap detik. */
    public static void pulse(View view) {
        play(view, 210, 0,
                frames(View.SCALE_X, .75f, 1.08f, .7f, 1),
                frames(View.SCALE_Y, .75f, 1.08f, .7f, 1),
                frames(View.ALPHA, .5f, 1, .7f, 1));
    }

    /** Teks bergetar saat jawaban salah. */
    public static void shake(DesignLayout screen, View view) {
        play(view, 170, 0,
                frames(View.TRANSLATION_X, -screen.dp(4), screen.dp(5), .5f, 0));
    }

    /** Angka roda bergeser dari arah panah yang ditekan. */
    public static void roll(DesignLayout screen, View view, boolean up) {
        play(view, 160, 0, PropertyValuesHolder.ofFloat(
                View.TRANSLATION_Y, screen.dp(up ? 7 : -7), 0));
    }

    /** Ikan yang dipilih saat voting melompat kecil. */
    public static void hop(DesignLayout screen, View view) {
        play(view, 240, 0,
                frames(View.TRANSLATION_Y, 0, -screen.dp(5), .5f, 0),
                frames(View.ROTATION, 0, -5, .5f, 0));
    }

    /** Panah arah kembali terus bergerak sampai layar diganti. */
    public static void bounce(DesignLayout screen, View view) {
        ObjectAnimator animator = ObjectAnimator.ofFloat(
                view, View.TRANSLATION_Y, 0, -screen.dp(5), 0);
        animator.setDuration(940);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        startWhileAttached(view, animator);
    }

    static void startWhileAttached(View view, ObjectAnimator animator) {
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                if (ValueAnimator.areAnimatorsEnabled()) animator.start();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                animator.cancel();
            }
        });
        if (view.isAttachedToWindow() && ValueAnimator.areAnimatorsEnabled()) animator.start();
    }

    /** Topeng Impostor terangkat, lalu ikan pemilik peran dan namanya muncul. */
    public static void unmask(DesignLayout screen, ImageView mask, View avatar, View name, View note) {
        mask.setImageResource(R.drawable.art_impostor);
        play(avatar, 310, 460,
                frames(View.SCALE_X, .54f, 1.08f, .74f, 1),
                frames(View.SCALE_Y, .54f, 1.08f, .74f, 1),
                frames(View.ALPHA, 0, 1, .74f, 1));
        play(name, 300, 570,
                frames(View.SCALE_X, .74f, 1.07f, .7f, 1),
                frames(View.SCALE_Y, .74f, 1.07f, .7f, 1),
                frames(View.ALPHA, 0, 1, .7f, 1));
        play(note, 170, 690, PropertyValuesHolder.ofFloat(View.ALPHA, 0, 1));
        ObjectAnimator lift = play(mask, 580, 0,
                frames(View.SCALE_X, .88f, 1.08f, .63f, .6f),
                frames(View.SCALE_Y, .88f, 1.08f, .63f, .6f),
                frames(View.TRANSLATION_Y, 0, 0, .63f, -screen.dp(35)),
                frames(View.ALPHA, 1, 1, .63f, 0));
        lift.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                screen.removeView(mask);
            }
        });
    }

    private static PropertyValuesHolder frames(
            Property<View, Float> property, float from, float peak, float at, float to) {
        return PropertyValuesHolder.ofKeyframe(property,
                Keyframe.ofFloat(0, from), Keyframe.ofFloat(at, peak), Keyframe.ofFloat(1, to));
    }

    private static ObjectAnimator play(View view, long ms, long delay, PropertyValuesHolder... values) {
        ObjectAnimator animator = ObjectAnimator.ofPropertyValuesHolder(view, values);
        animator.setDuration(ms);
        animator.setInterpolator(new DecelerateInterpolator());
        if (delay > 0 && ValueAnimator.areAnimatorsEnabled()) {
            // Tahan bingkai pertama selama jeda supaya elemen tidak terlihat lebih dulu.
            animator.setCurrentFraction(0);
            animator.setStartDelay(delay);
        }
        animator.start();
        return animator;
    }
}
