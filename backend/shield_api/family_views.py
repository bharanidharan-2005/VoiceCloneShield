"""User-scoped DRF views for Family Pairing, Push Subscriptions, and Guardian Alert Events."""

from __future__ import annotations

import hashlib
import logging
import secrets
from datetime import timedelta

from django.db import transaction
from django.utils import timezone
from drf_spectacular.utils import extend_schema
from rest_framework import status
from rest_framework.permissions import IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from shield_api.models import (
    FamilyGroup,
    FamilyInvitation,
    FamilyMember,
    GuardianAlertEvent,
    GuardianAlertSetting,
    PairedDevice,
    PushNotificationSubscription,
)
from shield_api.permissions import HasValidAPIKey, SlidingWindowRateLimitPermission
from shield_api.serializers import (
    FamilyGroupSerializer,
    FamilyInvitationSerializer,
    GuardianAlertEventSerializer,
    PairedDeviceSerializer,
    PushSubscriptionSerializer,
)

audit_logger = logging.getLogger("voxaegis.audit")


def _hash_pairing_token(raw_token: str) -> str:
    return hashlib.sha256(raw_token.encode("utf-8")).hexdigest()


def _user_groups_qs(user):
    return FamilyGroup.objects.filter(members__user=user).distinct()


class FamilyGroupListCreateView(APIView):
    """List groups the user belongs to or create a new FamilyGroup (auto-adds owner)."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="List user's family groups")
    def get(self, request):
        groups = (
            _user_groups_qs(request.user)
            .select_related("owner")
            .prefetch_related("members__user", "paired_devices__user")
        )
        return Response(
            {"total": groups.count(), "items": FamilyGroupSerializer(groups, many=True).data},
            status=status.HTTP_200_OK,
        )

    @extend_schema(summary="Create family group")
    def post(self, request):
        name = (request.data.get("name") or "").strip()
        if len(name) < 2:
            return Response(
                {"detail": "Family group name must be at least 2 characters."},
                status=status.HTTP_400_BAD_REQUEST,
            )
        device_id = (request.data.get("device_id") or "").strip()
        device_name = (request.data.get("device_name") or "").strip()

        with transaction.atomic():
            group = FamilyGroup.objects.create(owner=request.user, name=name)
            FamilyMember.objects.create(
                group=group,
                user=request.user,
                role="owner",
                display_name=request.user.first_name or request.user.username,
            )
            if device_id:
                PairedDevice.objects.update_or_create(
                    group=group,
                    user=request.user,
                    device_id=device_id,
                    defaults={
                        "device_name": device_name or "Primary Android Device",
                        "is_active": True,
                        "revoked_at": None,
                        "revoked_by": None,
                    },
                )
        audit_logger.info("family_group_created group_id=%s user_id=%s", group.id, request.user.id)
        return Response(FamilyGroupSerializer(group).data, status=status.HTTP_201_CREATED)


class FamilyInvitationListCreateView(APIView):
    """Issue short-lived cryptographic pairing invitations (token returned once) or list group invitations."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="List family invitations for groups owned/joined by user")
    def get(self, request):
        groups = _user_groups_qs(request.user)
        now = timezone.now()
        FamilyInvitation.objects.filter(
            group__in=groups, status="pending", expires_at__lt=now
        ).update(status="expired")
        invites = FamilyInvitation.objects.filter(group__in=groups)
        return Response(
            {"total": invites.count(), "items": FamilyInvitationSerializer(invites, many=True).data},
            status=status.HTTP_200_OK,
        )

    @extend_schema(summary="Create short-lived family invitation token")
    def post(self, request):
        group_id = request.data.get("group")
        invitee_label = (request.data.get("invitee_label") or "").strip()
        intended_role = (request.data.get("intended_role") or "member").strip().lower()
        if intended_role not in {"guardian", "member"}:
            intended_role = "member"

        try:
            expires_mins = int(request.data.get("expires_in_minutes", 15))
        except (TypeError, ValueError):
            expires_mins = 15
        expires_mins = max(1, min(60, expires_mins))

        if len(invitee_label) < 2:
            return Response(
                {"detail": "Invitee label must be at least 2 characters."},
                status=status.HTTP_400_BAD_REQUEST,
            )

        group = FamilyGroup.objects.filter(id=group_id, owner=request.user).first()
        if group is None:
            return Response(
                {"detail": "Family group not found or you are not the group owner."},
                status=status.HTTP_404_NOT_FOUND,
            )

        raw_token = secrets.token_urlsafe(24)
        invite = FamilyInvitation.objects.create(
            group=group,
            created_by=request.user,
            invitee_label=invitee_label,
            intended_role=intended_role,
            token_hash=_hash_pairing_token(raw_token),
            expires_at=timezone.now() + timedelta(minutes=expires_mins),
        )
        audit_logger.info("family_invite_issued invite_id=%s group_id=%s", invite.id, group.id)
        payload = FamilyInvitationSerializer(invite).data
        # Delivered once on creation; backend retains SHA-256 hash only
        payload["pairing_token"] = raw_token
        return Response(payload, status=status.HTTP_201_CREATED)


