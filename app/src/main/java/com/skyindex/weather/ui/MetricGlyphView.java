package com.skyindex.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Compact, zero-allocation instrument glyph for Weather details & Atmosphere metric tiles.
 * Visually harmonizes with WindCompassView and MoonPhaseView across Dark, AMOLED, and Light themes.
 */
public final class MetricGlyphView extends View {

    public enum Kind {
        HUMIDITY,
        UV,
        VISIBILITY,
        PRESSURE,
        CLOUD_COVER,
        RAIN,
        SOLAR,
        STORM,
        VPD,
        ELEVATION
    }

    private final Kind kind;
    private final float level; // Normalized 0..1 when applicable, or -1 if unknown
    private final boolean isLight;

    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path auxPath = new Path();
    private final RectF rect = new RectF();

    public MetricGlyphView(Context context, Kind kind, float level, boolean isLight, int ringColor) {
        super(context);
        this.kind = kind != null ? kind : Kind.HUMIDITY;
        this.level = Float.isNaN(level) ? -1f : Math.max(0f, Math.min(1f, level));
        this.isLight = isLight;

        float d = context.getResources().getDisplayMetrics().density;
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(1.25f * d);
        ringPaint.setColor(ringColor);

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);

        fillPaint.setStyle(Paint.Style.FILL);
        accentFillPaint.setStyle(Paint.Style.FILL);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float rad = Math.min(w, h) * 0.43f;
        float u = rad / 14f; // normalized unit (~1dp on a 34dp view)

        // Subtle outer instrument ring matching WindCompassView / MoonPhaseView
        canvas.drawCircle(cx, cy, rad, ringPaint);

