package com.skyindex.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * OxygenOS / One UI style Sunrise-to-Sunset parabolic daylight arc.
 */
public final class SunArcView extends View {

    private final float progress; // 0..1 between sunrise and sunset
    private final boolean isDay;
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint horizonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arcPath = new Path();
    private final Path progressPath = new Path();

    public SunArcView(Context context, float progress, boolean isDay) {
        this(context, progress, isDay, false);
    }

    public SunArcView(Context context, float progress, boolean isDay, boolean isLight) {
        super(context);
        this.progress = Math.max(0f, Math.min(1f, progress));
        this.isDay = isDay;

        float d = context.getResources().getDisplayMetrics().density;
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(2.2f * d);
        trackPaint.setColor(isLight ? 0x380F172A : 0x44FFFFFF);
        trackPaint.setPathEffect(new DashPathEffect(new float[]{6f * d, 5f * d}, 0f));

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(3f * d);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setColor(isLight ? 0xFFF59E0B : 0xFFFFCA28);
        setContentDescription("Daylight sun path arc, " + Math.round(this.progress * 100f) + " percent through daylight");

        horizonPaint.setStyle(Paint.Style.STROKE);
        horizonPaint.setStrokeWidth(1.2f * d);
        horizonPaint.setColor(isLight ? 0x260F172A : 0x33FFFFFF);

        sunGlowPaint.setStyle(Paint.Style.FILL);
        sunGlowPaint.setColor(isLight ? 0x44F59E0B : 0x55FFD54F);

        sunCorePaint.setStyle(Paint.Style.FILL);
        sunCorePaint.setColor(isDay ? (isLight ? 0xFFF59E0B : 0xFFFFE082) : (isLight ? 0xFF64748B : 0xFF90A4AE));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float padX = w * 0.06f;
        float baseY = h - 5f * d;
        float peakY = 6f * d;
        if (baseY <= peakY + 4f * d) {
            baseY = h * 0.84f;
            peakY = h * 0.14f;
        }
        float spanW = w - padX * 2f;

        canvas.drawLine(padX * 0.5f, baseY, w - padX * 0.5f, baseY, horizonPaint);

        arcPath.reset();
        progressPath.reset();
        int steps = 40;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float x = padX + t * spanW;
            float y = baseY - (4f * t * (1f - t)) * (baseY - peakY);
            if (i == 0) arcPath.moveTo(x, y);
            else arcPath.lineTo(x, y);

            if (t <= progress) {
                if (i == 0) progressPath.moveTo(x, y);
                else progressPath.lineTo(x, y);
            }
        }
        canvas.drawPath(arcPath, trackPaint);
        if (isDay && progress > 0f) {
            canvas.drawPath(progressPath, arcPaint);
        }

        float sx = padX + progress * spanW;
        float sy = baseY - (4f * progress * (1f - progress)) * (baseY - peakY);
        if (isDay) {
            canvas.drawCircle(sx, sy, 7f * d, sunGlowPaint);
        }
        canvas.drawCircle(sx, sy, 4.2f * d, sunCorePaint);
    }
}
