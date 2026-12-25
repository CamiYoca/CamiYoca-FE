package com.camiyoca.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Kabel yang sudah tersambung pada misi Sambungkan kabel. */
public final class WireView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Path> wires = new ArrayList<>();
    private final List<Integer> colors = new ArrayList<>();
    private final float unit;

    public WireView(Context context) {
        super(context);
        unit = getResources().getDisplayMetrics().density;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(7 * unit);
    }

    /** Baris 0-2 di kiri disambung ke baris 0-2 di kanan. */
    public void connect(int left, int right, int color) {
        float from = (440 + 77 * left) * unit, to = (440 + 77 * right) * unit;
        Path wire = new Path();
        wire.moveTo(157 * unit, from);
        wire.cubicTo(211 * unit, from, 179 * unit, to, 235 * unit, to);
        wires.add(wire);
        colors.add(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        for (int i = 0; i < wires.size(); i++) {
            paint.setColor(colors.get(i));
            canvas.drawPath(wires.get(i), paint);
        }
    }
}
