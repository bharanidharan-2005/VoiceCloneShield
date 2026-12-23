"""DRF Serializers for authentication, user profiles, contacts, safe word, guardian alerts, and whitelist."""

from __future__ import annotations

import re

from django.contrib.auth import get_user_model
from django.contrib.auth.hashers import make_password
from django.contrib.auth.password_validation import validate_password
from django.db import transaction
from rest_framework import serializers

from shield_api.models import (
    FamilyGroup,
    FamilyInvitation,
    FamilyMember,
    FamilySafeWord,
    GuardianAlertEvent,
    GuardianAlertSetting,
    PairedDevice,
    PushNotificationSubscription,
    TrustedBusinessNumber,
    TrustedContact,
)

User = get_user_model()

PHONE_CLEAN_RE = re.compile(r"[\s\-().]+")
PHONE_VALID_RE = re.compile(r"^\+?[0-9]{7,15}$")


def normalize_phone_number(raw: str) -> str:
    cleaned = PHONE_CLEAN_RE.sub("", (raw or "").strip())
    if not PHONE_VALID_RE.match(cleaned):
        raise serializers.ValidationError(
            "Enter a valid phone number (7 to 15 digits, optional leading '+')."
        )
    return cleaned


class RegisterSerializer(serializers.Serializer):
    username = serializers.CharField(min_length=3, max_length=40)
    email = serializers.EmailField()
    password = serializers.CharField(write_only=True, min_length=8, max_length=128)
    first_name = serializers.CharField(required=False, allow_blank=True, max_length=80, default="")
    last_name = serializers.CharField(required=False, allow_blank=True, max_length=80, default="")

    def validate_username(self, value: str) -> str:
        clean = value.strip()
        if not re.match(r"^[A-Za-z0-9_.-]+$", clean):
            raise serializers.ValidationError(
                "Username may only contain letters, digits, dots, underscores, and hyphens."
            )
        if User.objects.filter(username__iexact=clean).exists():
            raise serializers.ValidationError("An account with this username already exists.")
        return clean

    def validate_email(self, value: str) -> str:
        clean = value.strip().lower()
        if User.objects.filter(email__iexact=clean).exists():
            raise serializers.ValidationError("An account with this email address already exists.")
        return clean

    def validate_password(self, value: str) -> str:
        validate_password(value)
        return value

    def create(self, validated_data):
        return User.objects.create_user(
            username=validated_data["username"],
            email=validated_data["email"],
            password=validated_data["password"],
            first_name=validated_data.get("first_name", "").strip(),
            last_name=validated_data.get("last_name", "").strip(),
        )


class LoginSerializer(serializers.Serializer):
    identifier = serializers.CharField(help_text="Username or email address.")
    password = serializers.CharField(write_only=True)


class UserProfileSerializer(serializers.ModelSerializer):
    class Meta:
        model = User
        fields = ("id", "username", "email", "first_name", "last_name", "date_joined")
        read_only_fields = ("id", "username", "date_joined")

    def validate_email(self, value: str) -> str:
        clean = value.strip().lower()
        qs = User.objects.filter(email__iexact=clean)
        if self.instance is not None:
            qs = qs.exclude(pk=self.instance.pk)
        if qs.exists():
            raise serializers.ValidationError("Another account is already using this email address.")
        return clean


