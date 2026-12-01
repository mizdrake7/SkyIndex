package com.skyindex.weather;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.skyindex.weather.data.WeatherRepository;
import com.skyindex.weather.model.WeatherModels;
import com.skyindex.weather.model.WeatherModels.AirQuality;
import com.skyindex.weather.model.WeatherModels.CurrentWeather;
import com.skyindex.weather.model.WeatherModels.DailyForecast;
import com.skyindex.weather.model.WeatherModels.HourlyPoint;
import com.skyindex.weather.model.WeatherModels.PlaceLocation;
import com.skyindex.weather.model.WeatherModels.WeatherBundle;
import com.skyindex.weather.model.WeatherModels.WeatherScene;
import com.skyindex.weather.ui.AnimatedWeatherEmblemView;
import com.skyindex.weather.ui.AnimatedWeatherHeroView;
import com.skyindex.weather.ui.LevelBarView;
import com.skyindex.weather.ui.MonetTheme;
import com.skyindex.weather.ui.SunArcView;
import com.skyindex.weather.ui.TempRangeBarView;
import com.skyindex.weather.ui.WeatherIconView;
import com.skyindex.weather.ui.WindCompassView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int REQ_LOCATION = 1001;

    private static final WeatherScene[] PREVIEW_SCENES = new WeatherScene[]{
            WeatherScene.BRIGHT_SUNLIGHT,
            WeatherScene.HEAT_WAVE,
            WeatherScene.RAIN,
            WeatherScene.SNOW,
            WeatherScene.FOG,
            WeatherScene.HAZE
    };

    private ExecutorService executor;
    private Handler mainHandler;
    private WeatherRepository repository;
    private MonetTheme theme;

    private LinearLayout outerLayout;
    private ScrollView scrollView;
    private LinearLayout rootContent;
    private TextView statusBanner;
    private Button placeButton;
    private Button unitButton;
    private Button refreshButton;

    private AnimatedWeatherHeroView heroAnimView;
    private AnimatedWeatherEmblemView heroEmblemView;
    private WeatherBundle currentBundle;
    private PlaceLocation activePlace;
    private boolean useFahrenheit = false;
    private int previewSceneIndex = -1;
    private int expandedForecastDay = -1;

    private CancellationSignal locationCancelSignal;
    private LocationListener legacyLocationListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        executor = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());
        repository = new WeatherRepository(this);
        theme = MonetTheme.resolve(this);
        useFahrenheit = repository.isUseFahrenheit();

        buildShellUi();

        WeatherBundle cached = repository.loadCachedWeather();
        if (cached != null) {
            currentBundle = cached;
            activePlace = cached.location;
            renderWeather(cached);
            fetchWeatherAsync(activePlace, true);
        } else {
            PlaceLocation saved = repository.loadSavedPlace();
            if (saved != null) {
                activePlace = saved;
                fetchWeatherAsync(saved, false);
            } else {
                renderEmptyWelcome();
                requestLocationOrPrompt();
            }
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        theme = MonetTheme.resolve(this);
        if (outerLayout != null) {
            outerLayout.setBackgroundColor(theme.windowBg);
        }
        if (currentBundle != null) {
            renderWeather(currentBundle);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        theme = MonetTheme.resolve(this);
        if (heroAnimView != null) heroAnimView.resumeAnimation();
        if (heroEmblemView != null) heroEmblemView.resumeAnimation();
    }

    @Override
    protected void onPause() {
        if (heroAnimView != null) heroAnimView.pauseAnimation();
        if (heroEmblemView != null) heroEmblemView.pauseAnimation();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        cancelPendingLocation();
        if (heroAnimView != null) heroAnimView.pauseAnimation();
        if (heroEmblemView != null) heroEmblemView.pauseAnimation();
        if (executor != null) executor.shutdownNow();
        super.onDestroy();
    }

    private void buildShellUi() {
        outerLayout = new LinearLayout(this);
        outerLayout.setOrientation(LinearLayout.VERTICAL);
        outerLayout.setBackgroundColor(theme.windowBg);

        outerLayout.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            v.setPadding(0, top, 0, bottom);
            return insets;
        });

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(16), dp(10), dp(16), dp(8));

        placeButton = makePillButton("Choose a place", theme.pillBg);
        placeButton.setOnClickListener(v -> showPlaceDialog());
        LinearLayout.LayoutParams placeLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        placeLp.setMarginEnd(dp(8));
        topBar.addView(placeButton, placeLp);

        unitButton = makePillButton(useFahrenheit ? "°F" : "°C", theme.pillBg);
        unitButton.setOnClickListener(v -> toggleUnits());
        LinearLayout.LayoutParams unitLp = new LinearLayout.LayoutParams(dp(48), dp(40));
        unitLp.setMarginEnd(dp(8));
        topBar.addView(unitButton, unitLp);

        refreshButton = makePillButton("Refresh", theme.accentBg);
        refreshButton.setContentDescription("Refresh weather");
        refreshButton.setOnClickListener(v -> {
            previewSceneIndex = -1;
            if (activePlace != null) {
                fetchWeatherAsync(activePlace, false);
            } else {
                requestLocationOrPrompt();
            }
        });
        topBar.addView(refreshButton, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));

        outerLayout.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        statusBanner = new TextView(this);
        statusBanner.setTextColor(theme.accentText);
        statusBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        statusBanner.setPadding(dp(18), dp(2), dp(18), dp(6));
        statusBanner.setVisibility(View.GONE);
        outerLayout.addView(statusBanner, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setVerticalScrollBarEnabled(false);

        rootContent = new LinearLayout(this);
        rootContent.setOrientation(LinearLayout.VERTICAL);
        rootContent.setPadding(dp(16), dp(4), dp(16), dp(28));
        scrollView.addView(rootContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        outerLayout.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(outerLayout);
    }

    private void toggleUnits() {
        useFahrenheit = !useFahrenheit;
        repository.setUseFahrenheit(useFahrenheit);
        unitButton.setText(useFahrenheit ? "°F" : "°C");
        if (currentBundle != null) {
            renderWeather(currentBundle);
        }
    }

    private void showStatus(String message) {
        if (TextUtils.isEmpty(message)) {
            statusBanner.setVisibility(View.GONE);
        } else {
            statusBanner.setText(message);
            statusBanner.setVisibility(View.VISIBLE);
        }
    }

    private void renderEmptyWelcome() {
        rootContent.removeAllViews();
        LinearLayout card = makeCard(theme.cardBg);
        TextView title = makeText("Sky Index", 24, theme.textPrimary, true);
        TextView body = makeText(
                "Find weather for your current location, a town, a village or a neighborhood.",
                14.5f, theme.textSecondary, false
        );
        body.setPadding(0, dp(8), 0, dp(16));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        Button locBtn = makePillButton("Use my location", theme.accentBg);
        locBtn.setOnClickListener(v -> requestLocationOrPrompt());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(42), 1f);
        lp1.setMarginEnd(dp(8));
        actions.addView(locBtn, lp1);

        Button searchBtn = makePillButton("Search for a place", theme.pillBg);
        searchBtn.setOnClickListener(v -> showPlaceDialog());
        actions.addView(searchBtn, new LinearLayout.LayoutParams(0, dp(42), 1f));

        card.addView(title);
        card.addView(body);
        card.addView(actions);
        rootContent.addView(card);
    }

    /**
     * Layout Order:
     *  0. Saved Places Quick-Switcher Chips (if >1 saved)
     *  1. Animated Top Hero Card (with live animated weather emblem + scene badge)
     *  2. Smart Weather Insight Pill (One UI / OxygenOS style)
     *  3. Weather Details ON TOP (Humidity, Wind Compass, UV Gauge, Visibility, Pressure, Cloud, Rain, Sun Arc)
     *  4. Air Quality Card (US AQI spectrum bar + PM2.5 / PM10)
     *  5. Next 24 Hours Horizontal Strip
     *  6. 7-Day Forecast BELOW (tap any day to expand full details)
     */
    private void renderWeather(WeatherBundle bundle) {
        if (bundle == null || bundle.location == null) return;
        if (heroAnimView != null) heroAnimView.pauseAnimation();
        if (heroEmblemView != null) heroEmblemView.pauseAnimation();
        rootContent.removeAllViews();

        CurrentWeather cw = bundle.current;
        AirQuality aq = bundle.airQuality;
        placeButton.setText(bundle.location.name);

        // 0. Saved places quick switcher
        List<PlaceLocation> recents = repository.getRecentPlaces();
        if (recents.size() > 1) {
            HorizontalScrollView chipsScroll = new HorizontalScrollView(this);
            chipsScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout chipsRow = new LinearLayout(this);
            chipsRow.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < recents.size(); i++) {
                PlaceLocation p = recents.get(i);
                boolean selected = Math.abs(p.latitude - bundle.location.latitude) < 0.01
                        && Math.abs(p.longitude - bundle.location.longitude) < 0.01;
                TextView chip = makeChip(
                        p.name,
                        selected ? theme.accentBg : theme.cardBg,
                        selected ? 0xFFFFFFFF : theme.textSecondary
                );
                chip.setPadding(dp(12), dp(6), dp(12), dp(6));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i < recents.size() - 1) clp.setMarginEnd(dp(8));
                chip.setOnClickListener(v -> {
                    if (!selected) {
                        previewSceneIndex = -1;
                        expandedForecastDay = -1;
                        fetchWeatherAsync(p, false);
                    }
                });
                chip.setOnLongClickListener(v -> {
                    if (!selected) {
                        repository.removeRecentPlace(p);
                        renderWeather(bundle);
                        Toast.makeText(this, "Removed " + p.name, Toast.LENGTH_SHORT).show();
                    }
                    return true;
                });
                chipsRow.addView(chip, clp);
            }
            chipsScroll.addView(chipsRow);
            LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            csLp.bottomMargin = dp(10);
            rootContent.addView(chipsScroll, csLp);
        }

        WeatherScene liveScene = WeatherScene.resolve(
                cw.weatherCode, cw.isDay, cw.temperatureC, cw.apparentTempC,
                cw.visibilityMeters, aq.usAqi, aq.pm25
        );
        WeatherScene activeScene = (previewSceneIndex >= 0 && previewSceneIndex < PREVIEW_SCENES.length)
                ? PREVIEW_SCENES[previewSceneIndex]
                : liveScene;
        boolean heavy = cw.weatherCode == 65 || cw.weatherCode == 82 || cw.weatherCode >= 95;

        // 1. ANIMATED TOP HERO CARD
        FrameLayout heroFrame = new FrameLayout(this);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroLp.bottomMargin = dp(12);
        heroFrame.setLayoutParams(heroLp);

        heroAnimView = new AnimatedWeatherHeroView(this);
        heroAnimView.setCornerRadiusDp(26f);
        heroAnimView.setWeatherScene(activeScene, cw.isDay, heavy);
        heroFrame.addView(heroAnimView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout heroOverlay = new LinearLayout(this);
        heroOverlay.setOrientation(LinearLayout.VERTICAL);
        heroOverlay.setPadding(dp(20), dp(18), dp(20), dp(18));

        LinearLayout heroTopRow = new LinearLayout(this);
        heroTopRow.setOrientation(LinearLayout.HORIZONTAL);
        heroTopRow.setGravity(Gravity.CENTER_VERTICAL);

        String subLine = !TextUtils.isEmpty(bundle.location.subtitle)
                ? bundle.location.subtitle
                : String.format(Locale.US, "%.4f, %.4f", bundle.location.latitude, bundle.location.longitude);
        TextView locSubTv = makeText(subLine, 13f, 0xE6F1F6FC, false);
        locSubTv.setMaxLines(1);
        locSubTv.setEllipsize(TextUtils.TruncateAt.END);
        heroTopRow.addView(locSubTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String badgeText = (previewSceneIndex >= 0 ? "Preview: " : "") + activeScene.displayLabel;
        TextView sceneBadge = makeChip(badgeText, 0x48000000, 0xFFFFFFFF);
        sceneBadge.setOnClickListener(v -> {
            previewSceneIndex = (previewSceneIndex + 1) % (PREVIEW_SCENES.length + 1);
            if (previewSceneIndex == PREVIEW_SCENES.length) previewSceneIndex = -1;
            renderWeather(bundle);
            String note = previewSceneIndex >= 0
                    ? "Previewing " + PREVIEW_SCENES[previewSceneIndex].displayLabel + " animation (tap badge to cycle)"
                    : "Showing live weather animation";
            showStatus(note);
        });
        heroTopRow.addView(sceneBadge);
        heroOverlay.addView(heroTopRow);

        // Temperature + Animated Weather Emblem side-by-side
        LinearLayout tempRow = new LinearLayout(this);
        tempRow.setOrientation(LinearLayout.HORIZONTAL);
        tempRow.setGravity(Gravity.CENTER_VERTICAL);
        tempRow.setPadding(0, dp(6), 0, dp(2));

        TextView tempTv = makeText(formatTemp(cw.temperatureC), 62f, 0xFFFFFFFF, true);
        tempTv.setShadowLayer(8f, 0f, 2f, 0x55000000);
        tempRow.addView(tempTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        heroEmblemView = new AnimatedWeatherEmblemView(this);
        heroEmblemView.setScene(activeScene, cw.isDay);
        tempRow.addView(heroEmblemView, new LinearLayout.LayoutParams(dp(64), dp(64)));
        heroOverlay.addView(tempRow);

        String condLabel = WeatherModels.weatherCodeLabel(cw.weatherCode);
        if (liveScene == WeatherScene.HEAT_WAVE) {
            condLabel += " · Heat wave";
        } else if (liveScene == WeatherScene.HAZE && !condLabel.toLowerCase(Locale.US).contains("fog")) {
            condLabel += " · Haze";
        }
        TextView condTv = makeText(condLabel, 19f, 0xFFFFFFFF, true);
        condTv.setShadowLayer(4f, 0f, 1f, 0x44000000);
        heroOverlay.addView(condTv);

        String metaLine = "Feels like " + formatTemp(cw.apparentTempC)
                + "   H " + formatTemp(cw.todayMaxC)
                + "   L " + formatTemp(cw.todayMinC);
        TextView metaTv = makeText(metaLine, 14f, 0xF0EAF2FA, false);
        metaTv.setPadding(0, dp(6), 0, dp(8));
        heroOverlay.addView(metaTv);

        TextView timeTv = makeText(formatUpdatedLabel(bundle), 12f, 0xCCE2ECF7, false);
        heroOverlay.addView(timeTv);

        heroFrame.addView(heroOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rootContent.addView(heroFrame);
        heroAnimView.resumeAnimation();
        heroEmblemView.resumeAnimation();

        // 2. SMART WEATHER INSIGHT BAR
        String insight = WeatherModels.buildSmartInsight(bundle, useFahrenheit);
        if (!TextUtils.isEmpty(insight)) {
            LinearLayout insightCard = makeCard(theme.insightBg);
            insightCard.setPadding(dp(14), dp(11), dp(14), dp(11));
            TextView insightTv = makeText(insight, 13f, theme.accentText, true);
            insightCard.addView(insightTv);
            rootContent.addView(insightCard);
        }

        // 3. WEATHER DETAILS ON TOP (Current Date Data First!)
        addSectionHeader("Weather details");
        LinearLayout detailsCard = makeCard(theme.cardBg);

        String windVal = Double.isNaN(cw.windSpeedKmh)
                ? "—"
                : String.format(Locale.US, "%.0f km/h %s", cw.windSpeedKmh, WeatherModels.compassDirection(cw.windDirectionDeg)).trim();
        String windSub = Double.isNaN(cw.windGustsKmh)
                ? ""
                : String.format(Locale.US, "Gusts %.0f km/h", cw.windGustsKmh);

        String humVal = cw.humidityPercent >= 0 ? cw.humidityPercent + "%" : "—";
        String uvVal = Double.isNaN(cw.uvIndex) ? "—" : String.format(Locale.US, "%.1f %s", cw.uvIndex, WeatherModels.uvCategory(cw.uvIndex)).trim();
        String uvSub = Double.isNaN(cw.uvIndexMax) ? "" : String.format(Locale.US, "Max %.0f today", cw.uvIndexMax);

        String visVal = Double.isNaN(cw.visibilityMeters) ? "—" : String.format(Locale.US, "%.1f km", cw.visibilityMeters / 1000.0);
        String pressVal = Double.isNaN(cw.surfacePressureHpa) ? "—" : String.format(Locale.US, "%.0f hPa", cw.surfacePressureHpa);
        String cloudVal = cw.cloudCoverPercent >= 0 ? cw.cloudCoverPercent + "%" : "—";
        String rainVal = Double.isNaN(cw.precipitationMm) ? "—" : String.format(Locale.US, "%.1f mm", cw.precipitationMm);

        // Row 1: Humidity + Wind (with Compass Dial)
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, dp(4), 0, dp(6));
        row1.addView(makeMetricTile("Humidity", humVal, "Feels like " + formatTemp(cw.apparentTempC), null),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        row1.addView(makeSpacer(dp(10)));

        LinearLayout windTile = makeMetricTile("Wind", windVal, windSub,
                new WindCompassView(this, cw.windDirectionDeg));
        row1.addView(windTile, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        detailsCard.addView(row1);

        // Row 2: UV Index (with spectrum gauge) + Visibility
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, dp(4), 0, dp(6));
        float uvFrac = Double.isNaN(cw.uvIndex) ? 0f : (float) Math.min(1.0, cw.uvIndex / 11.0);
        LevelBarView uvBar = new LevelBarView(this, uvFrac, new int[]{0xFF34D399, 0xFFFACC15, 0xFFFB923C, 0xFFEF4444, 0xFFC084FC});
        LinearLayout uvTile = makeMetricTile("UV index", uvVal, uvSub, null);
        uvTile.addView(uvBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(14)));
        row2.addView(uvTile, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        row2.addView(makeSpacer(dp(10)));
        row2.addView(makeMetricTile("Visibility", visVal, liveScene == WeatherScene.HAZE ? "Hazy conditions" : "", null),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        detailsCard.addView(row2);

        // Row 3: Pressure + Cloud Cover
        addMetricRow(detailsCard, "Surface pressure", pressVal, "", "Cloud cover", cloudVal, "");

        // Row 4: Rain now + Daylight
        String sunVal = formatClock(cw.sunriseIso) + " / " + formatClock(cw.sunsetIso);
        addMetricRow(detailsCard, "Rain now", rainVal, "", "Sunrise / Sunset", sunVal, "");

        // Daylight Sun Arc
        float sunProgress = computeSunProgress(cw.localTimeIso, cw.sunriseIso, cw.sunsetIso);
        if (sunProgress >= 0f) {
            LinearLayout arcBox = new LinearLayout(this);
            arcBox.setOrientation(LinearLayout.VERTICAL);
            arcBox.setPadding(dp(12), dp(10), dp(12), dp(10));
            arcBox.setBackground(makeRoundedBg(theme.tileBg, 16));
            LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            abLp.topMargin = dp(6);
            arcBox.addView(makeText("Daylight path", 12f, theme.textSecondary, false));
            SunArcView sunArc = new SunArcView(this, sunProgress, cw.isDay);
            arcBox.addView(sunArc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));

            LinearLayout sunLabels = new LinearLayout(this);
            sunLabels.setOrientation(LinearLayout.HORIZONTAL);
            TextView srTv = makeText("Sunrise " + formatClock(cw.sunriseIso), 11.5f, theme.textSecondary, false);
            TextView ssTv = makeText("Sunset " + formatClock(cw.sunsetIso), 11.5f, theme.textSecondary, false);
            ssTv.setGravity(Gravity.END);
            sunLabels.addView(srTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            sunLabels.addView(ssTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            arcBox.addView(sunLabels);

            detailsCard.addView(arcBox, abLp);
        }

        rootContent.addView(detailsCard);

        // 4. AIR QUALITY CARD
        if (aq.hasData()) {
            addSectionHeader("Air quality");
            LinearLayout aqCard = makeCard(theme.cardBg);

            String aqiTitle = aq.usAqi >= 0
                    ? aq.usAqi + " US AQI  ·  " + WeatherModels.aqiCategory(aq.usAqi)
                    : "Air quality";
            aqCard.addView(makeText(aqiTitle, 16f, WeatherModels.aqiColor(aq.usAqi), true));

            if (aq.usAqi >= 0) {
                float aqiFrac = Math.min(1f, aq.usAqi / 300f);
                LevelBarView aqiBar = new LevelBarView(this, aqiFrac, new int[]{
                        0xFF34D399, 0xFFFBBF24, 0xFFFB923C, 0xFFF87171, 0xFFC084FC, 0xFFEF4444
                });
                LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(16));
                barLp.topMargin = dp(8);
                barLp.bottomMargin = dp(6);
                aqCard.addView(aqiBar, barLp);
            }

            String pmLine = "PM₂.₅ " + (Double.isNaN(aq.pm25) ? "—" : String.format(Locale.US, "%.1f µg/m³", aq.pm25))
                    + "   ·   PM₁₀ " + (Double.isNaN(aq.pm10) ? "—" : String.format(Locale.US, "%.1f µg/m³", aq.pm10));
            TextView pmTv = makeText(pmLine, 13.5f, theme.textSecondary, false);
            aqCard.addView(pmTv);
            rootContent.addView(aqCard);
        }

        // 5. NEXT 24 HOURS STRIP
        if (!bundle.hourly.isEmpty()) {
            addSectionHeader("Next 24 hours");
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout strip = new LinearLayout(this);
            strip.setOrientation(LinearLayout.HORIZONTAL);

            for (int i = 0; i < bundle.hourly.size(); i++) {
                HourlyPoint hp = bundle.hourly.get(i);
                LinearLayout item = new LinearLayout(this);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER_HORIZONTAL);
                item.setPadding(dp(12), dp(12), dp(12), dp(12));
                item.setBackground(makeRoundedBg(i == 0 ? theme.activeTileBg : theme.cardBg, 18));

                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(74), ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i < bundle.hourly.size() - 1) ilp.setMarginEnd(dp(8));

                TextView hTime = makeText(i == 0 ? "Now" : formatClock(hp.timeIso), 12f, theme.textSecondary, i == 0);
                WeatherIconView icon = new WeatherIconView(this, hp.weatherCode, hp.isDay);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(28), dp(28));
                iconLp.topMargin = dp(6);
                iconLp.bottomMargin = dp(6);

                TextView hTemp = makeText(formatTemp(hp.temperatureC), 15f, theme.textPrimary, true);
                String probTxt = hp.precipProb > 0 ? hp.precipProb + "%" : "";
                TextView hProb = makeText(probTxt, 11f, 0xFF64B5F6, false);
                hProb.setPadding(0, dp(3), 0, 0);

                item.addView(hTime);
                item.addView(icon, iconLp);
                item.addView(hTemp);
                item.addView(hProb);
                strip.addView(item, ilp);
            }
            hsv.addView(strip);
            LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hsvLp.bottomMargin = dp(14);
            rootContent.addView(hsv, hsvLp);
        }

        // 6. 7-DAY FORECAST (BELOW!) — Tap any day to expand inline details
        if (!bundle.daily.isEmpty()) {
            addSectionHeader("7-day forecast");
            LinearLayout forecastCard = makeCard(theme.cardBg);

            double weekMin = Double.MAX_VALUE;
            double weekMax = -Double.MAX_VALUE;
            for (DailyForecast df : bundle.daily) {
                if (!Double.isNaN(df.minTempC)) weekMin = Math.min(weekMin, df.minTempC);
                if (!Double.isNaN(df.maxTempC)) weekMax = Math.max(weekMax, df.maxTempC);
            }
            double span = Math.max(1.0, weekMax - weekMin);

            for (int i = 0; i < bundle.daily.size(); i++) {
                final int dayIdx = i;
                DailyForecast df = bundle.daily.get(i);

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(4), dp(10), dp(4), dp(10));

                TextView dayTv = makeText(i == 0 ? "Today" : formatDayName(df.dateIso), 14.5f, theme.textPrimary, i == 0);
                row.addView(dayTv, new LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT));

                WeatherIconView icon = new WeatherIconView(this, df.weatherCode, true);
                row.addView(icon, new LinearLayout.LayoutParams(dp(26), dp(26)));

                String probTxt = df.precipProbMax >= 10 ? df.precipProbMax + "%" : "";
                TextView probTv = makeText(probTxt, 12f, 0xFF64B5F6, false);
                probTv.setGravity(Gravity.CENTER);
                row.addView(probTv, new LinearLayout.LayoutParams(dp(38), ViewGroup.LayoutParams.WRAP_CONTENT));

                TextView minTv = makeText(formatTemp(df.minTempC), 14f, theme.textSecondary, false);
                minTv.setGravity(Gravity.END);
                row.addView(minTv, new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT));

                float sFrac = (float) ((df.minTempC - weekMin) / span);
                float eFrac = (float) ((df.maxTempC - weekMin) / span);
                TempRangeBarView bar = new TempRangeBarView(this, sFrac, eFrac);
                LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(0, dp(6), 1f);
                barLp.setMarginStart(dp(10));
                barLp.setMarginEnd(dp(10));
                row.addView(bar, barLp);

                TextView maxTv = makeText(formatTemp(df.maxTempC), 14.5f, theme.textPrimary, true);
                maxTv.setGravity(Gravity.END);
                row.addView(maxTv, new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT));

                row.setOnClickListener(v -> {
                    expandedForecastDay = (expandedForecastDay == dayIdx) ? -1 : dayIdx;
                    renderWeather(bundle);
                });
                forecastCard.addView(row);

                if (expandedForecastDay == i) {
                    LinearLayout detail = new LinearLayout(this);
                    detail.setOrientation(LinearLayout.VERTICAL);
                    detail.setPadding(dp(12), dp(8), dp(12), dp(10));
                    detail.setBackground(makeRoundedBg(theme.tileBg, 14));
                    String cond = WeatherModels.weatherCodeLabel(df.weatherCode);
                    String rainStr = df.precipProbMax >= 0 ? " · Rain " + df.precipProbMax + "%" : "";
                    String uvStr = !Double.isNaN(df.uvIndexMax) ? String.format(Locale.US, " · Max UV %.0f", df.uvIndexMax) : "";
                    detail.addView(makeText(cond + rainStr + uvStr, 13f, theme.textPrimary, true));
                    detail.addView(makeText(
                            "Sunrise " + formatClock(df.sunriseIso) + "  ·  Sunset " + formatClock(df.sunsetIso),
                            12f, theme.textSecondary, false
                    ));
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    dlp.bottomMargin = dp(6);
                    forecastCard.addView(detail, dlp);
                }
            }
            rootContent.addView(forecastCard);
        }

        TextView footer = makeText(
                (theme.isMonetActive ? "Monet Dynamic Theme · " : "")
                        + "Weather by Open-Meteo · Air data from CAMS · GeoNames & OpenStreetMap",
                11.5f, theme.textSecondary, false
        );
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(8), dp(8), dp(8), dp(8));
        rootContent.addView(footer);
    }

    private void addMetricRow(
            LinearLayout parent,
            String label1, String val1, String sub1,
            String label2, String val2, String sub2
    ) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(4), 0, dp(6));

        row.addView(makeMetricTile(label1, val1, sub1, null), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        row.addView(makeSpacer(dp(10)));
        row.addView(makeMetricTile(label2, val2, sub2, null), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        parent.addView(row);
    }

    private LinearLayout makeMetricTile(String label, String value, String sub, View accessory) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(12), dp(10), dp(12), dp(10));
        tile.setBackground(makeRoundedBg(theme.tileBg, 16));

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(makeText(label, 12f, theme.textSecondary, false));
        TextView valTv = makeText(value, 16f, theme.textPrimary, true);
        valTv.setPadding(0, dp(4), 0, 0);
        textCol.addView(valTv);
        headerRow.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (accessory != null) {
            headerRow.addView(accessory, new LinearLayout.LayoutParams(dp(34), dp(34)));
        }
        tile.addView(headerRow);

        if (!TextUtils.isEmpty(sub)) {
            TextView subTv = makeText(sub, 11.5f, theme.textSecondary, false);
            subTv.setPadding(0, dp(3), 0, 0);
            tile.addView(subTv);
        }
        return tile;
    }

    private View makeSpacer(int widthPx) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(widthPx, 1));
        return v;
    }

    private float computeSunProgress(String nowIso, String sunriseIso, String sunsetIso) {
        int nowMin = parseMinutes(nowIso);
        int srMin = parseMinutes(sunriseIso);
        int ssMin = parseMinutes(sunsetIso);
        if (nowMin < 0 || srMin < 0 || ssMin <= srMin) return -1f;
        if (nowMin <= srMin) return 0f;
        if (nowMin >= ssMin) return 1f;
        return (nowMin - srMin) / (float) (ssMin - srMin);
    }

    private int parseMinutes(String iso) {
        if (iso == null || iso.length() < 16) return -1;
        try {
            int h = Integer.parseInt(iso.substring(11, 13));
            int m = Integer.parseInt(iso.substring(14, 16));
            return h * 60 + m;
        } catch (Exception e) {
            return -1;
        }
    }

    private void fetchWeatherAsync(PlaceLocation place, boolean silentRefreshing) {
        if (place == null) return;
        activePlace = place;
        showStatus(silentRefreshing ? "Refreshing forecast…" : "Fetching the forecast…");
        refreshButton.setEnabled(false);

        executor.execute(() -> {
            try {
                WeatherBundle fresh = repository.fetchWeather(place);
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    refreshButton.setEnabled(true);
                    currentBundle = fresh;
                    showStatus("");
                    renderWeather(fresh);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    refreshButton.setEnabled(true);
                    if (currentBundle != null) {
                        showStatus("Update failed. Showing saved weather.");
                    } else {
                        showStatus("Weather is unavailable. Tap refresh to try again.");
                    }
                });
            }
        });
    }

    private void showPlaceDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14), dp(20), dp(6));

        TextView hint = makeText(
                "Add a state to narrow your search. You can also enter latitude, longitude.",
                13f, 0xFFB0BEC5, false
        );
        box.addView(hint);

        EditText input = new EditText(this);
        input.setHint("Village, town or neighborhood");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(10);
        box.addView(input, ilp);

        new AlertDialog.Builder(this)
                .setTitle("Find a place")
                .setView(box)
                .setPositiveButton("Search", (d, w) -> handlePlaceQuery(input.getText().toString().trim()))
                .setNeutralButton("Use my location", (d, w) -> requestLocationOrPrompt())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void handlePlaceQuery(String q) {
        if (q.length() < 2) {
            Toast.makeText(this, "Enter at least two characters", Toast.LENGTH_SHORT).show();
            return;
        }
        if (q.contains(",")) {
            String[] parts = q.split(",");
            if (parts.length == 2) {
                try {
                    double lat = Double.parseDouble(parts[0].trim());
                    double lon = Double.parseDouble(parts[1].trim());
                    if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
                        Toast.makeText(this, "Coordinates out of range", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    previewSceneIndex = -1;
                    expandedForecastDay = -1;
                    fetchWeatherAsync(new PlaceLocation("Pinned location",
                            String.format(Locale.US, "%.4f, %.4f", lat, lon), lat, lon, false), false);
                    return;
                } catch (NumberFormatException ignored) {
                }
            }
        }

        showStatus("Searching…");
        executor.execute(() -> {
            try {
                List<PlaceLocation> matches = repository.searchPlaces(q);
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    showStatus("");
                    if (matches.isEmpty()) {
                        Toast.makeText(this,
                                "No matching places. Add a state, try another spelling, or enter coordinates.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    CharSequence[] labels = new CharSequence[matches.size()];
                    for (int i = 0; i < matches.size(); i++) {
                        PlaceLocation p = matches.get(i);
                        labels[i] = TextUtils.isEmpty(p.subtitle) ? p.name : (p.name + ", " + p.subtitle);
                    }
                    new AlertDialog.Builder(this)
                            .setTitle("Matching places")
                            .setItems(labels, (dialog, which) -> {
                                previewSceneIndex = -1;
                                expandedForecastDay = -1;
                                fetchWeatherAsync(matches.get(which), false);
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    showStatus("");
                    Toast.makeText(this,
                            "Place search is unavailable. Try your current location or coordinates.",
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void requestLocationOrPrompt() {
        boolean fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!fine && !coarse) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
            }, REQ_LOCATION);
            return;
        }
        fetchDeviceLocation();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            boolean granted = false;
            for (int r : grantResults) {
                if (r == PackageManager.PERMISSION_GRANTED) {
                    granted = true;
                    break;
                }
            }
            if (granted) {
                fetchDeviceLocation();
            } else {
                showStatus("Turn on location permission or search for a place.");
            }
        }
    }

    @SuppressWarnings("MissingPermission")
    private void fetchDeviceLocation() {
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            showStatus("Couldn’t get a recent location. Try again or search for a place.");
            return;
        }

        Location best = null;
        String[] providers = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? new String[]{LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER}
                : new String[]{LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER};
        for (String provider : providers) {
            try {
                if (provider == null) continue;
                Location cand = lm.getLastKnownLocation(provider);
                if (cand != null && (best == null || cand.getTime() > best.getTime())) {
                    best = cand;
                }
            } catch (Exception ignored) {
            }
        }

        if (best != null) {
            onDeviceLocationFound(best);
            return;
        }

        showStatus("Finding your location…");
        cancelPendingLocation();
        String provider = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                ? LocationManager.NETWORK_PROVIDER
                : (lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null);

        if (provider == null) {
            showStatus("Turn on the phone’s location setting or search for a place.");
            return;
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationCancelSignal = new CancellationSignal();
                lm.getCurrentLocation(provider, locationCancelSignal, getMainExecutor(), loc -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (loc != null) {
                        onDeviceLocationFound(loc);
                    } else {
                        showStatus("Couldn’t get a recent location. Try again or search for a place.");
                    }
                });
            } else {
                legacyLocationListener = new LocationListener() {
                    @Override
                    public void onLocationChanged(Location loc) {
                        cancelPendingLocation();
                        if (!isFinishing() && !isDestroyed() && loc != null) {
                            onDeviceLocationFound(loc);
                        }
                    }
                    @Override public void onStatusChanged(String p, int s, Bundle b) {}
                    @Override public void onProviderEnabled(String p) {}
                    @Override public void onProviderDisabled(String p) {}
                };
                lm.requestSingleUpdate(provider, legacyLocationListener, Looper.getMainLooper());
            }
        } catch (Exception e) {
            showStatus("Couldn’t get a recent location. Try again or search for a place.");
        }
    }

    private void onDeviceLocationFound(Location loc) {
        previewSceneIndex = -1;
        expandedForecastDay = -1;
        PlaceLocation current = new PlaceLocation(
                "Current location",
                String.format(Locale.US, "%.4f, %.4f", loc.getLatitude(), loc.getLongitude()),
                loc.getLatitude(),
                loc.getLongitude(),
                true
        );
        fetchWeatherAsync(current, false);
    }

    private void cancelPendingLocation() {
        if (locationCancelSignal != null) {
            locationCancelSignal.cancel();
            locationCancelSignal = null;
        }
        if (legacyLocationListener != null) {
            try {
                LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) lm.removeUpdates(legacyLocationListener);
            } catch (Exception ignored) {
            }
            legacyLocationListener = null;
        }
    }

    private String formatTemp(double tempC) {
        if (Double.isNaN(tempC)) return "—";
        double v = useFahrenheit ? (tempC * 9.0 / 5.0 + 32.0) : tempC;
        return Math.round(v) + "°";
    }

    private String formatClock(String iso) {
        if (iso == null || iso.length() < 16) return "—";
        return iso.substring(11, 16);
    }

    private String formatDayName(String dateIso) {
        if (dateIso == null || dateIso.length() < 10) return "—";
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date d = in.parse(dateIso.substring(0, 10));
            if (d == null) return dateIso;
            return new SimpleDateFormat("EEE, d", Locale.ENGLISH).format(d);
        } catch (Exception e) {
            return dateIso;
        }
    }

    private String formatUpdatedLabel(WeatherBundle b) {
        String clock = formatClock(b.current.localTimeIso);
        return (b.fromCache ? "Saved weather · " : "As of ") + clock + " local";
    }

    private void addSectionHeader(String title) {
        TextView tv = makeText(title, 15.5f, theme.textPrimary, true);
        tv.setPadding(dp(4), dp(4), dp(4), dp(8));
        rootContent.addView(tv);
    }

    private LinearLayout makeCard(int bgColor) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(makeRoundedBg(bgColor, 22));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);
        return card;
    }

    private Button makePillButton(String label, int bgColor) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        b.setPadding(dp(14), 0, dp(14), 0);
        b.setBackground(makeRoundedBg(bgColor, 20));
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        return b;
    }

    private TextView makeChip(String label, int bgColor, int textColor) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(textColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(10), dp(4), dp(10), dp(4));
        tv.setBackground(makeRoundedBg(bgColor, 14));
        return tv;
    }

    private TextView makeText(String text, float sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private GradientDrawable makeRoundedBg(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
