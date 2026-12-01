package com.skyindex.weather;

final class Conditions {
    static String label(int code) {
        switch (code) {
            case 0: return "Clear";
            case 1: return "Mostly clear";
            case 2: return "Partly cloudy";
            case 3: return "Overcast";
            case 45: case 48: return "Fog";
            case 51: case 53: case 55: return "Drizzle";
            case 56: case 57: return "Freezing drizzle";
            case 61: case 63: return "Rain";
            case 65: return "Heavy rain";
            case 66: case 67: return "Freezing rain";
            case 71: case 73: case 75: case 77: return "Snow";
            case 80: case 81: case 82: return "Rain showers";
            case 85: case 86: return "Snow showers";
            case 95: return "Thunderstorm";
            case 96: case 99: return "Thunderstorm with hail";
            default: return "Conditions unavailable";
        }
    }

    static String aqi(double index) {
        if (index <= 50) return "Good";
        if (index <= 100) return "Moderate";
        if (index <= 150) return "Unhealthy for sensitive groups";
        if (index <= 200) return "Unhealthy";
        if (index <= 300) return "Very unhealthy";
        return "Hazardous";
    }

    private Conditions() {}
}