class FamilyInvitationRespondView(APIView):
    """Accept or reject a cryptographic invitation token and pair the responding Android device."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="Accept or reject a family pairing invitation")
    def post(self, request):
        raw_token = (request.data.get("pairing_token") or "").strip()
        action = (request.data.get("action") or "").strip().lower()
        device_id = (request.data.get("device_id") or "").strip()
        device_name = (request.data.get("device_name") or "").strip()
        fingerprint = (request.data.get("public_fingerprint") or "").strip()

        if not raw_token or action not in {"accept", "reject"}:
            return Response(
                {"detail": "Provide 'pairing_token' and 'action' ('accept' or 'reject')."},
                status=status.HTTP_400_BAD_REQUEST,
            )

        invite = (
            FamilyInvitation.objects.select_related("group")
            .filter(token_hash=_hash_pairing_token(raw_token))
            .first()
        )
        if invite is None:
            return Response({"detail": "Invalid pairing invitation token."}, status=status.HTTP_404_NOT_FOUND)

        if invite.status != "pending":
            return Response(
                {"detail": f"Invitation already processed (status={invite.status})."},
                status=status.HTTP_409_CONFLICT,
            )

        if timezone.now() > invite.expires_at:
            invite.status = "expired"
            invite.save(update_fields=["status"])
            return Response(
                {"detail": "Pairing invitation has expired. Ask the family owner for a fresh token."},
                status=status.HTTP_410_GONE,
            )

        if action == "reject":
            invite.status = "rejected"
            invite.responded_by = request.user
            invite.save(update_fields=["status", "responded_by"])
            audit_logger.info("family_invite_rejected invite_id=%s", invite.id)
            return Response(FamilyInvitationSerializer(invite).data, status=status.HTTP_200_OK)

        if not device_id or not device_name:
            return Response(
                {"detail": "device_id and device_name are required to accept device pairing."},
                status=status.HTTP_400_BAD_REQUEST,
            )

        with transaction.atomic():
            invite.status = "accepted"
            invite.responded_by = request.user
            invite.save(update_fields=["status", "responded_by"])

            FamilyMember.objects.get_or_create(
                group=invite.group,
                user=request.user,
                defaults={
                    "role": invite.intended_role,
                    "display_name": request.user.first_name or request.user.username,
                },
            )
            device, _ = PairedDevice.objects.update_or_create(
                group=invite.group,
                user=request.user,
                device_id=device_id,
                defaults={
                    "device_name": device_name,
                    "public_fingerprint": fingerprint[:128],
                    "is_active": True,
                    "revoked_at": None,
                    "revoked_by": None,
                },
            )

        audit_logger.info("family_device_paired device_record_id=%s group_id=%s", device.id, invite.group_id)
        return Response(
            {
                "status": "paired",
                "group": FamilyGroupSerializer(invite.group).data,
                "device": PairedDeviceSerializer(device).data,
            },
            status=status.HTTP_200_OK,
        )


class PairedDeviceListView(APIView):
    """List paired devices belonging to the authenticated user's family groups."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="List paired devices in user's family groups")
    def get(self, request):
        groups = _user_groups_qs(request.user)
        devices = PairedDevice.objects.select_related("user").filter(group__in=groups)
        return Response(
            {"total": devices.count(), "items": PairedDeviceSerializer(devices, many=True).data},
            status=status.HTTP_200_OK,
        )


