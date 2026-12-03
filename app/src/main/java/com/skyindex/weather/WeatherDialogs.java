package com.skyindex.weather;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.skyindex.weather.data.WeatherRepository;
import com.skyindex.weather.data.WeatherRepository.PlaceSummary;
import com.skyindex.weather.model.AstronomyCalculator;
import com.skyindex.weather.model.AstronomyCalculator.SolarDetails;
import com.skyindex.weather.model.WeatherFormatter;
import com.skyindex.weather.model.WeatherModels;
import com.skyindex.weather.model.WeatherModels.Advisory;
import com.skyindex.weather.model.WeatherModels.AirQuality;
import com.skyindex.weather.model.WeatherModels.CurrentWeather;
import com.skyindex.weather.model.WeatherModels.MoonInfo;
import com.skyindex.weather.model.WeatherModels.PlaceLocation;
import com.skyindex.weather.model.WeatherModels.PressUnit;
import com.skyindex.weather.model.WeatherModels.WeatherBundle;
import com.skyindex.weather.model.WeatherModels.WeatherModel;
import com.skyindex.weather.model.WeatherModels.WindUnit;
import com.skyindex.weather.ui.MonetTheme;
import com.skyindex.weather.ui.MonetTheme.ThemeMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Encapsulates all AlertDialogs for settings, theme/model/unit pickers,
 * place search & management, advisories, astronomy, and about/cache.
 */
public final class WeatherDialogs {

    public interface Host {
        MonetTheme getMonetTheme();
        WeatherRepository getRepository();
        WeatherBundle getCurrentBundle();
        PlaceLocation getActivePlace();
        boolean isUseFahrenheit();
        boolean isUse12Hour();
        WindUnit getWindUnit();
        com.skyindex.weather.model.WeatherModels.PrecipUnit getPrecipUnit();
        com.skyindex.weather.model.WeatherModels.VisUnit getVisUnit();
        PressUnit getPressUnit();
        ThemeMode getThemeMode();
        WeatherModel getWeatherModel();
        boolean isAlertsEnabled();

        void onRequestCurrentLocation();
        void onThemeModeSelected(ThemeMode mode);
        void onWeatherModelSelected(WeatherModel model);
        void onToggleTempUnit();
        void onWindUnitSelected(WindUnit unit);
        void onTogglePrecipUnit();
        void onToggleVisUnit();
        void onPressUnitSelected(PressUnit unit);
        void onToggleTimeFormat();
        void onApplyUnitPreset(boolean imperial);
        void onToggleAlerts();
        void onShareWeather();
        void onSwitchToPlace(PlaceLocation place);
        void onPlacesRemoved();
        void onSearchPlaces(String query);
        void onPinCoordinates(double lat, double lon);
        void onCacheCleared();
    }

    private final Activity activity;
    private final Host host;

    public WeatherDialogs(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
    }

    private AlertDialog.Builder newDialogBuilder() {
        MonetTheme theme = host.getMonetTheme();
        int resId = (theme != null && theme.isLight)
                ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Dialog_Alert;
        return new AlertDialog.Builder(activity, resId);
    }

