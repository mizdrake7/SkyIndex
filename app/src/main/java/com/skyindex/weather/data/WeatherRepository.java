package com.skyindex.weather.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.skyindex.weather.model.WeatherModels;
import com.skyindex.weather.model.WeatherModels.AirQuality;
import com.skyindex.weather.model.WeatherModels.CurrentWeather;
import com.skyindex.weather.model.WeatherModels.DailyForecast;
import com.skyindex.weather.model.WeatherModels.HourlyPoint;
import com.skyindex.weather.model.WeatherModels.PlaceLocation;
import com.skyindex.weather.model.WeatherModels.WeatherBundle;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Handles Open-Meteo Forecast, Open-Meteo Air Quality (CAMS), dual geocoding
 * (Open-Meteo GeoNames + Photon OpenStreetMap fallback), and local SharedPreferences caching.
 */
public final class WeatherRepository {

    private static final String PREFS_NAME = "skyindex_prefs";
    private static final String KEY_WEATHER_JSON = "cached_weather_json";
    private static final String KEY_AQI_JSON = "cached_aqi_json";
    private static final String KEY_PLACE_NAME = "place_name";
    private static final String KEY_PLACE_SUB = "place_sub";
    private static final String KEY_PLACE_LAT = "place_lat";
    private static final String KEY_PLACE_LON = "place_lon";
    private static final String KEY_PLACE_IS_CURRENT = "place_is_current";
    private static final String KEY_FETCHED_AT = "fetched_at";
    private static final String KEY_USE_FAHRENHEIT = "use_fahrenheit";

    private static final String USER_AGENT = "SkyIndex/1.2 (Android weather app)";
    private static final int MAX_RESPONSE_BYTES = 1024 * 1024; // 1 MB safety cap

    private final SharedPreferences prefs;

    public WeatherRepository(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public boolean isUseFahrenheit() {
        return prefs.getBoolean(KEY_USE_FAHRENHEIT, false);
    }

    public void setUseFahrenheit(boolean value) {
        prefs.edit().putBoolean(KEY_USE_FAHRENHEIT, value).apply();
    }

    public PlaceLocation loadSavedPlace() {
        if (!prefs.contains(KEY_PLACE_LAT) || !prefs.contains(KEY_PLACE_LON)) {
            return null;
        }
        try {
            double lat = Double.parseDouble(prefs.getString(KEY_PLACE_LAT, "NaN"));
            double lon = Double.parseDouble(prefs.getString(KEY_PLACE_LON, "NaN"));
            if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
            return new PlaceLocation(
                    prefs.getString(KEY_PLACE_NAME, "Pinned location"),
                    prefs.getString(KEY_PLACE_SUB, ""),
                    lat,
                    lon,
                    prefs.getBoolean(KEY_PLACE_IS_CURRENT, false)
            );
        } catch (Exception e) {
            return null;
        }
    }

    public void savePlace(PlaceLocation loc) {
        if (loc == null) return;
        prefs.edit()
                .putString(KEY_PLACE_NAME, loc.name)
                .putString(KEY_PLACE_SUB, loc.subtitle)
                .putString(KEY_PLACE_LAT, String.valueOf(loc.latitude))
                .putString(KEY_PLACE_LON, String.valueOf(loc.longitude))
                .putBoolean(KEY_PLACE_IS_CURRENT, loc.isCurrentLocation)
                .apply();
    }

    public WeatherBundle loadCachedWeather() {
        PlaceLocation loc = loadSavedPlace();
        String wJson = prefs.getString(KEY_WEATHER_JSON, null);
        if (loc == null || wJson == null || wJson.isEmpty()) return null;
        try {
            JSONObject weatherObj = new JSONObject(wJson);
            String aJson = prefs.getString(KEY_AQI_JSON, null);
            JSONObject aqiObj = (aJson != null && !aJson.isEmpty()) ? new JSONObject(aJson) : null;
            WeatherBundle bundle = parseBundle(loc, weatherObj, aqiObj);
            bundle.fetchedAtMillis = prefs.getLong(KEY_FETCHED_AT, 0L);
            bundle.fromCache = true;
            return bundle;
        } catch (Exception e) {
            return null;
        }
    }

    public WeatherBundle fetchWeather(PlaceLocation loc) throws IOException {
        String forecastUrl = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.5f&longitude=%.5f&timezone=auto&forecast_days=7"
                        + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,cloud_cover,surface_pressure,wind_speed_10m,wind_direction_10m,wind_gusts_10m"
                        + "&hourly=temperature_2m,weather_code,precipitation_probability,is_day,visibility,uv_index"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset,uv_index_max",
                loc.latitude, loc.longitude
        );

        String weatherRaw = httpGet(forecastUrl);
        JSONObject weatherObj;
        try {
            weatherObj = new JSONObject(weatherRaw);
        } catch (Exception e) {
            throw new IOException("Invalid weather payload", e);
        }

        // Air quality is non-fatal: if CAMS/AQI endpoint fails, weather still renders cleanly
        String aqiRaw = null;
        JSONObject aqiObj = null;
        try {
            String aqiUrl = String.format(
                    Locale.US,
                    "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.5f&longitude=%.5f&current=us_aqi,pm2_5,pm10",
                    loc.latitude, loc.longitude
            );
            aqiRaw = httpGet(aqiUrl);
            aqiObj = new JSONObject(aqiRaw);
        } catch (Exception ignored) {
        }

        long now = System.currentTimeMillis();
        savePlace(loc);
        rememberPlace(loc);
        prefs.edit()
                .putString(KEY_WEATHER_JSON, weatherRaw)
                .putString(KEY_AQI_JSON, aqiRaw != null ? aqiRaw : "")
                .putLong(KEY_FETCHED_AT, now)
                .apply();

        WeatherBundle bundle = parseBundle(loc, weatherObj, aqiObj);
        bundle.fetchedAtMillis = now;
        bundle.fromCache = false;
        return bundle;
    }

