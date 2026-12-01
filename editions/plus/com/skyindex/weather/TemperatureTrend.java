package com.skyindex.weather;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

final class TemperatureTrend extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path line = new Path();
    private final Path area = new Path();
    private final double[] temperatures;
    private final int tint;
    private final float slot;
    private Shader fill;
    private float[] points;

    TemperatureTrend(Context context, double[] temperatures, int tint) {
        super(context);
        this.temperatures = temperatures;
        this.tint = tint;
        slot = Math.round(60 * getResources().getDisplayMetrics().density);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        if (height == 0) return;
        double low = Double.POSITIVE_INFINITY;
        double high = Double.NEGATIVE_INFINITY;
        for (double temperature : temperatures) {
            if (Double.isFinite(temperature)) {
                low = Math.min(low, temperature);
                high = Math.max(high, temperature);
            }
        }
        line.reset();
        area.reset();
        points = new float[temperatures.length * 2];
        int last = -1;
        for (int i = 0; i < temperatures.length; i++) {
            double temperature = temperatures[i];
            float y = Float.NaN;
            if (Double.isFinite(temperature)) {
                double level = high == low ? .5 : (temperature - low) / (high - low);
                y = height * (.80f - .60f * (float) level);
            }
            float x = (i + .5f) * slot;
            points[i * 2] = x;
            points[i * 2 + 1] = y;
            if (Float.isNaN(y)) {
                if (last >= 0) closeArea(last, height);
                last = -1;
                continue;
            }
            if (last < 0) {
                line.moveTo(x, y);
                area.moveTo(x, height);
            } else line.lineTo(x, y);
            area.lineTo(x, y);
            last = i;
        }
        if (last >= 0) closeArea(last, height);
        fill = new LinearGradient(0, 0, 0, height, 0x4268abff, 0x0368abff, Shader.TileMode.CLAMP);
    }

    private void closeArea(int last, int height) {
        area.lineTo(points[last * 2], height);
        area.close();
    }

    @Override protected void onDraw(Canvas canvas) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffffffff);
        paint.setShader(fill);
        canvas.drawPath(area, paint);
        paint.setShader(null);
        paint.setColor(tint);
        paint.setStrokeWidth(slot * .033f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        canvas.drawPath(line, paint);
        paint.setStyle(Paint.Style.FILL);
        if (points != null) for (int i = 0; i < points.length; i += 2) {
            if (!Float.isNaN(points[i + 1])) canvas.drawCircle(points[i], points[i + 1], slot * .044f, paint);
        }
    }
}
