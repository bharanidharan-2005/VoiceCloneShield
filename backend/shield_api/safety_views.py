"""User-scoped DRF views for Trusted Contacts, Family Safe-Word, Guardian Alert Settings, and Business Whitelist."""

from __future__ import annotations

from django.contrib.auth.hashers import check_password
from django.db.models import Q
from drf_spectacular.utils import OpenApiParameter, extend_schema
from rest_framework import status
from rest_framework.permissions import IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from shield_api.models import (
    FamilySafeWord,
    GuardianAlertSetting,
    TrustedBusinessNumber,
    TrustedContact,
)
from shield_api.permissions import HasValidAPIKey, SlidingWindowRateLimitPermission
from shield_api.serializers import (
    FamilySafeWordSerializer,
    GuardianAlertSettingSerializer,
    TrustedBusinessNumberSerializer,
    TrustedContactSerializer,
)


class TrustedContactListCreateView(APIView):
    """List or create trusted contacts owned by the authenticated user."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="List user trusted contacts", responses=TrustedContactSerializer(many=True))
    def get(self, request):
        contacts = TrustedContact.objects.filter(user=request.user).order_by("-is_primary", "contact_name")
        return Response(
            {
                "total": contacts.count(),
                "items": TrustedContactSerializer(contacts, many=True).data,
            },
            status=status.HTTP_200_OK,
        )

    @extend_schema(summary="Create trusted contact", request=TrustedContactSerializer)
    def post(self, request):
        serializer = TrustedContactSerializer(data=request.data, context={"request": request})
        serializer.is_valid(raise_exception=True)
        contact = serializer.save()
        return Response(TrustedContactSerializer(contact).data, status=status.HTTP_201_CREATED)


class TrustedContactDetailView(APIView):
    """Retrieve, update, or delete a single trusted contact owned by the authenticated user."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @staticmethod
    def _get_owned(request, contact_id):
        return TrustedContact.objects.filter(id=contact_id, user=request.user).first()

    @extend_schema(summary="Retrieve trusted contact")
    def get(self, request, contact_id):
        contact = self._get_owned(request, contact_id)
        if not contact:
            return Response({"detail": "Trusted contact not found."}, status=status.HTTP_404_NOT_FOUND)
        return Response(TrustedContactSerializer(contact).data, status=status.HTTP_200_OK)

    @extend_schema(summary="Update trusted contact", request=TrustedContactSerializer)
    def patch(self, request, contact_id):
        contact = self._get_owned(request, contact_id)
        if not contact:
            return Response({"detail": "Trusted contact not found."}, status=status.HTTP_404_NOT_FOUND)
        serializer = TrustedContactSerializer(
            contact, data=request.data, partial=True, context={"request": request}
        )
        serializer.is_valid(raise_exception=True)
        updated = serializer.save()
        return Response(TrustedContactSerializer(updated).data, status=status.HTTP_200_OK)

    @extend_schema(summary="Delete trusted contact")
    def delete(self, request, contact_id):
        contact = self._get_owned(request, contact_id)
        if not contact:
            return Response({"detail": "Trusted contact not found."}, status=status.HTTP_404_NOT_FOUND)
        contact.delete()
        return Response({"deleted": True, "id": str(contact_id)}, status=status.HTTP_200_OK)


class FamilySafeWordView(APIView):
    """
    Configure, inspect status, or delete the user's private family verification safe word.
    Never returns the stored safe-word answer or hash.
    """

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @staticmethod
    def _serialize_status(obj: FamilySafeWord | None) -> dict:
        if obj is None:
            return {
                "configured": False,
                "is_enabled": False,
                "verification_question": "",
                "has_answer": False,
                "updated_at": None,
            }
        return {
            "configured": True,
            "is_enabled": obj.is_enabled,
            "verification_question": obj.verification_question,
            "has_answer": bool(obj.answer_hash),
            "updated_at": obj.updated_at,
        }

    @extend_schema(summary="Get family safe-word status (never returns answer)")
    def get(self, request):
        obj = FamilySafeWord.objects.filter(user=request.user).first()
        return Response(self._serialize_status(obj), status=status.HTTP_200_OK)

    @extend_schema(summary="Configure or update family safe-word", request=FamilySafeWordSerializer)
    def put(self, request):
        serializer = FamilySafeWordSerializer(data=request.data, context={"request": request})
        serializer.is_valid(raise_exception=True)
        obj = serializer.save()
        return Response(self._serialize_status(obj), status=status.HTTP_200_OK)

    @extend_schema(summary="Disable and remove family safe-word")
    def delete(self, request):
        obj = FamilySafeWord.objects.filter(user=request.user).first()
        if obj:
            obj.delete()
        return Response(self._serialize_status(None), status=status.HTTP_200_OK)