    public void showOptionsDialog() {
        List<String> labels = new ArrayList<>();
        labels.add("Use current location");
        labels.add("Theme: " + host.getThemeMode().label);
        labels.add("Forecast model: " + host.getWeatherModel().displayName);
        labels.add("Units & time format");
        labels.add("Weather & AQI alerts: " + (host.isAlertsEnabled() ? "On" : "Off"));
        if (host.getCurrentBundle() != null) {
            labels.add("Share weather summary");
        }
        List<PlaceLocation> recents = host.getRepository().getRecentPlaces();
        if (!recents.isEmpty()) {
            labels.add("Manage saved places (" + recents.size() + ")");
        }
        labels.add("About & cache");

        CharSequence[] items = labels.toArray(new CharSequence[0]);
        newDialogBuilder()
                .setTitle("Sky Index")
                .setItems(items, (dialog, which) -> {
                    String choice = labels.get(which);
                    if (choice.startsWith("Use current")) {
                        host.onRequestCurrentLocation();
                    } else if (choice.startsWith("Theme:")) {
                        showThemePicker();
                    } else if (choice.startsWith("Forecast model:")) {
                        showModelPicker();
                    } else if (choice.startsWith("Units & time")) {
                        showUnitsDialog();
                    } else if (choice.startsWith("Weather & AQI alerts")) {
                        host.onToggleAlerts();
                    } else if (choice.startsWith("Share weather")) {
                        host.onShareWeather();
                    } else if (choice.startsWith("Manage saved")) {
                        showManagePlacesDialog();
                    } else if (choice.startsWith("About")) {
                        showAboutCacheDialog();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    public void showThemePicker() {
        final ThemeMode[] modes = ThemeMode.values();
        CharSequence[] labels = new CharSequence[modes.length];
        int checked = 0;
        ThemeMode current = host.getThemeMode();
        for (int i = 0; i < modes.length; i++) {
            labels[i] = modes[i].label;
            if (modes[i] == current) checked = i;
        }
        newDialogBuilder()
                .setTitle("App theme")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    host.onThemeModeSelected(modes[which]);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public void showModelPicker() {
        final WeatherModel[] models = WeatherModel.values();
        CharSequence[] labels = new CharSequence[models.length];
        int checked = 0;
        WeatherModel current = host.getWeatherModel();
        for (int i = 0; i < models.length; i++) {
            labels[i] = models[i].displayName;
            if (models[i] == current) checked = i;
        }
        newDialogBuilder()
                .setTitle("Weather forecast model")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    host.onWeatherModelSelected(models[which]);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public void showUnitsDialog() {
        String[] items = new String[]{
                "Temperature: " + (host.isUseFahrenheit() ? "Fahrenheit (°F)" : "Celsius (°C)"),
                "Wind speed: " + host.getWindUnit().label,
                "Precipitation: " + host.getPrecipUnit().label,
                "Visibility: " + host.getVisUnit().label,
                "Pressure: " + host.getPressUnit().label,
                "Time format: " + (host.isUse12Hour() ? "12-hour (AM/PM)" : "24-hour"),
                "Preset: All Metric (°C, km/h, mm, km, hPa)",
                "Preset: All Imperial (°F, mph, in, mi, inHg)"
        };
        newDialogBuilder()
                .setTitle("Units & time format")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            host.onToggleTempUnit();
                            break;
                        case 1:
                            showWindUnitPicker();
                            break;
                        case 2:
                            host.onTogglePrecipUnit();
                            break;
                        case 3:
                            host.onToggleVisUnit();
                            break;
                        case 4:
                            showPressUnitPicker();
                            break;
                        case 5:
                            host.onToggleTimeFormat();
                            break;
                        case 6:
                            host.onApplyUnitPreset(false);
                            break;
                        case 7:
                            host.onApplyUnitPreset(true);
                            break;
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    public void showWindUnitPicker() {
        final WindUnit[] units = WindUnit.values();
        CharSequence[] labels = new CharSequence[units.length];
        int checked = 0;
        WindUnit current = host.getWindUnit();
        for (int i = 0; i < units.length; i++) {
            labels[i] = units[i].label;
            if (units[i] == current) checked = i;
        }
        newDialogBuilder()
                .setTitle("Wind speed unit")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    host.onWindUnitSelected(units[which]);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public void showPressUnitPicker() {
        final PressUnit[] units = PressUnit.values();
        CharSequence[] labels = new CharSequence[units.length];
        int checked = 0;
        PressUnit current = host.getPressUnit();
        for (int i = 0; i < units.length; i++) {
            labels[i] = units[i].label;
            if (units[i] == current) checked = i;
        }
        newDialogBuilder()
                .setTitle("Pressure unit")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    host.onPressUnitSelected(units[which]);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public void showAboutCacheDialog() {
        WeatherRepository repository = host.getRepository();
        int savedCount = repository.getRecentPlaces().size();
        String versionName = resolveVersionName(repository);
        StringBuilder sb = new StringBuilder();
        sb.append("Sky Index v").append(versionName).append("\n");
        sb.append("Zero-dependency open-source weather app.\n\n");
        sb.append("Theme: ").append(host.getThemeMode().label).append("\n");
        sb.append("Model: ").append(host.getWeatherModel().displayName).append("\n");
        sb.append("Saved places: ").append(savedCount).append("\n");
        WeatherBundle bundle = host.getCurrentBundle();
        if (bundle != null && bundle.fetchedAtMillis > 0L) {
            String fetched = WeatherFormatter.formatMetaTimestamp(bundle.fetchedAtMillis, host.isUse12Hour());
            if (!TextUtils.isEmpty(fetched)) {
                sb.append("Last fetch: ").append(fetched).append("\n");
            }
        }
        sb.append("\nData: Open-Meteo Forecast, CAMS Air Quality, GeoNames & OpenStreetMap (Photon).");

        newDialogBuilder()
                .setTitle("About & cache")
                .setMessage(sb.toString())
                .setNeutralButton("Clear cache", (d, w) -> {
                    repository.clearWeatherCache();
                    Toast.makeText(activity, "Weather cache cleared", Toast.LENGTH_SHORT).show();
                    host.onCacheCleared();
                })
                .setPositiveButton("OK", null)
                .show();
    }

    @SuppressWarnings("deprecation")
    private String resolveVersionName(WeatherRepository repository) {
        try {
            PackageInfo pi = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            if (pi != null && !TextUtils.isEmpty(pi.versionName)) {
                return pi.versionName;
            }
        } catch (Exception ignored) {
        }
        return repository.getAppVersionName();
    }

    public void showManagePlacesDialog() {
        WeatherRepository repository = host.getRepository();
        List<PlaceLocation> recents = repository.getRecentPlaces();
        if (recents.isEmpty()) {
            Toast.makeText(activity, "No saved places yet", Toast.LENGTH_SHORT).show();
            return;
        }
        PlaceLocation activePlace = host.getActivePlace();
        boolean useF = host.isUseFahrenheit();
        CharSequence[] labels = new CharSequence[recents.size()];
        for (int i = 0; i < recents.size(); i++) {
            PlaceLocation p = recents.get(i);
            String tag = (activePlace != null && WeatherRepository.isSamePlace(p, activePlace)) ? " (Active)" : "";
            PlaceSummary cached = repository.loadCachedSummaryForPlace(p);
            String wx = "";
            if (cached != null && !Double.isNaN(cached.temperatureC)) {
                wx = " · " + WeatherFormatter.formatTemp(cached.temperatureC, useF)
                        + " " + WeatherModels.weatherCodeLabel(cached.weatherCode);
            }
            String base = TextUtils.isEmpty(p.subtitle) ? p.name : (p.name + ", " + p.subtitle);
            labels[i] = base + wx + tag;
        }
        newDialogBuilder()
                .setTitle("Saved places (tap to switch)")
                .setItems(labels, (d, which) -> host.onSwitchToPlace(recents.get(which)))
                .setNeutralButton("Remove inactive", (d, w) -> {
                    for (PlaceLocation p : recents) {
                        if (activePlace == null || !WeatherRepository.isSamePlace(p, activePlace)) {
                            repository.removeRecentPlace(p);
                        }
                    }
                    Toast.makeText(activity, "Cleared inactive saved places", Toast.LENGTH_SHORT).show();
                    host.onPlacesRemoved();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    public void showPlaceDialog() {
        MonetTheme theme = host.getMonetTheme();
        WeatherRepository repository = host.getRepository();
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14), dp(20), dp(6));

        TextView hint = makeText(
                "Add a state to narrow your search. You can also enter latitude, longitude.",
                13f, theme.textSecondary, false
        );
        box.addView(hint);

        EditText input = new EditText(activity);
        input.setHint("Village, town or neighborhood");
        input.setTextColor(theme.textPrimary);
        input.setHintTextColor(theme.textSecondary);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(10);
        box.addView(input, ilp);

        ScrollView dialogScroll = new ScrollView(activity);
        dialogScroll.addView(box);

        AlertDialog dialog = newDialogBuilder()
                .setTitle("Find a place")
                .setView(dialogScroll)
                .setPositiveButton("Search", (d, w) -> dispatchPlaceQuery(input.getText().toString().trim()))
                .setNeutralButton("Use my location", (d, w) -> host.onRequestCurrentLocation())
                .setNegativeButton("Cancel", null)
                .create();

        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                dialog.dismiss();
                dispatchPlaceQuery(input.getText().toString().trim());
                return true;
            }
            return false;
        });

        List<PlaceLocation> recents = repository.getRecentPlaces();
        if (!recents.isEmpty()) {
            TextView recLabel = makeText("Saved places", 12f, theme.textSecondary, true);
            recLabel.setPadding(0, dp(14), 0, dp(6));
            box.addView(recLabel);
            boolean useF = host.isUseFahrenheit();
            for (PlaceLocation p : recents) {
                PlaceSummary cached = repository.loadCachedSummaryForPlace(p);
                String wx = (cached != null && !Double.isNaN(cached.temperatureC))
                        ? (" · " + WeatherFormatter.formatTemp(cached.temperatureC, useF))
                        : "";
                String label = (TextUtils.isEmpty(p.subtitle) ? p.name : (p.name + " · " + p.subtitle)) + wx;
                TextView row = makeText(label, 13.5f, theme.textPrimary, false);
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setMaxLines(1);
                row.setEllipsize(TextUtils.TruncateAt.END);
                row.setOnClickListener(v -> {
                    dialog.dismiss();
                    host.onSwitchToPlace(p);
                });
                box.addView(row);
            }
        }

        dialog.show();
    }

    private void dispatchPlaceQuery(String q) {
        if (q.length() < 2) {
            Toast.makeText(activity, "Enter at least two characters", Toast.LENGTH_SHORT).show();
            return;
        }
        if (q.contains(",")) {
            String[] parts = q.split(",");
            if (parts.length == 2) {
                try {
                    double lat = Double.parseDouble(parts[0].trim());
                    double lon = Double.parseDouble(parts[1].trim());
                    if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
                        Toast.makeText(activity, "Coordinates out of range", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    host.onPinCoordinates(lat, lon);
                    return;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        host.onSearchPlaces(q);
    }

    public void showPlaceMatchesDialog(List<PlaceLocation> matches) {
        CharSequence[] labels = new CharSequence[matches.size()];
        for (int i = 0; i < matches.size(); i++) {
            PlaceLocation p = matches.get(i);
            labels[i] = TextUtils.isEmpty(p.subtitle) ? p.name : (p.name + ", " + p.subtitle);
        }
        newDialogBuilder()
                .setTitle("Matching places")
                .setItems(labels, (dialog, which) -> host.onSwitchToPlace(matches.get(which)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    public void showAdvisoriesDialog(List<Advisory> advisories) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < advisories.size(); i++) {
            Advisory adv = advisories.get(i);
            if (i > 0) sb.append("\n\n");
            sb.append(adv.title).append("\n").append(adv.message);
        }
        newDialogBuilder()
                .setTitle("Weather advisories")
                .setMessage(sb.toString())
                .setPositiveButton("OK", null)
                .show();
    }

    public void showAstronomyDialog(MoonInfo moon, SolarDetails solar, CurrentWeather cw, AirQuality aq) {
        boolean use12h = host.isUse12Hour();
        StringBuilder sb = new StringBuilder();
        sb.append("LUNAR\n");
        sb.append("Phase: ").append(moon.phaseName)
                .append(" (").append(moon.illuminationPercent).append("% illuminated)\n");
        sb.append(String.format(Locale.US, "Lunar age: %.1f / 29.5 days\n", moon.lunarAgeDays));
        sb.append("Next Full Moon: ").append(moon.daysToFullMoon == 0 ? "Today" : ("in " + moon.daysToFullMoon + "d"))
                .append("  ·  New Moon: ").append(moon.daysToNewMoon == 0 ? "Today" : ("in " + moon.daysToNewMoon + "d")).append("\n\n");

        sb.append("SOLAR & TWILIGHT\n");
        sb.append("Civil dawn: ").append(solar.civilDawn).append("\n");
        if (!TextUtils.isEmpty(cw.sunriseIso)) {
            sb.append("Sunrise: ").append(WeatherFormatter.formatClock(cw.sunriseIso, use12h))
                    .append(" (golden hr until ").append(solar.morningGoldenEnd).append(")\n");
        }
        sb.append("Solar noon: ").append(solar.solarNoon);
        if (!Double.isNaN(solar.maxElevationDeg)) {
            sb.append(String.format(Locale.US, " (max %.0f° elevation)", solar.maxElevationDeg));
        }
        sb.append("\n");
        if (!TextUtils.isEmpty(cw.sunsetIso)) {
            sb.append("Sunset: ").append(WeatherFormatter.formatClock(cw.sunsetIso, use12h))
                    .append(" (golden hr from ").append(solar.eveningGoldenStart).append(")\n");
        }
        sb.append("Civil dusk: ").append(solar.civilDusk).append("\n");
        if (solar.daylightMinutes > 0) {
            sb.append("Daylight: ").append(AstronomyCalculator.formatDuration(solar.daylightMinutes));
            if (solar.hasDaylightDelta && solar.daylightDeltaMinutes != 0) {
                sb.append(" (").append(solar.daylightDeltaMinutes > 0 ? "+" : "")
                        .append(solar.daylightDeltaMinutes).append("m vs yesterday)");
            }
            sb.append("\n");
        }
        if (!Double.isNaN(cw.sunshineDurationSec) && cw.sunshineDurationSec >= 0) {
            sb.append(String.format(Locale.US, "Bright sunshine today: %.1f hours\n", cw.sunshineDurationSec / 3600.0));
        }
        sb.append("\nSKY & STARGAZING\n");
        sb.append(AstronomyCalculator.computeStargazingQuality(
                cw.cloudCoverPercent, cw.visibilityMeters, cw.precipitationMm, moon.illuminationPercent));

        newDialogBuilder()
                .setTitle("Sun & Moon Astronomy")
                .setMessage(sb.toString().trim())
                .setPositiveButton("OK", null)
                .show();
    }

    private TextView makeText(String text, float sp, int color, boolean bold) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private int dp(int v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }
}
