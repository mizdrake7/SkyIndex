package com.skyindex.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.skyindex.weather.model.WeatherFormatter;
import com.skyindex.weather.model.WeatherModels;
import com.skyindex.weather.model.WeatherModels.HourlyPoint;
import com.skyindex.weather.model.WeatherModels.WindUnit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Interactive 24-hour curve chart supporting Temperature, Rain %, Wind, and UV Index modes,
 * with tap/drag scrubbing and bidirectional hourly-strip synchronization.
 */
public final class HourlyChartView extends View {

    public enum ChartMode {
        TEMP("Temp"),
        RAIN("Rain"),
        WIND("Wind"),
        UV("UV");

        public final String label;

        ChartMode(String label) {
            this.label = label;
        }
    }

    public interface OnHourSelectedListener {
        void onHourSelected(int index);
    }

    private final List<HourlyPoint> points = new ArrayList<>();
    private ChartMode mode = ChartMode.TEMP;
    private WindUnit windUnit = WindUnit.KMH;
    private boolean useFahrenheit = false;
    private boolean use12Hour = false;
    private int accentColor = 0xFF7DD3FC;
    private int textColor = 0xFFE2ECF7;
    private int selectedIndex = -1;
    private OnHourSelectedListener hourSelectedListener;

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint guidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private final RectF pillRect = new RectF();

    private final float density;
    private final int touchSlop;
    private float downX;
    private float downY;
    private boolean scrubbing = false;

