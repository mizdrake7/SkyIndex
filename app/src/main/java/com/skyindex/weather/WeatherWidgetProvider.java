package com.skyindex.weather;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import com.skyindex.weather.data.WeatherRepository;
import com.skyindex.weather.model.WeatherModels;
import com.skyindex.weather.model.WeatherModels.CurrentWeather;
import com.skyindex.weather.model.WeatherModels.WeatherBundle;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Lightweight home screen widget displaying cached weather, date/time, and H/L temperatures.
 */
public final class WeatherWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (appWidgetIds == null) return;
        for (int appWidgetId : appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId);
        }
    }

    public static void updateAllWidgets(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            if (manager == null) return;
            ComponentName provider = new ComponentName(context, WeatherWidgetProvider.class);
            int[] ids = manager.getAppWidgetIds(provider);
            if (ids != null && ids.length > 0) {
                for (int id : ids) {
                    updateWidget(context, manager, id);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void updateWidget(Context context, AppWidgetManager manager, int appWidgetId) {
        try {
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_weather);

            Intent launchIntent = new Intent(context, MainActivity.class);
            launchIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(
                    context,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.widget_root, pi);

            WeatherRepository repo = new WeatherRepository(context);
            WeatherBundle bundle = repo.loadCachedWeather();
            boolean useF = repo.isUseFahrenheit();
            boolean use12h = repo.isUse12Hour();

            if (bundle != null && bundle.location != null) {
                CurrentWeather cw = bundle.current;
                views.setTextViewText(R.id.widget_location, bundle.location.name);
                views.setTextViewText(R.id.widget_condition, WeatherModels.weatherCodeLabel(cw.weatherCode));
                views.setTextViewText(R.id.widget_temp, formatTemp(cw.temperatureC, useF));

                String hl = "";
                if (!Double.isNaN(cw.todayMaxC) && !Double.isNaN(cw.todayMinC)) {
                    hl = "H " + formatTemp(cw.todayMaxC, useF) + "  L " + formatTemp(cw.todayMinC, useF);
                }
                views.setTextViewText(R.id.widget_hl, hl);
                views.setTextViewText(R.id.widget_meta, formatDateTime(cw.localTimeIso, bundle.fetchedAtMillis, use12h));
            } else {
                views.setTextViewText(R.id.widget_location, "Sky Index");
                views.setTextViewText(R.id.widget_condition, "Tap to load weather");
                views.setTextViewText(R.id.widget_temp, "—");
                views.setTextViewText(R.id.widget_hl, "");
                views.setTextViewText(R.id.widget_meta, "");
            }

            manager.updateAppWidget(appWidgetId, views);
        } catch (Exception ignored) {
        }
    }

    private static String formatTemp(double tempC, boolean useF) {
        if (Double.isNaN(tempC)) return "—";
        double v = useF ? (tempC * 9.0 / 5.0 + 32.0) : tempC;
        return Math.round(v) + "°";
    }

    private static String formatDateTime(String iso, long fallbackMillis, boolean use12h) {
        String timePattern = use12h ? "h:mm a" : "HH:mm";
        if (iso != null && iso.length() >= 16) {
            try {
                SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US);
                Date d = in.parse(iso.substring(0, 16));
                if (d != null) {
                    return new SimpleDateFormat("EEE, MMM d · " + timePattern, Locale.ENGLISH).format(d);
                }
            } catch (Exception ignored) {
            }
        }
        if (fallbackMillis > 0L) {
            return new SimpleDateFormat("EEE, MMM d · " + timePattern, Locale.ENGLISH).format(new Date(fallbackMillis));
        }
        return "";
    }
}
