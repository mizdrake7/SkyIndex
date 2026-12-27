package com.skyindex.weather.model;

import com.skyindex.weather.model.WeatherModels.PlaceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java search query parser, coordinate detector, LRU query cache,
 * 15 km spatial deduplicator, and population/prefix ranker.
 */
public final class PlaceSearchHelper {

    public static final double DEDUP_RADIUS_KM = 15.0;
    public static final int DEFAULT_CACHE_CAPACITY = 50;

    private PlaceSearchHelper() {}

    public static final class ParsedQuery {
        public final String rawQuery;
        public final String cityQuery;
        public final List<String> qualifiers;
        public final boolean isCoordinates;
        public final double coordLat;
        public final double coordLon;

        public ParsedQuery(
                String rawQuery,
                String cityQuery,
                List<String> qualifiers,
                boolean isCoordinates,
                double coordLat,
                double coordLon
        ) {
            this.rawQuery = rawQuery;
            this.cityQuery = cityQuery;
            this.qualifiers = qualifiers;
            this.isCoordinates = isCoordinates;
            this.coordLat = coordLat;
            this.coordLon = coordLon;
        }
    }

    public static final class SearchCandidate {
        public final PlaceLocation place;
        public final long population;
        public final int featurePriority;
        public final String countryCode;

        public SearchCandidate(PlaceLocation place, long population, int featurePriority, String countryCode) {
            this.place = place;
            this.population = Math.max(0L, population);
            this.featurePriority = featurePriority;
            this.countryCode = countryCode != null ? countryCode.toUpperCase(Locale.US) : "";
        }
    }

    public static final class QueryLruCache {
        private final int maxSize;
        private final Map<String, List<PlaceLocation>> map;

        public QueryLruCache() {
            this(DEFAULT_CACHE_CAPACITY);
        }

