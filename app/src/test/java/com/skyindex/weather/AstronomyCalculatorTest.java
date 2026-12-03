package com.skyindex.weather;

import com.skyindex.weather.model.AstronomyCalculator;
import com.skyindex.weather.model.AstronomyCalculator.SolarDetails;
import com.skyindex.weather.model.WeatherModels.MoonInfo;

import org.junit.Test;

import static org.junit.Assert.*;

public class AstronomyCalculatorTest {

    @Test
    public void computeMoonInfo_validDates_staysWithinBounds() {
        String[] dates = {"2026-01-03", "2026-03-20T12:00", "2026-06-21", "2026-12-03T09:30"};
        for (String d : dates) {
            MoonInfo info = AstronomyCalculator.computeMoonInfo(d);
            assertNotNull(info);
            assertNotNull(info.phaseName);
            assertFalse(info.phaseName.isEmpty());
            assertTrue(info.phaseFraction >= 0.0 && info.phaseFraction < 1.0);
            assertTrue(info.illuminationPercent >= 0 && info.illuminationPercent <= 100);
            assertTrue(info.lunarAgeDays >= 0.0 && info.lunarAgeDays < 29.6);
            assertTrue(info.daysToFullMoon >= 0 && info.daysToFullMoon <= 30);
            assertTrue(info.daysToNewMoon >= 0 && info.daysToNewMoon <= 30);
        }
    }

    @Test
    public void computeMoonInfo_invalidOrNullDate_fallsBackGracefully() {
        MoonInfo m1 = AstronomyCalculator.computeMoonInfo(null);
        MoonInfo m2 = AstronomyCalculator.computeMoonInfo("bad-date");
        assertNotNull(m1.phaseName);
        assertNotNull(m2.phaseName);
        assertTrue(m1.illuminationPercent >= 0 && m1.illuminationPercent <= 100);
        assertTrue(m2.illuminationPercent >= 0 && m2.illuminationPercent <= 100);
    }

    @Test
    public void computeSolarDetails_computesNoonDaylightAndDelta() {
        SolarDetails solar = AstronomyCalculator.computeSolarDetails(
                40.0,
                "2026-06-21T10:00",
                "2026-06-21T05:30",
                "2026-06-21T20:30",
                "2026-06-20T05:31",
                "2026-06-20T20:29",
                false
        );
        assertEquals("13:00", solar.solarNoon);
        assertEquals("06:20", solar.morningGoldenEnd);
        assertEquals("19:40", solar.eveningGoldenStart);
        assertEquals(900, solar.daylightMinutes);
        assertTrue(solar.hasDaylightDelta);
        assertEquals(2, solar.daylightDeltaMinutes);
        assertEquals("10h 30m left", solar.remainingLabel);
        assertFalse(Double.isNaN(solar.maxElevationDeg));
        assertTrue(solar.maxElevationDeg > 70.0 && solar.maxElevationDeg <= 90.0);
    }

    @Test
    public void computeSolarDetails_12HourAndBeforeAfterSunset() {
        SolarDetails before = AstronomyCalculator.computeSolarDetails(
                51.5,
                "2026-03-20T05:00",
                "2026-03-20T06:00",
                "2026-03-20T18:00",
                "",
                "",
                true
        );
        assertEquals("12:00 PM", before.solarNoon);
        assertEquals("Sunrise in 1h 0m", before.remainingLabel);
        assertFalse(before.hasDaylightDelta);

        SolarDetails after = AstronomyCalculator.computeSolarDetails(
                51.5,
                "2026-03-20T20:00",
                "2026-03-20T06:00",
                "2026-03-20T18:00",
                "",
                "",
                true
        );
        assertEquals("After sunset", after.remainingLabel);
    }

    @Test
    public void computeSolarDetails_invalidIso_returnsDefaults() {
        SolarDetails solar = AstronomyCalculator.computeSolarDetails(
                Double.NaN, "bad", null, "", "", "", false
        );
        assertEquals("—", solar.solarNoon);
        assertEquals(-1, solar.daylightMinutes);
        assertTrue(Double.isNaN(solar.maxElevationDeg));
        assertEquals("", solar.remainingLabel);
    }

    @Test
    public void computeStargazingQuality_coversAllConditions() {
        assertEquals("Poor · Precipitation", AstronomyCalculator.computeStargazingQuality(10, 10000, 0.5, 10));
        assertEquals("Unavailable", AstronomyCalculator.computeStargazingQuality(-1, 10000, 0.0, 10));
        assertEquals("Poor · Overcast", AstronomyCalculator.computeStargazingQuality(80, 10000, 0.0, 10));
        assertEquals("Fair · Partly cloudy", AstronomyCalculator.computeStargazingQuality(50, 10000, 0.0, 10));
        assertEquals("Fair · Hazy air", AstronomyCalculator.computeStargazingQuality(10, 4000, 0.0, 10));
        assertEquals("Excellent · Clear & dark", AstronomyCalculator.computeStargazingQuality(10, 12000, 0.0, 20));
        assertEquals("Good · Clear (bright moon)", AstronomyCalculator.computeStargazingQuality(10, 12000, 0.0, 80));
    }

    @Test
    public void formatDuration_formatsHoursAndMinutes() {
        assertEquals("", AstronomyCalculator.formatDuration(-5));
        assertEquals("45m", AstronomyCalculator.formatDuration(45));
        assertEquals("2h 5m", AstronomyCalculator.formatDuration(125));
    }
}
