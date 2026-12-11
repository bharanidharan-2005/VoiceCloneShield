"""End-to-end Django REST Framework integration tests covering upload -> analysis -> history -> report -> delete."""

from __future__ import annotations

import json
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

import io
import numpy as np
import soundfile as sf
from django.core.files.uploadedfile import SimpleUploadedFile
from django.test import override_settings
from rest_framework.test import APITestCase

from app.core.config import get_settings
from app.core.security import get_rate_limiter
from app.services.asr_service import ASRAdapter, ASRResult, SUPPORTED_LANGUAGES, TranscriptSegment
from shield_api.singletons import set_asr_adapter_for_testing


class MockOfflineASR(ASRAdapter):
    """Deterministic ASR adapter for API integration tests without downloading Whisper weights."""

    def get_status(self) -> dict:
        return {
            "backend": "test_offline_asr",
            "loaded": True,
            "supported_languages": SUPPORTED_LANGUAGES,
        }

    def transcribe(self, waveform_16k: np.ndarray, language_hint=None) -> ASRResult:
        return ASRResult(
            backend="test_offline_asr",
            status="completed",
            transcript="Your bank account will be blocked. Share the OTP immediately and do not tell anyone.",
            language_code="en",
            language_name="Indian English / English",
            language_supported=True,
            confidence_level="high",
            mean_logprob=-0.22,
            segments=[
                TranscriptSegment(
                    0,
                    0.0,
                    4.0,
                    "Your bank account will be blocked. Share the OTP immediately and do not tell anyone.",
                    -0.22,
                    0.02,
                )
            ],
        )


def _make_wav_bytes(duration_sec: float = 4.5, sr: int = 16000) -> bytes:
    t = np.linspace(0, duration_sec, int(sr * duration_sec), endpoint=False, dtype=np.float32)
    wav = (0.25 * np.sin(2 * np.pi * 240 * t)).astype(np.float32)
    buf = io.BytesIO()
    sf.write(buf, wav, sr, format="WAV", subtype="PCM_16")
    return buf.getvalue()