class FamilySafeWordVerifyView(APIView):
    """Verify a candidate answer against the hashed safe-word without exposing the stored value."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="Verify candidate family safe-word answer")
    def post(self, request):
        obj = FamilySafeWord.objects.filter(user=request.user, is_enabled=True).first()
        if not obj:
            return Response(
                {"detail": "Family safe-word is not configured or is disabled."},
                status=status.HTTP_404_NOT_FOUND,
            )
        candidate = (request.data.get("answer") or "").strip().lower()
        if not candidate:
            return Response(
                {"detail": "Provide an 'answer' to verify."},
                status=status.HTTP_400_BAD_REQUEST,
            )
        matched = check_password(candidate, obj.answer_hash)
        return Response({"verified": matched}, status=status.HTTP_200_OK)


class GuardianAlertSettingView(APIView):
    """Retrieve or update Guardian Alert configuration (configuration only in Phase 2)."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="Get guardian alert settings")
    def get(self, request):
        obj = (
            GuardianAlertSetting.objects.select_related("guardian_contact")
            .filter(user=request.user)
            .first()
        )
        if obj is None:
            obj = GuardianAlertSetting(user=request.user)
        return Response(GuardianAlertSettingSerializer(obj).data, status=status.HTTP_200_OK)

    @extend_schema(summary="Update guardian alert settings", request=GuardianAlertSettingSerializer)
    def put(self, request):
        existing = (
            GuardianAlertSetting.objects.select_related("guardian_contact")
            .filter(user=request.user)
            .first()
        )
        serializer = GuardianAlertSettingSerializer(
            existing,
            data=request.data,
            partial=True,
            context={"request": request},
        )
        serializer.is_valid(raise_exception=True)
        if existing is None:
            obj = GuardianAlertSetting.objects.create(user=request.user, **serializer.validated_data)
        else:
            obj = serializer.save()
        obj = (
            GuardianAlertSetting.objects.select_related("guardian_contact")
            .filter(pk=obj.pk)
            .first()
        )
        return Response(GuardianAlertSettingSerializer(obj).data, status=status.HTTP_200_OK)


class WhitelistListCreateView(APIView):
    """List (with search/filter/pagination) or add trusted business numbers for the authenticated user."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(
        summary="List user trusted business whitelist",
        parameters=[
            OpenApiParameter("search", str, required=False),
            OpenApiParameter("category", str, required=False),
            OpenApiParameter("is_active", bool, required=False),
            OpenApiParameter("limit", int, required=False),
            OpenApiParameter("offset", int, required=False),
        ],
    )
    def get(self, request):
        try:
            limit = max(1, min(100, int(request.query_params.get("limit", 50))))
            offset = max(0, int(request.query_params.get("offset", 0)))
        except ValueError:
            return Response(
                {"detail": "limit and offset must be integers."},
                status=status.HTTP_400_BAD_REQUEST,
            )

        qs = TrustedBusinessNumber.objects.filter(user=request.user)
        search = (request.query_params.get("search") or "").strip()
        category = (request.query_params.get("category") or "").strip()
        is_active = request.query_params.get("is_active")

        if search:
            qs = qs.filter(
                Q(business_name__icontains=search)
                | Q(phone_number__icontains=search)
                | Q(notes__icontains=search)
            )
        if category:
            qs = qs.filter(category=category)
        if is_active in {"true", "false", "1", "0"}:
            qs = qs.filter(is_active=is_active in {"true", "1"})

        total = qs.count()
        rows = qs.order_by("-is_active", "business_name")[offset : offset + limit]
        return Response(
            {
                "total": total,
                "items": TrustedBusinessNumberSerializer(rows, many=True).data,
            },
            status=status.HTTP_200_OK,
        )

    @extend_schema(summary="Add trusted business number", request=TrustedBusinessNumberSerializer)
    def post(self, request):
        serializer = TrustedBusinessNumberSerializer(data=request.data, context={"request": request})
        serializer.is_valid(raise_exception=True)
        entry = serializer.save()
        return Response(TrustedBusinessNumberSerializer(entry).data, status=status.HTTP_201_CREATED)


class WhitelistDetailView(APIView):
    """Retrieve, update, toggle active state, or delete a trusted business number."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @staticmethod
    def _get_owned(request, entry_id):
        return TrustedBusinessNumber.objects.filter(id=entry_id, user=request.user).first()

    @extend_schema(summary="Retrieve trusted business entry")
    def get(self, request, entry_id):
        entry = self._get_owned(request, entry_id)
        if not entry:
            return Response({"detail": "Trusted business entry not found."}, status=status.HTTP_404_NOT_FOUND)
        return Response(TrustedBusinessNumberSerializer(entry).data, status=status.HTTP_200_OK)

    @extend_schema(summary="Update trusted business entry", request=TrustedBusinessNumberSerializer)
    def patch(self, request, entry_id):
        entry = self._get_owned(request, entry_id)
        if not entry:
            return Response({"detail": "Trusted business entry not found."}, status=status.HTTP_404_NOT_FOUND)
        serializer = TrustedBusinessNumberSerializer(
            entry, data=request.data, partial=True, context={"request": request}
        )
        serializer.is_valid(raise_exception=True)
        updated = serializer.save()
        return Response(TrustedBusinessNumberSerializer(updated).data, status=status.HTTP_200_OK)

    @extend_schema(summary="Delete trusted business entry")
    def delete(self, request, entry_id):
        entry = self._get_owned(request, entry_id)
        if not entry:
            return Response({"detail": "Trusted business entry not found."}, status=status.HTTP_404_NOT_FOUND)
        entry.delete()
        return Response({"deleted": True, "id": str(entry_id)}, status=status.HTTP_200_OK)
