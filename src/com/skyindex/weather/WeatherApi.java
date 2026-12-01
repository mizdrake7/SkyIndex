package com.skyindex.weather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class WeatherApi {
    static final class City {
        final String name;
        final String area;
        final double latitude;
        final double longitude;

        City(String name, String area, double latitude, double longitude) {
            this.name = name;
            this.area = area;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        String key() { return latitude + "," + longitude; }

        static City read(String stored) {
            if (stored != null) {
                try {
                    JSONObject object = new JSONObject(stored);
                    return new City(object.getString("name"), object.getString("area"),
                            object.getDouble("latitude"), object.getDouble("longitude"));
                } catch (JSONException ignored) {}
            }
            return null;
        }

        static City coordinates(String input) {
            String decimal = "[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)";
            if (!input.matches(decimal + "\\s*,\\s*" + decimal)) return null;
            String[] parts = input.split(",", 2);
            double lat = Double.parseDouble(parts[0].trim());
            double lon = Double.parseDouble(parts[1].trim());
            if (!validCoordinates(lat, lon)) throw new IllegalArgumentException("Coordinates out of range");
            return new City("Pinned location", coordinateLabel(lat, lon), lat, lon);
        }

        String encode() {
            try {
                return new JSONObject().put("name", name).put("area", area)
                        .put("latitude", latitude).put("longitude", longitude).toString();
            } catch (JSONException error) {
                throw new IllegalArgumentException(error);
            }
        }
    }

    private static final String FORECAST = "https://api.open-meteo.com/v1/forecast?";
    private static final String GEO = "https://geocoding-api.open-meteo.com/v1/search?";
    private static final String OSM = "https://photon.komoot.io/api/?";
    private static final String AIR = "https://air-quality-api.open-meteo.com/v1/air-quality?";

    static JSONObject forecast(City city) throws IOException, JSONException {
        JSONObject data = get(FORECAST + location(city) + "&forecast_days=7&forecast_hours=25"
                + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,"
                + "weather_code,cloud_cover,surface_pressure,wind_speed_10m,wind_direction_10m,wind_gusts_10m"
                + "&hourly=temperature_2m,weather_code,precipitation_probability,is_day,visibility,uv_index"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,"
                + "sunrise,sunset,uv_index_max");
        data.getJSONObject("current");
        data.getJSONObject("hourly").getJSONArray("time");
        data.getJSONObject("daily").getJSONArray("time");
        return data;
    }

    static JSONObject air(City city) throws IOException, JSONException {
        return get(AIR + location(city) + "&current=us_aqi,pm2_5,pm10").getJSONObject("current");
    }

    static List<City> search(String query) throws IOException, JSONException {
        String encoded = URLEncoder.encode(query, "UTF-8");
        List<City> indianPlaces = new ArrayList<>();
        List<City> otherPlaces = new ArrayList<>();
        Exception primaryFailure = null;
        try {
            readGeoNames(encoded, indianPlaces, otherPlaces);
        } catch (IOException | JSONException error) {
            primaryFailure = error;
        }
        boolean exactLocalMatch = false;
        for (City place : indianPlaces) {
            if (query.equalsIgnoreCase(place.name)) {
                exactLocalMatch = true;
                break;
            }
        }
        if (!exactLocalMatch) {
            try {
                readOpenStreetMap(encoded, indianPlaces, otherPlaces);
            } catch (IOException | JSONException error) {
                if (primaryFailure != null || (indianPlaces.isEmpty() && otherPlaces.isEmpty())) throw error;
            }
        }
        indianPlaces.addAll(otherPlaces);
        return indianPlaces;
    }

    private static void readGeoNames(String encoded, List<City> local, List<City> others)
            throws IOException, JSONException {
        JSONArray results = get(GEO + "name=" + encoded
                + "&count=15&language=en").optJSONArray("results");
        if (results == null) return;
        for (int i = 0; i < results.length(); i++) {
            JSONObject result = results.optJSONObject(i);
            if (result == null) continue;
            double lat = result.optDouble("latitude");
            double lon = result.optDouble("longitude");
            String name = result.optString("name");
            if (!validCoordinates(lat, lon) || name.isEmpty()) continue;
            String region = result.optString("admin1");
            String country = result.optString("country");
            String area = region.isEmpty() || region.equals(name) ? country
                    : country.isEmpty() ? region : region + ", " + country;
            ("IN".equals(result.optString("country_code")) ? local : others)
                    .add(new City(name, area, lat, lon));
        }
    }

    private static void readOpenStreetMap(String encoded, List<City> local, List<City> others)
            throws IOException, JSONException {
        JSONArray features = get(OSM + "q=" + encoded + "&limit=12"
                + "&layer=locality&layer=district&layer=city&layer=county").getJSONArray("features");
        for (int i = 0; i < features.length(); i++) {
            JSONObject feature = features.optJSONObject(i);
            if (feature == null) continue;
            JSONObject properties = feature.optJSONObject("properties");
            JSONObject geometry = feature.optJSONObject("geometry");
            if (properties == null || geometry == null) continue;
            JSONArray coords = geometry.optJSONArray("coordinates");
            if (coords == null) continue;
            double lat = coords.optDouble(1);
            double lon = coords.optDouble(0);
            String name = properties.optString("name");
            if (!validCoordinates(lat, lon) || name.isEmpty()) continue;
            String area = "";
            for (String part : new String[] {properties.optString("city"), properties.optString("county"),
                    properties.optString("state"), properties.optString("country")}) {
                if (!part.isEmpty() && !part.equalsIgnoreCase(name) && !area.contains(part)) {
                    area += area.isEmpty() ? part : ", " + part;
                }
            }
            List<City> matches = "IN".equals(properties.optString("countrycode")) ? local : others;
            boolean duplicate = false;
            for (City match : matches) {
                if (match.name.equalsIgnoreCase(name) && Math.abs(match.latitude - lat) < .025
                        && Math.abs(match.longitude - lon) < .025) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) matches.add(new City(name, area, lat, lon));
        }
    }

    static String coordinateLabel(double lat, double lon) {
        return String.format(Locale.ROOT, "%.4f, %.4f", lat, lon);
    }

    private static boolean validCoordinates(double lat, double lon) {
        return lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180;
    }

    private static String location(City city) {
        return "latitude=" + city.latitude + "&longitude=" + city.longitude + "&timezone=auto";
    }

    private static JSONObject get(String address) throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        try {
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "SkyIndex (Android weather app)");
            if (connection.getResponseCode() != 200) {
                throw new IOException("Weather provider returned " + connection.getResponseCode());
            }
            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream response = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (response.size() + count > 512_000) throw new IOException("Weather response too large");
                    response.write(buffer, 0, count);
                }
                return new JSONObject(response.toString("UTF-8"));
            }
        } finally {
            connection.disconnect();
        }
    }

    private WeatherApi() {}
}
