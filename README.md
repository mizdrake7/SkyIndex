# Sky Index

**Open-source weather for Android, built in native Java.** Sky Index has two
editions that can be installed side by side. Both run on Android 7.0 or later.

## Download Lite or Plus

| Edition | What you get | APK |
| --- | --- | --- |
| **Lite 1.2** | Full forecast and air quality, a static weather illustration, and a compact download | [Download Lite · 42 KB](https://raw.githubusercontent.com/vbs-0/sky-index/62fbbe2606fc7fb30a7febcf791561d5d452d261/v1.6/SkyIndex-Lite.apk) |
| **Plus 1.6** | Everything in Lite, plus motion, an hourly temperature chart, and two home screen widgets | [Download Plus · 161 KB](https://raw.githubusercontent.com/vbs-0/sky-index/62fbbe2606fc7fb30a7febcf791561d5d452d261/v1.6/SkyIndex-Plus.apk) |

[Release notes for both editions](https://github.com/vbs-0/sky-index/releases) ·
[Apache 2.0 license](LICENSE)

## Features

- **Local forecasts** for towns, villages, and neighborhoods. Search by name,
  enter decimal coordinates such as `17.3850, 78.4867`, or use your current location.
- **24-hour and seven-day weather** with rain chance, wind, UV, sunrise and
  sunset, and air quality estimates.
- **Saved forecasts** remain available for the selected place while offline.
- **System light and dark themes**, a cloud launcher icon with themed Android
  support, and Celsius or Fahrenheit.
- Pull down or choose **Refresh forecast** from the menu. Open **About** for the
  app version and data sources.

### Plus scenes and widgets

The **Current weather** and **3-day forecast** widgets use the selected place.
Add them from **Settings** or your launcher’s widget picker. They share a
forecast cache and refresh job scheduled about once per hour, subject to Android.
Scene motion can be turned off in Settings and pauses offscreen and in Battery Saver.

## Built for a small footprint

Both editions use native Java views, the Android SDK, and R8. They have no
third-party runtime dependencies. They fetch the hourly window needed for the
screen alongside the full seven-day outlook. Plus decodes and caches individual
full-resolution weather scenes as needed.

The editions share their forecast and UI code. Lite’s package is
`com.skyindex.weather`. Plus uses `com.skyindex.weather.plus`.

## Build both APKs

Install Android SDK Platform 35, Build-Tools 35.0.0, a JDK, and zip. Set
`ANDROID_SDK_ROOT`, then run from the repository root:

```sh
./build-apk.sh          # SkyIndex-Lite.apk
./build-apk.sh --plus   # SkyIndex-Plus.apk
```

Both APKs are debug-signed for sideloading. Set `ANDROID_DEBUG_KEYSTORE` to the
matching key when building an update for an existing installation.

## Data and privacy

Location permission is used when you choose **Use my location**. Forecast
requests send the selected coordinates to Open-Meteo. Place searches send
the entered query to Open-Meteo’s geocoder or Photon. The selected place and
last successful forecast are stored on the device.

- Weather forecasts and current conditions. [Open-Meteo](https://open-meteo.com/)
- Air quality estimates via Open-Meteo. [Copernicus Atmosphere Monitoring Service](https://atmosphere.copernicus.eu/)
- Place results from [GeoNames](https://www.geonames.org/) and [© OpenStreetMap contributors](https://www.openstreetmap.org/copyright) via [Photon](https://photon.komoot.io/).

Open-Meteo’s public endpoints are intended for non-commercial use under the
[provider’s terms](https://open-meteo.com/en/terms).

## License

Sky Index is open source under the [Apache License, Version 2.0](LICENSE).
Weather and place data remain subject to their providers’ terms.
