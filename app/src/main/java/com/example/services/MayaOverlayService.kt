package com.example.services

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.MayaRuntimeStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground service hosting Maya's live floating status pill and single-frame
 * MediaProjection screenshot capture flow with explicit user consent.
 */
class MayaOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var statusTextView: TextView? = null
    private var statusDotView: View? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        windowManager = getSystemService(WindowManager::class.java)

        serviceScope.launch {
            combine(
                MayaServiceHub.runtimeStatus,
                MayaServiceHub.killSwitchActive
            ) { status, paused ->
                if (paused) MayaRuntimeStatus.PAUSED else status
            }.collect { effectiveStatus ->
                updateOverlayAppearance(effectiveStatus)
                updateForegroundNotification(effectiveStatus)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                teardownOverlayAndProjection()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_CAPTURE_SCREEN -> {
                startForegroundCompat(MayaRuntimeStatus.READING)
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val dataIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                }
                if (resultCode == Activity.RESULT_OK && dataIntent != null) {
                    captureSingleFrame(resultCode, dataIntent)
                } else {
                    Log.w(TAG, "MediaProjection permission result invalid.")
                    MayaServiceHub.setRuntimeStatus(MayaRuntimeStatus.IDLE, "Screen capture cancelled")
                }
            }

            else -> {
                startForegroundCompat(MayaServiceHub.runtimeStatus.value)
                showOverlayIfPermitted()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        teardownOverlayAndProjection()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(status: MayaRuntimeStatus) {
        val notification = buildNotification(status)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun showOverlayIfPermitted() {
        if (!Settings.canDrawOverlays(this)) {
            MayaServiceHub.setOverlayActive(false)
            return
        }
        if (overlayView != null) return

        val dp = { value: Int ->
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value.toFloat(),
                resources.displayMetrics
            ).toInt()
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(0xE60D1726.toInt())
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), 0x802DD4BF.toInt())
            }
            setOnClickListener {
                val launch = Intent(this@MayaOverlayService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(launch)
            }
        }

        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF2DD4BF.toInt())
            }
        }

        val label = TextView(this).apply {
            text = getString(R.string.overlay_idle)
            setTextColor(0xFFF1F5F9.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }

        container.addView(dot)
        container.addView(label)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(16)
            y = dp(96)
        }

        try {
            windowManager?.addView(container, params)
            overlayView = container
            statusDotView = dot
            statusTextView = label
            MayaServiceHub.setOverlayActive(true)
            updateOverlayAppearance(MayaServiceHub.runtimeStatus.value)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to attach floating status pill", e)
            MayaServiceHub.setOverlayActive(false)
        }
    }

    private fun updateOverlayAppearance(status: MayaRuntimeStatus) {
        val textRes = when (status) {
            MayaRuntimeStatus.READING -> R.string.overlay_reading
            MayaRuntimeStatus.DRAFTING -> R.string.overlay_drafting
            MayaRuntimeStatus.WAITING_APPROVAL -> R.string.overlay_waiting
            MayaRuntimeStatus.COOLDOWN -> R.string.overlay_paused
            MayaRuntimeStatus.PAUSED -> R.string.overlay_paused
            MayaRuntimeStatus.IDLE -> R.string.overlay_idle
        }
        val dotColor = when (status) {
            MayaRuntimeStatus.READING -> 0xFF38BDF8.toInt()
            MayaRuntimeStatus.DRAFTING -> 0xFFF59E0B.toInt()
            MayaRuntimeStatus.WAITING_APPROVAL -> 0xFF2DD4BF.toInt()
            MayaRuntimeStatus.COOLDOWN -> 0xFFFBBF24.toInt()
            MayaRuntimeStatus.PAUSED -> 0xFFF87171.toInt()
            MayaRuntimeStatus.IDLE -> 0xFF2DD4BF.toInt()
        }
        statusTextView?.text = getString(textRes)
        (statusDotView?.background as? GradientDrawable)?.setColor(dotColor)
    }

    private fun captureSingleFrame(resultCode: Int, data: Intent) {
        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        try {
            releaseProjection()
            val projection = projectionManager.getMediaProjection(resultCode, data) ?: return
            mediaProjection = projection
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    releaseProjection()
                }
            }, Handler(Looper.getMainLooper()))

            val metrics = DisplayMetrics()
            val display = getSystemService(DisplayManager::class.java)
                ?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
            @Suppress("DEPRECATION")
            display?.getRealMetrics(metrics)
            val width = (metrics.widthPixels / 2).coerceAtLeast(360)
            val height = (metrics.heightPixels / 2).coerceAtLeast(640)
            val dpi = metrics.densityDpi

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = reader

            virtualDisplay = projection.createVirtualDisplay(
                "MayaSingleCapture",
                width,
                height,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                Handler(Looper.getMainLooper())
            )

            MayaServiceHub.setRuntimeStatus(MayaRuntimeStatus.READING, "Capturing current screen…")

            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    val image = reader.acquireLatestImage()
                    if (image != null) {
                        val plane = image.planes[0]
                        val buffer = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val rowPadding = rowStride - pixelStride * image.width
                        val rawBitmap = Bitmap.createBitmap(
                            image.width + rowPadding / pixelStride,
                            image.height,
                            Bitmap.Config.ARGB_8888
                        )
                        rawBitmap.copyPixelsFromBuffer(buffer)
                        val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)
                        image.close()
                        rawBitmap.recycle()

                        MayaServiceHub.setCapturedScreenshot(cropped)
                        MayaServiceHub.setRuntimeStatus(
                            MayaRuntimeStatus.WAITING_APPROVAL,
                            "Screenshot ready in Studio"
                        )
                    } else {
                        MayaServiceHub.setRuntimeStatus(
                            MayaRuntimeStatus.IDLE,
                            "No screen frame available"
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error acquiring MediaProjection frame", e)
                    MayaServiceHub.setRuntimeStatus(MayaRuntimeStatus.IDLE, "Screen capture failed")
                } finally {
                    releaseProjection()
                    if (overlayView == null) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }, 450L)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize MediaProjection capture", e)
            MayaServiceHub.setRuntimeStatus(MayaRuntimeStatus.IDLE, "Screen capture unavailable")
            releaseProjection()
        }
    }

    private fun releaseProjection() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.stop()
        mediaProjection = null
    }

    private fun teardownOverlayAndProjection() {
        releaseProjection()
        overlayView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        statusTextView = null
        statusDotView = null
        MayaServiceHub.setOverlayActive(false)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.overlay_channel_desc)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun updateForegroundNotification(status: MayaRuntimeStatus) {
        if (overlayView == null && mediaProjection == null) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(status))
    }

    private fun buildNotification(status: MayaRuntimeStatus): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MayaOverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val content = when (status) {
            MayaRuntimeStatus.READING -> getString(R.string.overlay_reading)
            MayaRuntimeStatus.DRAFTING -> getString(R.string.overlay_drafting)
            MayaRuntimeStatus.WAITING_APPROVAL -> getString(R.string.overlay_waiting)
            MayaRuntimeStatus.COOLDOWN -> getString(R.string.overlay_paused)
            MayaRuntimeStatus.PAUSED -> getString(R.string.overlay_paused)
            MayaRuntimeStatus.IDLE -> getString(R.string.overlay_idle)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Maya Assistant")
            .setContentText(content)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val TAG = "MayaOverlayService"
        private const val CHANNEL_ID = "maya_live_status_channel"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_START_OVERLAY = "com.example.action.START_OVERLAY"
        const val ACTION_CAPTURE_SCREEN = "com.example.action.CAPTURE_SCREEN"
        const val ACTION_STOP = "com.example.action.STOP_OVERLAY"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_PROJECTION_DATA = "extra_projection_data"

        fun startOverlay(context: Context) {
            val intent = Intent(context, MayaOverlayService::class.java).apply {
                action = ACTION_START_OVERLAY
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun captureScreen(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, MayaOverlayService::class.java).apply {
                action = ACTION_CAPTURE_SCREEN
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, MayaOverlayService::class.java).apply { action = ACTION_STOP }
            )
        }
    }
}
