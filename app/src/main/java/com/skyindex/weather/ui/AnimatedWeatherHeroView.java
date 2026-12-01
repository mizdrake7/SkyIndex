package com.skyindex.weather.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.view.Choreographer;
import android.view.View;

import com.skyindex.weather.model.WeatherModels.WeatherScene;

import java.util.Random;

/**
 * Hardware-accelerated, zero-allocation-per-frame animated weather hero background
 * inspired by HyperOS 3 Weather sky & particle layers.
 *
 * Supports:
 *  - Bright Sunlight (radiant solar halo, rotating volumetric sunbeams, floating lens bokeh)
 *  - Heat Wave (scorching solar corona, rising convective shimmer waves, thermal embers)
 *  - Rain & Thunderstorm (3-depth slanted rain streaks, splash ripples, ambient lightning)
 *  - Snow (3-depth drifting snowflakes with horizontal sinusoidal sway & frosted mist)
 *  - Fog (4 overlapping drifting volumetric mist banks)
 *  - Haze (warm dusty atmospheric veil, muted sun disc, drifting particulate haze)
 *  - Cloudy & Clear Night (soft drifting cloud pillows / twinkling starfield + moon)
 */
public final class AnimatedWeatherHeroView extends View implements Choreographer.FrameCallback {

    private static final int PARTICLE_COUNT = 68;
    private static final int RIPPLE_COUNT = 14;
    private static final int CLOUD_COUNT = 6;

    private static final float[] SKY_POSITIONS = {0f, 0.52f, 1f};
    private static final float[] GLOW_POSITIONS = {0f, 0.32f, 1f};
    private static final int[] SCRIM_COLORS = {0x00000000, 0x38050A14, 0x7A050A14};
    private static final float[] SCRIM_POSITIONS = {0f, 0.58f, 1f};
    private static final int[] SKY_SUNLIGHT = {0xFF0E6CE8, 0xFF2FA3F7, 0xFF69C8FF};
    private static final int[] SKY_HEAT = {0xFFB83214, 0xFFE8641C, 0xFFF5A132};
    private static final int[] SKY_RAIN_DAY = {0xFF1F344D, 0xFF324F6E, 0xFF47698A};
    private static final int[] SKY_RAIN_NIGHT = {0xFF0E1B2B, 0xFF182C44, 0xFF233D5A};
    private static final int[] SKY_STORM = {0xFF121829, 0xFF232C47, 0xFF333F5E};
    private static final int[] SKY_SNOW_DAY = {0xFF4E6B8A, 0xFF7090B0, 0xFF97B4CF};
    private static final int[] SKY_SNOW_NIGHT = {0xFF1A283D, 0xFF283C59, 0xFF3B5578};
    private static final int[] SKY_FOG_DAY = {0xFF5A6D7E, 0xFF7B8E9E, 0xFF9CAEBD};
    private static final int[] SKY_FOG_NIGHT = {0xFF25323F, 0xFF384959, 0xFF4C6073};
    private static final int[] SKY_HAZE_DAY = {0xFF8A7556, 0xFFA9926E, 0xFFC2AC89};
    private static final int[] SKY_HAZE_NIGHT = {0xFF3F362B, 0xFF564B3C, 0xFF6D604E};
    private static final int[] SKY_NIGHT = {0xFF09132B, 0xFF12244A, 0xFF1E3A6E};
    private static final int[] SKY_CLOUDY_DAY = {0xFF355D8A, 0xFF5680AD, 0xFF7BA2C9};
    private static final int[] SKY_CLOUDY_NIGHT = {0xFF152338, 0xFF223654, 0xFF314B70};
    private static final int[] GLOW_SUNLIGHT = {0xE6FFF7CC, 0x66FFE184, 0x00FFE184};
    private static final int[] GLOW_HEAT = {0xF2FFF0B3, 0x8CFF9436, 0x00FF5722};
    private static final int[] GLOW_HAZE = {0x80F5DFB0, 0x33D9BA82, 0x00D9BA82};
    private static final int[] GLOW_NIGHT = {0x80DCEBFF, 0x268BB8FF, 0x008BB8FF};
    private static final int[] GLOW_DEFAULT = {0x28FFFFFF, 0x10FFFFFF, 0x00FFFFFF};

