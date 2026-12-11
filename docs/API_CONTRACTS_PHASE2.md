# VoiceClone Shield — Phase 2 API Documentation

Base URL prefix: `/api/v1`

Authentication uses short-lived JWT Bearer tokens (`Authorization: Bearer <access>`) plus `HttpOnly` refresh cookies (`vcs_refresh_token` scoped to `/api/v1/auth/`). Optional deployment API key gating (`X-API-Key`) continues to be enforced by `HasValidAPIKey` when `API_AUTH_ENABLED=true`.

---

## 1. Authentication & Profile Endpoints

### `POST /api/v1/auth/register`
- **Authentication:** Public (`AllowAny`, subject to `HasValidAPIKey` & rate limit).
- **Request Body (JSON):**
  - `username` (string, 3–40 chars, `[A-Za-z0-9_.-]+`, unique case-insensitively)
  - `email` (email string, unique case-insensitively)
  - `password` (string, 8–128 chars, validated by Django `AUTH_PASSWORD_VALIDATORS`)
  - `first_name` (optional string, max 80)
  - `last_name` (optional string, max 80)
- **Response (`201 Created`):** `{ "access": "<jwt>", "user": { "id", "username", "email", "first_name", "last_name", "date_joined" } }` and sets `HttpOnly` cookie `vcs_refresh_token`.
- **Errors:** `400 Bad Request` on duplicate username/email or weak password; `429 Too Many Requests` on rate limit.

### `POST /api/v1/auth/login`
- **Authentication:** Public (`AllowAny`).
- **Request Body (JSON):** `{ "identifier": "<username or email>", "password": "<password>" }`.
- **Response (`200 OK`):** `{ "access": "<jwt>", "user": { ... } }` and sets `HttpOnly` cookie `vcs_refresh_token`.
- **Errors:** `400 Bad Request` on missing fields; `401 Unauthorized` on invalid credentials or inactive user.

### `POST /api/v1/auth/refresh`
- **Authentication:** Refresh cookie `vcs_refresh_token` (or JSON `{ "refresh": "<jwt>" }`).
- **Behavior:** Validates refresh token, rotates and blacklists the old refresh token, issues a fresh access token and rotated refresh cookie.
- **Response (`200 OK`):** `{ "access": "<jwt>", "user": { ... } }`.
- **Errors:** `401 Unauthorized` if missing, expired, tampered, or blacklisted.

### `POST /api/v1/auth/logout`
- **Authentication:** Public (`AllowAny`); reads refresh cookie or `{ "refresh" }`.
- **Behavior:** Blacklists refresh token (when present) and clears `vcs_refresh_token` cookie.
- **Response (`200 OK`):** `{ "detail": "Logged out successfully." }`.

### `GET /api/v1/auth/profile` & `PATCH /api/v1/auth/profile`
- **Authentication:** `IsAuthenticated` (JWT Bearer).
- **Response (`200 OK`):** `{ "id", "username", "email", "first_name", "last_name", "date_joined" }`.
- **Validation (`PATCH`):** Partial update of `email` (unique check), `first_name`, `last_name`. `id`, `username`, `date_joined` are read-only.
- **Errors:** `401 Unauthorized`, `400 Bad Request`.

---

## 2. User-Scoped Audio Analysis & Reports

### `POST /api/v1/audio/upload`
- **Authentication:** `IsAuthenticated` (JWT Bearer).
- **Request (`multipart/form-data`):** `file` (WAV/MP3/OGG), `retain_audio`, `retention_consent`.
- **Response (`200 OK`):** Container validation metadata without running inference.

### `POST /api/v1/audio/analyze`
- **Authentication:** `IsAuthenticated` (JWT Bearer).
- **Request (`multipart/form-data`):** `file`, optional `caller_context_json`, `language_hint`, `transcript_override`, `retain_audio`, `retention_consent`.
- **Ownership:** Persisted `AnalysisRecord.user` is strictly assigned to `request.user`.
- **Response (`200 OK`):** Full `AnalysisResponse` JSON.
- **Errors:** `400`, `401`, `413`, `422`, `429`.

### `GET /api/v1/analysis/history`
- **Authentication:** `IsAuthenticated` (JWT Bearer).
- **Query Params:** `limit` (1–100), `offset` (>=0), `assessment` (`likely_genuine` | `suspicious` | `inconclusive`), `search` (filename or ID), `sort` (`-created_at`, `created_at`, `-duration_sec`, `duration_sec`, `-processing_latency_ms`, `processing_latency_ms`, `filename`, `-filename`).
- **Permission:** Returns ONLY records where `user = request.user`.
- **Response (`200 OK`):** `{ "total", "limit", "offset", "items": [...], "stats": {...} }`.

