package com.voxaegis.app.presentation.liveprotection

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxaegis.app.core.notifications.AlertCategory
import com.voxaegis.app.core.notifications.SecurityAlertManager
import com.voxaegis.app.core.permissions.AppPermission
import com.voxaegis.app.core.permissions.PermissionManager
import com.voxaegis.app.core.permissions.PermissionStatusSnapshot
import com.voxaegis.app.core.model.ScreeningVerdict
import com.voxaegis.app.data.audio.AasistAudioPreprocessor
import com.voxaegis.app.data.audio.ExplicitMicSessionRecorder
import com.voxaegis.app.data.audio.DefaultAudioQualityAnalyzer
import com.voxaegis.app.domain.audio.VoiceSpoofDetector
import com.voxaegis.app.domain.model.AppSettings
import com.voxaegis.app.domain.model.AudioInspectionMetadata
import com.voxaegis.app.domain.model.CallScreeningEvent
import com.voxaegis.app.domain.repository.AppSettingsRepository
import com.voxaegis.app.domain.repository.CallScreeningRepository
import com.voxaegis.app.domain.repository.TrustedContactRepository
import com.voxaegis.app.domain.scam.CombinedRiskAssessment
import com.voxaegis.app.domain.scam.KeywordRiskEvaluator
import com.voxaegis.app.domain.scam.KeywordSpottingEngine
import com.voxaegis.app.domain.scam.KeywordSpottingResult
import com.voxaegis.app.core.model.SupportedAudioFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LiveProtectionUiState(
    val settings: AppSettings? = null,
    val micPermission: PermissionStatusSnapshot? = null,
    val notificationPermission: PermissionStatusSnapshot? = null,
    val callScreeningPermission: PermissionStatusSnapshot? = null,
    val recentEvents: List<CallScreeningEvent> = emptyList(),
    val registeredChannelCount: Int = 0,
    val transcriptInput: String = "",
    val keywordResult: KeywordSpottingResult? = null,
    val combinedRisk: CombinedRiskAssessment? = null,
    val isMicCheckRunning: Boolean = false,
    val micCheckSummary: String? = null,
    val feedbackMessage: String? = null,
    val androidVersionLabel: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    val pendingRationalePermission: AppPermission? = null
)

