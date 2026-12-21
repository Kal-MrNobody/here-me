package com.kal.hereme.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.view.WindowManager
import com.kal.hereme.core.Severity

/**
 * Owns the brief, full-screen overlay window the severity effect draws into.
 *
 * The window is non-focusable and non-touchable, so it never steals input from the app
 * underneath — it is purely a sheet of glass the effect is painted on, added when a
 * payment lands and removed the instant the animation ends.
 */
class SeverityEffectController(
    private val context: Context,
    private val haptics: Haptics,
) {

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var active: SeverityEffectView? = null

    fun play(severity: Severity, centerX: Float, centerY: Float, hapticsEnabled: Boolean) {
        remove()

        val view = SeverityEffectView(context).apply { configure(severity, centerX, centerY) }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // No FLAG_LAYOUT_IN_SCREEN: this keeps the window's (0,0) in the same space as
            // the bubble's, so the effect centres on the bubble without a status-bar offset.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )

        val added = runCatching { windowManager?.addView(view, params) }.isSuccess
        if (!added) return

        active = view
        if (hapticsEnabled) haptics.severity(severity)
        view.start { remove() }
    }

    fun remove() {
        val view = active ?: return
        active = null
        view.cancel()
        runCatching { windowManager?.removeView(view) }
    }
}
