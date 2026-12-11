"""Django REST Framework views for VoiceClone Shield API v1 (Module 10)."""

from __future__ import annotations

import json
from dataclasses import asdict
from datetime import datetime, timezone
from pathlib import Path

from django.db import connection
from django.db.models import Avg
from django.http import HttpResponse
from drf_spectacular.utils import OpenApiParameter, extend_schema
from django.db.models import Q
from rest_framework import status
from rest_framework.parsers import FormParser, MultiPartParser
from rest_framework.permissions import AllowAny, IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from .permissions import HasValidAPIKey, SlidingWindowRateLimitPermission

from app.core.config import get_settings
from app.core.thresholds import RiskThresholds
from app.schemas.analysis import (
    AnalysisHistoryResponse,
    AnalysisResponse,
    AnalysisSummaryItem,
    CallerContextInput,
    DeleteAnalysisResponse,
    ModelsListResponse,
    ReportResponse,
    SystemHealthResponse,
)
from app.services.aasist_detector import CheckpointUnavailableError
from app.services.report_service import generate_pdf_report
from app.services.risk_engine import LIMITATIONS_NOTICE
from ml.preprocessing.audio_pipeline import AudioValidationError
from shield_api.models import AnalysisRecord
from shield_api.singletons import get_asr_adapter, get_detector, get_orchestrator


def _parse_bool(val: str | bool | None, default: bool = False) -> bool:
    if val is None:
        return default
    if isinstance(val, bool):
        return val
    return str(val).strip().lower() in {"1", "true", "yes", "on"}


class AudioUploadView(APIView):
    """Validate audio container magic bytes, size, and duration without running inference."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]
    parser_classes = [MultiPartParser, FormParser]

    @extend_schema(summary="Validate uploaded audio file")
    def post(self, request):
        uploaded = request.FILES.get("file")
        if uploaded is None:
            return Response(
                {"detail": {"error_code": "missing_file", "message": "Missing multipart 'file' field."}},
                status=status.HTTP_400_BAD_REQUEST,
            )

        retain_audio = _parse_bool(request.data.get("retain_audio"), False)
        retention_consent = _parse_bool(request.data.get("retention_consent"), False)

        try:
            raw_bytes = uploaded.read()
            result = get_orchestrator().validate_upload_bytes(
                raw_bytes=raw_bytes,
                raw_filename=uploaded.name,
                retain_audio=retain_audio,
                retention_consent=retention_consent,
            )
            return Response(result.model_dump(mode="json"), status=status.HTTP_200_OK)
        except AudioValidationError as exc:
            return Response(
                {"detail": {"error_code": exc.error_code, "message": str(exc)}},
                status=status.HTTP_400_BAD_REQUEST,
            )


class AudioAnalyzeView(APIView):
    """Run full audio validation, preprocessing, AASIST anti-spoofing, ASR, scam intent, and risk engine."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]
    parser_classes = [MultiPartParser, FormParser]

    @extend_schema(summary="Analyze uploaded audio for deepfake & scam context")
    def post(self, request):
        uploaded = request.FILES.get("file")
        if uploaded is None:
            return Response(
                {"detail": {"error_code": "missing_file", "message": "Missing multipart 'file' field."}},
                status=status.HTTP_400_BAD_REQUEST,
            )

        caller_ctx = None
        caller_ctx_raw = request.data.get("caller_context_json")
        if caller_ctx_raw and str(caller_ctx_raw).strip():
            try:
                caller_ctx = CallerContextInput.model_validate(json.loads(str(caller_ctx_raw)))
            except Exception as exc:
                return Response(
                    {
                        "detail": {
                            "error_code": "invalid_caller_context",
                            "message": f"Invalid caller_context_json: {exc}",
                        }
                    },
                    status=status.HTTP_422_UNPROCESSABLE_ENTITY,
                )

        language_hint = request.data.get("language_hint") or None
        transcript_override = request.data.get("transcript_override") or None
        retain_audio = _parse_bool(request.data.get("retain_audio"), False)
        retention_consent = _parse_bool(request.data.get("retention_consent"), False)

        try:
            raw_bytes = uploaded.read()
            result = get_orchestrator().analyze_audio_bytes(
                raw_bytes=raw_bytes,
                raw_filename=uploaded.name,
                caller_context=caller_ctx,
                language_hint=language_hint,
                transcript_override=transcript_override,
                retain_audio=retain_audio,
                retention_consent=retention_consent,
                user=request.user,
            )
            return Response(result.model_dump(mode="json"), status=status.HTTP_200_OK)
        except AudioValidationError as exc:
            return Response(
                {"detail": {"error_code": exc.error_code, "message": str(exc)}},
                status=status.HTTP_400_BAD_REQUEST,
            )
        except CheckpointUnavailableError as exc:
            return Response(
                {"detail": {"error_code": "checkpoint_unavailable", "message": str(exc)}},
                status=status.HTTP_503_SERVICE_UNAVAILABLE,
            )