@HiltViewModel
class LiveProtectionViewModel @Inject constructor(
    private val appSettingsRepository: AppSettingsRepository,
    private val callScreeningRepository: CallScreeningRepository,
    private val trustedContactRepository: TrustedContactRepository,
    private val permissionManager: PermissionManager,
    private val alertManager: SecurityAlertManager,
    private val keywordSpottingEngine: KeywordSpottingEngine,
    private val keywordRiskEvaluator: KeywordRiskEvaluator,
    private val micRecorder: ExplicitMicSessionRecorder,
    private val voiceSpoofDetector: VoiceSpoofDetector,
    private val qualityAnalyzer: DefaultAudioQualityAnalyzer
) : ViewModel() {

    private val refreshTick = MutableStateFlow(0)
    private val _pendingRationale = MutableStateFlow<AppPermission?>(null)
    private val _transcriptInput = MutableStateFlow("")
    private val _keywordResult = MutableStateFlow<KeywordSpottingResult?>(null)
    private val _combinedRisk = MutableStateFlow<CombinedRiskAssessment?>(null)
    private val _isMicRunning = MutableStateFlow(false)
    private val _micSummary = MutableStateFlow<String?>(null)
    private val _feedback = MutableStateFlow<String?>(null)

    init {
        alertManager.ensureChannelsRegistered()
    }

    val uiState: StateFlow<LiveProtectionUiState> = combine(
        appSettingsRepository.observeSettings(),
        callScreeningRepository.observeRecentEvents(30),
        refreshTick,
        _pendingRationale,
        _transcriptInput,
        _keywordResult,
        _combinedRisk,
        _isMicRunning,
        _micSummary,
        _feedback
    ) { values ->
        val settings = values[0] as AppSettings?
        @Suppress("UNCHECKED_CAST")
        val events = values[1] as List<CallScreeningEvent>
        val pending = values[3] as AppPermission?
        val transcript = values[4] as String
        val kw = values[5] as KeywordSpottingResult?
        val risk = values[6] as CombinedRiskAssessment?
        val micRunning = values[7] as Boolean
        val micSummary = values[8] as String?
        val feedback = values[9] as String?

        val snapshots = permissionManager.getAllSnapshots().associateBy { it.permission }
        LiveProtectionUiState(
            settings = settings,
            micPermission = snapshots[AppPermission.MICROPHONE],
            notificationPermission = snapshots[AppPermission.NOTIFICATIONS],
            callScreeningPermission = snapshots[AppPermission.CALL_SCREENING],
            recentEvents = events,
            registeredChannelCount = alertManager.getRegisteredChannelIds().size,
            transcriptInput = transcript,
            keywordResult = kw,
            combinedRisk = risk,
            isMicCheckRunning = micRunning,
            micCheckSummary = micSummary,
            feedbackMessage = feedback,
            pendingRationalePermission = pending
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LiveProtectionUiState()
    )

    fun refreshPermissions() {
        refreshTick.value += 1
    }

    fun requestRationale(permission: AppPermission) {
        _pendingRationale.value = permission
    }

    fun dismissRationale() {
        _pendingRationale.value = null
    }

    fun setLiveAlertsPreference(enabled: Boolean) {
        val current = uiState.value.settings ?: return
        viewModelScope.launch {
            appSettingsRepository.updateSettings(
                notificationsEnabled = current.notificationsEnabled,
                localProcessingOnly = current.localProcessingOnly,
                autoCleanupAudio = current.autoCleanupAudio,
                liveCallAlertsEnabled = enabled
            )
            _feedback.value = if (enabled) {
                "Call screening alert readiness enabled."
            } else {
                "Call screening alerts paused."
            }
        }
    }

    fun sendTestSecurityNotification() {
        val enabled = uiState.value.settings?.notificationsEnabled != false
        val outcome = alertManager.dispatchAlert(
            category = AlertCategory.PROTECTION_STATUS,
            title = "VoxAegis Security Alert Test",
            body = "Caller screening alerts (${uiState.value.registeredChannelCount} channels) are configured.",
            notificationsEnabledByUser = enabled
        )
        _feedback.value = outcome.reason
    }

    fun updateTranscriptInput(text: String) {
        _transcriptInput.value = text
    }

    fun analyzeTranscriptPhrases() {
        val text = _transcriptInput.value.trim()
        if (text.isEmpty()) {
            _feedback.value = "Enter English, Tamil, or Tanglish speech text first."
            return
        }
        val kw = keywordSpottingEngine.analyzeTranscript(text)
        _keywordResult.value = kw
        val latestEvent = uiState.value.recentEvents.firstOrNull()
        val callerVerdict = latestEvent?.let {
            ScreeningVerdict.entries.firstOrNull { v -> v.name == it.screeningVerdict }
        }
        _combinedRisk.value = keywordRiskEvaluator.evaluate(
            callerVerdict = callerVerdict,
            callerExplanation = latestEvent?.explanation,
            spoofResult = null,
            audioQuality = null,
            keywordResult = kw
        )
    }

    fun runExplicitMicCheckSession() {
        if (_isMicRunning.value) return
        if (permissionManager.isGranted(AppPermission.MICROPHONE).not()) {
            requestRationale(AppPermission.MICROPHONE)
            return
        }
        viewModelScope.launch {
            _isMicRunning.value = true
            _micSummary.value = null
            _feedback.value = null
            val captureResult = micRecorder.recordSingleWindowIfPermitted()
            captureResult.fold(
                onSuccess = { decoded ->
                    val preprocessor = AasistAudioPreprocessor(qualityAnalyzer)
                    val meta = AudioInspectionMetadata(
                        uriString = "mic://explicit-session",
                        fileName = "live_mic_session.pcm",
                        sizeBytes = decoded.interleavedSamples.size * 2L,
                        detectedFormat = SupportedAudioFormat.WAV,
                        declaredMimeType = "audio/wav",
                        codecName = decoded.codecName,
                        durationSeconds = decoded.durationSeconds,
                        sampleRateHz = decoded.sampleRateHz,
                        channels = 1,
                        bitDepth = 16,
                        isReadable = true,
                        isValid = true,
                        validationMessage = "Explicit speakerphone check"
                    )
                    val pre = runCatching { preprocessor.preprocess(decoded, meta) }
                    pre.fold(
                        onSuccess = { p ->
                            val spoof = voiceSpoofDetector.detectSegments(p.segments)
                            val eval = keywordRiskEvaluator.evaluate(
                                callerVerdict = null,
                                callerExplanation = "Explicitly initiated ambient microphone check (not cellular call audio).",
                                spoofResult = spoof,
                                audioQuality = p.quality,
                                keywordResult = _keywordResult.value
                            )
                            _combinedRisk.value = eval
                            _micSummary.value = "${eval.overallRisk.displayName}: ${eval.explanation} (SNR ${"%.1f".format(p.quality.estimatedSnrDb)} dB, ${spoof.inferenceLatencyMs} ms)"
                        },
                        onFailure = { err ->
                            _micSummary.value = "Mic capture completed (${"%.1f".format(decoded.durationSeconds)}s) but quality check failed: ${err.message}"
                        }
                    )
                },
                onFailure = { exc ->
                    _feedback.value = exc.message ?: "Unable to capture explicit mic session."
                }
            )
            _isMicRunning.value = false
        }
    }

    fun toggleFlagEvent(event: CallScreeningEvent) {
        viewModelScope.launch {
            val nextFlag = !event.isManuallyFlagged
            val nextVerdict = if (nextFlag) ScreeningVerdict.MANUAL_FLAGGED.name else ScreeningVerdict.UNKNOWN_CALLER.name
            val nextExplanation = if (nextFlag) {
                "Manually marked for review by user."
            } else {
                "Unmarked from manual review; treated as unknown number."
            }
            callScreeningRepository.setManualFlagged(event.id, nextFlag, nextVerdict, nextExplanation)
            _feedback.value = if (nextFlag) "Flagged ${event.phoneNumber} for caution alerts." else "Cleared flag on ${event.phoneNumber}."
        }
    }

    fun trustScreenedNumber(event: CallScreeningEvent) {
        viewModelScope.launch {
            trustedContactRepository.addContact(
                name = "Trusted Caller (${event.phoneNumber.takeLast(4)})",
                phoneNumber = event.phoneNumber,
                relationship = "Verified Safe",
                isPrimary = false,
                isGuardian = false
            )
            callScreeningRepository.setManualFlagged(
                event.id,
                flagged = false,
                verdict = ScreeningVerdict.TRUSTED.name,
                explanation = "Added to Trusted Contacts from screening log."
            )
            _feedback.value = "Added ${event.phoneNumber} to Trusted Contacts."
        }
    }

    fun deleteScreeningEvent(eventId: Long) {
        viewModelScope.launch {
            callScreeningRepository.deleteEvent(eventId)
        }
    }

    fun dismissFeedback() {
        _feedback.value = null
    }
}
