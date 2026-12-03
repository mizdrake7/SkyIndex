package com.skyindex.weather;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;

import com.skyindex.weather.data.WeatherRepository;
import com.skyindex.weather.model.WeatherModels;
import com.skyindex.weather.model.WeatherModels.AirQuality;
import com.skyindex.weather.model.WeatherModels.CurrentWeather;
import com.skyindex.weather.model.WeatherModels.MinutelyPoint;
import com.skyindex.weather.model.WeatherModels.PlaceLocation;
import com.skyindex.weather.model.WeatherModels.WeatherBundle;

/**
 * Opt-in background JobService that checks severe weather, high AQI, or imminent rain
 * for the saved location and posts deduplicated local notifications.
 */
public final class WeatherAlertJobService extends JobService {

    public static final int JOB_ID = 4107;
    private static final long JOB_INTERVAL_MS = 2L * 60L * 60L * 1000L;
    private static final long ALERT_COOLDOWN_MS = 4L * 60L * 60L * 1000L;
    private static final String CHANNEL_ID = "skyindex_weather_alerts";
    private static final int NOTIFICATION_ID = 4108;

    private volatile boolean stopped = false;

    public static void syncSchedule(Context context) {
        if (context == null) return;
        WeatherRepository repo = new WeatherRepository(context);
        if (repo.isAlertsEnabled()) {
            schedule(context);
        } else {
            cancel(context);
        }
    }

    public static void schedule(Context context) {
        try {
            JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler == null) return;
            ComponentName cn = new ComponentName(context, WeatherAlertJobService.class);
            JobInfo job = new JobInfo.Builder(JOB_ID, cn)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(JOB_INTERVAL_MS)
                    .setPersisted(false)
                    .build();
            scheduler.schedule(job);
        } catch (Exception ignored) {
        }
    }

    public static void cancel(Context context) {
        try {
            JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler != null) {
                scheduler.cancel(JOB_ID);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        stopped = false;
        final Context appCtx = getApplicationContext();
        new Thread(() -> {
            try {
                WeatherRepository repo = new WeatherRepository(appCtx);
                if (!repo.isAlertsEnabled() || !hasInternet(appCtx)) {
                    return;
                }
                PlaceLocation saved = repo.loadSavedPlace();
                if (saved == null) return;

                WeatherBundle bundle = repo.fetchWeather(saved, 4_500, 5_500);
                if (stopped || bundle == null) return;

                AlertCandidate alert = evaluateAlert(bundle);
                if (alert != null && repo.shouldPostAlert(alert.key, ALERT_COOLDOWN_MS)) {
                    if (postNotification(appCtx, alert.title, alert.body)) {
                        repo.recordPostedAlert(alert.key);
                    }
                }
            } catch (Exception ignored) {
            } finally {
                try {
                    jobFinished(params, false);
                } catch (Exception ignored) {
                }
            }
        }, "SkyIndex-AlertJob").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        stopped = true;
        return false;
    }

    private static final class AlertCandidate {
        final String key;
        final String title;
        final String body;

        AlertCandidate(String key, String title, String body) {
            this.key = key;
            this.title = title;
            this.body = body;
        }
    }

    static AlertCandidate evaluateAlert(WeatherBundle bundle) {
        if (bundle == null || bundle.location == null) return null;
        String placeName = bundle.location.name;
        CurrentWeather cw = bundle.current;
        AirQuality aq = bundle.airQuality;

        if (cw.weatherCode >= 95) {
            return new AlertCandidate(
                    "storm_" + cw.weatherCode,
                    "Thunderstorm Alert · " + placeName,
                    WeatherModels.weatherCodeLabel(cw.weatherCode) + " reported nearby. Stay indoors and avoid open areas."
            );
        }
        if (cw.weatherCode == 65 || cw.weatherCode == 82 || cw.weatherCode == 66 || cw.weatherCode == 67) {
            return new AlertCandidate(
                    "rain_sev_" + cw.weatherCode,
                    "Severe Precipitation · " + placeName,
                    WeatherModels.weatherCodeLabel(cw.weatherCode) + " expected. Watch for slick roads and low visibility."
            );
        }
        if (cw.weatherCode == 75 || cw.weatherCode == 86) {
            return new AlertCandidate(
                    "snow_sev_" + cw.weatherCode,
                    "Heavy Snow Alert · " + placeName,
                    WeatherModels.weatherCodeLabel(cw.weatherCode) + " expected. Plan for winter travel delays."
            );
        }
        if (aq != null && aq.usAqi >= 151) {
            return new AlertCandidate(
                    "aqi_" + (aq.usAqi / 50),
                    "Air Quality Alert · " + placeName,
                    aq.usAqi + " US AQI (" + WeatherModels.aqiCategory(aq.usAqi) + "). Limit prolonged outdoor exertion."
            );
        }
        if (!bundle.minutely.isEmpty() && (Double.isNaN(cw.precipitationMm) || cw.precipitationMm <= 0.05)) {
            int checkLimit = Math.min(4, bundle.minutely.size());
            boolean imminentWet = false;
            for (int i = 0; i < checkLimit; i++) {
                MinutelyPoint mp = bundle.minutely.get(i);
                if (mp != null && mp.precipitationMm > 0.1) {
                    imminentWet = true;
                    break;
                }
            }
            if (imminentWet) {
                String summary = WeatherModels.buildMinutelySummary(bundle.minutely);
                if (!summary.isEmpty()) {
                    return new AlertCandidate(
                            "minutely_rain",
                            "Rain Starting Soon · " + placeName,
                            summary
                    );
                }
            }
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    private static boolean postNotification(Context context, String title, String body) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return false;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "Weather & Air Quality Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            ch.setDescription("Severe weather, high AQI, and imminent rain alerts for your saved location.");
            nm.createNotificationChannel(ch);
        }

        Intent launchIntent = new Intent(context, MainActivity.class);
        launchIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                context,
                4109,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context);

        builder.setSmallIcon(R.drawable.ic_weather_mono)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true);

        nm.notify(NOTIFICATION_ID, builder.build());
        return true;
    }

    private static boolean hasInternet(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            Network nw = cm.getActiveNetwork();
            if (nw == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(nw);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) {
            return true;
        }
    }
}
