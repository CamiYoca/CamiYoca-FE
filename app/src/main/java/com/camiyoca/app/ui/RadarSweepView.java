package com.camiyoca.app.ui;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Sapuan Radar yang berputar satu kali tiap 1,5 detik. */
public final class RadarSweepView extends View {
    private static final float RADIUS = 94;

    private final Paint trail = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint beam = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wide = new Path();
    private final Path narrow = new Path();

    public RadarSweepView(Context context, AttributeSet attrs) {
        super(context, attrs);
        trail.setColor(0x161763F9);
        glow.setColor(0x2D1763F9);
        beam.setColor(0xFF186AFB);
        beam.setStrokeWidth(2);
        wide.moveTo(0, 0);
        wide.lineTo(-88, -33);
        wide.quadTo(-66, -94, 0, -94);
        wide.close();
        narrow.moveTo(0, 0);
        narrow.lineTo(-58, -74);
        narrow.quadTo(-36, -94, 0, -94);
        narrow.close();

        ObjectAnimator turn = ObjectAnimator.ofFloat(this, View.ROTATION, 0, 360);
        turn.setDuration(1500);
        turn.setInterpolator(new LinearInterpolator());
        turn.setRepeatCount(ValueAnimator.INFINITE);
        Effects.startWhileAttached(this, turn);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        float scale = getWidth() / (2 * RADIUS);
        canvas.scale(scale, scale);
        canvas.drawPath(wide, trail);
        canvas.drawPath(narrow, glow);
        canvas.drawLine(0, 0, 0, -RADIUS, beam);
    }
}