class TrustedContactSerializer(serializers.ModelSerializer):
    class Meta:
        model = TrustedContact
        fields = (
            "id",
            "contact_name",
            "phone_number",
            "relationship",
            "is_primary",
            "created_at",
            "updated_at",
        )
        read_only_fields = ("id", "created_at", "updated_at")

    def validate_contact_name(self, value: str) -> str:
        clean = value.strip()
        if len(clean) < 2:
            raise serializers.ValidationError("Contact name must be at least 2 characters.")
        return clean

    def validate_phone_number(self, value: str) -> str:
        normalized = normalize_phone_number(value)
        user = self.context["request"].user
        qs = TrustedContact.objects.filter(user=user, phone_number=normalized)
        if self.instance is not None:
            qs = qs.exclude(pk=self.instance.pk)
        if qs.exists():
            raise serializers.ValidationError("You already have a trusted contact with this phone number.")
        return normalized

    def create(self, validated_data):
        user = self.context["request"].user
        with transaction.atomic():
            if validated_data.get("is_primary"):
                TrustedContact.objects.filter(user=user, is_primary=True).update(is_primary=False)
            return TrustedContact.objects.create(user=user, **validated_data)

    def update(self, instance, validated_data):
        with transaction.atomic():
            if validated_data.get("is_primary"):
                TrustedContact.objects.filter(user=instance.user, is_primary=True).exclude(
                    pk=instance.pk
                ).update(is_primary=False)
            for attr, val in validated_data.items():
                setattr(instance, attr, val)
            instance.save()
            return instance


class FamilySafeWordSerializer(serializers.Serializer):
    configured = serializers.BooleanField(read_only=True)
    is_enabled = serializers.BooleanField(default=True)
    verification_question = serializers.CharField(max_length=200)
    safe_word_answer = serializers.CharField(
        write_only=True,
        required=False,
        allow_blank=False,
        min_length=2,
        max_length=120,
    )
    has_answer = serializers.BooleanField(read_only=True)
    updated_at = serializers.DateTimeField(read_only=True, allow_null=True)

    def validate_verification_question(self, value: str) -> str:
        clean = value.strip()
        if len(clean) < 5:
            raise serializers.ValidationError("Verification question must be at least 5 characters.")
        return clean

    def save(self, **kwargs):
        user = self.context["request"].user
        existing = FamilySafeWord.objects.filter(user=user).first()
        question = self.validated_data["verification_question"]
        is_enabled = self.validated_data.get("is_enabled", True)
        raw_answer = self.validated_data.get("safe_word_answer")

        if existing is None and not raw_answer:
            raise serializers.ValidationError(
                {"safe_word_answer": ["A safe-word answer is required when configuring for the first time."]}
            )

        if existing is None:
            obj = FamilySafeWord.objects.create(
                user=user,
                verification_question=question,
                answer_hash=make_password(raw_answer.strip().lower()),
                is_enabled=is_enabled,
            )
        else:
            existing.verification_question = question
            existing.is_enabled = is_enabled
            if raw_answer:
                existing.answer_hash = make_password(raw_answer.strip().lower())
            existing.save()
            obj = existing
        return obj


class GuardianContactSummarySerializer(serializers.ModelSerializer):
    class Meta:
        model = TrustedContact
        fields = ("id", "contact_name", "phone_number", "relationship")


class GuardianAlertSettingSerializer(serializers.ModelSerializer):
    guardian_contact_detail = GuardianContactSummarySerializer(source="guardian_contact", read_only=True)
    phase_notice = serializers.SerializerMethodField(read_only=True)

    class Meta:
        model = GuardianAlertSetting
        fields = (
            "enabled",
            "guardian_contact",
            "guardian_contact_detail",
            "notification_method",
            "alert_threshold",
            "explicit_consent",
            "phase_notice",
            "updated_at",
        )
        read_only_fields = ("updated_at", "guardian_contact_detail", "phase_notice")

    def get_phase_notice(self, _obj) -> str:
        return (
            "Configuration only in Phase 2 Web App. No automatic live-call alerts or automated SMS "
            "messages are sent in this phase."
        )

    def validate_guardian_contact(self, contact):
        if contact is None:
            return None
        user = self.context["request"].user
        if contact.user_id != user.id:
            raise serializers.ValidationError("Selected guardian contact does not belong to your account.")
        return contact

    def validate(self, attrs):
        enabled = attrs.get("enabled", self.instance.enabled if self.instance else False)
        consent = attrs.get("explicit_consent", self.instance.explicit_consent if self.instance else False)
        contact = attrs.get("guardian_contact", self.instance.guardian_contact if self.instance else None)

        if enabled and not consent:
            raise serializers.ValidationError(
                {"explicit_consent": ["Explicit user consent is required to enable Guardian Alert Mode."]}
            )
        if enabled and contact is None:
            raise serializers.ValidationError(
                {"guardian_contact": ["Select a trusted contact before enabling Guardian Alert Mode."]}
            )
        return attrs


