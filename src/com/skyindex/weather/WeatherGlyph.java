package com.skyindex.weather;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class WeatherGlyph extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cloud = new Path();
    private final int code;
    private final boolean day;
    private final int line;
    private final int highlight;

    WeatherGlyph(Context context, int code, boolean day, int line, int highlight) {
        super(context);
        this.code = code;
        this.day = day;
        this.line = line;
        this.highlight = highlight;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.4f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        cloud.moveTo(13, 31);
        cloud.cubicTo(5, 31, 5, 19, 13, 18);
        cloud.cubicTo(12, 8, 29, 6, 31, 17);
        cloud.cubicTo(43, 15, 45, 31, 34, 31);
        cloud.close();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        canvas.save();
        canvas.translate((getWidth() - size) / 2f, (getHeight() - size) / 2f);
        canvas.scale(size / 48f, size / 48f);
        if (code == 0 || code == 1) {
            drawSky(canvas, 24, 24, 1);
        } else if (code == 45 || code == 48) {
            paint.setColor(line);
            canvas.drawLine(9, 16, 37, 16, paint);
            canvas.drawLine(14, 24, 41, 24, paint);
            canvas.drawLine(7, 32, 33, 32, paint);
        } else if (code >= 0) {
            if (code == 2) drawSky(canvas, 34, 14, .55f);
            paint.setColor(line);
            canvas.drawPath(cloud, paint);
            if (code >= 95) {
                paint.setColor(highlight);
                canvas.drawLine(26, 33, 22, 39, paint);
                canvas.drawLine(22, 39, 28, 39, paint);
                canvas.drawLine(28, 39, 24, 45, paint);
            } else if (code >= 51) {
                boolean snow = (code >= 71 && code <= 77) || code == 85 || code == 86;
                for (int x = 14; x <= 34; x += 10) {
                    if (snow) canvas.drawCircle(x, 38, 1.1f, paint);
                    else canvas.drawLine(x, 36, x - 3, 42, paint);
                }
            }
        } else {
            paint.setColor(line);
            canvas.drawLine(17, 24, 31, 24, paint);
        }
        canvas.restore();
    }

    private void drawSky(Canvas canvas, int x, int y, float scale) {
        paint.setColor(highlight);
        if (day) {
            canvas.drawCircle(x, y, 9 * scale, paint);
            canvas.save();
            for (int i = 0; i < 8; i++) {
                canvas.drawLine(x, y - 13 * scale, x, y - 17 * scale, paint);
                canvas.rotate(45, x, y);
            }
            canvas.restore();
        } else {
            canvas.drawArc(x - 13 * scale, y - 13 * scale, x + 13 * scale, y + 13 * scale,
                    2, 247, false, paint);
            canvas.drawArc(x - 3 * scale, y - 14 * scale, x + 17 * scale, y + 7 * scale,
                    86, 138, false, paint);
        }
    }
}
