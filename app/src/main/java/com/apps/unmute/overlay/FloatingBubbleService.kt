package com.apps.unmute.overlay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.apps.unmute.AppGraph
import com.apps.unmute.MainActivity
import com.apps.unmute.R
import com.apps.unmute.accessibility.AccessibilityBridge
import com.apps.unmute.accessibility.FocusedField
import com.apps.unmute.dictation.DictationPhase
import com.apps.unmute.dictation.DictationState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class FloatingBubbleService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val coordinator by lazy { AppGraph.dictationCoordinator(this) }
    private lateinit var windowManager: WindowManager

    private var bubble: FrameLayout? = null
    private var bubbleLogo: ImageView? = null
    private var bubbleStatus: TextView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    override fun onCreate() {
        super.onCreate()
        FloatingBubbleState.markRunning(true)
        windowManager = getSystemService(WindowManager::class.java)
        startAsForegroundService()
        maybeAddBubble()
        collectState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        FloatingBubbleState.markRunning(true)
        maybeAddBubble()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        FloatingBubbleState.markRunning(false)
        coordinator.cancelRecording()
        removeBubble()
        scope.cancel()
        super.onDestroy()
    }

    private fun startAsForegroundService() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_dictation),
            NotificationManager.IMPORTANCE_LOW,
        )
        notificationManager.createNotificationChannel(channel)

        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_dictation_running))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun maybeAddBubble() {
        if (bubble != null || !Settings.canDrawOverlays(this)) return

        val size = dp(62)
        val view = FrameLayout(this).apply {
            background = bubbleBackground(IDLE_COLOR)
            elevation = dp(8).toFloat()
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.nudi_logo_wave)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = null
        }
        val status = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(NUDI_BACKGROUND)
            visibility = View.GONE
        }
        view.addView(
            logo,
            FrameLayout.LayoutParams(dp(36), dp(17), Gravity.CENTER),
        )
        view.addView(
            status,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
        )

        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - dp(88)
            y = dp(180)
        }

        attachDragAndTap(view, params)
        windowManager.addView(view, params)
        bubble = view
        bubbleLogo = logo
        bubbleStatus = status
        bubbleParams = params
        updateBubble(coordinator.state.value, AccessibilityBridge.focusedField.value)
    }

    private fun attachDragAndTap(view: View, params: WindowManager.LayoutParams) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var dragging = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && (kotlin.math.abs(dx) > touchSlop || kotlin.math.abs(dy) > touchSlop)) dragging = true
                    if (dragging) {
                        params.x = initialX + dx.toInt()
                        params.y = (initialY + dy.toInt()).coerceAtLeast(0)
                        windowManager.updateViewLayout(view, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) coordinator.toggleRecording()
                    true
                }
                else -> false
            }
        }
    }

    private fun collectState() {
        scope.launch {
            combine(coordinator.state, AccessibilityBridge.focusedField) { dictation, focused -> dictation to focused }
                .collect { (dictation, focused) -> updateBubble(dictation, focused) }
        }
    }

    private fun updateBubble(dictation: DictationState, focused: FocusedField?) {
        val view = bubble ?: return
        val logo = bubbleLogo ?: return
        val status = bubbleStatus ?: return
        view.visibility = View.VISIBLE
        view.alpha = when {
            dictation.phase == DictationPhase.Recording || dictation.phase == DictationPhase.Transcribing -> 1f
            focused != null -> 1f
            else -> 0.42f
        }

        val (label, color, showLogo) = when (dictation.phase) {
            DictationPhase.Idle -> Triple("", IDLE_COLOR, true)
            DictationPhase.Recording -> Triple("\u25CF", RECORDING_COLOR, false)
            DictationPhase.Transcribing -> Triple("\u2026", UPLOADING_COLOR, false)
            DictationPhase.Success -> Triple("\u2713", SUCCESS_COLOR, false)
            DictationPhase.Error -> Triple("!", ERROR_COLOR, false)
        }
        logo.visibility = if (showLogo) View.VISIBLE else View.GONE
        status.visibility = if (showLogo) View.GONE else View.VISIBLE
        status.text = label
        view.contentDescription = if (focused == null && dictation.phase == DictationPhase.Idle) {
            "${dictation.message}. No text field detected; transcript will be copied if insertion fails."
        } else {
            dictation.message
        }
        view.background = bubbleBackground(color)
    }

    private fun removeBubble() {
        bubble?.let { view -> runCatching { windowManager.removeView(view) } }
        bubble = null
        bubbleLogo = null
        bubbleStatus = null
        bubbleParams = null
    }

    private fun bubbleBackground(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke(dp(2), Color.rgb(58, 54, 49))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val CHANNEL_ID = "unmute_dictation"
        const val NOTIFICATION_ID = 1001
        const val IDLE_COLOR = 0xFF141311.toInt()
        const val NUDI_BACKGROUND = 0xFF141311.toInt()
        const val RECORDING_COLOR = 0xFFDC2626.toInt()
        const val UPLOADING_COLOR = 0xFF2563EB.toInt()
        const val SUCCESS_COLOR = 0xFF16A34A.toInt()
        const val ERROR_COLOR = 0xFFEA580C.toInt()
    }
}
