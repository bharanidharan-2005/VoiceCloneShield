"""Django Admin registration for VoiceClone Shield metadata and safety models."""

from django.contrib import admin

from shield_api.models import (
    AnalysisRecord,
    FamilySafeWord,
    GuardianAlertSetting,
    TrustedBusinessNumber,
    TrustedContact,
)


@admin.register(AnalysisRecord)
class AnalysisRecordAdmin(admin.ModelAdmin):
    list_display = (
        "id",
        "user",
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
    search_fields = ("id", "filename", "report_hash", "user__username")
    readonly_fields = ("id", "created_at", "report_hash", "payload_json")


@admin.register(TrustedContact)
class TrustedContactAdmin(admin.ModelAdmin):
    list_display = ("contact_name", "phone_number", "relationship", "is_primary", "user", "updated_at")
    list_filter = ("is_primary", "relationship")
    search_fields = ("contact_name", "phone_number", "user__username")


@admin.register(FamilySafeWord)
class FamilySafeWordAdmin(admin.ModelAdmin):
    list_display = ("user", "verification_question", "is_enabled", "updated_at")
    readonly_fields = ("answer_hash",)


@admin.register(GuardianAlertSetting)
class GuardianAlertSettingAdmin(admin.ModelAdmin):
    list_display = ("user", "enabled", "guardian_contact", "notification_method", "alert_threshold", "explicit_consent")


@admin.register(TrustedBusinessNumber)
class TrustedBusinessNumberAdmin(admin.ModelAdmin):
    list_display = ("business_name", "phone_number", "category", "is_active", "user", "updated_at")
    list_filter = ("category", "is_active")
    search_fields = ("business_name", "phone_number", "user__username")
