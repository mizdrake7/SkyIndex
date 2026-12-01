package com.skyindex.weather;

import android.content.Context;
import android.content.res.Configuration;

final class WeatherColors {
    final int background;
    final int card;
    final int ink;
    final int muted;
    final int accent;
    final int outline;

    WeatherColors(Context context, boolean plus) {
        boolean dark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (plus) {
            background = dark ? 0xff0b1322 : 0xffedf3fa;
            card = dark ? 0xff122036 : 0xffffffff;
            ink = dark ? 0xfff0f6ff : 0xff17283f;
            muted = dark ? 0xffb2c4dd : 0xff4e617b;
            accent = dark ? 0xff9acbff : 0xff255d9d;
            outline = dark ? 0xff263a56 : 0xffd8e4f1;
        } else {
            background = dark ? 0xff111916 : 0xfff2f5f3;
            card = dark ? 0xff1a2822 : 0xffffffff;
            ink = dark ? 0xffeef9f2 : 0xff152820;
            muted = dark ? 0xffb4c9bd : 0xff496155;
            accent = dark ? 0xff9ee3bd : 0xff17634e;
            outline = dark ? 0xff344a40 : 0xffd7e4dd;
        }
    }
}
