package com.camiyoca.app.mission;

import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;

import com.camiyoca.app.R;

/** Hentikan jarum saat berada di area hijau. Satu putaran 3,6 detik. */
final class GaugeMission extends Mission {
    private static final long TURN_MS = 3_600;
    private static final float GREEN_FROM = 25, GREEN_TO = 80;

    private final long startedAt = SystemClock.elapsedRealtime();
    private View needle;

    @Override
    protected void onAttach() {
        needle = view.requireViewById(R.id.jarum_kalibrasi);
        Choreographer.FrameCallback frame = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long time) {
                if (isSolved() || !needle.isAttachedToWindow()) return;
                needle.setRotation(angle());
                Choreographer.getInstance().postFrameCallback(this);
            }
        };
        needle.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                Choreographer.getInstance().postFrameCallback(frame);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                Choreographer.getInstance().removeFrameCallback(frame);
            }
        });
    }

    private float angle() {
        return (SystemClock.elapsedRealtime() - startedAt) % TURN_MS * 360f / TURN_MS;
    }

    @Override
    protected void onPick(int index) {
        // Misi ini hanya memakai satu tombol.
    }

    /** Sudut dibaca dari jarum yang terlihat, bukan dihitung ulang setelah ketukan. */
    @Override
    protected boolean isCorrect() {
        return needle.getRotation() >= GREEN_FROM && needle.getRotation() <= GREEN_TO;
    }

    @Override
    protected int wrongMessage() {
        return R.string.gauge_wrong;
    }
}
