package com.skyindex.weather;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Address;
import android.location.Geocoder;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int WIDTH_LIMIT = 600;
    private static final int LOCATION_PERMISSION = 1;
    private static final int HERO_TEXT = 0xfff7fffa;
    private static final int HERO_MUTED = 0xffcbe5d9;
    private static final int HERO_ACCENT = 0xffb5efc7;
    private final ExecutorService requests = Executors.newFixedThreadPool(2);
    private DeviceLocation deviceLocation;
    private SharedPreferences preferences;
    private WeatherApi.City city;
    private JSONObject weather;
    private JSONObject air;
    private long fetchedAt;
    private int requestId;
    private int searchId;
    private int locationId;
    private boolean locating;
    private String locationStatus;
    private boolean loading;
    private boolean forecastFailed;
    private boolean sceneEntered;
    private boolean displayedMotion;
    private boolean displayedFahrenheit;
    private LinearLayout body;
    private View placeButton;
    private TextView forecastStatus;
    private FrameLayout airSlot;
    private int background;
    private int card;
    private int ink;
    private int muted;
    private int accent;
    private int outline;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        WeatherColors colors = new WeatherColors(this, Edition.ENHANCED);
        background = colors.background;
        card = colors.card;
        ink = colors.ink;
        muted = colors.muted;
        accent = colors.accent;
        outline = colors.outline;

        preferences = ForecastStore.preferences(this);
        deviceLocation = new DeviceLocation(getSystemService(LocationManager.class));
        city = ForecastStore.selected(preferences);
        readSavedForecast();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(background);
        root.setFitsSystemWindows(true);
        ScrollView scroll = new ForecastScroll(this, this::refresh);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        FrameLayout center = new FrameLayout(this);
        scroll.addView(center, new ScrollView.LayoutParams(-1, -2));
        LinearLayout column = vertical();
        column.setPadding(dp(18), 0, dp(18), dp(22));
        int width = getResources().getConfiguration().screenWidthDp > WIDTH_LIMIT ? dp(WIDTH_LIMIT) : -1;
        center.addView(column, frame(width, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        LinearLayout header = row();
        TextView brand = text("Sky Index", 23, ink, true);
        brand.setLetterSpacing(-.04f);
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        placeButton = WeatherMenu.button(this, true, accent, card);
        placeButton.setOnClickListener(view -> showSearch());
        header.addView(placeButton, new LinearLayout.LayoutParams(dp(48), dp(48)));
        View menu = WeatherMenu.button(this, false, accent, card);
        menu.setOnClickListener(view -> WeatherMenu.showMenu(this, view, city != null && !loading, this::refresh));
        LinearLayout.LayoutParams menuParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        menuParams.setMarginStart(dp(8));
        header.addView(menu, menuParams);

        LinearLayout page = vertical();
        root.addView(page, frame(-1, -1, Gravity.TOP));
        header.setPadding(dp(18), dp(12), dp(18), dp(6));
        LinearLayout.LayoutParams toolbar = new LinearLayout.LayoutParams(width, -2);
        toolbar.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(header, toolbar);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        body = vertical();
        add(column, body, 0);
        setContentView(root);
        render();
    }

    @Override protected void onResume() {
        super.onResume();
        boolean redraw = displayedFahrenheit != preferences.getBoolean("fahrenheit", false)
                || (Edition.ENHANCED && displayedMotion != preferences.getBoolean("motion", true));
        if (ForecastStore.matches(preferences, city) && preferences.getLong("fetched", 0) > fetchedAt) {
            readSavedForecast();
            redraw = true;
        }
        if (redraw) render();
        if (city != null && (weather == null || isSavedWeather())) refresh();
    }

    private void readSavedForecast() {
        if (!ForecastStore.matches(preferences, city)) return;
        weather = ForecastStore.read(preferences, "forecast");
        air = ForecastStore.read(preferences, "air");
        fetchedAt = preferences.getLong("fetched", 0);
    }

    private void refresh() {
        if (loading || city == null) return;
        WeatherApi.City requestedCity = city;
        int request = ++requestId;
        long startedAt = System.currentTimeMillis();
        loading = true;
        forecastFailed = false;
        if (forecastStatus == null) render();
        else updateForecastStatus();
        requests.execute(() -> {
            try {
                JSONObject latest = WeatherApi.forecast(requestedCity);
                runOnUiThread(() -> acceptForecast(request, requestedCity, latest, startedAt));
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (!valid(request)) return;
                    loading = false;
                    forecastFailed = true;
                    updateForecastStatus();
                });
                return;
            }
            JSONObject latestAir = null;
            try { latestAir = WeatherApi.air(requestedCity); } catch (Exception ignored) {}
            JSONObject result = latestAir;
            runOnUiThread(() -> acceptAir(request, result));
        });
    }

    private boolean valid(int request) {
        return request == requestId && !isDestroyed() && !isFinishing();
    }

    private void acceptForecast(int request, WeatherApi.City requestedCity, JSONObject latest, long startedAt) {
        if (!valid(request)) return;
        if (ForecastStore.save(preferences, requestedCity, latest, startedAt)) {
            weather = latest;
            fetchedAt = preferences.getLong("fetched", 0);
        } else {
            readSavedForecast();
        }
        loading = false;
        render();
        Edition.widgetsChanged(this);
    }

    private void acceptAir(int request, JSONObject latestAir) {
        if (!valid(request) || latestAir == null) return;
        air = latestAir;
        ForecastStore.saveAir(preferences, city, air);
        renderAir();
    }

    private void selectCity(WeatherApi.City selected) {
        deviceLocation.cancel();
        ++locationId;
        locating = false;
        locationStatus = null;
        boolean samePlace = city != null && selected.key().equals(city.key());
        city = selected;
        ForecastStore.select(preferences, city);
        Edition.widgetsChanged(this);
        if (samePlace) {
            if (weather == null && !loading) refresh();
            else render();
            return;
        }
        weather = null;
        air = null;
        fetchedAt = 0;
        sceneEntered = false;
        forecastStatus = null;
        loading = false;
        readSavedForecast();
        refresh();
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void useLocation() {
        if (locating) return;
        if (!hasLocationPermission()) {
            requestPermissions(new String[] {Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION}, LOCATION_PERMISSION);
            return;
        }
        locating = true;
        locationStatus = "Finding your location…";
        render();
        deviceLocation.find((location, failure) -> {
            if (isFinishing() || isDestroyed()) return;
            locating = false;
            locationStatus = failure;
            if (location == null) {
                render();
                return;
            }
            double lat = Math.round(location.getLatitude() * 10_000) / 10_000d;
            double lon = Math.round(location.getLongitude() * 10_000) / 10_000d;
            WeatherApi.City here = new WeatherApi.City("Current location",
                    WeatherApi.coordinateLabel(lat, lon), lat, lon);
            selectCity(here);
            if (Geocoder.isPresent()) {
                int request = locationId;
                requests.execute(() -> nameCurrentLocation(here, request));
            }
        });
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode != LOCATION_PERMISSION) return;
        if (hasLocationPermission()) {
            useLocation();
        } else {
            locationStatus = "Location permission unavailable. You can still search by name or coordinates.";
            render();
        }
    }

    private void nameCurrentLocation(WeatherApi.City here, int request) {
        try {
            List<Address> addresses = new Geocoder(this, Locale.getDefault())
                    .getFromLocation(here.latitude, here.longitude, 1);
            if (addresses == null || addresses.isEmpty()) return;
            Address address = addresses.get(0);
            String name = address.getSubLocality();
            if (name == null || name.isEmpty()) name = address.getLocality();
            if (name == null || name.isEmpty()) return;
            String area = address.getAdminArea();
            WeatherApi.City named = new WeatherApi.City(name,
                    area == null || area.equalsIgnoreCase(name) ? here.area : area, here.latitude, here.longitude);
            runOnUiThread(() -> {
                if (request != locationId || isFinishing() || isDestroyed()) return;
                city = named;
                ForecastStore.select(preferences, named);
                render();
                Edition.widgetsChanged(this);
            });
        } catch (Exception ignored) {
            // Coordinates are enough to show the forecast when there is no place name.
        }
    }

    private void render() {
        displayedMotion = preferences.getBoolean("motion", true);
        displayedFahrenheit = preferences.getBoolean("fahrenheit", false);
        placeButton.setVisibility(city == null ? View.GONE : View.VISIBLE);
        body.removeAllViews();
        airSlot = null;
        forecastStatus = null;
        if (city == null) {
            LinearLayout setup = panel("Choose a place");
            add(setup, text("Find weather for your current location, a town, a village or a neighborhood.",
                    14, muted, false), 8);
            Button locate = action("Use my location");
            locate.setEnabled(!locating);
            locate.setOnClickListener(view -> useLocation());
            add(setup, locate, 14);
            Button search = action("Search for a place");
            search.setOnClickListener(view -> showSearch());
            add(setup, search, 7);
            add(body, setup, 13);
            addLocationStatus();
            return;
        }
        addLocationStatus();
        JSONObject current = weather == null ? null : weather.optJSONObject("current");
        JSONObject daily = weather == null ? null : weather.optJSONObject("daily");
        JSONObject hourly = weather == null ? null : weather.optJSONObject("hourly");

        View headline = hero(current, daily);
        add(body, headline, 13);
        if (Edition.ENHANCED && current != null && !sceneEntered) {
            sceneEntered = true;
            Edition.enterScene(headline, preferences);
        }
        forecastStatus = text("", 13, muted, false);
        forecastStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(body, forecastStatus, 9);
        updateForecastStatus();
        if (current != null && daily != null && hourly != null) {
            int hour = firstHour(hourly, current.optString("time"));
            add(body, hourlyCard(hourly, current, hour), 12);
            add(body, dailyCard(daily), 12);
            add(body, detailCard(current, hourly, daily, hour), 12);
            airSlot = new FrameLayout(this);
            add(body, airSlot, 0);
            renderAir();
        }

    }

    private void updateForecastStatus() {
        if (forecastStatus == null) return;
        String message = null;
        if (loading) message = weather == null ? "Fetching the forecast…" : "Refreshing forecast…";
        else if (weather == null) message = "Weather is unavailable. Pull down to retry.";
        else if (forecastFailed) message = "Update failed. Showing saved weather.";
        forecastStatus.setText(message);
        forecastStatus.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }

    private TextView placeAttribution() {
        TextView source = text("Place search © OpenStreetMap contributors", 12, muted, false);
        source.setOnClickListener(view -> openLink("https://www.openstreetmap.org/copyright"));
        return source;
    }

    private void openLink(String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        try { startActivity(intent); } catch (android.content.ActivityNotFoundException ignored) {}
    }

    private void addLocationStatus() {
        if (locationStatus != null) {
            TextView status = text(locationStatus, 13, muted, false);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            add(body, status, 9);
        }
    }

    private View hero(JSONObject current, JSONObject daily) {
        FrameLayout hero = new FrameLayout(this);
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                Edition.ENHANCED ? new int[] {0xff13223b, 0xff315779}
                        : new int[] {0xff102f2c, 0xff1c5546, 0xff2d6355});
        gradient.setCornerRadius(dp(Edition.ENHANCED ? 27 : 24));
        hero.setBackground(gradient);

        LinearLayout main = vertical();
        int heroPadding = dp(Edition.ENHANCED ? 22 : 18);
        main.setPadding(heroPadding, heroPadding, heroPadding, heroPadding);
        hero.addView(main, frame(-1, -2, Gravity.TOP));
        TextView place = text(city.name, Edition.ENHANCED ? 29 : 25, HERO_TEXT, true);
        add(main, place, 0);
        if (Edition.ENHANCED) {
            place.setOnClickListener(view -> showSearch());
            place.setMaxLines(2);
            place.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        if (!city.area.isEmpty()) {
            TextView area = text(city.area, 13, HERO_MUTED, false);
            if (Edition.ENHANCED) {
                area.setMaxWidth(dp(225));
                area.setMaxLines(2);
                area.setEllipsize(android.text.TextUtils.TruncateAt.END);
            }
            add(main, area, 2);
        }
        if (current == null) return hero;

        int code = current.optInt("weather_code", -1);
        boolean day = current.optInt("is_day", 1) == 1;
        View scene = Edition.weatherScene(this, code, day, preferences);
        if (scene != null) {
            hero.addView(scene, 0, frame(-1, -1, Gravity.TOP));
        }
        LinearLayout reading = row();
        LinearLayout forecast = vertical();
        TextView temp = text(degrees(current.optDouble("temperature_2m")),
                Edition.ENHANCED ? 83 : 76, HERO_TEXT, true);
        temp.setLetterSpacing(-.08f);
        temp.setIncludeFontPadding(false);
        forecast.addView(temp);
        add(forecast, text(Conditions.label(code), 16, HERO_TEXT, true), 1);
        reading.addView(forecast, new LinearLayout.LayoutParams(0, -2, 1));
        View graphic = scene == null ? new WeatherGlyph(this, code, day, HERO_TEXT, HERO_ACCENT) : new View(this);
        reading.addView(graphic, new LinearLayout.LayoutParams(dp(88), dp(88)));
        add(main, reading, Edition.ENHANCED ? 29 : 15);

        String range = daily == null ? "" : "   H " + degrees(number(daily, "temperature_2m_max", 0))
                + "   L " + degrees(number(daily, "temperature_2m_min", 0));
        int readingAccent = Edition.ENHANCED ? 0xffd1e8ff : HERO_ACCENT;
        add(main, text("Feels like " + degrees(current.optDouble("apparent_temperature")) + range,
                13, readingAccent, true), Edition.ENHANCED ? 19 : 12);
        String measured = time(current.optString("time"));
        if (!measured.equals("—")) {
            String update = isSavedWeather() ? "Saved weather · " : "";
            add(main, text(update + "As of " + weekday(current.optString("time"), "d MMM")
                    + ", " + measured + " local", 12, HERO_MUTED, false), 5);
        }
        return hero;
    }

    private LinearLayout hourlyCard(JSONObject hourly, JSONObject current, int start) {
        LinearLayout panel = panel("Next 24 hours");
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout hours = row();
        JSONArray times = hourly.optJSONArray("time");
        int end = Math.min(times == null ? 0 : times.length(), start + 24);
        double[] readings = Edition.ENHANCED ? new double[Math.max(end - start, 0)] : null;
        boolean savedWeather = isSavedWeather();
        for (int i = start; i < end; i++) {
            LinearLayout item = vertical();
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(dp(4), dp(5), dp(4), dp(1));
            boolean now = i == start;
            String label = now && !savedWeather ? "Now" : time(times.optString(i));
            int condition = now ? current.optInt("weather_code", -1) : code(hourly, i);
            boolean day = now ? current.optInt("is_day", 1) == 1 : number(hourly, "is_day", i) != 0;
            double temperatureValue = now ? current.optDouble("temperature_2m")
                    : number(hourly, "temperature_2m", i);
            String temperature = degrees(temperatureValue);
            if (readings != null) readings[i - start] = temperatureValue;
            String chance = unit(number(hourly, "precipitation_probability", i), "%");
            item.addView(text(label, 12, muted, true), new LinearLayout.LayoutParams(-2, -2));
            add(item, new WeatherGlyph(this, condition, day,
                    muted, accent), 5, dp(27), dp(27));
            item.addView(text(temperature, 17, ink, true), new LinearLayout.LayoutParams(-2, -2));
            item.addView(text(chance, 12, accent, false), new LinearLayout.LayoutParams(-2, -2));
            item.setContentDescription(label + ", " + Conditions.label(condition) + ", "
                    + temperature + ", rain chance " + chance);
            hours.addView(item, new LinearLayout.LayoutParams(dp(60), -2));
        }
        if (readings != null && readings.length > 0) {
            LinearLayout graph = vertical();
            int width = readings.length * dp(60);
            add(graph, Edition.hourlyTrend(this, readings, accent), 0, width, dp(40));
            add(graph, hours, 3, width, -2);
            scroll.addView(graph, new HorizontalScrollView.LayoutParams(width, -2));
        } else {
            scroll.addView(hours, new HorizontalScrollView.LayoutParams(-2, -2));
        }
        add(panel, scroll, 9);
        return panel;
    }

    private LinearLayout dailyCard(JSONObject daily) {
        LinearLayout panel = panel("7-day forecast");
        JSONArray days = daily.optJSONArray("time");
        if (days == null) return panel;
        int temperatureWidth = dp(preferences.getBoolean("fahrenheit", false) ? 52 : 41);
        LinearLayout columns = row();
        columns.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1));
        columns.addView(numericText("Rain", 11, muted), new LinearLayout.LayoutParams(dp(50), -2));
        columns.addView(numericText("Low", 11, muted), new LinearLayout.LayoutParams(temperatureWidth, -2));
        columns.addView(numericText("High", 11, muted), new LinearLayout.LayoutParams(temperatureWidth, -2));
        add(panel, columns, 6);
        SimpleDateFormat localDate = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        localDate.setTimeZone(TimeZone.getTimeZone(weather.optString("timezone", "UTC")));
        String today = localDate.format(new Date());
        for (int i = 0; i < days.length(); i++) {
            if (i > 0) divider(panel);
            LinearLayout item = row();
            item.setPadding(0, dp(7), 0, dp(7));
            String date = days.optString(i);
            String label = date.equals(today) ? "Today" : weekday(date, "EEE");
            item.addView(text(label, 14, ink, true), new LinearLayout.LayoutParams(0, -2, 1));
            WeatherGlyph glyph = new WeatherGlyph(this, code(daily, i), true, muted, accent);
            item.addView(glyph, new LinearLayout.LayoutParams(dp(25), dp(25)));
            item.addView(numericText(unit(number(daily, "precipitation_probability_max", i), "%"),
                    12, accent), new LinearLayout.LayoutParams(dp(50), -2));
            item.addView(numericText(degrees(number(daily, "temperature_2m_min", i)),
                    14, muted), new LinearLayout.LayoutParams(temperatureWidth, -2));
            item.addView(numericText(degrees(number(daily, "temperature_2m_max", i)),
                    14, ink), new LinearLayout.LayoutParams(temperatureWidth, -2));
            item.setContentDescription(label + ", " + Conditions.label(code(daily, i))
                    + ", rain chance " + unit(number(daily, "precipitation_probability_max", i), "%")
                    + ", low " + degrees(number(daily, "temperature_2m_min", i))
                    + ", high " + degrees(number(daily, "temperature_2m_max", i)));
            add(panel, item, i == 0 ? 5 : 0);
        }
        return panel;
    }

    private LinearLayout detailCard(JSONObject current, JSONObject hourly, JSONObject daily, int hour) {
        LinearLayout panel = panel("Weather details");
        metrics(panel, "Humidity", unit(current.optDouble("relative_humidity_2m"), "%"),
                "Cloud cover", unit(current.optDouble("cloud_cover"), "%"));
        metrics(panel, "Wind", unit(current.optDouble("wind_speed_10m"), " km/h")
                        + direction(current.optDouble("wind_direction_10m")),
                "Gusts", unit(current.optDouble("wind_gusts_10m"), " km/h"));
        metrics(panel, "Rain now", decimal(current.optDouble("precipitation"), " mm"),
                "Visibility", decimal(number(hourly, "visibility", hour) / 1000, " km"));
        metrics(panel, "Surface pressure", unit(current.optDouble("surface_pressure"), " hPa"),
                "UV index", unit(number(hourly, "uv_index", hour), "")
                        + "  ·  Max " + unit(number(daily, "uv_index_max", 0), ""));
        metrics(panel, "Sunrise", time(value(daily, "sunrise", 0)),
                "Sunset", time(value(daily, "sunset", 0)));
        return panel;
    }

    private void renderAir() {
        if (airSlot == null || air == null) return;
        airSlot.removeAllViews();
        LinearLayout panel = panel("Air quality");
        double index = air.optDouble("us_aqi");
        if (Double.isFinite(index)) {
            add(panel, text(unit(index, "") + " US AQI  ·  " + Conditions.aqi(index), 15, ink, true), 8);
            if (Edition.ENHANCED) add(panel, Edition.airGauge(this, index, outline), 7, -1, dp(7));
        }
        metrics(panel, "PM₂.₅", decimal(air.optDouble("pm2_5"), " µg/m³"),
                "PM₁₀", decimal(air.optDouble("pm10"), " µg/m³"));
        if (Edition.ENHANCED) {
            String measured = air.optString("time");
            if (measured.length() >= 16) {
                add(panel, text("Model estimate · " + weekday(measured, "d MMM")
                        + ", " + time(measured) + " local", 12, muted, false), 8);
            }
        }
        FrameLayout.LayoutParams params = frame(-1, -2, Gravity.TOP);
        params.topMargin = dp(12);
        airSlot.addView(panel, params);
    }

    private void metrics(LinearLayout panel, String left, String leftValue, String right, String rightValue) {
        LinearLayout line = row();
        for (int i = 0; i < 2; i++) {
            LinearLayout cell = vertical();
            if (Edition.ENHANCED) {
                cell.setBackground(shape(background, 12));
                cell.setPadding(dp(10), dp(9), dp(8), dp(9));
            } else {
                cell.setPadding(0, dp(3), dp(6), dp(3));
            }
            cell.addView(text(i == 0 ? left : right, 12, muted, false));
            add(cell, text(i == 0 ? leftValue : rightValue, 16, ink, true), 2);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            if (Edition.ENHANCED && i == 1) params.setMarginStart(dp(8));
            line.addView(cell, params);
        }
        add(panel, line, 8);
    }

    private void showSearch() {
        LinearLayout dialogBody = vertical();
        dialogBody.setPadding(dp(20), dp(6), dp(20), dp(8));
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Village, town or neighborhood");
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        Button locate = action("Use my location");
        locate.setEnabled(!locating);
        add(dialogBody, locate, 0);
        add(dialogBody, input, 0);
        TextView message = text("Add a state to narrow your search. You can also enter latitude, longitude.",
                13, muted, false);
        add(dialogBody, message, 10);
        ScrollView scroll = new ScrollView(this);
        scroll.setVisibility(View.GONE);
        LinearLayout results = vertical();
        scroll.addView(results);
        int resultHeight = Math.min(264, Math.max(120,
                getResources().getConfiguration().screenHeightDp / 3));
        add(dialogBody, scroll, 4, -1, dp(resultHeight));
        add(dialogBody, placeAttribution(), 9);

        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Find a place")
                .setView(dialogBody).setNegativeButton("Cancel", null)
                .setPositiveButton("Search", null).create();
        locate.setOnClickListener(view -> {
            dialog.dismiss();
            useLocation();
        });
        dialog.setOnDismissListener(view -> searchId++);
        dialog.setOnShowListener(view -> {
            Runnable submit = () -> search(input, message, scroll, results, dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> submit.run());
            input.setOnEditorActionListener((text, action, event) -> {
                if (action != EditorInfo.IME_ACTION_SEARCH) return false;
                submit.run();
                return true;
            });
        });
        dialog.show();
    }

    private void search(EditText input, TextView message, ScrollView scroll, LinearLayout results,
                        AlertDialog dialog) {
        String query = input.getText().toString().trim();
        if (query.length() < 2) {
            input.setError("Enter at least two characters");
            return;
        }
        try {
            WeatherApi.City pinned = WeatherApi.City.coordinates(query);
            if (pinned != null) {
                dialog.dismiss();
                selectCity(pinned);
                return;
            }
        } catch (IllegalArgumentException error) {
            input.setError("Use a latitude from −90 to 90 and longitude from −180 to 180.");
            return;
        }
        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
        int request = ++searchId;
        message.setText("Searching…");
        scroll.setVisibility(View.GONE);
        results.removeAllViews();
        requests.execute(() -> {
            List<WeatherApi.City> matches = null;
            try { matches = WeatherApi.search(query); } catch (Exception ignored) {}
            List<WeatherApi.City> found = matches;
            runOnUiThread(() -> {
                if (request != searchId || !dialog.isShowing() || isDestroyed() || isFinishing()) return;
                if (found == null) {
                    message.setText("Place search is unavailable. Try your current location or coordinates.");
                } else {
                    message.setText(found.isEmpty()
                            ? "No matching places. Add a state, try another spelling, or enter coordinates."
                            : "Matching places");
                    showCities(results, found, dialog);
                    scroll.scrollTo(0, 0);
                    scroll.setVisibility(found.isEmpty() ? View.GONE : View.VISIBLE);
                }
            });
        });
    }

    private void showCities(LinearLayout results, List<WeatherApi.City> cities, AlertDialog dialog) {
        results.removeAllViews();
        for (WeatherApi.City result : cities) {
            Button choice = action(result.name + (result.area.isEmpty() ? "" : "\n" + result.area));
            choice.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            choice.setOnClickListener(view -> {
                dialog.dismiss();
                selectCity(result);
            });
            add(results, choice, 5);
        }
    }

    private LinearLayout panel(String label) {
        LinearLayout panel = vertical();
        panel.setPadding(dp(15), dp(13), dp(15), dp(12));
        panel.setBackground(shape(card, 18));
        TextView title = text(label, 16, ink, true);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        panel.addView(title);
        return panel;
    }

    private Button action(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(accent);
        button.setTextSize(13);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinHeight(dp(46));
        button.setPadding(dp(11), dp(5), dp(11), dp(5));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x2062ab87), shape(card, 12), null));
        return button;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1), outline);
        return shape;
    }

    private void divider(LinearLayout panel) {
        View divider = new View(this);
        divider.setBackgroundColor(outline);
        add(panel, divider, 0, -1, dp(1));
    }

    private LinearLayout vertical() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private LinearLayout row() {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        return line;
    }

    private FrameLayout.LayoutParams frame(int width, int height, int gravity) {
        return new FrameLayout.LayoutParams(width, height, gravity);
    }

    private void add(LinearLayout parent, View view, int top) { add(parent, view, top, -1, -2); }

    private void add(LinearLayout parent, View view, int top, int width, int height) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.topMargin = dp(top);
        parent.addView(view, params);
    }

    private TextView text(String label, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(size);
        text.setTextColor(color);
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return text;
    }

    private TextView numericText(String label, int size, int color) {
        TextView text = text(label, size, color, true);
        text.setGravity(Gravity.END);
        return text;
    }

    private int dp(int amount) { return Math.round(amount * getResources().getDisplayMetrics().density); }

    private static int firstHour(JSONObject hourly, String now) {
        JSONArray times = hourly.optJSONArray("time");
        if (times == null || now.length() < 13) return 0;
        String hour = now.substring(0, 13);
        for (int i = 0; i < times.length(); i++) {
            if (times.optString(i).compareTo(hour) >= 0) return i;
        }
        return 0;
    }

    private static String value(JSONObject section, String field, int index) {
        JSONArray values = section.optJSONArray(field);
        return values == null ? "" : values.optString(index, "");
    }

    private static double number(JSONObject section, String field, int index) {
        JSONArray values = section.optJSONArray(field);
        return values == null ? Double.NaN : values.optDouble(index);
    }

    private static int code(JSONObject section, int index) {
        JSONArray values = section.optJSONArray("weather_code");
        return values == null ? -1 : values.optInt(index, -1);
    }

    private String degrees(double temperature) { return ForecastStore.temperature(preferences, temperature); }

    private static String unit(double amount, String suffix) {
        return Double.isFinite(amount) ? Math.round(amount) + suffix : "—";
    }

    private static String decimal(double amount, String suffix) {
        return Double.isFinite(amount) ? String.format(Locale.ROOT, "%.1f%s", amount, suffix) : "—";
    }

    private static String time(String value) { return value.length() >= 16 ? value.substring(11, 16) : "—"; }

    private boolean isSavedWeather() {
        return System.currentTimeMillis() - fetchedAt >= ForecastStore.FRESH_MS;
    }

    private static String weekday(String value, String format) {
        try {
            Date day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(value);
            return new SimpleDateFormat(format, Locale.ENGLISH).format(day);
        } catch (ParseException error) {
            return value;
        }
    }

    static String formattedDay(String value) { return weekday(value, "EEE"); }

    private static String direction(double degrees) {
        if (!Double.isFinite(degrees)) return "";
        String[] directions = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return " " + directions[(int) Math.round(degrees / 45) % 8];
    }

    @Override protected void onDestroy() {
        if (deviceLocation != null) deviceLocation.cancel();
        requests.shutdownNow();
        super.onDestroy();
    }
}
