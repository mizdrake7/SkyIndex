package com.skyindex.weather;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

public final class ForecastWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        WidgetDisplay.update(context, manager, ids, true);
        WidgetRefreshJob.updateSchedule(context);
    }

    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager,
                                                     int id, Bundle options) {
        WidgetDisplay.update(context, manager, new int[] {id}, true);
    }

    @Override public void onDisabled(Context context) {
        WidgetRefreshJob.updateSchedule(context);
    }
}
