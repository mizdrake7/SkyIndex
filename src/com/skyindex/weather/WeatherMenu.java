package com.skyindex.weather;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

final class WeatherMenu {
    static View button(Activity activity, boolean place, int tint, int fill) {
        ImageButton button = new ImageButton(activity);
        button.setImageResource(place ? R.drawable.ic_place_action : R.drawable.ic_menu_action);
        button.setImageTintList(ColorStateList.valueOf(tint));
        button.setContentDescription(place ? "Change place" : (Edition.ENHANCED ? "Weather settings and widgets" : "Weather options"));
        GradientDrawable plate = new GradientDrawable();
        plate.setColor(fill);
        plate.setShape(GradientDrawable.OVAL);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x408cb8ff), plate, null));
        return button;
    }

    static void showMenu(Activity activity, View anchor, boolean canRefresh, Runnable refresh) {
        if (!anchor.isAttachedToWindow()) return;
        WeatherColors colors = new WeatherColors(activity, Edition.ENHANCED);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(activity, 6), dp(activity, 6), dp(activity, 6), dp(activity, 6));
        PopupWindow popup = new PopupWindow(content, Math.min(dp(activity, 227), activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 24)), -2, true);
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(colors.card);
        surface.setCornerRadius(dp(activity, 17));
        surface.setStroke(dp(activity, 1), colors.outline);
        popup.setBackgroundDrawable(surface);
        popup.setElevation(dp(activity, 12));
        popup.setOutsideTouchable(true);

        item(activity, content, popup, colors, "Refresh forecast", R.drawable.ic_action_refresh,
                canRefresh, refresh);
        item(activity, content, popup, colors, "Settings", R.drawable.ic_action_settings, true,
                () -> openPage(activity, WeatherPageActivity.SETTINGS));
        item(activity, content, popup, colors, "About", R.drawable.ic_action_about, true,
                () -> openPage(activity, WeatherPageActivity.ABOUT));
        View.OnAttachStateChangeListener detach = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {}
            @Override public void onViewDetachedFromWindow(View view) { popup.dismiss(); }
        };
        anchor.addOnAttachStateChangeListener(detach);
        popup.setOnDismissListener(() -> anchor.removeOnAttachStateChangeListener(detach));
        popup.showAsDropDown(anchor, 0, dp(activity, 8), Gravity.END);
    }

    private static void item(Activity activity, LinearLayout content, PopupWindow popup, WeatherColors colors,
                             String label, int icon, boolean enabled, Runnable action) {
        TextView item = new TextView(activity);
        item.setText(label);
        item.setTextSize(15);
        item.setTextColor(enabled ? colors.ink : colors.muted);
        item.setMinHeight(dp(activity, 48));
        item.setPaddingRelative(dp(activity, 10), dp(activity, 7), dp(activity, 10), dp(activity, 7));
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setCompoundDrawablePadding(dp(activity, 12));
        item.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        item.setCompoundDrawableTintList(ColorStateList.valueOf(enabled ? colors.accent : colors.muted));
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(colors.card);
        fill.setCornerRadius(dp(activity, 10));
        item.setBackground(new RippleDrawable(ColorStateList.valueOf(0x338cb8ff), fill, null));
        item.setOnClickListener(view -> {
            popup.dismiss();
            action.run();
        });
        item.setEnabled(enabled);
        item.setFocusable(enabled);
        content.addView(item, new LinearLayout.LayoutParams(-1, -2));
    }

    private static void openPage(Activity activity, String page) {
        activity.startActivity(new Intent(activity, WeatherPageActivity.class)
                .putExtra(WeatherPageActivity.EXTRA_PAGE, page));
    }

    private static int dp(Context context, int amount) {
        return Math.round(amount * context.getResources().getDisplayMetrics().density);
    }

    private WeatherMenu() {}
}
