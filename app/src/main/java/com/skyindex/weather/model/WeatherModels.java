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

    public enum PrecipUnit {
        MM("mm"),
        IN("in");

        public final String label;

        PrecipUnit(String label) {
            this.label = label;
        }

        public static PrecipUnit fromKey(String key) {
            return "in".equalsIgnoreCase(key) ? IN : MM;
        }
    }

    public enum VisUnit {
        KM("km"),
        MI("mi");

        public final String label;

        VisUnit(String label) {
            this.label = label;
        }

        public static VisUnit fromKey(String key) {
            return "mi".equalsIgnoreCase(key) ? MI : KM;
        }
    }

    public enum PressUnit {
        HPA("hPa"),
        INHG("inHg"),
        MMHG("mmHg");

        public final String label;

        PressUnit(String label) {
            this.label = label;
        }

        public static PressUnit fromKey(String key) {
            if ("inhg".equalsIgnoreCase(key)) return INHG;
            if ("mmhg".equalsIgnoreCase(key)) return MMHG;
            return HPA;
        }
    }

    public enum WeatherModel {
        AUTO("", "Best Match (Auto)"),
        ECMWF("ecmwf_ifs025", "ECMWF IFS"),
        GFS("gfs_seamless", "NOAA GFS"),
        ICON("icon_seamless", "DWD ICON");

        public final String apiValue;
        public final String displayName;

        WeatherModel(String apiValue, String displayName) {
            this.apiValue = apiValue;
            this.displayName = displayName;
        }

        public static WeatherModel fromKey(String key) {
            if ("ECMWF".equalsIgnoreCase(key)) return ECMWF;
            if ("GFS".equalsIgnoreCase(key)) return GFS;
            if ("ICON".equalsIgnoreCase(key)) return ICON;
            return AUTO;
        }
    }

    public static final class MoonInfo {
        public final String phaseName;
        public final double phaseFraction; // 0 = New, 0.5 = Full, 1 = New
        public final int illuminationPercent;
        public final double lunarAgeDays;
        public final int daysToFullMoon;
        public final int daysToNewMoon;

        public MoonInfo(String phaseName, double phaseFraction, int illuminationPercent,
                        double lunarAgeDays, int daysToFullMoon, int daysToNewMoon) {
            this.phaseName = phaseName;
            this.phaseFraction = phaseFraction;
            this.illuminationPercent = illuminationPercent;
            this.lunarAgeDays = lunarAgeDays;
            this.daysToFullMoon = daysToFullMoon;
            this.daysToNewMoon = daysToNewMoon;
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
        public double freezingLevelM = Double.NaN;
        public double elevationM = Double.NaN;
        public double solarRadiationWm2 = Double.NaN;
        public double capeJkg = Double.NaN;
        public double vpdKpa = Double.NaN;
        public double uvIndex = Double.NaN;
        public double uvIndexMax = Double.NaN;
        public double todayMaxC = Double.NaN;
        public double todayMinC = Double.NaN;
        public double yesterdayMaxC = Double.NaN;
        public String yesterdaySunriseIso = "";
        public String yesterdaySunsetIso = "";
        public double sunshineDurationSec = Double.NaN;
        public double precipitationHours = Double.NaN;
        public String sunriseIso = "";
        public String sunsetIso = "";
        public String localTimeIso = "";
        public String timezone = "";
    }

    public static final class AirQuality {
        public int usAqi = -1;
        public int euAqi = -1;
        public int usAqiMinToday = -1;
        public int usAqiMaxToday = -1;
        public double pm25 = Double.NaN;
        public double pm10 = Double.NaN;
        public double ozone = Double.NaN;
        public double no2 = Double.NaN;
        public double so2 = Double.NaN;
        public double co = Double.NaN;
        public double dust = Double.NaN;
        public double aod = Double.NaN;
        public double pollenAlder = Double.NaN;
        public double pollenBirch = Double.NaN;
        public double pollenGrass = Double.NaN;
        public double pollenMugwort = Double.NaN;
        public double pollenOlive = Double.NaN;
        public double pollenRagweed = Double.NaN;

        public boolean hasData() {
            return usAqi >= 0 || euAqi >= 0 || !Double.isNaN(pm25) || !Double.isNaN(pm10)
                    || !Double.isNaN(ozone) || !Double.isNaN(no2) || !Double.isNaN(so2)
                    || !Double.isNaN(co) || !Double.isNaN(dust) || !Double.isNaN(aod);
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
        public int cloudCoverPercent = -1;
        public double windSpeedKmh = Double.NaN;
        public double windGustsKmh = Double.NaN;
        public double precipitationMm = Double.NaN;
        public double freezingLevelM = Double.NaN;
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
        public double snowfallSumCm = Double.NaN;
        public double precipitationHours = Double.NaN;
        public double sunshineDurationSec = Double.NaN;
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
        public String modelLabel = "";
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

    public static String primaryPollutantLabel(AirQuality aq) {
        if (aq == null) return "";
        String bestName = "";
        double bestRatio = 0.0;
        if (!Double.isNaN(aq.pm25) && aq.pm25 / 15.0 > bestRatio) {
            bestRatio = aq.pm25 / 15.0;
            bestName = "PM₂.₅";
        }
        if (!Double.isNaN(aq.pm10) && aq.pm10 / 45.0 > bestRatio) {
            bestRatio = aq.pm10 / 45.0;
            bestName = "PM₁₀";
        }
        if (!Double.isNaN(aq.ozone) && aq.ozone / 100.0 > bestRatio) {
            bestRatio = aq.ozone / 100.0;
            bestName = "O₃";
        }
        if (!Double.isNaN(aq.no2) && aq.no2 / 25.0 > bestRatio) {
            bestRatio = aq.no2 / 25.0;
            bestName = "NO₂";
        }
        if (!Double.isNaN(aq.so2) && aq.so2 / 40.0 > bestRatio) {
            bestRatio = aq.so2 / 40.0;
            bestName = "SO₂";
        }
        return bestRatio > 0.25 ? bestName : "";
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

    public static String formatPrecip(double mm, PrecipUnit unit) {
        if (Double.isNaN(mm)) return "—";
        PrecipUnit u = unit != null ? unit : PrecipUnit.MM;
        if (u == PrecipUnit.IN) {
            return String.format(java.util.Locale.US, "%.2f in", mm / 25.4);
        }
        return String.format(java.util.Locale.US, "%.1f mm", mm);
    }

    public static String formatVisibility(double meters, VisUnit unit) {
        if (Double.isNaN(meters)) return "—";
        VisUnit u = unit != null ? unit : VisUnit.KM;
        if (u == VisUnit.MI) {
            return String.format(java.util.Locale.US, "%.1f mi", (meters / 1000.0) * 0.621371);
        }
        return String.format(java.util.Locale.US, "%.1f km", meters / 1000.0);
    }

    public static String formatPressure(double hpa, PressUnit unit) {
        if (Double.isNaN(hpa)) return "—";
        PressUnit u = unit != null ? unit : PressUnit.HPA;
        switch (u) {
            case INHG:
                return String.format(java.util.Locale.US, "%.2f inHg", hpa * 0.02953);
            case MMHG:
                return String.format(java.util.Locale.US, "%.0f mmHg", hpa * 0.750062);
            case HPA:
            default:
                return String.format(java.util.Locale.US, "%.0f hPa", hpa);
        }
    }

    public static double computeWetBulbC(double tempC, int humidityPercent) {
        if (Double.isNaN(tempC) || humidityPercent < 5 || humidityPercent > 100) {
            return Double.NaN;
        }
        double rh = humidityPercent;
        return tempC * Math.atan(0.151977 * Math.sqrt(rh + 8.313659))
                + Math.atan(tempC + rh)
                - Math.atan(rh - 1.676331)
                + 0.00391838 * Math.pow(rh, 1.5) * Math.atan(0.023101 * rh)
                - 4.686035;
    }

    public static double computeAirDensityKgM3(double pressureHpa, double tempC) {
        if (Double.isNaN(pressureHpa) || Double.isNaN(tempC) || pressureHpa <= 0) {
            return Double.NaN;
        }
        double tK = tempC + 273.15;
        if (tK <= 0) return Double.NaN;
        return (pressureHpa * 100.0) / (287.05 * tK);
    }

    public static double computeAbsoluteHumidityGm3(double tempC, int humidityPercent) {
        if (Double.isNaN(tempC) || humidityPercent < 0 || humidityPercent > 100) {
            return Double.NaN;
        }
        double tK = tempC + 273.15;
        if (tK <= 0) return Double.NaN;
        double es = 6.112 * Math.exp((17.67 * tempC) / (tempC + 243.5));
        double e = es * (humidityPercent / 100.0);
        return (e * 216.68) / tK;
    }

    public static double computeVpdKpa(double tempC, int humidityPercent) {
        if (Double.isNaN(tempC) || humidityPercent < 0 || humidityPercent > 100) {
            return Double.NaN;
        }
        double es = 0.6108 * Math.exp((17.27 * tempC) / (tempC + 237.3));
        double ea = es * (humidityPercent / 100.0);
        return Math.max(0.0, es - ea);
    }

    public static String capeCategory(double cape) {
        if (Double.isNaN(cape) || cape < 0) return "";
        if (cape < 300.0) return "Stable";
        if (cape < 1000.0) return "Marginal";
        if (cape < 2500.0) return "Moderate storm energy";
        return "High storm potential";
    }

    public static String vpdCategory(double vpd) {
        if (Double.isNaN(vpd) || vpd < 0) return "";
        if (vpd < 0.4) return "Humid air";
        if (vpd <= 1.2) return "Balanced";
        if (vpd <= 1.6) return "Dry air";
        return "Very dry";
    }

    public static String solarCategory(double wm2) {
        if (Double.isNaN(wm2) || wm2 < 0) return "";
        if (wm2 <= 10.0) return "Night / dark";
        if (wm2 < 200.0) return "Low";
        if (wm2 < 600.0) return "Moderate";
        if (wm2 < 850.0) return "Strong";
        return "Intense";
    }

    public static MoonInfo computeMoonPhase(String dateIso) {
        return AstronomyCalculator.computeMoonInfo(dateIso);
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
