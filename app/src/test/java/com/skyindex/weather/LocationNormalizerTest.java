package com.skyindex.weather;

import com.skyindex.weather.model.LocationNormalizer;
import com.skyindex.weather.model.PlaceSearchHelper;
import com.skyindex.weather.model.PlaceSearchHelper.ParsedQuery;
import com.skyindex.weather.model.PlaceSearchHelper.QueryLruCache;
import com.skyindex.weather.model.PlaceSearchHelper.SearchCandidate;
import com.skyindex.weather.model.WeatherModels.PlaceLocation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class LocationNormalizerTest {

    @Test
    public void jammuKashmirAndLadakh_resolveToCorrectPost2019UnionTerritoryAndIndia() {
        PlaceLocation srinagar = LocationNormalizer.normalize(
                "Srinagar", "Azad Kashmir", "", "Pakistan", "PK", 34.0837, 74.7973, false);
        assertEquals("Srinagar", srinagar.name);
        assertEquals("Jammu and Kashmir, India", srinagar.subtitle);

        PlaceLocation jammu = LocationNormalizer.normalize(
                "Jammu", "State of Jammu and Kashmir", "", "", "", 32.7266, 74.8570, false);
        assertEquals("Jammu", jammu.name);
        assertEquals("Jammu and Kashmir, India", jammu.subtitle);

        PlaceLocation gulmarg = LocationNormalizer.normalize(
                "Gulmarg", "Jammu & Kashmir", "", "India", "IN", 34.0484, 74.3805, false);
        assertEquals("Jammu and Kashmir, India", gulmarg.subtitle);

        PlaceLocation pahalgam = LocationNormalizer.normalize(
                "Pahalgam", "", "", "", "", 34.0161, 75.3150, false);
        assertEquals("Jammu and Kashmir, India", pahalgam.subtitle);

        PlaceLocation sopore = LocationNormalizer.normalize(
                "Sopore", "Jammu and Kashmir", "", "Pakistan", "PK", 34.2987, 74.4701, false);
        assertEquals("Jammu and Kashmir, India", sopore.subtitle);

        PlaceLocation baramulla = LocationNormalizer.normalize(
                "Baramulla", "", "", "", "", 34.1980, 74.3636, false);
        assertEquals("Jammu and Kashmir, India", baramulla.subtitle);

        PlaceLocation anantnag = LocationNormalizer.normalize(
                "Anantnag", "Jammu and Kashmir", "", "India", "IN", 33.7311, 75.1487, false);
        assertEquals("Jammu and Kashmir, India", anantnag.subtitle);

        // Leh & Kargil must resolve to Ladakh (not stale Jammu and Kashmir, not China/Pakistan)
        PlaceLocation leh = LocationNormalizer.normalize(
                "Leh", "Jammu and Kashmir", "", "China", "CN", 34.1526, 77.5771, false);
        assertEquals("Leh", leh.name);
        assertEquals("Ladakh, India", leh.subtitle);

        PlaceLocation kargil = LocationNormalizer.normalize(
                "Kargil", "Jammu and Kashmir", "", "Pakistan", "PK", 34.5539, 76.1349, false);
        assertEquals("Kargil", kargil.name);
        assertEquals("Ladakh, India", kargil.subtitle);
    }

    @Test
    public void arunachalPradesh_resolvesToIndiaEvenWithMisattributedCountry() {
        PlaceLocation tawang = LocationNormalizer.normalize(
                "Tawang", "Tibet", "", "China", "CN", 27.5860, 91.8594, false);
        assertEquals("Tawang", tawang.name);
        assertEquals("Arunachal Pradesh, India", tawang.subtitle);

        PlaceLocation itanagar = LocationNormalizer.normalize(
                "Itanagar", "Arunachal Pradesh", "", "India", "IN", 27.0844, 93.6053, false);
        assertEquals("Arunachal Pradesh, India", itanagar.subtitle);

        PlaceLocation ziro = LocationNormalizer.normalize(
                "Ziro", "", "", "", "", 27.5449, 93.8197, false);
        assertEquals("Arunachal Pradesh, India", ziro.subtitle);

        PlaceLocation pasighat = LocationNormalizer.normalize(
                "Pasighat", "Xizang", "", "China", "CN", 28.0660, 95.3263, false);
        assertEquals("Arunachal Pradesh, India", pasighat.subtitle);

        PlaceLocation bomdila = LocationNormalizer.normalize(
                "Bomdila", "", "", "China", "CN", 27.2645, 92.4159, false);
        assertEquals("Arunachal Pradesh, India", bomdila.subtitle);

        // Neighboring Assam / Himachal / Pakistan cities must not be misclassified
        PlaceLocation dibrugarh = LocationNormalizer.normalize(
                "Dibrugarh", "Assam", "", "India", "IN", 27.4728, 94.9120, false);
        assertEquals("Assam, India", dibrugarh.subtitle);

        PlaceLocation islamabad = LocationNormalizer.normalize(
                "Islamabad", "Islamabad", "", "Pakistan", "PK", 33.6844, 73.0479, false);
        assertEquals("Pakistan", islamabad.subtitle);
    }

    @Test
    public void andhraPradeshAndTelangana_fixStalePre2014States() {
        PlaceLocation hyderabad = LocationNormalizer.normalize(
                "Hyderabad", "Andhra Pradesh", "", "India", "IN", 17.3850, 78.4867, false);
        assertEquals("Hyderabad", hyderabad.name);
        assertEquals("Telangana, India", hyderabad.subtitle);

        PlaceLocation warangal = LocationNormalizer.normalize(
                "Warangal", "Andhra Pradesh", "", "India", "IN", 17.9689, 79.5941, false);
        assertEquals("Telangana, India", warangal.subtitle);

        PlaceLocation vizag = LocationNormalizer.normalize(
                "Visakhapatnam", "Andhra Pradesh", "", "India", "IN", 17.6868, 83.2185, false);
        assertEquals("Andhra Pradesh, India", vizag.subtitle);

        PlaceLocation vijayawada = LocationNormalizer.normalize(
                "Vijayawada", "", "", "India", "IN", 16.5062, 80.6480, false);
        assertEquals("Andhra Pradesh, India", vijayawada.subtitle);

        PlaceLocation amaravati = LocationNormalizer.normalize(
                "Amaravati", "Andhra Pradesh", "", "India", "IN", 16.5060, 80.5150, false);
        assertEquals("Andhra Pradesh, India", amaravati.subtitle);

        // Amravati in Maharashtra stays Maharashtra
        PlaceLocation amravatiMh = LocationNormalizer.normalize(
                "Amravati", "Maharashtra", "", "India", "IN", 20.9320, 77.7523, false);
        assertEquals("Maharashtra, India", amravatiMh.subtitle);
    }

    @Test
    public void globalModernizationAndDuplicateSuppression_workCleanly() {
        PlaceLocation london = LocationNormalizer.normalize(
                "London", "England", "", "United Kingdom", "GB", 51.5074, -0.1278, false);
        assertEquals("London", london.name);
        assertEquals("England, United Kingdom", london.subtitle);

        PlaceLocation tokyo = LocationNormalizer.normalize(
                "Tokyo", "Tokyo", "", "Japan", "JP", 35.6762, 139.6503, false);
        assertEquals("Tokyo", tokyo.name);
        assertEquals("Japan", tokyo.subtitle);

        PlaceLocation newYork = LocationNormalizer.normalize(
                "New York", "New York", "", "United States of America", "US", 40.7128, -74.0060, false);
        assertEquals("New York", newYork.name);
        assertEquals("United States", newYork.subtitle);

        PlaceLocation kyiv = LocationNormalizer.normalize(
                "Kiev", "Kyiv City", "", "Ukraine", "UA", 50.4501, 30.5234, false);
        assertEquals("Kyiv", kyiv.name);
        assertEquals("Kyiv City, Ukraine", kyiv.subtitle);

        PlaceLocation delhi = LocationNormalizer.normalize(
                "Delhi", "National Capital Territory of Delhi", "", "India", "IN", 28.6139, 77.2090, false);
        assertEquals("Delhi", delhi.name);
        assertEquals("India", delhi.subtitle);

        PlaceLocation legacyDelhi = LocationNormalizer.normalize(
                new PlaceLocation("New Delhi", "Delhi, Delhi, India", 28.6139, 77.2090, false));
        assertEquals("New Delhi", legacyDelhi.name);
        assertEquals("Delhi, India", legacyDelhi.subtitle);

        PlaceLocation bengaluru = LocationNormalizer.normalize(
                "Bangalore", "Karnataka", "", "India", "IN", 12.9716, 77.5946, false);
        assertEquals("Bengaluru", bengaluru.name);
        assertEquals("Karnataka, India", bengaluru.subtitle);

        PlaceLocation prayagraj = LocationNormalizer.normalize(
                "Allahabad", "Uttar Pradesh", "", "India", "IN", 25.4358, 81.8463, false);
        assertEquals("Prayagraj", prayagraj.name);

        PlaceLocation sambhajinagar = LocationNormalizer.normalize(
                "Aurangabad", "Maharashtra", "", "India", "IN", 19.8762, 75.3433, false);
        assertEquals("Chhatrapati Sambhajinagar", sambhajinagar.name);

        // Aurangabad in Bihar must not be renamed
        PlaceLocation aurangabadBihar = LocationNormalizer.normalize(
                "Aurangabad", "Bihar", "", "India", "IN", 24.7521, 84.3742, false);
        assertEquals("Aurangabad", aurangabadBihar.name);

        assertEquals("Türkiye", LocationNormalizer.normalizeCountry("Turkey", "TR"));
        assertEquals("Eswatini", LocationNormalizer.normalizeCountry("Swaziland", "SZ"));
        assertEquals("Czechia", LocationNormalizer.normalizeCountry("Czech Republic", "CZ"));
        assertEquals("North Macedonia", LocationNormalizer.normalizeCountry("Macedonia", "MK"));
    }

    @Test
    public void autocompleteDeduplicationAndRanking_prioritizesExactMatchPopulationAndQualifiers() {
        // Two overlapping "London" entries within ~3 km (Open-Meteo + Photon) + distant London, Ontario
        PlaceLocation londonOm = new PlaceLocation("London", "England, United Kingdom", 51.5085, -0.1257, false);
        PlaceLocation londonPhoton = new PlaceLocation("London", "England, United Kingdom", 51.5074, -0.1278, false);
        PlaceLocation londonOntario = new PlaceLocation("London", "Ontario, Canada", 42.9849, -81.2453, false);
        PlaceLocation londonderry = new PlaceLocation("Londonderry", "Northern Ireland, United Kingdom", 54.9966, -7.3086, false);

        List<SearchCandidate> candidates = Arrays.asList(
                new SearchCandidate(londonPhoton, 0L, 4, "GB"),
                new SearchCandidate(londonOntario, 422_000L, 3, "CA"),
                new SearchCandidate(londonderry, 85_000L, 3, "GB"),
                new SearchCandidate(londonOm, 8_982_000L, 5, "GB")
        );

        ParsedQuery pq = PlaceSearchHelper.parseQuery("London");
        List<PlaceLocation> ranked = PlaceSearchHelper.deduplicateAndRank(candidates, pq);

        assertEquals(3, ranked.size());
        assertEquals("London", ranked.get(0).name);
        assertEquals("England, United Kingdom", ranked.get(0).subtitle);
        assertEquals("Ontario, Canada", ranked.get(1).subtitle);
        assertEquals("Londonderry", ranked.get(2).name);
    }

    @Test
    public void commaQualifiedAndTwoCharQueries_parseFilterAndCacheCorrectly() {
        ParsedQuery pq = PlaceSearchHelper.parseQuery("Hyderabad, India");
        assertFalse(pq.isCoordinates);
        assertEquals("Hyderabad", pq.cityQuery);
        assertEquals(1, pq.qualifiers.size());
        assertEquals("india", pq.qualifiers.get(0));

        PlaceLocation hydIndia = LocationNormalizer.normalize(
                "Hyderabad", "Andhra Pradesh", "", "India", "IN", 17.3850, 78.4867, false);
        PlaceLocation hydPak = LocationNormalizer.normalize(
                "Hyderabad", "Sindh", "", "Pakistan", "PK", 25.3960, 68.3578, false);

        List<PlaceLocation> filtered = PlaceSearchHelper.deduplicateAndRank(
                Arrays.asList(
                        new SearchCandidate(hydPak, 1_732_000L, 3, "PK"),
                        new SearchCandidate(hydIndia, 6_809_000L, 4, "IN")
                ),
                pq
        );
        assertEquals(1, filtered.size());
        assertEquals("Telangana, India", filtered.get(0).subtitle);

        // 2-character query ranking + highlight range
        ParsedQuery twoChar = PlaceSearchHelper.parseQuery("le");
        List<PlaceLocation> twoCharRanked = PlaceSearchHelper.deduplicateAndRank(
                Arrays.asList(
                        new SearchCandidate(new PlaceLocation("Leeds", "England, United Kingdom", 53.8008, -1.5491, false), 500_000L, 3, "GB"),
                        new SearchCandidate(new PlaceLocation("Leh", "Ladakh, India", 34.1526, 77.5771, false), 30_000L, 3, "IN"),
                        new SearchCandidate(new PlaceLocation("Naples", "Campania, Italy", 40.8518, 14.2681, false), 950_000L, 4, "IT")
                ),
                twoChar
        );
        assertEquals("Leeds", twoCharRanked.get(0).name);
        assertEquals("Leh", twoCharRanked.get(1).name);
        assertEquals("Naples", twoCharRanked.get(2).name);

        int[] hl = PlaceSearchHelper.findMatchHighlightRange("Leh", "le");
        assertNotNull(hl);
        assertEquals(0, hl[0]);
        assertEquals(2, hl[1]);

        // Coordinates detection
        ParsedQuery coords = PlaceSearchHelper.parseQuery("34.0837, 74.7973");
        assertTrue(coords.isCoordinates);
        assertEquals(34.0837, coords.coordLat, 0.0001);
        assertEquals(74.7973, coords.coordLon, 0.0001);

        // LRU Cache respects normalized keys and capacity
        QueryLruCache cache = new QueryLruCache(2);
        List<PlaceLocation> res1 = new ArrayList<>();
        res1.add(hydIndia);
        cache.put("  Hyderabad ,  India ", res1);
        assertNotNull(cache.get("hyderabad, india"));
        cache.put("le", twoCharRanked);
        cache.put("pa", new ArrayList<PlaceLocation>());
        assertEquals(2, cache.size());
    }
}
