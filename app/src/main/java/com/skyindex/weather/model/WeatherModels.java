package com.skyindex.weather.model;

import java.util.ArrayList;
import java.util.List;

public final class WeatherModels {

    private WeatherModels() {}

    public enum WeatherScene {
        BRIGHT_SUNLIGHT("Bright Sunlight"),
        HEAT_WAVE("Heat Wave"),
        RAIN("Rain"),
        THUNDERSTORM("Thunderstorm"),
        SNOW("Snow"),
        FOG("Fog"),
        HAZE("Haze"),
        CLOUDY("Cloudy"),
        CLEAR_NIGHT("Clear Night");

        public final String displayLabel;

        WeatherScene(String displayLabel) {
            this.displayLabel = displayLabel;
        }

        public static WeatherScene resolve(
                int weatherCode,
                boolean isDay,
                double tempC,
                double feelsLikeC,
                double visibilityMeters,
                int usAqi,
                double pm25
        ) {
            // 1. Thunderstorm
            if (weatherCode >= 95) {
                return THUNDERSTORM;
            }
            // 2. Snow / snow showers
            if ((weatherCode >= 71 && weatherCode <= 77) || weatherCode == 85 || weatherCode == 86) {
                return SNOW;
            }
            // 3. Rain / drizzle / showers / freezing rain
            if ((weatherCode >= 51 && weatherCode <= 67) || (weatherCode >= 80 && weatherCode <= 82)) {
                return RAIN;
            }
            // 4. Fog
            if (weatherCode == 45 || weatherCode == 48) {
                return FOG;
            }
            // 5. Haze (poor visibility or elevated particulate air quality without precipitation/fog)
            boolean poorVis = !Double.isNaN(visibilityMeters) && visibilityMeters > 0 && visibilityMeters < 6000.0;
            boolean smokyAir = (usAqi >= 151) || (!Double.isNaN(pm25) && pm25 >= 55.0);
            if (poorVis || smokyAir) {
                return HAZE;
            }
            // 6. Heat Wave (daytime extreme heat or feels-like)
            if (isDay && ((!Double.isNaN(tempC) && tempC >= 36.0) || (!Double.isNaN(feelsLikeC) && feelsLikeC >= 38.0))) {
                return HEAT_WAVE;
            }
            // 7. Clear / Mostly clear
            if (weatherCode == 0 || weatherCode == 1) {
                return isDay ? BRIGHT_SUNLIGHT : CLEAR_NIGHT;
            }
            // 8. Partly cloudy / Overcast
            return CLOUDY;
        }
    }

    public static final class PlaceLocation {
        public final String name;
        public final String subtitle;
        public final double latitude;
        public final double longitude;
        public final boolean isCurrentLocation;

        public PlaceLocation(String name, String subtitle, double latitude, double longitude, boolean isCurrentLocation) {
            this.name = name != null ? name : "Pinned location";
            this.subtitle = subtitle != null ? subtitle : "";
            this.latitude = latitude;
            this.longitude = longitude;
            this.isCurrentLocation = isCurrentLocation;
        }
    }

    public enum WindUnit {
        KMH("km/h"),
        MPH("mph"),
        MS("m/s");

        public final String label;

        WindUnit(String label) {
            this.label = label;
        }

        public static WindUnit fromKey(String key) {
            if ("mph".equalsIgnoreCase(key)) return MPH;
            if ("ms".equalsIgnoreCase(key)) return MS;
            return KMH;
        }
    }

    public static final class MoonInfo {
        public final String phaseName;
        public final double phaseFraction; // 0 = New, 0.5 = Full, 1 = New
        public final int illuminationPercent;

        public MoonInfo(String phaseName, double phaseFraction, int illuminationPercent) {
            this.phaseName = phaseName;
            this.phaseFraction = phaseFraction;
            this.illuminationPercent = illuminationPercent;
        }
    }

