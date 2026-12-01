package com.skyindex.weather;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;

final class Edition {
    static final boolean ENHANCED = false;

    static View weatherScene(Activity activity, int code, boolean day, SharedPreferences preferences) {
        return null;
    }

    static View hourlyTrend(Activity activity, double[] temperatures, int tint) { return null; }
    static View airGauge(Activity activity, double index, int background) { return null; }
    static void enterScene(View hero, SharedPreferences preferences) {}
    static void pinWidget(Activity activity, boolean forecast) {}
    static void widgetsChanged(Context context) {}
}
