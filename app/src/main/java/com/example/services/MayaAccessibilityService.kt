package com.example.services

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.CapturedContextEvent
import com.example.data.MayaRuntimeStatus
import java.lang.ref.WeakReference

/**
 * Consent-gated AccessibilityService scoped exclusively to WhatsApp and WhatsApp Business.
 * Never reads passwords, banking apps, or other packages, and halts immediately when the
 * kill switch is active or in-app consent is revoked.
 */
class MayaAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        MayaServiceHub.setAccessibilityActive(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (MayaServiceHub.killSwitchActive.value || !MayaServiceHub.accessibilityConsent.value) {
            return
        }
        val pkg = event.packageName?.toString() ?: return
        if (pkg !in ALLOWED_PACKAGES) return

        val root = rootInActiveWindow ?: return
        try {
            val extractedLines = mutableListOf<String>()
            collectVisibleText(root, extractedLines, maxLines = 18)
            if (extractedLines.isEmpty()) return

            val contactGuess = extractedLines.firstOrNull { it.length in 2..40 && !it.contains(":") }
                ?: "WhatsApp Contact"
            val latestLines = extractedLines.takeLast(6).joinToString("\n")
            val sourceLabel = if (pkg == PKG_WHATSAPP_BUSINESS) "WhatsApp Business" else "WhatsApp"

            MayaServiceHub.setRuntimeStatus(
                MayaRuntimeStatus.READING,
                "Captured context from $contactGuess"
            )
            MayaServiceHub.publishCapturedEvent(
                CapturedContextEvent(
                    sourceApp = sourceLabel,
                    contactName = contactGuess,
                    messageText = latestLines,
                    threadPreview = extractedLines.joinToString(" • ").take(240),
                )
            )
        } finally {
            root.recycle()
        }
    }

    override fun onInterrupt() {
        MayaServiceHub.setRuntimeStatus(MayaRuntimeStatus.IDLE, "Context reader interrupted")
    }

    override fun onDestroy() {
        MayaServiceHub.setAccessibilityActive(false)
        instanceRef = null
        super.onDestroy()
    }

    private fun collectVisibleText(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        maxLines: Int,
    ) {
        if (node == null || out.size >= maxLines) return
        if (node.isPassword) return

        val text = node.text?.toString()?.trim()
        if (!text.isNullOrEmpty() && text.length > 1 && text !in NOISE_TOKENS) {
            if (out.lastOrNull() != text) {
                out.add(text)
            }
        }
        for (i in 0 until node.childCount) {
            if (out.size >= maxLines) break
            val child = node.getChild(i)
            collectVisibleText(child, out, maxLines)
            child?.recycle()
        }
    }

    fun draftReplyIntoActiveInput(replyText: String): Boolean {
        if (MayaServiceHub.killSwitchActive.value) return false
        val root = rootInActiveWindow ?: return false
        return try {
            val editable = findEditableNode(root) ?: return false
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, replyText)
            }
            editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } finally {
            root.recycle()
        }
    }

    private fun findEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && !node.isPassword) return node
        for (i in 0 until node.childCount) {
            val found = findEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    companion object {
        private const val PKG_WHATSAPP = "com.whatsapp"
        private const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
        private val ALLOWED_PACKAGES = setOf(PKG_WHATSAPP, PKG_WHATSAPP_BUSINESS)
        private val NOISE_TOKENS = setOf("Type a message", "Message", "Online", "typing...")

        @Volatile
        private var instanceRef: WeakReference<MayaAccessibilityService>? = null

        fun current(): MayaAccessibilityService? = instanceRef?.get()
    }
}
