package com.skyindex.weather;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.skyindex.weather.data.WeatherRepository;
import com.skyindex.weather.data.WeatherRepository.PlaceSummary;
import com.skyindex.weather.data.WeatherRepository.SearchCancellation;
import com.skyindex.weather.model.AstronomyCalculator;
import com.skyindex.weather.model.AstronomyCalculator.SolarDetails;
import com.skyindex.weather.model.PlaceSearchHelper;
import com.skyindex.weather.model.PlaceSearchHelper.ParsedQuery;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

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
        boolean isNetworkAvailable();
        ExecutorService getBackgroundExecutor();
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
        final MonetTheme theme = host.getMonetTheme();
        final WeatherRepository repository = host.getRepository();
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final AtomicInteger requestSeq = new AtomicInteger(0);
        final AtomicReference<SearchCancellation> activeCancel = new AtomicReference<>();
        final Runnable[] pendingRunnable = new Runnable[1];

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        FrameLayout outerBackdrop = new FrameLayout(activity);
        outerBackdrop.setPadding(dp(12), dp(14), dp(12), dp(16));
        outerBackdrop.setOnClickListener(v -> dialog.dismiss());

        LinearLayout sheet = new LinearLayout(activity);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(12), dp(12), dp(12), dp(8));
        sheet.setBackground(makeRoundedDrawable(theme.cardBg, 24, theme.divider));
        sheet.setClickable(true);

        // Google-style Pill Search Bar
        LinearLayout searchPill = new LinearLayout(activity);
        searchPill.setOrientation(LinearLayout.HORIZONTAL);
        searchPill.setGravity(Gravity.CENTER_VERTICAL);
        searchPill.setPadding(dp(14), dp(4), dp(8), dp(4));
        searchPill.setBackground(makeRoundedDrawable(theme.tileBg, 26, theme.divider));
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        sheet.addView(searchPill, pillLp);

        SearchIconView searchIcon = new SearchIconView(activity, theme.textSecondary);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        iconLp.setMarginEnd(dp(10));
        searchPill.addView(searchIcon, iconLp);

        final EditText input = new EditText(activity);
        input.setHint("Search city, town, or lat, lon");
        input.setTextColor(theme.textPrimary);
        input.setHintTextColor(theme.textSecondary);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        input.setBackground(null);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setPadding(0, dp(4), dp(6), dp(4));
        searchPill.addView(input, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final ProgressBar spinner = new ProgressBar(activity, null, android.R.attr.progressBarStyleSmall);
        spinner.setVisibility(View.GONE);
        if (spinner.getIndeterminateDrawable() != null) {
            spinner.getIndeterminateDrawable().mutate()
                    .setColorFilter(theme.accentText, PorterDuff.Mode.SRC_IN);
        }
        LinearLayout.LayoutParams spinLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        spinLp.setMarginEnd(dp(4));
        searchPill.addView(spinner, spinLp);

        final TextView clearBtn = new TextView(activity);
        clearBtn.setText("✕");
        clearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        clearBtn.setTextColor(theme.textSecondary);
        clearBtn.setGravity(Gravity.CENTER);
        clearBtn.setVisibility(View.GONE);
        clearBtn.setContentDescription("Clear search");
        searchPill.addView(clearBtn, new LinearLayout.LayoutParams(dp(34), dp(34)));

        final TextView stateMsg = makeText("", 12.5f, theme.textSecondary, false);
        stateMsg.setPadding(dp(8), dp(10), dp(8), dp(6));
        stateMsg.setVisibility(View.GONE);
        sheet.addView(stateMsg);

        final int maxListHeightPx = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.50f);
        final ListView listView = new ListView(activity) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int constrained = MeasureSpec.makeMeasureSpec(maxListHeightPx, MeasureSpec.AT_MOST);
                super.onMeasure(widthMeasureSpec, constrained);
            }
        };
        listView.setDivider(new ColorDrawable(theme.divider));
        listView.setDividerHeight(Math.max(1, Math.round(0.75f * activity.getResources().getDisplayMetrics().density)));
        listView.setVerticalScrollBarEnabled(false);
        LinearLayout.LayoutParams lvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lvLp.topMargin = dp(6);
        sheet.addView(listView, lvLp);

        final PlaceSearchAdapter adapter = new PlaceSearchAdapter(theme);
        listView.setAdapter(adapter);

        final Runnable cancelActiveRequest = () -> {
            if (pendingRunnable[0] != null) {
                mainHandler.removeCallbacks(pendingRunnable[0]);
                pendingRunnable[0] = null;
            }
            requestSeq.incrementAndGet();
            SearchCancellation prev = activeCancel.getAndSet(null);
            if (prev != null) prev.cancel();
        };

        final Runnable showDefaultRows = () -> {
            spinner.setVisibility(View.GONE);
            List<SearchRow> rows = new ArrayList<>();
            rows.add(SearchRow.currentLocation());
            List<PlaceLocation> recents = repository.getRecentPlaces();
            if (!recents.isEmpty()) {
                rows.add(SearchRow.header("Saved places"));
                boolean useF = host.isUseFahrenheit();
                for (PlaceLocation p : recents) {
                    PlaceSummary cached = repository.loadCachedSummaryForPlace(p);
                    String tempBadge = (cached != null && !Double.isNaN(cached.temperatureC))
                            ? WeatherFormatter.formatTemp(cached.temperatureC, useF)
                            : "";
                    rows.add(SearchRow.savedPlace(p, tempBadge));
                }
            }
            String typed = input.getText() != null ? input.getText().toString().trim() : "";
            if (typed.length() == 1) {
                stateMsg.setText("Type at least 2 characters to search");
                stateMsg.setVisibility(View.VISIBLE);
            } else if (!host.isNetworkAvailable()) {
                stateMsg.setText("Offline · Showing saved places");
                stateMsg.setVisibility(View.VISIBLE);
            } else {
                stateMsg.setVisibility(View.GONE);
            }
            adapter.setRows(rows, "");
        };

        final Runnable executeImmediateSearch = new Runnable() {
            @Override
            public void run() {
                final String q = input.getText() != null ? input.getText().toString().trim() : "";
                if (q.length() < 2) {
                    showDefaultRows.run();
                    return;
                }
                final ParsedQuery parsed = PlaceSearchHelper.parseQuery(q);
                if (parsed.isCoordinates) {
                    spinner.setVisibility(View.GONE);
                    stateMsg.setVisibility(View.GONE);
                    List<SearchRow> rows = new ArrayList<>();
                    rows.add(SearchRow.coordinatePin(parsed.coordLat, parsed.coordLon));
                    adapter.setRows(rows, q);
                    return;
                }

                List<PlaceLocation> cached = repository.getCachedPlaceSearch(q);
                if (cached != null) {
                    spinner.setVisibility(View.GONE);
                    applySearchResults(cached, q, stateMsg, adapter, repository, host.isUseFahrenheit(), false);
                    return;
                }

                if (!host.isNetworkAvailable()) {
                    spinner.setVisibility(View.GONE);
                    showDefaultRows.run();
                    stateMsg.setText("No internet connection · Showing saved places");
                    stateMsg.setVisibility(View.VISIBLE);
                    return;
                }

                final int token = requestSeq.incrementAndGet();
                final SearchCancellation cancel = new SearchCancellation();
                SearchCancellation prev = activeCancel.getAndSet(cancel);
                if (prev != null) prev.cancel();

                spinner.setVisibility(View.VISIBLE);
                stateMsg.setVisibility(View.GONE);

                host.getBackgroundExecutor().execute(() -> {
                    if (token != requestSeq.get() || cancel.isCancelled()) return;
                    try {
                        List<PlaceLocation> matches = repository.searchPlaces(q, cancel);
                        mainHandler.post(() -> {
                            if (!dialog.isShowing() || token != requestSeq.get() || cancel.isCancelled()
                                    || activity.isFinishing() || activity.isDestroyed()) {
                                return;
                            }
                            spinner.setVisibility(View.GONE);
                            applySearchResults(matches, q, stateMsg, adapter, repository, host.isUseFahrenheit(), false);
                        });
                    } catch (Exception e) {
                        mainHandler.post(() -> {
                            if (!dialog.isShowing() || token != requestSeq.get() || cancel.isCancelled()
                                    || activity.isFinishing() || activity.isDestroyed()) {
                                return;
                            }
                            spinner.setVisibility(View.GONE);
                            applySearchResults(null, q, stateMsg, adapter, repository, host.isUseFahrenheit(), true);
                        });
                    }
                });
            }
        };

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                String q = s != null ? s.toString().trim() : "";
                clearBtn.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                cancelActiveRequest.run();

                if (q.length() < 2) {
                    showDefaultRows.run();
                    return;
                }
                ParsedQuery parsed = PlaceSearchHelper.parseQuery(q);
                if (parsed.isCoordinates) {
                    executeImmediateSearch.run();
                    return;
                }
                List<PlaceLocation> cached = repository.getCachedPlaceSearch(q);
                if (cached != null) {
                    executeImmediateSearch.run();
                    return;
                }
                if (!host.isNetworkAvailable()) {
                    executeImmediateSearch.run();
                    return;
                }
                spinner.setVisibility(View.VISIBLE);
                Runnable r = () -> {
                    pendingRunnable[0] = null;
                    executeImmediateSearch.run();
                };
                pendingRunnable[0] = r;
                mainHandler.postDelayed(r, 250L);
            }
        });

        clearBtn.setOnClickListener(v -> {
            cancelActiveRequest.run();
            input.setText("");
            showDefaultRows.run();
        });

        listView.setOnItemClickListener((parent, view, position, id) -> {
            SearchRow row = adapter.getItem(position);
            if (row == null || row.type == SearchRow.TYPE_HEADER) return;
            cancelActiveRequest.run();
            dialog.dismiss();
            if (row.type == SearchRow.TYPE_CURRENT_LOCATION) {
                host.onRequestCurrentLocation();
            } else if (row.type == SearchRow.TYPE_COORDINATE_PIN) {
                host.onPinCoordinates(row.lat, row.lon);
            } else if (row.place != null) {
                host.onSwitchToPlace(row.place);
            }
        });

        input.setOnEditorActionListener((v, actionId, event) -> {
            boolean isEnter = event != null && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER;
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE || isEnter) {
                String q = input.getText() != null ? input.getText().toString().trim() : "";
                if (q.length() < 2) {
                    Toast.makeText(activity, "Enter at least two characters", Toast.LENGTH_SHORT).show();
                    return true;
                }
                ParsedQuery parsed = PlaceSearchHelper.parseQuery(q);
                if (parsed.isCoordinates) {
                    cancelActiveRequest.run();
                    dialog.dismiss();
                    host.onPinCoordinates(parsed.coordLat, parsed.coordLon);
                    return true;
                }
                PlaceLocation firstSuggestion = adapter.firstSelectablePlace();
                if (firstSuggestion != null) {
                    cancelActiveRequest.run();
                    dialog.dismiss();
                    host.onSwitchToPlace(firstSuggestion);
                    return true;
                }
                if (pendingRunnable[0] != null) {
                    mainHandler.removeCallbacks(pendingRunnable[0]);
                    pendingRunnable[0] = null;
                }
                executeImmediateSearch.run();
                return true;
            }
            return false;
        });

        dialog.setOnDismissListener(d -> cancelActiveRequest.run());

        outerBackdrop.addView(sheet, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(outerBackdrop);

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = win.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.gravity = Gravity.TOP;
            win.setAttributes(lp);
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }

        showDefaultRows.run();
        dialog.show();
        input.requestFocus();
    }

    private void applySearchResults(
            List<PlaceLocation> matches,
            String query,
            TextView stateMsg,
            PlaceSearchAdapter adapter,
            WeatherRepository repository,
            boolean useF,
            boolean networkError
    ) {
        if (networkError) {
            List<SearchRow> rows = new ArrayList<>();
            List<PlaceLocation> recents = repository.getRecentPlaces();
            if (!recents.isEmpty()) {
                rows.add(SearchRow.header("Saved places"));
                for (PlaceLocation p : recents) {
                    PlaceSummary cached = repository.loadCachedSummaryForPlace(p);
                    String tempBadge = (cached != null && !Double.isNaN(cached.temperatureC))
                            ? WeatherFormatter.formatTemp(cached.temperatureC, useF)
                            : "";
                    rows.add(SearchRow.savedPlace(p, tempBadge));
                }
            }
            stateMsg.setText(!host.isNetworkAvailable()
                    ? "Offline · Check your connection or pick a saved place"
                    : "Search unavailable right now · Try again or enter lat, lon");
            stateMsg.setVisibility(View.VISIBLE);
            adapter.setRows(rows, "");
            return;
        }

        if (matches == null || matches.isEmpty()) {
            stateMsg.setText("No places found for \"" + query + "\". Try adding a state/country or lat, lon.");
            stateMsg.setVisibility(View.VISIBLE);
            adapter.setRows(new ArrayList<>(), query);
            return;
        }

        stateMsg.setVisibility(View.GONE);
        List<SearchRow> rows = new ArrayList<>(matches.size());
        for (PlaceLocation p : matches) {
            rows.add(SearchRow.suggestion(p));
        }
        adapter.setRows(rows, query);
    }

    private static final class SearchRow {
        static final int TYPE_HEADER = 0;
        static final int TYPE_CURRENT_LOCATION = 1;
        static final int TYPE_COORDINATE_PIN = 2;
        static final int TYPE_SAVED_PLACE = 3;
        static final int TYPE_SUGGESTION = 4;

        final int type;
        final String title;
        final String subtitle;
        final PlaceLocation place;
        final double lat;
        final double lon;

        private SearchRow(int type, String title, String subtitle, PlaceLocation place, double lat, double lon) {
            this.type = type;
            this.title = title;
            this.subtitle = subtitle;
            this.place = place;
            this.lat = lat;
            this.lon = lon;
        }

        static SearchRow header(String label) {
            return new SearchRow(TYPE_HEADER, label, "", null, Double.NaN, Double.NaN);
        }

        static SearchRow currentLocation() {
            return new SearchRow(TYPE_CURRENT_LOCATION, "Use current location",
                    "Detect via GPS or network", null, Double.NaN, Double.NaN);
        }

        static SearchRow coordinatePin(double lat, double lon) {
            return new SearchRow(TYPE_COORDINATE_PIN, "Pin coordinates",
                    String.format(Locale.US, "%.4f, %.4f", lat, lon), null, lat, lon);
        }

        static SearchRow savedPlace(PlaceLocation p, String tempBadge) {
            return new SearchRow(TYPE_SAVED_PLACE, p.name,
                    TextUtils.isEmpty(tempBadge) ? p.subtitle
                            : (TextUtils.isEmpty(p.subtitle) ? tempBadge : (p.subtitle + " · " + tempBadge)),
                    p, p.latitude, p.longitude);
        }

        static SearchRow suggestion(PlaceLocation p) {
            return new SearchRow(TYPE_SUGGESTION, p.name, p.subtitle, p, p.latitude, p.longitude);
        }
    }

    private final class PlaceSearchAdapter extends BaseAdapter {
        private final MonetTheme theme;
        private final List<SearchRow> rows = new ArrayList<>();
        private String currentQuery = "";

        PlaceSearchAdapter(MonetTheme theme) {
            this.theme = theme;
        }

        void setRows(List<SearchRow> nextRows, String query) {
            rows.clear();
            if (nextRows != null) rows.addAll(nextRows);
            currentQuery = query != null ? query : "";
            notifyDataSetChanged();
        }

        PlaceLocation firstSelectablePlace() {
            for (SearchRow r : rows) {
                if (r.type == SearchRow.TYPE_SUGGESTION && r.place != null) {
                    return r.place;
                }
            }
            return null;
        }

        @Override public int getCount() { return rows.size(); }
        @Override public SearchRow getItem(int position) { return rows.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean isEnabled(int position) { return rows.get(position).type != SearchRow.TYPE_HEADER; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            SearchRow row = rows.get(position);
            if (row.type == SearchRow.TYPE_HEADER) {
                TextView hdr = makeText(row.title, 11.5f, theme.textSecondary, true);
                hdr.setPadding(dp(8), dp(10), dp(8), dp(4));
                return hdr;
            }

            LinearLayout container;
            TextView line1;
            TextView line2;
            if (convertView instanceof LinearLayout && convertView.getTag() instanceof TextView[]) {
                container = (LinearLayout) convertView;
                TextView[] holder = (TextView[]) convertView.getTag();
                line1 = holder[0];
                line2 = holder[1];
            } else {
                container = new LinearLayout(activity);
                container.setOrientation(LinearLayout.VERTICAL);
                container.setPadding(dp(10), dp(10), dp(10), dp(10));

                line1 = new TextView(activity);
                line1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                line1.setMaxLines(1);
                line1.setEllipsize(TextUtils.TruncateAt.END);
                container.addView(line1);

                line2 = new TextView(activity);
                line2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                line2.setTextColor(theme.textSecondary);
                line2.setMaxLines(1);
                line2.setEllipsize(TextUtils.TruncateAt.END);
                line2.setPadding(0, dp(2), 0, 0);
                container.addView(line2);

                container.setTag(new TextView[]{line1, line2});
            }

            if (row.type == SearchRow.TYPE_CURRENT_LOCATION || row.type == SearchRow.TYPE_COORDINATE_PIN) {
                line1.setTextColor(theme.accentText);
                line1.setTypeface(Typeface.DEFAULT_BOLD);
                line1.setText(row.title);
            } else if (row.type == SearchRow.TYPE_SUGGESTION) {
                line1.setTextColor(theme.textPrimary);
                line1.setTypeface(Typeface.DEFAULT);
                int[] range = PlaceSearchHelper.findMatchHighlightRange(row.title, currentQuery);
                if (range != null && range[1] > range[0]) {
                    SpannableStringBuilder ssb = new SpannableStringBuilder(row.title);
                    ssb.setSpan(new StyleSpan(Typeface.BOLD), range[0], range[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new ForegroundColorSpan(theme.accentText), range[0], range[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    line1.setText(ssb);
                } else {
                    line1.setText(row.title);
                }
            } else {
                line1.setTextColor(theme.textPrimary);
                line1.setTypeface(Typeface.DEFAULT_BOLD);
                line1.setText(row.title);
            }

            if (TextUtils.isEmpty(row.subtitle)) {
                line2.setVisibility(View.GONE);
            } else {
                line2.setText(row.subtitle);
                line2.setVisibility(View.VISIBLE);
            }
            return container;
        }
    }

    private static final class SearchIconView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        SearchIconView(Context context, int color) {
            super(context);
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(1.8f * context.getResources().getDisplayMetrics().density);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float cx = w * 0.43f;
            float cy = h * 0.43f;
            float r = Math.min(w, h) * 0.27f;
            canvas.drawCircle(cx, cy, r, paint);
            float start = (float) (r * 0.72);
            canvas.drawLine(cx + start, cy + start, w * 0.86f, h * 0.86f, paint);
        }
    }

    private GradientDrawable makeRoundedDrawable(int fillColor, int radiusDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) {
            d.setStroke(Math.max(1, Math.round(0.75f * activity.getResources().getDisplayMetrics().density)), strokeColor);
        }
        return d;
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
