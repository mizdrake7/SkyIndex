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

    public static final class CurrentWeather {
        public double temperatureC = Double.NaN;
        public double apparentTempC = Double.NaN;
        public int humidityPercent = -1;
        public boolean isDay = true;
        public double precipitationMm = Double.NaN;
        public int weatherCode = 0;
        public int cloudCoverPercent = -1;
        public double surfacePressureHpa = Double.NaN;
        public double windSpeedKmh = Double.NaN;
        public double windGustsKmh = Double.NaN;
        public int windDirectionDeg = -1;
        public double visibilityMeters = Double.NaN;
        public double uvIndex = Double.NaN;
        public double uvIndexMax = Double.NaN;
        public double todayMaxC = Double.NaN;
        public double todayMinC = Double.NaN;
        public String sunriseIso = "";
        public String sunsetIso = "";
        public String localTimeIso = "";
        public String timezone = "";
    }

    public static final class AirQuality {
        public int usAqi = -1;
        public double pm25 = Double.NaN;
        public double pm10 = Double.NaN;

        public boolean hasData() {
            return usAqi >= 0 || !Double.isNaN(pm25) || !Double.isNaN(pm10);
        }
    }

    public static final class HourlyPoint {
        public String timeIso = "";
        public double temperatureC = Double.NaN;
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
        public double uvIndexMax = Double.NaN;
        public String sunriseIso = "";
        public String sunsetIso = "";
    }

    public static final class WeatherBundle {
        public PlaceLocation location;
        public CurrentWeather current = new CurrentWeather();
        public AirQuality airQuality = new AirQuality();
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

    public static String uvCategory(double uv) {
        if (Double.isNaN(uv)) return "";
        if (uv < 3.0) return "Low";
        if (uv < 6.0) return "Moderate";
        if (uv < 8.0) return "High";
        if (uv < 11.0) return "Very high";
        return "Extreme";
    }

    public static String buildSmartInsight(WeatherBundle bundle, boolean useFahrenheit) {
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
            return String.format(java.util.Locale.US,
                    "Breezy conditions with gusts up to %.0f km/h.", cw.windGustsKmh);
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