    public static final class CurrentWeather {
        public double temperatureC = Double.NaN;
        public double apparentTempC = Double.NaN;
        public double dewPointC = Double.NaN;
        public int humidityPercent = -1;
        public boolean isDay = true;
        public double precipitationMm = Double.NaN;
        public int weatherCode = 0;
        public int cloudCoverPercent = -1;
        public double surfacePressureHpa = Double.NaN;
        public double pressureMslHpa = Double.NaN;
        public String pressureTrend = "";
        public double windSpeedKmh = Double.NaN;
        public double windGustsKmh = Double.NaN;
        public int windDirectionDeg = -1;
        public double visibilityMeters = Double.NaN;
        public double uvIndex = Double.NaN;
        public double uvIndexMax = Double.NaN;
        public double todayMaxC = Double.NaN;
        public double todayMinC = Double.NaN;
        public double yesterdayMaxC = Double.NaN;
        public String sunriseIso = "";
        public String sunsetIso = "";
        public String localTimeIso = "";
        public String timezone = "";
    }

    public static final class AirQuality {
        public int usAqi = -1;
        public double pm25 = Double.NaN;
        public double pm10 = Double.NaN;
        public double ozone = Double.NaN;
        public double no2 = Double.NaN;
        public double pollenAlder = Double.NaN;
        public double pollenBirch = Double.NaN;
        public double pollenGrass = Double.NaN;
        public double pollenMugwort = Double.NaN;
        public double pollenOlive = Double.NaN;
        public double pollenRagweed = Double.NaN;

        public boolean hasData() {
            return usAqi >= 0 || !Double.isNaN(pm25) || !Double.isNaN(pm10)
                    || !Double.isNaN(ozone) || !Double.isNaN(no2);
        }

        public boolean hasPollenData() {
            return (!Double.isNaN(pollenGrass) && pollenGrass > 0.0)
                    || (!Double.isNaN(pollenBirch) && pollenBirch > 0.0)
                    || (!Double.isNaN(pollenAlder) && pollenAlder > 0.0)
                    || (!Double.isNaN(pollenMugwort) && pollenMugwort > 0.0)
                    || (!Double.isNaN(pollenOlive) && pollenOlive > 0.0)
                    || (!Double.isNaN(pollenRagweed) && pollenRagweed > 0.0);
        }
    }

    public static final class MinutelyPoint {
        public String timeIso = "";
        public double precipitationMm = 0.0;
    }

    public static final class Advisory {
        public final String title;
        public final String message;
        public final int accentColor;

        public Advisory(String title, String message, int accentColor) {
            this.title = title;
            this.message = message;
            this.accentColor = accentColor;
        }
    }

    public static final class HourlyPoint {
        public String timeIso = "";
        public double temperatureC = Double.NaN;
        public double apparentTempC = Double.NaN;
        public int humidityPercent = -1;
        public double windSpeedKmh = Double.NaN;
        public double precipitationMm = Double.NaN;
        public double uvIndex = Double.NaN;
        public int weatherCode = 0;
        public int precipProb = -1;
        public boolean isDay = true;
    }

    public static final class DailyForecast {
        public String dateIso = "";
        public int weatherCode = 0;
        public double maxTempC = Double.NaN;
        public double minTempC = Double.NaN;
        public int precipProbMax = -1;
        public double precipitationSumMm = Double.NaN;
        public double windSpeedMaxKmh = Double.NaN;
        public double uvIndexMax = Double.NaN;
        public String sunriseIso = "";
        public String sunsetIso = "";
    }

    public static final class WeatherBundle {
        public PlaceLocation location;
        public CurrentWeather current = new CurrentWeather();
        public AirQuality airQuality = new AirQuality();
        public final List<MinutelyPoint> minutely = new ArrayList<>();
        public final List<HourlyPoint> hourly = new ArrayList<>();
        public final List<DailyForecast> daily = new ArrayList<>();
        public long fetchedAtMillis = 0L;
        public boolean fromCache = false;
    }

    public static String weatherCodeLabel(int code) {
        switch (code) {
            case 0: return "Clear";
            case 1: return "Mostly clear";
            case 2: return "Partly cloudy";
            case 3: return "Overcast";
            case 45:
            case 48: return "Fog";
            case 51:
            case 53:
            case 55: return "Drizzle";
            case 56:
            case 57: return "Freezing drizzle";
            case 61:
            case 63: return "Rain";
            case 65: return "Heavy rain";
            case 66:
            case 67: return "Freezing rain";
            case 71:
            case 73:
            case 75:
            case 77: return "Snow";
            case 80:
            case 81:
            case 82: return "Rain showers";
            case 85:
            case 86: return "Snow showers";
            case 95: return "Thunderstorm";
            case 96:
            case 99: return "Thunderstorm with hail";
            default: return "Conditions unavailable";
        }
    }

