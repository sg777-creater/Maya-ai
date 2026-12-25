package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ReplyLanguage(val label: String, val hint: String) {
    HINGLISH("Hinglish", "Natural Hindi + English mix in Latin script"),
    HINDI("Hindi", "Devanagari script natural Hindi"),
    ENGLISH("English", "Crisp natural English"),
    AUTO_DETECT("Auto", "Match the sender's language"),
}

enum class ApprovalMode(val label: String, val description: String) {
    REVIEW_FIRST("Review first", "Draft & wait for your tap before sending"),
    AUTO_SEND_ALLOWLIST("Auto (allowlist)", "Auto-send only for allowlisted contacts or keywords"),
    DRAFT_ONLY("Draft only", "Never send automatically; copy/preview drafts only"),
}

enum class ReplyTone(val label: String) {
    FRIENDLY("Friendly"),
    CASUAL("Casual"),
    PROFESSIONAL("Professional"),
    CONCISE("Concise"),
}

enum class RuleType(val label: String) {
    CONTACT("Contact"),
    KEYWORD("Keyword"),
}

enum class LogStatus(val label: String) {
    PENDING_APPROVAL("Pending"),
    APPROVED("Approved"),
    SENT("Sent"),
    DISMISSED("Dismissed"),
    BLOCKED_COOLDOWN("Cooldown"),
    DRAFT("Draft"),
}

enum class MayaRuntimeStatus(val label: String) {
    IDLE("Standing by"),
    READING("Reading context"),
    DRAFTING("Drafting reply"),
    WAITING_APPROVAL("Waiting for approval"),
    COOLDOWN("Cooldown active"),
    PAUSED("Paused"),
}

inline fun <reified T : Enum<T>> safeEnumValueOf(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: default

@Keep
@IgnoreExtraProperties
data class UserConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val autoReplyEnabled: Boolean = false,
    val approvalMode: String = ApprovalMode.REVIEW_FIRST.name,
    val preferredLanguage: String = ReplyLanguage.HINGLISH.name,
    val tone: String = ReplyTone.FRIENDLY.name,
    val cooldownSeconds: Long = 30L,
    val killSwitchActive: Boolean = false,
    val overlayEnabled: Boolean = false,
    val accessibilityConsentGranted: Boolean = false,
    val screenshotConsentGranted: Boolean = false,
    val allowedContacts: List<String> = emptyList(),
    val allowedKeywords: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val languageEnum: ReplyLanguage
        get() = safeEnumValueOf(preferredLanguage, ReplyLanguage.HINGLISH)

    val approvalModeEnum: ApprovalMode
        get() = safeEnumValueOf(approvalMode, ApprovalMode.REVIEW_FIRST)

    val toneEnum: ReplyTone
        get() = safeEnumValueOf(tone, ReplyTone.FRIENDLY)
}

@Keep
@IgnoreExtraProperties
data class AllowlistRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ruleType: String = RuleType.CONTACT.name,
    val value: String = "",
    val customPersona: String = "",
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val typeEnum: RuleType
        get() = safeEnumValueOf(ruleType, RuleType.CONTACT)
}

@Keep
@IgnoreExtraProperties
data class ReplyLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceApp: String = "WhatsApp",
    val contactName: String = "",
    val incomingMessage: String = "",
    val suggestedReplies: List<String> = emptyList(),
    val selectedReply: String = "",
    val language: String = ReplyLanguage.HINGLISH.name,
    val status: String = LogStatus.PENDING_APPROVAL.name,
    val hasScreenshot: Boolean = false,
    val modelUsed: String = "gemini-4-hydrogen",
    val confidence: Double = 0.0,
    val reasoning: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val languageEnum: ReplyLanguage
        get() = safeEnumValueOf(language, ReplyLanguage.HINGLISH)

    val statusEnum: LogStatus
        get() = safeEnumValueOf(status, LogStatus.PENDING_APPROVAL)
}

data class CapturedContextEvent(
    val sourceApp: String,
    val contactName: String,
    val messageText: String,
    val threadPreview: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
)

data class GeneratedReplyBundle(
    val detectedLanguage: ReplyLanguage,
    val summary: String,
    val reasoning: String,
    val confidence: Double,
    val replies: List<String>,
    val modelUsed: String,
)