        public QueryLruCache(int maxSize) {
            this.maxSize = Math.max(1, maxSize);
            this.map = new LinkedHashMap<String, List<PlaceLocation>>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<PlaceLocation>> eldest) {
                    return size() > QueryLruCache.this.maxSize;
                }
            };
        }

        public synchronized List<PlaceLocation> get(String query) {
            String key = normalizeCacheKey(query);
            if (key.isEmpty()) return null;
            List<PlaceLocation> cached = map.get(key);
            return cached != null ? new ArrayList<>(cached) : null;
        }

        public synchronized void put(String query, List<PlaceLocation> results) {
            String key = normalizeCacheKey(query);
            if (key.isEmpty() || results == null) return;
            map.put(key, new ArrayList<>(results));
        }

        public synchronized void clear() {
            map.clear();
        }

        public synchronized int size() {
            return map.size();
        }
    }

    public static String normalizeCacheKey(String query) {
        if (query == null) return "";
        String cleaned = query.trim().replaceAll("\\s*,\\s*", ", ").replaceAll("\\s+", " ");
        return LocationNormalizer.normKey(cleaned);
    }

    public static ParsedQuery parseQuery(String rawQuery) {
        String trimmed = rawQuery != null ? rawQuery.trim() : "";
        if (trimmed.contains(",")) {
            String[] parts = trimmed.split(",");
            if (parts.length == 2) {
                try {
                    double lat = Double.parseDouble(parts[0].trim());
                    double lon = Double.parseDouble(parts[1].trim());
                    if (!Double.isNaN(lat) && !Double.isNaN(lon)
                            && lat >= -90.0 && lat <= 90.0
                            && lon >= -180.0 && lon <= 180.0) {
                        return new ParsedQuery(trimmed, trimmed, Collections.emptyList(), true, lat, lon);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            String cityPart = parts.length > 0 ? LocationNormalizer.cleanText(parts[0]) : trimmed;
            List<String> quals = new ArrayList<>();
            for (int i = 1; i < parts.length; i++) {
                String q = LocationNormalizer.normKey(parts[i]);
                if (!q.isEmpty()) quals.add(q);
            }
            return new ParsedQuery(trimmed, cityPart.isEmpty() ? trimmed : cityPart, quals, false, Double.NaN, Double.NaN);
        }
        return new ParsedQuery(trimmed, LocationNormalizer.cleanText(trimmed), Collections.emptyList(), false, Double.NaN, Double.NaN);
    }

    public static List<PlaceLocation> deduplicateAndRank(List<SearchCandidate> candidates, ParsedQuery query) {
        if (candidates == null || candidates.isEmpty()) {
            return new ArrayList<>();
        }
        String cityKey = LocationNormalizer.normKey(query != null ? query.cityQuery : "");
        List<String> qualifiers = query != null ? query.qualifiers : Collections.emptyList();

        // Filter by qualifiers if any candidate matches all qualifiers
        List<SearchCandidate> working = candidates;
        if (!qualifiers.isEmpty()) {
            List<SearchCandidate> matchedAll = new ArrayList<>();
            for (SearchCandidate c : candidates) {
                if (c != null && c.place != null && matchesAllQualifiers(c, qualifiers)) {
                    matchedAll.add(c);
                }
            }
            if (!matchedAll.isEmpty()) {
                working = matchedAll;
            }
        }

        // Score & sort before deduplication so higher-ranked entries win merges
        List<ScoredCandidate> scored = new ArrayList<>(working.size());
        for (SearchCandidate c : working) {
            if (c == null || c.place == null || c.place.name.isEmpty()) continue;
            double score = computeScore(c, cityKey, qualifiers);
            scored.add(new ScoredCandidate(c, score));
        }

        scored.sort(new Comparator<ScoredCandidate>() {
            @Override
            public int compare(ScoredCandidate a, ScoredCandidate b) {
                int cmp = Double.compare(b.score, a.score);
                if (cmp != 0) return cmp;
                cmp = Long.compare(b.candidate.population, a.candidate.population);
                if (cmp != 0) return cmp;
                return a.candidate.place.name.compareToIgnoreCase(b.candidate.place.name);
            }
        });

        // Deduplicate same normalized name within 15 km
        List<SearchCandidate> deduped = new ArrayList<>();
        for (ScoredCandidate sc : scored) {
            SearchCandidate cand = sc.candidate;
            String candNameKey = LocationNormalizer.normKey(cand.place.name);
            int dupIdx = -1;
            for (int i = 0; i < deduped.size(); i++) {
                SearchCandidate existing = deduped.get(i);
                if (LocationNormalizer.normKey(existing.place.name).equals(candNameKey)
                        && haversineKm(existing.place.latitude, existing.place.longitude,
                        cand.place.latitude, cand.place.longitude) <= DEDUP_RADIUS_KM) {
                    dupIdx = i;
                    break;
                }
            }
            if (dupIdx < 0) {
                deduped.add(cand);
            } else {
                // Keep whichever has richer metadata / higher population
                SearchCandidate existing = deduped.get(dupIdx);
                if (isRicher(cand, existing)) {
                    deduped.set(dupIdx, cand);
                }
            }
        }

        List<PlaceLocation> results = new ArrayList<>(deduped.size());
        for (SearchCandidate c : deduped) {
            results.add(c.place);
        }
        return results;
    }

    private static boolean isRicher(SearchCandidate candidate, SearchCandidate existing) {
        if (candidate.population > existing.population) return true;
        if (candidate.population == existing.population
                && existing.place.subtitle.isEmpty()
                && !candidate.place.subtitle.isEmpty()) {
            return true;
        }
        return false;
    }

    private static boolean matchesAllQualifiers(SearchCandidate c, List<String> qualifiers) {
        String haystack = LocationNormalizer.normKey(c.place.subtitle) + " "
                + c.countryCode.toLowerCase(Locale.US);
        for (String q : qualifiers) {
            String expanded = expandQualifierAlias(q);
            if (!haystack.contains(q) && (expanded.isEmpty() || !haystack.contains(expanded))) {
                return false;
            }
        }
        return true;
    }

    private static String expandQualifierAlias(String q) {
        if ("uk".equals(q) || "gb".equals(q)) return "united kingdom";
        if ("usa".equals(q) || "us".equals(q)) return "united states";
        if ("uae".equals(q)) return "united arab emirates";
        if ("in".equals(q)) return "india";
        if ("jk".equals(q) || "j&k".equals(q)) return "jammu and kashmir";
        if ("ap".equals(q)) return "andhra pradesh";
        if ("ts".equals(q) || "tg".equals(q)) return "telangana";
        if ("turkey".equals(q)) return "turkiye";
        return "";
    }

    private static double computeScore(SearchCandidate c, String cityKey, List<String> qualifiers) {
        double score = 0.0;
        String nameKey = LocationNormalizer.normKey(c.place.name);
        String subKey = LocationNormalizer.normKey(c.place.subtitle);

        if (!cityKey.isEmpty()) {
            if (nameKey.equals(cityKey)) {
                score += 1000.0;
            } else if (nameKey.startsWith(cityKey)) {
                score += 750.0 - Math.min(80.0, (nameKey.length() - cityKey.length()) * 2.0);
            } else if (nameKey.contains(" " + cityKey)) {
                score += 550.0;
            } else if (nameKey.contains(cityKey)) {
                score += 350.0;
            } else {
                score += 100.0;
            }
        }

        if (!qualifiers.isEmpty()) {
            int matches = 0;
            for (String q : qualifiers) {
                String expanded = expandQualifierAlias(q);
                if (subKey.contains(q) || c.countryCode.toLowerCase(Locale.US).equals(q)
                        || (!expanded.isEmpty() && subKey.contains(expanded))) {
                    matches++;
                }
            }
            score += matches * 400.0;
        }

        if (c.population > 0) {
            score += Math.log10(Math.max(10.0, (double) c.population)) * 35.0;
        }
        score += c.featurePriority * 25.0;
        if (!c.place.subtitle.isEmpty()) {
            score += 10.0;
        }
        return score;
    }

    /**
     * Returns [start, end] index in displayName to bold/highlight for the query's city part,
     * or null if no prefix/substring match is present.
     */
    public static int[] findMatchHighlightRange(String displayName, String rawQuery) {
        if (displayName == null || displayName.isEmpty() || rawQuery == null) return null;
        ParsedQuery pq = parseQuery(rawQuery);
        String target = pq.cityQuery;
        if (target.isEmpty()) return null;

        String lowerName = displayName.toLowerCase(Locale.US);
        String lowerTarget = target.toLowerCase(Locale.US);
        if (lowerName.startsWith(lowerTarget)) {
            return new int[]{0, Math.min(displayName.length(), target.length())};
        }
        int idx = lowerName.indexOf(lowerTarget);
        if (idx >= 0) {
            return new int[]{idx, Math.min(displayName.length(), idx + target.length())};
        }
        return null;
    }

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        if (Double.isNaN(lat1) || Double.isNaN(lon1) || Double.isNaN(lat2) || Double.isNaN(lon2)) {
            return Double.MAX_VALUE;
        }
        final double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return r * c;
    }

    private static final class ScoredCandidate {
        final SearchCandidate candidate;
        final double score;

        ScoredCandidate(SearchCandidate candidate, double score) {
            this.candidate = candidate;
            this.score = score;
        }
    }
}
