"""Django Admin registration for VoiceClone Shield metadata records."""

from django.contrib import admin

from shield_api.models import AnalysisRecord


@admin.register(AnalysisRecord)
class AnalysisRecordAdmin(admin.ModelAdmin):
    list_display = (
        "id",
        "filename",
        "detected_format",
        "overall_assessment",
        "deepfake_verdict",
        "scam_verdict",
        "aggregate_logit_margin",
        "audio_retained",
        "created_at",
    )
    list_filter = ("overall_assessment", "deepfake_verdict", "scam_verdict", "audio_retained", "demo_mode")
    search_fields = ("id", "filename", "report_hash")
    readonly_fields = ("id", "created_at", "report_hash", "payload_json")
