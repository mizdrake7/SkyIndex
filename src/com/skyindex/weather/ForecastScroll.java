package com.skyindex.weather;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

final class ForecastScroll extends ScrollView {
    private final Runnable refresh;
    private final float trigger;
    private final int slop;
    private float startX;
    private float startY;
    private boolean startAtTop;
    private boolean pulling;

    ForecastScroll(Context context, Runnable refresh) {
        super(context);
        this.refresh = refresh;
        trigger = 66 * getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            animate().cancel();
            setTranslationY(0);
            startAtTop = !canScrollVertically(-1);
            startX = event.getRawX();
            startY = event.getRawY();
            pulling = false;
        } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE && startsPull(event)) {
            pulling = true;
            return true;
        }
        return super.onInterceptTouchEvent(event);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!pulling && event.getActionMasked() == MotionEvent.ACTION_MOVE && startsPull(event)) {
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.onTouchEvent(cancel);
            cancel.recycle();
            pulling = true;
        }
        if (!pulling) return super.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                setTranslationY(Math.min(trigger, Math.max(0, event.getRawY() - startY) * .26f));
                return true;
            case MotionEvent.ACTION_UP:
                boolean down = event.getRawY() - startY >= trigger;
                resetPull();
                if (down) refresh.run();
                return true;
            case MotionEvent.ACTION_CANCEL:
                resetPull();
                return true;
            default:
                return true;
        }
    }

    private boolean startsPull(MotionEvent event) {
        float dy = event.getRawY() - startY;
        return startAtTop && !canScrollVertically(-1) && dy > slop
                && dy > Math.abs(event.getRawX() - startX);
    }

    private void resetPull() {
        pulling = false;
        startAtTop = false;
        boolean motion = Edition.ENHANCED && ForecastStore.preferences(getContext()).getBoolean("motion", true)
                && (android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled());
        if (motion) animate().translationY(0).setDuration(180).start();
        else setTranslationY(0);
    }
}
