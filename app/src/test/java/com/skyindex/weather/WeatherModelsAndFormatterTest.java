package com.skyindex.weather;

import com.skyindex.weather.model.WeatherFormatter;
import com.skyindex.weather.model.WeatherModels;
import com.skyindex.weather.model.WeatherModels.Advisory;
import com.skyindex.weather.model.WeatherModels.AirQuality;
import com.skyindex.weather.model.WeatherModels.HourlyPoint;
import com.skyindex.weather.model.WeatherModels.MinutelyPoint;
import com.skyindex.weather.model.WeatherModels.PlaceLocation;
import com.skyindex.weather.model.WeatherModels.PrecipUnit;
import com.skyindex.weather.model.WeatherModels.PressUnit;
import com.skyindex.weather.model.WeatherModels.VisUnit;
import com.skyindex.weather.model.WeatherModels.WeatherBundle;
import com.skyindex.weather.model.WeatherModels.WeatherScene;
import com.skyindex.weather.model.WeatherModels.WindUnit;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class WeatherModelsAndFormatterTest {

    @Test
    public void physicsFormulas_handleValidAndEdgeInputs() {
        double dp = WeatherModels.computeDewPointC(25.0, 60);
        assertEquals(16.7, dp, 0.3);
        assertTrue(Double.isNaN(WeatherModels.computeDewPointC(Double.NaN, 50)));
        assertTrue(Double.isNaN(WeatherModels.computeDewPointC(20.0, 0)));

        double wb = WeatherModels.computeWetBulbC(30.0, 50);
        assertEquals(21.9, wb, 0.4);
        assertTrue(Double.isNaN(WeatherModels.computeWetBulbC(20.0, 2)));

        double vpd = WeatherModels.computeVpdKpa(25.0, 50);
        assertEquals(1.58, vpd, 0.1);
        assertTrue(Double.isNaN(WeatherModels.computeVpdKpa(25.0, -1)));

        double density = WeatherModels.computeAirDensityKgM3(1013.25, 15.0);
        assertEquals(1.225, density, 0.01);
        assertTrue(Double.isNaN(WeatherModels.computeAirDensityKgM3(-10.0, 15.0)));

        double absHum = WeatherModels.computeAbsoluteHumidityGm3(20.0, 50);
        assertEquals(8.65, absHum, 0.3);
        assertTrue(Double.isNaN(WeatherModels.computeAbsoluteHumidityGm3(Double.NaN, 50)));
    }

    @Test
    public void unitConversions_formatCorrectlyAndHandleNaN() {
        assertEquals("—", WeatherModels.formatWind(Double.NaN, WindUnit.KMH));
        assertEquals("36 km/h", WeatherModels.formatWind(36.0, WindUnit.KMH));
        assertEquals("10.0 m/s", WeatherModels.formatWind(36.0, WindUnit.MS));
        assertEquals("62 mph", WeatherModels.formatWind(100.0, WindUnit.MPH));

        assertEquals("—", WeatherModels.formatPrecip(Double.NaN, PrecipUnit.MM));
        assertEquals("25.4 mm", WeatherModels.formatPrecip(25.4, PrecipUnit.MM));
        assertEquals("1.00 in", WeatherModels.formatPrecip(25.4, PrecipUnit.IN));

        assertEquals("—", WeatherModels.formatVisibility(Double.NaN, VisUnit.KM));
        assertEquals("10.0 km", WeatherModels.formatVisibility(10000.0, VisUnit.KM));
        assertEquals("6.2 mi", WeatherModels.formatVisibility(10000.0, VisUnit.MI));

        assertEquals("—", WeatherModels.formatPressure(Double.NaN, PressUnit.HPA));
        assertEquals("1013 hPa", WeatherModels.formatPressure(1013.2, PressUnit.HPA));
        assertEquals("29.92 inHg", WeatherModels.formatPressure(1013.25, PressUnit.INHG));
        assertEquals("760 mmHg", WeatherModels.formatPressure(1013.25, PressUnit.MMHG));
    }

    @Test
    public void weatherSceneResolve_prioritizesSevereAndAtmosphericScenes() {
        assertEquals(WeatherScene.THUNDERSTORM, WeatherScene.resolve(95, true, 25, 25, 10000, 20, 5));
        assertEquals(WeatherScene.SNOW, WeatherScene.resolve(73, true, -2, -5, 4000, 20, 5));
        assertEquals(WeatherScene.RAIN, WeatherScene.resolve(61, false, 12, 12, 8000, 20, 5));
        assertEquals(WeatherScene.FOG, WeatherScene.resolve(45, true, 10, 10, 500, 20, 5));
        assertEquals(WeatherScene.HAZE, WeatherScene.resolve(0, true, 28, 29, 3000, 40, 10));
        assertEquals(WeatherScene.HAZE, WeatherScene.resolve(0, true, 28, 29, 12000, 180, 60));
        assertEquals(WeatherScene.HEAT_WAVE, WeatherScene.resolve(0, true, 37, 40, 15000, 20, 5));
        assertEquals(WeatherScene.BRIGHT_SUNLIGHT, WeatherScene.resolve(0, true, 24, 24, 15000, 20, 5));
        assertEquals(WeatherScene.CLEAR_NIGHT, WeatherScene.resolve(1, false, 18, 18, 15000, 20, 5));
        assertEquals(WeatherScene.CLOUDY, WeatherScene.resolve(3, true, 18, 18, 15000, 20, 5));
    }

    @Test
    public void buildAdvisories_triggersAndHandlesNullBundle() {
        assertTrue(WeatherModels.buildAdvisories(null, WindUnit.KMH).isEmpty());

        WeatherBundle bundle = new WeatherBundle();
        bundle.current.weatherCode = 95;
        bundle.current.windGustsKmh = 65.0;
        bundle.current.isDay = true;
        bundle.current.temperatureC = 37.0;
        bundle.current.todayMinC = 0.0;
        bundle.current.uvIndexMax = 9.0;
        bundle.airQuality.usAqi = 175;

        List<Advisory> advs = WeatherModels.buildAdvisories(bundle, WindUnit.KMH);
        assertEquals(6, advs.size());
        assertEquals("Thunderstorm Alert", advs.get(0).title);
    }

    @Test
    public void buildMinutelySummary_handlesDryStartingStoppingAndContinuing() {
        assertEquals("", WeatherModels.buildMinutelySummary(null));
        assertEquals("", WeatherModels.buildMinutelySummary(new ArrayList<>()));

        List<MinutelyPoint> dry = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            MinutelyPoint p = new MinutelyPoint();
            p.precipitationMm = 0.0;
            dry.add(p);
        }
        assertEquals("", WeatherModels.buildMinutelySummary(dry));

        dry.get(2).precipitationMm = 0.8;
        assertEquals("Moderate rain starting in ~30 min", WeatherModels.buildMinutelySummary(dry));

        dry.get(0).precipitationMm = 2.5;
        dry.get(1).precipitationMm = 1.0;
        assertEquals("Heavy precipitation stopping in ~45 min", WeatherModels.buildMinutelySummary(dry));

        for (MinutelyPoint p : dry) p.precipitationMm = 0.2;
        assertEquals("Light rain continuing for the next 2 hours", WeatherModels.buildMinutelySummary(dry));
    }

    @Test
    public void weatherFormatter_formatsTempClockAndShareSummary() {
        assertEquals("—", WeatherFormatter.formatTemp(Double.NaN, false));
        assertEquals("20°", WeatherFormatter.formatTemp(20.0, false));
        assertEquals("68°", WeatherFormatter.formatTemp(20.0, true));

        assertEquals("—", WeatherFormatter.formatClock(null, false));
        assertEquals("00:05", WeatherFormatter.formatClock("2026-12-03T00:05", false));
        assertEquals("12:05 AM", WeatherFormatter.formatClock("2026-12-03T00:05", true));
        assertEquals("1:30 PM", WeatherFormatter.formatClock("2026-12-03T13:30", true));

        assertEquals("3° warmer than yesterday", WeatherFormatter.formatYesterdayComparison(25.0, 22.0, false));
        assertEquals("2° cooler than yesterday", WeatherFormatter.formatYesterdayComparison(20.0, 22.0, false));
        assertEquals("", WeatherFormatter.formatYesterdayComparison(20.0, Double.NaN, false));

        List<HourlyPoint> hourly = new ArrayList<>();
        HourlyPoint h1 = new HourlyPoint();
        h1.temperatureC = 10.0;
        HourlyPoint h2 = new HourlyPoint();
        h2.temperatureC = 20.0;
        hourly.add(h1);
        hourly.add(h2);
        assertEquals("10° – 20°", WeatherFormatter.formatHourlyRangeBadge(hourly, false));

        AirQuality aq = new AirQuality();
        aq.pollenGrass = 12.0;
        aq.pollenBirch = 5.0;
        assertEquals("Grass 12 · Birch 5", WeatherFormatter.formatPollenSummary(aq));

        WeatherBundle bundle = new WeatherBundle();
        bundle.location = new PlaceLocation("Tokyo", "Japan", 35.68, 139.76, false);
        bundle.current.temperatureC = 15.0;
        bundle.current.apparentTempC = 14.0;
        bundle.current.todayMaxC = 18.0;
        bundle.current.todayMinC = 9.0;
        bundle.current.weatherCode = 0;
        bundle.current.localTimeIso = "2026-12-03T14:00";
        String summary = WeatherFormatter.buildShareSummary(bundle, WindUnit.KMH, false, false);
        assertTrue(summary.contains("Tokyo (Japan)"));
        assertTrue(summary.contains("15° · Clear"));
    }
}