        switch (kind) {
            case HUMIDITY:
                drawHumidity(canvas, cx, cy, u);
                break;
            case UV:
                drawUv(canvas, cx, cy, u);
                break;
            case VISIBILITY:
                drawVisibility(canvas, cx, cy, u);
                break;
            case PRESSURE:
                drawPressure(canvas, cx, cy, u);
                break;
            case CLOUD_COVER:
                drawCloudCover(canvas, cx, cy, u);
                break;
            case RAIN:
                drawRain(canvas, cx, cy, u);
                break;
            case SOLAR:
                drawSolar(canvas, cx, cy, u);
                break;
            case STORM:
                drawStorm(canvas, cx, cy, u);
                break;
            case VPD:
                drawVpd(canvas, cx, cy, u);
                break;
            case ELEVATION:
                drawElevation(canvas, cx, cy, u);
                break;
        }
    }

    private void drawHumidity(Canvas canvas, float cx, float cy, float u) {
        int col = isLight ? 0xFF0284C7 : 0xFF38BDF8;
        path.reset();
        path.moveTo(cx, cy - 7.8f * u);
        path.cubicTo(cx + 4.8f * u, cy - 2.2f * u, cx + 6.4f * u, cy + 1.4f * u, cx + 6.0f * u, cy + 3.6f * u);
        path.cubicTo(cx + 5.6f * u, cy + 6.4f * u, cx + 3.0f * u, cy + 7.8f * u, cx, cy + 7.8f * u);
        path.cubicTo(cx - 3.0f * u, cy + 7.8f * u, cx - 5.6f * u, cy + 6.4f * u, cx - 6.0f * u, cy + 3.6f * u);
        path.cubicTo(cx - 6.4f * u, cy + 1.4f * u, cx - 4.8f * u, cy - 2.2f * u, cx, cy - 7.8f * u);
        path.close();

        float fillFrac = level >= 0f ? Math.max(0.18f, level) : 0.6f;
        int save = canvas.save();
        canvas.clipPath(path);
        float topY = (cy + 7.8f * u) - fillFrac * (15.6f * u);
        fillPaint.setColor(col);
        fillPaint.setAlpha(isLight ? 95 : 115);
        canvas.drawRect(cx - 8f * u, topY, cx + 8f * u, cy + 8.5f * u, fillPaint);
        canvas.restoreToCount(save);

        fillPaint.setAlpha(255);
        strokePaint.setColor(col);
        strokePaint.setStrokeWidth(1.7f * u);
        canvas.drawPath(path, strokePaint);
    }

    private void drawUv(Canvas canvas, float cx, float cy, float u) {
        int col;
        if (level < 0f || level < 0.25f) col = isLight ? 0xFF059669 : 0xFF34D399;
        else if (level < 0.52f) col = isLight ? 0xFFD97706 : 0xFFFACC15;
        else if (level < 0.72f) col = isLight ? 0xFFEA580C : 0xFFFB923C;
        else col = isLight ? 0xFFDC2626 : 0xFFF87171;

        fillPaint.setColor(col);
        fillPaint.setAlpha(isLight ? 40 : 52);
        canvas.drawCircle(cx, cy, 6.2f * u, fillPaint);
        fillPaint.setAlpha(255);
        canvas.drawCircle(cx, cy, 3.8f * u, fillPaint);

        strokePaint.setColor(col);
        strokePaint.setStrokeWidth(1.6f * u);
        for (int i = 0; i < 8; i++) {
            double rad = Math.toRadians(i * 45.0);
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);
            canvas.drawLine(cx + cos * 6.0f * u, cy + sin * 6.0f * u,
                    cx + cos * 8.2f * u, cy + sin * 8.2f * u, strokePaint);
        }
    }

    private void drawVisibility(Canvas canvas, float cx, float cy, float u) {
        boolean hazy = level >= 0f && level < 0.55f;
        int col = hazy
                ? (isLight ? 0xFFD97706 : 0xFFFBBF24)
                : (isLight ? 0xFF0D9488 : 0xFF2DD4BF);

        path.reset();
        path.moveTo(cx - 8.2f * u, cy);
        path.quadTo(cx, cy - 6.6f * u, cx + 8.2f * u, cy);
        path.quadTo(cx, cy + 6.6f * u, cx - 8.2f * u, cy);
        path.close();

        fillPaint.setColor(col);
        fillPaint.setAlpha(isLight ? 30 : 42);
        canvas.drawPath(path, fillPaint);
        fillPaint.setAlpha(255);

        strokePaint.setColor(col);
        strokePaint.setStrokeWidth(1.65f * u);
        canvas.drawPath(path, strokePaint);

        canvas.drawCircle(cx, cy, 2.7f * u, fillPaint);
    }

    private void drawPressure(Canvas canvas, float cx, float cy, float u) {
        int arcBase = isLight ? 0x440F172A : 0x44FFFFFF;
        int accent = isLight ? 0xFF7C3AED : 0xFFA78BFA;

        rect.set(cx - 7.8f * u, cy - 7.8f * u, cx + 7.8f * u, cy + 7.8f * u);
        strokePaint.setColor(arcBase);
        strokePaint.setStrokeWidth(1.9f * u);
        canvas.drawArc(rect, 140f, 260f, false, strokePaint);

        float frac = level >= 0f ? level : 0.55f;
        strokePaint.setColor(accent);
        canvas.drawArc(rect, 140f, Math.max(18f, frac * 260f), false, strokePaint);

        double needleRad = Math.toRadians(140.0 + frac * 260.0);
        strokePaint.setStrokeWidth(1.7f * u);
        canvas.drawLine(cx, cy,
                cx + (float) Math.cos(needleRad) * 5.6f * u,
                cy + (float) Math.sin(needleRad) * 5.6f * u,
                strokePaint);
        fillPaint.setColor(accent);
        canvas.drawCircle(cx, cy, 1.8f * u, fillPaint);
    }

    private void drawCloudCover(Canvas canvas, float cx, float cy, float u) {
        boolean sunny = level >= 0f && level < 0.35f;
        if (sunny) {
            accentFillPaint.setColor(isLight ? 0xFFD97706 : 0xFFFACC15);
            canvas.drawCircle(cx + 3.8f * u, cy - 3.6f * u, 3.2f * u, accentFillPaint);
        }

        int cloudFill = isLight ? 0xFF64748B : 0xFFD8E5F3;
        fillPaint.setColor(cloudFill);
        fillPaint.setAlpha(sunny ? 225 : 240);
        float baseY = cy + 1.2f * u;
        canvas.drawCircle(cx - 3.6f * u, baseY + 1.0f * u, 3.5f * u, fillPaint);
        canvas.drawCircle(cx + 0.4f * u, baseY - 1.5f * u, 4.5f * u, fillPaint);
        canvas.drawCircle(cx + 4.6f * u, baseY + 1.2f * u, 3.2f * u, fillPaint);
        rect.set(cx - 6.6f * u, baseY + 0.4f * u, cx + 7.2f * u, baseY + 4.4f * u);
        canvas.drawRoundRect(rect, 2.2f * u, 2.2f * u, fillPaint);
        fillPaint.setAlpha(255);
    }

    private void drawRain(Canvas canvas, float cx, float cy, float u) {
        boolean activeRain = level > 0.01f;
        int cloudCol = isLight ? 0xFF64748B : 0xFFCFDCEB;
        int dropCol = activeRain
                ? (isLight ? 0xFF0284C7 : 0xFF38BDF8)
                : (isLight ? 0x990284C7 : 0xAA7DD3FC);

        fillPaint.setColor(cloudCol);
        float cloudY = cy - 2.2f * u;
        canvas.drawCircle(cx - 3.4f * u, cloudY + 1.0f * u, 3.1f * u, fillPaint);
        canvas.drawCircle(cx + 0.4f * u, cloudY - 1.2f * u, 4.0f * u, fillPaint);
        canvas.drawCircle(cx + 4.2f * u, cloudY + 1.2f * u, 2.8f * u, fillPaint);
        rect.set(cx - 6.0f * u, cloudY + 0.6f * u, cx + 6.6f * u, cloudY + 4.0f * u);
        canvas.drawRoundRect(rect, 2f * u, 2f * u, fillPaint);

        strokePaint.setColor(dropCol);
        strokePaint.setStrokeWidth(1.65f * u);
        for (int i = -1; i <= 1; i++) {
            float dx = cx + i * 3.4f * u;
            canvas.drawLine(dx, cy + 3.4f * u, dx - 1.3f * u, cy + 7.2f * u, strokePaint);
        }
    }

    private void drawSolar(Canvas canvas, float cx, float cy, float u) {
        int col = isLight ? 0xFFD97706 : 0xFFFBBF24;
        fillPaint.setColor(col);
        fillPaint.setAlpha(level >= 0f && level < 0.05f ? 110 : 255);
        canvas.drawCircle(cx, cy, 4.2f * u, fillPaint);
        strokePaint.setColor(col);
        strokePaint.setAlpha(level >= 0f && level < 0.05f ? 120 : 255);
        strokePaint.setStrokeWidth(1.6f * u);
        for (int i = 0; i < 8; i++) {
            double rad = Math.toRadians(i * 45.0);
            canvas.drawLine(
                    cx + (float) Math.cos(rad) * 6.0f * u,
                    cy + (float) Math.sin(rad) * 6.0f * u,
                    cx + (float) Math.cos(rad) * 8.4f * u,
                    cy + (float) Math.sin(rad) * 8.4f * u,
                    strokePaint
            );
        }
        fillPaint.setAlpha(255);
        strokePaint.setAlpha(255);
    }

    private void drawStorm(Canvas canvas, float cx, float cy, float u) {
        int col = (level >= 0f && level >= 0.4f)
                ? (isLight ? 0xFFEA580C : 0xFFFB923C)
                : (isLight ? 0xFFD97706 : 0xFFFACC15);
        fillPaint.setColor(col);
        path.reset();
        path.moveTo(cx + 1.4f * u, cy - 8.2f * u);
        path.lineTo(cx - 4.6f * u, cy + 0.6f * u);
        path.lineTo(cx + 0.2f * u, cy + 0.6f * u);
        path.lineTo(cx - 1.8f * u, cy + 8.2f * u);
        path.lineTo(cx + 4.8f * u, cy - 1.2f * u);
        path.lineTo(cx + 0.2f * u, cy - 1.2f * u);
        path.close();
        canvas.drawPath(path, fillPaint);
    }

    private void drawVpd(Canvas canvas, float cx, float cy, float u) {
        int col = isLight ? 0xFF059669 : 0xFF34D399;
        strokePaint.setColor(col);
        strokePaint.setStrokeWidth(1.65f * u);
        for (int i = -1; i <= 1; i++) {
            float y = cy + i * 3.8f * u;
            path.reset();
            path.moveTo(cx - 6.6f * u, y);
            path.quadTo(cx - 3.3f * u, y - 2.0f * u, cx, y);
            path.quadTo(cx + 3.3f * u, y + 2.0f * u, cx + 6.6f * u, y);
            canvas.drawPath(path, strokePaint);
        }
    }

    private void drawElevation(Canvas canvas, float cx, float cy, float u) {
        int col = isLight ? 0xFF2563EB : 0xFF60A5FA;
        fillPaint.setColor(col);
        fillPaint.setAlpha(isLight ? 45 : 65);
        path.reset();
        path.moveTo(cx - 8.2f * u, cy + 5.2f * u);
        path.lineTo(cx - 1.8f * u, cy - 5.6f * u);
        path.lineTo(cx + 2.2f * u, cy + 1.0f * u);
        path.lineTo(cx + 4.8f * u, cy - 2.6f * u);
        path.lineTo(cx + 8.6f * u, cy + 5.2f * u);
        path.close();
        canvas.drawPath(path, fillPaint);

        fillPaint.setAlpha(255);
        strokePaint.setColor(col);
        strokePaint.setStrokeWidth(1.65f * u);
        auxPath.reset();
        auxPath.moveTo(cx - 8.2f * u, cy + 5.2f * u);
        auxPath.lineTo(cx - 1.8f * u, cy - 5.6f * u);
        auxPath.lineTo(cx + 2.2f * u, cy + 1.0f * u);
        auxPath.lineTo(cx + 4.8f * u, cy - 2.6f * u);
        auxPath.lineTo(cx + 8.6f * u, cy + 5.2f * u);
        canvas.drawPath(auxPath, strokePaint);
    }
}
