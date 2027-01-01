# CyclePulse

Android cycling tracker with automatic GPS warm-up, color-coded route maps, 1 km split TTS announcements, weekly/monthly/total riding & resting stats, and built-in in-app updates.

## Publishing an Update

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Commit and push to `main`.
3. Tag and push a release:
   ```bash
   git tag v1.1.0
   git push origin v1.1.0
   ```
GitHub Actions will automatically build the APK, generate `version.json`, and publish the release. Installed CyclePulse apps will detect the update, show a notification, and allow downloading & installing directly inside the app.

+  ## Download
        6 +
        7 +  - **Latest APK (direct download):** https://github.com/Atishey17/CyclePulse/releases/latest/download/app-debug.apk
        8 +  - **Releases page:** https://github.com/Atishey17/CyclePulse/releases/latest
        9 +
