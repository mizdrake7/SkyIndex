package com.skyindex.weather.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Zero-dependency pull-to-refresh container for ScrollView.
 * Properly yields to horizontal gestures (HorizontalScrollView) and cleans up animations on detach.
 */
public final class PullToRefreshLayout extends FrameLayout {

    public interface OnRefreshListener {
        void onRefresh();
    }

    public interface CanScrollUpCheck {
        boolean canScrollUp();
    }

    private static final int INVALID_POINTER = -1;

    private final int touchSlop;
    private final float triggerDistancePx;
    private final float maxDragPx;
    private final float restingOffsetPx;
    private final int indicatorSizePx;
    private final RefreshBadgeView badgeView;

    private CanScrollUpCheck canScrollUpCheck;
    private OnRefreshListener refreshListener;

    private int activePointerId = INVALID_POINTER;
    private float initialDownX;
    private float initialDownY;
    private float currentDragPx;
    private boolean isBeingDragged;
    private boolean rejectedForHorizontal;
    private boolean crossedThresholdHaptic;
    private boolean refreshing;

    public PullToRefreshLayout(Context context) {
        super(context);
        float density = context.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        triggerDistancePx = 76f * density;
        maxDragPx = 128f * density;
        restingOffsetPx = 22f * density;
        indicatorSizePx = Math.round(40f * density);

        badgeView = new RefreshBadgeView(context);
        LayoutParams lp = new LayoutParams(indicatorSizePx, indicatorSizePx, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        badgeView.setLayoutParams(lp);
        badgeView.setTranslationY(-indicatorSizePx - 12f * density);
        badgeView.setAlpha(0f);
        badgeView.setVisibility(INVISIBLE);
        super.addView(badgeView, -1, lp);
    }

    public void setCanScrollUpCheck(CanScrollUpCheck check) {
        this.canScrollUpCheck = check;
    }

    public void setOnRefreshListener(OnRefreshListener listener) {
        this.refreshListener = listener;
    }

    public void setColors(int badgeBgColor, int accentColor) {
        badgeView.setColors(badgeBgColor, accentColor);
    }

    public boolean isRefreshing() {
        return refreshing;
    }

    public void setRefreshing(boolean refreshing) {
        if (this.refreshing == refreshing) return;
        this.refreshing = refreshing;
        if (refreshing) {
            badgeView.setVisibility(VISIBLE);
            badgeView.setSpinning(true);
            badgeView.animate()
                    .translationY(restingOffsetPx)
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180)
                    .start();
        } else {
            badgeView.setSpinning(false);
            badgeView.animate()
                    .translationY(-indicatorSizePx - 12f)
                    .alpha(0f)
                    .scaleX(0.75f)
                    .scaleY(0.75f)
                    .setDuration(200)
                    .withEndAction(() -> {
                        if (!this.refreshing) {
                            badgeView.setVisibility(INVISIBLE);
                        }
                    })
                    .start();
        }
    }

    @Override
    public void addView(View child, int index, ViewGroup.LayoutParams params) {
        super.addView(child, index, params);
        // Keep the refresh badge above content children
        badgeView.bringToFront();
    }

    @Override
    protected void onDetachedFromWindow() {
        badgeView.setSpinning(false);
        badgeView.animate().cancel();
        super.onDetachedFromWindow();
    }