    private WeatherScene scene = WeatherScene.BRIGHT_SUNLIGHT;
    private boolean isDay = true;
    private boolean isHeavy = false;
    private boolean running = false;
    private boolean viewportVisible = true;
    private long lastFrameNanos = 0L;
    private float elapsedSec = 0f;
    private float lightningAlpha = 0f;
    private float nextLightningAt = 3.5f;

    private float cornerRadiusPx;
    private final Path clipPath = new Path();
    private final RectF boundsRect = new RectF();
    private final Path moonPath = new Path();
    private final Path moonCutPath = new Path();

    // Reusable Paints (never allocated inside onDraw)
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mistPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wavePath = new Path();

    // Particle pool (reused across all scenes)
    private final float[] px = new float[PARTICLE_COUNT];
    private final float[] py = new float[PARTICLE_COUNT];
    private final float[] pSpeed = new float[PARTICLE_COUNT];
    private final float[] pSize = new float[PARTICLE_COUNT];
    private final float[] pPhase = new float[PARTICLE_COUNT];
    private final float[] pDepth = new float[PARTICLE_COUNT];

    // Rain splash ripples
    private final float[] rx = new float[RIPPLE_COUNT];
    private final float[] ry = new float[RIPPLE_COUNT];
    private final float[] rAge = new float[RIPPLE_COUNT];

    // Mist / cloud layers
    private final float[] cx = new float[CLOUD_COUNT];
    private final float[] cy = new float[CLOUD_COUNT];
    private final float[] cRad = new float[CLOUD_COUNT];
    private final float[] cSpeed = new float[CLOUD_COUNT];

    private final Random random = new Random(2026L);
    private float density = 1f;

    public AnimatedWeatherHeroView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        cornerRadiusPx = 28f * density;

        rayPaint.setStyle(Paint.Style.FILL);
        particlePaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        mistPaint.setStyle(Paint.Style.FILL);
        flashPaint.setStyle(Paint.Style.FILL);

