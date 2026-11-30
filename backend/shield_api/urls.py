"""URL routing for VoiceClone Shield API v1."""

from django.urls import path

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
    path("audio/upload", AudioUploadView.as_view(), name="audio-upload"),
    path("audio/analyze", AudioAnalyzeView.as_view(), name="audio-analyze"),
    path("analysis/history", AnalysisHistoryView.as_view(), name="analysis-history"),
    path("analysis/<str:analysis_id>", AnalysisDetailView.as_view(), name="analysis-detail"),
    path("reports/<str:analysis_id>", AnalysisReportView.as_view(), name="analysis-report"),
    path("system/health", SystemHealthView.as_view(), name="system-health"),
    path("models", ModelsListView.as_view(), name="models-list"),
]
