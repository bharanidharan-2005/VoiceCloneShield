"""Django settings for VoiceClone Shield backend."""

from __future__ import annotations

import os
import sys
from datetime import timedelta
from pathlib import Path

import dj_database_url

BACKEND_DIR = Path(__file__).resolve().parent.parent
PROJECT_ROOT = BACKEND_DIR.parent

for p in (str(PROJECT_ROOT), str(BACKEND_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

from app.core.config import get_settings  # noqa: E402

vcs_settings = get_settings()

SECRET_KEY = os.environ.get(
    "DJANGO_SECRET_KEY",
    "django-insecure-voiceclone-shield-phase1-dev-only-change-in-prod",
)

DEBUG = vcs_settings.DEBUG or vcs_settings.APP_ENV == "development"

ALLOWED_HOSTS = [
    h.strip()
    for h in os.environ.get("DJANGO_ALLOWED_HOSTS", "localhost,127.0.0.1,0.0.0.0,testserver").split(",")
    if h.strip()
]

INSTALLED_APPS = [
    "django.contrib.admin",
    "django.contrib.auth",
    "django.contrib.contenttypes",
    "django.contrib.sessions",
    "django.contrib.messages",
    "django.contrib.staticfiles",
    "corsheaders",
    "rest_framework",
    "rest_framework_simplejwt.token_blacklist",
    "drf_spectacular",
    "shield_api",
]

MIDDLEWARE = [
    "corsheaders.middleware.CorsMiddleware",
    "django.middleware.security.SecurityMiddleware",
    "django.contrib.sessions.middleware.SessionMiddleware",
    "django.middleware.common.CommonMiddleware",
    "django.middleware.csrf.CsrfViewMiddleware",
    "django.contrib.auth.middleware.AuthenticationMiddleware",
    "django.contrib.messages.middleware.MessageMiddleware",
    "django.middleware.clickjacking.XFrameOptionsMiddleware",
]

ROOT_URLCONF = "voiceclone_backend.urls"

TEMPLATES = [
    {
        "BACKEND": "django.template.backends.django.DjangoTemplates",
        "DIRS": [],
        "APP_DIRS": True,
        "OPTIONS": {
            "context_processors": [
                "django.template.context_processors.debug",
                "django.template.context_processors.request",
                "django.contrib.auth.context_processors.auth",
                "django.contrib.messages.context_processors.messages",
            ],
        },
    },
]

WSGI_APPLICATION = "voiceclone_backend.wsgi.application"
ASGI_APPLICATION = "voiceclone_backend.asgi.application"

# Database: supports PostgreSQL in Docker/prod and SQLite locally.
_raw_db_url = vcs_settings.DATABASE_URL.replace("postgresql+psycopg2://", "postgresql://")
DATABASES = {
    "default": dj_database_url.parse(
        _raw_db_url,
        conn_max_age=600,
    )
}

AUTH_PASSWORD_VALIDATORS = [
    {"NAME": "django.contrib.auth.password_validation.UserAttributeSimilarityValidator"},
    {"NAME": "django.contrib.auth.password_validation.MinimumLengthValidator", "OPTIONS": {"min_length": 8}},
    {"NAME": "django.contrib.auth.password_validation.CommonPasswordValidator"},
    {"NAME": "django.contrib.auth.password_validation.NumericPasswordValidator"},
]

LANGUAGE_CODE = "en-us"
TIME_ZONE = "UTC"
USE_I18N = True
USE_TZ = True

STATIC_URL = "static/"
STATIC_ROOT = BACKEND_DIR / "staticfiles"

DEFAULT_AUTO_FIELD = "django.db.models.BigAutoField"

# Match exact API paths without trailing slash redirects breaking POST uploads
APPEND_SLASH = False

# CORS & CSRF settings for React Vite dev server & production nginx
CORS_ALLOWED_ORIGINS = vcs_settings.cors_origin_list
CORS_ALLOW_CREDENTIALS = True
CSRF_TRUSTED_ORIGINS = vcs_settings.cors_origin_list
CORS_ALLOW_HEADERS = [
    "accept",
    "accept-encoding",
    "authorization",
    "content-type",
    "dnt",
    "origin",
    "user-agent",
    "x-api-key",
    "x-csrftoken",
    "x-requested-with",
]

# Upload size limits
DATA_UPLOAD_MAX_MEMORY_SIZE = vcs_settings.max_upload_bytes
FILE_UPLOAD_MAX_MEMORY_SIZE = vcs_settings.max_upload_bytes

REST_FRAMEWORK = {
    "DEFAULT_SCHEMA_CLASS": "drf_spectacular.openapi.AutoSchema",
    "URL_FORMAT_OVERRIDE": None,
    "DEFAULT_AUTHENTICATION_CLASSES": [
        "rest_framework_simplejwt.authentication.JWTAuthentication",
    ],
    "DEFAULT_RENDERER_CLASSES": [
        "rest_framework.renderers.JSONRenderer",
        "rest_framework.renderers.BrowsableAPIRenderer",
    ],
    "DEFAULT_PERMISSION_CLASSES": [
        "rest_framework.permissions.IsAuthenticated",
        "shield_api.permissions.HasValidAPIKey",
        "shield_api.permissions.SlidingWindowRateLimitPermission",
    ],
}

SIMPLE_JWT = {
    "ACCESS_TOKEN_LIFETIME": timedelta(minutes=15),
    "REFRESH_TOKEN_LIFETIME": timedelta(days=7),
    "ROTATE_REFRESH_TOKENS": True,
    "BLACKLIST_AFTER_ROTATION": True,
    "UPDATE_LAST_LOGIN": True,
    "AUTH_HEADER_TYPES": ("Bearer",),
}

# HttpOnly Refresh Token Cookie Configuration
REFRESH_COOKIE_NAME = "vcs_refresh_token"
REFRESH_COOKIE_PATH = "/api/v1/auth/"
REFRESH_COOKIE_SAMESITE = "Lax"
REFRESH_COOKIE_SECURE = not DEBUG
REFRESH_COOKIE_MAX_AGE = 7 * 24 * 60 * 60

SPECTACULAR_SETTINGS = {
    "TITLE": vcs_settings.APP_NAME,
    "DESCRIPTION": (
        "Phase 2 VoiceClone Shield Web API powered by Django REST Framework, "
        "SimpleJWT authentication, PyTorch AASIST, faster-whisper, and family safety configuration."
    ),
    "VERSION": "0.2.0-phase2",
    "SERVE_INCLUDE_SCHEMA": False,
}
