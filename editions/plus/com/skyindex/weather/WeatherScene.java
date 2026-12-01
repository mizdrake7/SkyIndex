package com.skyindex.weather;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;

final class WeatherScene extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect visibleBounds = new Rect();
    private final Rect crop = new Rect();
    private final RectF destination = new RectF();
    private final Path outline = new Path();
    private final Matrix hazePosition = new Matrix();
    private final Bitmap artwork;
    private final int tile;
    private final boolean day;
    private final boolean motion;
    private final PowerManager power;
    private final long startedAt = SystemClock.uptimeMillis();
    private final ViewTreeObserver.OnScrollChangedListener restartOnScroll = this::resumeVisibleScene;
    private final Runnable nextFrame = () -> {
        animating = false;
        invalidate();
    };

    private Shader darken;
    private Shader bottomShade;
    private Shader haze;
    private boolean animating;
    private boolean motionAllowed;
    private long checkMotionAt;

    WeatherScene(Context context, int code, boolean day, boolean motion) {
        super(context);
        this.day = day;
        this.motion = motion;
        tile = SkyArtwork.tile(code, day);
        artwork = SkyArtwork.picture(context, tile);
        power = context.getSystemService(PowerManager.class);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnScrollChangedListener(restartOnScroll);
    }

    @Override protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnScrollChangedListener(restartOnScroll);
        stopFrames();
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            checkMotionAt = 0;
            invalidate();
        } else stopFrames();
    }

    private void stopFrames() {
        removeCallbacks(nextFrame);
        animating = false;
    }

    private void resumeVisibleScene() {
        if (motion && !animating && getGlobalVisibleRect(visibleBounds)) invalidate();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        if (width <= 0 || height <= 0) return;
        float radius = 27 * getResources().getDisplayMetrics().density;
        outline.reset();
        outline.addRoundRect(0, 0, width, height, radius, radius, Path.Direction.CW);
        if (artwork != null) SkyArtwork.crop(artwork, width, height, crop);
        darken = new LinearGradient(0, 0, width, 0,
                new int[] {0xf00b1528, 0xc00b1528, 0x280b1528, 0x080b1528},
                new float[] {0, .39f, .80f, 1}, Shader.TileMode.CLAMP);
        bottomShade = new LinearGradient(0, height * .56f, 0, height,
                0x00101836, 0xaa0b1528, Shader.TileMode.CLAMP);
        haze = new RadialGradient(0, 0, 1,
                new int[] {0x53d9f1ff, 0x16bfdcff, 0x00d9f1ff},
                new float[] {0, .54f, 1}, Shader.TileMode.CLAMP);
    }

    private boolean shouldAnimate(long now) {
        if (!motion || !isShown() || getWindowVisibility() != VISIBLE) return false;
        if (now >= checkMotionAt) {
            motionAllowed = (power == null || !power.isPowerSaveMode())
                    && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
            checkMotionAt = now + 1000;
        }
        return motionAllowed && getGlobalVisibleRect(visibleBounds);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (darken == null) return;
        int width = getWidth(), height = getHeight();
        long now = SystemClock.uptimeMillis();
        boolean live = shouldAnimate(now);
        float seconds = live ? ((now - startedAt) % 60_000) / 1000f : 2f;
        float drift = (float) Math.sin(seconds * .58f);
        float vertical = (float) Math.cos(seconds * .46f);

        canvas.save();
        canvas.clipPath(outline);
        paint.setColor(0xffffffff);
        if (artwork != null) {
            destination.set(-width * .055f + drift * width * .044f,
                    -height * .045f + vertical * height * .030f,
                    width * 1.055f + drift * width * .044f,
                    height * 1.045f + vertical * height * .030f);
            canvas.drawBitmap(artwork, crop, destination, paint);
        } else canvas.drawColor(0xff315879);

        if (tile == 4 || tile == 5) drawParticles(canvas, seconds, width, height);
        else if (!day) drawStars(canvas, seconds, width, height);

        hazePosition.setScale(width * .38f, height * .20f);
        hazePosition.postTranslate(width * (.73f + drift * .13f), height * (.32f + vertical * .09f));
        haze.setLocalMatrix(hazePosition);
        drawShade(canvas, haze, width, height);
        drawShade(canvas, darken, width, height);
        drawShade(canvas, bottomShade, width, height);
        canvas.restore();

        if (live && !animating) {
            animating = true;
            postDelayed(nextFrame, 33);
        }
    }

    private void drawShade(Canvas canvas, Shader shader, int width, int height) {
        paint.setColor(0xffffffff);
        paint.setShader(shader);
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(null);
    }

    private void drawParticles(Canvas canvas, float seconds, int width, int height) {
        boolean snow = tile == 5;
        for (int i = 0; i < 42; i++) {
            float depth = .40f + (i % 7) * .10f;
            float y = height * ((i * .193f + seconds * (snow ? .20f : 1.24f) * depth) % 1);
            float x = width * (.35f + (i * 29 % 100) * .0065f);
            if (snow) {
                float drift = (float) Math.sin(seconds * 1.6f + i);
                paint.setColor(0xb6e6f2ff);
                canvas.drawCircle(x + drift * width * .018f, y, width * .0065f * depth, paint);
            } else {
                paint.setColor(0xabe0f2ff);
                paint.setStrokeWidth(Math.max(1, width * .003f * depth));
                canvas.drawLine(x, y, x - width * .017f * depth, y + height * .065f * depth, paint);
            }
        }
    }

    private void drawStars(Canvas canvas, float seconds, int width, int height) {
        for (int i = 0; i < 17; i++) {
            float x = width * (.43f + (i * 41 % 100) * .0056f);
            float y = height * (.07f + (i * 31 % 100) * .0059f);
            int alpha = 132 + (int) (104 * Math.sin(seconds * (1.8 + i % 4 * .22) + i));
            paint.setColor(alpha << 24 | 0xe2f1ff);
            canvas.drawCircle(x, y, width * (.0024f + i % 3 * .0012f), paint);
        }
    }
}
