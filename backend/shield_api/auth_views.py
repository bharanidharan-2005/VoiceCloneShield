"""Authentication & User Profile views using djangorestframework-simplejwt + HttpOnly refresh cookies."""

from __future__ import annotations

from django.conf import settings as django_settings
from django.contrib.auth import authenticate, get_user_model
from drf_spectacular.utils import extend_schema
from rest_framework import status
from rest_framework.permissions import AllowAny, IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView
from rest_framework_simplejwt.exceptions import TokenError
from rest_framework_simplejwt.tokens import RefreshToken

from shield_api.permissions import HasValidAPIKey, SlidingWindowRateLimitPermission
from shield_api.serializers import LoginSerializer, RegisterSerializer, UserProfileSerializer

User = get_user_model()


def _set_refresh_cookie(response: Response, refresh_token: str) -> None:
    response.set_cookie(
        key=django_settings.REFRESH_COOKIE_NAME,
        value=refresh_token,
        max_age=django_settings.REFRESH_COOKIE_MAX_AGE,
        path=django_settings.REFRESH_COOKIE_PATH,
        httponly=True,
        secure=django_settings.REFRESH_COOKIE_SECURE,
        samesite=django_settings.REFRESH_COOKIE_SAMESITE,
    )


def _clear_refresh_cookie(response: Response) -> None:
    response.delete_cookie(
        key=django_settings.REFRESH_COOKIE_NAME,
        path=django_settings.REFRESH_COOKIE_PATH,
        samesite=django_settings.REFRESH_COOKIE_SAMESITE,
    )


class RegisterView(APIView):
    """Register a new user account and issue JWT access + HttpOnly refresh cookie."""

    permission_classes = [AllowAny, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="Register new user account", request=RegisterSerializer)
    def post(self, request):
        serializer = RegisterSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        user = serializer.save()

        refresh = RefreshToken.for_user(user)
        resp = Response(
            {
                "access": str(refresh.access_token),
                "user": UserProfileSerializer(user).data,
            },
            status=status.HTTP_201_CREATED,
        )
        _set_refresh_cookie(resp, str(refresh))
        return resp


class LoginView(APIView):
    """Authenticate by username or email and issue JWT access + HttpOnly refresh cookie."""

    permission_classes = [AllowAny, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="Login with username or email", request=LoginSerializer)
    def post(self, request):
        serializer = LoginSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        identifier = serializer.validated_data["identifier"].strip()
        password = serializer.validated_data["password"]

        # Resolve email -> username safely before authenticate()
        username_to_auth = identifier
        if "@" in identifier:
            matched = User.objects.filter(email__iexact=identifier).only("username").first()
            if matched:
                username_to_auth = matched.username

        user = authenticate(request=request, username=username_to_auth, password=password)
        if user is None or not user.is_active:
            return Response(
                {"detail": "Invalid username/email or password."},
                status=status.HTTP_401_UNAUTHORIZED,
            )

        refresh = RefreshToken.for_user(user)
        resp = Response(
            {
                "access": str(refresh.access_token),
                "user": UserProfileSerializer(user).data,
            },
            status=status.HTTP_200_OK,
        )
        _set_refresh_cookie(resp, str(refresh))
        return resp


class TokenRefreshView(APIView):
    """Rotate refresh token from HttpOnly cookie (or JSON fallback) and issue a new access token."""

    permission_classes = [AllowAny, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="Refresh JWT access token")
    def post(self, request):
        raw_refresh = request.COOKIES.get(django_settings.REFRESH_COOKIE_NAME) or request.data.get("refresh")
        if not raw_refresh:
            return Response(
                {"detail": "Refresh token missing or session expired."},
                status=status.HTTP_401_UNAUTHORIZED,
            )

        try:
            old_token = RefreshToken(raw_refresh)
            user_id = old_token.get("user_id")
            user = User.objects.filter(id=user_id, is_active=True).first()
            if user is None:
                return Response({"detail": "Account not found or inactive."}, status=status.HTTP_401_UNAUTHORIZED)

            # Rotate & blacklist old refresh token
            try:
                old_token.blacklist()
            except AttributeError:
                pass
            new_refresh = RefreshToken.for_user(user)

            resp = Response(
                {
                    "access": str(new_refresh.access_token),
                    "user": UserProfileSerializer(user).data,
                },
                status=status.HTTP_200_OK,
            )
            _set_refresh_cookie(resp, str(new_refresh))
            return resp
        except TokenError:
            resp = Response(
                {"detail": "Invalid or expired refresh token."},
                status=status.HTTP_401_UNAUTHORIZED,
            )
            _clear_refresh_cookie(resp)
            return resp


class LogoutView(APIView):
    """Invalidate refresh token via blacklist and clear HttpOnly refresh cookie."""

    permission_classes = [AllowAny, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="Logout and blacklist refresh token")
    def post(self, request):
        raw_refresh = request.COOKIES.get(django_settings.REFRESH_COOKIE_NAME) or request.data.get("refresh")
        if raw_refresh:
            try:
                token = RefreshToken(raw_refresh)
                token.blacklist()
            except TokenError:
                pass

        resp = Response({"detail": "Logged out successfully."}, status=status.HTTP_200_OK)
        _clear_refresh_cookie(resp)
        return resp


class ProfileView(APIView):
    """Retrieve or update the authenticated user's profile."""

    permission_classes = [IsAuthenticated, HasValidAPIKey, SlidingWindowRateLimitPermission]

    @extend_schema(summary="Get authenticated user profile", responses=UserProfileSerializer)
    def get(self, request):
        return Response(UserProfileSerializer(request.user).data, status=status.HTTP_200_OK)

    @extend_schema(summary="Update authenticated user profile", request=UserProfileSerializer)
    def patch(self, request):
        serializer = UserProfileSerializer(request.user, data=request.data, partial=True)
        serializer.is_valid(raise_exception=True)
        serializer.save()
        return Response(serializer.data, status=status.HTTP_200_OK)
