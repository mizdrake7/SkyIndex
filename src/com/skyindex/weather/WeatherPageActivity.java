package com.skyindex.weather;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

public final class WeatherPageActivity extends Activity {
    static final String EXTRA_PAGE = "page";
    static final String ABOUT = "about";
    static final String SETTINGS = "settings";

    private WeatherColors colors;
    private SharedPreferences preferences;

    @Override protected void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        colors = new WeatherColors(this, Edition.ENHANCED);
        preferences = ForecastStore.preferences(this);
        boolean about = ABOUT.equals(getIntent().getStringExtra(EXTRA_PAGE));
        setTitle(about ? "About" : "Settings");

        LinearLayout root = vertical();
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(colors.background);
        setContentView(root);
        int width = getResources().getConfiguration().screenWidthDp > 600 ? dp(600) : -1;

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(18), dp(12), dp(18), dp(8));
        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_action_back);
        back.setImageTintList(ColorStateList.valueOf(colors.accent));
        back.setBackground(ripple(surface(colors.card, 24, 0)));
        back.setContentDescription("Back");
        back.setOnClickListener(view -> finish());
        bar.addView(back, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView title = text(about ? "About" : "Settings", 23, colors.ink, true);
        LinearLayout.LayoutParams titleLayout = new LinearLayout.LayoutParams(-2, -2);
        titleLayout.setMarginStart(dp(13));
        bar.addView(title, titleLayout);
        addCentered(root, bar, width, -2);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout center = new FrameLayout(this);
        scroll.addView(center, new ScrollView.LayoutParams(-1, -2));
        LinearLayout content = vertical();
        content.setPadding(dp(18), dp(10), dp(18), dp(24));
        center.addView(content, new FrameLayout.LayoutParams(width, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        if (about) showAbout(content);
        else showSettings(content);
    }

    private void showAbout(LinearLayout content) {
        LinearLayout identity = panel();
        String appName = getApplicationInfo().loadLabel(getPackageManager()).toString();
        identity.addView(text(appName, 29, colors.ink, true));
        String version = "";
        try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException ignored) {}
        if (version != null && !version.isEmpty()) {
            add(identity, text("Version " + version, 14, colors.accent, true), 4);
        }
        add(identity, text("Forecasts and air quality are model estimates for your selected location.",
                14, colors.muted, false), 12);
        add(content, identity, 0);

        LinearLayout sources = panel();
        add(sources, text("Data sources", 17, colors.ink, true), 1);
        source(sources, "Open‑Meteo", "Weather forecasts and current conditions", "https://open-meteo.com/");
        source(sources, "Copernicus CAMS", "Air-quality estimates via Open‑Meteo", "https://atmosphere.copernicus.eu/");
        source(sources, "GeoNames", "Place search via Open‑Meteo", "https://www.geonames.org/");
        source(sources, "© OpenStreetMap contributors", "Additional place search via Photon",
                "https://www.openstreetmap.org/copyright");
        add(content, sources, 14);
    }

    private void showSettings(LinearLayout content) {
        LinearLayout display = panel();
        add(display, text("Display", 17, colors.ink, true), 1);
        if (Edition.ENHANCED) {
            toggle(display, "Weather animations", "motion", true, false);
            divider(display);
        }
        toggle(display, "Use Fahrenheit", "fahrenheit", false, true);
        add(content, display, 0);

        if (Edition.ENHANCED) {
            LinearLayout widgets = panel();
            add(widgets, text("Home screen widgets", 17, colors.ink, true), 1);
            add(widgets, action("Add current weather widget", null,
                    () -> Edition.pinWidget(this, false)), 7);
            divider(widgets);
            add(widgets, action("Add 3-day forecast widget", null,
                    () -> Edition.pinWidget(this, true)), 0);
            add(content, widgets, 14);
        }
    }

    private void source(LinearLayout panel, String name, String detail, String url) {
        divider(panel);
        add(panel, action(name, detail, () -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            try { startActivity(intent); } catch (android.content.ActivityNotFoundException ignored) {}
        }), 0);
    }

    private LinearLayout action(String label, String detail, Runnable click) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(10), dp(2), dp(10));
        row.setMinimumHeight(dp(48));
        row.setBackground(ripple(surface(colors.card, 9, 0)));
        row.setFocusable(true);
        row.setOnClickListener(view -> click.run());
        LinearLayout labels = vertical();
        labels.addView(text(label, 15, colors.ink, true));
        if (detail != null) add(labels, text(detail, 13, colors.muted, false), 4);
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        TextView arrow = text(detail == null ? "›" : "↗", 20, colors.accent, false);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(arrow, new LinearLayout.LayoutParams(dp(24), -2));
        return row;
    }

    private void toggle(LinearLayout panel, String label, String key, boolean fallback, boolean updateWidgets) {
        Switch control = new Switch(this);
        control.setText(label);
        control.setTextColor(colors.ink);
        control.setTextSize(15);
        control.setMinHeight(dp(49));
        control.setChecked(preferences.getBoolean(key, fallback));
        control.setOnCheckedChangeListener((button, checked) -> {
            preferences.edit().putBoolean(key, checked).apply();
            if (updateWidgets) Edition.widgetsChanged(this);
        });
        add(panel, control, 5);
    }

    private void divider(LinearLayout panel) {
        View divider = new View(this);
        divider.setBackgroundColor(colors.outline);
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(-1, dp(1));
        space.topMargin = dp(5);
        panel.addView(divider, space);
    }

    private LinearLayout panel() {
        LinearLayout panel = vertical();
        panel.setPadding(dp(16), dp(14), dp(16), dp(12));
        panel.setBackground(surface(colors.card, 20, colors.outline));
        return panel;
    }

    private GradientDrawable surface(int fill, int radius, int border) {
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(fill);
        surface.setCornerRadius(dp(radius));
        if (border != 0) surface.setStroke(dp(1), border);
        return surface;
    }

    private RippleDrawable ripple(GradientDrawable background) {
        return new RippleDrawable(ColorStateList.valueOf(0x338cb8ff), background, null);
    }

    private TextView text(String label, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(size);
        text.setTextColor(color);
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return text;
    }

    private LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void add(LinearLayout parent, View view, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        parent.addView(view, params);
    }

    private void addCentered(LinearLayout parent, View child, int width, int height) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.gravity = Gravity.CENTER_HORIZONTAL;
        parent.addView(child, params);
    }

    private int dp(int amount) { return Math.round(amount * getResources().getDisplayMetrics().density); }
}
