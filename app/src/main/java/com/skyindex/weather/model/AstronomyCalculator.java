package com.skyindex.weather.model;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Pure-math astronomical helper for lunar cycle metrics, solar noon / elevation,
 * twilight / golden hour estimates, daylight delta, and stargazing sky quality.
 */
public final class AstronomyCalculator {

    private AstronomyCalculator() {}

    public static final class SolarDetails {
        public String solarNoon = "—";
        public String morningGoldenEnd = "—";
        public String eveningGoldenStart = "—";
        public String civilDawn = "—";
        public String civilDusk = "—";
        public double maxElevationDeg = Double.NaN;
        public int daylightMinutes = -1;
        public int daylightDeltaMinutes = 0;
        public boolean hasDaylightDelta = false;
        public String remainingLabel = "";
    }

    public static WeatherModels.MoonInfo computeMoonInfo(String dateOrDateTimeIso) {
        long millis = System.currentTimeMillis();
        if (dateOrDateTimeIso != null && dateOrDateTimeIso.length() >= 10) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date parsed = sdf.parse(dateOrDateTimeIso.substring(0, 10));
                if (parsed != null) {
                    millis = parsed.getTime() + 12L * 3600L * 1000L;
                }
            } catch (Exception ignored) {
            }
        }
        final double refNewMoonMs = 947182440000.0; // 2000-01-06T18:14:00Z
        final double synodicDays = 29.53058867;
        final double synodicMs = synodicDays * 86400000.0;
        double cycles = (millis - refNewMoonMs) / synodicMs;
        double phase = ((cycles % 1.0) + 1.0) % 1.0;
        int illum = (int) Math.round((1.0 - Math.cos(phase * 2.0 * Math.PI)) * 50.0);
        double lunarAge = phase * synodicDays;

        double toFull = (0.5 - phase);
        if (toFull < 0) toFull += 1.0;
        int daysToFull = (int) Math.round(toFull * synodicDays);

        double toNew = (1.0 - phase);
        if (toNew >= 1.0) toNew -= 1.0;
        int daysToNew = (int) Math.round(toNew * synodicDays);

        String name;
        if (phase < 0.0625 || phase >= 0.9375) name = "New Moon";
        else if (phase < 0.1875) name = "Waxing Crescent";
        else if (phase < 0.3125) name = "First Quarter";
        else if (phase < 0.4375) name = "Waxing Gibbous";
        else if (phase < 0.5625) name = "Full Moon";
        else if (phase < 0.6875) name = "Waning Gibbous";
        else if (phase < 0.8125) name = "Last Quarter";
        else name = "Waning Crescent";

        return new WeatherModels.MoonInfo(name, phase, illum, lunarAge, daysToFull, daysToNew);
    }

    public static SolarDetails computeSolarDetails(
            double latitudeDeg,
            String localTimeIso,
            String sunriseIso,
            String sunsetIso,
            String yesterdaySunriseIso,
            String yesterdaySunsetIso,
            boolean use12Hour
    ) {
        SolarDetails out = new SolarDetails();
        int srMin = parseMinutes(sunriseIso);
        int ssMin = parseMinutes(sunsetIso);
        int nowMin = parseMinutes(localTimeIso);

        if (srMin >= 0 && ssMin > srMin) {
            out.daylightMinutes = ssMin - srMin;
            int noonMin = (srMin + ssMin) / 2;
            out.solarNoon = formatMinutes(noonMin, use12Hour);
            out.morningGoldenEnd = formatMinutes(Math.min(ssMin, srMin + 50), use12Hour);
            out.eveningGoldenStart = formatMinutes(Math.max(srMin, ssMin - 50), use12Hour);

            // Estimate civil twilight duration (~24-45m depending on latitude)
            double absLat = Math.min(60.0, Math.abs(latitudeDeg));
            int twilightMin = (int) Math.round(24.0 / Math.max(0.45, Math.cos(Math.toRadians(absLat))));
            out.civilDawn = formatMinutes(Math.max(0, srMin - twilightMin), use12Hour);
            out.civilDusk = formatMinutes(Math.min(1439, ssMin + twilightMin), use12Hour);

            if (nowMin >= 0) {
                if (nowMin < srMin) {
                    out.remainingLabel = "Sunrise in " + formatDuration(srMin - nowMin);
                } else if (nowMin < ssMin) {
                    out.remainingLabel = formatDuration(ssMin - nowMin) + " left";
                } else {
                    out.remainingLabel = "After sunset";
                }
            }
        }

        int ySr = parseMinutes(yesterdaySunriseIso);
        int ySs = parseMinutes(yesterdaySunsetIso);
        if (out.daylightMinutes > 0 && ySr >= 0 && ySs > ySr) {
            out.daylightDeltaMinutes = out.daylightMinutes - (ySs - ySr);
            out.hasDaylightDelta = true;
        }

        int dayOfYear = parseDayOfYear(localTimeIso);
        if (dayOfYear > 0 && !Double.isNaN(latitudeDeg)) {
            double decl = 23.44 * Math.sin(2.0 * Math.PI * (dayOfYear - 81) / 365.25);
            out.maxElevationDeg = Math.max(0.0, Math.min(90.0, 90.0 - Math.abs(latitudeDeg - decl)));
        }

        return out;
    }

    public static String computeStargazingQuality(
            int cloudCoverPercent,
            double visibilityMeters,
            double precipMm,
            int moonIllumPercent
    ) {
        if (!Double.isNaN(precipMm) && precipMm > 0.1) return "Poor · Precipitation";
        if (cloudCoverPercent < 0) return "Unavailable";
        if (cloudCoverPercent >= 70) return "Poor · Overcast";
        if (cloudCoverPercent >= 35) return "Fair · Partly cloudy";
        if (!Double.isNaN(visibilityMeters) && visibilityMeters < 6000.0) return "Fair · Hazy air";
        if (moonIllumPercent <= 35) return "Excellent · Clear & dark";
        return "Good · Clear (bright moon)";
    }

    public static String formatDuration(int minutes) {
        if (minutes < 0) return "";
        int h = minutes / 60;
        int m = minutes % 60;
        if (h == 0) return m + "m";
        return h + "h " + m + "m";
    }

    private static int parseMinutes(String iso) {
        if (iso == null || iso.length() < 16) return -1;
        try {
            int h = Integer.parseInt(iso.substring(11, 13));
            int m = Integer.parseInt(iso.substring(14, 16));
            return h * 60 + m;
        } catch (Exception e) {
            return -1;
        }
    }

    private static final int[] CUM_DAYS = {0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334};

    private static int parseDayOfYear(String iso) {
        if (iso == null || iso.length() < 10) return -1;
        try {
            int year = Integer.parseInt(iso.substring(0, 4));
            int month = Integer.parseInt(iso.substring(5, 7));
            int day = Integer.parseInt(iso.substring(8, 10));
            if (month < 1 || month > 12 || day < 1 || day > 31) return -1;
            boolean leap = (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0);
            int doy = CUM_DAYS[month - 1] + day;
            if (leap && month > 2) doy++;
            return doy;
        } catch (Exception e) {
            return -1;
        }
    }

    private static String formatMinutes(int totalMin, boolean use12Hour) {
        int clamped = ((totalMin % 1440) + 1440) % 1440;
        int h = clamped / 60;
        int m = clamped % 60;
        if (!use12Hour) {
            return String.format(Locale.US, "%02d:%02d", h, m);
        }
        String amPm = h >= 12 ? "PM" : "AM";
        int h12 = h % 12;
        if (h12 == 0) h12 = 12;
        return String.format(Locale.US, "%d:%02d %s", h12, m, amPm);
    }
}
