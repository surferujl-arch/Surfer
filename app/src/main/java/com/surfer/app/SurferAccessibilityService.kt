package com.surfer.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class SurferAccessibilityService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var countDownTimer: CountDownTimer? = null

    private val handler = Handler(Looper.getMainLooper())
    private var currentActivePackage: String? = null
    private var approvedPackage: String? = null
    private var activeGroupId: String? = null
    private var activeGroupLimitSeconds: Int = 0

    private val usageTicker = object : Runnable {
        override fun run() {
            val groupId = activeGroupId ?: return
            val used = SurferStorage.addUsedSeconds(this@SurferAccessibilityService, groupId, 1)
            if (used >= activeGroupLimitSeconds) {
                stopTracking()
                showOverlay(isLimitReached = true, groupName = "")
            } else {
                handler.postDelayed(this, 1000L)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        // Ignore Surfer itself and system UI overlays
        if (pkg == packageName || pkg == "com.android.systemui") return

        if (pkg == currentActivePackage) return
        currentActivePackage = pkg

        val group = SurferStorage.findGroupForPackage(this, pkg)
        if (group == null) {
            // User left guarded apps
            approvedPackage = null
            stopTracking()
            removeOverlay()
            return
        }

        val limitSeconds = group.hourlyLimitMinutes * 60
        val usedSeconds = SurferStorage.getUsedSecondsThisHour(this, group.id)

        if (usedSeconds >= limitSeconds) {
            stopTracking()
            showOverlay(isLimitReached = true, groupName = group.name)
            return
        }

        if (approvedPackage == pkg) {
            startTracking(group.id, limitSeconds)
            return
        }

        // Show intentionality pause banner
        stopTracking()
        showOverlay(isLimitReached = false, groupName = group.name, onContinue = {
            approvedPackage = pkg
            removeOverlay()
            startTracking(group.id, limitSeconds)
        })
    }

    private fun startTracking(groupId: String, limitSeconds: Int) {
        stopTracking()
        activeGroupId = groupId
        activeGroupLimitSeconds = limitSeconds
        handler.postDelayed(usageTicker, 1000L)
    }

    private fun stopTracking() {
        handler.removeCallbacks(usageTicker)
        activeGroupId = null
    }

    private fun showOverlay(
        isLimitReached: Boolean,
        groupName: String,
        onContinue: (() -> Unit)? = null
    ) {
        if (!Settings.canDrawOverlays(this)) return
        removeOverlay()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F2121212"))
            setPadding(64, 64, 64, 64)
        }

        val titleText = TextView(this).apply {
            text = if (isLimitReached) "Hourly Limit Reached" else "Pause & Breathe"
            textSize = 28f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val messageText = TextView(this).apply {
            text = if (isLimitReached) {
                "You've used up your hourly allowance for this app group. Take a break until the next hour."
            } else {
                SurferStorage.getActiveBannerMessage(this@SurferAccessibilityService)
            }
            textSize = 18f
            setTextColor(Color.parseColor("#DDDDDD"))
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 48)
        }

        val backButton = Button(this).apply {
            text = "Go Back Home"
            setOnClickListener {
                approvedPackage = null
                currentActivePackage = null
                removeOverlay()
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }

        layout.addView(titleText)
        layout.addView(messageText)
        layout.addView(backButton)

        if (!isLimitReached && onContinue != null) {
            val delaySeconds = SurferStorage.getDelaySeconds(this)
            val continueButton = Button(this).apply {
                text = "Wait ${delaySeconds}s..."
                isEnabled = false
                setOnClickListener { onContinue() }
            }
            val spacer = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(1, 24)
            }
            layout.addView(spacer)
            layout.addView(continueButton)

            countDownTimer = object : CountDownTimer(delaySeconds * 1000L, 1000L) {
                override fun onTick(millisUntilFinished: Long) {
                    val secs = (millisUntilFinished / 1000L) + 1
                    continueButton.text = "Wait ${secs}s..."
                }

                override fun onFinish() {
                    continueButton.text = "Continue Anyway"
                    continueButton.isEnabled = true
                }
            }.start()
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        overlayView = layout
        windowManager?.addView(layout, params)
    }

    private fun removeOverlay() {
        countDownTimer?.cancel()
        countDownTimer = null
        overlayView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        overlayView = null
    }

    override fun onInterrupt() {
        stopTracking()
        removeOverlay()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopTracking()
        removeOverlay()
    }
}