    public static String compassDirection(int deg) {
        if (deg < 0) return "";
        String[] dirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        int idx = ((int) Math.round(((deg % 360) / 45.0))) % 8;
        return dirs[idx];
    }

    public static String aqiCategory(int aqi) {
        if (aqi < 0) return "Unavailable";
        if (aqi <= 50) return "Good";
        if (aqi <= 100) return "Moderate";
        if (aqi <= 150) return "Unhealthy for sensitive groups";
        if (aqi <= 200) return "Unhealthy";
        if (aqi <= 300) return "Very unhealthy";
        return "Hazardous";
    }

    public static int aqiColor(int aqi) {
        if (aqi < 0) return 0xFF8A99A8;
        if (aqi <= 50) return 0xFF34D399;
        if (aqi <= 100) return 0xFFFBBF24;
        if (aqi <= 150) return 0xFFFB923C;
        if (aqi <= 200) return 0xFFF87171;
        if (aqi <= 300) return 0xFFC084FC;
        return 0xFFEF4444;
    }

    public static String aqiAdvice(int aqi) {
        if (aqi < 0) return "";
        if (aqi <= 50) return "Clean air — ideal for outdoor activities.";
        if (aqi <= 100) return "Acceptable air quality for most people.";
        if (aqi <= 150) return "Sensitive groups should limit prolonged outdoor exertion.";
        if (aqi <= 200) return "Everyone should reduce heavy outdoor activity.";
        return "Avoid outdoor exertion and keep windows closed.";
    }

    public static String uvCategory(double uv) {
        if (Double.isNaN(uv)) return "";
        if (uv < 3.0) return "Low";
        if (uv < 6.0) return "Moderate";
        if (uv < 8.0) return "High";
        if (uv < 11.0) return "Very high";
        return "Extreme";
    }

    public static double computeDewPointC(double tempC, int humidityPercent) {
        if (Double.isNaN(tempC) || humidityPercent <= 0 || humidityPercent > 100) {
            return Double.NaN;
        }
        double a = 17.27;
        double b = 237.7;
        double alpha = ((a * tempC) / (b + tempC)) + Math.log(humidityPercent / 100.0);
        return (b * alpha) / (a - alpha);
    }

    public static String dewPointComfortLabel(double dewC) {
        if (Double.isNaN(dewC)) return "";
        if (dewC < 10.0) return "Crisp & dry";
        if (dewC < 16.0) return "Comfortable";
        if (dewC < 20.0) return "Slightly humid";
        if (dewC < 24.0) return "Muggy";
        return "Oppressive";
    }

    public static String formatWind(double kmh, WindUnit unit) {
        if (Double.isNaN(kmh)) return "—";
        WindUnit u = unit != null ? unit : WindUnit.KMH;
        double val;
        switch (u) {
            case MPH:
                val = kmh * 0.621371;
                return String.format(java.util.Locale.US, "%.0f %s", val, u.label);
            case MS:
                val = kmh / 3.6;
                return String.format(java.util.Locale.US, "%.1f %s", val, u.label);
            case KMH:
            default:
                return String.format(java.util.Locale.US, "%.0f %s", kmh, u.label);
        }
    }

