# Sky Index — Android Weather App

**Sky Index** is a lightweight, zero-dependency, open-source Android weather application built purely on the Android SDK (`minSdk 24`, `targetSdk 35`). It pairs a HyperOS 3–inspired animated hero experience and a current-day-first information hierarchy with Open-Meteo multi-model forecasts, CAMS air quality & pollen telemetry, pure-math astronomy, and a theme-aware home screen widget.

---

## Features

### 1. Animated Hero Card & Quick Place Switching
- **Hardware-Accelerated Sky Engine (`AnimatedWeatherHeroView` & `AnimatedWeatherEmblemView`)**: Zero-allocation-per-frame `Choreographer` loop supporting **Bright Sunlight**, **Heat Wave**, **Rain**, **Thunderstorm**, **Snow**, **Fog**, **Haze**, **Cloudy**, and **Clear Night**.
- **Interactive Scene Preview**: Tap the scene badge in the top-right corner of the hero card to cycle through 6 built-in weather scene previews on-device, then tap again to return to live conditions.
- **Swipeable Multi-City Navigation (`SwipeHeroFrame`)**: Swipe left or right on the hero card to switch across saved places (up to 8), or use the scrollable quick-switcher chips above the card (backed by an O(1) cached temperature summary lookup; long-press an inactive chip to remove it).
- **Rich Hero Summary**: Displays current temperature, live animated weather emblem, condition label, feels-like temperature, daily High/Low, comparison with yesterday's high (`° warmer/cooler than yesterday`), and local date/time (`As of ... local` or `Saved · ...`).
- **Battery-Safe Lifecycle**: Automatically pauses animations in `onPause()`, `onDetachedFromWindow()`, and dynamically when the hero card scrolls out of the viewport.

### 2. Current-Day-First Layout & Weather Details
- **Pull-to-Refresh & Offline Resilience (`PullToRefreshLayout`)**: Custom pull-to-refresh container with haptic feedback, horizontal gesture yielding, connectivity checks, 30-minute stale-data reminders, and per-place offline JSON caching.
- **Weather Advisories & Smart Insights**: Surfaces active alerts (Thunderstorm, Heavy/Freezing Precipitation, High Wind, Heat, Freeze/Frost, High AQI ≥ 151, High UV ≥ 8.0) with a multi-advisory dialog, or a contextual daily insight summary.
- **2-Hour Precipitation Nowcast (`MinutelyRainView`)**: Automatically appears when precipitation is expected, displaying an 8 × 15-minute `minutely_15` bar chart and start/stop timing summary.
- **Weather Details Card**: Equal-height two-column tiles paired with custom zero-allocation vector instrument glyphs (`MetricGlyphView`, `WindCompassView`, `MoonPhaseView`, `LevelBarView`):
  - **Humidity**: Relative humidity %, dew point, and Stull wet-bulb temperature.
  - **Wind**: Speed, compass direction, Beaufort scale label, wind gusts, and live compass dial.
  - **UV Index**: Current UV value and category, spectrum gauge bar, and today's maximum.
  - **Visibility**: Distance with atmospheric clarity/haze label.
  - **Surface Pressure**: Surface pressure, 3-hour barometric trend (`↑ Rising`, `→ Steady`, `↓ Falling`), and MSL pressure.
  - **Cloud Cover**: Coverage %, daily bright sunshine duration, and freezing level height (when temperature ≤ 8 °C).
  - **Rain Now**: Current precipitation rate plus today's total accumulation and precipitation hours.
  - **Moon Phase & Daylight Path (`SunArcView`)**: Lunar phase name, illumination %, lunar age, and a sunrise-to-sunset parabolic arc showing daylight duration, daylight delta vs. yesterday, and remaining daylight/sunrise countdown.
  - **Sun & Moon Astronomy Dialog (`AstronomyCalculator`)**: Tap the Moon Phase tile or Daylight Path card to view lunar age, countdowns to Full/New Moon, civil dawn & dusk, morning/evening golden hours, solar noon & max elevation angle, bright sunshine hours, and stargazing sky quality.

### 3. Air Quality, Hourly Trends, Extended Forecast & Atmosphere
- **Air Quality & Pollen (Open-Meteo CAMS)**:
  - **US AQI** score, health category, 6-stop spectrum bar, and actionable health advice.
  - Detailed pollutant breakdown: **PM₂.₅**, **PM₁₀**, **O₃**, **NO₂**, **SO₂**, **EU AQI**, **Carbon Monoxide (CO)**, **Dust**, and **Aerosol Optical Depth (AOD)**.
  - Identifies the **primary pollutant**, displays today's **24-hour US AQI range**, lists active **pollen counts** (Grass, Birch, Alder, Ragweed, Mugwort, Olive), and falls back to same-place cached AQI data if the air-quality endpoint is temporarily unavailable.
