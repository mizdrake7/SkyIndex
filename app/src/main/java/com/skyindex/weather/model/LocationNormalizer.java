package com.skyindex.weather.model;

import com.skyindex.weather.model.WeatherModels.PlaceLocation;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java deterministic canonical location normalizer.
 * Ensures accurate modern city names, post-2014/2019 Indian states & Union Territories
 * (Jammu & Kashmir, Ladakh, Arunachal Pradesh, Telangana, Andhra Pradesh), global
 * country/ISO updates, and duplicate-free "Admin, Country" subtitles.
 */
public final class LocationNormalizer {

    private LocationNormalizer() {}

    public static final class NormalizedFields {
        public final String name;
        public final String admin1;
        public final String country;
        public final String countryCode;
        public final String subtitle;

        public NormalizedFields(String name, String admin1, String country, String countryCode, String subtitle) {
            this.name = name;
            this.admin1 = admin1;
            this.country = country;
            this.countryCode = countryCode;
            this.subtitle = subtitle;
        }
    }

    private static final Map<String, String> COUNTRY_CODE_TO_NAME = new HashMap<>();
    private static final Map<String, String> COUNTRY_SYNONYMS = new HashMap<>();
    private static final Map<String, String> COUNTRY_NAME_TO_CODE = new HashMap<>();
    private static final Map<String, String> INDIA_ADMIN_ALIASES = new HashMap<>();
    private static final Map<String, String> INDIA_CITY_RENAMES = new HashMap<>();
    private static final Map<String, String> UKRAINE_CITY_RENAMES = new HashMap<>();

    private static final Set<String> LADAKH_KEYWORDS = new HashSet<>(Arrays.asList(
            "leh", "kargil", "nubra", "diskit", "dras", "drass", "zanskar", "padum",
            "hanle", "nyoma", "chushul", "demchok", "tangtse", "khaltsi", "khalatse",
            "likir", "hemis", "pangong", "tso moriri", "daulat beg oldi", "siachen",
            "gilgit", "skardu", "hunza", "astor", "astore", "diamer", "chilas",
            "ghizer", "shigar", "khaplu", "ghanche", "aksai chin", "ladakh", "karimabad",
            "sankoo", "mulbekh", "lamayuru", "alchi", "thoise", "saspol", "upshi"
    ));

    private static final Set<String> JK_KEYWORDS = new HashSet<>(Arrays.asList(
            "srinagar", "jammu", "gulmarg", "pahalgam", "sopore", "baramulla",
            "anantnag", "pulwama", "shopian", "kupwara", "bandipora", "bandipore",
            "ganderbal", "budgam", "badgam", "kulgam", "udhampur", "reasi", "katra",
            "rajouri", "rajauri", "poonch", "punch", "doda", "kishtwar", "ramban",
            "samba", "kathua", "akhnoor", "bhaderwah", "patnitop", "sonamarg", "sonmarg",
            "handwara", "awantipora", "bijbehara", "trala", "tral", "uri", "tangmarg",
            "muzaffarabad", "mirpur", "kotli", "rawalkot", "rawalakot", "bagh",
            "bhimber", "neelum", "athmuqam", "jammu and kashmir", "jammu & kashmir",
            "azad kashmir", "azad jammu and kashmir"
    ));

    private static final Set<String> ARUNACHAL_KEYWORDS = new HashSet<>(Arrays.asList(
            "itanagar", "tawang", "ziro", "pasighat", "bomdila", "naharlagun",
            "tezu", "roing", "anini", "aalo", "along", "daporijo", "seppa",
            "khonsa", "changlang", "namsai", "dirang", "mechuka", "yingkiong",
            "tuting", "walong", "kibithu", "miao", "bhalukpong", "doimukh",
            "nirjuli", "basar", "likabali", "hayuliang", "koloriang", "hawai",
            "jang", "lumla", "zimithang", "zemithang", "sagalee", "yupia",
            "deomali", "jairampur", "bordumsa", "mahadevpur", "arunachal pradesh"
    ));

    private static final Set<String> OTHER_NE_INDIAN_STATES = new HashSet<>(Arrays.asList(
            "assam", "nagaland", "meghalaya", "sikkim", "manipur", "mizoram", "tripura"
    ));

