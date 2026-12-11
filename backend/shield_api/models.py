"""Django ORM models for VoiceClone Shield analysis metadata and user safety configuration."""

from __future__ import annotations

import uuid

from django.conf import settings
from django.db import models
from django.utils import timezone


class AnalysisRecord(models.Model):
    """
    Stores user-scoped analysis metadata, risk assessment, timestamps, model version,
    and tamper-evident report hash. Raw audio is NOT stored by default, and no
    biometric voiceprints or speaker identities are ever stored.
    """

    id = models.CharField(max_length=64, primary_key=True)
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="analysis_records",
        null=True,
        blank=True,
        db_index=True,
    )
    created_at = models.DateTimeField(default=timezone.now, db_index=True)
    filename = models.CharField(max_length=255)
    detected_format = models.CharField(max_length=16)
    file_size_bytes = models.IntegerField()
    duration_sec = models.FloatField()

    overall_assessment = models.CharField(max_length=32, db_index=True)
    deepfake_verdict = models.CharField(max_length=32)
    scam_verdict = models.CharField(max_length=32)
    aggregate_logit_margin = models.FloatField()
    language_code = models.CharField(max_length=16, null=True, blank=True)

    model_version = models.CharField(max_length=64)
    processing_latency_ms = models.FloatField()
    demo_mode = models.BooleanField(default=False)

    audio_retained = models.BooleanField(default=False)
    retention_consent_recorded = models.BooleanField(default=False)
    retained_audio_path = models.CharField(max_length=512, null=True, blank=True)

    report_hash = models.CharField(max_length=128)
    payload_json = models.TextField()

    class Meta:
        db_table = "analysis_records"
        ordering = ["-created_at"]
        indexes = [
            models.Index(fields=["user", "-created_at"], name="idx_analysis_user_created"),
            models.Index(fields=["user", "overall_assessment"], name="idx_analysis_user_verdict"),
        ]

    def __str__(self) -> str:
        owner = self.user.username if self.user_id else "legacy-unassigned"
        return f"{self.filename} [{self.overall_assessment}] ({owner})"


class TrustedContact(models.Model):
    """User-managed trusted family/personal contacts for callback verification."""

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="trusted_contacts",
        db_index=True,
    )
    contact_name = models.CharField(max_length=120)
    phone_number = models.CharField(max_length=32)
    relationship = models.CharField(max_length=64, default="Family")
    is_primary = models.BooleanField(default=False)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        db_table = "trusted_contacts"
        ordering = ["-is_primary", "contact_name"]
        constraints = [
            models.UniqueConstraint(
                fields=["user", "phone_number"],
                name="uniq_trusted_contact_user_phone",
            )
        ]
        indexes = [
            models.Index(fields=["user", "-is_primary"], name="idx_tc_user_primary"),
        ]

    def __str__(self) -> str:
        return f"{self.contact_name} ({self.phone_number})"


class FamilySafeWord(models.Model):
    """
    Private family verification question and salted-hash safe-word answer.
    Plaintext answer is NEVER returned by APIs or included in logs/reports.
    """

    user = models.OneToOneField(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="family_safe_word",
    )
    verification_question = models.CharField(max_length=200)
    answer_hash = models.CharField(max_length=256)
    is_enabled = models.BooleanField(default=True)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        db_table = "family_safe_words"

    def __str__(self) -> str:
        return f"SafeWord({self.user.username}, enabled={self.is_enabled})"


class GuardianAlertSetting(models.Model):
    """
    Configuration-only Guardian Alert settings for senior-citizen/family protection.
    No live-call detection or automated SMS sending occurs in Phase 2 web app.
    """

    METHOD_CHOICES = [
        ("push_notification", "Push Notification (Future Companion App)"),
        ("user_confirmed_sms", "User-Confirmed SMS Intent"),
        ("email_alert", "Email Alert (When Configured)"),
    ]
    THRESHOLD_CHOICES = [
        ("high_confidence_suspicious", "High-Confidence Suspicious Only"),
        ("any_suspicious", "Any Suspicious Assessment"),
    ]

    user = models.OneToOneField(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="guardian_alert_setting",
    )
    enabled = models.BooleanField(default=False)
    guardian_contact = models.ForeignKey(
        TrustedContact,
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="guardian_assignments",
    )
    notification_method = models.CharField(
        max_length=32,
        choices=METHOD_CHOICES,
        default="push_notification",
    )
    alert_threshold = models.CharField(
        max_length=32,
        choices=THRESHOLD_CHOICES,
        default="high_confidence_suspicious",
    )
    explicit_consent = models.BooleanField(default=False)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        db_table = "guardian_alert_settings"

    def __str__(self) -> str:
        return f"GuardianAlert({self.user.username}, enabled={self.enabled})"


class TrustedBusinessNumber(models.Model):
    """
    User-trusted business / customer-service phone numbers.
    Marked as user-trusted only (NOT independently verified business identity).
    """

    CATEGORY_CHOICES = [
        ("bank", "Banking & Finance"),
        ("telecom", "Telecom & Mobile"),
        ("government", "Government / Utility"),
        ("healthcare", "Healthcare"),
        ("delivery", "Delivery & E-Commerce"),
        ("other", "Other"),
    ]

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="trusted_business_numbers",
        db_index=True,
    )
    business_name = models.CharField(max_length=160)
    phone_number = models.CharField(max_length=32)
    category = models.CharField(max_length=32, choices=CATEGORY_CHOICES, default="other")
    notes = models.TextField(blank=True, default="")
    is_active = models.BooleanField(default=True)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        db_table = "trusted_business_numbers"
        ordering = ["-is_active", "business_name"]
        constraints = [
            models.UniqueConstraint(
                fields=["user", "phone_number"],
                name="uniq_business_whitelist_user_phone",
            )
        ]
        indexes = [
            models.Index(fields=["user", "is_active"], name="idx_biz_user_active"),
        ]

    def __str__(self) -> str:
        return f"{self.business_name} ({self.phone_number})"
