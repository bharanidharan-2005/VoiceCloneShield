"""Phase 4 backend security tests: family groups, CSPRNG invitations, expiry, revocation, authorization, push, and guardian alerts."""

from __future__ import annotations

import os
import sys
from datetime import timedelta
from pathlib import Path

BACKEND_DIR = Path(__file__).resolve().parents[2]
PROJECT_ROOT = BACKEND_DIR.parent
for p in (str(PROJECT_ROOT), str(BACKEND_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

os.environ["DJANGO_SETTINGS_MODULE"] = "voiceclone_backend.settings"

import django

django.setup()

from django.utils import timezone
from rest_framework.test import APITestCase

from app.core.security import get_rate_limiter
from shield_api.models import FamilyInvitation, TrustedContact


class Phase4FamilyPairingAndGuardianTests(APITestCase):
    def setUp(self) -> None:
        super().setUp()
        get_rate_limiter().reset()

    def _register_and_auth(self, username: str, email: str):
        res = self.client.post(
            "/api/v1/auth/register",
            {"username": username, "email": email, "password": "ShieldPass!2026"},
            format="json",
        )
        self.assertEqual(res.status_code, 201, res.content)
        token = res.json()["access"]
        self.client.credentials(HTTP_AUTHORIZATION=f"Bearer {token}")
        return res.json()["user"]

    def test_family_pairing_expiry_revocation_and_cross_family_isolation(self):
        # User A creates group and invites User B
        self._register_and_auth("alice", "alice@example.com")
        grp_res = self.client.post(
            "/api/v1/family/groups",
            {"name": "Nair Family", "device_id": "dev-a1", "device_name": "Pixel 8"},
            format="json",
        )
        self.assertEqual(grp_res.status_code, 201, grp_res.content)
        group_id = grp_res.json()["id"]

        inv_res = self.client.post(
            "/api/v1/family/invitations",
            {"group": group_id, "invitee_label": "Rohan", "intended_role": "guardian", "expires_in_minutes": 15},
            format="json",
        )
        self.assertEqual(inv_res.status_code, 201, inv_res.content)
        token_b = inv_res.json()["pairing_token"]
        self.assertTrue(len(token_b) >= 20)

        # User C tries with an expired invitation -> rejected 410 GONE
        inv_exp = self.client.post(
            "/api/v1/family/invitations",
            {"group": group_id, "invitee_label": "ExpiredGuest", "expires_in_minutes": 1},
            format="json",
        )
        exp_obj = FamilyInvitation.objects.get(id=inv_exp.json()["id"])
        exp_obj.expires_at = timezone.now() - timedelta(minutes=5)
        exp_obj.save()
        exp_token = inv_exp.json()["pairing_token"]

        # Switch to User B and accept invitation
        self._register_and_auth("rohan", "rohan@example.com")
        exp_resp = self.client.post(
            "/api/v1/family/invitations/respond",
            {"pairing_token": exp_token, "action": "accept", "device_id": "dev-b1", "device_name": "Galaxy A54"},
            format="json",
        )
        self.assertEqual(exp_resp.status_code, 410)

        acc_resp = self.client.post(
            "/api/v1/family/invitations/respond",
            {"pairing_token": token_b, "action": "accept", "device_id": "dev-b1", "device_name": "Galaxy A54"},
            format="json",
        )
        self.assertEqual(acc_resp.status_code, 200, acc_resp.content)
        device_b_record_id = acc_resp.json()["device"]["id"]

        # Switch to Outsider User C -> must NOT see Nair Family or revoke User B's device (403/empty)
        self._register_and_auth("outsider", "outsider@example.com")
        self.assertEqual(self.client.get("/api/v1/family/devices").json()["total"], 0)
        forbid = self.client.post(f"/api/v1/family/devices/{device_b_record_id}/revoke")
        self.assertEqual(forbid.status_code, 403)

        # User A revokes User B's device cleanly
        login_a = self.client.post(
            "/api/v1/auth/login",
            {"identifier": "alice", "password": "ShieldPass!2026"},
            format="json",
        )
        self.client.credentials(HTTP_AUTHORIZATION=f"Bearer {login_a.json()['access']}")
        rev = self.client.post(f"/api/v1/family/devices/{device_b_record_id}/revoke")
        self.assertEqual(rev.status_code, 200)
        self.assertFalse(rev.json()["is_active"])

    def test_guardian_alert_requires_consent_supports_retry_and_push_sub(self):
        user_info = self._register_and_auth("senior1", "senior1@example.com")

        # Cannot dispatch alert without explicit guardian consent -> 403
        blocked = self.client.post(
            "/api/v1/family/alerts",
            {"category": "high_risk_scam_language", "summary_metadata_only": "Test warning"},
            format="json",
        )
        self.assertEqual(blocked.status_code, 403)

        # Create contact & enable guardian with explicit consent
        c_res = self.client.post(
            "/api/v1/contacts",
            {"contact_name": "Meera", "phone_number": "+919876543210", "relationship": "Daughter", "is_primary": True},
            format="json",
        )
        contact_id = c_res.json()["id"]
        g_res = self.client.put(
            "/api/v1/safety/guardian",
            {
                "enabled": True,
                "guardian_contact": contact_id,
                "notification_method": "push_notification",
                "explicit_consent": True,
            },
            format="json",
        )
        self.assertEqual(g_res.status_code, 200, g_res.content)

        # Alert without registered push subscription records 'failed' delivery cleanly
        alert_fail = self.client.post(
            "/api/v1/family/alerts",
            {"category": "suspicious_voice_analysis", "summary_metadata_only": "Spoof-suspicious clip scanned"},
            format="json",
        )
        self.assertEqual(alert_fail.status_code, 201)
        alert_id = alert_fail.json()["id"]
        self.assertEqual(alert_fail.json()["delivery_status"], "failed")

        # Register push token, then retry -> status transitions to 'sent'
        push_res = self.client.post(
            "/api/v1/family/push/register",
            {"device_id": "dev-s1", "fcm_token": "fcm_test_token_12345678", "is_subscribed": True},
            format="json",
        )
        self.assertEqual(push_res.status_code, 200)
        retry_res = self.client.post(f"/api/v1/family/alerts/{alert_id}/retry")
        self.assertEqual(retry_res.status_code, 200)
        self.assertEqual(retry_res.json()["delivery_status"], "sent")
        self.assertEqual(retry_res.json()["retry_count"], 1)
