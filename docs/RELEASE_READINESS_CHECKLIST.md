# VoxAegis — Phase 5.1 Release Readiness Checklist

**Application:** `com.voxaegis.app` (`versionName = "1.0.0"`, `versionCode = 1`, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`)  
**Branch:** `feature/voxaegis-phase5`  
**Overall Verdict:** **CONTROLLED PRE-RELEASE — NOT READY FOR PRODUCTION DISTRIBUTION**

---

## 1. Release Gate Checklist

| Gate Item | Status | Observed Evidence / Blocker |
|---|---|---|
| Clean Git state prior to Phase 5.1 (`47b76fa`) | **PASS** | Verified `feature/voxaegis-phase5` matching `origin/feature/voxaegis-phase5` |
| External release signing configuration & `.gitignore` hardening | **PASS** | Configured `VOXAEGIS_KEYSTORE_*` / `keystore.properties` lookup in `app/build.gradle.kts`; template at `android/keystore.properties.example`; secret extensions gitignored |
| Missing signing credentials build-time validation (`.\gradlew.bat clean; .\gradlew.bat assembleRelease`) | **PASS** | Failed loudly with explicit missing credential `GradleException`; refused unsigned release packaging |
| Debug APK build (`assembleDebug`) | **PASS** | `app-debug.apk` (`94,987,728` bytes), SHA-256 `59B32390BB8D50313AE320F411DCE33BB768B94681D0DAB3815B10AD68BEE3C3` |
| Android Test APK build (`assembleDebugAndroidTest`) | **PASS** | `app-debug-androidTest.apk` (`960,226` bytes), SHA-256 `4633D8A38E06AF5E1A98C1C8888F3397DE895D2C2BB7FE148818C14960762C7C` |
| Debug APK signature verification (`apksigner verify`) | **PASS** | Verified `CN=Android Debug` (SHA-256 `45ab4b055c7c7daa01ebd8028909dc0c5b751a5c2921b626bc195c89cc757a39`) |
| Bundled `aasist.onnx` uncompressed APK packaging | **PASS** | `assets/models/aasist.onnx` (`Length=1586664`, `CompressedLength=1586664`) verified in `app-debug.apk` |
| Android unit & Robolectric tests (`testDebugUnitTest`) | **PASS** | **23/23 tests passed** across 7 suites |
| Android Lint (`lintDebug`) | **PASS** | Passed with 0 fatal errors |
| Django REST backend verification (`manage.py check` + `pytest`) | **PASS** | `0` check issues; **16/16 pytest tests passed** |
| Physical Android device connected (`adb devices -l`) | **FAIL / BLOCKED** | 0 connected handsets, 0 AVDs, no `system-images/` installed |
| Connected instrumentation tests (`connectedDebugAndroidTest`) | **FAIL / BLOCKED** | `DeviceException: No connected devices!` |
| ARM64 device AASIST benchmarking & Keystore/Telecom hardware tests | **NOT TESTED** | Blocked pending physical ARM64 Android phone |
| Signed Release APK (`assembleRelease`) & signed AAB (`bundleRelease`) | **BLOCKED** | Blocked pending external release keystore + passwords (`VOXAEGIS_KEYSTORE_*` or `android/keystore.properties`) |
| Release APK installation, startup smoke test & `apksigner verify` on release binary | **NOT TESTED** | Depends on signed release APK and physical device |
| Production HTTPS Django deployment & FCM configuration | **NOT TESTED** | Required outside development loopback |

---

## 2. Exact Steps Required to Unblock Production Release

1. **Supply Release Keystore Credentials (Outside Git):**
   Set environment variables `VOXAEGIS_KEYSTORE_PATH`, `VOXAEGIS_KEYSTORE_PASSWORD`, `VOXAEGIS_KEY_ALIAS`, `VOXAEGIS_KEY_PASSWORD` (or populate ignored `android/keystore.properties` from `android/keystore.properties.example`), then run:
   ```powershell
   cd android
   .\gradlew.bat clean assembleRelease bundleRelease --no-daemon --no-configuration-cache
   & "$env:ANDROID_HOME\build-tools\35.0.1\apksigner.bat" verify --print-certs app\build\outputs\apk\release\app-release.apk
   ```
2. **Connect Physical ARM64 Android Phone (USB Debugging):**
   Run `adb devices -l` and execute:
   ```powershell
   .\gradlew.bat connectedDebugAndroidTest --no-daemon --no-configuration-cache
   adb install -r app\build\outputs\apk\release\app-release.apk
   ```
   Complete manual call-screening role assignment, Keystore init, SAF media decoding, and live HTTPS Django sync verification, then replace `BLOCKED`/`NOT TESTED` rows in the reports with observed metrics.
