package com.voxaegis.app.core.notifications

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.voxaegis.app.MainActivity
import com.voxaegis.app.R
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.core.permissions.PermissionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class AlertCategory(
    val channelId: String,
    val channelName: String,
    val description: String,
    val importance: Int,
    val vibrationPatternMs: LongArray?
) {
    SUSPICIOUS_CALLER(
        channelId = "voxaegis_suspicious_caller",
        channelName = "Suspicious Caller Alert",
        description = "High-priority alerts when a manually flagged or suspicious caller number is screened.",
        importance = NotificationManager.IMPORTANCE_HIGH,
        vibrationPatternMs = longArrayOf(0, 220, 110, 220, 110, 320)
    ),
    UNKNOWN_CALLER(
        channelId = "voxaegis_unknown_caller",
        channelName = "Unknown Caller Alert",
        description = "Contextual alerts when an unsaved or unidentified number calls.",
        importance = NotificationManager.IMPORTANCE_DEFAULT,
        vibrationPatternMs = longArrayOf(0, 140, 80, 140)
    ),
    SCAM_LANGUAGE(
        channelId = "voxaegis_scam_language",
        channelName = "Potential Scam Language Alert",
        description = "Alerts triggered when multi-factor scam coercion phrases are detected in supported transcripts.",
        importance = NotificationManager.IMPORTANCE_HIGH,
        vibrationPatternMs = longArrayOf(0, 200, 100, 200)
    ),
    VOICE_ANALYSIS_WARNING(
        channelId = "voxaegis_voice_warning",
        channelName = "Voice Analysis Warning",
        description = "Warnings when on-device AI anti-spoofing detects spoof-suspicious acoustic patterns.",
        importance = NotificationManager.IMPORTANCE_HIGH,
        vibrationPatternMs = longArrayOf(0, 240, 120, 240)
    ),
    FAMILY_SAFETY(
        channelId = "voxaegis_family_safety",
        channelName = "Family Safety Alert",
        description = "Family verification reminders and safe-word callback prompts.",
        importance = NotificationManager.IMPORTANCE_HIGH,
        vibrationPatternMs = longArrayOf(0, 280, 120, 280)
    ),
    PROTECTION_STATUS(
        channelId = "voxaegis_protection_status",
        channelName = "Protection Status Notification",
        description = "Low-priority informational status about VoxAegis screening readiness.",
        importance = NotificationManager.IMPORTANCE_LOW,
        vibrationPatternMs = null
    )
}

data class AlertDispatchResult(
    val posted: Boolean,
    val vibrated: Boolean,
    val category: AlertCategory,
    val reason: String
)

@Singleton
class SecurityAlertManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissionManager: PermissionManager
) {

    fun ensureChannelsRegistered() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = AlertCategory.entries.map { cat ->
            NotificationChannel(cat.channelId, cat.channelName, cat.importance).apply {
                description = cat.description
                if (cat.vibrationPatternMs != null) {
                    enableVibration(true)
                    vibrationPattern = cat.vibrationPatternMs
                } else {
                    enableVibration(false)
                }
            }
        }
        manager.createNotificationChannels(channels)
    }

    fun getRegisteredChannelIds(): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return AlertCategory.entries.map { it.channelId }
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return emptyList()
        return manager.notificationChannels.map { it.id }
    }

    @SuppressLint("MissingPermission")
    fun dispatchAlert(
        category: AlertCategory,
        title: String,
        body: String,
        notificationsEnabledByUser: Boolean,
        triggerHaptic: Boolean = true,
        notificationId: Int = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
    ): AlertDispatchResult {
        ensureChannelsRegistered()

        if (!notificationsEnabledByUser) {
            return AlertDispatchResult(
                posted = false,
                vibrated = false,
                category = category,
                reason = "Notifications are disabled in VoxAegis Settings."
            )
        }

        if (!permissionManager.isGranted(AppPermission.NOTIFICATIONS)) {
            return AlertDispatchResult(
                posted = false,
                vibrated = false,
                category = category,
                reason = "POST_NOTIFICATIONS runtime permission is not granted."
            )
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            category.ordinal,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val priority = when (category.importance) {
            NotificationManager.IMPORTANCE_HIGH -> NotificationCompat.PRIORITY_HIGH
            NotificationManager.IMPORTANCE_LOW -> NotificationCompat.PRIORITY_LOW
            else -> NotificationCompat.PRIORITY_DEFAULT
        }

        val notification = NotificationCompat.Builder(context, category.channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Review in VoxAegis", pendingIntent)
            .build()

        val posted = runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)

        val vibrated = if (posted && triggerHaptic && category.vibrationPatternMs != null) {
            vibratePattern(category.vibrationPatternMs)
        } else {
            false
        }

        return AlertDispatchResult(
            posted = posted,
            vibrated = vibrated,
            category = category,
            reason = if (posted) "Dispatched to ${category.channelName}." else "Failed to post notification."
        )
    }

    @SuppressLint("MissingPermission")
    fun vibratePattern(patternMs: LongArray): Boolean {
        return runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null || !vibrator.hasVibrator()) return@runCatching false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(patternMs, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(patternMs, -1)
            }
            true
        }.getOrDefault(false)
    }
}
