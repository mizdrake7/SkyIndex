package com.skyindex.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import com.skyindex.weather.model.WeatherModels.MinutelyPoint;

import java.util.ArrayList;
import java.util.List;

/**
 * Compact 2-hour (8 x 15 min) precipitation intensity bar chart inspired by Pixel / Breezy Weather.
 */
public final class MinutelyRainView extends View {

    private final List<MinutelyPoint> points = new ArrayList<>();
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;

    public MinutelyRainView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        trackPaint.setStyle(Paint.Style.FILL);
        trackPaint.setColor(0x1EFFFFFF);
        barPaint.setStyle(Paint.Style.FILL);
        barPaint.setColor(0xFF64B5F6);
        labelPaint.setTextSize(10f * density);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setColor(0xFF9EB3C8);
        setContentDescription("2-hour precipitation intensity bar chart");
    }

    public void setData(List<MinutelyPoint> minutely, int labelColor) {
        setData(minutely, labelColor, 0x1EFFFFFF);
    }

    public void setData(List<MinutelyPoint> minutely, int labelColor, int trackColor) {
        points.clear();
        if (minutely != null) {
            points.addAll(minutely);
        }
        labelPaint.setColor(labelColor);
        trackPaint.setColor(trackColor);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int n = points.size();
        float w = getWidth();
        float h = getHeight();
        if (n == 0 || w <= 0 || h <= 0) return;

        double maxMm = 1.5;
        for (MinutelyPoint mp : points) {
            if (mp.precipitationMm > maxMm) {
                maxMm = mp.precipitationMm;
            }
        }

        float bottomLabelH = 16f * density;
        float chartTop = 4f * density;
        float chartBot = h - bottomLabelH;
        float chartH = Math.max(8f * density, chartBot - chartTop);
        float slotW = w / (float) n;
        float barW = Math.min(24f * density, slotW * 0.56f);
        float corner = 4f * density;

        for (int i = 0; i < n; i++) {
            double mm = points.get(i).precipitationMm;
            float cx = slotW * (i + 0.5f);
            float left = cx - barW * 0.5f;
            float right = cx + barW * 0.5f;

            // Background slot track
            canvas.drawRoundRect(left, chartTop, right, chartBot, corner, corner, trackPaint);

            if (mm > 0.02) {
                float frac = (float) Math.min(1.0, Math.max(0.14, mm / maxMm));
                float top = chartBot - frac * chartH;
                barPaint.setColor(mm >= 2.0 ? 0xFF38BDF8 : 0xFF64B5F6);
                canvas.drawRoundRect(left, top, right, chartBot, corner, corner, barPaint);
            }

            String lbl;
            if (i == 0) lbl = "Now";
            else if (i == 3) lbl = "+1h";
            else if (i == n - 1) lbl = "+2h";
            else lbl = "";

            if (!lbl.isEmpty()) {
                canvas.drawText(lbl, cx, h - 2f * density, labelPaint);
            }
        }
    }
}
