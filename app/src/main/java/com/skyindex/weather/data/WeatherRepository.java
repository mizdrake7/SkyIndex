package com.skyindex.weather.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;

import com.skyindex.weather.LocationHelper;
import com.skyindex.weather.model.LocationNormalizer;
import com.skyindex.weather.model.PlaceSearchHelper;
import com.skyindex.weather.model.PlaceSearchHelper.ParsedQuery;
import com.skyindex.weather.model.PlaceSearchHelper.QueryLruCache;
import com.skyindex.weather.model.PlaceSearchHelper.SearchCandidate;
import com.skyindex.weather.model.WeatherModels;
import com.skyindex.weather.model.WeatherModels.AirQuality;
import com.skyindex.weather.model.WeatherModels.CurrentWeather;
import com.skyindex.weather.model.WeatherModels.DailyForecast;
import com.skyindex.weather.model.WeatherModels.HourlyPoint;
import com.skyindex.weather.model.WeatherModels.MinutelyPoint;
import com.skyindex.weather.model.WeatherModels.PlaceLocation;
import com.skyindex.weather.model.WeatherModels.PrecipUnit;
import com.skyindex.weather.model.WeatherModels.PressUnit;
import com.skyindex.weather.model.WeatherModels.VisUnit;
import com.skyindex.weather.model.WeatherModels.WeatherBundle;
import com.skyindex.weather.model.WeatherModels.WeatherModel;
import com.skyindex.weather.ui.MonetTheme;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Handles Open-Meteo Forecast, Open-Meteo Air Quality (CAMS), dual geocoding
 * (Open-Meteo GeoNames + Photon OpenStreetMap fallback), and file-backed JSON caching.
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
    private static final String KEY_WIND_UNIT = "wind_unit";
    private static final String KEY_PRECIP_UNIT = "precip_unit";
    private static final String KEY_VIS_UNIT = "vis_unit";
    private static final String KEY_PRESS_UNIT = "press_unit";
    private static final String KEY_USE_12H = "use_12h";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_WEATHER_MODEL = "weather_model";
    private static final String KEY_MODEL_LABEL = "cached_model_label";
    private static final String KEY_ALERTS_ENABLED = "alerts_enabled";
    private static final String KEY_LAST_ALERT_KEY = "last_alert_key";
    private static final String KEY_LAST_ALERT_TIME = "last_alert_time";
    private static final String KEY_LEGACY_PLACE_CACHE_PREFIX = "place_cache_v1_";
    private static final String KEY_SUMMARY_PREFIX = "summary_v1_";
    private static final String CACHE_DIR_NAME = "skyindex_place_cache";
    private static final int MAX_SAVED_PLACES = 8;

    private static final int DEFAULT_CONNECT_TIMEOUT_MS = 12_000;
    private static final int DEFAULT_READ_TIMEOUT_MS = 15_000;
    private static final int MAX_RESPONSE_BYTES = 1024 * 1024; // 1 MB safety cap

    private static final Object FILE_LOCK = new Object();
    private static final AtomicInteger THREAD_COUNTER = new AtomicInteger(1);
    private static final ExecutorService NET_POOL = Executors.newFixedThreadPool(4, new ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "SkyIndex-Net-" + THREAD_COUNTER.getAndIncrement());
            t.setDaemon(true);
            return t;
        }
    });

    public static final class PlaceSummary {
        public final double temperatureC;
        public final int weatherCode;

        public PlaceSummary(double temperatureC, int weatherCode) {
            this.temperatureC = temperatureC;
            this.weatherCode = weatherCode;
        }
    }

    private static final class ForecastPayload {
        final String raw;
        final JSONObject json;
        final String modelLabel;

        ForecastPayload(String raw, JSONObject json, String modelLabel) {
            this.raw = raw;
            this.json = json;
            this.modelLabel = modelLabel;
        }
    }

    private static final class AqiPayload {
        final String raw;
        final JSONObject json;

        AqiPayload(String raw, JSONObject json) {
            this.raw = raw;
            this.json = json;
        }
    }

    private final Context appContext;
    private final SharedPreferences prefs;
    private final File cacheDir;
    private final String appVersionName;
    private final String userAgent;
    private final Map<String, PlaceSummary> summaryCache = new HashMap<>();
    private final QueryLruCache searchCache = new QueryLruCache(PlaceSearchHelper.DEFAULT_CACHE_CAPACITY);

    /**
     * Cooperative cancellation handle for live autocomplete search requests.
     * Calling cancel() aborts any in-flight HttpURLConnection instances cleanly.
     */
    public static final class SearchCancellation {
        private volatile boolean cancelled = false;
        private final List<HttpURLConnection> activeConns = Collections.synchronizedList(new ArrayList<>());

        public boolean isCancelled() {
            return cancelled;
        }

        public void register(HttpURLConnection conn) {
            if (conn == null) return;
            if (cancelled) {
                disconnectQuietly(conn);
                return;
            }
            activeConns.add(conn);
        }

        public void unregister(HttpURLConnection conn) {
            if (conn != null) {
                activeConns.remove(conn);
            }
        }

        public void cancel() {
            cancelled = true;
            final List<HttpURLConnection> snapshot;
            synchronized (activeConns) {
                snapshot = new ArrayList<>(activeConns);
                activeConns.clear();
            }
            if (!snapshot.isEmpty()) {
                NET_POOL.execute(() -> {
                    for (HttpURLConnection conn : snapshot) {
                        disconnectQuietly(conn);
                    }
                });
            }
        }

        private static void disconnectQuietly(HttpURLConnection conn) {
            try {
                conn.disconnect();
            } catch (Exception ignored) {
            }
        }
    }

    public WeatherRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.prefs = this.appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.cacheDir = new File(this.appContext.getCacheDir(), CACHE_DIR_NAME);
        this.appVersionName = resolveAppVersionName(this.appContext);
        this.userAgent = "SkyIndex/" + this.appVersionName + " (Android weather app)";
    }

    public String getAppVersionName() {
        return appVersionName;
    }

    @SuppressWarnings("deprecation")
    private static String resolveAppVersionName(Context context) {
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (pi != null && pi.versionName != null && !pi.versionName.trim().isEmpty()) {
                return pi.versionName.trim();
            }
        } catch (Exception ignored) {
        }
        return "1.8";
    }

    public boolean isUseFahrenheit() {
        return prefs.getBoolean(KEY_USE_FAHRENHEIT, false);
    }

    public void setUseFahrenheit(boolean value) {
        prefs.edit().putBoolean(KEY_USE_FAHRENHEIT, value).apply();
    }

    public WeatherModels.WindUnit getWindUnit() {
        return WeatherModels.WindUnit.fromKey(prefs.getString(KEY_WIND_UNIT, "kmh"));
    }

    public void setWindUnit(WeatherModels.WindUnit unit) {
        if (unit == null) unit = WeatherModels.WindUnit.KMH;
        prefs.edit().putString(KEY_WIND_UNIT, unit.name()).apply();
    }

    public PrecipUnit getPrecipUnit() {
        return PrecipUnit.fromKey(prefs.getString(KEY_PRECIP_UNIT, "mm"));
    }

    public void setPrecipUnit(PrecipUnit unit) {
        if (unit == null) unit = PrecipUnit.MM;
        prefs.edit().putString(KEY_PRECIP_UNIT, unit.name()).apply();
    }

    public VisUnit getVisUnit() {
        return VisUnit.fromKey(prefs.getString(KEY_VIS_UNIT, "km"));
    }

    public void setVisUnit(VisUnit unit) {
        if (unit == null) unit = VisUnit.KM;
        prefs.edit().putString(KEY_VIS_UNIT, unit.name()).apply();
    }

    public PressUnit getPressUnit() {
        return PressUnit.fromKey(prefs.getString(KEY_PRESS_UNIT, "hpa"));
    }

    public void setPressUnit(PressUnit unit) {
        if (unit == null) unit = PressUnit.HPA;
        prefs.edit().putString(KEY_PRESS_UNIT, unit.name()).apply();
    }

    public boolean isUse12Hour() {
        return prefs.getBoolean(KEY_USE_12H, false);
    }

    public void setUse12Hour(boolean value) {
        prefs.edit().putBoolean(KEY_USE_12H, value).apply();
    }

    public MonetTheme.ThemeMode getThemeMode() {
        return MonetTheme.ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, "AUTO"));
    }

    public void setThemeMode(MonetTheme.ThemeMode mode) {
        if (mode == null) mode = MonetTheme.ThemeMode.AUTO;
        prefs.edit().putString(KEY_THEME_MODE, mode.name()).apply();
    }

    public WeatherModel getWeatherModel() {
        return WeatherModel.fromKey(prefs.getString(KEY_WEATHER_MODEL, "AUTO"));
    }

    public void setWeatherModel(WeatherModel model) {
        if (model == null) model = WeatherModel.AUTO;
        prefs.edit().putString(KEY_WEATHER_MODEL, model.name()).apply();
    }

    public boolean isAlertsEnabled() {
        return prefs.getBoolean(KEY_ALERTS_ENABLED, false);
    }

    public void setAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ALERTS_ENABLED, enabled).apply();
    }

    public boolean shouldPostAlert(String alertKey, long cooldownMs) {
        if (alertKey == null || alertKey.isEmpty()) return false;
        String lastKey = prefs.getString(KEY_LAST_ALERT_KEY, "");
        long lastTime = prefs.getLong(KEY_LAST_ALERT_TIME, 0L);
        long now = System.currentTimeMillis();
        if (alertKey.equals(lastKey) && lastTime > 0L && (now - lastTime) < cooldownMs) {
            return false;
        }
        return true;
    }

    public void recordPostedAlert(String alertKey) {
        if (alertKey == null) return;
        prefs.edit()
                .putString(KEY_LAST_ALERT_KEY, alertKey)
                .putLong(KEY_LAST_ALERT_TIME, System.currentTimeMillis())
                .apply();
    }

    public void clearWeatherCache() {
        synchronized (summaryCache) {
            summaryCache.clear();
        }
        synchronized (FILE_LOCK) {
            if (cacheDir.exists()) {
                File[] files = cacheDir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (f != null) {
                            //noinspection ResultOfMethodCallIgnored
                            f.delete();
                        }
                    }
                }
            }
        }
        SharedPreferences.Editor ed = prefs.edit();
        ed.remove(KEY_WEATHER_JSON);
        ed.remove(KEY_AQI_JSON);
        ed.remove(KEY_FETCHED_AT);
        ed.remove(KEY_MODEL_LABEL);
        ed.remove(KEY_LAST_ALERT_KEY);
        ed.remove(KEY_LAST_ALERT_TIME);
        for (String key : prefs.getAll().keySet()) {
            if (key != null && (key.startsWith(KEY_LEGACY_PLACE_CACHE_PREFIX) || key.startsWith(KEY_SUMMARY_PREFIX))) {
                ed.remove(key);
            }
        }
        ed.apply();
    }

    public PlaceLocation loadSavedPlace() {
        if (!prefs.contains(KEY_PLACE_LAT) || !prefs.contains(KEY_PLACE_LON)) {
            return null;
        }
        try {
            double lat = Double.parseDouble(prefs.getString(KEY_PLACE_LAT, "NaN"));
            double lon = Double.parseDouble(prefs.getString(KEY_PLACE_LON, "NaN"));
            if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
            PlaceLocation raw = new PlaceLocation(
                    prefs.getString(KEY_PLACE_NAME, "Pinned location"),
                    prefs.getString(KEY_PLACE_SUB, ""),
                    lat,
                    lon,
                    prefs.getBoolean(KEY_PLACE_IS_CURRENT, false)
            );
            PlaceLocation normalized = LocationNormalizer.normalize(raw);
            if (!raw.name.equals(normalized.name) || !raw.subtitle.equals(normalized.subtitle)) {
                savePlace(normalized);
            }
            return normalized;
        } catch (Exception e) {
            return null;
        }
    }

    public void savePlace(PlaceLocation loc) {
        if (loc == null) return;
        PlaceLocation normalized = LocationNormalizer.normalize(loc);
        prefs.edit()
                .putString(KEY_PLACE_NAME, normalized.name)
                .putString(KEY_PLACE_SUB, normalized.subtitle)
                .putString(KEY_PLACE_LAT, String.valueOf(normalized.latitude))
                .putString(KEY_PLACE_LON, String.valueOf(normalized.longitude))
                .putBoolean(KEY_PLACE_IS_CURRENT, normalized.isCurrentLocation)
                .apply();
    }

    public WeatherBundle loadCachedWeather() {
        PlaceLocation loc = loadSavedPlace();
        if (loc == null) return null;

        WeatherBundle fromFile = loadCachedWeatherForPlace(loc);
        if (fromFile != null) {
            return fromFile;
        }

        // Legacy SharedPreferences fallback + one-time migration
        String wJson = prefs.getString(KEY_WEATHER_JSON, null);
        if (wJson == null || wJson.isEmpty()) return null;
        try {
            JSONObject weatherObj = new JSONObject(wJson);
            String aJson = prefs.getString(KEY_AQI_JSON, null);
            JSONObject aqiObj = (aJson != null && !aJson.isEmpty()) ? new JSONObject(aJson) : null;
            WeatherBundle bundle = parseBundle(loc, weatherObj, aqiObj);
            bundle.fetchedAtMillis = prefs.getLong(KEY_FETCHED_AT, 0L);
            bundle.modelLabel = prefs.getString(KEY_MODEL_LABEL, "");
            bundle.fromCache = true;
            savePerPlaceCache(loc, wJson, aJson, bundle.fetchedAtMillis, bundle.modelLabel,
                    bundle.current.temperatureC, bundle.current.weatherCode);
            prefs.edit().remove(KEY_WEATHER_JSON).remove(KEY_AQI_JSON).apply();
            return bundle;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Lightweight O(1) lookup for saved-place chips and dialogs without parsing full hourly/daily arrays.
     */
    public PlaceSummary loadCachedSummaryForPlace(PlaceLocation loc) {
        if (loc == null) return null;
        String sumKey = placeSummaryKey(loc);
        synchronized (summaryCache) {
            if (summaryCache.containsKey(sumKey)) {
                return summaryCache.get(sumKey);
            }
        }

        // 1. Check lightweight summary in SharedPreferences
        String rawSum = prefs.getString(sumKey, null);
        if (rawSum != null && !rawSum.isEmpty()) {
            try {
                JSONObject obj = new JSONObject(rawSum);
                if (obj.has("tc")) {
                    PlaceSummary summary = new PlaceSummary(
                            obj.optDouble("tc", Double.NaN),
                            obj.optInt("wc", 0)
                    );
                    synchronized (summaryCache) {
                        summaryCache.put(sumKey, summary);
                    }
                    return summary;
                }
            } catch (Exception ignored) {
            }
        }

        // 2. Check legacy heavy SharedPreferences entry and migrate if found
        String legacyKey = legacyPlaceCacheKey(loc);
        String legacyRaw = prefs.getString(legacyKey, null);
        if (legacyRaw != null && !legacyRaw.isEmpty()) {
            PlaceSummary migrated = migrateLegacyPlaceCacheEntry(loc, legacyKey, legacyRaw);
            if (migrated != null) {
                return migrated;
            }
        }

        // 3. Fallback to file cache
        String fileRaw = readTextFile(placeCacheFile(loc));
        if (fileRaw != null && !fileRaw.isEmpty()) {
            try {
                JSONObject wrap = new JSONObject(fileRaw);
                if (wrap.has("tc")) {
                    PlaceSummary summary = new PlaceSummary(
                            wrap.optDouble("tc", Double.NaN),
                            wrap.optInt("wc", 0)
                    );
                    persistSummaryPref(sumKey, summary.temperatureC, summary.weatherCode);
                    synchronized (summaryCache) {
                        summaryCache.put(sumKey, summary);
                    }
                    return summary;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    public WeatherBundle loadCachedWeatherForPlace(PlaceLocation loc) {
        if (loc == null) return null;
        String raw = readTextFile(placeCacheFile(loc));
        if (raw == null || raw.isEmpty()) {
            String legacyKey = legacyPlaceCacheKey(loc);
            String legacyRaw = prefs.getString(legacyKey, null);
            if (legacyRaw != null && !legacyRaw.isEmpty()) {
                migrateLegacyPlaceCacheEntry(loc, legacyKey, legacyRaw);
                raw = legacyRaw;
            }
        }
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            JSONObject wrap = new JSONObject(raw);
            String wJson = wrap.optString("w", "");
            if (wJson.isEmpty()) return null;
            JSONObject weatherObj = new JSONObject(wJson);
            String aJson = wrap.optString("a", "");
            JSONObject aqiObj = !aJson.isEmpty() ? new JSONObject(aJson) : null;
            WeatherBundle bundle = parseBundle(loc, weatherObj, aqiObj);
            bundle.fetchedAtMillis = wrap.optLong("t", 0L);
            bundle.modelLabel = wrap.optString("m", "");
            bundle.fromCache = true;
            return bundle;
        } catch (Exception e) {
            return null;
        }
    }

    public WeatherBundle fetchWeather(PlaceLocation loc) throws IOException {
        return fetchWeather(loc, DEFAULT_CONNECT_TIMEOUT_MS, DEFAULT_READ_TIMEOUT_MS);
    }

    public WeatherBundle fetchWeather(PlaceLocation loc, int connectTimeoutMs, int readTimeoutMs) throws IOException {
        if (loc == null) throw new IOException("Location missing");
        final WeatherModel selectedModel = getWeatherModel();
        final double lat = loc.latitude;
        final double lon = loc.longitude;

        final boolean needsReverseGeocode = loc.isCurrentLocation && "Current location".equals(loc.name);
        Future<PlaceLocation> placeFuture = needsReverseGeocode
                ? NET_POOL.submit(() -> resolvePlaceNameIfNeeded(loc, Math.min(connectTimeoutMs, 4_000), Math.min(readTimeoutMs, 5_000)))
                : null;

        Future<ForecastPayload> forecastFuture = NET_POOL.submit(
                () -> fetchForecastPayload(lat, lon, selectedModel, connectTimeoutMs, readTimeoutMs));

        Future<AqiPayload> aqiFuture = NET_POOL.submit(
                () -> fetchAqiPayload(lat, lon, connectTimeoutMs, readTimeoutMs));

        ForecastPayload forecastPayload;
        try {
            forecastPayload = forecastFuture.get();
        } catch (ExecutionException ee) {
            Throwable cause = ee.getCause();
            if (cause instanceof IOException) {
                throw (IOException) cause;
            }
            throw new IOException("Weather fetch failed", cause);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IOException("Weather fetch interrupted", ie);
        }

        PlaceLocation resolvedLoc = loc;
        if (placeFuture != null) {
            try {
                PlaceLocation candidate = placeFuture.get();
                if (candidate != null) resolvedLoc = candidate;
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            } catch (Exception ignored) {
            }
        }

        AqiPayload aqiPayload = null;
        try {
            aqiPayload = aqiFuture.get();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
        }

        String aqiRaw = aqiPayload != null ? aqiPayload.raw : null;
        JSONObject aqiObj = aqiPayload != null ? aqiPayload.json : null;

        // Non-fatal fallback: retain previous cached AQI for the same place if endpoint fails
        if (aqiRaw == null) {
            String prevAqi = loadCachedAqiRawForPlace(resolvedLoc);
            if (prevAqi != null && !prevAqi.isEmpty()) {
                try {
                    aqiObj = new JSONObject(prevAqi);
                    aqiRaw = prevAqi;
                } catch (Exception ignored) {
                }
            }
        }

        long now = System.currentTimeMillis();
        savePlace(resolvedLoc);
        rememberPlace(resolvedLoc);
        prefs.edit()
                .putLong(KEY_FETCHED_AT, now)
                .putString(KEY_MODEL_LABEL, forecastPayload.modelLabel)
                .remove(KEY_WEATHER_JSON)
                .remove(KEY_AQI_JSON)
                .apply();

        WeatherBundle bundle = parseBundle(resolvedLoc, forecastPayload.json, aqiObj);
        bundle.fetchedAtMillis = now;
        bundle.modelLabel = forecastPayload.modelLabel;
        bundle.fromCache = false;
        savePerPlaceCache(
                resolvedLoc,
                forecastPayload.raw,
                aqiRaw,
                now,
                forecastPayload.modelLabel,
                bundle.current.temperatureC,
                bundle.current.weatherCode
        );
        return bundle;
    }

    private ForecastPayload fetchForecastPayload(
            double lat, double lon, WeatherModel selectedModel, int connectTimeoutMs, int readTimeoutMs
    ) throws IOException {
        try {
            String raw = httpGet(buildForecastUrl(lat, lon, selectedModel), connectTimeoutMs, readTimeoutMs);
            return new ForecastPayload(raw, parseWeatherJson(raw), selectedModel.displayName);
        } catch (IOException modelErr) {
            if (selectedModel != WeatherModel.AUTO) {
                String raw = httpGet(buildForecastUrl(lat, lon, WeatherModel.AUTO), connectTimeoutMs, readTimeoutMs);
                return new ForecastPayload(raw, parseWeatherJson(raw), WeatherModel.AUTO.displayName);
            }
            throw modelErr;
        }
    }

    private AqiPayload fetchAqiPayload(double lat, double lon, int connectTimeoutMs, int readTimeoutMs) {
        String[] aqiQueries = new String[]{
                "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.5f&longitude=%.5f&timezone=auto&current=us_aqi,european_aqi,pm2_5,pm10,carbon_monoxide,nitrogen_dioxide,sulphur_dioxide,ozone,dust,aerosol_optical_depth,alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen&hourly=us_aqi&forecast_days=1",
                "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.5f&longitude=%.5f&timezone=auto&current=us_aqi,pm2_5,pm10,ozone,nitrogen_dioxide,alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen"
        };
        for (String tmpl : aqiQueries) {
            try {
                String candRaw = httpGet(String.format(Locale.US, tmpl, lat, lon), connectTimeoutMs, readTimeoutMs);
                JSONObject candObj = new JSONObject(candRaw);
                if (!candObj.optBoolean("error", false) && candObj.optJSONObject("current") != null) {
                    return new AqiPayload(candRaw, candObj);
                }
            } catch (java.net.SocketTimeoutException | java.net.UnknownHostException netErr) {
                break;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private String loadCachedAqiRawForPlace(PlaceLocation loc) {
        if (loc == null) return null;
        String fileRaw = readTextFile(placeCacheFile(loc));
        if (fileRaw != null && !fileRaw.isEmpty()) {
            try {
                String a = new JSONObject(fileRaw).optString("a", "");
                if (!a.isEmpty()) return a;
            } catch (Exception ignored) {
            }
        }
        PlaceLocation prevLoc = loadSavedPlace();
        if (prevLoc != null && isSamePlace(prevLoc, loc)) {
            String prevAqi = prefs.getString(KEY_AQI_JSON, null);
            if (prevAqi != null && !prevAqi.isEmpty()) {
                return prevAqi;
            }
        }
        return null;
    }

    private static String buildForecastUrl(double lat, double lon, WeatherModel model) {
        int days = (model == WeatherModel.ICON) ? 7 : 14;
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.5f&longitude=%.5f&timezone=auto&past_days=1&forecast_days=%d",
                lat, lon, days
        ));
        sb.append("&current=temperature_2m,relative_humidity_2m,apparent_temperature,dew_point_2m,is_day,precipitation,weather_code,cloud_cover,surface_pressure,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m");
        if (model == WeatherModel.AUTO) {
            sb.append("&minutely_15=precipitation");
        }
        sb.append("&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,cloud_cover,weather_code,precipitation_probability,precipitation,wind_speed_10m,wind_gusts_10m,surface_pressure,is_day,visibility,uv_index,freezing_level_height,shortwave_radiation");
        if (model == WeatherModel.AUTO) {
            sb.append(",cape,vapour_pressure_deficit");
        }
        sb.append("&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,snowfall_sum,precipitation_hours,sunshine_duration,wind_speed_10m_max,sunrise,sunset,uv_index_max");
        if (model != null && !model.apiValue.isEmpty()) {
            sb.append("&models=").append(model.apiValue);
        }
        return sb.toString();
    }

    private static JSONObject parseWeatherJson(String raw) throws IOException {
        JSONObject obj;
        try {
            obj = new JSONObject(raw);
        } catch (Exception e) {
            throw new IOException("Invalid weather payload", e);
        }
        if (obj.optBoolean("error", false)) {
            throw new IOException(obj.optString("reason", "Weather provider returned an error"));
        }
        return obj;
    }

    private PlaceLocation resolvePlaceNameIfNeeded(PlaceLocation loc, int connectTimeoutMs, int readTimeoutMs) {
        if (loc == null || !loc.isCurrentLocation || !"Current location".equals(loc.name)) {
            return LocationNormalizer.normalize(loc);
        }

        // 1. Primary: Android system Geocoder (if available on device)
        PlaceLocation androidGeo = LocationHelper.reverseGeocodeWithGeocoder(appContext, loc.latitude, loc.longitude);
        if (androidGeo != null && !androidGeo.name.isEmpty() && !"Current location".equals(androidGeo.name)) {
            return androidGeo;
        }

        // 2. Network fallback: Photon (OpenStreetMap)
        try {
            String url = String.format(
                    Locale.US,
                    "https://photon.komoot.io/reverse?lon=%.5f&lat=%.5f&lang=en",
                    loc.longitude, loc.latitude
            );
            String raw = httpGet(url, connectTimeoutMs, readTimeoutMs, null);
            JSONObject obj = new JSONObject(raw);
            JSONArray features = obj.optJSONArray("features");
            if (features != null && features.length() > 0) {
                JSONObject props = features.getJSONObject(0).optJSONObject("properties");
                if (props != null) {
                    String city = props.optString("city", "");
                    String town = props.optString("town", "");
                    String village = props.optString("village", "");
                    String locality = props.optString("locality", "");
                    String name = props.optString("name", "");
                    String displayName = !city.isEmpty() ? city
                            : (!town.isEmpty() ? town
                            : (!village.isEmpty() ? village
                            : (!locality.isEmpty() ? locality : name)));
                    if (!displayName.isEmpty()) {
                        return LocationNormalizer.normalize(
                                displayName,
                                props.optString("state", ""),
                                props.optString("county", ""),
                                props.optString("country", ""),
                                props.optString("countrycode", ""),
                                loc.latitude,
                                loc.longitude,
                                true
                        );
                    }
                }
            }
        } catch (Exception ignored) {
        }

        // 3. Secondary network fallback: Nominatim
        try {
            String url = String.format(
                    Locale.US,
                    "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.5f&lon=%.5f&accept-language=en",
                    loc.latitude, loc.longitude
            );
            String raw = httpGet(url, connectTimeoutMs, readTimeoutMs, null);
            JSONObject obj = new JSONObject(raw);
            JSONObject addr = obj.optJSONObject("address");
            if (addr != null) {
                String displayName = firstNonEmpty(
                        addr.optString("city", ""),
                        addr.optString("town", ""),
                        addr.optString("village", ""),
                        addr.optString("suburb", ""),
                        addr.optString("municipality", ""),
                        addr.optString("county", ""),
                        obj.optString("name", "")
                );
                if (!displayName.isEmpty()) {
                    return LocationNormalizer.normalize(
                            displayName,
                            addr.optString("state", ""),
                            addr.optString("state_district", ""),
                            addr.optString("country", ""),
                            addr.optString("country_code", ""),
                            loc.latitude,
                            loc.longitude,
                            true
                    );
                }
            }
        } catch (Exception ignored) {
        }
        return loc;
    }

    public List<PlaceLocation> getCachedPlaceSearch(String query) {
        return searchCache.get(query);
    }

    public List<PlaceLocation> searchPlaces(String query) throws IOException {
        return searchPlaces(query, null);
    }

    public List<PlaceLocation> searchPlaces(String query, SearchCancellation cancel) throws IOException {
        if (query == null || query.trim().length() < 2) {
            return new ArrayList<>();
        }
        List<PlaceLocation> cached = searchCache.get(query);
        if (cached != null) {
            return cached;
        }

        final ParsedQuery parsed = PlaceSearchHelper.parseQuery(query);
        if (parsed.isCoordinates) {
            return new ArrayList<>();
        }

        final int searchConnectTimeoutMs = 5_000;
        final int searchReadTimeoutMs = 6_000;
        final List<SearchCandidate> merged = new ArrayList<>();
        IOException lastError = null;
        boolean anySuccess = false;

        boolean runPhotonInParallel = parsed.cityQuery.length() <= 3 || !parsed.qualifiers.isEmpty();

        Future<List<SearchCandidate>> omFuture = NET_POOL.submit(new Callable<List<SearchCandidate>>() {
            @Override
            public List<SearchCandidate> call() throws Exception {
                return fetchOpenMeteoCandidates(parsed.cityQuery, searchConnectTimeoutMs, searchReadTimeoutMs, cancel);
            }
        });
        Future<List<SearchCandidate>> photonFuture = runPhotonInParallel
                ? NET_POOL.submit(new Callable<List<SearchCandidate>>() {
            @Override
            public List<SearchCandidate> call() throws Exception {
                return fetchPhotonCandidates(parsed.rawQuery, searchConnectTimeoutMs, searchReadTimeoutMs, cancel);
            }
        })
                : null;

        try {
            List<SearchCandidate> omList = omFuture.get();
            if (omList != null) {
                merged.addAll(omList);
                anySuccess = true;
            }
        } catch (ExecutionException ee) {
            if (ee.getCause() instanceof IOException) {
                lastError = (IOException) ee.getCause();
            } else {
                lastError = new IOException("Open-Meteo search failed", ee.getCause());
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IOException("Search interrupted", ie);
        }

        if (cancel != null && cancel.isCancelled()) {
            return new ArrayList<>();
        }

        if (photonFuture != null) {
            try {
                List<SearchCandidate> phList = photonFuture.get();
                if (phList != null) {
                    merged.addAll(phList);
                    anySuccess = true;
                }
            } catch (ExecutionException ee) {
                if (lastError == null) {
                    lastError = (ee.getCause() instanceof IOException)
                            ? (IOException) ee.getCause()
                            : new IOException("Photon search failed", ee.getCause());
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new IOException("Search interrupted", ie);
            }
        } else if (merged.size() < 6 || !anySuccess) {
            try {
                List<SearchCandidate> phList = fetchPhotonCandidates(
                        parsed.rawQuery, searchConnectTimeoutMs, searchReadTimeoutMs, cancel);
                if (phList != null) {
                    merged.addAll(phList);
                    anySuccess = true;
                }
            } catch (IOException e) {
                if (lastError == null) lastError = e;
            }
        }

        if (cancel != null && cancel.isCancelled()) {
            return new ArrayList<>();
        }

        // Secondary fallback: Nominatim if Open-Meteo + Photon yielded no candidates
        if (merged.isEmpty()) {
            try {
                List<SearchCandidate> nomList = fetchNominatimCandidates(
                        parsed.rawQuery, searchConnectTimeoutMs, searchReadTimeoutMs, cancel);
                if (nomList != null) {
                    merged.addAll(nomList);
                    anySuccess = true;
                }
            } catch (IOException e) {
                if (lastError == null) lastError = e;
            }
        }

        if (cancel != null && cancel.isCancelled()) {
            return new ArrayList<>();
        }

        if (!anySuccess && lastError != null) {
            throw lastError;
        }

        List<PlaceLocation> ranked = PlaceSearchHelper.deduplicateAndRank(merged, parsed);
        searchCache.put(query, ranked);
        return ranked;
    }

    private List<SearchCandidate> fetchOpenMeteoCandidates(
            String cityQuery, int connectTimeoutMs, int readTimeoutMs, SearchCancellation cancel
    ) throws IOException {
        List<SearchCandidate> list = new ArrayList<>();
        if (cityQuery == null || cityQuery.trim().isEmpty()) return list;
        String encoded = URLEncoder.encode(cityQuery.trim(), StandardCharsets.UTF_8.name());
        String raw = httpGet(
                "https://geocoding-api.open-meteo.com/v1/search?name=" + encoded + "&count=20&language=en&format=json",
                connectTimeoutMs, readTimeoutMs, cancel
        );
        try {
            JSONObject obj = new JSONObject(raw);
            JSONArray arr = obj.optJSONArray("results");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item == null) continue;
                    String name = item.optString("name", "");
                    if (name.isEmpty()) continue;
                    double lat = item.optDouble("latitude", Double.NaN);
                    double lon = item.optDouble("longitude", Double.NaN);
                    if (Double.isNaN(lat) || Double.isNaN(lon)) continue;
                    String admin1 = item.optString("admin1", "");
                    String admin2 = item.optString("admin2", "");
                    String country = item.optString("country", "");
                    String countryCode = item.optString("country_code", "");
                    long pop = item.optLong("population", 0L);
                    String featureCode = item.optString("feature_code", "");
                    int prio = openMeteoFeaturePriority(featureCode);

                    LocationNormalizer.NormalizedFields nf = LocationNormalizer.normalizeFields(
                            name, admin1, admin2, country, countryCode, lat, lon
                    );
                    PlaceLocation place = new PlaceLocation(nf.name, nf.subtitle, lat, lon, false);
                    list.add(new SearchCandidate(place, pop, prio, nf.countryCode));
                }
            }
        } catch (Exception e) {
            throw new IOException("Open-Meteo search parse failed", e);
        }
        return list;
    }

    private List<SearchCandidate> fetchPhotonCandidates(
            String fullQuery, int connectTimeoutMs, int readTimeoutMs, SearchCancellation cancel
    ) throws IOException {
        List<SearchCandidate> list = new ArrayList<>();
        if (fullQuery == null || fullQuery.trim().isEmpty()) return list;
        String encoded = URLEncoder.encode(fullQuery.trim(), StandardCharsets.UTF_8.name());
        String raw = httpGet(
                "https://photon.komoot.io/api/?q=" + encoded + "&limit=15&lang=en",
                connectTimeoutMs, readTimeoutMs, cancel
        );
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
                    if (Double.isNaN(lat) || Double.isNaN(lon)) continue;
                    String name = firstNonEmpty(
                            props.optString("name", ""),
                            props.optString("city", ""),
                            props.optString("town", ""),
                            props.optString("village", "")
                    );
                    if (name.isEmpty()) continue;

                    String osmValue = props.optString("osm_value", "");
                    String type = props.optString("type", "");
                    String cityProp = props.optString("city", "");
                    String admin2 = (!cityProp.isEmpty() && !cityProp.equalsIgnoreCase(name))
                            ? cityProp : props.optString("county", "");
                    String admin1 = props.optString("state", "");
                    String country = props.optString("country", "");
                    String countryCode = props.optString("countrycode", "");

                    LocationNormalizer.NormalizedFields nf = LocationNormalizer.normalizeFields(
                            name, admin1, admin2, country, countryCode, lat, lon
                    );
                    PlaceLocation place = new PlaceLocation(nf.name, nf.subtitle, lat, lon, false);
                    int prio = photonFeaturePriority(type, osmValue);
                    list.add(new SearchCandidate(place, 0L, prio, nf.countryCode));
                }
            }
        } catch (Exception e) {
            throw new IOException("Photon search parse failed", e);
        }
        return list;
    }

    private List<SearchCandidate> fetchNominatimCandidates(
            String fullQuery, int connectTimeoutMs, int readTimeoutMs, SearchCancellation cancel
    ) throws IOException {
        List<SearchCandidate> list = new ArrayList<>();
        if (fullQuery == null || fullQuery.trim().isEmpty()) return list;
        String encoded = URLEncoder.encode(fullQuery.trim(), StandardCharsets.UTF_8.name());
        String raw = httpGet(
                "https://nominatim.openstreetmap.org/search?q=" + encoded + "&format=jsonv2&addressdetails=1&limit=10&accept-language=en",
                connectTimeoutMs, readTimeoutMs, cancel
        );
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item == null) continue;
                double lat = item.optDouble("lat", Double.NaN);
                double lon = item.optDouble("lon", Double.NaN);
                if (Double.isNaN(lat) || Double.isNaN(lon)) continue;
                JSONObject addr = item.optJSONObject("address");
                String name = item.optString("name", "");
                if (addr != null && name.isEmpty()) {
                    name = firstNonEmpty(
                            addr.optString("city", ""),
                            addr.optString("town", ""),
                            addr.optString("village", ""),
                            addr.optString("suburb", ""),
                            addr.optString("county", "")
                    );
                }
                if (name.isEmpty()) continue;
                String admin1 = addr != null ? addr.optString("state", "") : "";
                String admin2 = addr != null ? addr.optString("state_district", "") : "";
                String country = addr != null ? addr.optString("country", "") : "";
                String countryCode = addr != null ? addr.optString("country_code", "") : "";
                LocationNormalizer.NormalizedFields nf = LocationNormalizer.normalizeFields(
                        name, admin1, admin2, country, countryCode, lat, lon
                );
                PlaceLocation place = new PlaceLocation(nf.name, nf.subtitle, lat, lon, false);
                list.add(new SearchCandidate(place, 0L, 1, nf.countryCode));
            }
        } catch (Exception e) {
            throw new IOException("Nominatim search parse failed", e);
        }
        return list;
    }

    private static int openMeteoFeaturePriority(String featureCode) {
        if ("PPLC".equals(featureCode)) return 5; // Capital
        if ("PPLA".equals(featureCode)) return 4; // First-order admin capital
        if ("PPLA2".equals(featureCode)) return 3;
        if ("PPL".equals(featureCode)) return 2;
        return 1;
    }

    private static int photonFeaturePriority(String type, String osmValue) {
        if ("city".equalsIgnoreCase(type) || "city".equalsIgnoreCase(osmValue)) return 4;
        if ("town".equalsIgnoreCase(type) || "town".equalsIgnoreCase(osmValue)) return 3;
        if ("village".equalsIgnoreCase(type) || "suburb".equalsIgnoreCase(osmValue)) return 2;
        return 1;
    }

    private static String firstNonEmpty(String... vals) {
        if (vals == null) return "";
        for (String v : vals) {
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return "";
    }

    private WeatherBundle parseBundle(PlaceLocation loc, JSONObject root, JSONObject aqiRoot) {
        WeatherBundle bundle = new WeatherBundle();
        bundle.location = LocationNormalizer.normalize(loc);
        CurrentWeather cw = bundle.current;
        cw.timezone = root.optString("timezone", "");
        cw.elevationM = root.optDouble("elevation", Double.NaN);

        JSONObject cur = root.optJSONObject("current");
        if (cur != null) {
            cw.localTimeIso = cur.optString("time", "");
            cw.temperatureC = cur.optDouble("temperature_2m", Double.NaN);
            cw.apparentTempC = cur.optDouble("apparent_temperature", Double.NaN);
            cw.dewPointC = cur.optDouble("dew_point_2m", Double.NaN);
            cw.humidityPercent = cur.has("relative_humidity_2m") ? cur.optInt("relative_humidity_2m", -1) : -1;
            cw.isDay = cur.optInt("is_day", 1) == 1;
            cw.precipitationMm = cur.optDouble("precipitation", Double.NaN);
            cw.weatherCode = cur.optInt("weather_code", 0);
            cw.cloudCoverPercent = cur.has("cloud_cover") ? cur.optInt("cloud_cover", -1) : -1;
            cw.surfacePressureHpa = cur.optDouble("surface_pressure", Double.NaN);
            cw.pressureMslHpa = cur.optDouble("pressure_msl", Double.NaN);
            cw.windSpeedKmh = cur.optDouble("wind_speed_10m", Double.NaN);
            cw.windGustsKmh = cur.optDouble("wind_gusts_10m", Double.NaN);
            cw.windDirectionDeg = cur.has("wind_direction_10m") ? cur.optInt("wind_direction_10m", -1) : -1;
        }
        if (Double.isNaN(cw.dewPointC)) {
            cw.dewPointC = WeatherModels.computeDewPointC(cw.temperatureC, cw.humidityPercent);
        }

        // Parse hourly & align current hour for visibility, UV index, and pressure trend
        JSONObject hourly = root.optJSONObject("hourly");
        if (hourly != null) {
            JSONArray times = hourly.optJSONArray("time");
            JSONArray temps = hourly.optJSONArray("temperature_2m");
            JSONArray appTemps = hourly.optJSONArray("apparent_temperature");
            JSONArray hums = hourly.optJSONArray("relative_humidity_2m");
            JSONArray clouds = hourly.optJSONArray("cloud_cover");
            JSONArray codes = hourly.optJSONArray("weather_code");
            JSONArray probs = hourly.optJSONArray("precipitation_probability");
            JSONArray precips = hourly.optJSONArray("precipitation");
            JSONArray winds = hourly.optJSONArray("wind_speed_10m");
            JSONArray gusts = hourly.optJSONArray("wind_gusts_10m");
            JSONArray pressArr = hourly.optJSONArray("surface_pressure");
            JSONArray days = hourly.optJSONArray("is_day");
            JSONArray visArr = hourly.optJSONArray("visibility");
            JSONArray uvArr = hourly.optJSONArray("uv_index");
            JSONArray freezeArr = hourly.optJSONArray("freezing_level_height");
            JSONArray solarArr = hourly.optJSONArray("shortwave_radiation");
            JSONArray capeArr = hourly.optJSONArray("cape");
            JSONArray vpdArr = hourly.optJSONArray("vapour_pressure_deficit");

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
                if (freezeArr != null && startIdx < freezeArr.length()) {
                    cw.freezingLevelM = freezeArr.optDouble(startIdx, Double.NaN);
                }
                if (solarArr != null && startIdx < solarArr.length()) {
                    cw.solarRadiationWm2 = solarArr.optDouble(startIdx, Double.NaN);
                }
                if (capeArr != null && startIdx < capeArr.length()) {
                    cw.capeJkg = capeArr.optDouble(startIdx, Double.NaN);
                }
                if (vpdArr != null && startIdx < vpdArr.length()) {
                    cw.vpdKpa = vpdArr.optDouble(startIdx, Double.NaN);
                }
                if (pressArr != null && startIdx < pressArr.length()) {
                    double pNow = pressArr.optDouble(startIdx, Double.NaN);
                    if (startIdx >= 3) {
                        double pRef = pressArr.optDouble(startIdx - 3, Double.NaN);
                        if (!Double.isNaN(pNow) && !Double.isNaN(pRef)) {
                            double diff = pNow - pRef;
                            cw.pressureTrend = diff >= 1.0 ? "Rising" : (diff <= -1.0 ? "Falling" : "Steady");
                        }
                    } else if (startIdx + 3 < pressArr.length()) {
                        double pRef = pressArr.optDouble(startIdx + 3, Double.NaN);
                        if (!Double.isNaN(pNow) && !Double.isNaN(pRef)) {
                            double diff = pRef - pNow;
                            cw.pressureTrend = diff >= 1.0 ? "Rising" : (diff <= -1.0 ? "Falling" : "Steady");
                        }
                    }
                }

                int endIdx = Math.min(times.length(), startIdx + 24);
                for (int i = startIdx; i < endIdx; i++) {
                    HourlyPoint hp = new HourlyPoint();
                    hp.timeIso = times.optString(i, "");
                    hp.temperatureC = temps != null ? temps.optDouble(i, Double.NaN) : Double.NaN;
                    hp.apparentTempC = appTemps != null ? appTemps.optDouble(i, Double.NaN) : Double.NaN;
                    hp.humidityPercent = hums != null ? hums.optInt(i, -1) : -1;
                    hp.cloudCoverPercent = clouds != null ? clouds.optInt(i, -1) : -1;
                    hp.weatherCode = codes != null ? codes.optInt(i, 0) : 0;
                    hp.precipProb = probs != null ? probs.optInt(i, -1) : -1;
                    hp.precipitationMm = precips != null ? precips.optDouble(i, Double.NaN) : Double.NaN;
                    hp.windSpeedKmh = winds != null ? winds.optDouble(i, Double.NaN) : Double.NaN;
                    hp.windGustsKmh = gusts != null ? gusts.optDouble(i, Double.NaN) : Double.NaN;
                    hp.freezingLevelM = freezeArr != null ? freezeArr.optDouble(i, Double.NaN) : Double.NaN;
                    hp.uvIndex = uvArr != null ? uvArr.optDouble(i, Double.NaN) : Double.NaN;
                    hp.isDay = days == null || days.optInt(i, 1) == 1;
                    bundle.hourly.add(hp);
                }
            }
        }

        // Parse 15-minute precipitation nowcast (next 2 hours)
        JSONObject minutely = root.optJSONObject("minutely_15");
        if (minutely != null) {
            JSONArray mTimes = minutely.optJSONArray("time");
            JSONArray mPrecip = minutely.optJSONArray("precipitation");
            if (mTimes != null && mPrecip != null && mTimes.length() > 0) {
                int mStart = 0;
                if (cw.localTimeIso != null && cw.localTimeIso.length() >= 16) {
                    String nowKey = cw.localTimeIso.substring(0, 16);
                    for (int i = 0; i < mTimes.length(); i++) {
                        String t = mTimes.optString(i, "");
                        if (t.compareTo(nowKey) >= 0) {
                            mStart = Math.max(0, i - (t.equals(nowKey) ? 0 : 1));
                            break;
                        }
                    }
                }
                int mEnd = Math.min(mTimes.length(), mStart + 8);
                for (int i = mStart; i < mEnd; i++) {
                    MinutelyPoint mp = new MinutelyPoint();
                    mp.timeIso = mTimes.optString(i, "");
                    double p = mPrecip.optDouble(i, 0.0);
                    mp.precipitationMm = Double.isNaN(p) ? 0.0 : Math.max(0.0, p);
                    bundle.minutely.add(mp);
                }
            }
        }

        // Parse daily forecast (skipping yesterday if past_days=1 is present)
        JSONObject daily = root.optJSONObject("daily");
        if (daily != null) {
            JSONArray dates = daily.optJSONArray("time");
            JSONArray codes = daily.optJSONArray("weather_code");
            JSONArray maxes = daily.optJSONArray("temperature_2m_max");
            JSONArray mins = daily.optJSONArray("temperature_2m_min");
            JSONArray probs = daily.optJSONArray("precipitation_probability_max");
            JSONArray precipSums = daily.optJSONArray("precipitation_sum");
            JSONArray snowSums = daily.optJSONArray("snowfall_sum");
            JSONArray precipHours = daily.optJSONArray("precipitation_hours");
            JSONArray sunshineSecs = daily.optJSONArray("sunshine_duration");
            JSONArray windMaxes = daily.optJSONArray("wind_speed_10m_max");
            JSONArray sunrises = daily.optJSONArray("sunrise");
            JSONArray sunsets = daily.optJSONArray("sunset");
            JSONArray uvs = daily.optJSONArray("uv_index_max");

            if (dates != null && dates.length() > 0) {
                int todayIdx = 0;
                if (cw.localTimeIso != null && cw.localTimeIso.length() >= 10) {
                    String todayPrefix = cw.localTimeIso.substring(0, 10);
                    for (int i = 0; i < dates.length(); i++) {
                        if (dates.optString(i, "").startsWith(todayPrefix)) {
                            todayIdx = i;
                            break;
                        }
                    }
                }
                if (todayIdx > 0) {
                    if (maxes != null) cw.yesterdayMaxC = maxes.optDouble(todayIdx - 1, Double.NaN);
                    if (sunrises != null) cw.yesterdaySunriseIso = sunrises.optString(todayIdx - 1, "");
                    if (sunsets != null) cw.yesterdaySunsetIso = sunsets.optString(todayIdx - 1, "");
                }
                int endDaily = Math.min(dates.length(), todayIdx + 14);
                for (int i = todayIdx; i < endDaily; i++) {
                    DailyForecast df = new DailyForecast();
                    df.dateIso = dates.optString(i, "");
                    df.weatherCode = codes != null ? codes.optInt(i, 0) : 0;
                    df.maxTempC = maxes != null ? maxes.optDouble(i, Double.NaN) : Double.NaN;
                    df.minTempC = mins != null ? mins.optDouble(i, Double.NaN) : Double.NaN;
                    df.precipProbMax = probs != null ? probs.optInt(i, -1) : -1;
                    df.precipitationSumMm = precipSums != null ? precipSums.optDouble(i, Double.NaN) : Double.NaN;
                    df.snowfallSumCm = snowSums != null ? snowSums.optDouble(i, Double.NaN) : Double.NaN;
                    df.precipitationHours = precipHours != null ? precipHours.optDouble(i, Double.NaN) : Double.NaN;
                    df.sunshineDurationSec = sunshineSecs != null ? sunshineSecs.optDouble(i, Double.NaN) : Double.NaN;
                    df.windSpeedMaxKmh = windMaxes != null ? windMaxes.optDouble(i, Double.NaN) : Double.NaN;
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
                    cw.sunshineDurationSec = today.sunshineDurationSec;
                    cw.precipitationHours = today.precipitationHours;
                }
            }
        }

        // Parse Air Quality & Pollen (aligned to local calendar day)
        if (aqiRoot != null) {
            AirQuality aq = bundle.airQuality;
            JSONObject aCur = aqiRoot.optJSONObject("current");
            if (aCur != null) {
                aq.usAqi = aCur.has("us_aqi") && !aCur.isNull("us_aqi") ? aCur.optInt("us_aqi", -1) : -1;
                aq.euAqi = aCur.has("european_aqi") && !aCur.isNull("european_aqi") ? aCur.optInt("european_aqi", -1) : -1;
                aq.pm25 = aCur.optDouble("pm2_5", Double.NaN);
                aq.pm10 = aCur.optDouble("pm10", Double.NaN);
                aq.ozone = aCur.optDouble("ozone", Double.NaN);
                aq.no2 = aCur.optDouble("nitrogen_dioxide", Double.NaN);
                aq.so2 = aCur.optDouble("sulphur_dioxide", Double.NaN);
                aq.co = aCur.optDouble("carbon_monoxide", Double.NaN);
                aq.dust = aCur.optDouble("dust", Double.NaN);
                aq.aod = aCur.optDouble("aerosol_optical_depth", Double.NaN);
                aq.pollenAlder = aCur.optDouble("alder_pollen", Double.NaN);
                aq.pollenBirch = aCur.optDouble("birch_pollen", Double.NaN);
                aq.pollenGrass = aCur.optDouble("grass_pollen", Double.NaN);
                aq.pollenMugwort = aCur.optDouble("mugwort_pollen", Double.NaN);
                aq.pollenOlive = aCur.optDouble("olive_pollen", Double.NaN);
                aq.pollenRagweed = aCur.optDouble("ragweed_pollen", Double.NaN);
            }
            JSONObject aHourly = aqiRoot.optJSONObject("hourly");
            if (aHourly != null) {
                JSONArray hUsAqi = aHourly.optJSONArray("us_aqi");
                JSONArray hTimes = aHourly.optJSONArray("time");
                String localDatePrefix = (cw.localTimeIso != null && cw.localTimeIso.length() >= 10)
                        ? cw.localTimeIso.substring(0, 10) : null;
                if (hUsAqi != null && hUsAqi.length() > 0) {
                    int minA = Integer.MAX_VALUE;
                    int maxA = -1;
                    boolean usedPrefixMatch = false;
                    if (localDatePrefix != null && hTimes != null && hTimes.length() == hUsAqi.length()) {
                        for (int i = 0; i < hUsAqi.length(); i++) {
                            if (!hTimes.optString(i, "").startsWith(localDatePrefix)) continue;
                            usedPrefixMatch = true;
                            if (!hUsAqi.isNull(i)) {
                                int v = hUsAqi.optInt(i, -1);
                                if (v >= 0) {
                                    if (v < minA) minA = v;
                                    if (v > maxA) maxA = v;
                                }
                            }
                        }
                    }
                    if (!usedPrefixMatch) {
                        int limit = Math.min(24, hUsAqi.length());
                        for (int i = 0; i < limit; i++) {
                            if (!hUsAqi.isNull(i)) {
                                int v = hUsAqi.optInt(i, -1);
                                if (v >= 0) {
                                    if (v < minA) minA = v;
                                    if (v > maxA) maxA = v;
                                }
                            }
                        }
                    }
                    if (maxA >= 0) {
                        aq.usAqiMinToday = minA;
                        aq.usAqiMaxToday = maxA;
                    }
                }
            }
        }

        return bundle;
    }

    private String httpGet(String urlStr) throws IOException {
        return httpGet(urlStr, DEFAULT_CONNECT_TIMEOUT_MS, DEFAULT_READ_TIMEOUT_MS, null);
    }

    private String httpGet(String urlStr, int connectTimeoutMs, int readTimeoutMs) throws IOException {
        return httpGet(urlStr, connectTimeoutMs, readTimeoutMs, null);
    }

    private String httpGet(String urlStr, int connectTimeoutMs, int readTimeoutMs, SearchCancellation cancel) throws IOException {
        if (cancel != null && cancel.isCancelled()) {
            throw new IOException("Request cancelled");
        }
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestProperty("User-Agent", userAgent);
            conn.setRequestProperty("Accept", "application/json");
            if (cancel != null) {
                cancel.register(conn);
                if (cancel.isCancelled()) {
                    throw new IOException("Request cancelled");
                }
            }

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
                    if (cancel != null && cancel.isCancelled()) {
                        throw new IOException("Request cancelled");
                    }
                    total += n;
                    if (total > MAX_RESPONSE_BYTES) {
                        throw new IOException("Weather response too large");
                    }
                    out.write(buf, 0, n);
                }
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally {
            if (cancel != null && conn != null) {
                cancel.unregister(conn);
            }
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

    public static boolean isSamePlace(PlaceLocation a, PlaceLocation b) {
        if (a == null || b == null) return false;
        return Math.abs(a.latitude - b.latitude) < 0.01 && Math.abs(a.longitude - b.longitude) < 0.01;
    }

    private static String legacyPlaceCacheKey(PlaceLocation loc) {
        return String.format(Locale.US, "%s%.2f_%.2f", KEY_LEGACY_PLACE_CACHE_PREFIX, loc.latitude, loc.longitude);
    }

    private static String placeSummaryKey(PlaceLocation loc) {
        return String.format(Locale.US, "%s%.2f_%.2f", KEY_SUMMARY_PREFIX, loc.latitude, loc.longitude);
    }

    private File placeCacheFile(PlaceLocation loc) {
        String rawName = String.format(Locale.US, "place_%.2f_%.2f.json", loc.latitude, loc.longitude);
        String safe = rawName.replaceAll("[^a-zA-Z0-9._-]", "_");
        return new File(cacheDir, safe);
    }

    private PlaceSummary migrateLegacyPlaceCacheEntry(PlaceLocation loc, String legacyKey, String legacyRaw) {
        try {
            JSONObject wrap = new JSONObject(legacyRaw);
            String wJson = wrap.optString("w", "");
            double tc = wrap.has("tc") ? wrap.optDouble("tc", Double.NaN) : Double.NaN;
            int wc = wrap.optInt("wc", 0);
            if (Double.isNaN(tc) && !wJson.isEmpty()) {
                JSONObject cur = new JSONObject(wJson).optJSONObject("current");
                if (cur != null) {
                    tc = cur.optDouble("temperature_2m", Double.NaN);
                    wc = cur.optInt("weather_code", 0);
                }
            }
            writeTextFileAtomic(placeCacheFile(loc), legacyRaw);
            String sumKey = placeSummaryKey(loc);
            if (!Double.isNaN(tc)) {
                persistSummaryPref(sumKey, tc, wc);
                PlaceSummary summary = new PlaceSummary(tc, wc);
                synchronized (summaryCache) {
                    summaryCache.put(sumKey, summary);
                }
                prefs.edit().remove(legacyKey).apply();
                return summary;
            }
            prefs.edit().remove(legacyKey).apply();
        } catch (Exception ignored) {
        }
        return null;
    }

    private void persistSummaryPref(String sumKey, double tempC, int weatherCode) {
        if (Double.isNaN(tempC)) return;
        try {
            JSONObject obj = new JSONObject();
            obj.put("tc", tempC);
            obj.put("wc", weatherCode);
            prefs.edit().putString(sumKey, obj.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void savePerPlaceCache(
            PlaceLocation loc, String weatherRaw, String aqiRaw,
            long fetchedAt, String modelLabel, double tempC, int weatherCode
    ) {
        String sumKey = placeSummaryKey(loc);
        if (!Double.isNaN(tempC)) {
            synchronized (summaryCache) {
                summaryCache.put(sumKey, new PlaceSummary(tempC, weatherCode));
            }
            persistSummaryPref(sumKey, tempC, weatherCode);
        }
        try {
            JSONObject wrap = new JSONObject();
            wrap.put("w", weatherRaw);
            wrap.put("a", aqiRaw != null ? aqiRaw : "");
            wrap.put("t", fetchedAt);
            wrap.put("m", modelLabel != null ? modelLabel : "");
            if (!Double.isNaN(tempC)) {
                wrap.put("tc", tempC);
                wrap.put("wc", weatherCode);
            }
            writeTextFileAtomic(placeCacheFile(loc), wrap.toString());
            prefs.edit().remove(legacyPlaceCacheKey(loc)).apply();
        } catch (Exception ignored) {
        }
    }

    private void writeTextFileAtomic(File target, String content) {
        if (target == null || content == null) return;
        synchronized (FILE_LOCK) {
            if (!cacheDir.exists() && !cacheDir.mkdirs() && !cacheDir.exists()) {
                return;
            }
            File tmp = new File(cacheDir, target.getName() + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp, false)) {
                fos.write(content.getBytes(StandardCharsets.UTF_8));
                fos.getFD().sync();
            } catch (Exception e) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return;
            }
            if (!tmp.renameTo(target)) {
                if (target.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                }
                if (!tmp.renameTo(target)) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
            }
        }
    }

    private String readTextFile(File target) {
        if (target == null) return null;
        synchronized (FILE_LOCK) {
            if (!target.exists() || !target.isFile()) return null;
            try (FileInputStream fis = new FileInputStream(target);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int total = 0;
                int n;
                while ((n = fis.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_RESPONSE_BYTES * 2) {
                        return null;
                    }
                    out.write(buf, 0, n);
                }
                return out.toString(StandardCharsets.UTF_8.name());
            } catch (Exception e) {
                return null;
            }
        }
    }

    private void deletePlaceCache(PlaceLocation loc) {
        if (loc == null) return;
        String sumKey = placeSummaryKey(loc);
        synchronized (summaryCache) {
            summaryCache.remove(sumKey);
        }
        synchronized (FILE_LOCK) {
            File f = placeCacheFile(loc);
            if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
        prefs.edit()
                .remove(sumKey)
                .remove(legacyPlaceCacheKey(loc))
                .apply();
    }

    public List<PlaceLocation> getRecentPlaces() {
        List<PlaceLocation> list = new ArrayList<>();
        String raw = prefs.getString("recent_places_json", "[]");
        boolean migrated = false;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                PlaceLocation orig = new PlaceLocation(
                        o.optString("name", "Pinned location"),
                        o.optString("sub", ""),
                        o.optDouble("lat", 0.0),
                        o.optDouble("lon", 0.0),
                        o.optBoolean("cur", false)
                );
                PlaceLocation norm = LocationNormalizer.normalize(orig);
                if (!orig.name.equals(norm.name) || !orig.subtitle.equals(norm.subtitle)) {
                    migrated = true;
                }
                list.add(norm);
            }
        } catch (Exception ignored) {
        }
        if (migrated && !list.isEmpty()) {
            saveRecentPlacesList(list);
        }
        return list;
    }

    public void rememberPlace(PlaceLocation loc) {
        if (loc == null) return;
        loc = LocationNormalizer.normalize(loc);
        List<PlaceLocation> existing = getRecentPlaces();
        List<PlaceLocation> updated = new ArrayList<>();

        if (loc.isCurrentLocation) {
            updated.add(loc);
            for (PlaceLocation p : existing) {
                if (!p.isCurrentLocation && !isSamePlace(p, loc)) {
                    if (updated.size() < MAX_SAVED_PLACES) {
                        updated.add(p);
                    } else {
                        deletePlaceCache(p);
                    }
                }
            }
        } else {
            boolean replacedInPlace = false;
            for (PlaceLocation p : existing) {
                if (isSamePlace(p, loc)) {
                    updated.add(loc);
                    replacedInPlace = true;
                } else {
                    updated.add(p);
                }
            }
            if (!replacedInPlace) {
                updated.add(loc);
                while (updated.size() > MAX_SAVED_PLACES) {
                    int dropIdx = (updated.size() > 1 && updated.get(0).isCurrentLocation) ? 1 : 0;
                    PlaceLocation dropped = updated.remove(dropIdx);
                    deletePlaceCache(dropped);
                }
            }
        }
        saveRecentPlacesList(updated);
    }

    public void removeRecentPlace(PlaceLocation loc) {
        if (loc == null) return;
        List<PlaceLocation> existing = getRecentPlaces();
        List<PlaceLocation> updated = new ArrayList<>();
        for (PlaceLocation p : existing) {
            if (!isSamePlace(p, loc)) {
                updated.add(p);
            }
        }
        deletePlaceCache(loc);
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
