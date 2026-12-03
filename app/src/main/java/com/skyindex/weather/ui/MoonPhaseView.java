package com.skyindex.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Minimal vector-drawn Moon Phase glyph for the given lunar cycle fraction (0..1).
 */
public final class MoonPhaseView extends View {

    private final float phaseFraction;
    private final Paint litPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint darkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path litPath = new Path();
    private final RectF ovalRect = new RectF();

    public MoonPhaseView(Context context, double phaseFraction) {
        super(context);
        this.phaseFraction = (float) Math.max(0.0, Math.min(1.0, phaseFraction));
        float d = context.getResources().getDisplayMetrics().density;

        litPaint.setStyle(Paint.Style.FILL);
        litPaint.setColor(0xFFF3E8B8);

        darkPaint.setStyle(Paint.Style.FILL);
        darkPaint.setColor(0xFF182436);

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(1.2f * d);
        ringPaint.setColor(0x44FFFFFF);
        int illum = (int) Math.round((1.0 - Math.cos(this.phaseFraction * 2.0 * Math.PI)) * 50.0);
        setContentDescription("Moon phase diagram, " + illum + " percent illuminated");
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float r = Math.min(w, h) * 0.40f;

        // Base unlit disc
        canvas.drawCircle(cx, cy, r, darkPaint);

        // Approximate illuminated terminator via horizontal ellipse projection
        double angle = phaseFraction * 2.0 * Math.PI;
        float cos = (float) Math.cos(angle);
        boolean waxing = phaseFraction <= 0.5f;

        if (phaseFraction > 0.02f && phaseFraction < 0.98f) {
            litPath.reset();
            int steps = 28;
            // Outer semi-circle on lit side
            float startDeg = waxing ? -90f : 90f;
            ovalRect.set(cx - r, cy - r, cx + r, cy + r);
            litPath.arcTo(ovalRect, startDeg, 180f, true);

            // Terminator curve connecting end of arc back to start of arc
            for (int i = 0; i <= steps; i++) {
                double frac = i / (double) steps;
                double theta = waxing
                        ? (Math.PI * 0.5 - frac * Math.PI)
                        : (-Math.PI * 0.5 + frac * Math.PI);
                float y = cy + (float) Math.sin(theta) * r;
                float x = cx + (waxing ? 1f : -1f) * cos * r * (float) Math.cos(theta);
                litPath.lineTo(x, y);
            }
            litPath.close();
            canvas.drawPath(litPath, litPaint);
        }

        canvas.drawCircle(cx, cy, r, ringPaint);
    }
}
