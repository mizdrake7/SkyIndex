package com.skyindex.weather;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.widget.RemoteViews;

import com.skyindex.weather.data.WeatherRepository;
import com.skyindex.weather.model.WeatherModels;
import com.skyindex.weather.model.WeatherModels.CurrentWeather;
import com.skyindex.weather.model.WeatherModels.PlaceLocation;
import com.skyindex.weather.model.WeatherModels.WeatherBundle;
import com.skyindex.weather.ui.MonetTheme.ThemeMode;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Lightweight home screen widget displaying cached weather, date/time, and tap-to-refresh.
 */
public final class WeatherWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_WIDGET_REFRESH = "com.skyindex.weather.ACTION_WIDGET_REFRESH";

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent != null && ACTION_WIDGET_REFRESH.equals(intent.getAction())) {
            final PendingResult pendingResult = goAsync();
            final Context appCtx = context.getApplicationContext();
            new Thread(() -> {
                try {
                    if (hasInternet(appCtx)) {
                        WeatherRepository repo = new WeatherRepository(appCtx);
                        PlaceLocation saved = repo.loadSavedPlace();
                        if (saved != null) {
                            repo.fetchWeather(saved);
                        }
                    }
                    updateAllWidgets(appCtx);
                } catch (Exception ignored) {
                } finally {
                    pendingResult.finish();
                }
            }).start();
        }
    }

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

            Intent refreshIntent = new Intent(context, WeatherWidgetProvider.class);
            refreshIntent.setAction(ACTION_WIDGET_REFRESH);
            PendingIntent rpi = PendingIntent.getBroadcast(
                    context,
                    1,
                    refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.widget_refresh, rpi);

            WeatherRepository repo = new WeatherRepository(context);
            WeatherBundle bundle = repo.loadCachedWeather();
            boolean useF = repo.isUseFahrenheit();
            boolean use12h = repo.isUse12Hour();
            ThemeMode mode = repo.getThemeMode();

            int bgRes = R.drawable.widget_bg;
            int primaryCol = 0xFFFFFFFF;
            int secCol = 0xFF9EB3C8;
            int accentCol = 0xFFA8E9C8;
            int hlCol = 0xFFD0DFEE;
            if (mode == ThemeMode.AMOLED) {
                bgRes = R.drawable.widget_bg_amoled;
            } else if (mode == ThemeMode.LIGHT) {
                bgRes = R.drawable.widget_bg_light;
                primaryCol = 0xFF0F172A;
                secCol = 0xFF475569;
                accentCol = 0xFF135544;
                hlCol = 0xFF334155;
            }
            views.setInt(R.id.widget_root, "setBackgroundResource", bgRes);
            views.setTextColor(R.id.widget_location, primaryCol);
            views.setTextColor(R.id.widget_temp, primaryCol);
            views.setTextColor(R.id.widget_condition, secCol);
            views.setTextColor(R.id.widget_meta, accentCol);
            views.setTextColor(R.id.widget_hl, hlCol);
            views.setTextColor(R.id.widget_refresh, accentCol);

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

    private static boolean hasInternet(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            Network nw = cm.getActiveNetwork();
            if (nw == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(nw);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) {
            return true;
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