    public HourlyChartView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.4f * density);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setColor(accentColor);

        fillPaint.setStyle(Paint.Style.FILL);
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(0xFFFFFFFF);

        rainPaint.setStyle(Paint.Style.FILL);
        rainPaint.setColor(0x5564B5F6);

        labelPaint.setTextSize(10.5f * density);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setColor(textColor);

        guidePaint.setStyle(Paint.Style.STROKE);
        guidePaint.setStrokeWidth(1.25f * density);
        guidePaint.setColor(0x66FFFFFF);

        pillBgPaint.setStyle(Paint.Style.FILL);
        pillBgPaint.setColor(0xDD0F172A);

        pillTextPaint.setTextSize(10.5f * density);
        pillTextPaint.setTextAlign(Paint.Align.CENTER);
        pillTextPaint.setColor(0xFFFFFFFF);
        pillTextPaint.setFakeBoldText(true);

        updateAccessibilityLabel();
    }

    public void setOnHourSelectedListener(OnHourSelectedListener listener) {
        this.hourSelectedListener = listener;
    }

    public void setSelectedIndex(int index) {
        int clamped = (index >= 0 && index < points.size()) ? index : -1;
        if (this.selectedIndex != clamped) {
            this.selectedIndex = clamped;
            updateAccessibilityLabel();
            invalidate();
        }
    }

    public void setUse12Hour(boolean use12Hour) {
        this.use12Hour = use12Hour;
        invalidate();
    }

    public void setData(List<HourlyPoint> hourly, boolean useFahrenheit, int accentColor, int textColor) {
        setData(hourly, ChartMode.TEMP, useFahrenheit, WindUnit.KMH, accentColor, textColor);
    }

    public void setData(
            List<HourlyPoint> hourly,
            ChartMode mode,
            boolean useFahrenheit,
            WindUnit windUnit,
            int accentColor,
            int textColor
    ) {
        points.clear();
        if (hourly != null) {
            for (HourlyPoint hp : hourly) {
                if (hp != null) points.add(hp);
            }
        }
        this.mode = mode != null ? mode : ChartMode.TEMP;
        this.useFahrenheit = useFahrenheit;
        this.windUnit = windUnit != null ? windUnit : WindUnit.KMH;
        this.accentColor = accentColor;
        this.textColor = textColor;
        if (this.selectedIndex >= points.size()) {
            this.selectedIndex = -1;
        }
        linePaint.setColor(modeColor());
        labelPaint.setColor(textColor);
        guidePaint.setColor((textColor & 0x00FFFFFF) | 0x55000000);
        rebuildFillShader(getHeight());
        updateAccessibilityLabel();
        invalidate();
    }

    private void updateAccessibilityLabel() {
        StringBuilder sb = new StringBuilder();
        sb.append("24-hour ").append(mode.label).append(" chart");
        if (selectedIndex >= 0 && selectedIndex < points.size()) {
            HourlyPoint hp = points.get(selectedIndex);
            double val = valueForPoint(hp);
            String timeLbl = selectedIndex == 0 ? "Now" : WeatherFormatter.formatClock(hp.timeIso, use12Hour);
            if (!Double.isNaN(val)) {
                sb.append(", selected ").append(timeLbl).append(" ").append(formatPointLabel(val));
            }
        } else {
            sb.append(", touch and drag to inspect hours");
        }
        setContentDescription(sb.toString());
    }

    private int modeColor() {
        switch (mode) {
            case RAIN:
                return 0xFF38BDF8;
            case WIND:
                return 0xFF34D399;
            case UV:
                return 0xFFFBBF24;
            case TEMP:
            default:
                return accentColor;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildFillShader(h);
    }

    private void rebuildFillShader(int h) {
        if (h <= 0) return;
        int c = modeColor();
        int topColor = (c & 0x00FFFFFF) | 0x44000000;
        int botColor = (c & 0x00FFFFFF);
        fillPaint.setShader(new LinearGradient(0f, 0f, 0f, h, topColor, botColor, Shader.TileMode.CLAMP));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int n = points.size();
        if (n < 2) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                scrubbing = false;
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (!scrubbing) {
                    if (Math.abs(dx) > touchSlop && Math.abs(dx) >= Math.abs(dy)) {
                        scrubbing = true;
                        if (getParent() != null) {
                            getParent().requestDisallowInterceptTouchEvent(true);
                        }
                    } else if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx)) {
                        return false;
                    }
                }
                if (scrubbing) {
                    selectIndexAtX(event.getX(), false);
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
                selectIndexAtX(event.getX(), !scrubbing);
                scrubbing = false;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                scrubbing = false;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void selectIndexAtX(float x, boolean toggleIfSame) {
        int n = points.size();
        float w = getWidth();
        if (n < 2 || w <= 0) return;
        float padX = 18f * density;
        float usableW = Math.max(1f, w - padX * 2f);
        float frac = Math.max(0f, Math.min(1f, (x - padX) / usableW));
        int idx = Math.round(frac * (n - 1));
        if (idx < 0) idx = 0;
        if (idx >= n) idx = n - 1;
        int next = (toggleIfSame && idx == selectedIndex) ? -1 : idx;
        if (next != selectedIndex) {
            selectedIndex = next;
            updateAccessibilityLabel();
            invalidate();
            if (hourSelectedListener != null) {
                hourSelectedListener.onHourSelected(selectedIndex);
            }
        }
    }

    private double valueForPoint(HourlyPoint hp) {
        switch (mode) {
            case RAIN:
                return hp.precipProb >= 0 ? hp.precipProb : Double.NaN;
            case WIND:
                return hp.windSpeedKmh;
            case UV:
                return hp.uvIndex;
            case TEMP:
            default:
                return hp.temperatureC;
        }
    }

    private String formatPointLabel(double rawVal) {
        switch (mode) {
            case RAIN:
                return Math.round(rawVal) + "%";
            case WIND:
                return WeatherModels.formatWind(rawVal, windUnit);
            case UV:
                return String.format(Locale.US, "%.1f", rawVal);
            case TEMP:
            default: {
                double displayT = useFahrenheit ? (rawVal * 9.0 / 5.0 + 32.0) : rawVal;
                return Math.round(displayT) + "°";
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int n = points.size();
        float w = getWidth();
        float h = getHeight();
        if (n < 2 || w <= 0 || h <= 0) return;

        double minV = Double.MAX_VALUE;
        double maxV = -Double.MAX_VALUE;
        int minIdx = -1;
        int maxIdx = -1;

        for (int i = 0; i < n; i++) {
            double v = valueForPoint(points.get(i));
            if (Double.isNaN(v)) continue;
            if (v < minV) {
                minV = v;
                minIdx = i;
            }
            if (v > maxV) {
                maxV = v;
                maxIdx = i;
            }
        }
        if (minIdx < 0 || maxIdx < 0) return;
        if (mode == ChartMode.RAIN) {
            minV = 0.0;
            maxV = Math.max(20.0, maxV);
        }
        double span = Math.max(1.0, maxV - minV);

        float padX = 18f * density;
        float topY = 16f * density;
        float botY = h - 12f * density;
        float usableW = Math.max(1f, w - padX * 2f);
        float usableH = Math.max(1f, botY - topY);

        if (mode == ChartMode.TEMP) {
            float barW = Math.max(3f * density, usableW / n * 0.45f);
            for (int i = 0; i < n; i++) {
                int prob = points.get(i).precipProb;
                if (prob >= 10) {
                    float cx = padX + (i / (float) (n - 1)) * usableW;
                    float barH = (prob / 100f) * (h * 0.34f);
                    canvas.drawRoundRect(
                            cx - barW * 0.5f, h - barH,
                            cx + barW * 0.5f, h,
                            2f * density, 2f * density, rainPaint
                    );
                }
            }
        }

        linePath.reset();
        fillPath.reset();

        float prevX = 0f;
        float prevY = 0f;
        boolean started = false;
        for (int i = 0; i < n; i++) {
            double v = valueForPoint(points.get(i));
            if (Double.isNaN(v)) continue;
            float x = padX + (i / (float) (n - 1)) * usableW;
            float frac = (float) ((v - minV) / span);
            float y = botY - frac * usableH;

            if (!started) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, h);
                fillPath.lineTo(x, y);
                started = true;
            } else {
                float midX = (prevX + x) * 0.5f;
                linePath.cubicTo(midX, prevY, midX, y, x, y);
                fillPath.cubicTo(midX, prevY, midX, y, x, y);
            }
            prevX = x;
            prevY = y;
        }
        if (!started) return;
        fillPath.lineTo(prevX, h);
        fillPath.close();

        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);

        boolean hasSelected = selectedIndex >= 0 && selectedIndex < n
                && !Double.isNaN(valueForPoint(points.get(selectedIndex)));

        if (hasSelected) {
            drawSelectedOverlay(canvas, selectedIndex, n, padX, usableW, topY, botY, usableH, minV, span, w);
        } else {
            drawValueMarker(canvas, maxIdx, n, padX, usableW, botY, usableH, minV, span, true);
            if (minIdx != maxIdx) {
                drawValueMarker(canvas, minIdx, n, padX, usableW, botY, usableH, minV, span, false);
            }
        }
    }

    private void drawSelectedOverlay(
            Canvas canvas, int idx, int n, float padX, float usableW,
            float topY, float botY, float usableH, double minV, double span, float viewW
    ) {
        HourlyPoint hp = points.get(idx);
        double v = valueForPoint(hp);
        if (Double.isNaN(v)) return;
        float x = padX + (idx / (float) (n - 1)) * usableW;
        float frac = (float) ((v - minV) / span);
        float y = botY - frac * usableH;

        canvas.drawLine(x, topY, x, botY + 4f * density, guidePaint);

        int c = modeColor();
        dotPaint.setColor((c & 0x00FFFFFF) | 0x44000000);
        canvas.drawCircle(x, y, 7.5f * density, dotPaint);
        dotPaint.setColor(c);
        canvas.drawCircle(x, y, 4.2f * density, dotPaint);
        dotPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(x, y, 2.0f * density, dotPaint);

        String timeLbl = idx == 0 ? "Now" : WeatherFormatter.formatClock(hp.timeIso, use12Hour);
        String pillText = timeLbl + " · " + formatPointLabel(v);
        float textW = pillTextPaint.measureText(pillText);
        float pillW = textW + 14f * density;
        float pillH = 18f * density;
        float halfW = pillW * 0.5f;
        float margin = 4f * density;
        float cx = Math.max(margin + halfW, Math.min(viewW - margin - halfW, x));
        float pyTop = 2f * density;
        pillRect.set(cx - halfW, pyTop, cx + halfW, pyTop + pillH);
        pillBgPaint.setColor(0xE00F172A);
        canvas.drawRoundRect(pillRect, 9f * density, 9f * density, pillBgPaint);
        Paint.FontMetrics fm = pillTextPaint.getFontMetrics();
        float textY = pyTop + (pillH - (fm.descent - fm.ascent)) * 0.5f - fm.ascent;
        canvas.drawText(pillText, cx, textY, pillTextPaint);
    }

    private void drawValueMarker(
            Canvas canvas, int idx, int n, float padX, float usableW,
            float botY, float usableH, double minV, double span, boolean above
    ) {
        double v = valueForPoint(points.get(idx));
        if (Double.isNaN(v)) return;
        float x = padX + (idx / (float) (n - 1)) * usableW;
        float frac = (float) ((v - minV) / span);
        float y = botY - frac * usableH;

        int c = modeColor();
        dotPaint.setColor(c);
        canvas.drawCircle(x, y, 3.6f * density, dotPaint);
        dotPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(x, y, 1.8f * density, dotPaint);

        String lbl = formatPointLabel(v);
        float ty = above ? Math.max(11f * density, y - 6f * density) : Math.min(getHeight() - 3f * density, y + 12f * density);
        canvas.drawText(lbl, x, ty, labelPaint);
    }
}
