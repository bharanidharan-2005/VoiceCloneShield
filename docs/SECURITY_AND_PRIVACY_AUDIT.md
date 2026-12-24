# VoxAegis — Security & Privacy Audit Report (Phase 5.1)

**Application ID:** `com.voxaegis.app` (`versionCode = 1`, `versionName = "1.0.0"`)  
**Branch:** `feature/voxaegis-phase5`

---

## 1. Security & Privacy Verification Status

| Security Control / Audit Item | Status | Observed Verification |
|---|---|---|
| Manifest permissions minimized (`aapt2 dump permissions`) | **PASS** | Only `RECORD_AUDIO`, `POST_NOTIFICATIONS`, `READ_CONTACTS`, `INTERNET`, `VIBRATE` (+ `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) |
| `android:allowBackup="false"` enforced | **PASS** | Verified in `AndroidManifest.xml` preventing unencrypted ADB/cloud extraction |
| Cleartext remote HTTP blocked (`network_security_config.xml`) | **PASS** | `<base-config cleartextTrafficPermitted="false">`; cleartext allowed strictly for `10.0.2.2`, `127.0.0.1`, `localhost` |
| Client-side HTTPS guard (`BackendSyncClient.validateEndpointUrl`) | **PASS** | Verified in `VoxAegisMigrationAndOrchestratorTest` |
| Consent gates for cloud audio upload, voice template extraction & guardian alerts | **PASS** | Verified `SecurityException` enforcement in `VoxAegisMigrationAndOrchestratorTest` & `Phase4FamilyAndMultilingualTest` |
| External release signing secret handling (`build.gradle.kts` + `.gitignore`) | **PASS** | Reads `VOXAEGIS_KEYSTORE_*` env vars or ignored `android/keystore.properties`; zero hardcoded secrets; `.jks`, `.keystore`, `.p12`, `.pk8`, `keystore.properties` gitignored |
| Missing release credential validation gate | **PASS** | Verified via `.\gradlew.bat assembleRelease` failing loudly with missing field details |
| ProGuard / R8 keep rules (`proguard-rules.pro`) | **PASS** | `isMinifyEnabled = true` and `isShrinkResources = true` preserved; verified against `:app:minifyReleaseWithR8` (pre-credential gate) |
| Safe-Word hashing & offline replay protection (`SensitiveValueHasher`, `OfflineSafeWordProtocol`) | **PASS** | Salted PBKDF2-HMAC-SHA256 (`100,000` iterations) + HMAC time-bounded single-use nonces verified in unit tests |
| Django API auth, JWT refresh rotation, blacklist logout & user isolation | **PASS** | `16/16` backend pytest tests + `MockWebServer` Android flow test passed |
| `apksigner verify` on `app-debug.apk` | **PASS** | Verified debug signature (`CN=Android Debug`, SHA-256 `45ab4b05...757a39`) |
| Hardware-backed `AndroidKeyStore` initialization on ARM64 phone | **BLOCKED** | Requires attached physical Android handset (`adb devices` empty) |
| Release APK cryptographic signing (`apksigner verify` on release APK/AAB) | **BLOCKED** | Release keystore credentials not supplied in build environment |

---

## 2. Explicit Platform & AI Disclosures Verified in Code

- `VoxAegisCallScreeningService` responds immediately with `setDisallowCall(false)` and `setRejectCall(false)`, never drops incoming calls autonomously, inspects only caller metadata, and never claims access to cellular call audio.
- `LocalRiskInterpreter` and `FamilyVoiceVerifier.NON_PROOF_WARNING` explicitly state that model logits and spectral similarity scores are risk indicators, not proof of identity or legal proof of fraud.
