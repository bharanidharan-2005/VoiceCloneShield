package com.voxaegis.app.core.permissions

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class AppPermission(
    val manifestPermission: String?,
    val title: String,
    val description: String,
    val rationale: String,
    val isRequiredAtLaunch: Boolean = false
) {
    MICROPHONE(
        manifestPermission = Manifest.permission.RECORD_AUDIO,
        title = "Microphone Access",
        description = "Used only when you manually test audio input or run an explicit live session.",
        rationale = "VoxAegis never records in the background. Microphone access is only activated when you explicitly tap a live analysis or voice check control."
    ),
    NOTIFICATIONS(
        manifestPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.POST_NOTIFICATIONS
        } else {
            null
        },
        title = "Security Notifications",
        description = "Displays alerts when you request notifications for completed scans or reminders.",
        rationale = "Allow notifications so VoxAegis can alert you cleanly when an initiated audio scan finishes or requires your review."
    ),
    CONTACTS(
        manifestPermission = Manifest.permission.READ_CONTACTS,
        title = "Contacts Access (Optional)",
        description = "Optional convenience to import phone numbers when adding a Trusted Contact.",
        rationale = "You can always enter Trusted Contacts manually without granting Contacts access. VoxAegis never uploads your address book."
    ),
    CALL_SCREENING(
        manifestPermission = null,
        title = "Call Screening Role",
        description = "Allows Android to identify incoming caller numbers prior to answering (API 29+).",
        rationale = "When enabled in future phases, Android's CallScreeningService receives caller metadata only. Ordinary third-party apps still cannot access raw cellular call audio."
    )
}

data class PermissionStatusSnapshot(
    val permission: AppPermission,
    val isGranted: Boolean,
    val isSupportedOnDevice: Boolean
)

@Singleton
class PermissionManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun isGranted(permission: AppPermission): Boolean {
        return when (permission) {
            AppPermission.MICROPHONE -> hasManifestPermission(Manifest.permission.RECORD_AUDIO)
            AppPermission.CONTACTS -> hasManifestPermission(Manifest.permission.READ_CONTACTS)
            AppPermission.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    hasManifestPermission(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    true
                }
            }
            AppPermission.CALL_SCREENING -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val roleManager = context.getSystemService(RoleManager::class.java)
                    roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
                } else {
                    false
                }
            }
        }
    }

    fun isSupportedOnDevice(permission: AppPermission): Boolean {
        return when (permission) {
            AppPermission.CALL_SCREENING -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val roleManager = context.getSystemService(RoleManager::class.java)
                    roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true
                } else {
                    false
                }
            }
            else -> true
        }
    }

    fun getAllSnapshots(): List<PermissionStatusSnapshot> {
        return AppPermission.entries.map { perm ->
            PermissionStatusSnapshot(
                permission = perm,
                isGranted = isGranted(perm),
                isSupportedOnDevice = isSupportedOnDevice(perm)
            )
        }
    }

    private fun hasManifestPermission(permissionName: String): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            permissionName
        ) == PackageManager.PERMISSION_GRANTED
    }
}
