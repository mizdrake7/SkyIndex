package com.skyindex.weather.ui;

import android.content.Context;
import android.os.Build;

/**
 * Zero-dependency Material You / Monet dynamic color resolver.
 * Uses system_accent* and system_neutral* resources on Android 12+ (API 31+)
 * and falls back cleanly to SkyIndex's deep slate & mint palette on API 24-30.
 */
public final class MonetTheme {

    public final boolean isMonetActive;
    public final int windowBg;
    public final int cardBg;
    public final int tileBg;
    public final int activeTileBg;
    public final int pillBg;
    public final int accentBg;
    public final int accentText;
    public final int insightBg;
    public final int textPrimary;
    public final int textSecondary;
    public final int divider;

    private MonetTheme(
            boolean isMonetActive,
            int windowBg,
            int cardBg,
            int tileBg,
            int activeTileBg,
            int pillBg,
            int accentBg,
            int accentText,
            int insightBg,
            int textPrimary,
            int textSecondary,
            int divider
    ) {
        this.isMonetActive = isMonetActive;
        this.windowBg = windowBg;
        this.cardBg = cardBg;
        this.tileBg = tileBg;
        this.activeTileBg = activeTileBg;
        this.pillBg = pillBg;
        this.accentBg = accentBg;
        this.accentText = accentText;
        this.insightBg = insightBg;
        this.textPrimary = textPrimary;
        this.textSecondary = textSecondary;
        this.divider = divider;
    }

    public static MonetTheme resolve(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                int windowBg = context.getColor(android.R.color.system_neutral1_900);
                int cardBg = context.getColor(android.R.color.system_neutral1_800);
                int tileBg = context.getColor(android.R.color.system_neutral2_800);
                int activeTileBg = context.getColor(android.R.color.system_accent1_700);
                int pillBg = withAlpha(context.getColor(android.R.color.system_neutral2_700), 0xB8);
                int accentBg = context.getColor(android.R.color.system_accent1_600);
                int accentText = context.getColor(android.R.color.system_accent1_200);
                int insightBg = withAlpha(context.getColor(android.R.color.system_accent2_800), 0xE6);
                int textPrimary = context.getColor(android.R.color.system_neutral1_50);
                int textSecondary = context.getColor(android.R.color.system_neutral2_200);
                int divider = withAlpha(context.getColor(android.R.color.system_neutral2_500), 0x44);
                return new MonetTheme(
                        true,
                        windowBg, cardBg, tileBg, activeTileBg,
                        pillBg, accentBg, accentText, insightBg,
                        textPrimary, textSecondary, divider
                );
            } catch (Exception ignored) {
            }
        }
        return new MonetTheme(
                false,
                0xFF0A101B,
                0xFF131C2B,
                0xFF1B273A,
                0xFF1D3552,
                0x24FFFFFF,
                0xFF1A5E4D,
                0xFFA8E9C8,
                0xFF162538,
                0xFFFFFFFF,
                0xFF9EB3C8,
                0x22FFFFFF
        );
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
