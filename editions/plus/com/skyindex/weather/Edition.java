package com.skyindex.weather;

import android.app.Activity;
import android.animation.ValueAnimator;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.PowerManager;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.Toast;

final class Edition {
    static final boolean ENHANCED = true;

    static View weatherScene(Activity activity, int code, boolean day, SharedPreferences preferences) {
        return new WeatherScene(activity, code, day, preferences.getBoolean("motion", true));
    }

    static View hourlyTrend(Activity activity, double[] temperatures, int tint) {
        return new TemperatureTrend(activity, temperatures, tint);
    }

    static View airGauge(Activity activity, double index, int background) {
        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(500);
        bar.setProgress((int) Math.round(index));
        int tone = index <= 50 ? 0xff51b783 : index <= 100 ? 0xffd5ad46
                : index <= 150 ? 0xffed9b5e : index <= 200 ? 0xffe77576
                : index <= 300 ? 0xffb18ae8 : 0xffc16a88;
        bar.setProgressTintList(ColorStateList.valueOf(tone));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(background));
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return bar;
    }

    static void enterScene(View hero, SharedPreferences preferences) {
        PowerManager power = hero.getContext().getSystemService(PowerManager.class);
        if (!preferences.getBoolean("motion", true) || (power != null && power.isPowerSaveMode())
                || (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())) return;
        hero.setAlpha(.70f);
        hero.setTranslationY(8 * hero.getResources().getDisplayMetrics().density);
        hero.animate().alpha(1).translationY(0).setDuration(420).start();
    }

    static void pinWidget(Activity activity, boolean forecast) {
        Class<?> provider = forecast ? ForecastWidget.class : CurrentWidget.class;
        if (Build.VERSION.SDK_INT >= 26) {
            AppWidgetManager manager = AppWidgetManager.getInstance(activity);
            if (manager.isRequestPinAppWidgetSupported()
                    && manager.requestPinAppWidget(new ComponentName(activity, provider), null, null)) return;
        }
        Toast.makeText(activity, "Open your launcher’s Widgets menu and choose Sky Index Plus.",
                Toast.LENGTH_LONG).show();
    }

    static void widgetsChanged(Context context) {
        WidgetDisplay.updateAll(context);
        WidgetRefreshJob.updateSchedule(context);
    }
}