    private static final Set<String> TELANGANA_CITIES = new HashSet<>(Arrays.asList(
            "hyderabad", "secunderabad", "warangal", "hanamkonda", "hanumakonda",
            "kazipet", "karimnagar", "nizamabad", "khammam", "nalgonda",
            "mahbubnagar", "mahabubnagar", "adilabad", "ramagundam", "siddipet",
            "suryapet", "miryalaguda", "mancherial", "jagtial", "jagitial",
            "sangareddy", "medak", "vikarabad", "zaheerabad", "bhadrachalam",
            "kothagudem", "kamareddy", "gadwal", "wanaparthy", "nagarkurnool",
            "bhongir", "bhuvanagiri", "yadadri", "jangaon", "peddapalli",
            "asifabad", "komaram bheem", "mulugu", "narayanpet", "bhupalpally",
            "nirmal", "bodhan", "tandur", "kodad", "huzurnagar", "kagaznagar",
            "bellampalli", "mandamarri", "sircilla", "korutla", "metpally",
            "mahabubabad", "medchal", "shamshabad", "gachibowli", "madhapur",
            "kukatpally", "uppal", "palwancha", "sathupalli", "yellandu",
            "bhainsa", "banswada", "armoor", "armur", "jammikunta", "huzurabad",
            "manuguru", "bhadradri", "narayankhed", "gadwal", "devarakonda",
            "bhongiri", "choutuppal", "alair", "janagaon"
    ));

    private static final Set<String> ANDHRA_CITIES = new HashSet<>(Arrays.asList(
            "visakhapatnam", "vizag", "vijayawada", "tirupati", "guntur",
            "kakinada", "nellore", "kurnool", "kadapa", "cuddapah",
            "anantapur", "anantapuramu", "rajahmundry", "rajamahendravaram",
            "eluru", "ongole", "srikakulam", "vizianagaram", "machilipatnam",
            "chittoor", "hindupur", "proddatur", "nandyal", "tenali",
            "bhimavaram", "gudivada", "adoni", "madanapalle", "dharmavaram",
            "tadepalligudem", "amalapuram", "chilakaluripet", "narasaraopet",
            "markapur", "srikalahasti", "pulivendula", "araku", "araku valley",
            "tadipatri", "kavali", "palakollu", "tanuku", "bapatla", "chirala",
            "mangalagiri", "tadepalle", "narsipatnam", "anakapalli", "anakapalle",
            "parvathipuram", "paderu", "rayachoti", "kadiri", "puttaparthi",
            "tuni", "samalkot", "pithapuram", "mandapeta", "gudur", "atmakur",
            "allagadda", "yemmiganur", "dhone", "narasapur", "narsapur",
            "jaggayyapeta", "nuzvid", "ponnur", "vinukonda", "sattenapalle",
            "kandukur", "venkatagiri", "sullurpeta", "madanapalli", "palamaner",
            "bobbili", "salur", "ichchapuram", "palasa"
    ));

