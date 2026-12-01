package com.skyindex.weather;

import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

final class DeviceLocation implements LocationListener {
    interface Result {
        void ready(Location location, String failure);
    }

    private final LocationManager manager;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> finish(bestLocation(),
            "Couldn’t get a recent location. Try again or search for a place.");
    private Location best;
    private Result result;

    DeviceLocation(LocationManager manager) {
        this.manager = manager;
    }

    @SuppressWarnings("MissingPermission")
    void find(Result callback) {
        cancel();
        result = callback;
        if (manager == null) {
            finish(null, "Location is unavailable. Search for a place instead.");
            return;
        }

        boolean requested = false;
        for (String provider : new String[] {"fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER}) {
            try {
                if (!manager.isProviderEnabled(provider)) continue;
                remember(manager.getLastKnownLocation(provider));
                manager.requestLocationUpdates(provider, 0, 0, this, Looper.getMainLooper());
                requested = true;
            } catch (IllegalArgumentException | SecurityException ignored) {}
        }
        if (best != null && best.hasAccuracy() && best.getAccuracy() <= 3000) {
            finish(best, null);
        } else if (requested) {
            main.postDelayed(timeout, 18_000);
        } else {
            finish(best, "Turn on the phone’s location setting or search for a place.");
        }
    }

    private Location bestLocation() {
        return recent(best) ? best : null;
    }

    private void remember(Location location) {
        if (recent(location) && (best == null || location.getAccuracy() <= best.getAccuracy())) {
            best = location;
        }
    }

    private static boolean recent(Location location) {
        if (location == null) return false;
        long age = SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos();
        return age >= 0 && age <= 120_000_000_000L;
    }

    @Override public void onLocationChanged(Location location) {
        if (result == null) return;
        remember(location);
        if (recent(location) && location.hasAccuracy() && location.getAccuracy() <= 3000) {
            finish(location, null);
        }
    }

    @Override public void onProviderEnabled(String provider) {}
    @Override public void onProviderDisabled(String provider) {}
    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}

    private void finish(Location location, String failure) {
        Result callback = result;
        cancel();
        if (callback != null) callback.ready(location, location == null ? failure : null);
    }

    void cancel() {
        boolean listening = result != null;
        result = null;
        best = null;
        main.removeCallbacks(timeout);
        if (listening && manager != null) {
            try { manager.removeUpdates(this); } catch (SecurityException ignored) {}
        }
    }
}
