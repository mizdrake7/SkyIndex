package com.skyindex.weather.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;

/**
 * Zero-dependency theme resolver supporting System-following Monet, Monet Dark,
 * Pure AMOLED Black (#000000), and Light modes.
 */
public final class MonetTheme {

    public enum ThemeMode {
        AUTO("System / Monet"),
        DARK("Monet Dark"),
        AMOLED("AMOLED Black"),
        LIGHT("Light");

        public final String label;

        ThemeMode(String label) {
            this.label = label;
        }

        public static ThemeMode fromKey(String key) {
            if ("DARK".equalsIgnoreCase(key)) return DARK;
            if ("AMOLED".equalsIgnoreCase(key)) return AMOLED;
            if ("LIGHT".equalsIgnoreCase(key)) return LIGHT;
            return AUTO;
        }
    }

    public final ThemeMode mode;
    public final boolean isMonetActive;
    public final boolean isLight;
    public final int windowBg;
    public final int cardBg;
    public final int tileBg;
    public final int activeTileBg;
    public final int pillBg;
    public final int pillText;
    public final int accentBg;
    public final int accentText;
    public final int insightBg;
    public final int textPrimary;
    public final int textSecondary;
    public final int divider;
    public final int barTrack;

    private MonetTheme(
            ThemeMode mode,
            boolean isMonetActive,
            boolean isLight,
            int windowBg,
            int cardBg,
            int tileBg,
            int activeTileBg,
            int pillBg,
            int pillText,
            int accentBg,
            int accentText,
            int insightBg,
            int textPrimary,
            int textSecondary,
            int divider,
            int barTrack
    ) {
        this.mode = mode;
        this.isMonetActive = isMonetActive;
        this.isLight = isLight;
        this.windowBg = windowBg;
        this.cardBg = cardBg;
        this.tileBg = tileBg;
        this.activeTileBg = activeTileBg;
        this.pillBg = pillBg;
        this.pillText = pillText;
        this.accentBg = accentBg;
        this.accentText = accentText;
        this.insightBg = insightBg;
        this.textPrimary = textPrimary;
        this.textSecondary = textSecondary;
        this.divider = divider;
        this.barTrack = barTrack;
    }

    public static MonetTheme resolve(Context context) {
        return resolve(context, ThemeMode.AUTO);
    }

    public static MonetTheme resolve(Context context, ThemeMode mode) {
        ThemeMode m = mode != null ? mode : ThemeMode.AUTO;

        if (m == ThemeMode.AMOLED) {
            int accentBg = 0xFF165E4C;
            int accentText = 0xFFA8E9C8;
            int activeTileBg = 0xFF15324D;
            boolean monetAccent = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    accentBg = context.getColor(android.R.color.system_accent1_600);
                    accentText = context.getColor(android.R.color.system_accent1_200);
                    activeTileBg = context.getColor(android.R.color.system_accent1_800);
                    monetAccent = true;
                } catch (Exception ignored) {
                }
            }
            return new MonetTheme(
                    ThemeMode.AMOLED,
                    monetAccent,
                    false,
                    0xFF000000,
                    0xFF090B0F,
                    0xFF12151C,
                    activeTileBg,
                    0x22FFFFFF,
                    0xFFFFFFFF,
                    accentBg,
                    accentText,
                    0xFF0B111A,
                    0xFFFFFFFF,
                    0xFF9EB3C8,
                    0x2AFFFFFF,
                    0x26FFFFFF
            );
        }

        boolean resolveLight = (m == ThemeMode.LIGHT);
        if (m == ThemeMode.AUTO) {
            resolveLight = !isSystemNightMode(context);
        }

        if (resolveLight) {
            return resolveLightTheme(context, m);
        }
        return resolveDarkTheme(context, m);
    }

    public static boolean isSystemNightMode(Context context) {
        if (context == null || context.getResources() == null) return true;
        int mask = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mask != Configuration.UI_MODE_NIGHT_NO;
    }

    private static MonetTheme resolveLightTheme(Context context, ThemeMode reportedMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                int windowBg = context.getColor(android.R.color.system_neutral1_50);
                int cardBg = context.getColor(android.R.color.system_neutral1_10);
                int tileBg = context.getColor(android.R.color.system_neutral2_100);
                int activeTileBg = context.getColor(android.R.color.system_accent1_100);
                int pillBg = withAlpha(context.getColor(android.R.color.system_neutral2_200), 0xCC);
                int pillText = context.getColor(android.R.color.system_neutral1_900);
                int accentBg = context.getColor(android.R.color.system_accent1_600);
                int accentText = context.getColor(android.R.color.system_accent1_700);
                int insightBg = withAlpha(context.getColor(android.R.color.system_accent2_100), 0xE6);
                int textPrimary = context.getColor(android.R.color.system_neutral1_900);
                int textSecondary = context.getColor(android.R.color.system_neutral2_700);
                int divider = withAlpha(context.getColor(android.R.color.system_neutral2_400), 0x44);
                return new MonetTheme(
                        reportedMode,
                        true,
                        true,
                        windowBg, cardBg, tileBg, activeTileBg,
                        pillBg, pillText, accentBg, accentText, insightBg,
                        textPrimary, textSecondary, divider, 0x1A0F172A
                );
            } catch (Exception ignored) {
            }
        }
        return new MonetTheme(
                reportedMode,
                false,
                true,
                0xFFF2F5F9,
                0xFFFFFFFF,
                0xFFEAF0F7,
                0xFFD4E7FF,
                0xFFE1E8F0,
                0xFF0F172A,
                0xFF1A6B57,
                0xFF135544,
                0xFFE8F3EE,
                0xFF0F172A,
                0xFF475569,
                0x1E0F172A,
                0x1A0F172A
        );
    }

    private static MonetTheme resolveDarkTheme(Context context, ThemeMode reportedMode) {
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
                        reportedMode,
                        true,
                        false,
                        windowBg, cardBg, tileBg, activeTileBg,
                        pillBg, 0xFFFFFFFF, accentBg, accentText, insightBg,
                        textPrimary, textSecondary, divider, 0x28FFFFFF
                );
            } catch (Exception ignored) {
            }
        }
        return new MonetTheme(
                reportedMode,
                false,
                false,
                0xFF0A101B,
                0xFF131C2B,
                0xFF1B273A,
                0xFF1D3552,
                0x24FFFFFF,
                0xFFFFFFFF,
                0xFF1A5E4D,
                0xFFA8E9C8,
                0xFF162538,
                0xFFFFFFFF,
                0xFF9EB3C8,
                0x22FFFFFF,
                0x28FFFFFF
        );
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
