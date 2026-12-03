package com.skyindex.weather.model;

import com.skyindex.weather.model.WeatherModels.AirQuality;
import com.skyindex.weather.model.WeatherModels.CurrentWeather;
import com.skyindex.weather.model.WeatherModels.HourlyPoint;
import com.skyindex.weather.model.WeatherModels.WeatherBundle;
import com.skyindex.weather.model.WeatherModels.WindUnit;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java thread-safe formatting helpers shared across MainActivity, WeatherWidgetProvider, and unit tests.
 */
public final class WeatherFormatter {

    private WeatherFormatter() {}

    private static final ThreadLocal<SimpleDateFormat> FMT_ISO_DATE = ThreadLocal.withInitial(
            () -> new SimpleDateFormat("yyyy-MM-dd", Locale.US));
    private static final ThreadLocal<SimpleDateFormat> FMT_ISO_DATE_TIME = ThreadLocal.withInitial(
            () -> new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US));
    private static final ThreadLocal<SimpleDateFormat> FMT_DAY_NAME = ThreadLocal.withInitial(
            () -> new SimpleDateFormat("EEE, d", Locale.ENGLISH));
    private static final ThreadLocal<SimpleDateFormat> FMT_FULL_DATE = ThreadLocal.withInitial(
            () -> new SimpleDateFormat("EEE, MMM d", Locale.ENGLISH));
    private static final ThreadLocal<SimpleDateFormat> FMT_META_24 = ThreadLocal.withInitial(
            () -> new SimpleDateFormat("EEE, MMM d · HH:mm", Locale.ENGLISH));
    private static final ThreadLocal<SimpleDateFormat> FMT_META_12 = ThreadLocal.withInitial(
            () -> new SimpleDateFormat("EEE, MMM d · h:mm a", Locale.ENGLISH));

    public static String formatTemp(double tempC, boolean useFahrenheit) {
        if (Double.isNaN(tempC)) return "—";
        double v = useFahrenheit ? (tempC * 9.0 / 5.0 + 32.0) : tempC;
        return Math.round(v) + "°";
    }

    public static String formatClock(String iso, boolean use12Hour) {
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

    public static String formatDayName(String dateIso) {
        if (dateIso == null || dateIso.length() < 10) return "—";
        try {
            Date d = FMT_ISO_DATE.get().parse(dateIso.substring(0, 10));
            return d != null ? FMT_DAY_NAME.get().format(d) : dateIso;
        } catch (Exception e) {
            return dateIso;
        }
    }

    public static String formatFullDate(String dateIso) {
        if (dateIso == null || dateIso.length() < 10) return "";
        try {
            Date d = FMT_ISO_DATE.get().parse(dateIso.substring(0, 10));
            return d != null ? FMT_FULL_DATE.get().format(d) : "";
        } catch (Exception e) {
            return "";
        }
    }

    public static String formatDateTime(String iso, long fallbackMillis, boolean use12Hour) {
        SimpleDateFormat metaFmt = use12Hour ? FMT_META_12.get() : FMT_META_24.get();
        if (iso != null && iso.length() >= 16) {
            try {
                Date d = FMT_ISO_DATE_TIME.get().parse(iso.substring(0, 16));
                if (d != null) {
                    return metaFmt.format(d);
                }
            } catch (Exception ignored) {
            }
        }
        if (fallbackMillis > 0L) {
            return metaFmt.format(new Date(fallbackMillis));
        }
        return "";
    }

    public static String formatMetaTimestamp(long millis, boolean use12Hour) {
        if (millis <= 0L) return "";
        SimpleDateFormat metaFmt = use12Hour ? FMT_META_12.get() : FMT_META_24.get();
        return metaFmt.format(new Date(millis));
    }

    public static String formatUpdatedLabel(WeatherBundle b, boolean use12Hour) {
        if (b == null) return "";
        String prefix = b.fromCache ? "Saved · " : "As of ";
        SimpleDateFormat metaFmt = use12Hour ? FMT_META_12.get() : FMT_META_24.get();
        String iso = b.current.localTimeIso;
        if (iso != null && iso.length() >= 16) {
            try {
                Date d = FMT_ISO_DATE_TIME.get().parse(iso.substring(0, 16));
                if (d != null) {
                    return prefix + metaFmt.format(d) + " local";
                }
            } catch (Exception ignored) {
            }
        }
        if (b.fetchedAtMillis > 0L) {
            return prefix + metaFmt.format(new Date(b.fetchedAtMillis));
        }
        return prefix + formatClock(iso, use12Hour) + " local";
    }

    public static String formatYesterdayComparison(double todayMaxC, double yesterdayMaxC, boolean useFahrenheit) {
        if (Double.isNaN(todayMaxC) || Double.isNaN(yesterdayMaxC)) return "";
        double diffC = todayMaxC - yesterdayMaxC;
        double diff = useFahrenheit ? (diffC * 9.0 / 5.0) : diffC;
        long rounded = Math.round(diff);
        if (rounded == 0) return "";
        if (rounded > 0) return rounded + "° warmer than yesterday";
        return Math.abs(rounded) + "° cooler than yesterday";
    }

    public static String formatHourlyRangeBadge(List<HourlyPoint> hourly, boolean useFahrenheit) {
        if (hourly == null || hourly.isEmpty()) return "";
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (HourlyPoint hp : hourly) {
            if (hp != null && !Double.isNaN(hp.temperatureC)) {
                min = Math.min(min, hp.temperatureC);
                max = Math.max(max, hp.temperatureC);
            }
        }
        if (min == Double.MAX_VALUE || max == -Double.MAX_VALUE) return "";
        return formatTemp(min, useFahrenheit) + " – " + formatTemp(max, useFahrenheit);
    }

    public static int parseMinutes(String iso) {
        if (iso == null || iso.length() < 16) return -1;
        try {
            int h = Integer.parseInt(iso.substring(11, 13));
            int m = Integer.parseInt(iso.substring(14, 16));
            return h * 60 + m;
        } catch (Exception e) {
            return -1;
        }
    }

    public static float computeSunProgress(String nowIso, String sunriseIso, String sunsetIso) {
        int nowMin = parseMinutes(nowIso);
        int srMin = parseMinutes(sunriseIso);
        int ssMin = parseMinutes(sunsetIso);
        if (nowMin < 0 || srMin < 0 || ssMin <= srMin) return -1f;
        if (nowMin <= srMin) return 0f;
        if (nowMin >= ssMin) return 1f;
        return (nowMin - srMin) / (float) (ssMin - srMin);
    }

    public static String formatDaylightDuration(String sunriseIso, String sunsetIso) {
        int srMin = parseMinutes(sunriseIso);
        int ssMin = parseMinutes(sunsetIso);
        if (srMin < 0 || ssMin <= srMin) return "";
        int total = ssMin - srMin;
        return (total / 60) + "h " + (total % 60) + "m daylight";
    }

    public static String formatPollenSummary(AirQuality aq) {
        if (aq == null) return "";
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
        if (items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(" · ");
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    public static String buildShareSummary(
            WeatherBundle bundle,
            WindUnit windUnit,
            boolean useFahrenheit,
            boolean use12Hour
    ) {
        if (bundle == null || bundle.location == null) return "";
        CurrentWeather cw = bundle.current;
        StringBuilder sb = new StringBuilder();
        sb.append(bundle.location.name);
        if (bundle.location.subtitle != null && !bundle.location.subtitle.trim().isEmpty()) {
            sb.append(" (").append(bundle.location.subtitle.trim()).append(")");
        }
        sb.append("\n");
        sb.append(formatTemp(cw.temperatureC, useFahrenheit))
                .append(" · ").append(WeatherModels.weatherCodeLabel(cw.weatherCode))
                .append(" (Feels like ").append(formatTemp(cw.apparentTempC, useFahrenheit)).append(")\n");
        sb.append("H ").append(formatTemp(cw.todayMaxC, useFahrenheit))
                .append(" / L ").append(formatTemp(cw.todayMinC, useFahrenheit));
        if (cw.humidityPercent >= 0) {
            sb.append(" · Humidity ").append(cw.humidityPercent).append("%");
        }
        if (!Double.isNaN(cw.windSpeedKmh)) {
            sb.append(" · Wind ").append(WeatherModels.formatWind(cw.windSpeedKmh, windUnit));
        }
        if (bundle.airQuality.usAqi >= 0) {
            sb.append("\nAir Quality: ").append(bundle.airQuality.usAqi)
                    .append(" US AQI (").append(WeatherModels.aqiCategory(bundle.airQuality.usAqi)).append(")");
        }
        sb.append("\n").append(formatUpdatedLabel(bundle, use12Hour));
        return sb.toString();
    }
}
