package com.example.services

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.CapturedContextEvent
import com.example.data.MayaRuntimeStatus

/**
 * Listens for incoming WhatsApp message notifications when user grants Notification Access
 * and leaves Maya's kill switch off.
 */
class MayaNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        MayaServiceHub.setNotificationListenerActive(true)
    }

    override fun onListenerDisconnected() {
        MayaServiceHub.setNotificationListenerActive(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (MayaServiceHub.killSwitchActive.value) return
        if (sbn.packageName !in WHATSAPP_PACKAGES) return

        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        if (title.isEmpty() || text.isEmpty()) return
        if (text.equals("Checking for new messages", ignoreCase = true)) return

        val sourceLabel = if (sbn.packageName == PKG_WHATSAPP_BUSINESS) "WhatsApp Business" else "WhatsApp"
        MayaServiceHub.setRuntimeStatus(
            MayaRuntimeStatus.READING,
            "Notification from $title"
        )
        MayaServiceHub.publishCapturedEvent(
            CapturedContextEvent(
                sourceApp = sourceLabel,
                contactName = title,
                messageText = text,
                threadPreview = text.take(180),
            )
        )
    }

    companion object {
        private const val PKG_WHATSAPP = "com.whatsapp"
        private const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
        private val WHATSAPP_PACKAGES = setOf(PKG_WHATSAPP, PKG_WHATSAPP_BUSINESS)
    }
}