    public static MoonInfo computeMoonPhase(String dateIso) {
        long millis = System.currentTimeMillis();
        if (dateIso != null && dateIso.length() >= 10) {
            try {
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
                sdf.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                java.util.Date parsed = sdf.parse(dateIso.substring(0, 10));
                if (parsed != null) {
                    millis = parsed.getTime() + 12L * 3600L * 1000L;
                }
            } catch (Exception ignored) {
            }
        }
        final double refNewMoonMs = 947182440000.0; // 2000-01-06T18:14:00Z
        final double synodicMonthMs = 29.53058867 * 86400000.0;
        double cycles = (millis - refNewMoonMs) / synodicMonthMs;
        double phase = ((cycles % 1.0) + 1.0) % 1.0;
        int illum = (int) Math.round((1.0 - Math.cos(phase * 2.0 * Math.PI)) * 50.0);
        String name;
        if (phase < 0.0625 || phase >= 0.9375) name = "New Moon";
        else if (phase < 0.1875) name = "Waxing Crescent";
        else if (phase < 0.3125) name = "First Quarter";
        else if (phase < 0.4375) name = "Waxing Gibbous";
        else if (phase < 0.5625) name = "Full Moon";
        else if (phase < 0.6875) name = "Waning Gibbous";
        else if (phase < 0.8125) name = "Last Quarter";
        else name = "Waning Crescent";
        return new MoonInfo(name, phase, illum);
    }

    public static String beaufortLabel(double kmh) {
        if (Double.isNaN(kmh) || kmh < 0) return "";
        if (kmh < 2.0) return "Calm";
        if (kmh < 6.0) return "Light air";
        if (kmh < 12.0) return "Light breeze";
        if (kmh < 20.0) return "Gentle breeze";
        if (kmh < 29.0) return "Moderate breeze";
        if (kmh < 39.0) return "Fresh breeze";
        if (kmh < 50.0) return "Strong breeze";
        if (kmh < 62.0) return "Near gale";
        if (kmh < 75.0) return "Gale";
        return "Storm force";
    }

    public static String visibilityLabel(double meters) {
        if (Double.isNaN(meters) || meters < 0) return "";
        if (meters < 2000.0) return "Poor";
        if (meters < 6000.0) return "Moderate";
        if (meters < 12000.0) return "Good";
        return "Clear";
    }

    public static String buildMinutelySummary(List<MinutelyPoint> minutely) {
        if (minutely == null || minutely.isEmpty()) return "";
        int firstWet = -1;
        int lastWet = -1;
        double peak = 0.0;
        for (int i = 0; i < minutely.size(); i++) {
            double p = minutely.get(i).precipitationMm;
            if (p > 0.05) {
                if (firstWet < 0) firstWet = i;
                lastWet = i;
                if (p > peak) peak = p;
            }
        }
        if (firstWet < 0) return "";
        String intensity = peak >= 2.0 ? "Heavy precipitation"
                : (peak >= 0.5 ? "Moderate rain" : "Light rain");
        if (firstWet == 0) {
            if (lastWet == minutely.size() - 1) {
                return intensity + " continuing for the next 2 hours";
            }
            int endMin = (lastWet + 1) * 15;
            return intensity + " stopping in ~" + endMin + " min";
        }
        int startMin = firstWet * 15;
        return intensity + " starting in ~" + startMin + " min";
    }

    public static List<Advisory> buildAdvisories(WeatherBundle bundle, WindUnit windUnit) {
        List<Advisory> list = new ArrayList<>();
        if (bundle == null) return list;
        CurrentWeather cw = bundle.current;
        AirQuality aq = bundle.airQuality;

        if (cw.weatherCode >= 95) {
            list.add(new Advisory("Thunderstorm Alert",
                    "Active thunderstorm nearby. Avoid open areas and tall objects.", 0xFFF59E0B));
        } else if (cw.weatherCode == 65 || cw.weatherCode == 82 || cw.weatherCode == 67) {
            list.add(new Advisory("Heavy Precipitation",
                    "Heavy or freezing rain expected. Watch for slick roads and low visibility.", 0xFF38BDF8));
        }
        if ((!Double.isNaN(cw.windGustsKmh) && cw.windGustsKmh >= 55.0)
                || (!Double.isNaN(cw.windSpeedKmh) && cw.windSpeedKmh >= 45.0)) {
            double peak = !Double.isNaN(cw.windGustsKmh) ? cw.windGustsKmh : cw.windSpeedKmh;
            list.add(new Advisory("High Wind Advisory",
                    "Strong gusts up to " + formatWind(peak, windUnit) + ". Secure loose outdoor items.", 0xFFFB923C));
        }
        if (cw.isDay && ((!Double.isNaN(cw.temperatureC) && cw.temperatureC >= 36.0)
                || (!Double.isNaN(cw.apparentTempC) && cw.apparentTempC >= 38.0))) {
            list.add(new Advisory("Heat Advisory",
                    "Extreme heat levels. Stay hydrated and limit midday sun exposure.", 0xFFEF4444));
        }
        if (!Double.isNaN(cw.todayMinC) && cw.todayMinC <= 0.0) {
            list.add(new Advisory("Freeze / Frost Watch",
                    "Temperatures near or below freezing. Dress warmly and watch for ice.", 0xFF60A5FA));
        }
        if (aq.usAqi >= 151) {
            list.add(new Advisory("Air Quality Alert",
                    aqiCategory(aq.usAqi) + " (" + aq.usAqi + " US AQI). Limit prolonged outdoor exertion.",
                    aqiColor(aq.usAqi)));
        }
        if (!Double.isNaN(cw.uvIndexMax) && cw.uvIndexMax >= 8.0) {
            list.add(new Advisory("High UV Advisory",
                    String.format(java.util.Locale.US, "UV peaks at %.0f (%s). Wear SPF and sunglasses.",
                            cw.uvIndexMax, uvCategory(cw.uvIndexMax).toLowerCase(java.util.Locale.US)),
                    0xFFFBBF24));
        }
        return list;
    }