    public List<PlaceLocation> searchPlaces(String query) throws IOException {
        List<PlaceLocation> results = new ArrayList<>();
        String encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name());

        // Primary: Open-Meteo Geocoding
        try {
            String raw = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=" + encoded + "&count=8&language=en&format=json");
            JSONObject obj = new JSONObject(raw);
            JSONArray arr = obj.optJSONArray("results");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item == null) continue;
                    String name = item.optString("name", "");
                    if (name.isEmpty()) continue;
                    String admin1 = item.optString("admin1", "");
                    String country = item.optString("country", "");
                    String sub = joinNonEmpty(", ", admin1, country);
                    double lat = item.optDouble("latitude", Double.NaN);
                    double lon = item.optDouble("longitude", Double.NaN);
                    if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                        results.add(new PlaceLocation(name, sub, lat, lon, false));
                    }
                }
            }
        } catch (Exception ignored) {
        }

        // Secondary fallback: Photon (OpenStreetMap) for villages/neighborhoods
        if (results.isEmpty()) {
            String raw = httpGet("https://photon.komoot.io/api/?q=" + encoded + "&limit=8");
            try {
                JSONObject obj = new JSONObject(raw);
                JSONArray features = obj.optJSONArray("features");
                if (features != null) {
                    for (int i = 0; i < features.length(); i++) {
                        JSONObject feat = features.optJSONObject(i);
                        if (feat == null) continue;
                        JSONObject geom = feat.optJSONObject("geometry");
                        JSONObject props = feat.optJSONObject("properties");
                        if (geom == null || props == null) continue;
                        JSONArray coords = geom.optJSONArray("coordinates");
                        if (coords == null || coords.length() < 2) continue;
                        double lon = coords.optDouble(0, Double.NaN);
                        double lat = coords.optDouble(1, Double.NaN);
                        String name = props.optString("name", props.optString("city", ""));
                        if (name.isEmpty() || Double.isNaN(lat) || Double.isNaN(lon)) continue;
                        String sub = joinNonEmpty(", ",
                                props.optString("city", "").equals(name) ? "" : props.optString("city", ""),
                                props.optString("state", ""),
                                props.optString("country", "")
                        );
                        results.add(new PlaceLocation(name, sub, lat, lon, false));
                    }
                }
            } catch (Exception e) {
                throw new IOException("Place search parse failed", e);
            }
        }
        return results;
    }

    private WeatherBundle parseBundle(PlaceLocation loc, JSONObject root, JSONObject aqiRoot) {
        WeatherBundle bundle = new WeatherBundle();
        bundle.location = loc;
        CurrentWeather cw = bundle.current;
        cw.timezone = root.optString("timezone", "");

        JSONObject cur = root.optJSONObject("current");
        if (cur != null) {
            cw.localTimeIso = cur.optString("time", "");
            cw.temperatureC = cur.optDouble("temperature_2m", Double.NaN);
            cw.apparentTempC = cur.optDouble("apparent_temperature", Double.NaN);
            cw.humidityPercent = cur.has("relative_humidity_2m") ? cur.optInt("relative_humidity_2m", -1) : -1;
            cw.isDay = cur.optInt("is_day", 1) == 1;
            cw.precipitationMm = cur.optDouble("precipitation", Double.NaN);
            cw.weatherCode = cur.optInt("weather_code", 0);
            cw.cloudCoverPercent = cur.has("cloud_cover") ? cur.optInt("cloud_cover", -1) : -1;
            cw.surfacePressureHpa = cur.optDouble("surface_pressure", Double.NaN);
            cw.windSpeedKmh = cur.optDouble("wind_speed_10m", Double.NaN);
            cw.windGustsKmh = cur.optDouble("wind_gusts_10m", Double.NaN);
            cw.windDirectionDeg = cur.has("wind_direction_10m") ? cur.optInt("wind_direction_10m", -1) : -1;
        }

        // Parse hourly & align current hour for visibility & UV index
        JSONObject hourly = root.optJSONObject("hourly");
        if (hourly != null) {
            JSONArray times = hourly.optJSONArray("time");
            JSONArray temps = hourly.optJSONArray("temperature_2m");
            JSONArray codes = hourly.optJSONArray("weather_code");
            JSONArray probs = hourly.optJSONArray("precipitation_probability");
            JSONArray days = hourly.optJSONArray("is_day");
            JSONArray visArr = hourly.optJSONArray("visibility");
            JSONArray uvArr = hourly.optJSONArray("uv_index");

            if (times != null && times.length() > 0) {
                int startIdx = 0;
                if (cw.localTimeIso != null && cw.localTimeIso.length() >= 13) {
                    String prefix = cw.localTimeIso.substring(0, 13);
                    for (int i = 0; i < times.length(); i++) {
                        String t = times.optString(i, "");
                        if (t.startsWith(prefix)) {
                            startIdx = i;
                            break;
                        }
                    }
                }
                if (visArr != null && startIdx < visArr.length()) {
                    cw.visibilityMeters = visArr.optDouble(startIdx, Double.NaN);
                }
                if (uvArr != null && startIdx < uvArr.length()) {
                    cw.uvIndex = uvArr.optDouble(startIdx, Double.NaN);
                }

                int endIdx = Math.min(times.length(), startIdx + 24);
                for (int i = startIdx; i < endIdx; i++) {
                    HourlyPoint hp = new HourlyPoint();
                    hp.timeIso = times.optString(i, "");
                    hp.temperatureC = temps != null ? temps.optDouble(i, Double.NaN) : Double.NaN;
                    hp.weatherCode = codes != null ? codes.optInt(i, 0) : 0;
                    hp.precipProb = probs != null ? probs.optInt(i, -1) : -1;
                    hp.isDay = days == null || days.optInt(i, 1) == 1;
                    bundle.hourly.add(hp);
                }
            }
        }

        // Parse 7-day forecast
        JSONObject daily = root.optJSONObject("daily");
        if (daily != null) {
            JSONArray dates = daily.optJSONArray("time");
            JSONArray codes = daily.optJSONArray("weather_code");
            JSONArray maxes = daily.optJSONArray("temperature_2m_max");
            JSONArray mins = daily.optJSONArray("temperature_2m_min");
            JSONArray probs = daily.optJSONArray("precipitation_probability_max");
            JSONArray sunrises = daily.optJSONArray("sunrise");
            JSONArray sunsets = daily.optJSONArray("sunset");
            JSONArray uvs = daily.optJSONArray("uv_index_max");

            if (dates != null) {
                int len = Math.min(7, dates.length());
                for (int i = 0; i < len; i++) {
                    DailyForecast df = new DailyForecast();
                    df.dateIso = dates.optString(i, "");
                    df.weatherCode = codes != null ? codes.optInt(i, 0) : 0;
                    df.maxTempC = maxes != null ? maxes.optDouble(i, Double.NaN) : Double.NaN;
                    df.minTempC = mins != null ? mins.optDouble(i, Double.NaN) : Double.NaN;
                    df.precipProbMax = probs != null ? probs.optInt(i, -1) : -1;
                    df.sunriseIso = sunrises != null ? sunrises.optString(i, "") : "";
                    df.sunsetIso = sunsets != null ? sunsets.optString(i, "") : "";
                    df.uvIndexMax = uvs != null ? uvs.optDouble(i, Double.NaN) : Double.NaN;
                    bundle.daily.add(df);
                }
                if (!bundle.daily.isEmpty()) {
                    DailyForecast today = bundle.daily.get(0);
                    cw.todayMaxC = today.maxTempC;
                    cw.todayMinC = today.minTempC;
                    cw.sunriseIso = today.sunriseIso;
                    cw.sunsetIso = today.sunsetIso;
                    cw.uvIndexMax = today.uvIndexMax;
                }
            }
        }

        // Parse Air Quality
        if (aqiRoot != null) {
            JSONObject aCur = aqiRoot.optJSONObject("current");
            if (aCur != null) {
                AirQuality aq = bundle.airQuality;
                aq.usAqi = aCur.has("us_aqi") && !aCur.isNull("us_aqi") ? aCur.optInt("us_aqi", -1) : -1;
                aq.pm25 = aCur.optDouble("pm2_5", Double.NaN);
                aq.pm10 = aCur.optDouble("pm10", Double.NaN);
            }
        }

        return bundle;
    }

    private String httpGet(String urlStr) throws IOException {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(12_000);
            conn.setReadTimeout(15_000);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "application/json");

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("Weather provider returned " + code);
            }

            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int total = 0;
                int n;
                while ((n = is.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_RESPONSE_BYTES) {
                        throw new IOException("Weather response too large");
                    }
                    out.write(buf, 0, n);
                }
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String joinNonEmpty(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.trim().isEmpty()) {
                if (sb.length() > 0) sb.append(sep);
                sb.append(p.trim());
            }
        }
        return sb.toString();
    }

    public List<PlaceLocation> getRecentPlaces() {
        List<PlaceLocation> list = new ArrayList<>();
        String raw = prefs.getString("recent_places_json", "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                list.add(new PlaceLocation(
                        o.optString("name", "Pinned location"),
                        o.optString("sub", ""),
                        o.optDouble("lat", 0.0),
                        o.optDouble("lon", 0.0),
                        o.optBoolean("cur", false)
                ));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public void rememberPlace(PlaceLocation loc) {
        if (loc == null) return;
        List<PlaceLocation> existing = getRecentPlaces();
        List<PlaceLocation> updated = new ArrayList<>();
        updated.add(loc);
        for (PlaceLocation p : existing) {
            boolean same = Math.abs(p.latitude - loc.latitude) < 0.01 && Math.abs(p.longitude - loc.longitude) < 0.01;
            if (!same && updated.size() < 6) {
                updated.add(p);
            }
        }
        saveRecentPlacesList(updated);
    }

    public void removeRecentPlace(PlaceLocation loc) {
        if (loc == null) return;
        List<PlaceLocation> existing = getRecentPlaces();
        List<PlaceLocation> updated = new ArrayList<>();
        for (PlaceLocation p : existing) {
            boolean same = Math.abs(p.latitude - loc.latitude) < 0.01 && Math.abs(p.longitude - loc.longitude) < 0.01;
            if (!same) updated.add(p);
        }
        saveRecentPlacesList(updated);
    }

    private void saveRecentPlacesList(List<PlaceLocation> list) {
        try {
            JSONArray arr = new JSONArray();
            for (PlaceLocation p : list) {
                JSONObject o = new JSONObject();
                o.put("name", p.name);
                o.put("sub", p.subtitle);
                o.put("lat", p.latitude);
                o.put("lon", p.longitude);
                o.put("cur", p.isCurrentLocation);
                arr.put(o);
            }
            prefs.edit().putString("recent_places_json", arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}
