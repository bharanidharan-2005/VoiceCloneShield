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


class FamilyGroup(models.Model):
    """Family protection group linking authorized family members and paired devices."""

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    owner = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="owned_family_groups",
        db_index=True,
    )
    name = models.CharField(max_length=120)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        db_table = "family_groups"
        ordering = ["-created_at"]

    def __str__(self) -> str:
        return f"{self.name} (owner={self.owner.username})"


class FamilyMember(models.Model):
    """Membership linking an authenticated user account to a FamilyGroup."""

    ROLE_CHOICES = [
        ("owner", "Owner"),
        ("guardian", "Guardian"),
        ("member", "Member"),
    ]

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    group = models.ForeignKey(
        FamilyGroup,
        on_delete=models.CASCADE,
        related_name="members",
        db_index=True,
    )
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="family_memberships",
        db_index=True,
    )
    role = models.CharField(max_length=24, choices=ROLE_CHOICES, default="member")
    display_name = models.CharField(max_length=120, blank=True, default="")
    joined_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        db_table = "family_members"
        constraints = [
            models.UniqueConstraint(
                fields=["group", "user"],
                name="uniq_family_member_group_user",
            )
        ]


class FamilyInvitation(models.Model):
    """
    Short-lived cryptographic pairing invitation.
    Only SHA-256 of the pairing token is stored; plaintext token is returned once at issuance.
    """

    STATUS_CHOICES = [
        ("pending", "Pending"),
        ("accepted", "Accepted"),
        ("rejected", "Rejected"),
        ("revoked", "Revoked"),
        ("expired", "Expired"),
    ]

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    group = models.ForeignKey(
        FamilyGroup,
        on_delete=models.CASCADE,
        related_name="invitations",
        db_index=True,
    )
    created_by = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="issued_family_invitations",
    )
    invitee_label = models.CharField(max_length=120)
    intended_role = models.CharField(max_length=24, default="member")
    token_hash = models.CharField(max_length=128, unique=True, db_index=True)
    status = models.CharField(max_length=24, choices=STATUS_CHOICES, default="pending")
    expires_at = models.DateTimeField(db_index=True)
    responded_by = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="responded_family_invitations",
    )
    created_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        db_table = "family_invitations"
        ordering = ["-created_at"]


class PairedDevice(models.Model):
    """Paired companion Android device registered inside an authorized FamilyGroup."""

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    group = models.ForeignKey(
        FamilyGroup,
        on_delete=models.CASCADE,
        related_name="paired_devices",
        db_index=True,
    )
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="paired_devices",
        db_index=True,
    )
    device_id = models.CharField(max_length=128)
    device_name = models.CharField(max_length=160)
    platform = models.CharField(max_length=32, default="android")
    public_fingerprint = models.CharField(max_length=128, blank=True, default="")
    is_active = models.BooleanField(default=True, db_index=True)
    paired_at = models.DateTimeField(auto_now_add=True)
    revoked_at = models.DateTimeField(null=True, blank=True)
    revoked_by = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="revoked_family_devices",
    )

    class Meta:
        db_table = "paired_devices"
        ordering = ["-is_active", "-paired_at"]
        constraints = [
            models.UniqueConstraint(
                fields=["group", "user", "device_id"],
                name="uniq_paired_device_group_user",
            )
        ]


class PushNotificationSubscription(models.Model):
    """Consent-controlled push registration for an Android device."""

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="push_subscriptions",
        db_index=True,
    )
    device_id = models.CharField(max_length=128)
    fcm_token = models.CharField(max_length=512)
    is_subscribed = models.BooleanField(default=True)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        db_table = "push_notification_subscriptions"
        constraints = [
            models.UniqueConstraint(
                fields=["user", "device_id"],
                name="uniq_push_sub_user_device",
            )
        ]


class GuardianAlertEvent(models.Model):
    """
    Consent-verified guardian alert history & delivery log.
    Stores metadata summaries ONLY — never stores raw audio or conversation transcripts.
    """

    CATEGORY_CHOICES = [
        ("high_risk_scam_language", "High-Risk Scam Language"),
        ("suspicious_voice_analysis", "Suspicious Voice Analysis"),
        ("failed_family_verification", "Failed Family Verification"),
        ("repeated_suspicious_activity", "Repeated Suspicious Activity"),
        ("user_emergency_alert", "User-Requested Emergency Alert"),
    ]
    DELIVERY_STATUS_CHOICES = [
        ("pending", "Pending"),
        ("sent", "Sent"),
        ("failed", "Failed"),
        ("consent_required", "Consent Required"),
        ("user_initiated_sms", "User-Initiated SMS"),
    ]

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="guardian_alert_events",
        db_index=True,
    )
    guardian_contact = models.ForeignKey(
        TrustedContact,
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="alert_events",
    )
    category = models.CharField(max_length=48, choices=CATEGORY_CHOICES)
    delivery_method = models.CharField(max_length=32, default="push_notification")
    delivery_status = models.CharField(max_length=32, choices=DELIVERY_STATUS_CHOICES, default="pending")
    retry_count = models.IntegerField(default=0)
    summary_metadata_only = models.CharField(max_length=300)
    error_detail = models.CharField(max_length=300, blank=True, default="")
    created_at = models.DateTimeField(auto_now_add=True, db_index=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        db_table = "guardian_alert_events"
        ordering = ["-created_at"]