    static {
        COUNTRY_CODE_TO_NAME.put("IN", "India");
        COUNTRY_CODE_TO_NAME.put("TR", "Türkiye");
        COUNTRY_CODE_TO_NAME.put("SZ", "Eswatini");
        COUNTRY_CODE_TO_NAME.put("CZ", "Czechia");
        COUNTRY_CODE_TO_NAME.put("MK", "North Macedonia");
        COUNTRY_CODE_TO_NAME.put("MM", "Myanmar");
        COUNTRY_CODE_TO_NAME.put("CV", "Cabo Verde");
        COUNTRY_CODE_TO_NAME.put("CI", "Côte d'Ivoire");
        COUNTRY_CODE_TO_NAME.put("TL", "Timor-Leste");
        COUNTRY_CODE_TO_NAME.put("UA", "Ukraine");
        COUNTRY_CODE_TO_NAME.put("US", "United States");
        COUNTRY_CODE_TO_NAME.put("GB", "United Kingdom");
        COUNTRY_CODE_TO_NAME.put("UK", "United Kingdom");
        COUNTRY_CODE_TO_NAME.put("KR", "South Korea");
        COUNTRY_CODE_TO_NAME.put("AE", "United Arab Emirates");
        COUNTRY_CODE_TO_NAME.put("RU", "Russia");
        COUNTRY_CODE_TO_NAME.put("VN", "Vietnam");
        COUNTRY_CODE_TO_NAME.put("TW", "Taiwan");
        COUNTRY_CODE_TO_NAME.put("HK", "Hong Kong");
        COUNTRY_CODE_TO_NAME.put("JP", "Japan");
        COUNTRY_CODE_TO_NAME.put("CN", "China");
        COUNTRY_CODE_TO_NAME.put("PK", "Pakistan");

        COUNTRY_SYNONYMS.put("turkey", "Türkiye");
        COUNTRY_SYNONYMS.put("turkiye", "Türkiye");
        COUNTRY_SYNONYMS.put("republic of turkey", "Türkiye");
        COUNTRY_SYNONYMS.put("republic of turkiye", "Türkiye");
        COUNTRY_SYNONYMS.put("swaziland", "Eswatini");
        COUNTRY_SYNONYMS.put("kingdom of eswatini", "Eswatini");
        COUNTRY_SYNONYMS.put("czech republic", "Czechia");
        COUNTRY_SYNONYMS.put("czechia", "Czechia");
        COUNTRY_SYNONYMS.put("macedonia", "North Macedonia");
        COUNTRY_SYNONYMS.put("fyrom", "North Macedonia");
        COUNTRY_SYNONYMS.put("former yugoslav republic of macedonia", "North Macedonia");
        COUNTRY_SYNONYMS.put("republic of north macedonia", "North Macedonia");
        COUNTRY_SYNONYMS.put("burma", "Myanmar");
        COUNTRY_SYNONYMS.put("cape verde", "Cabo Verde");
        COUNTRY_SYNONYMS.put("ivory coast", "Côte d'Ivoire");
        COUNTRY_SYNONYMS.put("cote d'ivoire", "Côte d'Ivoire");
        COUNTRY_SYNONYMS.put("east timor", "Timor-Leste");
        COUNTRY_SYNONYMS.put("united states of america", "United States");
        COUNTRY_SYNONYMS.put("usa", "United States");
        COUNTRY_SYNONYMS.put("u.s.a.", "United States");
        COUNTRY_SYNONYMS.put("u.s.", "United States");
        COUNTRY_SYNONYMS.put("great britain", "United Kingdom");
        COUNTRY_SYNONYMS.put("uk", "United Kingdom");
        COUNTRY_SYNONYMS.put("u.k.", "United Kingdom");
        COUNTRY_SYNONYMS.put("uae", "United Arab Emirates");
        COUNTRY_SYNONYMS.put("russian federation", "Russia");
        COUNTRY_SYNONYMS.put("viet nam", "Vietnam");
        COUNTRY_SYNONYMS.put("republic of korea", "South Korea");
        COUNTRY_SYNONYMS.put("korea, south", "South Korea");
        COUNTRY_SYNONYMS.put("korea, republic of", "South Korea");
        COUNTRY_SYNONYMS.put("taiwan, province of china", "Taiwan");
        COUNTRY_SYNONYMS.put("chinese taipei", "Taiwan");
        COUNTRY_SYNONYMS.put("hong kong s.a.r.", "Hong Kong");
        COUNTRY_SYNONYMS.put("hong kong sar", "Hong Kong");
        COUNTRY_SYNONYMS.put("state of palestine", "Palestine");
        COUNTRY_SYNONYMS.put("palestinian territory", "Palestine");

        COUNTRY_NAME_TO_CODE.put("india", "IN");
        COUNTRY_NAME_TO_CODE.put("türkiye", "TR");
        COUNTRY_NAME_TO_CODE.put("turkiye", "TR");
        COUNTRY_NAME_TO_CODE.put("turkey", "TR");
        COUNTRY_NAME_TO_CODE.put("eswatini", "SZ");
        COUNTRY_NAME_TO_CODE.put("czechia", "CZ");
        COUNTRY_NAME_TO_CODE.put("north macedonia", "MK");
        COUNTRY_NAME_TO_CODE.put("ukraine", "UA");
        COUNTRY_NAME_TO_CODE.put("united states", "US");
        COUNTRY_NAME_TO_CODE.put("united kingdom", "GB");
        COUNTRY_NAME_TO_CODE.put("japan", "JP");
        COUNTRY_NAME_TO_CODE.put("china", "CN");
        COUNTRY_NAME_TO_CODE.put("pakistan", "PK");

        INDIA_ADMIN_ALIASES.put("national capital territory of delhi", "Delhi");
        INDIA_ADMIN_ALIASES.put("nct of delhi", "Delhi");
        INDIA_ADMIN_ALIASES.put("delhi nct", "Delhi");
        INDIA_ADMIN_ALIASES.put("state of jammu and kashmir", "Jammu and Kashmir");
        INDIA_ADMIN_ALIASES.put("jammu & kashmir", "Jammu and Kashmir");
        INDIA_ADMIN_ALIASES.put("jammu and kashmir", "Jammu and Kashmir");
        INDIA_ADMIN_ALIASES.put("union territory of jammu and kashmir", "Jammu and Kashmir");
        INDIA_ADMIN_ALIASES.put("union territory of ladakh", "Ladakh");
        INDIA_ADMIN_ALIASES.put("orissa", "Odisha");
        INDIA_ADMIN_ALIASES.put("uttaranchal", "Uttarakhand");
        INDIA_ADMIN_ALIASES.put("pondicherry", "Puducherry");
        INDIA_ADMIN_ALIASES.put("andaman & nicobar islands", "Andaman and Nicobar Islands");
        INDIA_ADMIN_ALIASES.put("andaman and nicobar", "Andaman and Nicobar Islands");
        INDIA_ADMIN_ALIASES.put("dadra and nagar haveli", "Dadra and Nagar Haveli and Daman and Diu");
        INDIA_ADMIN_ALIASES.put("daman and diu", "Dadra and Nagar Haveli and Daman and Diu");

        INDIA_CITY_RENAMES.put("bangalore", "Bengaluru");
        INDIA_CITY_RENAMES.put("allahabad", "Prayagraj");
        INDIA_CITY_RENAMES.put("gurgaon", "Gurugram");
        INDIA_CITY_RENAMES.put("bombay", "Mumbai");
        INDIA_CITY_RENAMES.put("calcutta", "Kolkata");
        INDIA_CITY_RENAMES.put("madras", "Chennai");
        INDIA_CITY_RENAMES.put("poona", "Pune");
        INDIA_CITY_RENAMES.put("trivandrum", "Thiruvananthapuram");
        INDIA_CITY_RENAMES.put("cochin", "Kochi");
        INDIA_CITY_RENAMES.put("baroda", "Vadodara");
        INDIA_CITY_RENAMES.put("mysore", "Mysuru");
        INDIA_CITY_RENAMES.put("mangalore", "Mangaluru");
        INDIA_CITY_RENAMES.put("belgaum", "Belagavi");
        INDIA_CITY_RENAMES.put("gulbarga", "Kalaburagi");
        INDIA_CITY_RENAMES.put("shimoga", "Shivamogga");
        INDIA_CITY_RENAMES.put("hubli", "Hubballi");
        INDIA_CITY_RENAMES.put("osmanabad", "Dharashiv");
        INDIA_CITY_RENAMES.put("ahmednagar", "Ahilyanagar");
        INDIA_CITY_RENAMES.put("pondicherry", "Puducherry");

        UKRAINE_CITY_RENAMES.put("kiev", "Kyiv");
        UKRAINE_CITY_RENAMES.put("kharkov", "Kharkiv");
        UKRAINE_CITY_RENAMES.put("odessa", "Odesa");
        UKRAINE_CITY_RENAMES.put("dnepropetrovsk", "Dnipro");
        UKRAINE_CITY_RENAMES.put("lvov", "Lviv");
        UKRAINE_CITY_RENAMES.put("zaporozhye", "Zaporizhzhia");
        UKRAINE_CITY_RENAMES.put("nikolaev", "Mykolaiv");
    }

