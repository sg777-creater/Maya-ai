package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.MayaAiEngine
import com.example.data.AllowlistRule
import com.example.data.ApprovalMode
import com.example.data.GeneratedReplyBundle
import com.example.data.LogStatus
import com.example.data.MayaPreferencesStore
import com.example.data.MayaRepository
import com.example.data.MayaRuntimeStatus
import com.example.data.ReplyLanguage
import com.example.data.ReplyLog
import com.example.data.ReplyTone
import com.example.data.RuleType
import com.example.data.ThemeMode
import com.example.data.UserConfig
import com.example.services.MayaAccessibilityService
import com.example.services.MayaServiceHub
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface GenerationUiState {
    data object Idle : GenerationUiState
    data class Generating(val streamedChars: Int) : GenerationUiState
    data class Ready(val bundle: GeneratedReplyBundle, val logId: String?) : GenerationUiState
    data class Error(val message: String) : GenerationUiState
}

class MayaViewModel(
    private val repository: MayaRepository,
    private val aiEngine: MayaAiEngine,
    private val preferencesStore: MayaPreferencesStore,
    private val currentUserId: String,
    private val userDisplayName: String,
) : ViewModel() {

    val configState: StateFlow<DataUiState<UserConfig>> = repository.observeUserConfig(currentUserId)
        .map<UserConfig?, DataUiState<UserConfig>> { cfg ->
            val resolved = cfg ?: UserConfig(userId = currentUserId, displayName = userDisplayName)
            MayaServiceHub.setKillSwitch(resolved.killSwitchActive)
            MayaServiceHub.setConsents(
                accessibility = resolved.accessibilityConsentGranted,
                screenshot = resolved.screenshotConsentGranted
            )
            DataUiState.Success(resolved)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Failed observing UserConfig", root)
            emit(DataUiState.Error(root.message ?: "Unable to sync settings."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DataUiState.Loading
        )

    val rulesState: StateFlow<DataUiState<List<AllowlistRule>>> = repository.observeRules(currentUserId)
        .map<List<AllowlistRule>, DataUiState<List<AllowlistRule>>> { DataUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Failed observing rules", root)
            emit(DataUiState.Error(root.message ?: "Unable to sync automation rules."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DataUiState.Loading
        )

    val logsState: StateFlow<DataUiState<List<ReplyLog>>> = repository.observeReplyLogs(currentUserId)
        .map<List<ReplyLog>, DataUiState<List<ReplyLog>>> { logs ->
            val pending = logs.count { it.statusEnum == LogStatus.PENDING_APPROVAL }
            MayaServiceHub.setPendingApprovalCount(pending)
            DataUiState.Success(logs)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Failed observing reply logs", root)
            emit(DataUiState.Error(root.message ?: "Unable to sync reply logs."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DataUiState.Loading
        )

    val themeMode: StateFlow<ThemeMode> = preferencesStore.themeMode
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = ThemeMode.DARK
        )

    private val _generationState = MutableStateFlow<GenerationUiState>(GenerationUiState.Idle)
    val generationState: StateFlow<GenerationUiState> = _generationState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _cooldownRemainingSec = MutableStateFlow(0)
    val cooldownRemainingSec: StateFlow<Int> = _cooldownRemainingSec.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureDefaultConfig(currentUserId, userDisplayName)
                .onFailure { err ->
                    _bannerMessage.value = err.message ?: "Could not initialize Maya cloud profile."
                }
        }
        startCooldownTicker()
    }

    private fun startCooldownTicker() {
        viewModelScope.launch {
            while (true) {
                val cfg = (configState.value as? DataUiState.Success)?.data
                val cooldownMs = (cfg?.cooldownSeconds ?: 30L) * 1000L
                val lastSent = preferencesStore.lastAutoReplyMs.first()
                val elapsed = System.currentTimeMillis() - lastSent
                val remaining = if (lastSent > 0L && elapsed < cooldownMs) {
                    ((cooldownMs - elapsed + 999L) / 1000L).toInt()
                } else {
                    0
                }
                _cooldownRemainingSec.value = remaining
                delay(1000L)
            }
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesStore.setThemeMode(mode)
        }
    }

    fun updateConfig(updates: Map<String, Any>, successNotice: String? = null) {
        viewModelScope.launch {
            repository.updateConfigFields(currentUserId, updates)
                .onSuccess {
                    if (successNotice != null) _bannerMessage.value = successNotice
                }
                .onFailure { err ->
                    _bannerMessage.value = err.message ?: "Failed to update setting."
                }
        }
    }

    fun toggleKillSwitch(active: Boolean) {
        MayaServiceHub.setKillSwitch(active)
        updateConfig(
            updates = mapOf("killSwitchActive" to active),
            successNotice = if (active) "Kill switch armed — Maya paused" else "Maya resumed"
        )
    }

    fun setAutoReplyEnabled(enabled: Boolean) {
        updateConfig(mapOf("autoReplyEnabled" to enabled))
    }

    fun setApprovalMode(mode: ApprovalMode) {
        updateConfig(mapOf("approvalMode" to mode.name))
    }

    fun setPreferredLanguage(language: ReplyLanguage) {
        updateConfig(mapOf("preferredLanguage" to language.name))
    }

    fun setTone(tone: ReplyTone) {
        updateConfig(mapOf("tone" to tone.name))
    }

    fun setCooldownSeconds(seconds: Long) {
        updateConfig(mapOf("cooldownSeconds" to seconds.coerceIn(5L, 3600L)))
    }

    fun setConsents(accessibility: Boolean? = null, screenshot: Boolean? = null) {
        val updates = mutableMapOf<String, Any>()
        if (accessibility != null) updates["accessibilityConsentGranted"] = accessibility
        if (screenshot != null) updates["screenshotConsentGranted"] = screenshot
        if (updates.isNotEmpty()) updateConfig(updates)
    }

    fun addRule(ruleType: RuleType, value: String, customPersona: String) {
        val clean = value.trim()
        if (clean.isEmpty()) {
            _bannerMessage.value = "Enter a contact name or trigger keyword."
            return
        }
        viewModelScope.launch {
            repository.addRule(currentUserId, ruleType, clean, customPersona)
                .onSuccess {
                    syncLegacyAllowlists()
                    _bannerMessage.value = "Added ${ruleType.label.lowercase()} rule: $clean"
                }
                .onFailure { err ->
                    _bannerMessage.value = err.message ?: "Could not save rule."
                }
        }
    }

    fun toggleRule(ruleId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleRule(currentUserId, ruleId, enabled)
                .onFailure { err -> _bannerMessage.value = err.message ?: "Could not toggle rule." }
        }
    }

    fun deleteRule(ruleId: String) {
        viewModelScope.launch {
            repository.deleteRule(currentUserId, ruleId)
                .onSuccess { syncLegacyAllowlists() }
                .onFailure { err -> _bannerMessage.value = err.message ?: "Could not delete rule." }
        }
    }

    private fun syncLegacyAllowlists() {
        val currentRules = (rulesState.value as? DataUiState.Success)?.data ?: return
        val contacts = currentRules
            .filter { it.enabled && it.typeEnum == RuleType.CONTACT }
            .map { it.value.take(80) }
            .distinct()
            .take(50)
        val keywords = currentRules
            .filter { it.enabled && it.typeEnum == RuleType.KEYWORD }
            .map { it.value.take(80) }
            .distinct()
            .take(50)
        viewModelScope.launch {
            repository.updateConfigFields(
                currentUserId,
                mapOf(
                    "allowedContacts" to contacts,
                    "allowedKeywords" to keywords
                )
            )
        }
    }

    fun generateSmartReplies(
        contactName: String,
        sourceApp: String,
        incomingMessage: String,
        language: ReplyLanguage,
        tone: ReplyTone,
        screenshot: Bitmap?,
    ) {
        val cfg = (configState.value as? DataUiState.Success)?.data
        if (cfg?.killSwitchActive == true) {
            _generationState.value = GenerationUiState.Error(
                "Kill switch is active. Disarm it before generating automated replies."
            )
            return
        }
        if (incomingMessage.isBlank() && screenshot == null) {
            _generationState.value = GenerationUiState.Error(
                "Paste a message thread or attach a screenshot first."
            )
            return
        }

        // Match per-contact / keyword persona hint if present
        val rules = (rulesState.value as? DataUiState.Success)?.data.orEmpty()
        val matchedRule = rules.firstOrNull { rule ->
            rule.enabled && (
                (rule.typeEnum == RuleType.CONTACT &&
                    contactName.contains(rule.value, ignoreCase = true)) ||
                    (rule.typeEnum == RuleType.KEYWORD &&
                        incomingMessage.contains(rule.value, ignoreCase = true))
                )
        }

        viewModelScope.launch {
            _generationState.value = GenerationUiState.Generating(0)
            MayaServiceHub.setRuntimeStatus(
                MayaRuntimeStatus.DRAFTING,
                "Drafting ${language.label} reply for ${contactName.ifBlank { "chat" }}…"
            )

            val result = aiEngine.generateReplies(
                contactName = contactName,
                messageText = incomingMessage,
                sourceApp = sourceApp,
                preferredLanguage = language,
                tone = tone,
                customPersona = matchedRule?.customPersona.orEmpty(),
                screenshot = screenshot,
                onStreamProgress = { chars ->
                    _generationState.value = GenerationUiState.Generating(chars)
                }
            )

            result.onSuccess { bundle ->
                val isCooldownBlocked = cfg?.approvalModeEnum == ApprovalMode.AUTO_SEND_ALLOWLIST &&
                    _cooldownRemainingSec.value > 0
                val initialStatus = when {
                    isCooldownBlocked -> LogStatus.BLOCKED_COOLDOWN
                    cfg?.approvalModeEnum == ApprovalMode.DRAFT_ONLY -> LogStatus.DRAFT
                    else -> LogStatus.PENDING_APPROVAL
                }

                val logResult = repository.createReplyLog(
                    userId = currentUserId,
                    sourceApp = sourceApp,
                    contactName = contactName.ifBlank { "Chat Contact" },
                    incomingMessage = incomingMessage.ifBlank { "(Screenshot analysis)" },
                    suggestedReplies = bundle.replies,
                    selectedReply = bundle.replies.firstOrNull().orEmpty(),
                    language = bundle.detectedLanguage,
                    status = initialStatus,
                    hasScreenshot = screenshot != null,
                    modelUsed = bundle.modelUsed,
                    confidence = bundle.confidence,
                    reasoning = bundle.reasoning.ifBlank { bundle.summary },
                )

                val statusLabel = when (initialStatus) {
                    LogStatus.BLOCKED_COOLDOWN -> MayaRuntimeStatus.COOLDOWN
                    LogStatus.DRAFT -> MayaRuntimeStatus.IDLE
                    else -> MayaRuntimeStatus.WAITING_APPROVAL
                }
                MayaServiceHub.setRuntimeStatus(
                    statusLabel,
                    if (initialStatus == LogStatus.BLOCKED_COOLDOWN) {
                        "Cooldown active (${_cooldownRemainingSec.value}s left)"
                    } else {
                        "3 drafts ready for review"
                    }
                )
                _generationState.value = GenerationUiState.Ready(
                    bundle = bundle,
                    logId = logResult.getOrNull()
                )
            }.onFailure { err ->
                MayaServiceHub.setRuntimeStatus(MayaRuntimeStatus.IDLE, "Draft failed")
                _generationState.value = GenerationUiState.Error(
                    err.localizedMessage ?: "Gemini could not draft replies right now."
                )
            }
        }
    }

    fun approveOrSendReply(
        logId: String?,
        replyText: String,
        markSent: Boolean,
        insertIntoWhatsApp: Boolean = false,
    ) {
        if (replyText.isBlank()) return
        viewModelScope.launch {
            if (insertIntoWhatsApp) {
                val inserted = MayaAccessibilityService.current()?.draftReplyIntoActiveInput(replyText) == true
                if (!inserted) {
                    _bannerMessage.value = "Open a WhatsApp chat with Accessibility enabled to auto-fill, or tap Copy."
                } else {
                    _bannerMessage.value = "Draft inserted into active WhatsApp input."
                }
            }
            if (!logId.isNullOrBlank()) {
                val status = if (markSent) LogStatus.SENT else LogStatus.APPROVED
                repository.updateReplyLog(currentUserId, logId, replyText, status)
                    .onSuccess {
                        if (markSent) {
                            preferencesStore.recordAutoReplySent(System.currentTimeMillis())
                            MayaServiceHub.setRuntimeStatus(MayaRuntimeStatus.IDLE, "Reply logged as sent")
                            _bannerMessage.value = "Reply marked sent — cooldown started."
                        } else {
                            _bannerMessage.value = "Reply approved."
                        }
                    }
                    .onFailure { err ->
                        _bannerMessage.value = err.message ?: "Failed to update reply status."
                    }
            }
        }
    }

    fun updateLogStatus(logId: String, selectedReply: String, status: LogStatus) {
        viewModelScope.launch {
            repository.updateReplyLog(currentUserId, logId, selectedReply, status)
                .onSuccess {
                    if (status == LogStatus.SENT) {
                        preferencesStore.recordAutoReplySent(System.currentTimeMillis())
                    }
                }
                .onFailure { err ->
                    _bannerMessage.value = err.message ?: "Could not update log."
                }
        }
    }

    fun deleteLog(logId: String) {
        viewModelScope.launch {
            repository.deleteReplyLog(currentUserId, logId)
                .onFailure { err ->
                    _bannerMessage.value = err.message ?: "Could not delete log."
                }
        }
    }

    fun resetGeneration() {
        _generationState.value = GenerationUiState.Idle
    }

    companion object {
        private const val TAG = "MayaViewModel"
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
