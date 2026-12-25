package com.example.services

import android.graphics.Bitmap
import com.example.data.CapturedContextEvent
import com.example.data.MayaRuntimeStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-local reactive bridge connecting Android system services (AccessibilityService,
 * NotificationListenerService, Overlay/MediaProjection Service) with the Compose UI.
 */
object MayaServiceHub {

    private val _runtimeStatus = MutableStateFlow(MayaRuntimeStatus.IDLE)
    val runtimeStatus: StateFlow<MayaRuntimeStatus> = _runtimeStatus.asStateFlow()

    private val _statusDetail = MutableStateFlow("Ready to read context on your command")
    val statusDetail: StateFlow<String> = _statusDetail.asStateFlow()

    private val _lastCapturedEvent = MutableStateFlow<CapturedContextEvent?>(null)
    val lastCapturedEvent: StateFlow<CapturedContextEvent?> = _lastCapturedEvent.asStateFlow()

    private val _latestScreenshot = MutableStateFlow<Bitmap?>(null)
    val latestScreenshot: StateFlow<Bitmap?> = _latestScreenshot.asStateFlow()

    private val _isAccessibilityActive = MutableStateFlow(false)
    val isAccessibilityActive: StateFlow<Boolean> = _isAccessibilityActive.asStateFlow()

    private val _isNotificationListenerActive = MutableStateFlow(false)
    val isNotificationListenerActive: StateFlow<Boolean> = _isNotificationListenerActive.asStateFlow()

    private val _isOverlayActive = MutableStateFlow(false)
    val isOverlayActive: StateFlow<Boolean> = _isOverlayActive.asStateFlow()

    private val _killSwitchActive = MutableStateFlow(false)
    val killSwitchActive: StateFlow<Boolean> = _killSwitchActive.asStateFlow()

    private val _accessibilityConsent = MutableStateFlow(false)
    val accessibilityConsent: StateFlow<Boolean> = _accessibilityConsent.asStateFlow()

    private val _screenshotConsent = MutableStateFlow(false)
    val screenshotConsent: StateFlow<Boolean> = _screenshotConsent.asStateFlow()

    private val _pendingApprovalCount = MutableStateFlow(0)
    val pendingApprovalCount: StateFlow<Int> = _pendingApprovalCount.asStateFlow()

    fun setRuntimeStatus(status: MayaRuntimeStatus, detail: String) {
        _runtimeStatus.value = status
        _statusDetail.value = detail
    }

    fun setKillSwitch(active: Boolean) {
        _killSwitchActive.value = active
        if (active) {
            setRuntimeStatus(MayaRuntimeStatus.PAUSED, "Kill switch active — automation paused")
        } else if (_runtimeStatus.value == MayaRuntimeStatus.PAUSED) {
            setRuntimeStatus(MayaRuntimeStatus.IDLE, "Standing by")
        }
    }

    fun setConsents(accessibility: Boolean, screenshot: Boolean) {
        _accessibilityConsent.value = accessibility
        _screenshotConsent.value = screenshot
    }

    fun setAccessibilityActive(active: Boolean) {
        _isAccessibilityActive.value = active
    }

    fun setNotificationListenerActive(active: Boolean) {
        _isNotificationListenerActive.value = active
    }

    fun setOverlayActive(active: Boolean) {
        _isOverlayActive.value = active
    }

    fun setPendingApprovalCount(count: Int) {
        _pendingApprovalCount.value = count
    }

    fun publishCapturedEvent(event: CapturedContextEvent) {
        if (_killSwitchActive.value) return
        _lastCapturedEvent.value = event
    }

    fun setCapturedScreenshot(bitmap: Bitmap?) {
        _latestScreenshot.value = bitmap
    }

    fun clearCapturedScreenshot() {
        _latestScreenshot.value = null
    }

    fun clearCapturedEvent() {
        _lastCapturedEvent.value = null
    }
}
