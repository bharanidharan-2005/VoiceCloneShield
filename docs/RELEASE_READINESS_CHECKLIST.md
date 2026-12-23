# VoxAegis — Release Readiness Checklist

**Target Application:** `com.voxaegis.app` (`versionName = "1.0.0"`, `versionCode = 1`)  
**SDK Targets:** `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`  
**Branch:** `feature/voxaegis-phase5`  
**Overall Release Verdict:** **CONTROLLED PRE-RELEASE / NOT YET READY FOR PUBLIC PLAY STORE RELEASE** (Requires physical ARM64 validation + release signing keystore)

---

## 1. Release Verification Checklist

| Check Item | Status | Evidence / Blocker |
|---|---|---|
| Clean source compilation (`assembleDebug`) | **PASS** | `app-debug.apk` (`95,144,997` bytes) built with zero errors |
| R8 minification & resource shrinking (`assembleRelease`) | **PASS (Unsigned)** | `app-release-unsigned.apk` (`77,345,899` bytes) verified with `proguard-rules.pro` (`isMinifyEnabled = true`, `isShrinkResources = true`) |
| Bundled AASIST asset uncompressed packaging | **PASS** | `androidResources { noCompress += "onnx" }` verified (`aasist.onnx` = `1,586,664` bytes) |
| Instrumentation APK compilation (`assembleDebugAndroidTest`) | **PASS** | `app-debug-androidTest.apk` (`960,226` bytes) |
| Android Lint & Release Vital Lint | **PASS** | `:app:lintDebug` and `:app:lintVitalRelease` passed cleanly |
| Android JVM & Robolectric test suite (`testDebugUnitTest`) | **PASS** | **23/23 tests passed** across 7 suites (`0` failures, `0` skipped) |
| Django backend checks & integration suite | **PASS** | `manage.py check` (`0 issues`) + **16/16 pytest tests passed** |
| Network Security Config (`HTTPS` remote + loopback dev) | **PASS** | Verified in `network_security_config.xml` + manifest `@xml/network_security_config` |
| On-device `aasist.onnx` parity vs PyTorch `AASIST.pth` | **PASS (CPU)** | Max abs diff `9.54e-07` on x86_64 CPU |
| **Physical ARM64 device `connectedDebugAndroidTest`** | **BLOCKED** | **Blocker 1:** No attached phone (`adb devices -l` empty) and no AVD system image locally |
| **Release Signing Configuration (`signingConfigs.release`)** | **FAIL / MISSING** | **Blocker 2:** `assembleRelease` outputs `app-release-unsigned.apk`; release keystore not configured |
| **Signed App Bundle (`.aab`) generation (`bundleRelease`)** | **BLOCKED** | **Blocker 3:** Depends on release keystore provisioning |
| **Production HTTPS backend deployment & FCM keys** | **NOT CONFIGURED** | Required only if opt-in cloud sync / push alerts are enabled in production |

---

## 2. Exact Release Blockers Must-Fix Before Beta/Store Rollout

1. **Provision Release Signing Keystore:** Configure CI/local environment variables (`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) in `android/app/build.gradle.kts` (`signingConfigs.release`) and produce a signed AAB/APK — never commit `.jks`/`.keystore` files or passwords into Git.
2. **Execute Hardware Validation Suite on Physical ARM64 Devices:** Connect target Android 10–15 handsets via USB debugging, run `.\gradlew.bat connectedDebugAndroidTest`, execute manual call-screening role tests + real microphone enrollment tests + live audio scanning across compressed MP3/M4A/OGG files, and update `PHYSICAL_DEVICE_VALIDATION_REPORT.md` & `AI_MODEL_PERFORMANCE_REPORT.md`.
3. **Provision HTTPS Staging/Production Django Endpoint (if cloud features enabled):** Deploy Django backend behind TLS, configure allowed hosts & CSRF/CORS origins, verify `10.0.2.2` vs HTTPS behavior, and confirm runtime API-key / JWT token rotation over TLS.