- **Next 24 Hours (`HourlyChartView`)**:
  - Header badge showing the 24-hour temperature span.
  - Interactive curve chart with 4 switchable modes (**Temp**, **Rain**, **Wind**, **UV**) and touch/drag scrubbing synced bidirectionally with the hourly tile strip.
  - Scrollable hourly strip (`WeatherIconView`); tap any hour tile or scrub the chart to inspect inline feels-like, humidity, wind/gusts, cloud cover, rain probability/volume, UV, and freezing level details.
- **7-Day / 14-Day Forecast (`TempRangeBarView`)**:
  - Min/max temperature range bars, precipitation probability, and tap-to-expand daily details (full date, condition, rain probability & accumulation, snowfall, max wind, max UV, sunrise/sunset, daylight duration, sunshine hours, and precipitation hours).
  - Toggle inline between **7-day** and **14-day** views (14 days supported on Best Match, ECMWF IFS, and NOAA GFS; 7 days on DWD ICON).
- **Atmosphere & Solar Card**:
  - **Solar Irradiance** (`W/m²` and intensity category)
  - **Storm Energy (CAPE)** (`J/kg` and convective potential category)
  - **Dryness (VPD)** (`kPa`, dryness category, and computed absolute humidity in `g/m³`)
  - **Elevation** (`m` / `ft` and computed air density in `kg/m³`)

### 4. Personalization, Models, Widget & Alerts
- **4 Built-in Themes (`MonetTheme`)**:
  - **System / Monet**: Automatically follows system Light/Dark mode with Android 12+ (`API 31+`) dynamic Monet colors.
  - **Monet Dark**: Dark Monet palette (with dark fallback on older releases).
  - **AMOLED Black**: Pure `#000000` background with Monet accents on Android 12+.
  - **Light**: Clean light palette with Monet accents on Android 12+.
- **Selectable Forecast Models**: **Best Match (Auto)**, **ECMWF IFS** (`ecmwf_ifs025`), **NOAA GFS** (`gfs_seamless`), and **DWD ICON** (`icon_seamless`), with automatic fallback to Best Match if a model rejects parameters or ranges.
- **Granular Units & Presets**:
  - Quick `°C / °F` top-bar toggle plus full unit customization for temperature (`°C`, `°F`), wind (`km/h`, `mph`, `m/s`), precipitation (`mm`, `in`), visibility (`km`, `mi`), pressure (`hPa`, `inHg`, `mmHg`), and time format (`24-hour` / `12-hour AM/PM`).
  - One-tap **All Metric** and **All Imperial** presets.
- **Home Screen Widget (`WeatherWidgetProvider`)**: System/Monet-aware widget (System, Dark, AMOLED, Light) displaying location, current temperature, condition, H/L, local date/time, automatic stale-cache background refresh, and tap-to-refresh.
- **Opt-in Weather & AQI Alerts (`WeatherAlertJobService`)**: Optional `JobScheduler`-based background checks for severe weather codes, high AQI, or imminent rain with notification cooldown deduplication.
- **Dual Geocoding & Share**: Search via Open-Meteo Geocoding (GeoNames) with Photon (OpenStreetMap) fallback for towns, villages, and neighborhoods, reverse-geocode GPS/network coordinates, enter `latitude, longitude` directly, manage saved places, clear caches, and share plain-text weather summaries (`ACTION_SEND`).
- **Adaptive Launcher Icon**: Custom quantized adaptive foreground artwork (`ic_weather_fg_art.png`) with adaptive background and monochrome layers (`ic_weather_bg.xml`, `ic_weather_mono.xml`).

---

## Architecture & Project Structure

Sky Index uses **zero third-party runtime libraries**—every chart, weather animation, compass, moon phase, and layout component is written directly on top of the Android framework (`android.*` and `org.json.*`), enabling fast builds and a small release APK with R8 minification and resource shrinking enabled.

