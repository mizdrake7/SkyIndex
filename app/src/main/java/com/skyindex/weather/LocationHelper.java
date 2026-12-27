package com.skyindex.weather;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

import com.skyindex.weather.model.LocationNormalizer;
import com.skyindex.weather.model.WeatherModels.PlaceLocation;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Handles runtime location permission checks, freshness validation for last-known fixes,
 * active LocationManager queries (API 24-35), reverse geocoding via Android Geocoder,
 * and timeout/lifecycle cancellation.
 */
public final class LocationHelper {

    public static final int REQ_LOCATION = 1001;
    public static final long LOCATION_MAX_AGE_MS = 15L * 60L * 1000L;
    private static final long LOCATION_TIMEOUT_MS = 15_000L;

    public interface Callback {
        void onLocationFound(Location location);
        void onLocationStatus(String message);
    }

    private final Activity activity;
    private final Handler mainHandler;
    private final Callback callback;

    private CancellationSignal locationCancelSignal;
    private LocationListener legacyLocationListener;
    private Runnable locationTimeoutRunnable;

    public LocationHelper(Activity activity, Handler mainHandler, Callback callback) {
        this.activity = activity;
        this.mainHandler = mainHandler;
        this.callback = callback;
    }

    public boolean hasLocationPermission() {
        boolean fine = activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean coarse = activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        return fine || coarse;
    }

