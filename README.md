# Sky Index

A native Android weather app with no third-party runtime libraries. Use your
current location, search for a town, village, or neighborhood, or enter decimal
coordinates such as `17.3850, 78.4867` in the place search field. The app shows
24-hour and seven-day forecasts, local sun times, UV, wind, and air quality.
The last successful forecast for the selected place is saved on-device.

## Editions

- **Lite** includes the full forecast, a static weather illustration, and the
  system light and dark themes. Its application ID is `com.skyindex.weather`.
- **Plus** adds illustrated weather scenes with motion, an hourly temperature
  chart, and two illustrated home-screen widgets. Its
  application ID is `com.skyindex.weather.plus`, so both editions can be
  installed together. Choose a place in Plus once to set up its forecast.

In either edition, pull down from the top of the forecast or choose
**Refresh forecast** from the top-right menu. Open **Settings** to change
temperature units and **About** for the app version and data sources.

Plus adds motion and widget controls to Settings. Both widgets are also
available in the launcher’s Widgets menu. They show the selected place,
share one forecast cache and refresh approximately every hour when the device
is online, subject to Android’s scheduling. Weather scene motion pauses
offscreen and in battery saver.

## Build

Install Android SDK Platform 35, Build-Tools 35.0.0, a JDK, and zip. Set
`ANDROID_SDK_ROOT` and run `./build-apk.sh` for `SkyIndex-Lite.apk` or
`./build-apk.sh --plus` for `SkyIndex-Plus.apk` from the repository root.
Android 7.0 (API 24) is the minimum for both editions. The script builds
with R8 and signs both editions for sideloading. Set `ANDROID_DEBUG_KEYSTORE`
to an existing signing key to build an update for an installation signed with
that key.

The app uses the phone’s location only when you select **Use my location**
and allow access. It sends the chosen forecast coordinates to
[Open-Meteo](https://open-meteo.com/), and sends manual place searches to
Open-Meteo’s geocoder or [Photon](https://photon.komoot.io/) for additional
matches. It uses Celsius by default, km/h, and local time. Open-Meteo's public endpoints are
intended for non-commercial use, subject to their
[terms](https://open-meteo.com/en/terms).

Forecasts by Open-Meteo. Air quality from the Copernicus Atmosphere Monitoring
Service (CAMS) via Open-Meteo. Place search from GeoNames via Open-Meteo and
[© OpenStreetMap contributors](https://www.openstreetmap.org/copyright) via Photon.