class AnalysisHistoryView(APIView):
    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]
    """Retrieve stored analysis metadata history and aggregate dashboard counters."""

    @extend_schema(
        summary="List analysis history",
        parameters=[
            OpenApiParameter("limit", int, required=False),
            OpenApiParameter("offset", int, required=False),
            OpenApiParameter("assessment", str, required=False),
        ],
    )
    def get(self, request):
        try:
            limit = max(1, min(200, int(request.query_params.get("limit", 50))))
            offset = max(0, int(request.query_params.get("offset", 0)))
        except ValueError:
            return Response(
                {"detail": "limit and offset must be integers."},
                status=status.HTTP_400_BAD_REQUEST,
            )

        assessment = request.query_params.get("assessment")
        search = (request.query_params.get("search") or "").strip()
        sort_param = (request.query_params.get("sort") or "-created_at").strip()
        allowed_sorts = {
            "-created_at",
            "created_at",
            "-duration_sec",
            "duration_sec",
            "-processing_latency_ms",
            "processing_latency_ms",
            "filename",
            "-filename",
        }
        order_by = sort_param if sort_param in allowed_sorts else "-created_at"

        qs = AnalysisRecord.objects.filter(user=request.user)
        if assessment in {"likely_genuine", "suspicious", "inconclusive"}:
            qs = qs.filter(overall_assessment=assessment)
        if search:
            qs = qs.filter(Q(filename__icontains=search) | Q(id__icontains=search))

        total_filtered = qs.count()
        rows = list(qs.order_by(order_by)[offset : offset + limit])

        all_qs = AnalysisRecord.objects.filter(user=request.user)
        total_all = all_qs.count()
        suspicious_count = all_qs.filter(overall_assessment="suspicious").count()
        genuine_count = all_qs.filter(overall_assessment="likely_genuine").count()
        inconclusive_count = all_qs.filter(overall_assessment="inconclusive").count()
        avg_latency = all_qs.aggregate(avg_lat=Avg("processing_latency_ms"))["avg_lat"] or 0.0

        items = [
            AnalysisSummaryItem(
                analysis_id=r.id,
                created_at=r.created_at,
                filename=r.filename,
                detected_format=r.detected_format,
                duration_sec=r.duration_sec,
                overall_assessment=r.overall_assessment,
                deepfake_verdict=r.deepfake_verdict,
                scam_verdict=r.scam_verdict,
                aggregate_logit_margin=r.aggregate_logit_margin,
                language_code=r.language_code,
                model_version=r.model_version,
                processing_latency_ms=r.processing_latency_ms,
                audio_retained=r.audio_retained,
                demo_mode=r.demo_mode,
            )
            for r in rows
        ]

        payload = AnalysisHistoryResponse(
            total=total_filtered,
            items=items,
            stats={
                "total_analyses": int(total_all),
                "suspicious_count": int(suspicious_count),
                "likely_genuine_count": int(genuine_count),
                "inconclusive_count": int(inconclusive_count),
                "average_latency_ms": round(float(avg_latency), 2),
            },
        )
        return Response(payload.model_dump(mode="json"), status=status.HTTP_200_OK)


