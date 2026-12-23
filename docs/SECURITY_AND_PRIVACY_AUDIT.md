# VoxAegis — Security & Privacy Audit Report

**Audit Scope:** Android APK Configuration, Permissions, Cryptographic Storage, Network Transport, Telecom Privacy, User Consent Gates, and Django API Authorization  
**Branch:** `feature/voxaegis-phase5`  
**Version Audited:** `com.voxaegis.app` (`versionCode = 1`, `versionName = "1.0.0"`)

---

## 1. Android Manifest & Permission Minimization

Inspected directly in `android/app/src/main/AndroidManifest.xml`:

| Permission / Attribute | Status | Justification & Audit Outcome |
|---|---|---|
| `RECORD_AUDIO` | Runtime contextual | Used only for explicit user-initiated voice enrollment / microphone analysis sessions; no hidden background recording |
| `POST_NOTIFICATIONS` | Runtime contextual | Alert channels for suspicious callers, family safety & analysis alerts; user-configurable |
| `READ_CONTACTS` | Runtime optional | Used solely for single-number incoming caller lookup inside `VoxAegisCallScreeningService` when granted |
| `INTERNET` | Normal permission | Strictly gated to explicit user sign-in / consent actions in `BackendSyncClient` |
| `VIBRATE` | Normal permission | Alert haptics for warnings |
| `android:allowBackup="false"` | Enabled | Prevents unencrypted ADB or cloud backup extraction of Room DB, DataStore prefs, and templates |
| `VoxAegisCallScreeningService` | `BIND_SCREENING_SERVICE` | Protected by system `android.permission.BIND_SCREENING_SERVICE`; inspects incoming number metadata only |

---

## 2. Cryptographic Storage & Key Management

- **Hardware Keystore Encryption (`KeystoreCryptoManager.kt`):**
  - Uses `AndroidKeyStore` AES-256-GCM (`AES/GCM/NoPadding`, `GCM_TAG_BITS = 128`, `setRandomizedEncryptionRequired(true)`) under alias `voxaegis_local_vault_aes_key_v1`.
  - Encrypts persisted backend JWT access tokens (`BACKEND_TOKEN_ENC`), rotated HttpOnly refresh cookies (`BACKEND_REFRESH_COOKIE_ENC`), optional `X-API-Key` (`BACKEND_API_KEY_ENC`), and enrolled family spectral templates (`FamilyVoiceVerifier`).
  - Note: Production `KeystoreCryptoManager` refuses plaintext fallback (throws `SecurityException` if `AndroidKeyStore` is unavailable). Unit tests override it purely in memory via subclassing in `VoxAegisMigrationAndOrchestratorTest.kt`.
- **Safe-Word Protection (`SensitiveValueHasher.kt`, `OfflineSafeWordProtocol.kt`):**
  - Safe words are never stored in plaintext or exposed in notification previews; stored using salted `PBKDF2WithHmacSHA256` (`100,000` iterations, 16-byte salt, 256-bit key) and verified via constant-time `MessageDigest.isEqual`.
  - Pre-paired offline verification uses HMAC-authenticated time-bounded challenges with single-use consumed-nonce tracking to reject expired or replayed tokens.

---

## 3. Transport Security & API Authentication Boundaries

- **Network Security Configuration (`network_security_config.xml`):**
  - Enforces `<base-config cleartextTrafficPermitted="false">` across all remote origins.
  - Allows cleartext HTTP strictly for local developer loopback hosts (`10.0.2.2`, `127.0.0.1`, `localhost`).
- **Dual-Layer Client Guard (`BackendSyncClient.validateEndpointUrl`):**
  - Rejects non-HTTPS remote URLs before OkHttp client initialization (verified by unit test `validateEndpointUrl("http://remote-server.com").isFailure`).
- **Consent & Zero-Silent-Upload Enforcement:**
  - `analyzeAudioWithExplicitConsent` throws `SecurityException` if `userConfirmedConsent == false` (verified in `VoxAegisMigrationAndOrchestratorTest`).
  - `FamilyVoiceVerifier.extractEncryptedTemplate` throws `SecurityException` if `consentGranted == false`.
  - `GuardianAlertCoordinator` blocks alerts with `SecurityException` unless `explicitConsentGranted == true` is stored in Room.
- **Django User Isolation & Token Rotation:**
  - Backend `/api/v1/auth/register`, `/login`, `/refresh`, `/logout`, `/contacts`, `/analysis/*`, `/reports/*`, and `/family/*` verified by `16/16` passing pytest tests including `test_unauthenticated_blocked_and_cross_user_isolation_enforced` and `test_family_pairing_expiry_revocation_and_cross_family_isolation`.

---

## 4. Platform Honesty & AI Non-Proof Controls

- `VoxAegisCallScreeningService` always responds with `setDisallowCall(false)` and `setRejectCall(false)` — never auto-terminating calls based on uncertain scores — and explicitly discloses that `CallScreeningService` receives **no cellular call audio**.
- Risk summaries and `FamilyVoiceVerifier.NON_PROOF_WARNING` explicitly state that model logits and spectral similarity scores are **not proof of identity or legal proof of fraud**.

---

## 5. Residual Risks & Audit Follow-ups

1. **Physical device Keystore verification pending:** Hardware StrongBox/TEE behavior on target consumer Android devices could not be tested without attached hardware.
2. **Release signing key custody:** Production release signing keystore (`signingConfigs.release`) must be provisioned outside source control via CI secrets / environment variables before Play Store or beta distribution.
3. **FCM / Production Push Credentials:** Server-side remote push notifications require a configured FCM project/credentials outside local development mode; offline fallback SMS flows use user-initiated intents rather than silent `SEND_SMS`.
