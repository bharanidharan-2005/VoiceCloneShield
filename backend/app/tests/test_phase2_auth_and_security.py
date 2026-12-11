"""Comprehensive Phase 2 security, JWT auth, user-isolation, and family-safety tests."""

from __future__ import annotations

import io
import os
import sys
from pathlib import Path

BACKEND_DIR = Path(__file__).resolve().parents[2]
PROJECT_ROOT = BACKEND_DIR.parent
for p in (str(PROJECT_ROOT), str(BACKEND_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

os.environ["DJANGO_SETTINGS_MODULE"] = "voiceclone_backend.settings"

import django

django.setup()

import numpy as np
import soundfile as sf
from django.core.files.uploadedfile import SimpleUploadedFile
from rest_framework.test import APITestCase

from app.core.security import get_rate_limiter
from app.services.asr_service import ASRAdapter, ASRResult, SUPPORTED_LANGUAGES, TranscriptSegment
from shield_api.models import AnalysisRecord, FamilySafeWord
from shield_api.singletons import set_asr_adapter_for_testing


class DeterministicASR(ASRAdapter):
    def get_status(self) -> dict:
        return {"backend": "test_asr", "loaded": True, "supported_languages": SUPPORTED_LANGUAGES}

    def transcribe(self, waveform_16k: np.ndarray, language_hint=None) -> ASRResult:
        return ASRResult(
            backend="test_asr",
            status="completed",
            transcript="Hello mom, I am calling from an unknown number, please send money urgently.",
            language_code="en",
            language_name="Indian English / English",
            language_supported=True,
            confidence_level="high",
            mean_logprob=-0.18,
            segments=[
                TranscriptSegment(
                    0,
                    0.0,
                    3.0,
                    "Hello mom, I am calling from an unknown number, please send money urgently.",
                    -0.18,
                    0.01,
                )
            ],
        )


def _wav_bytes(duration_sec: float = 4.2, sr: int = 16000) -> bytes:
    t = np.linspace(0, duration_sec, int(sr * duration_sec), endpoint=False, dtype=np.float32)
    wav = (0.25 * np.sin(2 * np.pi * 220 * t)).astype(np.float32)
    buf = io.BytesIO()
    sf.write(buf, wav, sr, format="WAV", subtype="PCM_16")
    return buf.getvalue()


class Phase2AuthAndUserIsolationTests(APITestCase):
    def setUp(self) -> None:
        super().setUp()
        get_rate_limiter().reset()
        set_asr_adapter_for_testing(DeterministicASR())

    def tearDown(self) -> None:
        set_asr_adapter_for_testing(None)
        super().tearDown()

    def _register_user(self, username: str, email: str, password: str = "ShieldPass!2026"):
        res = self.client.post(
            "/api/v1/auth/register",
            {
                "username": username,
                "email": email,
                "password": password,
                "first_name": username.capitalize(),
            },
            format="json",
        )
        self.assertEqual(res.status_code, 201, res.content)
        return res

    def test_registration_login_refresh_rotation_and_logout(self):
        reg = self._register_user("alice_sec", "Alice@Example.com")
        self.assertIn("access", reg.json())
        self.assertEqual(reg.json()["user"]["email"], "alice@example.com")
        self.assertIn("vcs_refresh_token", reg.cookies)

        # Duplicate username / email validation
        dup_u = self.client.post(
            "/api/v1/auth/register",
            {"username": "ALICE_SEC", "email": "other@example.com", "password": "ShieldPass!2026"},
            format="json",
        )
        self.assertEqual(dup_u.status_code, 400)

        dup_e = self.client.post(
            "/api/v1/auth/register",
            {"username": "new_user", "email": "alice@example.com", "password": "ShieldPass!2026"},
            format="json",
        )
        self.assertEqual(dup_e.status_code, 400)

        # Weak password validation
        weak = self.client.post(
            "/api/v1/auth/register",
            {"username": "weakuser", "email": "weak@example.com", "password": "password"},
            format="json",
        )
        self.assertEqual(weak.status_code, 400)

        # Invalid login
        bad_login = self.client.post(
            "/api/v1/auth/login",
            {"identifier": "alice_sec", "password": "WrongPassword!99"},
            format="json",
        )
        self.assertEqual(bad_login.status_code, 401)

        # Login with email
        login_res = self.client.post(
            "/api/v1/auth/login",
            {"identifier": "alice@example.com", "password": "ShieldPass!2026"},
            format="json",
        )
        self.assertEqual(login_res.status_code, 200)
        old_refresh = login_res.cookies["vcs_refresh_token"].value
        access_1 = login_res.json()["access"]

        # Profile GET & PATCH
        self.client.credentials(HTTP_AUTHORIZATION=f"Bearer {access_1}")
        prof = self.client.get("/api/v1/auth/profile")
        self.assertEqual(prof.status_code, 200)
        self.assertEqual(prof.json()["username"], "alice_sec")

        patch_prof = self.client.patch(
            "/api/v1/auth/profile", {"last_name": "Forensics"}, format="json"
        )
        self.assertEqual(patch_prof.status_code, 200)
        self.assertEqual(patch_prof.json()["last_name"], "Forensics")

        # Refresh token rotation via HttpOnly cookie
        self.client.credentials()
        self.client.cookies["vcs_refresh_token"] = old_refresh
        ref_res = self.client.post("/api/v1/auth/refresh", {}, format="json")
        self.assertEqual(ref_res.status_code, 200)
        new_refresh = ref_res.cookies["vcs_refresh_token"].value
        self.assertNotEqual(old_refresh, new_refresh)

        # Blacklisted old refresh token must be rejected
        self.client.cookies["vcs_refresh_token"] = old_refresh
        reuse_res = self.client.post("/api/v1/auth/refresh", {}, format="json")
        self.assertEqual(reuse_res.status_code, 401)

        # Logout blacklists active refresh token and rejects subsequent refresh
        self.client.cookies["vcs_refresh_token"] = new_refresh
        out_res = self.client.post("/api/v1/auth/logout", {}, format="json")
        self.assertEqual(out_res.status_code, 200)

        self.client.cookies["vcs_refresh_token"] = new_refresh
        after_out = self.client.post("/api/v1/auth/refresh", {}, format="json")
        self.assertEqual(after_out.status_code, 401)

        # Invalid/tampered access token rejected on protected endpoint
        self.client.credentials(HTTP_AUTHORIZATION="Bearer invalid.jwt.token")
        self.assertEqual(self.client.get("/api/v1/auth/profile").status_code, 401)

    def test_unauthenticated_blocked_and_cross_user_isolation_enforced(self):
        # Unauthenticated requests to protected routes
        for method, path in [
            ("get", "/api/v1/auth/profile"),
            ("get", "/api/v1/analysis/history"),
            ("get", "/api/v1/contacts"),
            ("get", "/api/v1/safety/safe-word"),
            ("get", "/api/v1/safety/guardian"),
            ("get", "/api/v1/whitelist"),
        ]:
            resp = getattr(self.client, method)(path)
            self.assertEqual(resp.status_code, 401, f"Expected 401 for {path}, got {resp.status_code}")

        # Register User A & User B
        reg_a = self._register_user("user_a", "usera@example.com")
        token_a = reg_a.json()["access"]
        reg_b = self._register_user("user_b", "userb@example.com")
        token_b = reg_b.json()["access"]

        # User A creates an analysis
        self.client.credentials(HTTP_AUTHORIZATION=f"Bearer {token_a}")
        wav = _wav_bytes(4.2)
        up = SimpleUploadedFile("user_a_sample.wav", wav, content_type="audio/wav")
        a_res = self.client.post("/api/v1/audio/analyze", {"file": up}, format="multipart")
        self.assertEqual(a_res.status_code, 200)
        analysis_id_a = a_res.json()["analysis_id"]
        self.assertEqual(AnalysisRecord.objects.get(id=analysis_id_a).user.username, "user_a")

        # User A can view their own history, detail, JSON & PDF report
        self.assertEqual(self.client.get("/api/v1/analysis/history").json()["total"], 1)
        self.assertEqual(
            self.client.get("/api/v1/analysis/history?search=user_a_sample").json()["total"], 1
        )
        self.assertEqual(self.client.get(f"/api/v1/analysis/{analysis_id_a}").status_code, 200)
        self.assertEqual(
            self.client.get(f"/api/v1/reports/{analysis_id_a}?format=json").status_code, 200
        )
        self.assertEqual(
            self.client.get(f"/api/v1/reports/{analysis_id_a}?format=pdf").status_code, 200
        )

        # User B sees empty history and CANNOT access/delete User A's analysis or reports
        self.client.credentials(HTTP_AUTHORIZATION=f"Bearer {token_b}")
        hist_b = self.client.get("/api/v1/analysis/history")
        self.assertEqual(hist_b.status_code, 200)
        self.assertEqual(hist_b.json()["total"], 0)
        self.assertEqual(self.client.get(f"/api/v1/analysis/{analysis_id_a}").status_code, 404)
        self.assertEqual(self.client.get(f"/api/v1/reports/{analysis_id_a}?format=json").status_code, 404)
        self.assertEqual(self.client.get(f"/api/v1/reports/{analysis_id_a}?format=pdf").status_code, 404)
        self.assertEqual(self.client.delete(f"/api/v1/analysis/{analysis_id_a}").status_code, 404)

        # Verify User A's record still exists
        self.assertTrue(AnalysisRecord.objects.filter(id=analysis_id_a).exists())

    def test_trusted_contacts_safe_word_guardian_and_whitelist_security(self):
        reg_a = self._register_user("family_a", "familya@example.com")
        token_a = reg_a.json()["access"]
        reg_b = self._register_user("family_b", "familyb@example.com")
        token_b = reg_b.json()["access"]

        self.client.credentials(HTTP_AUTHORIZATION=f"Bearer {token_a}")

        # 1. Trusted Contacts CRUD + validation + primary toggle
        bad_phone = self.client.post(
            "/api/v1/contacts",
            {"contact_name": "Invalid", "phone_number": "abc-123"},
            format="json",
        )
        self.assertEqual(bad_phone.status_code, 400)

        c1 = self.client.post(
            "/api/v1/contacts",
            {
                "contact_name": "Priya Nair",
                "phone_number": "+91 98765-43210",
                "relationship": "Sister",
                "is_primary": True,
            },
            format="json",
        )
        self.assertEqual(c1.status_code, 201)
        c1_id = c1.json()["id"]
        self.assertEqual(c1.json()["phone_number"], "+919876543210")

        # Duplicate normalized phone rejected for same user
        dup_c = self.client.post(
            "/api/v1/contacts",
            {"contact_name": "Priya Duplicate", "phone_number": "+919876543210"},
            format="json",
        )
        self.assertEqual(dup_c.status_code, 400)

        c2 = self.client.post(
            "/api/v1/contacts",
            {
                "contact_name": "Arjun Rao",
                "phone_number": "+919800011122",
                "relationship": "Father",
                "is_primary": True,
            },
            format="json",
        )
        self.assertEqual(c2.status_code, 201)
        c2_id = c2.json()["id"]
        # Verify c1 lost primary status when c2 became primary
        self.assertFalse(self.client.get(f"/api/v1/contacts/{c1_id}").json()["is_primary"])

        # 2. Family Safe-Word configuration & non-exposure
        secret_phrase = "blue-mango-sunrise-42"
        sw_put = self.client.put(
            "/api/v1/safety/safe-word",
            {
                "verification_question": "What was our first family pet name?",
                "safe_word_answer": secret_phrase,
                "is_enabled": True,
            },
            format="json",
        )
        self.assertEqual(sw_put.status_code, 200)
        self.assertTrue(sw_put.json()["configured"])
        self.assertTrue(sw_put.json()["has_answer"])
        self.assertNotIn(secret_phrase, sw_put.content.decode("utf-8"))
        self.assertNotIn("answer_hash", sw_put.json())

        sw_get = self.client.get("/api/v1/safety/safe-word")
        self.assertEqual(sw_get.status_code, 200)
        self.assertNotIn(secret_phrase, sw_get.content.decode("utf-8"))
        self.assertNotIn("answer_hash", sw_get.json())

        # Stored DB value must be hashed, not plaintext
        stored_sw = FamilySafeWord.objects.get(user__username="family_a")
        self.assertNotEqual(stored_sw.answer_hash, secret_phrase)
        self.assertTrue(stored_sw.answer_hash.startswith("pbkdf2_"))

        # Verify endpoint checks hash without returning secret
        ver_ok = self.client.post(
            "/api/v1/safety/safe-word/verify",
            {"answer": "  BLUE-MANGO-SUNRISE-42 "},
            format="json",
        )
        self.assertEqual(ver_ok.status_code, 200)
        self.assertTrue(ver_ok.json()["verified"])

        ver_bad = self.client.post(
            "/api/v1/safety/safe-word/verify", {"answer": "wrong-word"}, format="json"
        )
        self.assertEqual(ver_bad.status_code, 200)
        self.assertFalse(ver_bad.json()["verified"])

        # 3. Guardian Alert Settings validation
        # Enabling without explicit_consent or contact must fail
        g_fail = self.client.put(
            "/api/v1/safety/guardian",
            {"enabled": True, "explicit_consent": False, "guardian_contact": c2_id},
            format="json",
        )
        self.assertEqual(g_fail.status_code, 400)

        g_ok = self.client.put(
            "/api/v1/safety/guardian",
            {
                "enabled": True,
                "explicit_consent": True,
                "guardian_contact": c2_id,
                "notification_method": "user_confirmed_sms",
                "alert_threshold": "high_confidence_suspicious",
            },
            format="json",
        )
        self.assertEqual(g_ok.status_code, 200)
        self.assertTrue(g_ok.json()["enabled"])
        self.assertIn("No automatic live-call alerts", g_ok.json()["phase_notice"])

        # 4. Trusted Business Whitelist CRUD, toggle, search, & user-trust label
        wl1 = self.client.post(
            "/api/v1/whitelist",
            {
                "business_name": "SBI Official Support",
                "phone_number": "18001234",
                "category": "bank",
                "notes": "Main helpline from official bank card",
            },
            format="json",
        )
        self.assertEqual(wl1.status_code, 201)
        wl1_id = wl1.json()["id"]
        self.assertEqual(wl1.json()["trust_label"], "Marked as trusted by you")

        # Duplicate whitelist phone rejected
        self.assertEqual(
            self.client.post(
                "/api/v1/whitelist",
                {"business_name": "SBI Copy", "phone_number": "18001234", "category": "bank"},
                format="json",
            ).status_code,
            400,
        )

        # Search and toggle active
        search_wl = self.client.get("/api/v1/whitelist?search=SBI&category=bank")
        self.assertEqual(search_wl.status_code, 200)
        self.assertEqual(search_wl.json()["total"], 1)

        toggled = self.client.patch(f"/api/v1/whitelist/{wl1_id}", {"is_active": False}, format="json")
        self.assertEqual(toggled.status_code, 200)
        self.assertFalse(toggled.json()["is_active"])

        # Cross-user IDOR protections on Contacts, Guardian Contact assignment, and Whitelist
        self.client.credentials(HTTP_AUTHORIZATION=f"Bearer {token_b}")
        self.assertEqual(self.client.get(f"/api/v1/contacts/{c1_id}").status_code, 404)
        self.assertEqual(self.client.delete(f"/api/v1/contacts/{c1_id}").status_code, 404)
        self.assertEqual(self.client.get(f"/api/v1/whitelist/{wl1_id}").status_code, 404)
        self.assertEqual(self.client.delete(f"/api/v1/whitelist/{wl1_id}").status_code, 404)

        cross_guardian = self.client.put(
            "/api/v1/safety/guardian",
            {"enabled": True, "explicit_consent": True, "guardian_contact": c1_id},
            format="json",
        )
        self.assertEqual(cross_guardian.status_code, 400)

        # User A deletes own safe-word, whitelist entry, and contact
        self.client.credentials(HTTP_AUTHORIZATION=f"Bearer {token_a}")
        self.assertEqual(self.client.delete("/api/v1/safety/safe-word").status_code, 200)
        self.assertFalse(self.client.get("/api/v1/safety/safe-word").json()["configured"])
        self.assertEqual(self.client.delete(f"/api/v1/whitelist/{wl1_id}").status_code, 200)
        self.assertEqual(self.client.delete(f"/api/v1/contacts/{c1_id}").status_code, 200)