class AnalysisDetailView(APIView):
    """Retrieve or delete a persisted analysis record by ID."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="Get analysis details by ID")
    def get(self, request, analysis_id: str):
        record = AnalysisRecord.objects.filter(id=analysis_id, user=request.user).first()
        if not record:
            return Response({"detail": "Analysis record not found."}, status=status.HTTP_404_NOT_FOUND)
        analysis = AnalysisResponse.model_validate_json(record.payload_json)
        return Response(analysis.model_dump(mode="json"), status=status.HTTP_200_OK)

    @extend_schema(summary="Delete analysis record and any retained audio")
    def delete(self, request, analysis_id: str):
        record = AnalysisRecord.objects.filter(id=analysis_id, user=request.user).first()
        if not record:
            return Response({"detail": "Analysis record not found."}, status=status.HTTP_404_NOT_FOUND)

        if record.retained_audio_path:
            try:
                Path(record.retained_audio_path).unlink(missing_ok=True)
            except OSError:
                pass

        record.delete()
        payload = DeleteAnalysisResponse(
            analysis_id=analysis_id,
            deleted=True,
            message="Analysis metadata and any associated audio file have been permanently deleted.",
        )
        return Response(payload.model_dump(mode="json"), status=status.HTTP_200_OK)


class AnalysisReportView(APIView):
    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]
    """Fetch tamper-evident analysis report in JSON or downloadable PDF format."""

    @extend_schema(
        summary="Get analysis report (JSON or PDF)",
        parameters=[OpenApiParameter("format", str, required=False, enum=["json", "pdf"])],
    )
    def get(self, request, analysis_id: str):
        fmt = request.query_params.get("format", "json")
        if fmt not in {"json", "pdf"}:
            return Response(
                {"detail": "Invalid format parameter. Use 'json' or 'pdf'."},
                status=status.HTTP_400_BAD_REQUEST,
            )

        record = AnalysisRecord.objects.filter(id=analysis_id, user=request.user).first()
        if not record:
            return Response({"detail": "Analysis record not found."}, status=status.HTTP_404_NOT_FOUND)

        analysis = AnalysisResponse.model_validate_json(record.payload_json)
        if fmt == "pdf":
            pdf_bytes = generate_pdf_report(analysis)
            resp = HttpResponse(pdf_bytes, content_type="application/pdf")
            resp["Content-Disposition"] = f'attachment; filename="voiceclone-shield-report-{analysis_id[:8]}.pdf"'
            resp["X-Report-SHA256"] = analysis.report_hash
            return resp

        report = ReportResponse(
            analysis_id=analysis.analysis_id,
            generated_at=datetime.now(timezone.utc),
            report_hash=analysis.report_hash,
            hash_purpose_note=(
                "SHA-256 report hash verifies post-generation report integrity only; "
                "it is NOT certification of audio authenticity."
            ),
            limitations_notice=LIMITATIONS_NOTICE,
            analysis=analysis,
        )
        return Response(report.model_dump(mode="json"), status=status.HTTP_200_OK)


class SystemHealthView(APIView):
    """Report model health, database connectivity, latency metrics, and privacy guarantees."""

    permission_classes = [AllowAny, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="System health & privacy posture")
    def get(self, request):
        settings = get_settings()
        detector = get_detector()
        asr = get_asr_adapter()

        db_ok = False
        db_dialect = connection.vendor
        try:
            with connection.cursor() as cursor:
                cursor.execute("SELECT 1")
            db_ok = True
        except Exception:
            db_ok = False

        scoped_qs = (
            AnalysisRecord.objects.filter(user=request.user)
            if getattr(request, "user", None) and request.user.is_authenticated
            else AnalysisRecord.objects.none()
        )
        total_all = scoped_qs.count() if db_ok else 0
        avg_latency = (
            scoped_qs.aggregate(avg_lat=Avg("processing_latency_ms"))["avg_lat"] or 0.0
            if db_ok
            else 0.0
        )

        detector_info = detector.get_model_info()
        healthy = bool(db_ok and (detector.is_ready() or settings.ALLOW_DEMO_MODE))

        payload = SystemHealthResponse(
            status="healthy" if healthy else "degraded",
            app_name=settings.APP_NAME,
            app_version=settings.APP_VERSION,
            environment=settings.APP_ENV,
            database_connected=db_ok,
            database_dialect=db_dialect,
            aasist_checkpoint_loaded=bool(detector_info["checkpoint_loaded"]),
            demo_mode_active=bool(detector_info["demo_mode"]),
            asr_status=asr.get_status(),
            privacy_status={
                "raw_audio_retained_by_default": False,
                "server_retention_allowed": settings.ALLOW_AUDIO_RETENTION,
                "voiceprints_stored": False,
                "external_audio_upload": False,
                "api_auth_enabled": settings.API_AUTH_ENABLED,
            },
            total_analyses=int(total_all),
            average_latency_ms=round(float(avg_latency), 2),
        )
        return Response(payload.model_dump(mode="json"), status=status.HTTP_200_OK)


class ModelsListView(APIView):
    permission_classes = [AllowAny, HasValidAPIKey, SlidingWindowRateLimitPermission]
    """Describe registered anti-spoofing models, ASR capabilities, and risk thresholds."""

    @extend_schema(summary="Registered models and risk thresholds")
    def get(self, request):
        settings = get_settings()
        detector = get_detector()
        asr = get_asr_adapter()
        thresholds = RiskThresholds.from_settings(settings)

        payload = ModelsListResponse(
            anti_spoofing_models=[detector.get_model_info()],
            asr_models=[asr.get_status()],
            risk_thresholds=asdict(thresholds),
        )
        return Response(payload.model_dump(mode="json"), status=status.HTTP_200_OK)