    public static PlaceLocation normalize(PlaceLocation place) {
        if (place == null) return null;
        if ("Current location".equals(place.name) || "Pinned location".equals(place.name)) {
            return place;
        }
        String rawSub = cleanText(place.subtitle);
        if (rawSub.isEmpty()) {
            NormalizedFields fields = normalizeFields(
                    place.name, "", "", "", "", place.latitude, place.longitude
            );
            return new PlaceLocation(fields.name, fields.subtitle, place.latitude, place.longitude, place.isCurrentLocation);
        }
        String[] parts = rawSub.split(",");
        List<String> nonEmpty = new ArrayList<>();
        for (String p : parts) {
            String t = cleanText(p);
            if (!t.isEmpty()) nonEmpty.add(t);
        }
        String admin1 = "";
        String admin2 = "";
        String country = "";
        if (nonEmpty.size() == 1) {
            String only = nonEmpty.get(0);
            String onlyKey = normKey(only);
            if (COUNTRY_SYNONYMS.containsKey(onlyKey) || COUNTRY_NAME_TO_CODE.containsKey(onlyKey) || isLikelyCountryOnly(onlyKey)) {
                country = only;
            } else {
                admin1 = only;
            }
        } else if (nonEmpty.size() == 2) {
            admin1 = nonEmpty.get(0);
            country = nonEmpty.get(1);
        } else if (nonEmpty.size() >= 3) {
            admin2 = nonEmpty.get(0);
            admin1 = nonEmpty.get(nonEmpty.size() - 2);
            country = nonEmpty.get(nonEmpty.size() - 1);
        }
        NormalizedFields fields = normalizeFields(
                place.name, admin1, admin2, country, "", place.latitude, place.longitude
        );
        return new PlaceLocation(fields.name, fields.subtitle, place.latitude, place.longitude, place.isCurrentLocation);
    }