```text
app/src/
├── main/
│   ├── AndroidManifest.xml                   # Permissions, MainActivity, Widget receiver & JobService
│   ├── java/com/skyindex/weather/
│   │   ├── MainActivity.java                 # Shell UI, state coordination & lifecycle
│   │   ├── LocationHelper.java               # Freshness-checked location queries & timeouts
│   │   ├── WeatherDialogs.java               # Settings, search, astronomy & advisory dialogs
│   │   ├── WeatherWidgetProvider.java        # Home screen AppWidgetProvider & auto-refresh
│   │   ├── WeatherAlertJobService.java       # Opt-in JobScheduler severe weather & AQI alerts
│   │   ├── data/
│   │   │   └── WeatherRepository.java        # Parallel Open-Meteo/CAMS/Geocoding client & file cache
│   │   ├── model/
│   │   │   ├── AstronomyCalculator.java      # Pure-math lunar cycle, solar elevation & stargazing
│   │   │   ├── WeatherFormatter.java         # Thread-safe formatting shared across UI, widget & tests
│   │   │   └── WeatherModels.java            # Domain models, units, advisories & physics helpers
│   │   └── ui/
│   │       ├── AnimatedWeatherHeroView.java  # Choreographer-driven sky & particle backgrounds
│   │       ├── AnimatedWeatherEmblemView.java# Animated hero weather emblem
│   │       ├── HourlyChartView.java          # Interactive 24-hour Temp/Rain/Wind/UV scrubbing chart
│   │       ├── LevelBarView.java             # Multi-stop spectrum bar (UV & US AQI)
│   │       ├── MetricGlyphView.java          # Custom instrument glyphs for detail & atmosphere tiles
│   │       ├── MinutelyRainView.java         # 2-hour (8 x 15 min) precipitation bar chart
│   │       ├── MonetTheme.java               # System / Monet, Monet Dark, AMOLED, and Light themes
│   │       ├── MoonPhaseView.java            # Vector crescent/gibbous moon phase renderer
│   │       ├── PullToRefreshLayout.java      # Custom pull-to-refresh container
│   │       ├── SunArcView.java               # Sunrise-to-sunset parabolic arc
│   │       ├── TempRangeBarView.java         # Multi-day temperature span bar
│   │       ├── WeatherIconView.java          # Compact vector weather icons for lists
│   │       └── WindCompassView.java          # Compass dial with directional needle
│   └── res/                                  # Adaptive launcher icons, widget layouts & XML configs
└── test/java/com/skyindex/weather/           # Pure-Java JUnit 4 unit tests
```

### Data Sources & Permissions
- **Forecast**: `api.open-meteo.com/v1/forecast` (Best Match, `ecmwf_ifs025`, `gfs_seamless`, `icon_seamless`)
- **Air Quality & Pollen**: `air-quality-api.open-meteo.com/v1/air-quality` (CAMS, `&timezone=auto`)
- **Geocoding & Reverse Geocoding**: `geocoding-api.open-meteo.com/v1/search` with `photon.komoot.io` fallback
- **Permissions**: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, `POST_NOTIFICATIONS` (optional alerts)
- **Security**: `android:allowBackup="false"`, `android:usesCleartextTraffic="false"`, 1 MB HTTP response cap

---

## Package, Signing & Build Instructions

### Package Details
- **Application ID**: `com.skyindex.weather`
- **Main Activity**: `com.skyindex.weather.MainActivity`
- **Compatibility**: `minSdk 24` · `compileSdk 35` / `targetSdk 35` · Java 11 · AGP `8.7.3`

> **Signing Key Note**: Earlier `SkyIndex (1).apk` builds were signed with a debug certificate (`CN=Android Debug, O=Android, C=US`, SHA-256: `4A:41:87:12:A7:E9:43:B5:8B:30:1F:BB:F9:6B:04:38:51:6D:08:F6:33:78:BE:5B:94:EC:09:76:D0:62:98:FD`). Because an APK never contains its private key, sign with that same keystore to upgrade in-place, or uninstall a differently signed build once before installing a new release signature.

### Local Build
1. Open the repository in **Android Studio** (or ensure Android SDK 35 and JDK 17/11+ are configured).
2. Build from the command line using Gradle (`8.10.2` recommended):
   ```bash
   gradle assembleDebug assembleRelease --no-daemon
   ```
3. Outputs are generated at:
   - Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
   - Release APK (unsigned): `app/build/outputs/apk/release/app-release-unsigned.apk`

### GitHub Actions CI Workflows
1. **`.github/workflows/build-apk.yml`** (`Build SkyIndex APK`): Runs on `ubuntu-latest` on pushes to `main`/`master` or manual `workflow_dispatch`. Sets up JDK 17, Gradle 8.10.2, and Android SDK 35, builds Debug and aligned/signed Release APKs, and uploads them as workflow artifacts. Supports repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` (falling back to a generated temporary PKCS12 keystore when secrets are unset).
2. **`.github/workflows/ci-ssh.yml`** (`CI ssh (Ubuntu 26.04)`): Manual `workflow_dispatch` workflow targeting `ubuntu-26.04` with Android SDK 35 setup, APK compilation/signing, artifact upload, and an optional `enable_ssh` input to open an interactive `upterm` debug session.
