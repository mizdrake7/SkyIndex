package com.skyindex.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

/**
 * Compact color-spectrum indicator bar for UV Index and US AQI gauges.
 */
public final class LevelBarView extends View {

    private final float fraction;
    private final int[] gradientColors;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public LevelBarView(Context context, float fraction, int[] gradientColors) {
        this(context, fraction, gradientColors, 0xFF0A101B);
    }

    public LevelBarView(Context context, float fraction, int[] gradientColors, int dotBorderColor) {
        super(context);
        this.fraction = Math.max(0f, Math.min(1f, fraction));
        this.gradientColors = gradientColors;
        bgPaint.setStyle(Paint.Style.FILL);
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(0xFFFFFFFF);
        dotBorderPaint.setStyle(Paint.Style.STROKE);
        dotBorderPaint.setColor(dotBorderColor);
        dotBorderPaint.setStrokeWidth(2f * context.getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && gradientColors != null && gradientColors.length >= 2) {
            bgPaint.setShader(new LinearGradient(
                    0f, 0f, w, 0f, gradientColors, null, Shader.TileMode.CLAMP
            ));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float barH = h * 0.44f;
        float top = (h - barH) * 0.5f;
        float r = barH * 0.5f;
        canvas.drawRoundRect(0f, top, w, top + barH, r, r, bgPaint);

        float dotR = h * 0.36f;
        float cx = dotR + fraction * Math.max(0f, w - dotR * 2f);
        float cy = h * 0.5f;
        canvas.drawCircle(cx, cy, dotR, dotPaint);
        canvas.drawCircle(cx, cy, dotR, dotBorderPaint);
    }
}