    public void requestLocationOrPrompt() {
        if (!hasLocationPermission()) {
            activity.requestPermissions(new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
            }, REQ_LOCATION);
            return;
        }
        fetchDeviceLocation();
    }

    public void onRequestPermissionsResult(int requestCode, int[] grantResults) {
        if (requestCode != REQ_LOCATION) return;
        boolean granted = false;
        if (grantResults != null) {
            for (int r : grantResults) {
                if (r == PackageManager.PERMISSION_GRANTED) {
                    granted = true;
                    break;
                }
            }
        }
        if (granted) {
            fetchDeviceLocation();
        } else {
            callback.onLocationStatus("Turn on location permission or search for a place.");
        }
    }

    @SuppressWarnings("MissingPermission")
    public void fetchDeviceLocation() {
        if (!hasLocationPermission()) {
            callback.onLocationStatus("Turn on location permission or search for a place.");
            return;
        }
        LocationManager lm = (LocationManager) activity.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            callback.onLocationStatus("Couldn’t get a recent location. Try again or search for a place.");
            return;
        }

        Location best = null;
        String[] providers = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? new String[]{LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER,
                LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER}
                : new String[]{LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER,
                LocationManager.PASSIVE_PROVIDER};

        for (String provider : providers) {
            try {
                if (provider == null) continue;
                Location cand = lm.getLastKnownLocation(provider);
                if (cand != null && (best == null || cand.getTime() > best.getTime())) {
                    best = cand;
                }
            } catch (Exception ignored) {
            }
        }

        long now = System.currentTimeMillis();
        boolean isFresh = best != null && best.getTime() > 0L
                && (now - best.getTime()) >= 0L
                && (now - best.getTime()) <= LOCATION_MAX_AGE_MS;
        if (isFresh) {
            callback.onLocationFound(best);
            return;
        }

        final Location staleFallback = best;
        callback.onLocationStatus("Finding your location…");
        cancel();

        String activeProvider = selectActiveProvider(lm);
        if (activeProvider == null) {
            if (staleFallback != null) {
                callback.onLocationFound(staleFallback);
            } else {
                callback.onLocationStatus("Turn on the phone’s location setting or search for a place.");
            }
            return;
        }

        try {
            locationTimeoutRunnable = () -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                cancel();
                if (staleFallback != null) {
                    callback.onLocationFound(staleFallback);
                } else {
                    callback.onLocationStatus("Location timed out. Search for a place or swipe down to retry.");
                }
            };
            mainHandler.postDelayed(locationTimeoutRunnable, LOCATION_TIMEOUT_MS);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationCancelSignal = new CancellationSignal();
                lm.getCurrentLocation(activeProvider, locationCancelSignal, activity.getMainExecutor(), loc -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    cancel();
                    if (loc != null) {
                        callback.onLocationFound(loc);
                    } else if (staleFallback != null) {
                        callback.onLocationFound(staleFallback);
                    } else {
                        callback.onLocationStatus("Couldn’t get a recent location. Try again or search for a place.");
                    }
                });
            } else {
                legacyLocationListener = new LocationListener() {
                    @Override
                    public void onLocationChanged(Location loc) {
                        cancel();
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        if (loc != null) {
                            callback.onLocationFound(loc);
                        } else if (staleFallback != null) {
                            callback.onLocationFound(staleFallback);
                        }
                    }
                    @Override public void onStatusChanged(String p, int s, Bundle b) {}
                    @Override public void onProviderEnabled(String p) {}
                    @Override public void onProviderDisabled(String p) {}
                };
                lm.requestSingleUpdate(activeProvider, legacyLocationListener, Looper.getMainLooper());
            }
        } catch (Exception e) {
            cancel();
            if (staleFallback != null) {
                callback.onLocationFound(staleFallback);
            } else {
                callback.onLocationStatus("Couldn’t get a recent location. Try again or search for a place.");
            }
        }
    }

    private static String selectActiveProvider(LocationManager lm) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
                return LocationManager.FUSED_PROVIDER;
            }
        } catch (Exception ignored) {
        }
        try {
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                return LocationManager.NETWORK_PROVIDER;
            }
        } catch (Exception ignored) {
        }
        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                return LocationManager.GPS_PROVIDER;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    @SuppressWarnings("MissingPermission")
    public void cancel() {
        if (locationTimeoutRunnable != null) {
            mainHandler.removeCallbacks(locationTimeoutRunnable);
            locationTimeoutRunnable = null;
        }
        if (locationCancelSignal != null) {
            try {
                locationCancelSignal.cancel();
            } catch (Exception ignored) {
            }
            locationCancelSignal = null;
        }
        if (legacyLocationListener != null) {
            try {
                LocationManager lm = (LocationManager) activity.getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) lm.removeUpdates(legacyLocationListener);
            } catch (Exception ignored) {
            }
            legacyLocationListener = null;
        }
    }

    /**
     * Converts GPS coordinates to a normalized PlaceLocation using Android's Geocoder
     * when available on the device, returning null if unavailable or empty so callers
     * can fall back to network reverse geocoding.
     */
    @SuppressWarnings("deprecation")
    public static PlaceLocation reverseGeocodeWithGeocoder(Context context, double lat, double lon) {
        if (context == null || Double.isNaN(lat) || Double.isNaN(lon)) return null;
        try {
            if (!Geocoder.isPresent()) return null;
            Geocoder geocoder = new Geocoder(context.getApplicationContext(), Locale.ENGLISH);
            Address best = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                CountDownLatch latch = new CountDownLatch(1);
                AtomicReference<Address> ref = new AtomicReference<>();
                geocoder.getFromLocation(lat, lon, 1, new Geocoder.GeocodeListener() {
                    @Override
                    public void onGeocode(List<Address> addresses) {
                        if (addresses != null && !addresses.isEmpty()) {
                            ref.set(addresses.get(0));
                        }
                        latch.countDown();
                    }

                    @Override
                    public void onError(String errorMessage) {
                        latch.countDown();
                    }
                });
                latch.await(2500L, TimeUnit.MILLISECONDS);
                best = ref.get();
            } else {
                List<Address> addresses = geocoder.getFromLocation(lat, lon, 1);
                if (addresses != null && !addresses.isEmpty()) {
                    best = addresses.get(0);
                }
            }
            if (best == null) return null;

            String name = firstNonEmptyNonNumeric(
                    best.getLocality(),
                    best.getSubLocality(),
                    best.getSubAdminArea(),
                    best.getFeatureName(),
                    best.getAdminArea()
            );
            if (name.isEmpty()) return null;

            return LocationNormalizer.normalize(
                    name,
                    best.getAdminArea(),
                    best.getSubAdminArea(),
                    best.getCountryName(),
                    best.getCountryCode(),
                    lat,
                    lon,
                    true
            );
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String firstNonEmptyNonNumeric(String... values) {
        if (values == null) return "";
        for (String v : values) {
            if (v == null) continue;
            String trimmed = v.trim();
            if (!trimmed.isEmpty() && !trimmed.matches("^\\d+[A-Za-z]?$")) {
                return trimmed;
            }
        }
        return "";
    }
}
