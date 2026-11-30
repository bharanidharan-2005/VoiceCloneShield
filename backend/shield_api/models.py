"""Django ORM models for VoiceClone Shield analysis metadata and reports."""

from __future__ import annotations

from django.db import models
from django.utils import timezone


class AnalysisRecord(models.Model):
    """
    Stores analysis metadata, risk assessment, timestamps, model version, and
    tamper-evident report hash. Raw audio is NOT stored by default, and no
    biometric voiceprints or speaker identities are ever stored.
    """

    id = models.CharField(max_length=64, primary_key=True)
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

    def __str__(self) -> str:
        return f"{self.filename} [{self.overall_assessment}] ({self.id[:8]})"
