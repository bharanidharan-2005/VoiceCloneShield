# VoxAegis — Physical Device & Emulator Validation Report

**Branch:** `feature/voxaegis-phase5`  
**Host OS:** Windows  
**Android SDK Location:** `C:\Users\M.BHARANIDHARAN\AppData\Local\Android\Sdk`

---

## 1. Environment Check Results

| Check | Outcome | Observed Output |
|---|---|---|
| `adb devices -l` | **0 devices attached** | Empty device list — no physical Android handset via USB debugging and no running emulator |
| Local SDK directories (`$ANDROID_HOME`) | **No system images installed** | Present: `build-tools`, `emulator`, `licenses`, `platform-tools`, `platforms`; missing: `system-images/` and AVD images |
| `assembleDebugAndroidTest` | **PASS** | Built `app-debug-androidTest.apk` (`960,226` bytes) containing `AasistOnnxInstrumentationTest` |
| `connectedDebugAndroidTest` | **BLOCKED** | Cannot execute without an attached device or AVD runtime |

**Factual statement:** Runtime physical-device and emulator tests were **NOT** executed on this machine. No runtime behavior (Keystore hardware initialization, MediaCodec AAC/MP3 hardware decoding, incoming call ring interception via `VoxAegisCallScreeningService`, or ARM64 inference timing) is claimed as passed.

---

## 2. Workstation Static & Robolectric Pre-Validation (Executed)

Prior to physical hardware testing, the compiled instrumentation APK and JVM/Robolectric test suite verified all code paths that do not require an ARM64 kernel or Binder hardware service:

- **Compiled instrumentation suite:** `AasistOnnxInstrumentationTest.kt` compiles cleanly into `app-debug-androidTest.apk` (`960,226` bytes) and asserts bundled `aasist.onnx` initialization, asset size `> 1,000,000` bytes, finite logits output on `64,600` samples, and elapsed wall-clock latency.
- **23 JVM / Robolectric unit & integration tests passed (`testDebugUnitTest`):**
  - `DomainUseCasesTest` (3 tests)
  - `Phase2AudioPipelineTest` (4 tests — container magic-byte inspection, WAV PCM decode, preprocessing windowing/padding, SNR/clipping/silence quality gates)
  - `Phase3CallScreeningAndKeywordTest` (5 tests — caller classification, unknown/trusted/flagged handling, Tamil/English/Tanglish phrases, isolated keyword guard)
  - `Phase4FamilyAndMultilingualTest` (5 tests — Hindi/Hinglish/Telugu/Tenglish/Malayalam/Manglish/Tamil phrase detection, offline safe-word HMAC expiry & replay protection, consent-gated spectral template extraction, consent-gated guardian alert retry/SMS fallback)
  - `VoxAegisComponentsUiTest` (2 tests — Compose component semantics & rendering)
  - `VoxAegisDatabaseTest` (1 test — Room DAO CRUD)
  - `VoxAegisMigrationAndOrchestratorTest` (3 tests — Room `MIGRATION_1_2`->`3_4`, cloud consent enforcement, and `MockWebServer` `/auth/register` -> `/auth/refresh` cookie rotation -> `/contacts` sync -> `/auth/logout` flow)

---

## 3. Physical Hardware Validation Protocol (Pending Execution on Device)

Once a physical ARM64 Android phone (Android 8.0+ / API 26+, recommended Android 12–15) is connected via USB debugging, execute the following checklist and record actual device metrics:

1. **Attach device and run tests:**
   ```powershell
   adb devices -l
   $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
   .\gradlew.bat connectedDebugAndroidTest --no-daemon --no-configuration-cache
   ```
2. **Verify App Launch, Navigation & Keystore Hardware Init:**
   - Launch `com.voxaegis.app`, complete Onboarding, inspect Settings -> Local Storage & Security (`KeystoreReady = true`), confirm hardware-backed `AndroidKeyStore` AES-256-GCM key generation succeeds without `SecurityException`.
3. **Runtime Permissions & Denial Resilience:**
   - Deny `RECORD_AUDIO`, `POST_NOTIFICATIONS`, and `READ_CONTACTS` individually; verify the app renders clear rationale states without crashing and keeps Audio Scanner functional for local SAF files.
4. **CallScreeningService Role Assignment:**
   - Grant the Android Call Screening Role (`RoleManager.ROLE_CALL_SCREENING`) to VoxAegis in system settings.
   - Place test incoming calls from (a) a saved Trusted Contact, (b) an unknown unsaved number, and (c) a manually flagged number.
   - Verify `VoxAegisCallScreeningService` responds immediately without dropping legitimate calls, persists `CallScreeningEventEntity` in Room, and survives process death/reboot.
   - Confirm UI explicitly states caller screening inspects caller metadata only and cannot access cellular call audio.
5. **SAF Audio Decoding & On-Device AASIST Execution:**
   - Import real WAV, MP3, M4A, and OGG voice recordings via `OpenDocument`, inspect decoded PCM sample rate/channels/duration, run on-device ONNX inference, and record ARM64 latency & thermal behavior in `AI_MODEL_PERFORMANCE_REPORT.md`.
6. **Optional Explicit-Consent Backend Sync:**
   - On emulator: test against `http://10.0.2.2:8080`.
   - On physical phone: connect to an **HTTPS** Django staging endpoint (cleartext remote HTTP is intentionally blocked by `network_security_config.xml`), register/sign in, sync trusted contacts, upload an explicitly consented audio file, verify report sync and sign-out token blacklisting.