    public static PlaceLocation normalize(
            String name,
            String admin1,
            String admin2,
            String country,
            String countryCode,
            double lat,
            double lon,
            boolean isCurrentLocation
    ) {
        NormalizedFields fields = normalizeFields(name, admin1, admin2, country, countryCode, lat, lon);
        return new PlaceLocation(fields.name, fields.subtitle, lat, lon, isCurrentLocation);
    }

    public static NormalizedFields normalizeFields(
            String rawName,
            String rawAdmin1,
            String rawAdmin2,
            String rawCountry,
            String rawCountryCode,
            double lat,
            double lon
    ) {
        String name = cleanText(rawName);
        String admin1 = cleanText(rawAdmin1);
        String admin2 = cleanText(rawAdmin2);
        String countryCode = cleanText(rawCountryCode).toUpperCase(Locale.US);
        String country = normalizeCountry(cleanText(rawCountry), countryCode);
        if (countryCode.isEmpty() && !country.isEmpty()) {
            String mapped = COUNTRY_NAME_TO_CODE.get(country.toLowerCase(Locale.US));
            if (mapped != null) countryCode = mapped;
        }

        String nameKey = normKey(name);
        String admin1Key = normKey(admin1);
        String admin2Key = normKey(admin2);

        // 1. Jammu & Kashmir and Ladakh canonical resolution
        RegionFix jkLadakhFix = resolveJkOrLadakh(nameKey, admin1Key, admin2Key, countryCode, lat, lon);
        if (jkLadakhFix != null) {
            admin1 = jkLadakhFix.admin1;
            country = "India";
            countryCode = "IN";
        } else {
            // 2. Arunachal Pradesh canonical resolution
            if (isArunachalPradesh(nameKey, admin1Key, admin2Key, lat, lon)) {
                admin1 = "Arunachal Pradesh";
                country = "India";
                countryCode = "IN";
            } else {
                // 3. Telangana & Andhra Pradesh canonical resolution
                String apTsState = resolveAndhraOrTelangana(nameKey, admin1Key, countryCode, lat, lon);
                if (apTsState != null) {
                    admin1 = apTsState;
                    country = "India";
                    countryCode = "IN";
                }
            }
        }

        // 4. General India admin & city normalization
        if ("IN".equals(countryCode) || "India".equalsIgnoreCase(country)) {
            country = "India";
            countryCode = "IN";
            String a1Mapped = INDIA_ADMIN_ALIASES.get(normKey(admin1));
            if (a1Mapped != null) {
                admin1 = a1Mapped;
            }
            if ("aurangabad".equals(nameKey) && ("maharashtra".equals(normKey(admin1))
                    || (!Double.isNaN(lat) && !Double.isNaN(lon) && lat >= 18.5 && lat <= 21.3 && lon >= 74.0 && lon <= 77.0))) {
                name = "Chhatrapati Sambhajinagar";
            } else {
                String renamed = INDIA_CITY_RENAMES.get(nameKey);
                if (renamed != null) {
                    name = renamed;
                }
            }
        }

        // 5. Ukraine & global city modernization
        if ("UA".equals(countryCode) || "Ukraine".equalsIgnoreCase(country)
                || ("kiev".equals(nameKey) && (Double.isNaN(lat) || (lat >= 49.0 && lat <= 52.0 && lon >= 28.0 && lon <= 33.0)))) {
            if (country.isEmpty()) country = "Ukraine";
            if (countryCode.isEmpty()) countryCode = "UA";
            String renamed = UKRAINE_CITY_RENAMES.get(nameKey);
            if (renamed != null) {
                name = renamed;
            }
        }

        // Clean redundant admin2 if admin1 is already present
        String effectiveAdmin2 = admin1.isEmpty() ? admin2 : "";
        String subtitle = formatCleanSubtitle(name, admin1, effectiveAdmin2, country);
        return new NormalizedFields(name, admin1, country, countryCode, subtitle);
    }

