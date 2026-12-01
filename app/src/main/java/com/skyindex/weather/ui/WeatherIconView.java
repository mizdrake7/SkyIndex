package com.skyindex.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * Lightweight vector-style Canvas weather glyph for hourly and 7-day rows.
 */
public final class WeatherIconView extends View {

    private int weatherCode;
    private boolean isDay;
    private boolean isLight = false;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path boltPath = new Path();
    private final Path crescentPath = new Path();
    private final Path cutPath = new Path();
    private float cachedMoonW = -1f;
    private float cachedMoonH = -1f;

    public WeatherIconView(Context context, int weatherCode, boolean isDay) {
        this(context, weatherCode, isDay, false, 0xFF1A2436);
    }

    public WeatherIconView(Context context, int weatherCode, boolean isDay, boolean isLight, int cutoutBgColor) {
        super(context);
        this.weatherCode = weatherCode;
        this.isDay = isDay;
        this.isLight = isLight;
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float u = Math.min(w, h) / 24f;

        boolean isStorm = weatherCode >= 95;
        boolean isSnow = (weatherCode >= 71 && weatherCode <= 77) || weatherCode == 85 || weatherCode == 86;
        boolean isRain = (weatherCode >= 51 && weatherCode <= 67) || (weatherCode >= 80 && weatherCode <= 82);
        boolean isFog = weatherCode == 45 || weatherCode == 48;
        boolean isClear = weatherCode == 0 || weatherCode == 1;
        boolean isPartly = weatherCode == 2;

        if (isClear) {
            if (isDay) {
                fillPaint.setColor(0xFFFFCA28);
                canvas.drawCircle(cx, cy, 5.2f * u, fillPaint);
                strokePaint.setColor(0xFFFFD54F);
                strokePaint.setStrokeWidth(1.6f * u);
                for (int i = 0; i < 8; i++) {
                    double rad = Math.toRadians(i * 45);
                    canvas.drawLine(
                            cx + (float) Math.cos(rad) * 7.2f * u,
                            cy + (float) Math.sin(rad) * 7.2f * u,
                            cx + (float) Math.cos(rad) * 9.5f * u,
                            cy + (float) Math.sin(rad) * 9.5f * u,
                            strokePaint
                    );
                }
            } else {
                if (cachedMoonW != w || cachedMoonH != h) {
                    cachedMoonW = w;
                    cachedMoonH = h;
                    crescentPath.reset();
                    cutPath.reset();
                    crescentPath.addCircle(cx, cy, 6.2f * u, Path.Direction.CW);
                    cutPath.addCircle(cx + 2.8f * u, cy - 1.8f * u, 5.4f * u, Path.Direction.CW);
                    crescentPath.op(cutPath, Path.Op.DIFFERENCE);
                }
                fillPaint.setColor(isLight ? 0xFF475569 : 0xFFCFDFFF);
                canvas.drawPath(crescentPath, fillPaint);
            }
            return;
        }

        if (isPartly && isDay) {
            fillPaint.setColor(0xFFFFCA28);
            canvas.drawCircle(cx + 4.2f * u, cy - 3.6f * u, 4.0f * u, fillPaint);
        }

        // Cloud body
        int cloudColor = isStorm
                ? (isLight ? 0xFF64748B : 0xFF90A4AE)
                : (isLight ? 0xFF94A3B8 : 0xFFDCE7F3);
        fillPaint.setColor(cloudColor);
        float cloudY = (isRain || isSnow || isStorm || isFog) ? cy - 1.5f * u : cy + 1.0f * u;
        canvas.drawCircle(cx - 3.6f * u, cloudY + 1.2f * u, 3.8f * u, fillPaint);
        canvas.drawCircle(cx + 0.6f * u, cloudY - 1.2f * u, 4.8f * u, fillPaint);
        canvas.drawCircle(cx + 4.8f * u, cloudY + 1.4f * u, 3.4f * u, fillPaint);
        canvas.drawRoundRect(cx - 6.8f * u, cloudY + 0.8f * u, cx + 7.6f * u, cloudY + 5.0f * u, 2.5f * u, 2.5f * u, fillPaint);

        if (isRain) {
            strokePaint.setColor(0xFF64B5F6);
            strokePaint.setStrokeWidth(1.5f * u);
            for (int i = -1; i <= 1; i++) {
                float rx = cx + i * 3.8f * u;
                canvas.drawLine(rx, cloudY + 6.4f * u, rx - 1.2f * u, cloudY + 9.8f * u, strokePaint);
            }
        } else if (isSnow) {
            fillPaint.setColor(0xFFE1F5FE);
            for (int i = -1; i <= 1; i++) {
                canvas.drawCircle(cx + i * 3.8f * u, cloudY + 7.8f * u, 1.4f * u, fillPaint);
            }
        } else if (isStorm) {
            fillPaint.setColor(0xFFFFD54F);
            boltPath.reset();
            boltPath.moveTo(cx + 0.8f * u, cloudY + 4.2f * u);
            boltPath.lineTo(cx - 2.2f * u, cloudY + 7.8f * u);
            boltPath.lineTo(cx + 0.2f * u, cloudY + 7.8f * u);
            boltPath.lineTo(cx - 1.2f * u, cloudY + 11.2f * u);
            boltPath.lineTo(cx + 3.0f * u, cloudY + 6.8f * u);
            boltPath.lineTo(cx + 0.6f * u, cloudY + 6.8f * u);
            boltPath.close();
            canvas.drawPath(boltPath, fillPaint);
        } else if (isFog) {
            strokePaint.setColor(0xFFB0BEC5);
            strokePaint.setStrokeWidth(1.5f * u);
            canvas.drawLine(cx - 6.5f * u, cloudY + 7.2f * u, cx + 6.5f * u, cloudY + 7.2f * u, strokePaint);
            canvas.drawLine(cx - 4.5f * u, cloudY + 9.8f * u, cx + 5.5f * u, cloudY + 9.8f * u, strokePaint);
        }
    }
}
