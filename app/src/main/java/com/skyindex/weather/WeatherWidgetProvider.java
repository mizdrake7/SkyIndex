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
import com.skyindex.weather.model.WeatherFormatter;
import com.skyindex.weather.model.WeatherModels;
import com.skyindex.weather.model.WeatherModels.CurrentWeather;
import com.skyindex.weather.model.WeatherModels.PlaceLocation;
import com.skyindex.weather.model.WeatherModels.WeatherBundle;
import com.skyindex.weather.ui.MonetTheme;
import com.skyindex.weather.ui.MonetTheme.ThemeMode;

/**
 * Lightweight home screen widget displaying cached weather, date/time, system/Monet theming,
 * stale-aware scheduled refreshes, and tap-to-refresh.
 */
public final class WeatherWidgetProvider extends AppWidgetProvider {

    public static final String ACTION_WIDGET_REFRESH = "com.skyindex.weather.ACTION_WIDGET_REFRESH";
    private static final long WIDGET_STALE_MS = 30L * 60L * 1000L;
    private static final int WIDGET_CONNECT_TIMEOUT_MS = 3_500;
    private static final int WIDGET_READ_TIMEOUT_MS = 4_000;

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent != null && ACTION_WIDGET_REFRESH.equals(intent.getAction())) {
            refreshAsync(context);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (appWidgetIds == null) return;
        for (int appWidgetId : appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId);
        }

        try {
            WeatherRepository repo = new WeatherRepository(context);
            WeatherBundle cached = repo.loadCachedWeather();
            PlaceLocation saved = repo.loadSavedPlace();
            boolean isStale = (cached == null) || cached.fetchedAtMillis <= 0L
                    || (System.currentTimeMillis() - cached.fetchedAtMillis) >= WIDGET_STALE_MS;
            if (isStale && saved != null && hasInternet(context)) {
                refreshAsync(context);
            }
        } catch (Exception ignored) {
        }
    }

    private void refreshAsync(Context context) {
        PendingResult pr = null;
        try {
            pr = goAsync();
        } catch (Exception ignored) {
        }
        final PendingResult pendingResult = pr;
        final Context appCtx = context.getApplicationContext();
        new Thread(() -> {
            try {
                if (hasInternet(appCtx)) {
                    WeatherRepository repo = new WeatherRepository(appCtx);
                    PlaceLocation saved = repo.loadSavedPlace();
                    if (saved != null) {
                        repo.fetchWeather(saved, WIDGET_CONNECT_TIMEOUT_MS, WIDGET_READ_TIMEOUT_MS);
                    }
                }
                updateAllWidgets(appCtx);
            } catch (Exception ignored) {
            } finally {
                if (pendingResult != null) {
                    try {
                        pendingResult.finish();
                    } catch (Exception ignored) {
                    }
                }
            }
        }, "SkyIndex-WidgetRefresh").start();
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
            MonetTheme theme = MonetTheme.resolve(context, mode);

            int bgRes;
            if (mode == ThemeMode.AMOLED) {
                bgRes = R.drawable.widget_bg_amoled;
            } else if (theme.isLight) {
                bgRes = R.drawable.widget_bg_light;
            } else {
                bgRes = R.drawable.widget_bg;
            }
            int primaryCol = theme.textPrimary;
            int secCol = theme.textSecondary;
            int accentCol = theme.accentText;
            int hlCol = theme.isLight ? 0xFF334155 : 0xFFD0DFEE;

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
                views.setTextViewText(R.id.widget_temp, WeatherFormatter.formatTemp(cw.temperatureC, useF));

                String hl = "";
                if (!Double.isNaN(cw.todayMaxC) && !Double.isNaN(cw.todayMinC)) {
                    hl = "H " + WeatherFormatter.formatTemp(cw.todayMaxC, useF)
                            + "  L " + WeatherFormatter.formatTemp(cw.todayMinC, useF);
                }
                views.setTextViewText(R.id.widget_hl, hl);
                views.setTextViewText(R.id.widget_meta,
                        WeatherFormatter.formatDateTime(cw.localTimeIso, bundle.fetchedAtMillis, use12h));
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
}
