# Sky Index (v1.2) — Android Source Project

Fresh, zero-dependency Android Studio / Gradle source code for **Sky Index**, preserving the exact package identity (`com.skyindex.weather`), icon (`ic_weather.xml`), permissions, and Open-Meteo / CAMS / GeoNames + Photon APIs of `SkyIndex (1).apk`, with layout and animation upgrades inspired by HyperOS 3 Weather.

## What's New in v1.2
1. **Current-Day First Layout**:
   - **Animated Top Hero Card** (temperature, condition, feels like, H/L, local time)
   - **Weather Details** immediately below the hero card (Humidity, Wind & Gusts, UV Index, Visibility, Surface Pressure, Cloud Cover, Rain Now, Sunrise/Sunset)
   - **Air Quality** (US AQI, PM2.5, PM10)
   - **Next 24 Hours** horizontal strip
   - **7-Day Forecast** placed below, with HyperOS 3-style temperature range bars (`TempRangeBarView`)
2. **Animated Hero Card (`AnimatedWeatherHeroView`)**:
   - Hardware-accelerated, zero-allocation-per-frame `Choreographer` loop supporting **Rain** (and Thunderstorm lightning), **Snow**, **Fog**, **Haze**, **Bright Sunlight**, and **Heat Wave** (plus Cloudy & Clear Night).
   - Tap the scene badge in the top-right corner of the hero card at any time to cycle through and preview all 6 animations on-device.
   - Automatically pauses in `onPause()` / `onDetachedFromWindow()` to prevent battery drain or memory leaks.
3. **Stability & UX Improvements**:
   - Quick `°C / °F` unit toggle saved in preferences.
   - Edge-to-edge system bar inset handling for Android 15 (API 35).
   - Null-safe JSON parsing, 1 MB response cap, non-fatal AQI loading, and lifecycle guards (`isFinishing() || isDestroyed()`) before UI updates.

## Package & Signing Note
- **Package Name (`applicationId`)**: `com.skyindex.weather`
- **Main Activity**: `com.skyindex.weather.MainActivity`
- **Version**: `versionCode 3`, `versionName "1.2"` (upgrades over `versionCode 2` / `1.1`)
- **Signing Key**: Your uploaded `SkyIndex (1).apk` was signed with a debug certificate (`CN=Android Debug, O=Android, C=US`, SHA-256: `4A:41:87:12:A7:E9:43:B5:8B:30:1F:BB:F9:6B:04:38:51:6D:08:F6:33:78:BE:5B:94:EC:09:76:D0:62:98:FD`). Because an APK never contains its private key, build with that same keystore to update in-place, or uninstall the previous APK once before installing a build signed with a new keystore.

## Build Instructions
1. Open this folder in **Android Studio** (or run `./gradlew assembleDebug` / `gradle assembleRelease` with Android SDK 35 installed).
2. Output APK will be at `app/build/outputs/apk/debug/app-debug.apk` (or `release/app-release.apk`).

## GitHub Actions Workflows Included
1. **`.github/workflows/build-apk.yml` (Recommended — fastest)**: Runs on `ubuntu-latest` on every push or manual dispatch, compiles both Debug and signed Release APKs with JDK 17 + Gradle 8.10.2 + Android SDK 35, and uploads them as downloadable artifacts (`SkyIndex-v1.2-APKs`). Optional repo secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) let you sign with your own keystore.
2. **`.github/workflows/ci-ssh.yml` (`CI ssh (Ubuntu 26.04)`)**: Your custom Ubuntu 26.04 workflow with fixed YAML indentation, Android SDK 35 + Gradle APK build + artifact upload, and an optional `enable_ssh` toggle for the `action-upterm` SSH debug session.
