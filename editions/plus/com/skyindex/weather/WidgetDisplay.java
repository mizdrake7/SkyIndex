package com.skyindex.weather;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.util.SparseArray;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

final class WidgetDisplay {
    private static final int[] ICONS = {R.id.widget_icon_1, R.id.widget_icon_2, R.id.widget_icon_3};
    private static final int[] DATES = {R.id.widget_day_1, R.id.widget_day_2, R.id.widget_day_3};
    private static final int[] RANGES = {R.id.widget_range_1, R.id.widget_range_2, R.id.widget_range_3};
    private static final SparseArray<Bitmap> glyphs = new SparseArray<>();

    static boolean hasWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        return ids(context, manager, CurrentWidget.class).length > 0
                || ids(context, manager, ForecastWidget.class).length > 0;
    }

    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        update(context, manager, ids(context, manager, CurrentWidget.class), false);
        update(context, manager, ids(context, manager, ForecastWidget.class), true);
    }

    private static int[] ids(Context context, AppWidgetManager manager, Class<?> provider) {
        return manager.getAppWidgetIds(new ComponentName(context, provider));
    }

    static void update(Context context, AppWidgetManager manager, int[] ids, boolean wide) {
        if (ids.length == 0) return;
        SharedPreferences preferences = ForecastStore.preferences(context);
        WeatherApi.City city = ForecastStore.selected(preferences);
        JSONObject stored = ForecastStore.matches(preferences, city)
                ? ForecastStore.read(preferences, "forecast") : null;
        JSONObject current = stored == null ? null : stored.optJSONObject("current");
        int code = current == null ? 2 : current.optInt("weather_code", -1);
        boolean day = current == null || current.optInt("is_day", 1) == 1;
        Bitmap background = SkyArtwork.widgetBackground(context, SkyArtwork.tile(code, day));
        for (int id : ids) {
            int widgetHeight = manager.getAppWidgetOptions(id)
                    .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
            int layout = !wide ? R.layout.widget_current
                    : widgetHeight > 0 && widgetHeight < 130 ? R.layout.widget_forecast_short
                    : R.layout.widget_forecast;
            RemoteViews widget = new RemoteViews(context.getPackageName(), layout);
            widget.setImageViewBitmap(R.id.widget_art, background);
            widget.setTextViewText(R.id.widget_place, city == null ? "Sky Index" : city.name);
            widget.setTextViewText(R.id.widget_temp, current == null ? "—"
                    : ForecastStore.temperature(preferences, current.optDouble("temperature_2m")));
            String details = city == null ? "Tap to set place" : "Tap to get weather";
            String updated = "";
            if (current != null) {
                details = Conditions.label(code);
                String time = current.optString("time");
                if (time.length() >= 16) {
                    boolean saved = System.currentTimeMillis() - preferences.getLong("fetched", 0) >= 2 * 60 * 60_000L;
                    updated = saved ? "Saved " + MainActivity.formattedDay(time) + " " + time.substring(11, 16)
                            : "As of " + time.substring(11, 16);
                }
            }
            widget.setTextViewText(R.id.widget_details, details);
            widget.setTextViewText(R.id.widget_updated, updated);
            widget.setViewVisibility(R.id.widget_updated,
                    !wide && widgetHeight > 0 && widgetHeight < 100 ? View.GONE : View.VISIBLE);
            if (wide) setDays(context, preferences, stored, widget);
            Intent open = new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            widget.setOnClickPendingIntent(R.id.widget_root,
                    PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE));
            manager.updateAppWidget(id, widget);
        }
    }

    private static void setDays(Context context, SharedPreferences preferences, JSONObject stored, RemoteViews widget) {
        JSONObject daily = stored == null ? null : stored.optJSONObject("daily");
        JSONArray dates = daily == null ? null : daily.optJSONArray("time");
        JSONArray highs = daily == null ? null : daily.optJSONArray("temperature_2m_max");
        JSONArray lows = daily == null ? null : daily.optJSONArray("temperature_2m_min");
        JSONArray codes = daily == null ? null : daily.optJSONArray("weather_code");
        for (int day = 0; day < DATES.length; day++) {
            boolean available = dates != null && day < dates.length() && highs != null && lows != null;
            widget.setViewVisibility(ICONS[day], available ? View.VISIBLE : View.GONE);
            widget.setViewVisibility(DATES[day], available ? View.VISIBLE : View.GONE);
            widget.setViewVisibility(RANGES[day], available ? View.VISIBLE : View.GONE);
            if (!available) continue;
            widget.setImageViewBitmap(ICONS[day], weatherGlyph(context, codes == null ? -1 : codes.optInt(day, -1)));
            widget.setTextViewText(DATES[day], MainActivity.formattedDay(dates.optString(day)));
            widget.setTextViewText(RANGES[day], ForecastStore.temperature(preferences, lows.optDouble(day))
                    + " / " + ForecastStore.temperature(preferences, highs.optDouble(day)));
        }
    }

    private static Bitmap weatherGlyph(Context context, int code) {
        Bitmap saved = glyphs.get(code);
        if (saved != null) return saved;
        final int side = 54;
        WeatherGlyph glyph = new WeatherGlyph(context, code, true, 0xffedf5ff, 0xffffd18d);
        int spec = View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY);
        glyph.measure(spec, spec);
        glyph.layout(0, 0, side, side);
        Bitmap bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        glyph.draw(new Canvas(bitmap));
        glyphs.put(code, bitmap);
        return bitmap;
    }

    private WidgetDisplay() {}
}
