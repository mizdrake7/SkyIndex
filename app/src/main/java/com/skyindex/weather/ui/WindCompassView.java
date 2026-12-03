package com.skyindex.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * Motorola / One UI style mini wind compass dial.
 */
public final class WindCompassView extends View {

    private final int directionDeg;
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowPath = new Path();

    public WindCompassView(Context context, int directionDeg) {
        this(context, directionDeg, 0x44FFFFFF);
    }

    public WindCompassView(Context context, int directionDeg, int ringColor) {
        super(context);
        this.directionDeg = directionDeg;
        float d = context.getResources().getDisplayMetrics().density;
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(1.5f * d);
        ringPaint.setColor(ringColor);
        arrowPaint.setStyle(Paint.Style.FILL);
        arrowPaint.setColor(0xFF38BDF8);
        if (directionDeg >= 0) {
            setContentDescription("Wind direction " + directionDeg + " degrees");
        } else {
            setContentDescription("Wind direction unavailable");
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float rad = Math.min(w, h) * 0.42f;
        canvas.drawCircle(cx, cy, rad, ringPaint);

        if (directionDeg >= 0) {
            int save = canvas.save();
            canvas.rotate(directionDeg, cx, cy);
            arrowPath.reset();
            arrowPath.moveTo(cx, cy - rad * 0.72f);
            arrowPath.lineTo(cx - rad * 0.32f, cy + rad * 0.48f);
            arrowPath.lineTo(cx, cy + rad * 0.22f);
            arrowPath.lineTo(cx + rad * 0.32f, cy + rad * 0.48f);
            arrowPath.close();
            canvas.drawPath(arrowPath, arrowPaint);
            canvas.restoreToCount(save);
        }
    }
}
