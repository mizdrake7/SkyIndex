package com.skyindex.weather;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class WidgetRefreshJob extends JobService {
    private static final int JOB_ID = 41072;
    private static final long PERIOD_MS = 60 * 60_000L;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Future<?> pending;
    private int generation;

    static void updateSchedule(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler == null) return;
        if (!WidgetDisplay.hasWidgets(context)
                || ForecastStore.selected(ForecastStore.preferences(context)) == null) {
            scheduler.cancel(JOB_ID);
            return;
        }
        if (scheduler.getPendingJob(JOB_ID) != null) return;
        scheduler.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(context, WidgetRefreshJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(PERIOD_MS).setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters parameters) {
        SharedPreferences preferences = ForecastStore.preferences(this);
        WeatherApi.City city = ForecastStore.selected(preferences);
        if (city == null || !WidgetDisplay.hasWidgets(this)) return false;
        long startedAt = System.currentTimeMillis();
        if (ForecastStore.matches(preferences, city)
                && startedAt - preferences.getLong("fetched", 0) < ForecastStore.FRESH_MS) return false;

        int run = ++generation;
        pending = worker.submit(() -> {
            JSONObject next = null;
            try { next = WeatherApi.forecast(city); } catch (Exception ignored) {}
            JSONObject result = next;
            main.post(() -> {
                if (run != generation) return;
                pending = null;
                if (result != null && ForecastStore.save(preferences, city, result, startedAt)) {
                    WidgetDisplay.updateAll(this);
                }
                jobFinished(parameters, false);
            });
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters parameters) {
        cancelPending();
        return false;
    }

    private void cancelPending() {
        generation++;
        if (pending != null) {
            pending.cancel(true);
            pending = null;
        }
    }

    @Override public void onDestroy() {
        cancelPending();
        worker.shutdownNow();
        super.onDestroy();
    }
}
