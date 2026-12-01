package com.skyindex.weather;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

final class ForecastStore {
    static final long FRESH_MS = 20 * 60_000L;

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("weather", Context.MODE_PRIVATE);
    }

    static WeatherApi.City selected(SharedPreferences preferences) {
        return WeatherApi.City.read(preferences.getString("city", null));
    }

    static synchronized void select(SharedPreferences preferences, WeatherApi.City city) {
        preferences.edit().putString("city", city.encode()).apply();
    }

    static boolean matches(SharedPreferences preferences, WeatherApi.City city) {
        return city != null && city.key().equals(preferences.getString("forecast_city", ""));
    }

    static JSONObject read(SharedPreferences preferences, String key) {
        String value = preferences.getString(key, null);
        if (value == null) return null;
        try { return new JSONObject(value); } catch (JSONException ignored) { return null; }
    }

    static synchronized boolean save(SharedPreferences preferences, WeatherApi.City city,
                                     JSONObject forecast, long startedAt) {
        WeatherApi.City selected = selected(preferences);
        if (selected == null || !city.key().equals(selected.key())) return false;
        boolean sameCity = matches(preferences, city);
        if (sameCity && preferences.getLong("fetched", 0) > startedAt) return false;
        SharedPreferences.Editor editor = preferences.edit()
                .putString("forecast_city", city.key())
                .putString("forecast", forecast.toString()).putLong("fetched", System.currentTimeMillis());
        if (!sameCity) editor.remove("air");
        editor.apply();
        return true;
    }

    static synchronized void saveAir(SharedPreferences preferences, WeatherApi.City city, JSONObject air) {
        WeatherApi.City selected = selected(preferences);
        if (selected != null && city.key().equals(selected.key()) && matches(preferences, city)) {
            preferences.edit().putString("air", air.toString()).apply();
        }
    }

    static String temperature(SharedPreferences preferences, double celsius) {
        if (!Double.isFinite(celsius)) return "—";
        boolean fahrenheit = preferences.getBoolean("fahrenheit", false);
        return Math.round(fahrenheit ? celsius * 1.8 + 32 : celsius) + (fahrenheit ? "°F" : "°");
    }

    private ForecastStore() {}
}