    public static String buildSmartInsight(WeatherBundle bundle, boolean useFahrenheit) {
        return buildSmartInsight(bundle, useFahrenheit, WindUnit.KMH);
    }

    public static String buildSmartInsight(WeatherBundle bundle, boolean useFahrenheit, WindUnit windUnit) {
        if (bundle == null) return "";
        CurrentWeather cw = bundle.current;
        AirQuality aq = bundle.airQuality;

        if (cw.weatherCode >= 95) {
            return "Thunderstorm activity — stay indoors and avoid open areas.";
        }
        if (cw.isDay && ((!Double.isNaN(cw.temperatureC) && cw.temperatureC >= 36.0)
                || (!Double.isNaN(cw.apparentTempC) && cw.apparentTempC >= 38.0))) {
            return "Heat wave conditions — stay hydrated and limit midday sun exposure.";
        }
        if (!Double.isNaN(cw.todayMinC) && cw.todayMinC <= 0.0 && cw.temperatureC <= 4.0) {
            return "Frost / freezing temperatures expected — dress in warm layers.";
        }
        if (aq.usAqi >= 151) {
            return "Air quality is " + aqiCategory(aq.usAqi).toLowerCase(java.util.Locale.US)
                    + " (" + aq.usAqi + " AQI) — reduce prolonged outdoor exertion.";
        }
        if (!Double.isNaN(cw.uvIndexMax) && cw.uvIndexMax >= 8.0) {
            return String.format(java.util.Locale.US,
                    "UV peaks at %.0f (%s) today — sun protection recommended.",
                    cw.uvIndexMax, uvCategory(cw.uvIndexMax).toLowerCase(java.util.Locale.US));
        }
        for (int i = 0; i < Math.min(8, bundle.hourly.size()); i++) {
            HourlyPoint hp = bundle.hourly.get(i);
            if (hp.precipProb >= 60 && hp.timeIso != null && hp.timeIso.length() >= 16) {
                return "Rain likely around " + hp.timeIso.substring(11, 16)
                        + " (" + hp.precipProb + "% chance) — keep an umbrella handy.";
            }
        }
        if (!Double.isNaN(cw.windGustsKmh) && cw.windGustsKmh >= 40.0) {
            return "Breezy conditions with gusts up to " + formatWind(cw.windGustsKmh, windUnit) + ".";
        }
        if (!Double.isNaN(cw.todayMaxC) && !Double.isNaN(cw.todayMinC)) {
            double hi = useFahrenheit ? (cw.todayMaxC * 9.0 / 5.0 + 32.0) : cw.todayMaxC;
            double lo = useFahrenheit ? (cw.todayMinC * 9.0 / 5.0 + 32.0) : cw.todayMinC;
            return String.format(java.util.Locale.US,
                    "Today's range: %d° to %d° — %s.",
                    Math.round(lo), Math.round(hi),
                    weatherCodeLabel(cw.weatherCode).toLowerCase(java.util.Locale.US));
        }
        return "";
    }
}