        initPools();
    }

    public void setCornerRadiusDp(float dp) {
        float px = dp * density;
        if (Math.abs(this.cornerRadiusPx - px) < 0.5f) return;
        this.cornerRadiusPx = px;
        rebuildClipAndShaders(getWidth(), getHeight());
        invalidate();
    }

    public void setWeatherScene(WeatherScene newScene, boolean isDay, boolean isHeavy) {
        if (newScene == null) newScene = WeatherScene.BRIGHT_SUNLIGHT;
        if (this.scene == newScene && this.isDay == isDay && this.isHeavy == isHeavy && bgPaint.getShader() != null) {
            return;
        }
        this.scene = newScene;
        this.isDay = isDay;
        this.isHeavy = isHeavy;
        this.lightningAlpha = 0f;
        this.nextLightningAt = elapsedSec + 2.5f + random.nextFloat() * 4f;
        rebuildClipAndShaders(getWidth(), getHeight());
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

    public WeatherScene getWeatherScene() {
        return scene;
    }

    public void resumeAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        if (!running && viewportVisible && isAttachedToWindow() && getVisibility() == VISIBLE) {
            running = true;
            lastFrameNanos = 0L;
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
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildClipAndShaders(w, h);
    }

    private void initPools() {
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            px[i] = random.nextFloat();
            py[i] = random.nextFloat();
            pDepth[i] = 0.35f + random.nextFloat() * 0.65f;
            pSpeed[i] = 0.25f + random.nextFloat() * 0.75f;
            pSize[i] = 0.5f + random.nextFloat() * 1.0f;
            pPhase[i] = random.nextFloat() * 6.28318f;
        }
        for (int i = 0; i < RIPPLE_COUNT; i++) {
            rx[i] = 0.08f + random.nextFloat() * 0.84f;
            ry[i] = 0.65f + random.nextFloat() * 0.32f;
            rAge[i] = random.nextFloat();
        }
        for (int i = 0; i < CLOUD_COUNT; i++) {
            cx[i] = random.nextFloat();
            cy[i] = 0.14f + (i / (float) CLOUD_COUNT) * 0.68f;
            cRad[i] = 0.26f + random.nextFloat() * 0.24f;
            cSpeed[i] = 0.015f + random.nextFloat() * 0.03f;
        }
    }

    private void rebuildClipAndShaders(int w, int h) {
        if (w <= 0 || h <= 0) return;

        boundsRect.set(0f, 0f, w, h);
        clipPath.reset();
        clipPath.addRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW);

        int[] colors = skyColorsForScene(scene, isDay);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, w * 0.25f, h,
                colors,
                SKY_POSITIONS,
                Shader.TileMode.CLAMP
        ));

        // Subtle legibility scrim at bottom-left where hero text lives
        scrimPaint.setShader(new LinearGradient(
                0f, h * 0.35f, 0f, h,
                SCRIM_COLORS,
                SCRIM_POSITIONS,
                Shader.TileMode.CLAMP
        ));

        // Sun / moon / haze radial glow anchored upper-right
        float gx = w * 0.82f;
        float gy = h * 0.22f;
        float gRad = Math.max(w, h) * 0.68f;
        int[] glowCols = glowColorsForScene(scene);
        glowPaint.setShader(new RadialGradient(
                gx, gy, gRad,
                glowCols,
                GLOW_POSITIONS,
                Shader.TileMode.CLAMP
        ));

        moonPath.reset();
        moonCutPath.reset();
        moonPath.addCircle(gx, gy, 18f * density, Path.Direction.CW);
        moonCutPath.addCircle(gx + 7f * density, gy - 4f * density, 16f * density, Path.Direction.CW);
        moonPath.op(moonCutPath, Path.Op.DIFFERENCE);
    }

    private static int[] skyColorsForScene(WeatherScene s, boolean day) {
        switch (s) {
            case BRIGHT_SUNLIGHT:
                return SKY_SUNLIGHT;
            case HEAT_WAVE:
                return SKY_HEAT;
            case RAIN:
                return day ? SKY_RAIN_DAY : SKY_RAIN_NIGHT;
            case THUNDERSTORM:
                return SKY_STORM;
            case SNOW:
                return day ? SKY_SNOW_DAY : SKY_SNOW_NIGHT;
            case FOG:
                return day ? SKY_FOG_DAY : SKY_FOG_NIGHT;
            case HAZE:
                return day ? SKY_HAZE_DAY : SKY_HAZE_NIGHT;
            case CLEAR_NIGHT:
                return SKY_NIGHT;
            case CLOUDY:
            default:
                return day ? SKY_CLOUDY_DAY : SKY_CLOUDY_NIGHT;
        }
    }

    private static int[] glowColorsForScene(WeatherScene s) {
        switch (s) {
            case BRIGHT_SUNLIGHT:
                return GLOW_SUNLIGHT;
            case HEAT_WAVE:
                return GLOW_HEAT;
            case HAZE:
                return GLOW_HAZE;
            case CLEAR_NIGHT:
                return GLOW_NIGHT;
            default:
                return GLOW_DEFAULT;
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        if (lastFrameNanos != 0L) {
            float dt = (frameTimeNanos - lastFrameNanos) / 1_000_000_000f;
            if (dt > 0.05f) dt = 0.05f; // clamp after background resume
            stepSimulation(dt);
            invalidate();
        }
        lastFrameNanos = frameTimeNanos;
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void stepSimulation(float dt) {
        elapsedSec += dt;

        switch (scene) {
            case RAIN:
            case THUNDERSTORM: {
                float mult = (scene == WeatherScene.THUNDERSTORM || isHeavy) ? 1.55f : 1.15f;
                for (int i = 0; i < PARTICLE_COUNT; i++) {
                    float vy = (0.95f + pSpeed[i] * 0.95f) * pDepth[i] * mult;
                    float vx = -0.18f * pDepth[i] * mult;
                    px[i] += vx * dt;
                    py[i] += vy * dt;
                    if (py[i] > 1.08f) {
                        py[i] = -0.08f - random.nextFloat() * 0.15f;
                        px[i] = random.nextFloat() * 1.25f;
                    }
                    if (px[i] < -0.15f) px[i] += 1.25f;
                }
                for (int i = 0; i < RIPPLE_COUNT; i++) {
                    rAge[i] += dt * (1.25f + (i % 3) * 0.25f);
                    if (rAge[i] > 1f) {
                        rAge[i] = 0f;
                        rx[i] = 0.06f + random.nextFloat() * 0.88f;
                        ry[i] = 0.68f + random.nextFloat() * 0.29f;
                    }
                }
                if (scene == WeatherScene.THUNDERSTORM) {
                    if (elapsedSec >= nextLightningAt) {
                        lightningAlpha = 0.68f;
                        nextLightningAt = elapsedSec + 3.2f + random.nextFloat() * 5.0f;
                    }
                    if (lightningAlpha > 0f) {
                        lightningAlpha = Math.max(0f, lightningAlpha - dt * 2.8f);
                    }
                }
                break;
            }
            case SNOW: {
                for (int i = 0; i < PARTICLE_COUNT; i++) {
                    float vy = (0.09f + pSpeed[i] * 0.13f) * pDepth[i];
                    float sway = (float) Math.sin(elapsedSec * (1.2f + pDepth[i]) + pPhase[i]) * 0.045f * pDepth[i];
                    py[i] += vy * dt;
                    px[i] += sway * dt;
                    if (py[i] > 1.05f) {
                        py[i] = -0.05f;
                        px[i] = random.nextFloat();
                    }
                    if (px[i] < -0.05f) px[i] = 1.05f;
                    if (px[i] > 1.05f) px[i] = -0.05f;
                }
                break;
            }
            case FOG:
            case CLOUDY: {
                float speedScale = (scene == WeatherScene.FOG) ? 0.65f : 0.9f;
                for (int i = 0; i < CLOUD_COUNT; i++) {
                    cx[i] += cSpeed[i] * speedScale * dt;
                    if (cx[i] > 1.38f) cx[i] = -0.38f;
                }
                break;
            }
            case HAZE: {
                for (int i = 0; i < CLOUD_COUNT; i++) {
                    cx[i] += cSpeed[i] * 0.75f * dt;
                    if (cx[i] > 1.35f) cx[i] = -0.35f;
                }
                for (int i = 0; i < PARTICLE_COUNT; i++) {
                    px[i] += (0.04f + pSpeed[i] * 0.06f) * pDepth[i] * dt;
                    py[i] += (float) Math.sin(elapsedSec * 0.8f + pPhase[i]) * 0.01f * dt;
                    if (px[i] > 1.08f) {
                        px[i] = -0.08f;
                        py[i] = random.nextFloat();
                    }
                }
                break;
            }
            case HEAT_WAVE: {
                for (int i = 0; i < PARTICLE_COUNT; i++) {
                    py[i] -= (0.08f + pSpeed[i] * 0.12f) * pDepth[i] * dt;
                    px[i] += (float) Math.sin(elapsedSec * 2.4f + pPhase[i]) * 0.025f * dt;
                    if (py[i] < -0.06f) {
                        py[i] = 1.06f;
                        px[i] = random.nextFloat();
                    }
                }
                break;
            }
            case BRIGHT_SUNLIGHT:
            case CLEAR_NIGHT:
            default: {
                for (int i = 0; i < PARTICLE_COUNT; i++) {
                    px[i] += 0.008f * pDepth[i] * dt;
                    if (px[i] > 1.05f) px[i] = -0.05f;
                }
                break;
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        int save = canvas.save();
        canvas.clipPath(clipPath);

        // 1. Sky gradient base
        canvas.drawRect(0f, 0f, w, h, bgPaint);

        // 2. Scene-specific animated atmospheric layers
        switch (scene) {
            case BRIGHT_SUNLIGHT:
                drawBrightSunlight(canvas, w, h);
                break;
            case HEAT_WAVE:
                drawHeatWave(canvas, w, h);
                break;
            case RAIN:
            case THUNDERSTORM:
                drawRain(canvas, w, h);
                break;
            case SNOW:
                drawSnow(canvas, w, h);
                break;
            case FOG:
                drawFog(canvas, w, h);
                break;
            case HAZE:
                drawHaze(canvas, w, h);
                break;
            case CLEAR_NIGHT:
                drawClearNight(canvas, w, h);
                break;
            case CLOUDY:
            default:
                drawCloudy(canvas, w, h);
                break;
        }

        // 3. Contrast legibility scrim
        canvas.drawRect(0f, 0f, w, h, scrimPaint);

        canvas.restoreToCount(save);
    }

    private void drawBrightSunlight(Canvas canvas, int w, int h) {
        float sunX = w * 0.82f;
        float sunY = h * 0.22f;

        // Radiant solar halo
        canvas.drawRect(0f, 0f, w, h, glowPaint);

        // Slowly rotating soft volumetric sunbeams
        int raySave = canvas.save();
        canvas.translate(sunX, sunY);
        canvas.rotate(elapsedSec * 6.5f);
        float beamLen = Math.max(w, h) * 0.85f;
        for (int i = 0; i < 8; i++) {
            float angle = i * 45f;
            int s2 = canvas.save();
            canvas.rotate(angle);
            float pulse = 0.65f + 0.35f * (float) Math.sin(elapsedSec * 1.4f + i * 0.9f);
            rayPaint.setColor(0xFFFFFFFF);
            rayPaint.setAlpha((int) (26 * pulse));
            wavePath.reset();
            wavePath.moveTo(0f, 0f);
            wavePath.lineTo(-14f * density, beamLen);
            wavePath.lineTo(14f * density, beamLen);
            wavePath.close();
            canvas.drawPath(wavePath, rayPaint);
            canvas.restoreToCount(s2);
        }
        canvas.restoreToCount(raySave);

        // Crisp glowing sun core
        float corePulse = 1f + 0.04f * (float) Math.sin(elapsedSec * 2.0f);
        particlePaint.setColor(0xFFFFFBE0);
        particlePaint.setAlpha(235);
        canvas.drawCircle(sunX, sunY, 26f * density * corePulse, particlePaint);
        particlePaint.setAlpha(75);
        canvas.drawCircle(sunX, sunY, 44f * density * corePulse, particlePaint);

        // Subtle drifting sunlit lens bokeh
        for (int i = 0; i < 14; i++) {
            float bx = px[i] * w;
            float by = py[i] * h;
            float rad = (6f + pSize[i] * 14f) * density;
            float alpha = (0.35f + 0.65f * (float) Math.sin(elapsedSec * 0.9f + pPhase[i]));
            particlePaint.setColor(0xFFFFF4C2);
            particlePaint.setAlpha((int) (28 * Math.max(0.1f, alpha)));
            canvas.drawCircle(bx, by, rad, particlePaint);
        }
    }

    private void drawHeatWave(Canvas canvas, int w, int h) {
        float sunX = w * 0.82f;
        float sunY = h * 0.20f;

        // Intense solar corona
        canvas.drawRect(0f, 0f, w, h, glowPaint);

        float pulse = 1f + 0.07f * (float) Math.sin(elapsedSec * 3.1f);
        particlePaint.setColor(0xFFFFF3C4);
        particlePaint.setAlpha(240);
        canvas.drawCircle(sunX, sunY, 28f * density * pulse, particlePaint);
        particlePaint.setColor(0xFFFFB74D);
        particlePaint.setAlpha(90);
        canvas.drawCircle(sunX, sunY, 54f * density * pulse, particlePaint);

        // Shimmering horizontal convective heat-wave ribbons
        strokePaint.setColor(0xFFFFE0B2);
        int waveCount = 5;
        for (int wIdx = 0; wIdx < waveCount; wIdx++) {
            float baseY = h * (0.28f + wIdx * 0.145f);
            float amp = (4.5f + wIdx * 1.1f) * density;
            float freq = 0.022f + wIdx * 0.003f;
            float phase = elapsedSec * (3.6f + wIdx * 0.45f) + wIdx * 1.7f;
            strokePaint.setStrokeWidth((1.8f + (wIdx % 2) * 0.9f) * density);
            strokePaint.setAlpha(46 - wIdx * 5);

            wavePath.reset();
            int steps = 24;
            for (int s = 0; s <= steps; s++) {
                float x = (s / (float) steps) * w;
                float y = baseY + (float) Math.sin(x * freq + phase) * amp;
                if (s == 0) wavePath.moveTo(x, y);
                else wavePath.lineTo(x, y);
            }
            canvas.drawPath(wavePath, strokePaint);
        }

        // Rising thermal dust motes
        for (int i = 0; i < 28; i++) {
            float x = px[i] * w;
            float y = py[i] * h;
            float r = (1.6f + pSize[i] * 2.2f) * density;
            particlePaint.setColor(0xFFFFECB3);
            particlePaint.setAlpha((int) (45 + 65 * pDepth[i]));
            canvas.drawCircle(x, y, r, particlePaint);
        }
    }

    private void drawRain(Canvas canvas, int w, int h) {
        // Subtle storm cloud overhang at top
        mistPaint.setColor(0xFF0A1424);
        for (int i = 0; i < 4; i++) {
            float x = ((i * 0.32f + elapsedSec * 0.012f) % 1.35f - 0.15f) * w;
            mistPaint.setAlpha(48);
            canvas.drawCircle(x, h * 0.04f, w * 0.28f, mistPaint);
        }

        // Multi-depth slanted rain streaks
        int count = (scene == WeatherScene.THUNDERSTORM || isHeavy) ? PARTICLE_COUNT : 46;
        for (int i = 0; i < count; i++) {
            float x = px[i] * w;
            float y = py[i] * h;
            float len = (14f + 20f * pDepth[i]) * density;
            float dx = -len * 0.20f;
            strokePaint.setColor(0xFFD9EEFF);
            strokePaint.setStrokeWidth((0.9f + 1.15f * pDepth[i]) * density);
            strokePaint.setAlpha((int) (75 + 145 * pDepth[i]));
            canvas.drawLine(x, y, x + dx, y + len, strokePaint);
        }

        // Splash ripple rings near bottom of card
        strokePaint.setStrokeWidth(1.1f * density);
        for (int i = 0; i < RIPPLE_COUNT; i++) {
            float age = rAge[i];
            float cxp = rx[i] * w;
            float cyp = ry[i] * h;
            float radX = (4f + age * 15f) * density;
            float radY = radX * 0.36f;
            strokePaint.setColor(0xFFE3F2FD);
            strokePaint.setAlpha((int) ((1f - age) * 95));
            canvas.drawOval(cxp - radX, cyp - radY, cxp + radX, cyp + radY, strokePaint);
        }

        // Ambient lightning flash for thunderstorm
        if (scene == WeatherScene.THUNDERSTORM && lightningAlpha > 0.01f) {
            flashPaint.setColor(0xFFE8F1FF);
            flashPaint.setAlpha((int) (lightningAlpha * 255));
            canvas.drawRect(0f, 0f, w, h, flashPaint);
        }
    }

    private void drawSnow(Canvas canvas, int w, int h) {
        // Soft frosty bottom mist
        mistPaint.setColor(0xFFE8F4FF);
        mistPaint.setAlpha(30);
        canvas.drawOval(-w * 0.1f, h * 0.78f, w * 1.1f, h * 1.25f, mistPaint);

        // 3-depth soft snowflakes
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            float x = px[i] * w;
            float y = py[i] * h;
            float r = (1.6f + 3.4f * pDepth[i] * pSize[i]) * density;
            float twinkle = 0.72f + 0.28f * (float) Math.sin(elapsedSec * 2.2f + pPhase[i]);
            particlePaint.setColor(0xFFFFFFFF);
            particlePaint.setAlpha((int) ((85 + 150 * pDepth[i]) * twinkle));
            canvas.drawCircle(x, y, r, particlePaint);
        }
    }

    private void drawFog(Canvas canvas, int w, int h) {
        // Overlapping drifting translucent fog bands
        for (int i = 0; i < CLOUD_COUNT; i++) {
            float x = cx[i] * w;
            float y = cy[i] * h;
            float rxp = w * (0.42f + cRad[i] * 0.5f);
            float ryp = h * (0.18f + (i % 3) * 0.06f);
            mistPaint.setColor(0xFFEFF5FA);
            mistPaint.setAlpha(40 + (i % 3) * 14);
            canvas.drawOval(x - rxp, y - ryp, x + rxp, y + ryp, mistPaint);
        }
        // Subtle drifting horizontal mist veils
        strokePaint.setColor(0xFFFFFFFF);
        for (int i = 0; i < 4; i++) {
            float y = h * (0.24f + i * 0.19f);
            float offset = (float) Math.sin(elapsedSec * 0.45f + i * 1.5f) * 24f * density;
            strokePaint.setStrokeWidth(18f * density);
            strokePaint.setAlpha(20);
            canvas.drawLine(-40f + offset, y, w + 40f + offset, y, strokePaint);
        }
    }

    private void drawHaze(Canvas canvas, int w, int h) {
        // Diffused muted sun behind dusty veil
        canvas.drawRect(0f, 0f, w, h, glowPaint);
        particlePaint.setColor(0xFFF6E3BA);
        particlePaint.setAlpha(115);
        canvas.drawCircle(w * 0.82f, h * 0.22f, 24f * density, particlePaint);

        // Drifting warm dusty haze bands
        for (int i = 0; i < CLOUD_COUNT; i++) {
            float x = cx[i] * w;
            float y = cy[i] * h;
            float rxp = w * 0.48f;
            float ryp = h * 0.16f;
            mistPaint.setColor(0xFFE8D5B5);
            mistPaint.setAlpha(34 + (i % 2) * 14);
            canvas.drawOval(x - rxp, y - ryp, x + rxp, y + ryp, mistPaint);
        }

        // Fine drifting particulate haze streaks
        for (int i = 0; i < 36; i++) {
            float x = px[i] * w;
            float y = py[i] * h;
            float r = (1.2f + pSize[i] * 1.6f) * density;
            particlePaint.setColor(0xFFF3E2C2);
            particlePaint.setAlpha((int) (35 + 55 * pDepth[i]));
            canvas.drawCircle(x, y, r, particlePaint);
        }
    }

    private void drawCloudy(Canvas canvas, int w, int h) {
        for (int i = 0; i < CLOUD_COUNT; i++) {
            float x = cx[i] * w;
            float y = h * (0.14f + (i % 3) * 0.16f);
            float rad = w * (0.18f + cRad[i] * 0.28f);
            mistPaint.setColor(isDay ? 0xFFFFFFFF : 0xFF9BB4D4);
            mistPaint.setAlpha(isDay ? 44 : 26);
            canvas.drawCircle(x, y, rad, mistPaint);
            canvas.drawCircle(x + rad * 0.62f, y + rad * 0.12f, rad * 0.72f, mistPaint);
            canvas.drawCircle(x - rad * 0.55f, y + rad * 0.16f, rad * 0.65f, mistPaint);
        }
    }

    private void drawClearNight(Canvas canvas, int w, int h) {
        canvas.drawRect(0f, 0f, w, h, glowPaint);

        // Crescent moon
        particlePaint.setColor(0xFFF0F6FF);
        particlePaint.setAlpha(235);
        canvas.drawPath(moonPath, particlePaint);

        // Twinkling starfield
        for (int i = 0; i < 42; i++) {
            float x = px[i] * w;
            float y = py[i] * h * 0.78f;
            float twinkle = 0.35f + 0.65f * (float) Math.sin(elapsedSec * (1.8f + pSpeed[i] * 2.4f) + pPhase[i]);
            particlePaint.setColor(0xFFFFFFFF);
            particlePaint.setAlpha((int) (220 * Math.max(0.15f, twinkle)));
            canvas.drawCircle(x, y, (0.9f + pSize[i] * 1.1f) * density, particlePaint);
        }
    }
}