class VoiceCloneShieldAPIIntegrationTests(APITestCase):
    def setUp(self) -> None:
        super().setUp()
        get_rate_limiter().reset()
        set_asr_adapter_for_testing(MockOfflineASR())

    def tearDown(self) -> None:
        set_asr_adapter_for_testing(None)
        super().tearDown()

    def test_full_upload_analyze_report_delete_workflow(self):
        # 1. Root, Health & Models endpoints (public telemetry + unauthenticated protection check)
        root = self.client.get("/")
        self.assertEqual(root.status_code, 200)
        self.assertIn("Django", root.json()["framework"])

        health = self.client.get("/api/v1/system/health")
        self.assertEqual(health.status_code, 200)
        health_data = health.json()
        self.assertTrue(health_data["aasist_checkpoint_loaded"])
        self.assertFalse(health_data["privacy_status"]["raw_audio_retained_by_default"])

        models_res = self.client.get("/api/v1/models")
        self.assertEqual(models_res.status_code, 200)
        self.assertTrue(models_res.json()["anti_spoofing_models"][0]["checkpoint_loaded"])

        # Protected analysis endpoints must reject unauthenticated requests
        self.assertEqual(self.client.get("/api/v1/analysis/history").status_code, 401)

        # Register authenticated user and attach JWT Bearer token
        reg_res = self.client.post(
            "/api/v1/auth/register",
            {
                "username": "analyst_one",
                "email": "analyst1@example.com",
                "password": "StrongPassword!2026",
            },
            format="json",
        )
        self.assertEqual(reg_res.status_code, 201)
        access_token = reg_res.json()["access"]
        self.client.credentials(HTTP_AUTHORIZATION=f"Bearer {access_token}")

        # 2. Upload validation rejects spoofed file
        bad_file = SimpleUploadedFile("evil.wav", b"<html>not-a-wav-file</html>", content_type="audio/wav")
        bad_upload = self.client.post("/api/v1/audio/upload", {"file": bad_file}, format="multipart")
        self.assertEqual(bad_upload.status_code, 400)
        self.assertEqual(bad_upload.json()["detail"]["error_code"], "unsupported_format")

        # 3. Upload validation succeeds for real WAV
        wav_bytes = _make_wav_bytes(4.5)
        good_file = SimpleUploadedFile("call_sample.wav", wav_bytes, content_type="audio/wav")
        good_upload = self.client.post("/api/v1/audio/upload", {"file": good_file}, format="multipart")
        self.assertEqual(good_upload.status_code, 200)
        self.assertEqual(good_upload.json()["detected_format"], "wav")
        self.assertFalse(good_upload.json()["retain_audio_consented"])

        # 4. Full analysis endpoint
        analyze_file = SimpleUploadedFile("scam_test.wav", wav_bytes, content_type="audio/wav")
        analyze_res = self.client.post(
            "/api/v1/audio/analyze",
            {
                "file": analyze_file,
                "caller_context_json": json.dumps(
                    {
                        "unknown_caller": True,
                        "claims_authority": True,
                        "asks_for_money_or_credentials": True,
                    }
                ),
                "retain_audio": "false",
                "retention_consent": "false",
            },
            format="multipart",
        )
        self.assertEqual(analyze_res.status_code, 200)
        body = analyze_res.json()
        analysis_id = body["analysis_id"]
        self.assertFalse(body["audio_retained"])
        self.assertTrue(body["deepfake_assessment"]["checkpoint_loaded"])
        self.assertEqual(body["scam_intent"]["verdict"], "scam_indicators_detected")
        self.assertEqual(body["risk_assessment"]["overall_assessment"], "suspicious")
        self.assertEqual(len(body["report_hash"]), 64)

        # Verify temporary upload directory is clean
        temp_dir = Path(get_settings().TEMP_UPLOAD_DIR)
        if temp_dir.exists():
            self.assertEqual(list(temp_dir.iterdir()), [])

        # 5. History & detail lookup
        hist = self.client.get("/api/v1/analysis/history")
        self.assertEqual(hist.status_code, 200)
        self.assertEqual(hist.json()["total"], 1)
        self.assertEqual(hist.json()["stats"]["suspicious_count"], 1)

        detail = self.client.get(f"/api/v1/analysis/{analysis_id}")
        self.assertEqual(detail.status_code, 200)
        self.assertEqual(detail.json()["analysis_id"], analysis_id)

        # 6. JSON & PDF reports
        rep_json = self.client.get(f"/api/v1/reports/{analysis_id}?format=json")
        self.assertEqual(rep_json.status_code, 200)
        self.assertEqual(rep_json.json()["report_hash"], body["report_hash"])

        rep_pdf = self.client.get(f"/api/v1/reports/{analysis_id}?format=pdf")
        self.assertEqual(rep_pdf.status_code, 200)
        self.assertEqual(rep_pdf["Content-Type"], "application/pdf")
        self.assertTrue(rep_pdf.content.startswith(b"%PDF-"))

        # 7. Delete endpoint removes record
        del_res = self.client.delete(f"/api/v1/analysis/{analysis_id}")
        self.assertEqual(del_res.status_code, 200)
        self.assertTrue(del_res.json()["deleted"])

        after_del = self.client.get(f"/api/v1/analysis/{analysis_id}")
        self.assertEqual(after_del.status_code, 404)

    def test_api_key_enforcement_when_enabled(self):
        self.client.credentials()
        settings = get_settings()
        orig_enabled = settings.API_AUTH_ENABLED
        orig_key = settings.API_KEY
        try:
            settings.API_AUTH_ENABLED = True
            settings.API_KEY = "super-secret-test-key"

            unauth = self.client.get("/api/v1/models")
            self.assertEqual(unauth.status_code, 403)

            auth = self.client.get("/api/v1/models", HTTP_X_API_KEY="super-secret-test-key")
            self.assertEqual(auth.status_code, 200)
        finally:
            settings.API_AUTH_ENABLED = orig_enabled
            settings.API_KEY = orig_key