    private boolean canChildScrollUp() {
        if (canScrollUpCheck != null) {
            return canScrollUpCheck.canScrollUp();
        }
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child != badgeView && child.canScrollVertically(-1)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (!isEnabled() || refreshing || canChildScrollUp()) {
            return false;
        }

        final int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                activePointerId = ev.getPointerId(0);
                initialDownX = ev.getX(0);
                initialDownY = ev.getY(0);
                isBeingDragged = false;
                rejectedForHorizontal = false;
                crossedThresholdHaptic = false;
                currentDragPx = 0f;
                break;

            case MotionEvent.ACTION_MOVE: {
                if (activePointerId == INVALID_POINTER || rejectedForHorizontal) {
                    return false;
                }
                int idx = ev.findPointerIndex(activePointerId);
                if (idx < 0) return false;

                float x = ev.getX(idx);
                float y = ev.getY(idx);
                float dx = x - initialDownX;
                float dy = y - initialDownY;

                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                    rejectedForHorizontal = true;
                    return false;
                }
                if (dy > touchSlop && dy > Math.abs(dx) && !canChildScrollUp()) {
                    isBeingDragged = true;
                    badgeView.animate().cancel();
                    badgeView.setVisibility(VISIBLE);
                }
                break;
            }

            case MotionEvent.ACTION_POINTER_UP:
                onSecondaryPointerUp(ev);
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                isBeingDragged = false;
                rejectedForHorizontal = false;
                activePointerId = INVALID_POINTER;
                break;
        }
        return isBeingDragged;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!isEnabled() || refreshing) {
            return false;
        }

        final int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                activePointerId = ev.getPointerId(0);
                initialDownX = ev.getX(0);
                initialDownY = ev.getY(0);
                isBeingDragged = false;
                return true;

            case MotionEvent.ACTION_MOVE: {
                int idx = ev.findPointerIndex(activePointerId);
                if (idx < 0) return false;
                float dy = (ev.getY(idx) - initialDownY) * 0.52f;
                if (dy <= 0f) {
                    currentDragPx = 0f;
                    updatePullVisuals(0f);
                    return true;
                }
                currentDragPx = Math.min(maxDragPx, dy);
                if (!crossedThresholdHaptic && currentDragPx >= triggerDistancePx) {
                    crossedThresholdHaptic = true;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                } else if (currentDragPx < triggerDistancePx) {
                    crossedThresholdHaptic = false;
                }
                updatePullVisuals(currentDragPx);
                return true;
            }

            case MotionEvent.ACTION_POINTER_DOWN: {
                int idx = ev.getActionIndex();
                if (idx >= 0) {
                    activePointerId = ev.getPointerId(idx);
                }
                break;
            }

            case MotionEvent.ACTION_POINTER_UP:
                onSecondaryPointerUp(ev);
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean triggered = (action == MotionEvent.ACTION_UP)
                        && isBeingDragged
                        && currentDragPx >= triggerDistancePx;
                isBeingDragged = false;
                activePointerId = INVALID_POINTER;
                if (triggered) {
                    setRefreshing(true);
                    if (refreshListener != null) {
                        refreshListener.onRefresh();
                    }
                } else {
                    badgeView.animate()
                            .translationY(-indicatorSizePx - 12f)
                            .alpha(0f)
                            .scaleX(0.75f)
                            .scaleY(0.75f)
                            .setDuration(180)
                            .withEndAction(() -> {
                                if (!refreshing && !isBeingDragged) {
                                    badgeView.setVisibility(INVISIBLE);
                                }
                            })
                            .start();
                }
                currentDragPx = 0f;
                return true;
            }
        }
        return false;
    }

    private void onSecondaryPointerUp(MotionEvent ev) {
        int pointerIndex = ev.getActionIndex();
        int pointerId = ev.getPointerId(pointerIndex);
        if (pointerId == activePointerId) {
            int newPointerIndex = pointerIndex == 0 ? 1 : 0;
            if (newPointerIndex < ev.getPointerCount()) {
                activePointerId = ev.getPointerId(newPointerIndex);
            } else {
                activePointerId = INVALID_POINTER;
            }
        }
    }

    private void updatePullVisuals(float dragPx) {
        float progress = Math.min(1f, dragPx / triggerDistancePx);
        float y = -indicatorSizePx + dragPx * 0.72f;
        badgeView.setVisibility(VISIBLE);
        badgeView.setTranslationY(y);
        badgeView.setAlpha(Math.min(1f, progress * 1.35f));
        float scale = 0.72f + 0.28f * progress;
        badgeView.setScaleX(scale);
        badgeView.setScaleY(scale);
        badgeView.setPullProgress(progress);
    }

    private static final class RefreshBadgeView extends View implements Choreographer.FrameCallback {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrowPath = new Path();
        private final RectF arcRect = new RectF();

        private float pullProgress = 0f;
        private boolean spinning = false;
        private long lastNanos = 0L;
        private float spinAngle = 0f;
        private final float density;

        RefreshBadgeView(Context context) {
            super(context);
            density = context.getResources().getDisplayMetrics().density;
            bgPaint.setStyle(Paint.Style.FILL);
            bgPaint.setColor(0xFF1B273A);

            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1.2f * density);
            borderPaint.setColor(0x33FFFFFF);

            arcPaint.setStyle(Paint.Style.STROKE);
            arcPaint.setStrokeWidth(2.6f * density);
            arcPaint.setStrokeCap(Paint.Cap.ROUND);
            arcPaint.setColor(0xFFA8E9C8);
        }

        void setColors(int bgColor, int accentColor) {
            bgPaint.setColor(bgColor);
            arcPaint.setColor(accentColor);
            invalidate();
        }

        void setPullProgress(float progress) {
            this.pullProgress = Math.max(0f, Math.min(1f, progress));
            invalidate();
        }

        void setSpinning(boolean spinning) {
            if (this.spinning == spinning) return;
            this.spinning = spinning;
            if (spinning) {
                lastNanos = 0L;
                Choreographer.getInstance().postFrameCallback(this);
            } else {
                Choreographer.getInstance().removeFrameCallback(this);
            }
            invalidate();
        }

        @Override
        protected void onDetachedFromWindow() {
            spinning = false;
            Choreographer.getInstance().removeFrameCallback(this);
            super.onDetachedFromWindow();
        }

        @Override
        public void doFrame(long frameTimeNanos) {
            if (!spinning) return;
            if (lastNanos != 0L) {
                float dt = Math.min(0.05f, (frameTimeNanos - lastNanos) / 1_000_000_000f);
                spinAngle = (spinAngle + dt * 380f) % 360f;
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
            float r = Math.min(w, h) * 0.46f;
            canvas.drawCircle(cx, cy, r, bgPaint);
            canvas.drawCircle(cx, cy, r, borderPaint);

            float arcR = r * 0.52f;
            arcRect.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR);

            if (spinning) {
                arcPaint.setAlpha(255);
                float sweep = 210f + 70f * (float) Math.sin(Math.toRadians(spinAngle * 0.8f));
                canvas.drawArc(arcRect, spinAngle - 90f, sweep, false, arcPaint);
            } else {
                arcPaint.setAlpha((int) (140 + 115 * pullProgress));
                float startAngle = -90f + pullProgress * 110f;
                float sweepAngle = 35f + pullProgress * 245f;
                canvas.drawArc(arcRect, startAngle, sweepAngle, false, arcPaint);

                // Small arrow tip at end of arc
                double tipRad = Math.toRadians(startAngle + sweepAngle);
                float tx = cx + (float) Math.cos(tipRad) * arcR;
                float ty = cy + (float) Math.sin(tipRad) * arcR;
                float arrowLen = 3.6f * density;
                arrowPath.reset();
                arrowPath.moveTo(tx, ty);
                arrowPath.lineTo(
                        tx - (float) Math.cos(tipRad - 0.7) * arrowLen,
                        ty - (float) Math.sin(tipRad - 0.7) * arrowLen
                );
                arrowPath.moveTo(tx, ty);
                arrowPath.lineTo(
                        tx - (float) Math.cos(tipRad + 0.8) * arrowLen,
                        ty - (float) Math.sin(tipRad + 0.8) * arrowLen
                );
                canvas.drawPath(arrowPath, arcPaint);
            }
        }
    }
}
