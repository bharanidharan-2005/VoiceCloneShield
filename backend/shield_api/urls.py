"""URL routing for VoiceClone Shield API v1."""

from django.urls import path

from shield_api.auth_views import (
    LoginView,
    LogoutView,
    ProfileView,
    RegisterView,
    TokenRefreshView,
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
    # System & Model Diagnostics
    path("system/health", SystemHealthView.as_view(), name="system-health"),
    path("models", ModelsListView.as_view(), name="models-list"),
]
