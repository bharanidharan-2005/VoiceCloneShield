"""Root URL configuration for VoiceClone Shield Django backend."""

from __future__ import annotations

from django.contrib import admin
from django.http import JsonResponse
from django.urls import include, path
from drf_spectacular.views import SpectacularAPIView, SpectacularSwaggerView

from app.core.config import get_settings


def root_view(_request):
    settings = get_settings()
    return JsonResponse(
        {
            "service": settings.APP_NAME,
            "version": settings.APP_VERSION,
            "framework": "Django + Django REST Framework",
            "docs_url": "/docs",
            "admin_url": "/admin/",
            "health_url": "/api/v1/system/health",
        }
    )


urlpatterns = [
    path("", root_view, name="root"),
    path("admin/", admin.site.urls),
    path("api/schema/", SpectacularAPIView.as_view(), name="schema"),
    path("docs", SpectacularSwaggerView.as_view(url_name="schema"), name="swagger-ui"),
    path("docs/", SpectacularSwaggerView.as_view(url_name="schema"), name="swagger-ui-slash"),
    path("api/v1/", include("shield_api.urls")),
]
