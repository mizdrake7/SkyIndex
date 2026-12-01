package com.skyindex.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

/**
 * HyperOS 3-inspired horizontal temperature range bar for 7-day forecast rows.
 */
public final class TempRangeBarView extends View {

    private final float startFrac;
    private final float endFrac;
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public TempRangeBarView(Context context, float startFrac, float endFrac) {
        this(context, startFrac, endFrac, 0x28FFFFFF);
    }

    public TempRangeBarView(Context context, float startFrac, float endFrac, int trackColor) {
        super(context);
        this.startFrac = Math.max(0f, Math.min(1f, startFrac));
        this.endFrac = Math.max(this.startFrac + 0.08f, Math.min(1f, endFrac));
        trackPaint.setColor(trackColor);
        trackPaint.setStyle(Paint.Style.FILL);
        barPaint.setStyle(Paint.Style.FILL);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0) {
            barPaint.setShader(new LinearGradient(
                    0f, 0f, w, 0f,
                    new int[]{0xFF38BDF8, 0xFF4ADE80, 0xFFFACC15, 0xFFFB923C},
                    new float[]{0f, 0.35f, 0.70f, 1f},
                    Shader.TileMode.CLAMP
            ));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float r = h * 0.5f;
        canvas.drawRoundRect(0f, 0f, w, h, r, r, trackPaint);
        float left = startFrac * w;
        float right = Math.min(w, Math.max(left + h, endFrac * w));
        canvas.drawRoundRect(left, 0f, right, h, r, r, barPaint);
    }
}