    public static String formatCleanSubtitle(String cityName, String admin1, String admin2, String country) {
        String cityKey = normKey(cityName);
        List<String> rawParts = Arrays.asList(admin2, admin1, country);
        List<String> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        for (String part : rawParts) {
            String cleaned = cleanText(part);
            if (cleaned.isEmpty()) continue;
            String key = normKey(cleaned);
            if (key.isEmpty()) continue;
            // Suppress exact duplicate of city name (unless it's the country name itself, e.g. Singapore -> keep country if nothing else)
            if (key.equals(cityKey) && !cleaned.equals(cleanText(country))) {
                continue;
            }
            if (!seen.add(key)) {
                continue;
            }
            out.add(cleaned);
        }

        // If the only remaining segment is identical to cityName (e.g. "Singapore, Singapore"),
        // keep country when city is a city-state or return empty? Returning country ("Singapore")
        // or empty avoids "Singapore, Singapore" duplication while keeping clean two-line subtitle.
        if (out.size() == 1 && normKey(out.get(0)).equals(cityKey)) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(out.get(i));
        }
        return sb.toString();
    }

    public static String normalizeCountry(String rawCountry, String countryCode) {
        String code = cleanText(countryCode).toUpperCase(Locale.US);
        if (!code.isEmpty()) {
            String byCode = COUNTRY_CODE_TO_NAME.get(code);
            if (byCode != null) return byCode;
        }
        String c = cleanText(rawCountry);
        if (c.isEmpty()) return "";
        String syn = COUNTRY_SYNONYMS.get(c.toLowerCase(Locale.US));
        return syn != null ? syn : c;
    }

    private static final class RegionFix {
        final String admin1;

        RegionFix(String admin1) {
            this.admin1 = admin1;
        }
    }

    private static RegionFix resolveJkOrLadakh(
            String nameKey, String admin1Key, String admin2Key, String countryCode, double lat, double lon
    ) {
        boolean hasCoords = !Double.isNaN(lat) && !Double.isNaN(lon);
        boolean nearHimalayanNorth = !hasCoords || (lat >= 32.0 && lat <= 37.5 && lon >= 72.5 && lon <= 80.5);

        if (nearHimalayanNorth) {
            if (LADAKH_KEYWORDS.contains(nameKey) || LADAKH_KEYWORDS.contains(admin1Key) || LADAKH_KEYWORDS.contains(admin2Key)) {
                return new RegionFix("Ladakh");
            }
            if (JK_KEYWORDS.contains(nameKey) || admin1Key.contains("jammu") || admin1Key.contains("kashmir")
                    || admin2Key.contains("jammu") || admin2Key.contains("kashmir")) {
                return new RegionFix("Jammu and Kashmir");
            }
        }

        if (hasCoords && isInsideLadakhOrJkEnvelope(lat, lon)) {
            if (lat >= 34.70 || (lon >= 75.72 && lat >= 33.75) || (lon >= 76.20 && lat >= 32.95)) {
                return new RegionFix("Ladakh");
            }
            return new RegionFix("Jammu and Kashmir");
        }
        return null;
    }

    private static boolean isInsideLadakhOrJkEnvelope(double lat, double lon) {
        if (lat < 32.32 || lat > 37.10 || lon < 73.40 || lon > 79.95) {
            return false;
        }
        // Exclude Islamabad, Rawalpindi, Abbottabad & western KP
        if (lon < 73.45 && lat < 34.80) return false;
        // Exclude Sialkot / Gujrat / Jhelum plains
        if (lon < 74.00 && lat < 33.15) return false;
        if (lat < 32.65 && lon < 74.80) return false;
        // Exclude Himachal Pradesh (Chamba, Dalhousie, Keylong, Spiti)
        if (lat < 32.95 && lon >= 75.70 && lon <= 78.70) return false;
        // Exclude Xinjiang (Hotan / Yarkand) north of Karakoram/Kunlun
        if (lat > 36.15 && lon > 76.50) return false;
        if (lat > 35.80 && lon > 78.50) return false;
        // Exclude western Tibet (Rutog) east of Demchok/Pangong border
        if (lon > 79.55 && lat > 33.00) return false;
        return true;
    }

    private static boolean isArunachalPradesh(
            String nameKey, String admin1Key, String admin2Key, double lat, double lon
    ) {
        boolean hasCoords = !Double.isNaN(lat) && !Double.isNaN(lon);
        boolean nearNeIndia = !hasCoords || (lat >= 26.50 && lat <= 29.60 && lon >= 91.40 && lon <= 97.60);

        if (nearNeIndia) {
            if (admin1Key.contains("arunachal") || admin2Key.contains("arunachal") || admin1Key.contains("zangnan")) {
                return true;
            }
            if (ARUNACHAL_KEYWORDS.contains(nameKey)) {
                return true;
            }
        }

        if (!hasCoords || OTHER_NE_INDIAN_STATES.contains(admin1Key)) {
            return false;
        }

        if (lon >= 91.60 && lon <= 92.80 && lat >= 27.42 && lat <= 27.95) return true;
        if (lon > 92.80 && lon <= 94.20 && lat >= 26.95 && lat <= 28.45) return true;
        if (lon > 94.20 && lon <= 96.00 && lat >= 27.55 && lat <= 29.38) return true;
        if (lon > 96.00 && lon <= 97.45 && lat >= 27.00 && lat <= 28.85) return true;
        return false;
    }

    private static String resolveAndhraOrTelangana(
            String nameKey, String admin1Key, String countryCode, double lat, double lon
    ) {
        boolean hasCoords = !Double.isNaN(lat) && !Double.isNaN(lon);
        boolean inApTsRegion = hasCoords && lat >= 12.50 && lat <= 20.00 && lon >= 76.50 && lon <= 85.00;
        boolean indiaContext = "IN".equals(countryCode) || inApTsRegion;
        if (!indiaContext) return null;

        if (TELANGANA_CITIES.contains(nameKey) && (!hasCoords || (lat >= 15.70 && lat <= 20.00 && lon >= 77.10 && lon <= 81.40))) {
            return "Telangana";
        }
        if ("amaravati".equals(nameKey)) {
            if (!hasCoords || lat < 19.0) {
                return "Andhra Pradesh";
            }
            return null; // Amravati, Maharashtra stays Maharashtra
        }
        if (ANDHRA_CITIES.contains(nameKey) && (!hasCoords || (lat >= 12.50 && lat <= 19.30 && lon >= 76.60 && lon <= 85.00))) {
            return "Andhra Pradesh";
        }
        if ("telangana".equals(admin1Key)) {
            return "Telangana";
        }
        if ("andhra pradesh".equals(admin1Key) || "seemandhra".equals(admin1Key)) {
            return "Andhra Pradesh";
        }
        return null;
    }

    private static boolean isLikelyCountryOnly(String key) {
        return "united states".equals(key) || "united kingdom".equals(key)
                || "india".equals(key) || "japan".equals(key) || "china".equals(key)
                || "france".equals(key) || "germany".equals(key) || "canada".equals(key)
                || "australia".equals(key) || "brazil".equals(key);
    }

    public static String normKey(String value) {
        if (value == null) return "";
        String trimmed = cleanText(value);
        if (trimmed.isEmpty()) return "";
        String decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(decomposed.length());
        for (int i = 0; i < decomposed.length(); i++) {
            char ch = decomposed.charAt(i);
            if (Character.getType(ch) != Character.NON_SPACING_MARK) {
                sb.append(Character.toLowerCase(ch));
            }
        }
        return sb.toString();
    }

    public static String cleanText(String s) {
        if (s == null) return "";
        return s.trim().replaceAll("\\s+", " ");
    }

    public static Set<String> getTelanganaCitiesForTest() {
        return Collections.unmodifiableSet(TELANGANA_CITIES);
    }
}
