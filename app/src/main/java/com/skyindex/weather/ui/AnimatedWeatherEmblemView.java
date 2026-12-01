package com.skyindex.weather.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.view.Choreographer;
import android.view.View;

import com.skyindex.weather.model.WeatherModels.WeatherScene;

/**
 * Animated live weather emblem (icon) displayed inside the hero card.
 * Smoothly animates sunbeams, bobbing clouds, falling rain/snow, heat shimmer, and fog/haze.
 */
public final class AnimatedWeatherEmblemView extends View implements Choreographer.FrameCallback {

    private WeatherScene scene = WeatherScene.BRIGHT_SUNLIGHT;
    private boolean isDay = true;
    private boolean running = false;
    private boolean viewportVisible = true;
    private long lastNanos = 0L;
    private float elapsed = 0f;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path boltPath = new Path();
    private final Path moonCrescentPath = new Path();
    private final Path moonCutPath = new Path();
    private float cachedMoonW = -1f;
    private float cachedMoonH = -1f;

    public AnimatedWeatherEmblemView(Context context) {
        super(context);
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setScene(WeatherScene scene, boolean isDay) {
        WeatherScene resolved = scene != null ? scene : WeatherScene.BRIGHT_SUNLIGHT;
        if (this.scene == resolved && this.isDay == isDay) return;
        this.scene = resolved;
        this.isDay = isDay;
        invalidate();
    }

    public void setViewportVisible(boolean visible) {
        if (this.viewportVisible == visible) return;
        this.viewportVisible = visible;
        if (visible) {
            resumeAnimation();
        } else {
            pauseAnimation();
        }
    }

    public void resumeAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        if (!running && viewportVisible && isAttachedToWindow() && getVisibility() == VISIBLE) {
            running = true;
            lastNanos = 0L;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    public void pauseAnimation() {
        if (running) {
            running = false;
            Choreographer.getInstance().removeFrameCallback(this);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        resumeAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        pauseAnimation();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            resumeAnimation();
        } else {
            pauseAnimation();
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        if (lastNanos != 0L) {
            float dt = Math.min(0.05f, (frameTimeNanos - lastNanos) / 1_000_000_000f);
            elapsed += dt;
            invalidate();
        }
        lastNanos = frameTimeNanos;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float u = Math.min(w, h) / 48f;

        switch (scene) {
            case BRIGHT_SUNLIGHT:
                drawSun(canvas, cx, cy, u, 0xFFFFD54F, false);
                break;
            case HEAT_WAVE:
                drawSun(canvas, cx, cy, u, 0xFFFF9100, true);
                break;
            case CLEAR_NIGHT: {
                if (cachedMoonW != w || cachedMoonH != h) {
                    cachedMoonW = w;
                    cachedMoonH = h;
                    moonCrescentPath.reset();
                    moonCutPath.reset();
                    moonCrescentPath.addCircle(cx, cy, 11f * u, Path.Direction.CW);
                    moonCutPath.addCircle(cx + 5f * u, cy - 3f * u, 9.5f * u, Path.Direction.CW);
                    moonCrescentPath.op(moonCutPath, Path.Op.DIFFERENCE);
                }
                float bob = (float) Math.sin(elapsed * 1.6f) * 1.5f * u;
                fillPaint.setColor(0xFFE3EEFF);
                fillPaint.setAlpha(255);
                int saveMoon = canvas.save();
                canvas.translate(0f, bob);
                canvas.drawPath(moonCrescentPath, fillPaint);
                canvas.restoreToCount(saveMoon);
                // Twinkling stars
                float a1 = 0.4f + 0.6f * (float) Math.abs(Math.sin(elapsed * 2.2f));
                fillPaint.setColor(0xFFFFFFFF);
                fillPaint.setAlpha((int) (255 * a1));
                canvas.drawCircle(cx - 14f * u, cy - 11f * u, 1.8f * u, fillPaint);
                canvas.drawCircle(cx + 13f * u, cy + 10f * u, 1.5f * u, fillPaint);
                fillPaint.setAlpha(255);
                break;
            }
            case RAIN:
            case THUNDERSTORM: {
                float bob = (float) Math.sin(elapsed * 2.0f) * 1.2f * u;
                drawCloud(canvas, cx, cy - 3f * u + bob, u, scene == WeatherScene.THUNDERSTORM ? 0xFFB0BEC5 : 0xFFEBF4FC);
                strokePaint.setColor(0xFF7CC6FF);
                strokePaint.setStrokeWidth(2.4f * u);
                for (int i = -1; i <= 1; i++) {
                    float phase = (elapsed * 2.4f + (i + 1) * 0.33f) % 1f;
                    float rx = cx + i * 7f * u - phase * 2.5f * u;
                    float ry = cy + 6f * u + phase * 10f * u;
                    strokePaint.setAlpha((int) ((1f - phase) * 230));
                    canvas.drawLine(rx, ry, rx - 2f * u, ry + 5.5f * u, strokePaint);
                }
                strokePaint.setAlpha(255);
                if (scene == WeatherScene.THUNDERSTORM) {
                    float flash = (float) Math.max(0.25, Math.sin(elapsed * 4.0f));
                    fillPaint.setColor(0xFFFFD54F);
                    fillPaint.setAlpha((int) (255 * flash));
                    boltPath.reset();
                    boltPath.moveTo(cx + 1f * u, cy + 4f * u);
                    boltPath.lineTo(cx - 4f * u, cy + 11f * u);
                    boltPath.lineTo(cx + 0.5f * u, cy + 11f * u);
                    boltPath.lineTo(cx - 2f * u, cy + 18f * u);
                    boltPath.lineTo(cx + 5f * u, cy + 9.5f * u);
                    boltPath.lineTo(cx + 1f * u, cy + 9.5f * u);
                    boltPath.close();
                    canvas.drawPath(boltPath, fillPaint);
                    fillPaint.setAlpha(255);
                }
                break;
            }
            case SNOW: {
                float bob = (float) Math.sin(elapsed * 1.5f) * 1.2f * u;
                drawCloud(canvas, cx, cy - 3f * u + bob, u, 0xFFF2F8FF);
                fillPaint.setColor(0xFFFFFFFF);
                for (int i = -1; i <= 1; i++) {
                    float phase = (elapsed * 0.9f + (i + 1) * 0.35f) % 1f;
                    float sx = cx + i * 7.5f * u + (float) Math.sin(elapsed * 3f + i) * 2f * u;
                    float sy = cy + 6f * u + phase * 11f * u;
                    fillPaint.setAlpha((int) ((1f - phase) * 240));
                    canvas.drawCircle(sx, sy, 2.2f * u, fillPaint);
                }
                fillPaint.setAlpha(255);
                break;
            }
            case FOG:
            case HAZE: {
                int barColor = scene == WeatherScene.HAZE ? 0xFFF5DFB5 : 0xFFEAF2F8;
                if (scene == WeatherScene.HAZE) {
                    fillPaint.setColor(0xFFFFD180);
                    fillPaint.setAlpha(190);
                    canvas.drawCircle(cx, cy - 6f * u, 7.5f * u, fillPaint);
                    fillPaint.setAlpha(255);
                }
                strokePaint.setColor(barColor);
                strokePaint.setStrokeWidth(3.2f * u);
                for (int i = 0; i < 3; i++) {
                    float shift = (float) Math.sin(elapsed * 1.5f + i * 1.2f) * 4.5f * u;
                    float y = cy - 4f * u + i * 7f * u;
                    strokePaint.setAlpha(210 - i * 35);
                    canvas.drawLine(cx - 14f * u + shift, y, cx + 14f * u + shift, y, strokePaint);
                }
                strokePaint.setAlpha(255);
                break;
            }
            case CLOUDY:
            default: {
                if (isDay) {
                    fillPaint.setColor(0xFFFFCA28);
                    canvas.drawCircle(cx + 8f * u, cy - 7f * u, 7f * u, fillPaint);
                }
                float bob = (float) Math.sin(elapsed * 1.5f) * 1.4f * u;
                drawCloud(canvas, cx - 1f * u, cy + 2f * u + bob, u, 0xFFF2F8FC);
                break;
            }
        }
    }

    private void drawSun(Canvas canvas, float cx, float cy, float u, int coreColor, boolean heatPulse) {
        float pulse = 1f + (heatPulse ? 0.10f : 0.05f) * (float) Math.sin(elapsed * (heatPulse ? 3.5f : 2.2f));
        fillPaint.setColor(coreColor);
        fillPaint.setAlpha(60);
        canvas.drawCircle(cx, cy, 18f * u * pulse, fillPaint);
        fillPaint.setAlpha(255);
        canvas.drawCircle(cx, cy, 10.5f * u, fillPaint);

        int save = canvas.save();
        canvas.rotate(elapsed * (heatPulse ? 28f : 16f), cx, cy);
        strokePaint.setColor(0xFFFFF59D);
        strokePaint.setStrokeWidth(2.6f * u);
        for (int i = 0; i < 8; i++) {
            double ang = Math.toRadians(i * 45.0);
            float r1 = 13.5f * u;
            float r2 = 18.5f * u * pulse;
            canvas.drawLine(
                    cx + (float) Math.cos(ang) * r1,
                    cy + (float) Math.sin(ang) * r1,
                    cx + (float) Math.cos(ang) * r2,
                    cy + (float) Math.sin(ang) * r2,
                    strokePaint
            );
        }
        canvas.restoreToCount(save);
    }

    private void drawCloud(Canvas canvas, float cx, float cy, float u, int color) {
        fillPaint.setColor(color);
        canvas.drawCircle(cx - 7f * u, cy + 2f * u, 7.2f * u, fillPaint);
        canvas.drawCircle(cx + 1f * u, cy - 2.5f * u, 9.2f * u, fillPaint);
        canvas.drawCircle(cx + 9f * u, cy + 2.2f * u, 6.4f * u, fillPaint);
        canvas.drawRoundRect(cx - 13.5f * u, cy + 1f * u, cx + 14.5f * u, cy + 9f * u, 4f * u, 4f * u, fillPaint);
    }
}
