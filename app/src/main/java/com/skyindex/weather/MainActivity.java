package com.skyindex.weather;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.skyindex.weather.data.WeatherRepository;
import com.skyindex.weather.data.WeatherRepository.PlaceSummary;
import com.skyindex.weather.model.AstronomyCalculator;
import com.skyindex.weather.model.AstronomyCalculator.SolarDetails;
import com.skyindex.weather.model.WeatherModels;
import com.skyindex.weather.model.WeatherModels.Advisory;
import com.skyindex.weather.model.WeatherModels.AirQuality;
import com.skyindex.weather.model.WeatherModels.CurrentWeather;
import com.skyindex.weather.model.WeatherModels.DailyForecast;
import com.skyindex.weather.model.WeatherModels.HourlyPoint;
import com.skyindex.weather.model.WeatherModels.MoonInfo;
import com.skyindex.weather.model.WeatherModels.PlaceLocation;
import com.skyindex.weather.model.WeatherModels.PrecipUnit;
import com.skyindex.weather.model.WeatherModels.PressUnit;
import com.skyindex.weather.model.WeatherModels.VisUnit;
import com.skyindex.weather.model.WeatherModels.WeatherBundle;
import com.skyindex.weather.model.WeatherModels.WeatherModel;
import com.skyindex.weather.model.WeatherModels.WeatherScene;
import com.skyindex.weather.model.WeatherModels.WindUnit;
import com.skyindex.weather.ui.AnimatedWeatherEmblemView;
import com.skyindex.weather.ui.AnimatedWeatherHeroView;
import com.skyindex.weather.ui.HourlyChartView;
import com.skyindex.weather.ui.HourlyChartView.ChartMode;
import com.skyindex.weather.ui.LevelBarView;
import com.skyindex.weather.ui.MetricGlyphView;
import com.skyindex.weather.ui.MetricGlyphView.Kind;
import com.skyindex.weather.ui.MinutelyRainView;
import com.skyindex.weather.ui.MonetTheme;
import com.skyindex.weather.ui.MonetTheme.ThemeMode;
import com.skyindex.weather.ui.MoonPhaseView;
import com.skyindex.weather.ui.PullToRefreshLayout;
import com.skyindex.weather.ui.SunArcView;
import com.skyindex.weather.ui.TempRangeBarView;
import com.skyindex.weather.ui.WeatherIconView;
import com.skyindex.weather.ui.WindCompassView;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int REQ_LOCATION = 1001;
    private static final long STALE_THRESHOLD_MS = 30L * 60L * 1000L;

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
    private PullToRefreshLayout pullRefreshLayout;
    private ScrollView scrollView;
    private LinearLayout rootContent;
    private TextView statusBanner;
    private Button placeButton;
    private Button unitButton;
    private Button moreButton;

    private AnimatedWeatherHeroView heroAnimView;
    private AnimatedWeatherEmblemView heroEmblemView;
    private FrameLayout heroContainerRef;
    private WeatherBundle currentBundle;
    private PlaceLocation activePlace;
    private boolean useFahrenheit = false;
    private boolean use12Hour = false;
    private WindUnit windUnit = WindUnit.KMH;
    private PrecipUnit precipUnit = PrecipUnit.MM;
    private VisUnit visUnit = VisUnit.KM;
    private PressUnit pressUnit = PressUnit.HPA;
    private ThemeMode themeMode = ThemeMode.AUTO;
    private WeatherModel weatherModel = WeatherModel.AUTO;
    private ChartMode chartMode = ChartMode.TEMP;
    private boolean showExtendedForecast = false;
    private int previewSceneIndex = -1;
    private int expandedForecastDay = -1;
    private int selectedHourIndex = -1;
    private volatile int activeFetchToken = 0;

    private final SimpleDateFormat fmtIsoDate = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private final SimpleDateFormat fmtIsoDateTime = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US);
    private final SimpleDateFormat fmtDayName = new SimpleDateFormat("EEE, d", Locale.ENGLISH);
    private final SimpleDateFormat fmtFullDate = new SimpleDateFormat("EEE, MMM d", Locale.ENGLISH);
    private final SimpleDateFormat fmtMeta24 = new SimpleDateFormat("EEE, MMM d · HH:mm", Locale.ENGLISH);
    private final SimpleDateFormat fmtMeta12 = new SimpleDateFormat("EEE, MMM d · h:mm a", Locale.ENGLISH);

    private CancellationSignal locationCancelSignal;
    private LocationListener legacyLocationListener;
    private Runnable locationTimeoutRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        executor = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());
        repository = new WeatherRepository(this);
        useFahrenheit = repository.isUseFahrenheit();
        use12Hour = repository.isUse12Hour();
        windUnit = repository.getWindUnit();
        precipUnit = repository.getPrecipUnit();
        visUnit = repository.getVisUnit();
        pressUnit = repository.getPressUnit();
        themeMode = repository.getThemeMode();
        weatherModel = repository.getWeatherModel();
        theme = MonetTheme.resolve(this, themeMode);

        buildShellUi();
        applyThemeShell();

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
        theme = MonetTheme.resolve(this, themeMode);
        applyThemeShell();
        if (currentBundle != null) {
            renderWeather(currentBundle);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        theme = MonetTheme.resolve(this, themeMode);
        applyThemeShell();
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

    private void applyThemeShell() {
        if (outerLayout != null) {
            outerLayout.setBackgroundColor(theme.windowBg);
        }
        if (statusBanner != null) {
            statusBanner.setTextColor(theme.accentText);
        }
        if (pullRefreshLayout != null) {
            pullRefreshLayout.setColors(theme.cardBg, theme.accentText);
        }
        if (placeButton != null) {
            placeButton.setBackground(makeRoundedBg(theme.pillBg, 20));
            placeButton.setTextColor(theme.pillText);
        }
        if (unitButton != null) {
            unitButton.setBackground(makeRoundedBg(theme.pillBg, 20));
            unitButton.setTextColor(theme.pillText);
        }
        if (moreButton != null) {
            moreButton.setBackground(makeRoundedBg(theme.accentBg, 20));
            moreButton.setTextColor(0xFFFFFFFF);
        }
        applySystemBarAppearance();
    }

    @SuppressWarnings("deprecation")
    private void applySystemBarAppearance() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsetsController ctrl = getWindow().getInsetsController();
                if (ctrl != null) {
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    ctrl.setSystemBarsAppearance(theme.isLight ? mask : 0, mask);
                }
            } else {
                View decor = getWindow().getDecorView();
                int flags = decor.getSystemUiVisibility();
                if (theme.isLight) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                } else {
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                }
                decor.setSystemUiVisibility(flags);
            }
        } catch (Exception ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private void buildShellUi() {
        outerLayout = new LinearLayout(this);
        outerLayout.setOrientation(LinearLayout.VERTICAL);
        outerLayout.setBackgroundColor(theme.windowBg);

        outerLayout.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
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

        moreButton = makePillButton("⋯", theme.accentBg);
        moreButton.setContentDescription("Options and settings");
        moreButton.setOnClickListener(v -> showOptionsDialog());
        topBar.addView(moreButton, new LinearLayout.LayoutParams(dp(44), dp(40)));

        outerLayout.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        statusBanner = new TextView(this);
        statusBanner.setTextColor(theme.accentText);
        statusBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        statusBanner.setPadding(dp(18), dp(2), dp(18), dp(6));
        statusBanner.setVisibility(View.GONE);
        outerLayout.addView(statusBanner, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        pullRefreshLayout = new PullToRefreshLayout(this);
        pullRefreshLayout.setColors(theme.cardBg, theme.accentText);

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) ->
                updateHeroViewportAnimation());

        rootContent = new LinearLayout(this);
        rootContent.setOrientation(LinearLayout.VERTICAL);
        rootContent.setPadding(dp(16), dp(4), dp(16), dp(28));
        scrollView.addView(rootContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        pullRefreshLayout.addView(scrollView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        pullRefreshLayout.setCanScrollUpCheck(() -> scrollView.canScrollVertically(-1));
        pullRefreshLayout.setOnRefreshListener(() -> {
            previewSceneIndex = -1;
            if (activePlace != null) {
                fetchWeatherAsync(activePlace, false);
            } else {
                pullRefreshLayout.setRefreshing(false);
                requestLocationOrPrompt();
            }
        });

        outerLayout.addView(pullRefreshLayout, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(outerLayout);
    }

    private void toggleUnits() {
        useFahrenheit = !useFahrenheit;
        repository.setUseFahrenheit(useFahrenheit);
        unitButton.setText(useFahrenheit ? "°F" : "°C");
        WeatherWidgetProvider.updateAllWidgets(this);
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
        searchBtn.setTextColor(theme.pillText);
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
     *  1. Animated Top Hero Card (with live animated weather emblem, date+time, and scene badge)
     *  2. Smart Weather Insight Pill
     *  3. Weather Details (Humidity + Dew Point, Wind Compass, UV Gauge, Visibility,
     *     Pressure + Trend, Cloud Cover, Rain Now, Moon Phase, Sun Arc + Daylight Duration)
     *  4. Air Quality Card (US AQI spectrum bar, PM2.5 / PM10 / O3 / NO2, advice)
     *  5. Next 24 Hours (Interactive temperature/rain trend chart + tappable hourly strip)
     *  6. 7-Day Forecast (tap any day to expand full details)
     */
    private void renderWeather(WeatherBundle bundle) {
        if (bundle == null || bundle.location == null) return;
        if (heroAnimView != null) heroAnimView.pauseAnimation();
        if (heroEmblemView != null) heroEmblemView.pauseAnimation();
        heroContainerRef = null;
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
                boolean selected = WeatherRepository.isSamePlace(p, bundle.location);
                double chipTempC = selected ? bundle.current.temperatureC : Double.NaN;
                if (!selected) {
                    PlaceSummary summary = repository.loadCachedSummaryForPlace(p);
                    if (summary != null) chipTempC = summary.temperatureC;
                }
                String chipLabel = !Double.isNaN(chipTempC)
                        ? p.name + "  " + formatTemp(chipTempC)
                        : p.name;
                TextView chip = makeChip(
                        chipLabel,
                        selected ? theme.accentBg : theme.cardBg,
                        selected ? 0xFFFFFFFF : theme.textSecondary
                );
                chip.setPadding(dp(12), dp(6), dp(12), dp(6));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i < recents.size() - 1) clp.setMarginEnd(dp(8));
                chip.setOnClickListener(v -> {
                    if (!selected) {
                        switchToPlace(p);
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

        // 1. ANIMATED TOP HERO CARD (swipe left/right to switch saved places)
        SwipeHeroFrame heroFrame = new SwipeHeroFrame(this, direction -> {
            if (recents.size() > 1) {
                cycleSavedPlace(recents, bundle.location, direction);
            }
        });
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
        String yestDelta = formatYesterdayComparison(cw.todayMaxC, cw.yesterdayMaxC);
        if (!TextUtils.isEmpty(yestDelta)) {
            metaLine += "   ·   " + yestDelta;
        }
        TextView metaTv = makeText(metaLine, 14f, 0xF0EAF2FA, false);
        metaTv.setPadding(0, dp(6), 0, dp(8));
        heroOverlay.addView(metaTv);

        TextView timeTv = makeText(formatUpdatedLabel(bundle), 12.5f, 0xDCE2ECF7, false);
        heroOverlay.addView(timeTv);

        heroFrame.addView(heroOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        heroContainerRef = heroFrame;
        rootContent.addView(heroFrame);
        updateHeroViewportAnimation();

        // 2. WEATHER ADVISORIES & SMART INSIGHT BAR
        List<Advisory> advisories = WeatherModels.buildAdvisories(bundle, windUnit);
        if (!advisories.isEmpty()) {
            Advisory top = advisories.get(0);
            LinearLayout advCard = makeCard(theme.insightBg);
            advCard.setPadding(dp(14), dp(11), dp(14), dp(11));
            String titleTxt = advisories.size() > 1
                    ? top.title + "  (+" + (advisories.size() - 1) + " more)"
                    : top.title;
            advCard.addView(makeText(titleTxt, 13f, top.accentColor, true));
            TextView msgTv = makeText(top.message, 12.5f, theme.textPrimary, false);
            msgTv.setPadding(0, dp(2), 0, 0);
            advCard.addView(msgTv);
            if (advisories.size() > 1) {
                advCard.setOnClickListener(v -> showAdvisoriesDialog(advisories));
            }
            rootContent.addView(advCard);
        } else {
            String insight = WeatherModels.buildSmartInsight(bundle, useFahrenheit, windUnit);
            if (!TextUtils.isEmpty(insight)) {
                LinearLayout insightCard = makeCard(theme.insightBg);
                insightCard.setPadding(dp(14), dp(11), dp(14), dp(11));
                TextView insightTv = makeText(insight, 13f, theme.accentText, true);
                insightCard.addView(insightTv);
                rootContent.addView(insightCard);
            }
        }

        // 2b. 2-HOUR MINUTELY PRECIPITATION NOWCAST (only when rain is expected)
        String minutelySummary = WeatherModels.buildMinutelySummary(bundle.minutely);
        if (!TextUtils.isEmpty(minutelySummary)) {
            LinearLayout minCard = makeCard(theme.cardBg);
            minCard.setPadding(dp(14), dp(12), dp(14), dp(10));
            minCard.addView(makeText("Precipitation · Next 2 hours", 12f, theme.textSecondary, false));
            TextView minTitle = makeText(minutelySummary, 14f, theme.isLight ? 0xFF0284C7 : 0xFF7DD3FC, true);
            minTitle.setPadding(0, dp(2), 0, dp(8));
            minCard.addView(minTitle);
            MinutelyRainView minView = new MinutelyRainView(this);
            minView.setData(bundle.minutely, theme.textSecondary, theme.barTrack);
            minCard.addView(minView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));
            rootContent.addView(minCard);
        }

        // 3. WEATHER DETAILS ON TOP (Current Date Data First!)
        addSectionHeader("Weather details");
        LinearLayout detailsCard = makeCard(theme.cardBg);
        detailsCard.setPadding(dp(12), dp(12), dp(12), dp(12));

        String windVal = WeatherModels.formatWind(cw.windSpeedKmh, windUnit);
        if (!Double.isNaN(cw.windSpeedKmh) && cw.windDirectionDeg >= 0) {
            windVal = (windVal + " " + WeatherModels.compassDirection(cw.windDirectionDeg)).trim();
        }
        String beaufort = WeatherModels.beaufortLabel(cw.windSpeedKmh);
        String gustsPart = Double.isNaN(cw.windGustsKmh) ? "" : "Gusts " + WeatherModels.formatWind(cw.windGustsKmh, windUnit);
        String windSub = joinParts(" · ", beaufort, gustsPart);

        String humVal = cw.humidityPercent >= 0 ? cw.humidityPercent + "%" : "—";
        double wetBulb = WeatherModels.computeWetBulbC(cw.temperatureC, cw.humidityPercent);
        String dewPart = Double.isNaN(cw.dewPointC) ? "" : "Dew " + formatTemp(cw.dewPointC);
        String wbPart = Double.isNaN(wetBulb) ? "" : "Wet-bulb " + formatTemp(wetBulb);
        String humSub = !TextUtils.isEmpty(dewPart)
                ? joinParts(" · ", dewPart, !TextUtils.isEmpty(wbPart) ? wbPart : WeatherModels.dewPointComfortLabel(cw.dewPointC))
                : "Feels like " + formatTemp(cw.apparentTempC);

        String uvVal = Double.isNaN(cw.uvIndex) ? "—" : String.format(Locale.US, "%.1f %s", cw.uvIndex, WeatherModels.uvCategory(cw.uvIndex)).trim();
        String uvSub = Double.isNaN(cw.uvIndexMax) ? "" : String.format(Locale.US, "Max %.0f today", cw.uvIndexMax);

        String visVal = WeatherModels.formatVisibility(cw.visibilityMeters, visUnit);
        String visSub = liveScene == WeatherScene.HAZE ? "Hazy conditions" : WeatherModels.visibilityLabel(cw.visibilityMeters);
        double pressRaw = !Double.isNaN(cw.surfacePressureHpa) ? cw.surfacePressureHpa : cw.pressureMslHpa;
        String pressVal = WeatherModels.formatPressure(pressRaw, pressUnit);
        String pressArrow = "";
        if ("Rising".equals(cw.pressureTrend)) pressArrow = "↑ Rising";
        else if ("Falling".equals(cw.pressureTrend)) pressArrow = "↓ Falling";
        else if ("Steady".equals(cw.pressureTrend)) pressArrow = "→ Steady";
        String mslPart = !Double.isNaN(cw.pressureMslHpa) ? ("MSL " + WeatherModels.formatPressure(cw.pressureMslHpa, pressUnit)) : "";
        String pressSub = joinParts(" · ", pressArrow, mslPart);
        String cloudVal = cw.cloudCoverPercent >= 0 ? cw.cloudCoverPercent + "%" : "—";
        String cloudSub = (!Double.isNaN(cw.sunshineDurationSec) && cw.sunshineDurationSec >= 0)
                ? String.format(Locale.US, "%.1fh sunshine", cw.sunshineDurationSec / 3600.0)
                : "";
        if (!Double.isNaN(cw.temperatureC) && cw.temperatureC <= 8.0 && !Double.isNaN(cw.freezingLevelM)) {
            String fl = visUnit == VisUnit.MI
                    ? String.format(Locale.US, "Freeze %.0f ft", cw.freezingLevelM * 3.28084)
                    : String.format(Locale.US, "Freeze %.0f m", cw.freezingLevelM);
            cloudSub = joinParts(" · ", cloudSub, fl);
        }
        String rainVal = WeatherModels.formatPrecip(cw.precipitationMm, precipUnit);
        String rainSub = "";
        if (!bundle.daily.isEmpty()) {
            DailyForecast todayDf = bundle.daily.get(0);
            if (!Double.isNaN(todayDf.precipitationSumMm) && todayDf.precipitationSumMm > 0.0) {
                rainSub = "Today " + WeatherModels.formatPrecip(todayDf.precipitationSumMm, precipUnit);
                if (!Double.isNaN(cw.precipitationHours) && cw.precipitationHours > 0.0) {
                    rainSub += String.format(Locale.US, " (%.0fh)", cw.precipitationHours);
                }
            } else {
                rainSub = "Dry today";
            }
        }

        // Row 1: Humidity + Wind (with Compass Dial)
        float humFrac = cw.humidityPercent >= 0 ? (cw.humidityPercent / 100f) : -1f;
        LinearLayout humTile = makeMetricTile("Humidity", humVal, humSub,
                new MetricGlyphView(this, Kind.HUMIDITY, humFrac, theme.isLight, theme.divider));
        LinearLayout windTile = makeMetricTile("Wind", windVal, windSub,
                new WindCompassView(this, cw.windDirectionDeg, theme.divider));
        detailsCard.addView(makeTwoTileRow(humTile, windTile, 8));

        // Row 2: UV Index (with sun glyph + spectrum gauge) + Visibility
        float uvFrac = Double.isNaN(cw.uvIndex) ? 0f : (float) Math.min(1.0, cw.uvIndex / 11.0);
        LevelBarView uvBar = new LevelBarView(this, uvFrac, new int[]{0xFF34D399, 0xFFFACC15, 0xFFFB923C, 0xFFEF4444, 0xFFC084FC}, theme.tileBg);
        LinearLayout uvTile = makeMetricTile("UV index", uvVal, uvSub,
                new MetricGlyphView(this, Kind.UV, Double.isNaN(cw.uvIndex) ? -1f : uvFrac, theme.isLight, theme.divider));
        LinearLayout.LayoutParams uvBarLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10));
        uvBarLp.topMargin = dp(4);
        uvTile.addView(uvBar, uvBarLp);
        float visFrac = Double.isNaN(cw.visibilityMeters) ? -1f : (float) (cw.visibilityMeters / 15000.0);
        LinearLayout visTile = makeMetricTile("Visibility", visVal, visSub,
                new MetricGlyphView(this, Kind.VISIBILITY, visFrac, theme.isLight, theme.divider));
        detailsCard.addView(makeTwoTileRow(uvTile, visTile, 8));

        // Row 3: Pressure + Cloud Cover
        float pressFrac = Double.isNaN(pressRaw) ? -1f : (float) ((pressRaw - 980.0) / 60.0);
        float cloudFrac = cw.cloudCoverPercent >= 0 ? (cw.cloudCoverPercent / 100f) : -1f;
        addMetricRow(detailsCard,
                "Surface pressure", pressVal, pressSub,
                new MetricGlyphView(this, Kind.PRESSURE, pressFrac, theme.isLight, theme.divider),
                "Cloud cover", cloudVal, cloudSub,
                new MetricGlyphView(this, Kind.CLOUD_COVER, cloudFrac, theme.isLight, theme.divider),
                8);

        // Row 4: Rain now + Moon Phase (tap for full Astronomy summary)
        String dateForMoon = !TextUtils.isEmpty(cw.localTimeIso) ? cw.localTimeIso
                : (!bundle.daily.isEmpty() ? bundle.daily.get(0).dateIso : "");
        MoonInfo moon = WeatherModels.computeMoonPhase(dateForMoon);
        SolarDetails solar = AstronomyCalculator.computeSolarDetails(
                bundle.location.latitude,
                cw.localTimeIso,
                cw.sunriseIso,
                cw.sunsetIso,
                cw.yesterdaySunriseIso,
                cw.yesterdaySunsetIso,
                use12Hour
        );

        float rainFrac = Double.isNaN(cw.precipitationMm) ? 0f : (float) Math.min(1.0, cw.precipitationMm / 2.0);
        LinearLayout rainTile = makeMetricTile("Rain now", rainVal, rainSub,
                new MetricGlyphView(this, Kind.RAIN, rainFrac, theme.isLight, theme.divider));
        String moonSub = String.format(Locale.US, "%d%% lit · Day %.0f", moon.illuminationPercent, moon.lunarAgeDays);
        LinearLayout moonTile = makeMetricTile(
                "Moon phase",
                moon.phaseName,
                moonSub,
                new MoonPhaseView(this, moon.phaseFraction)
        );
        moonTile.setOnClickListener(v -> showAstronomyDialog(moon, solar, cw, aq));
        detailsCard.addView(makeTwoTileRow(rainTile, moonTile, 0));

        // Daylight Sun Arc — tight padding and crisp header alignment
        float sunProgress = computeSunProgress(cw.localTimeIso, cw.sunriseIso, cw.sunsetIso);
        if (sunProgress >= 0f) {
            LinearLayout arcBox = new LinearLayout(this);
            arcBox.setOrientation(LinearLayout.VERTICAL);
            arcBox.setPadding(dp(12), dp(8), dp(12), dp(8));
            arcBox.setBackground(makeRoundedBg(theme.tileBg, 16));
            LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            abLp.topMargin = dp(8);

            LinearLayout arcHeader = new LinearLayout(this);
            arcHeader.setOrientation(LinearLayout.HORIZONTAL);
            arcHeader.setGravity(Gravity.CENTER_VERTICAL);
            TextView dlTitle = makeText("Daylight path", 12f, theme.textSecondary, false);
            LinearLayout.LayoutParams dlTitleLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlTitleLp.setMarginEnd(dp(8));
            arcHeader.addView(dlTitle, dlTitleLp);
            StringBuilder dlInfo = new StringBuilder();
            if (solar.daylightMinutes > 0) {
                dlInfo.append(AstronomyCalculator.formatDuration(solar.daylightMinutes));
                if (solar.hasDaylightDelta && solar.daylightDeltaMinutes != 0) {
                    dlInfo.append(" (")
                            .append(solar.daylightDeltaMinutes > 0 ? "+" : "")
                            .append(solar.daylightDeltaMinutes).append("m)");
                }
            }
            if (!TextUtils.isEmpty(solar.remainingLabel)) {
                if (dlInfo.length() > 0) dlInfo.append(" · ");
                dlInfo.append(solar.remainingLabel);
            }
            if (dlInfo.length() > 0) {
                TextView dlInfoTv = makeText(dlInfo.toString(), 11.5f, theme.accentText, false);
                dlInfoTv.setGravity(Gravity.END);
                dlInfoTv.setMaxLines(1);
                dlInfoTv.setEllipsize(TextUtils.TruncateAt.END);
                arcHeader.addView(dlInfoTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            arcBox.addView(arcHeader);

            SunArcView sunArc = new SunArcView(this, sunProgress, cw.isDay, theme.isLight);
            arcBox.addView(sunArc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

            LinearLayout sunLabels = new LinearLayout(this);
            sunLabels.setOrientation(LinearLayout.HORIZONTAL);
            TextView srTv = makeText("Sunrise " + formatClock(cw.sunriseIso), 11.5f, theme.textSecondary, false);
            TextView ssTv = makeText("Sunset " + formatClock(cw.sunsetIso), 11.5f, theme.textSecondary, false);
            ssTv.setGravity(Gravity.END);
            sunLabels.addView(srTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            sunLabels.addView(ssTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            arcBox.addView(sunLabels);

            arcBox.setOnClickListener(v -> showAstronomyDialog(moon, solar, cw, aq));
            detailsCard.addView(arcBox, abLp);
        }

        rootContent.addView(detailsCard);

        // 4. AIR QUALITY CARD
        if (aq.hasData()) {
            addSectionHeader("Air quality");
            LinearLayout aqCard = makeCard(theme.cardBg);

            String aqiTitle = aq.usAqi >= 0
                    ? aq.usAqi + " US AQI  ·  " + WeatherModels.aqiCategory(aq.usAqi)
                    : (aq.euAqi >= 0 ? aq.euAqi + " EU AQI" : "Air quality");
            aqCard.addView(makeText(aqiTitle, 16f, WeatherModels.aqiColor(aq.usAqi >= 0 ? aq.usAqi : aq.euAqi), true));

            if (aq.usAqi >= 0) {
                float aqiFrac = Math.min(1f, aq.usAqi / 300f);
                LevelBarView aqiBar = new LevelBarView(this, aqiFrac, new int[]{
                        0xFF34D399, 0xFFFBBF24, 0xFFFB923C, 0xFFF87171, 0xFFC084FC, 0xFFEF4444
                }, theme.cardBg);
                LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(16));
                barLp.topMargin = dp(8);
                barLp.bottomMargin = dp(6);
                aqCard.addView(aqiBar, barLp);
            }

            StringBuilder pmLine = new StringBuilder();
            pmLine.append("PM₂.₅ ").append(Double.isNaN(aq.pm25) ? "—" : String.format(Locale.US, "%.1f µg/m³", aq.pm25));
            pmLine.append("   ·   PM₁₀ ").append(Double.isNaN(aq.pm10) ? "—" : String.format(Locale.US, "%.1f µg/m³", aq.pm10));
            if (!Double.isNaN(aq.ozone)) {
                pmLine.append("   ·   O₃ ").append(String.format(Locale.US, "%.0f", aq.ozone));
            }
            if (!Double.isNaN(aq.no2)) {
                pmLine.append("   ·   NO₂ ").append(String.format(Locale.US, "%.0f", aq.no2));
            }
            if (!Double.isNaN(aq.so2)) {
                pmLine.append("   ·   SO₂ ").append(String.format(Locale.US, "%.0f", aq.so2));
            }
            aqCard.addView(makeText(pmLine.toString(), 13f, theme.textSecondary, false));

            StringBuilder extraPollutants = new StringBuilder();
            if (aq.euAqi >= 0) {
                extraPollutants.append("EU AQI ").append(aq.euAqi);
            }
            if (!Double.isNaN(aq.co)) {
                if (extraPollutants.length() > 0) extraPollutants.append("   ·   ");
                extraPollutants.append(String.format(Locale.US, "CO %.2f mg/m³", aq.co / 1000.0));
            }
            if (!Double.isNaN(aq.dust)) {
                if (extraPollutants.length() > 0) extraPollutants.append("   ·   ");
                extraPollutants.append(String.format(Locale.US, "Dust %.0f µg/m³", aq.dust));
            }
            if (!Double.isNaN(aq.aod)) {
                if (extraPollutants.length() > 0) extraPollutants.append("   ·   ");
                extraPollutants.append(String.format(Locale.US, "AOD %.2f", aq.aod));
            }
            if (extraPollutants.length() > 0) {
                TextView extraTv = makeText(extraPollutants.toString(), 12.5f, theme.textSecondary, false);
                extraTv.setPadding(0, dp(3), 0, 0);
                aqCard.addView(extraTv);
            }

            String primaryPol = WeatherModels.primaryPollutantLabel(aq);
            StringBuilder contextLine = new StringBuilder();
            if (!TextUtils.isEmpty(primaryPol)) {
                contextLine.append("Primary: ").append(primaryPol);
            }
            if (aq.usAqiMinToday >= 0 && aq.usAqiMaxToday >= aq.usAqiMinToday) {
                if (contextLine.length() > 0) contextLine.append("   ·   ");
                contextLine.append("Today range ").append(aq.usAqiMinToday).append("–").append(aq.usAqiMaxToday);
            }
            if (contextLine.length() > 0) {
                TextView ctxTv = makeText(contextLine.toString(), 12f, theme.textSecondary, false);
                ctxTv.setPadding(0, dp(3), 0, 0);
                aqCard.addView(ctxTv);
            }

            String advice = WeatherModels.aqiAdvice(aq.usAqi);
            if (!TextUtils.isEmpty(advice)) {
                TextView advTv = makeText(advice, 12.5f, theme.accentText, false);
                advTv.setPadding(0, dp(4), 0, 0);
                aqCard.addView(advTv);
            }

            if (aq.hasPollenData()) {
                String pollenSummary = formatPollenSummary(aq);
                if (!TextUtils.isEmpty(pollenSummary)) {
                    TextView polTv = makeText("Pollen (grains/m³): " + pollenSummary, 12f, theme.textSecondary, false);
                    polTv.setPadding(0, dp(4), 0, 0);
                    aqCard.addView(polTv);
                }
            }
            rootContent.addView(aqCard);
        }

        // 5. NEXT 24 HOURS CHART + INTERACTIVE STRIP
        if (!bundle.hourly.isEmpty()) {
            addSectionHeader("Next 24 hours", formatHourlyRangeBadge(bundle.hourly));

            if (bundle.hourly.size() >= 2) {
                LinearLayout chartCard = makeCard(theme.cardBg);
                chartCard.setPadding(dp(10), dp(8), dp(10), dp(6));
                LinearLayout.LayoutParams chartCardLp = (LinearLayout.LayoutParams) chartCard.getLayoutParams();
                chartCardLp.bottomMargin = dp(10);

                final HourlyChartView chartView = new HourlyChartView(this);
                chartView.setData(bundle.hourly, chartMode, useFahrenheit, windUnit, theme.accentText, theme.textPrimary);

                LinearLayout modeRow = new LinearLayout(this);
                modeRow.setOrientation(LinearLayout.HORIZONTAL);
                modeRow.setPadding(dp(4), 0, dp(4), dp(6));
                final ChartMode[] modes = ChartMode.values();
                final List<TextView> modeChips = new ArrayList<>();
                for (int m = 0; m < modes.length; m++) {
                    final ChartMode cm = modes[m];
                    boolean active = (cm == chartMode);
                    TextView chip = makeChip(
                            cm.label,
                            active ? theme.accentBg : theme.tileBg,
                            active ? 0xFFFFFFFF : theme.textSecondary
                    );
                    chip.setPadding(dp(10), dp(4), dp(10), dp(4));
                    LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    if (m < modes.length - 1) mlp.setMarginEnd(dp(6));
                    chip.setOnClickListener(v -> {
                        chartMode = cm;
                        for (int k = 0; k < modes.length; k++) {
                            boolean sel = (modes[k] == chartMode);
                            modeChips.get(k).setBackground(makeRoundedBg(sel ? theme.accentBg : theme.tileBg, 14));
                            modeChips.get(k).setTextColor(sel ? 0xFFFFFFFF : theme.textSecondary);
                        }
                        chartView.setData(bundle.hourly, chartMode, useFahrenheit, windUnit, theme.accentText, theme.textPrimary);
                    });
                    modeChips.add(chip);
                    modeRow.addView(chip, mlp);
                }
                chartCard.addView(modeRow);

                chartCard.addView(chartView, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(76)));
                rootContent.addView(chartCard);
            }

            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout strip = new LinearLayout(this);
            strip.setOrientation(LinearLayout.HORIZONTAL);

            final List<LinearLayout> hourTiles = new ArrayList<>();
            final LinearLayout hourDetailBox = new LinearLayout(this);
            hourDetailBox.setOrientation(LinearLayout.VERTICAL);
            hourDetailBox.setPadding(dp(14), dp(10), dp(14), dp(10));
            hourDetailBox.setBackground(makeRoundedBg(theme.cardBg, 16, theme.divider));
            LinearLayout.LayoutParams hdbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hdbLp.topMargin = dp(8);
            hdbLp.bottomMargin = dp(6);
            hourDetailBox.setVisibility(View.GONE);

            for (int i = 0; i < bundle.hourly.size(); i++) {
                final int idx = i;
                HourlyPoint hp = bundle.hourly.get(i);
                LinearLayout item = new LinearLayout(this);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER);
                item.setPadding(dp(8), dp(10), dp(8), dp(10));
                boolean isHighlighted = (selectedHourIndex == i) || (selectedHourIndex < 0 && i == 0);
                int tileColor = isHighlighted ? theme.activeTileBg : theme.cardBg;
                item.setBackground(makeRoundedBg(tileColor, 18, theme.divider));

                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(78), ViewGroup.LayoutParams.MATCH_PARENT);
                if (i < bundle.hourly.size() - 1) ilp.setMarginEnd(dp(8));

                TextView hTime = makeText(i == 0 ? "Now" : formatClock(hp.timeIso), 12f, theme.textSecondary, i == 0);
                hTime.setGravity(Gravity.CENTER);
                hTime.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                hTime.setSingleLine(true);

                WeatherIconView icon = new WeatherIconView(this, hp.weatherCode, hp.isDay, theme.isLight, tileColor);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(28), dp(28));
                iconLp.gravity = Gravity.CENTER_HORIZONTAL;
                iconLp.topMargin = dp(6);
                iconLp.bottomMargin = dp(6);

                TextView hTemp = makeText(formatTemp(hp.temperatureC), 15f, theme.textPrimary, true);
                hTemp.setGravity(Gravity.CENTER);
                hTemp.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                hTemp.setSingleLine(true);

                String probTxt = hp.precipProb > 0 ? hp.precipProb + "%" : "";
                TextView hProb = makeText(probTxt, 11f, 0xFF64B5F6, false);
                hProb.setGravity(Gravity.CENTER);
                hProb.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                hProb.setSingleLine(true);
                hProb.setPadding(0, dp(3), 0, 0);
                if (probTxt.isEmpty()) {
                    hProb.setVisibility(View.GONE);
                }

                item.addView(hTime, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                item.addView(icon, iconLp);
                item.addView(hTemp, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                item.addView(hProb, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                hourTiles.add(item);

                item.setOnClickListener(v -> {
                    selectedHourIndex = (selectedHourIndex == idx) ? -1 : idx;
                    for (int j = 0; j < hourTiles.size(); j++) {
                        boolean hl = (selectedHourIndex == j) || (selectedHourIndex < 0 && j == 0);
                        hourTiles.get(j).setBackground(makeRoundedBg(hl ? theme.activeTileBg : theme.cardBg, 18, theme.divider));
                    }
                    updateHourDetailBox(hourDetailBox, bundle.hourly);
                });
                strip.addView(item, ilp);
            }
            hsv.addView(strip);
            LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hsvLp.bottomMargin = dp(6);
            rootContent.addView(hsv, hsvLp);
            rootContent.addView(hourDetailBox, hdbLp);
            updateHourDetailBox(hourDetailBox, bundle.hourly);

            View gap = new View(this);
            rootContent.addView(gap, new LinearLayout.LayoutParams(1, dp(8)));
        }

        // 6. 7-DAY / 14-DAY FORECAST (BELOW!) — Tap any day to expand inline details
        if (!bundle.daily.isEmpty()) {
            String forecastTitle = (showExtendedForecast && bundle.daily.size() > 7)
                    ? bundle.daily.size() + "-day forecast"
                    : "7-day forecast";
            addSectionHeader(forecastTitle);
            LinearLayout forecastCard = makeCard(theme.cardBg);
            populateForecastCard(forecastCard, bundle);
            rootContent.addView(forecastCard);
        }

        // 7. ATMOSPHERE & SOLAR PHYSICS (Solar irradiance, CAPE, VPD, Elevation, Air density, Absolute humidity)
        double airDensity = WeatherModels.computeAirDensityKgM3(
                !Double.isNaN(cw.surfacePressureHpa) ? cw.surfacePressureHpa : cw.pressureMslHpa,
                cw.temperatureC
        );
        double absHumidity = WeatherModels.computeAbsoluteHumidityGm3(cw.temperatureC, cw.humidityPercent);
        double vpdKpa = !Double.isNaN(cw.vpdKpa)
                ? cw.vpdKpa
                : WeatherModels.computeVpdKpa(cw.temperatureC, cw.humidityPercent);
        boolean hasAtmo = !Double.isNaN(cw.solarRadiationWm2) || !Double.isNaN(cw.capeJkg)
                || !Double.isNaN(vpdKpa) || !Double.isNaN(cw.elevationM) || !Double.isNaN(airDensity);
        if (hasAtmo) {
            addSectionHeader("Atmosphere & solar");
            LinearLayout atmoCard = makeCard(theme.cardBg);
            atmoCard.setPadding(dp(12), dp(12), dp(12), dp(12));

            String solVal = Double.isNaN(cw.solarRadiationWm2)
                    ? "—"
                    : String.format(Locale.US, "%.0f W/m²", cw.solarRadiationWm2);
            String solSub = WeatherModels.solarCategory(cw.solarRadiationWm2);

            String capeVal = Double.isNaN(cw.capeJkg)
                    ? "—"
                    : String.format(Locale.US, "%.0f J/kg", cw.capeJkg);
            String capeSub = WeatherModels.capeCategory(cw.capeJkg);

            String vpdVal = Double.isNaN(vpdKpa)
                    ? (Double.isNaN(absHumidity) ? "—" : String.format(Locale.US, "%.1f g/m³", absHumidity))
                    : String.format(Locale.US, "%.2f kPa", vpdKpa);
            String absHumPart = Double.isNaN(absHumidity) ? "" : String.format(Locale.US, "Abs %.1f g/m³", absHumidity);
            String vpdSub = joinParts(" · ", WeatherModels.vpdCategory(vpdKpa), absHumPart);

            String elevVal = Double.isNaN(cw.elevationM)
                    ? (Double.isNaN(airDensity) ? "—" : String.format(Locale.US, "%.2f kg/m³", airDensity))
                    : (visUnit == VisUnit.MI
                        ? String.format(Locale.US, "%.0f ft", cw.elevationM * 3.28084)
                        : String.format(Locale.US, "%.0f m", cw.elevationM));
            String elevSub = Double.isNaN(airDensity) ? "" : String.format(Locale.US, "Air %.2f kg/m³", airDensity);

            float solFrac = Double.isNaN(cw.solarRadiationWm2) ? -1f : (float) (cw.solarRadiationWm2 / 1000.0);
            float capeFrac = Double.isNaN(cw.capeJkg) ? -1f : (float) (cw.capeJkg / 2500.0);
            float vpdFrac = Double.isNaN(vpdKpa) ? -1f : (float) (vpdKpa / 2.0);
            addMetricRow(atmoCard,
                    "Solar irradiance", solVal, solSub,
                    new MetricGlyphView(this, Kind.SOLAR, solFrac, theme.isLight, theme.divider),
                    "Storm energy (CAPE)", capeVal, capeSub,
                    new MetricGlyphView(this, Kind.STORM, capeFrac, theme.isLight, theme.divider),
                    8);
            addMetricRow(atmoCard,
                    "Dryness (VPD)", vpdVal, vpdSub,
                    new MetricGlyphView(this, Kind.VPD, vpdFrac, theme.isLight, theme.divider),
                    "Elevation", elevVal, elevSub,
                    new MetricGlyphView(this, Kind.ELEVATION, 0.5f, theme.isLight, theme.divider),
                    0);
            rootContent.addView(atmoCard);
        }

        StringBuilder footerText = new StringBuilder();
        if (theme.mode == ThemeMode.AMOLED) {
            footerText.append("AMOLED Black · ");
        } else if (theme.mode == ThemeMode.LIGHT) {
            footerText.append("Light Theme · ");
        } else if (theme.isMonetActive) {
            footerText.append("Monet Dynamic Theme · ");
        }
        String modelLbl = !TextUtils.isEmpty(bundle.modelLabel) ? bundle.modelLabel : weatherModel.displayName;
        footerText.append("Open-Meteo (").append(modelLbl).append(") · CAMS · GeoNames & OSM");
        TextView footer = makeText(footerText.toString(), 11.5f, theme.textSecondary, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(8), dp(8), dp(8), dp(8));
        rootContent.addView(footer);
    }

    private void updateHourDetailBox(LinearLayout box, List<HourlyPoint> hourly) {
        box.removeAllViews();
        if (selectedHourIndex < 0 || selectedHourIndex >= hourly.size()) {
            box.setVisibility(View.GONE);
            return;
        }
        HourlyPoint hp = hourly.get(selectedHourIndex);
        box.setVisibility(View.VISIBLE);

        String timeStr = selectedHourIndex == 0 ? "Now" : formatClock(hp.timeIso);
        String header = timeStr + "  ·  " + WeatherModels.weatherCodeLabel(hp.weatherCode)
                + "  ·  " + formatTemp(hp.temperatureC);
        box.addView(makeText(header, 13.5f, theme.textPrimary, true));

        List<String> parts = new ArrayList<>();
        if (!Double.isNaN(hp.apparentTempC)) {
            parts.add("Feels like " + formatTemp(hp.apparentTempC));
        }
        if (hp.humidityPercent >= 0) {
            parts.add("Humidity " + hp.humidityPercent + "%");
        }
        if (!Double.isNaN(hp.windSpeedKmh)) {
            String wStr = "Wind " + WeatherModels.formatWind(hp.windSpeedKmh, windUnit);
            if (!Double.isNaN(hp.windGustsKmh) && hp.windGustsKmh > hp.windSpeedKmh + 5.0) {
                wStr += " (gusts " + WeatherModels.formatWind(hp.windGustsKmh, windUnit) + ")";
            }
            parts.add(wStr);
        }
        if (hp.cloudCoverPercent >= 0) {
            parts.add("Clouds " + hp.cloudCoverPercent + "%");
        }
        if (hp.precipProb >= 0) {
            String pStr = "Rain " + hp.precipProb + "%";
            if (!Double.isNaN(hp.precipitationMm) && hp.precipitationMm > 0.0) {
                pStr += " (" + WeatherModels.formatPrecip(hp.precipitationMm, precipUnit) + ")";
            }
            parts.add(pStr);
        }
        if (!Double.isNaN(hp.uvIndex)) {
            parts.add(String.format(Locale.US, "UV %.1f", hp.uvIndex));
        }
        if (!Double.isNaN(hp.temperatureC) && hp.temperatureC <= 8.0 && !Double.isNaN(hp.freezingLevelM)) {
            String fl = visUnit == VisUnit.MI
                    ? String.format(Locale.US, "Freeze %.0f ft", hp.freezingLevelM * 3.28084)
                    : String.format(Locale.US, "Freeze %.0f m", hp.freezingLevelM);
            parts.add(fl);
        }
        if (!parts.isEmpty()) {
            TextView sub = makeText(TextUtils.join("  ·  ", parts), 12f, theme.textSecondary, false);
            sub.setPadding(0, dp(4), 0, 0);
            box.addView(sub);
        }
    }

    private void populateForecastCard(LinearLayout forecastCard, WeatherBundle bundle) {
        forecastCard.removeAllViews();

        int visibleCount = Math.min(showExtendedForecast ? 14 : 7, bundle.daily.size());
        double weekMin = Double.MAX_VALUE;
        double weekMax = -Double.MAX_VALUE;
        for (int i = 0; i < visibleCount; i++) {
            DailyForecast df = bundle.daily.get(i);
            if (!Double.isNaN(df.minTempC)) weekMin = Math.min(weekMin, df.minTempC);
            if (!Double.isNaN(df.maxTempC)) weekMax = Math.max(weekMax, df.maxTempC);
        }
        double span = Math.max(1.0, weekMax - weekMin);

        for (int i = 0; i < visibleCount; i++) {
            final int dayIdx = i;
            DailyForecast df = bundle.daily.get(i);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(4), dp(10), dp(4), dp(10));

            TextView dayTv = makeText(i == 0 ? "Today" : formatDayName(df.dateIso), 14.5f, theme.textPrimary, i == 0);
            row.addView(dayTv, new LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT));

            WeatherIconView icon = new WeatherIconView(this, df.weatherCode, true, theme.isLight, theme.cardBg);
            row.addView(icon, new LinearLayout.LayoutParams(dp(26), dp(26)));

            String probTxt = df.precipProbMax >= 10 ? df.precipProbMax + "%" : "";
            TextView probTv = makeText(probTxt, 12f, 0xFF64B5F6, false);
            probTv.setGravity(Gravity.CENTER);
            row.addView(probTv, new LinearLayout.LayoutParams(dp(38), ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView minTv = makeText(formatTemp(df.minTempC), 14f, theme.textSecondary, false);
            minTv.setGravity(Gravity.END);
            row.addView(minTv, new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT));

            float sFrac = Double.isNaN(df.minTempC) ? 0f : (float) ((df.minTempC - weekMin) / span);
            float eFrac = Double.isNaN(df.maxTempC) ? 1f : (float) ((df.maxTempC - weekMin) / span);
            TempRangeBarView bar = new TempRangeBarView(this, sFrac, eFrac, theme.barTrack);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(0, dp(6), 1f);
            barLp.setMarginStart(dp(10));
            barLp.setMarginEnd(dp(10));
            row.addView(bar, barLp);

            TextView maxTv = makeText(formatTemp(df.maxTempC), 14.5f, theme.textPrimary, true);
            maxTv.setGravity(Gravity.END);
            row.addView(maxTv, new LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT));

            row.setOnClickListener(v -> {
                expandedForecastDay = (expandedForecastDay == dayIdx) ? -1 : dayIdx;
                populateForecastCard(forecastCard, bundle);
            });
            forecastCard.addView(row);

            if (expandedForecastDay == i) {
                LinearLayout detail = new LinearLayout(this);
                detail.setOrientation(LinearLayout.VERTICAL);
                detail.setPadding(dp(12), dp(8), dp(12), dp(10));
                detail.setBackground(makeRoundedBg(theme.tileBg, 14));

                String dateLabel = formatFullDate(df.dateIso);
                String cond = (!TextUtils.isEmpty(dateLabel) ? dateLabel + " · " : "")
                        + WeatherModels.weatherCodeLabel(df.weatherCode);
                String rainStr = df.precipProbMax >= 0 ? " · Rain " + df.precipProbMax + "%" : "";
                String rainSumStr = (!Double.isNaN(df.precipitationSumMm) && df.precipitationSumMm > 0.0)
                        ? (" (" + WeatherModels.formatPrecip(df.precipitationSumMm, precipUnit) + ")") : "";
                String snowStr = (!Double.isNaN(df.snowfallSumCm) && df.snowfallSumCm > 0.0)
                        ? String.format(Locale.US, " · Snow %.1f cm", df.snowfallSumCm) : "";
                String windStr = !Double.isNaN(df.windSpeedMaxKmh)
                        ? " · Wind " + WeatherModels.formatWind(df.windSpeedMaxKmh, windUnit) : "";
                String uvStr = !Double.isNaN(df.uvIndexMax)
                        ? String.format(Locale.US, " · Max UV %.0f", df.uvIndexMax) : "";
                detail.addView(makeText(cond + rainStr + rainSumStr + snowStr + windStr + uvStr, 12.5f, theme.textPrimary, true));

                String daylight = formatDaylightDuration(df.sunriseIso, df.sunsetIso);
                String sunHrs = (!Double.isNaN(df.sunshineDurationSec) && df.sunshineDurationSec >= 0)
                        ? String.format(Locale.US, " · %.1fh sun", df.sunshineDurationSec / 3600.0) : "";
                String rainHrs = (!Double.isNaN(df.precipitationHours) && df.precipitationHours > 0.0)
                        ? String.format(Locale.US, " · %.0fh rain", df.precipitationHours) : "";
                String sunInfo = "Sunrise " + formatClock(df.sunriseIso)
                        + "  ·  Sunset " + formatClock(df.sunsetIso)
                        + (!TextUtils.isEmpty(daylight) ? "  ·  " + daylight : "")
                        + sunHrs + rainHrs;
                TextView sunTv = makeText(sunInfo, 12f, theme.textSecondary, false);
                sunTv.setPadding(0, dp(3), 0, 0);
                detail.addView(sunTv);

                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dlp.bottomMargin = dp(6);
                forecastCard.addView(detail, dlp);
            }
        }

        if (bundle.daily.size() > 7) {
            TextView toggleMore = makeText(
                    showExtendedForecast ? "Show 7-day forecast ▲" : "Show " + bundle.daily.size() + "-day forecast ▼",
                    12.5f, theme.accentText, true
            );
            toggleMore.setGravity(Gravity.CENTER);
            toggleMore.setPadding(dp(8), dp(10), dp(8), dp(4));
            toggleMore.setOnClickListener(v -> {
                showExtendedForecast = !showExtendedForecast;
                expandedForecastDay = -1;
                renderWeather(bundle);
            });
            forecastCard.addView(toggleMore);
        }
    }

    private void addMetricRow(
            LinearLayout parent,
            String label1, String val1, String sub1, View accessory1,
            String label2, String val2, String sub2, View accessory2,
            int bottomPadDp
    ) {
        parent.addView(makeTwoTileRow(
                makeMetricTile(label1, val1, sub1, accessory1),
                makeMetricTile(label2, val2, sub2, accessory2),
                bottomPadDp
        ));
    }

    /**
     * Two equal-width columns that measure naturally as WRAP_CONTENT and equalize
     * height to the taller tile (avoiding LinearLayout's MATCH_PARENT-in-WRAP_CONTENT collapse).
     */
    private LinearLayout makeTwoTileRow(View leftTile, View rightTile, int bottomPadDp) {
        LinearLayout row = new LinearLayout(this) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                if (getChildCount() != 2) return;
                View c0 = getChildAt(0);
                View c1 = getChildAt(1);
                int h0 = c0.getMeasuredHeight();
                int h1 = c1.getMeasuredHeight();
                int maxH = Math.max(h0, h1);
                if (maxH <= 0) return;
                if (h0 != maxH) {
                    c0.measure(
                            MeasureSpec.makeMeasureSpec(c0.getMeasuredWidth(), MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.EXACTLY)
                    );
                }
                if (h1 != maxH) {
                    c1.measure(
                            MeasureSpec.makeMeasureSpec(c1.getMeasuredWidth(), MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.EXACTLY)
                    );
                }
                setMeasuredDimension(
                        getMeasuredWidth(),
                        resolveSize(Math.max(getSuggestedMinimumHeight(), maxH + getPaddingTop() + getPaddingBottom()), heightMeasureSpec)
                );
            }
        };
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        row.setPadding(0, 0, 0, dp(bottomPadDp));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(dp(10));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(leftTile, lp1);
        row.addView(rightTile, lp2);
        return row;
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
        float valSize = (value != null && value.length() > 11) ? 14.5f : 16f;
        TextView valTv = makeText(value, valSize, theme.textPrimary, true);
        valTv.setMaxLines(1);
        valTv.setEllipsize(TextUtils.TruncateAt.END);
        valTv.setPadding(0, dp(3), 0, 0);
        textCol.addView(valTv);
        headerRow.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (accessory != null) {
            LinearLayout.LayoutParams accLp = new LinearLayout.LayoutParams(dp(34), dp(34));
            accLp.setMarginStart(dp(6));
            headerRow.addView(accessory, accLp);
        }
        tile.addView(headerRow);

        if (!TextUtils.isEmpty(sub)) {
            TextView subTv = makeText(sub, 11.5f, theme.textSecondary, false);
            subTv.setPadding(0, dp(3), 0, 0);
            tile.addView(subTv);
        }
        return tile;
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

    private String formatDaylightDuration(String sunriseIso, String sunsetIso) {
        int srMin = parseMinutes(sunriseIso);
        int ssMin = parseMinutes(sunsetIso);
        if (srMin < 0 || ssMin <= srMin) return "";
        int total = ssMin - srMin;
        return (total / 60) + "h " + (total % 60) + "m daylight";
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

    private boolean hasInternetConnection() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            Network nw = cm.getActiveNetwork();
            if (nw == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(nw);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) {
            return true;
        }
    }

    private boolean isDataStale(WeatherBundle bundle) {
        if (bundle == null) return false;
        if (bundle.fromCache || bundle.fetchedAtMillis <= 0L) return true;
        return (System.currentTimeMillis() - bundle.fetchedAtMillis) >= STALE_THRESHOLD_MS;
    }

    private static boolean isNetworkException(Throwable t) {
        Throwable cur = t;
        int depth = 0;
        while (cur != null && depth < 6) {
            if (cur instanceof UnknownHostException
                    || cur instanceof ConnectException
                    || cur instanceof NoRouteToHostException
                    || cur instanceof SocketTimeoutException) {
                return true;
            }
            cur = cur.getCause();
            depth++;
        }
        return false;
    }

    private void notifyOfflineAndStaleIfNeeded(boolean networkDown) {
        if (networkDown) {
            Toast.makeText(this, "No internet connection", Toast.LENGTH_SHORT).show();
        }
        if (currentBundle != null && isDataStale(currentBundle)) {
            Toast.makeText(this, "Swipe/pull down refresh", Toast.LENGTH_SHORT).show();
        }
    }

    private void fetchWeatherAsync(PlaceLocation place, boolean silentRefreshing) {
        if (place == null) {
            if (pullRefreshLayout != null) pullRefreshLayout.setRefreshing(false);
            return;
        }
        activePlace = place;

        if (!hasInternetConnection()) {
            if (pullRefreshLayout != null) pullRefreshLayout.setRefreshing(false);
            notifyOfflineAndStaleIfNeeded(true);
            if (currentBundle != null) {
                showStatus("No internet connection · Showing saved weather");
            } else {
                showStatus("No internet connection · Swipe down to retry");
            }
            return;
        }

        showStatus(silentRefreshing ? "Refreshing forecast…" : "Fetching the forecast…");
        final int token = ++activeFetchToken;

        executor.execute(() -> {
            if (isFinishing() || isDestroyed() || token != activeFetchToken) return;
            try {
                WeatherBundle fresh = repository.fetchWeather(place);
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed() || token != activeFetchToken) return;
                    if (pullRefreshLayout != null) pullRefreshLayout.setRefreshing(false);
                    currentBundle = fresh;
                    activePlace = fresh.location;
                    selectedHourIndex = -1;
                    showStatus("");
                    renderWeather(fresh);
                    WeatherWidgetProvider.updateAllWidgets(this);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed() || token != activeFetchToken) return;
                    if (pullRefreshLayout != null) pullRefreshLayout.setRefreshing(false);
                    boolean netDown = !hasInternetConnection() || isNetworkException(e);
                    notifyOfflineAndStaleIfNeeded(netDown);
                    if (currentBundle != null) {
                        showStatus("Update failed. Showing saved weather.");
                    } else {
                        showStatus("Weather is unavailable. Swipe down to try again.");
                    }
                });
            }
        });
    }

    private void showOptionsDialog() {
        List<String> labels = new ArrayList<>();
        labels.add("Use current location");
        labels.add("Theme: " + themeMode.label);
        labels.add("Forecast model: " + weatherModel.displayName);
        labels.add("Units & time format");
        if (currentBundle != null) {
            labels.add("Share weather summary");
        }
        List<PlaceLocation> recents = repository.getRecentPlaces();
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
                        requestLocationOrPrompt();
                    } else if (choice.startsWith("Theme:")) {
                        showThemePicker();
                    } else if (choice.startsWith("Forecast model:")) {
                        showModelPicker();
                    } else if (choice.startsWith("Units & time")) {
                        showUnitsDialog();
                    } else if (choice.startsWith("Share weather")) {
                        shareWeatherSummary();
                    } else if (choice.startsWith("Manage saved")) {
                        showManagePlacesDialog();
                    } else if (choice.startsWith("About")) {
                        showAboutCacheDialog();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showThemePicker() {
        final ThemeMode[] modes = ThemeMode.values();
        CharSequence[] labels = new CharSequence[modes.length];
        int checked = 0;
        for (int i = 0; i < modes.length; i++) {
            labels[i] = modes[i].label;
            if (modes[i] == themeMode) checked = i;
        }
        newDialogBuilder()
                .setTitle("App theme")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    themeMode = modes[which];
                    repository.setThemeMode(themeMode);
                    theme = MonetTheme.resolve(this, themeMode);
                    applyThemeShell();
                    WeatherWidgetProvider.updateAllWidgets(this);
                    d.dismiss();
                    if (currentBundle != null) {
                        renderWeather(currentBundle);
                    } else {
                        renderEmptyWelcome();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showModelPicker() {
        final WeatherModel[] models = WeatherModel.values();
        CharSequence[] labels = new CharSequence[models.length];
        int checked = 0;
        for (int i = 0; i < models.length; i++) {
            labels[i] = models[i].displayName;
            if (models[i] == weatherModel) checked = i;
        }
        newDialogBuilder()
                .setTitle("Weather forecast model")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    weatherModel = models[which];
                    repository.setWeatherModel(weatherModel);
                    d.dismiss();
                    if (activePlace != null) {
                        fetchWeatherAsync(activePlace, false);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showUnitsDialog() {
        String[] items = new String[]{
                "Temperature: " + (useFahrenheit ? "Fahrenheit (°F)" : "Celsius (°C)"),
                "Wind speed: " + windUnit.label,
                "Precipitation: " + precipUnit.label,
                "Visibility: " + visUnit.label,
                "Pressure: " + pressUnit.label,
                "Time format: " + (use12Hour ? "12-hour (AM/PM)" : "24-hour"),
                "Preset: All Metric (°C, km/h, mm, km, hPa)",
                "Preset: All Imperial (°F, mph, in, mi, inHg)"
        };
        newDialogBuilder()
                .setTitle("Units & time format")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            toggleUnits();
                            break;
                        case 1:
                            showWindUnitPicker();
                            break;
                        case 2:
                            precipUnit = (precipUnit == PrecipUnit.MM) ? PrecipUnit.IN : PrecipUnit.MM;
                            repository.setPrecipUnit(precipUnit);
                            if (currentBundle != null) renderWeather(currentBundle);
                            break;
                        case 3:
                            visUnit = (visUnit == VisUnit.KM) ? VisUnit.MI : VisUnit.KM;
                            repository.setVisUnit(visUnit);
                            if (currentBundle != null) renderWeather(currentBundle);
                            break;
                        case 4:
                            showPressUnitPicker();
                            break;
                        case 5:
                            use12Hour = !use12Hour;
                            repository.setUse12Hour(use12Hour);
                            WeatherWidgetProvider.updateAllWidgets(this);
                            if (currentBundle != null) renderWeather(currentBundle);
                            break;
                        case 6:
                            applyUnitPreset(false);
                            break;
                        case 7:
                            applyUnitPreset(true);
                            break;
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void applyUnitPreset(boolean imperial) {
        useFahrenheit = imperial;
        windUnit = imperial ? WindUnit.MPH : WindUnit.KMH;
        precipUnit = imperial ? PrecipUnit.IN : PrecipUnit.MM;
        visUnit = imperial ? VisUnit.MI : VisUnit.KM;
        pressUnit = imperial ? PressUnit.INHG : PressUnit.HPA;
        repository.setUseFahrenheit(useFahrenheit);
        repository.setWindUnit(windUnit);
        repository.setPrecipUnit(precipUnit);
        repository.setVisUnit(visUnit);
        repository.setPressUnit(pressUnit);
        unitButton.setText(useFahrenheit ? "°F" : "°C");
        WeatherWidgetProvider.updateAllWidgets(this);
        if (currentBundle != null) renderWeather(currentBundle);
    }

    private void showWindUnitPicker() {
        final WindUnit[] units = WindUnit.values();
        CharSequence[] labels = new CharSequence[units.length];
        int checked = 0;
        for (int i = 0; i < units.length; i++) {
            labels[i] = units[i].label;
            if (units[i] == windUnit) checked = i;
        }
        newDialogBuilder()
                .setTitle("Wind speed unit")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    windUnit = units[which];
                    repository.setWindUnit(windUnit);
                    d.dismiss();
                    if (currentBundle != null) renderWeather(currentBundle);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPressUnitPicker() {
        final PressUnit[] units = PressUnit.values();
        CharSequence[] labels = new CharSequence[units.length];
        int checked = 0;
        for (int i = 0; i < units.length; i++) {
            labels[i] = units[i].label;
            if (units[i] == pressUnit) checked = i;
        }
        newDialogBuilder()
                .setTitle("Pressure unit")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    pressUnit = units[which];
                    repository.setPressUnit(pressUnit);
                    d.dismiss();
                    if (currentBundle != null) renderWeather(currentBundle);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAboutCacheDialog() {
        int savedCount = repository.getRecentPlaces().size();
        StringBuilder sb = new StringBuilder();
        sb.append("Sky Index v1.6\n");
        sb.append("Zero-dependency open-source weather app.\n\n");
        sb.append("Theme: ").append(themeMode.label).append("\n");
        sb.append("Model: ").append(weatherModel.displayName).append("\n");
        sb.append("Saved places: ").append(savedCount).append("\n");
        if (currentBundle != null && currentBundle.fetchedAtMillis > 0L) {
            String fetched = fmtMeta24.format(new Date(currentBundle.fetchedAtMillis));
            sb.append("Last fetch: ").append(fetched).append("\n");
        }
        sb.append("\nData: Open-Meteo Forecast, CAMS Air Quality, GeoNames & OpenStreetMap (Photon).");

        newDialogBuilder()
                .setTitle("About & cache")
                .setMessage(sb.toString())
                .setNeutralButton("Clear cache", (d, w) -> {
                    repository.clearWeatherCache();
                    Toast.makeText(this, "Weather cache cleared", Toast.LENGTH_SHORT).show();
                    if (activePlace != null) {
                        fetchWeatherAsync(activePlace, false);
                    }
                })
                .setPositiveButton("OK", null)
                .show();
    }

    private void cycleSavedPlace(List<PlaceLocation> recents, PlaceLocation current, int direction) {
        if (recents == null || recents.size() <= 1 || current == null) return;
        int curIdx = -1;
        for (int i = 0; i < recents.size(); i++) {
            if (WeatherRepository.isSamePlace(recents.get(i), current)) {
                curIdx = i;
                break;
            }
        }
        if (curIdx < 0) curIdx = 0;
        int nextIdx = (curIdx + direction + recents.size()) % recents.size();
        switchToPlace(recents.get(nextIdx));
    }

    private void showManagePlacesDialog() {
        List<PlaceLocation> recents = repository.getRecentPlaces();
        if (recents.isEmpty()) {
            Toast.makeText(this, "No saved places yet", Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence[] labels = new CharSequence[recents.size()];
        for (int i = 0; i < recents.size(); i++) {
            PlaceLocation p = recents.get(i);
            String tag = (activePlace != null && WeatherRepository.isSamePlace(p, activePlace)) ? " (Active)" : "";
            PlaceSummary cached = repository.loadCachedSummaryForPlace(p);
            String wx = "";
            if (cached != null && !Double.isNaN(cached.temperatureC)) {
                wx = " · " + formatTemp(cached.temperatureC)
                        + " " + WeatherModels.weatherCodeLabel(cached.weatherCode);
            }
            String base = TextUtils.isEmpty(p.subtitle) ? p.name : (p.name + ", " + p.subtitle);
            labels[i] = base + wx + tag;
        }
        newDialogBuilder()
                .setTitle("Saved places (tap to switch)")
                .setItems(labels, (d, which) -> switchToPlace(recents.get(which)))
                .setNeutralButton("Remove inactive", (d, w) -> {
                    for (PlaceLocation p : recents) {
                        if (activePlace == null || !WeatherRepository.isSamePlace(p, activePlace)) {
                            repository.removeRecentPlace(p);
                        }
                    }
                    if (currentBundle != null) renderWeather(currentBundle);
                    Toast.makeText(this, "Cleared inactive saved places", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void shareWeatherSummary() {
        if (currentBundle == null || currentBundle.location == null) return;
        CurrentWeather cw = currentBundle.current;
        StringBuilder sb = new StringBuilder();
        sb.append(currentBundle.location.name);
        if (!TextUtils.isEmpty(currentBundle.location.subtitle)) {
            sb.append(" (").append(currentBundle.location.subtitle).append(")");
        }
        sb.append("\n");
        sb.append(formatTemp(cw.temperatureC))
                .append(" · ").append(WeatherModels.weatherCodeLabel(cw.weatherCode))
                .append(" (Feels like ").append(formatTemp(cw.apparentTempC)).append(")\n");
        sb.append("H ").append(formatTemp(cw.todayMaxC))
                .append(" / L ").append(formatTemp(cw.todayMinC));
        if (cw.humidityPercent >= 0) {
            sb.append(" · Humidity ").append(cw.humidityPercent).append("%");
        }
        if (!Double.isNaN(cw.windSpeedKmh)) {
            sb.append(" · Wind ").append(WeatherModels.formatWind(cw.windSpeedKmh, windUnit));
        }
        if (currentBundle.airQuality.usAqi >= 0) {
            sb.append("\nAir Quality: ").append(currentBundle.airQuality.usAqi)
                    .append(" US AQI (").append(WeatherModels.aqiCategory(currentBundle.airQuality.usAqi)).append(")");
        }
        sb.append("\n").append(formatUpdatedLabel(currentBundle));

        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Weather for " + currentBundle.location.name);
        shareIntent.putExtra(Intent.EXTRA_TEXT, sb.toString());
        try {
            startActivity(Intent.createChooser(shareIntent, "Share weather"));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No app available to share", Toast.LENGTH_SHORT).show();
        }
    }

    private void showPlaceDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14), dp(20), dp(6));

        TextView hint = makeText(
                "Add a state to narrow your search. You can also enter latitude, longitude.",
                13f, theme.textSecondary, false
        );
        box.addView(hint);

        EditText input = new EditText(this);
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

        ScrollView dialogScroll = new ScrollView(this);
        dialogScroll.addView(box);

        AlertDialog dialog = newDialogBuilder()
                .setTitle("Find a place")
                .setView(dialogScroll)
                .setPositiveButton("Search", (d, w) -> handlePlaceQuery(input.getText().toString().trim()))
                .setNeutralButton("Use my location", (d, w) -> requestLocationOrPrompt())
                .setNegativeButton("Cancel", null)
                .create();

        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                dialog.dismiss();
                handlePlaceQuery(input.getText().toString().trim());
                return true;
            }
            return false;
        });

        List<PlaceLocation> recents = repository.getRecentPlaces();
        if (!recents.isEmpty()) {
            TextView recLabel = makeText("Saved places", 12f, theme.textSecondary, true);
            recLabel.setPadding(0, dp(14), 0, dp(6));
            box.addView(recLabel);
            for (PlaceLocation p : recents) {
                PlaceSummary cached = repository.loadCachedSummaryForPlace(p);
                String wx = (cached != null && !Double.isNaN(cached.temperatureC))
                        ? (" · " + formatTemp(cached.temperatureC))
                        : "";
                String label = (TextUtils.isEmpty(p.subtitle) ? p.name : (p.name + " · " + p.subtitle)) + wx;
                TextView row = makeText(label, 13.5f, theme.textPrimary, false);
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setMaxLines(1);
                row.setEllipsize(TextUtils.TruncateAt.END);
                row.setOnClickListener(v -> {
                    dialog.dismiss();
                    switchToPlace(p);
                });
                box.addView(row);
            }
        }

        dialog.show();
    }

    private void switchToPlace(PlaceLocation place) {
        if (place == null) return;
        previewSceneIndex = -1;
        expandedForecastDay = -1;
        selectedHourIndex = -1;
        WeatherBundle cached = repository.loadCachedWeatherForPlace(place);
        if (cached != null) {
            currentBundle = cached;
            activePlace = place;
            renderWeather(cached);
            fetchWeatherAsync(place, true);
        } else {
            fetchWeatherAsync(place, false);
        }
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
                    selectedHourIndex = -1;
                    fetchWeatherAsync(new PlaceLocation("Pinned location",
                            String.format(Locale.US, "%.4f, %.4f", lat, lon), lat, lon, false), false);
                    return;
                } catch (NumberFormatException ignored) {
                }
            }
        }

        if (!hasInternetConnection()) {
            Toast.makeText(this, "No internet connection", Toast.LENGTH_SHORT).show();
            return;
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
                    newDialogBuilder()
                            .setTitle("Matching places")
                            .setItems(labels, (dialog, which) -> {
                                previewSceneIndex = -1;
                                expandedForecastDay = -1;
                                selectedHourIndex = -1;
                                fetchWeatherAsync(matches.get(which), false);
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    showStatus("");
                    if (!hasInternetConnection() || isNetworkException(e)) {
                        Toast.makeText(this, "No internet connection", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this,
                                "Place search is unavailable. Try your current location or coordinates.",
                                Toast.LENGTH_LONG).show();
                    }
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
            locationTimeoutRunnable = () -> {
                if (isFinishing() || isDestroyed()) return;
                cancelPendingLocation();
                showStatus("Location timed out. Search for a place or swipe down to retry.");
            };
            mainHandler.postDelayed(locationTimeoutRunnable, 15_000L);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationCancelSignal = new CancellationSignal();
                lm.getCurrentLocation(provider, locationCancelSignal, getMainExecutor(), loc -> {
                    if (isFinishing() || isDestroyed()) return;
                    cancelPendingLocation();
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
            cancelPendingLocation();
            showStatus("Couldn’t get a recent location. Try again or search for a place.");
        }
    }

    private void onDeviceLocationFound(Location loc) {
        previewSceneIndex = -1;
        expandedForecastDay = -1;
        selectedHourIndex = -1;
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
        if (locationTimeoutRunnable != null) {
            mainHandler.removeCallbacks(locationTimeoutRunnable);
            locationTimeoutRunnable = null;
        }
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

    private void updateHeroViewportAnimation() {
        boolean visible = true;
        if (scrollView != null && heroContainerRef != null && heroContainerRef.getBottom() > 0) {
            visible = scrollView.getScrollY() < heroContainerRef.getBottom();
        }
        if (heroAnimView != null) heroAnimView.setViewportVisible(visible);
        if (heroEmblemView != null) heroEmblemView.setViewportVisible(visible);
    }

    private AlertDialog.Builder newDialogBuilder() {
        int resId = (theme != null && theme.isLight)
                ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Dialog_Alert;
        return new AlertDialog.Builder(this, resId);
    }

    private String formatTemp(double tempC) {
        if (Double.isNaN(tempC)) return "—";
        double v = useFahrenheit ? (tempC * 9.0 / 5.0 + 32.0) : tempC;
        return Math.round(v) + "°";
    }

    private String formatClock(String iso) {
        if (iso == null || iso.length() < 16) return "—";
        if (!use12Hour) {
            return iso.substring(11, 16);
        }
        try {
            int h = Integer.parseInt(iso.substring(11, 13));
            String min = iso.substring(14, 16);
            String amPm = h >= 12 ? "PM" : "AM";
            int h12 = h % 12;
            if (h12 == 0) h12 = 12;
            return h12 + ":" + min + " " + amPm;
        } catch (Exception ignored) {
            return iso.substring(11, 16);
        }
    }

    private String formatDayName(String dateIso) {
        if (dateIso == null || dateIso.length() < 10) return "—";
        try {
            Date d = fmtIsoDate.parse(dateIso.substring(0, 10));
            return d != null ? fmtDayName.format(d) : dateIso;
        } catch (Exception e) {
            return dateIso;
        }
    }

    private String formatFullDate(String dateIso) {
        if (dateIso == null || dateIso.length() < 10) return "";
        try {
            Date d = fmtIsoDate.parse(dateIso.substring(0, 10));
            return d != null ? fmtFullDate.format(d) : "";
        } catch (Exception e) {
            return "";
        }
    }

    private String formatUpdatedLabel(WeatherBundle b) {
        String prefix = b.fromCache ? "Saved · " : "As of ";
        SimpleDateFormat metaFmt = use12Hour ? fmtMeta12 : fmtMeta24;
        String iso = b.current.localTimeIso;
        if (iso != null && iso.length() >= 16) {
            try {
                Date d = fmtIsoDateTime.parse(iso.substring(0, 16));
                if (d != null) {
                    return prefix + metaFmt.format(d) + " local";
                }
            } catch (Exception ignored) {
            }
        }
        if (b.fetchedAtMillis > 0L) {
            return prefix + metaFmt.format(new Date(b.fetchedAtMillis));
        }
        return prefix + formatClock(iso) + " local";
    }

    private void addSectionHeader(String title) {
        addSectionHeader(title, null);
    }

    private void addSectionHeader(String title, String trailingBadge) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(4), dp(4), dp(8));

        TextView tv = makeText(title, 15.5f, theme.textPrimary, true);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!TextUtils.isEmpty(trailingBadge)) {
            TextView badge = makeText(trailingBadge, 12.5f, theme.accentText, false);
            row.addView(badge);
        }
        rootContent.addView(row);
    }

    private LinearLayout makeCard(int bgColor) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(makeRoundedBg(bgColor, 22, theme.divider));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);
        return card;
    }

    private String formatYesterdayComparison(double todayMaxC, double yesterdayMaxC) {
        if (Double.isNaN(todayMaxC) || Double.isNaN(yesterdayMaxC)) return "";
        double diffC = todayMaxC - yesterdayMaxC;
        double diff = useFahrenheit ? (diffC * 9.0 / 5.0) : diffC;
        long rounded = Math.round(diff);
        if (rounded == 0) return "";
        if (rounded > 0) return rounded + "° warmer than yesterday";
        return Math.abs(rounded) + "° cooler than yesterday";
    }

    private String formatHourlyRangeBadge(List<HourlyPoint> hourly) {
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (HourlyPoint hp : hourly) {
            if (!Double.isNaN(hp.temperatureC)) {
                min = Math.min(min, hp.temperatureC);
                max = Math.max(max, hp.temperatureC);
            }
        }
        if (min == Double.MAX_VALUE || max == -Double.MAX_VALUE) return "";
        return formatTemp(min) + " – " + formatTemp(max);
    }

    private String formatPollenSummary(AirQuality aq) {
        List<String> items = new ArrayList<>();
        if (!Double.isNaN(aq.pollenGrass) && aq.pollenGrass > 0.0) {
            items.add(String.format(Locale.US, "Grass %.0f", aq.pollenGrass));
        }
        if (!Double.isNaN(aq.pollenBirch) && aq.pollenBirch > 0.0) {
            items.add(String.format(Locale.US, "Birch %.0f", aq.pollenBirch));
        }
        if (!Double.isNaN(aq.pollenAlder) && aq.pollenAlder > 0.0) {
            items.add(String.format(Locale.US, "Alder %.0f", aq.pollenAlder));
        }
        if (!Double.isNaN(aq.pollenRagweed) && aq.pollenRagweed > 0.0) {
            items.add(String.format(Locale.US, "Ragweed %.0f", aq.pollenRagweed));
        }
        if (!Double.isNaN(aq.pollenMugwort) && aq.pollenMugwort > 0.0) {
            items.add(String.format(Locale.US, "Mugwort %.0f", aq.pollenMugwort));
        }
        if (!Double.isNaN(aq.pollenOlive) && aq.pollenOlive > 0.0) {
            items.add(String.format(Locale.US, "Olive %.0f", aq.pollenOlive));
        }
        return TextUtils.join(" · ", items);
    }

    private static String joinParts(String sep, String a, String b) {
        boolean hasA = !TextUtils.isEmpty(a);
        boolean hasB = !TextUtils.isEmpty(b);
        if (hasA && hasB) return a + sep + b;
        if (hasA) return a;
        if (hasB) return b;
        return "";
    }

    private void showAdvisoriesDialog(List<Advisory> advisories) {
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

    private void showAstronomyDialog(MoonInfo moon, SolarDetails solar, CurrentWeather cw, AirQuality aq) {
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
            sb.append("Sunrise: ").append(formatClock(cw.sunriseIso))
                    .append(" (golden hr until ").append(solar.morningGoldenEnd).append(")\n");
        }
        sb.append("Solar noon: ").append(solar.solarNoon);
        if (!Double.isNaN(solar.maxElevationDeg)) {
            sb.append(String.format(Locale.US, " (max %.0f° elevation)", solar.maxElevationDeg));
        }
        sb.append("\n");
        if (!TextUtils.isEmpty(cw.sunsetIso)) {
            sb.append("Sunset: ").append(formatClock(cw.sunsetIso))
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
        return makeRoundedBg(color, radiusDp, 0);
    }

    private GradientDrawable makeRoundedBg(int color, int radiusDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) {
            d.setStroke(Math.max(1, Math.round(0.75f * getResources().getDisplayMetrics().density)), strokeColor);
        }
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private interface OnHeroSwipeListener {
        void onSwipe(int direction);
    }

    private static final class SwipeHeroFrame extends FrameLayout {
        private final OnHeroSwipeListener listener;
        private final int touchSlop;
        private final float swipeThresholdPx;
        private float downX;
        private float downY;
        private boolean draggingHorizontal;

        SwipeHeroFrame(Context context, OnHeroSwipeListener listener) {
            super(context);
            this.listener = listener;
            this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            this.swipeThresholdPx = 48f * context.getResources().getDisplayMetrics().density;
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    draggingHorizontal = false;
                    break;
                case MotionEvent.ACTION_MOVE: {
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                        draggingHorizontal = true;
                        if (getParent() != null) {
                            getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        return true;
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    draggingHorizontal = false;
                    break;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    return draggingHorizontal;
                case MotionEvent.ACTION_UP:
                    if (draggingHorizontal && listener != null) {
                        float dx = ev.getX() - downX;
                        if (Math.abs(dx) >= swipeThresholdPx) {
                            listener.onSwipe(dx < 0 ? 1 : -1);
                        }
                    }
                    draggingHorizontal = false;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    draggingHorizontal = false;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    return true;
            }
            return super.onTouchEvent(ev);
        }
    }
}
