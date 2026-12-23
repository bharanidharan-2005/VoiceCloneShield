"""URL routing for VoiceClone Shield API v1."""

from django.urls import path

from shield_api.auth_views import (
    LoginView,
    LogoutView,
    ProfileView,
    RegisterView,
    TokenRefreshView,
)
from shield_api.family_views import (
    FamilyGroupListCreateView,
    FamilyInvitationListCreateView,
    FamilyInvitationRespondView,
    GuardianAlertListCreateView,
    GuardianAlertRetryView,
    PairedDeviceListView,
    PairedDeviceRevokeView,
    PushSubscriptionView,
)
from shield_api.safety_views import (
    FamilySafeWordVerifyView,
    FamilySafeWordView,
    GuardianAlertSettingView,
    TrustedContactDetailView,
    TrustedContactListCreateView,
    WhitelistDetailView,
    WhitelistListCreateView,
)
from shield_api.views import (
    AnalysisDetailView,
    AnalysisHistoryView,
    AnalysisReportView,
    AudioAnalyzeView,
    AudioUploadView,
    ModelsListView,
    SystemHealthView,
)

urlpatterns = [
    # Authentication & Profile
    path("auth/register", RegisterView.as_view(), name="auth-register"),
    path("auth/login", LoginView.as_view(), name="auth-login"),
    path("auth/refresh", TokenRefreshView.as_view(), name="auth-refresh"),
    path("auth/logout", LogoutView.as_view(), name="auth-logout"),
    path("auth/profile", ProfileView.as_view(), name="auth-profile"),
    # Audio Analysis & Reports (User-scoped)
    path("audio/upload", AudioUploadView.as_view(), name="audio-upload"),
    path("audio/analyze", AudioAnalyzeView.as_view(), name="audio-analyze"),
    path("analysis/history", AnalysisHistoryView.as_view(), name="analysis-history"),
    path("analysis/<str:analysis_id>", AnalysisDetailView.as_view(), name="analysis-detail"),
    path("reports/<str:analysis_id>", AnalysisReportView.as_view(), name="analysis-report"),
    # Family Safety & Business Whitelist (User-scoped)
    path("contacts", TrustedContactListCreateView.as_view(), name="contacts-list-create"),
    path("contacts/<uuid:contact_id>", TrustedContactDetailView.as_view(), name="contacts-detail"),
    path("safety/safe-word", FamilySafeWordView.as_view(), name="safety-safe-word"),
    path("safety/safe-word/verify", FamilySafeWordVerifyView.as_view(), name="safety-safe-word-verify"),
    path("safety/guardian", GuardianAlertSettingView.as_view(), name="safety-guardian"),
    path("whitelist", WhitelistListCreateView.as_view(), name="whitelist-list-create"),
    path("whitelist/<uuid:entry_id>", WhitelistDetailView.as_view(), name="whitelist-detail"),
    # Family Pairing, Device Management, Push & Guardian Alerts (Phase 4)
    path("family/groups", FamilyGroupListCreateView.as_view(), name="family-groups"),
    path("family/invitations", FamilyInvitationListCreateView.as_view(), name="family-invitations"),
    path("family/invitations/respond", FamilyInvitationRespondView.as_view(), name="family-invitations-respond"),
    path("family/devices", PairedDeviceListView.as_view(), name="family-devices"),
    path("family/devices/<uuid:device_record_id>/revoke", PairedDeviceRevokeView.as_view(), name="family-device-revoke"),
    path("family/push/register", PushSubscriptionView.as_view(), name="family-push-register"),
    path("family/alerts", GuardianAlertListCreateView.as_view(), name="family-alerts"),
    path("family/alerts/<uuid:alert_id>/retry", GuardianAlertRetryView.as_view(), name="family-alerts-retry"),
    # System & Model Diagnostics
    path("system/health", SystemHealthView.as_view(), name="system-health"),
    path("models", ModelsListView.as_view(), name="models-list"),
]