### `GET /api/v1/analysis/{analysis_id}` & `DELETE /api/v1/analysis/{analysis_id}`
- **Authentication:** `IsAuthenticated` (JWT Bearer).
- **Permission:** Ownership-checked (`filter(id=analysis_id, user=request.user)`). Cross-user or nonexistent IDs return `404 Not Found` without leaking record existence.
- **Response (`200 OK`):** Full `AnalysisResponse` (`GET`) or `{ "deleted": true, "analysis_id": "..." }` (`DELETE`, purging any retained file).

### `GET /api/v1/reports/{analysis_id}?format=json|pdf`
- **Authentication:** `IsAuthenticated` (JWT Bearer).
- **Permission:** Ownership-checked (`filter(id=analysis_id, user=request.user)`).
- **Response (`200 OK`):** JSON report (`report_hash` SHA-256 tamper-evident check + `limitations_notice`) or `application/pdf` stream. Never includes family safe-word data.

---

## 3. Trusted Contacts

### `GET /api/v1/contacts` & `POST /api/v1/contacts`
- **Authentication:** `IsAuthenticated` (JWT Bearer).
- **Request Body (`POST`):** `{ "contact_name", "phone_number", "relationship", "is_primary" }`.
- **Validation:** Normalized phone (`^\+?[0-9]{7,15}$`), unique `(user, phone_number)`. Setting `is_primary=true` clears prior primary flags atomically for the user.
- **Responses:** `200 OK` (`{ "total", "items" }`) / `201 Created`, `400 Bad Request`, `401 Unauthorized`.

### `GET|PATCH|DELETE /api/v1/contacts/{contact_id}`
- **Authentication & Ownership:** `IsAuthenticated` + `user = request.user`. Returns `404` on unowned UUIDs.

---

## 4. Family Safe-Word Verification

### `GET|PUT|DELETE /api/v1/safety/safe-word`
- **Authentication:** `IsAuthenticated`.
- **Request Body (`PUT`):** `{ "verification_question" (>=5 chars), "safe_word_answer" (write-only, required on first create), "is_enabled" }`.
- **Security Guarantee:** `safe_word_answer` is hashed via `make_password(...)` (PBKDF2) and is **never** returned in `GET`, `PUT`, `DELETE`, logs, or reports.
- **Response (`200 OK`):** `{ "configured", "is_enabled", "verification_question", "has_answer", "updated_at" }`.

### `POST /api/v1/safety/safe-word/verify`
- **Authentication:** `IsAuthenticated`.
- **Request Body:** `{ "answer": "<candidate>" }`.
- **Response (`200 OK`):** `{ "verified": true | false }` (`404` if not configured or disabled).

---

## 5. Guardian Alert Settings (Configuration Only in Phase 2)

### `GET|PUT /api/v1/safety/guardian`
- **Authentication:** `IsAuthenticated`.
- **Request Body (`PUT`):** `{ "enabled", "guardian_contact" (<TrustedContact UUID owned by user>), "notification_method" ("push_notification"|"user_confirmed_sms"|"email_alert"), "alert_threshold" ("high_confidence_suspicious"|"any_suspicious"), "explicit_consent" }`.
- **Validation:** Enabling (`enabled=true`) requires both `explicit_consent=true` and an owned `guardian_contact`. Response always includes `phase_notice` disclosing configuration-only status in Phase 2.

---

## 6. Trusted Business Whitelist

### `GET /api/v1/whitelist` & `POST /api/v1/whitelist`
- **Authentication:** `IsAuthenticated`.
- **Query Params (`GET`):** `search`, `category` (`bank|telecom|government|healthcare|delivery|other`), `is_active` (`true|false`), `limit`, `offset`.
- **Request Body (`POST`):** `{ "business_name", "phone_number", "category", "notes", "is_active" }`.
- **Validation & Labeling:** Normalized phone, unique `(user, phone_number)`. Every entry returns `"trust_label": "Marked as trusted by you"` (never claims official verification).

### `GET|PATCH|DELETE /api/v1/whitelist/{entry_id}`
- **Authentication & Ownership:** `IsAuthenticated` + `user = request.user`. Returns `404` on unowned UUIDs.