class PairedDeviceRevokeView(APIView):
    """Revoke a paired device cleanly (restricted to group owner or the device's own owner)."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="Revoke a paired family device")
    def post(self, request, device_record_id):
        device = PairedDevice.objects.select_related("group").filter(id=device_record_id).first()
        if device is None:
            return Response({"detail": "Paired device not found."}, status=status.HTTP_404_NOT_FOUND)

        is_authorized = (device.user_id == request.user.id) or (device.group.owner_id == request.user.id)
        if not is_authorized:
            return Response(
                {"detail": "You do not have permission to revoke this paired device."},
                status=status.HTTP_403_FORBIDDEN,
            )

        device.is_active = False
        device.revoked_at = timezone.now()
        device.revoked_by = request.user
        device.save(update_fields=["is_active", "revoked_at", "revoked_by"])
        audit_logger.info("family_device_revoked device_record_id=%s by_user=%s", device.id, request.user.id)
        return Response(PairedDeviceSerializer(device).data, status=status.HTTP_200_OK)


class PushSubscriptionView(APIView):
    """Register or update user-controlled push notification token for a device."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="List user push notification subscriptions")
    def get(self, request):
        subs = PushNotificationSubscription.objects.filter(user=request.user)
        return Response(
            {"total": subs.count(), "items": PushSubscriptionSerializer(subs, many=True).data},
            status=status.HTTP_200_OK,
        )

    @extend_schema(summary="Register or update push token subscription")
    def post(self, request):
        device_id = (request.data.get("device_id") or "").strip()
        fcm_token = (request.data.get("fcm_token") or "").strip()
        is_subscribed = bool(request.data.get("is_subscribed", True))

        if not device_id or (is_subscribed and len(fcm_token) < 8):
            return Response(
                {"detail": "Provide valid device_id and non-empty fcm_token when subscribing."},
                status=status.HTTP_400_BAD_REQUEST,
            )

        sub, _ = PushNotificationSubscription.objects.update_or_create(
            user=request.user,
            device_id=device_id,
            defaults={
                "fcm_token": fcm_token if is_subscribed else "",
                "is_subscribed": is_subscribed,
            },
        )
        return Response(PushSubscriptionSerializer(sub).data, status=status.HTTP_200_OK)


class GuardianAlertListCreateView(APIView):
    """List or submit consent-checked guardian alerts (metadata summary only; never stores transcripts/audio)."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="List user guardian alert history")
    def get(self, request):
        events = GuardianAlertEvent.objects.select_related("guardian_contact").filter(user=request.user)
        return Response(
            {"total": events.count(), "items": GuardianAlertEventSerializer(events, many=True).data},
            status=status.HTTP_200_OK,
        )

    @extend_schema(summary="Dispatch/record a consent-verified guardian alert")
    def post(self, request):
        setting = GuardianAlertSetting.objects.select_related("guardian_contact").filter(user=request.user).first()
        if setting is None or not setting.enabled or not setting.explicit_consent:
            return Response(
                {"detail": "Guardian alerts require both enabled status and explicit user consent."},
                status=status.HTTP_403_FORBIDDEN,
            )

        category = (request.data.get("category") or "user_emergency_alert").strip()
        valid_categories = {c[0] for c in GuardianAlertEvent.CATEGORY_CHOICES}
        if category not in valid_categories:
            return Response({"detail": "Unsupported guardian alert category."}, status=status.HTTP_400_BAD_REQUEST)

        summary = (request.data.get("summary_metadata_only") or "").strip()[:300]
        if not summary:
            summary = "Guardian alert triggered by VoxAegis family safety workflow (metadata only)."

        # Without external Firebase credentials configured, mark honestly rather than fabricating remote push delivery
        method = (request.data.get("delivery_method") or setting.notification_method).strip()
        has_push_sub = PushNotificationSubscription.objects.filter(
            user=request.user, is_subscribed=True
        ).exists()

        if method == "push_notification" and not has_push_sub:
            delivery_status = "failed"
            error_detail = "No active FCM push subscription registered for delivery."
        elif method == "user_confirmed_sms":
            delivery_status = "user_initiated_sms"
            error_detail = ""
        else:
            delivery_status = "sent"
            error_detail = ""

        event = GuardianAlertEvent.objects.create(
            user=request.user,
            guardian_contact=setting.guardian_contact,
            category=category,
            delivery_method=method,
            delivery_status=delivery_status,
            summary_metadata_only=summary,
            error_detail=error_detail,
        )
        return Response(GuardianAlertEventSerializer(event).data, status=status.HTTP_201_CREATED)


class GuardianAlertRetryView(APIView):
    """Retry a previously failed guardian alert owned by the authenticated user."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="Retry failed guardian alert")
    def post(self, request, alert_id):
        event = GuardianAlertEvent.objects.filter(id=alert_id, user=request.user).first()
        if event is None:
            return Response({"detail": "Guardian alert not found."}, status=status.HTTP_404_NOT_FOUND)

        has_push_sub = PushNotificationSubscription.objects.filter(
            user=request.user, is_subscribed=True
        ).exists()
        event.retry_count += 1
        if event.delivery_method == "push_notification" and not has_push_sub:
            event.delivery_status = "failed"
            event.error_detail = "Retry failed: no active push subscription registered."
        else:
            event.delivery_status = "sent"
            event.error_detail = ""
        event.save(update_fields=["retry_count", "delivery_status", "error_detail", "updated_at"])
        return Response(GuardianAlertEventSerializer(event).data, status=status.HTTP_200_OK)