class TrustedBusinessNumberSerializer(serializers.ModelSerializer):
    trust_label = serializers.SerializerMethodField(read_only=True)

    class Meta:
        model = TrustedBusinessNumber
        fields = (
            "id",
            "business_name",
            "phone_number",
            "category",
            "notes",
            "is_active",
            "trust_label",
            "created_at",
            "updated_at",
        )
        read_only_fields = ("id", "trust_label", "created_at", "updated_at")

    def get_trust_label(self, _obj) -> str:
        return "Marked as trusted by you"

    def validate_business_name(self, value: str) -> str:
        clean = value.strip()
        if len(clean) < 2:
            raise serializers.ValidationError("Business name must be at least 2 characters.")
        return clean

    def validate_phone_number(self, value: str) -> str:
        normalized = normalize_phone_number(value)
        user = self.context["request"].user
        qs = TrustedBusinessNumber.objects.filter(user=user, phone_number=normalized)
        if self.instance is not None:
            qs = qs.exclude(pk=self.instance.pk)
        if qs.exists():
            raise serializers.ValidationError("This business phone number is already in your whitelist.")
        return normalized

    def create(self, validated_data):
        return TrustedBusinessNumber.objects.create(user=self.context["request"].user, **validated_data)


class FamilyMemberSerializer(serializers.ModelSerializer):
    username = serializers.CharField(source="user.username", read_only=True)

    class Meta:
        model = FamilyMember
        fields = ("id", "username", "role", "display_name", "joined_at")


class PairedDeviceSerializer(serializers.ModelSerializer):
    owner_username = serializers.CharField(source="user.username", read_only=True)

    class Meta:
        model = PairedDevice
        fields = (
            "id",
            "group",
            "owner_username",
            "device_id",
            "device_name",
            "platform",
            "public_fingerprint",
            "is_active",
            "paired_at",
            "revoked_at",
        )


class FamilyGroupSerializer(serializers.ModelSerializer):
    owner_username = serializers.CharField(source="owner.username", read_only=True)
    members = FamilyMemberSerializer(many=True, read_only=True)
    paired_devices = PairedDeviceSerializer(many=True, read_only=True)

    class Meta:
        model = FamilyGroup
        fields = ("id", "name", "owner_username", "members", "paired_devices", "created_at")
        read_only_fields = ("id", "owner_username", "members", "paired_devices", "created_at")

    def validate_name(self, value: str) -> str:
        clean = value.strip()
        if len(clean) < 2:
            raise serializers.ValidationError("Family group name must be at least 2 characters.")
        return clean


class FamilyInvitationSerializer(serializers.ModelSerializer):
    class Meta:
        model = FamilyInvitation
        fields = ("id", "group", "invitee_label", "intended_role", "status", "expires_at", "created_at")
        read_only_fields = ("id", "status", "created_at")


class PushSubscriptionSerializer(serializers.ModelSerializer):
    class Meta:
        model = PushNotificationSubscription
        fields = ("id", "device_id", "is_subscribed", "created_at", "updated_at")
        read_only_fields = ("id", "created_at", "updated_at")


class GuardianAlertEventSerializer(serializers.ModelSerializer):
    guardian_name = serializers.CharField(source="guardian_contact.contact_name", read_only=True, default="")

    class Meta:
        model = GuardianAlertEvent
        fields = (
            "id",
            "category",
            "delivery_method",
            "delivery_status",
            "retry_count",
            "summary_metadata_only",
            "error_detail",
            "guardian_contact",
            "guardian_name",
            "created_at",
            "updated_at",
        )
        read_only_fields = (
            "id",
            "delivery_status",
            "retry_count",
            "error_detail",
            "guardian_name",
            "created_at",
            "updated_at",
        )
