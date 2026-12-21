package com.kal.hereme.overlay

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.kal.hereme.core.Severity

/**
 * The tactile half of the drain. Counting notes out of a wallet has a rhythm to it, and
 * a silent number sliding down a screen does not.
 */
class Haptics(context: Context) {

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(VibratorManager::class.java)
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
    }.getOrNull()

    fun tick(strong: Boolean = false) {
        val device = vibrator ?: return
        if (!device.hasVibrator()) return

        runCatching {
            device.vibrate(
                VibrationEffect.createOneShot(
                    if (strong) 18L else 9L,
                    if (strong) 90 else 45,
                ),
            )
        }
    }
    /**
     * A one-off impact when a severity effect fires, escalating with how big the spend was.
     * A spark is a tap; a cataclysm is a drawn-out rumble.
     */
    fun severity(sev: Severity) {
        val device = vibrator ?: return
        if (!device.hasVibrator()) return

        val (timings, amplitudes) = when (sev) {
            Severity.SPARK -> longArrayOf(0L, 20L) to intArrayOf(0, 90)
            Severity.SLASH -> longArrayOf(0L, 14L, 30L, 40L) to intArrayOf(0, 255, 0, 160)
            Severity.ACID -> longArrayOf(0L, 50L, 40L, 90L) to intArrayOf(0, 120, 0, 90)
            Severity.BLAST -> longArrayOf(0L, 40L, 25L, 140L) to intArrayOf(0, 255, 120, 200)
            Severity.CATACLYSM -> longArrayOf(0L, 30L, 20L, 60L, 30L, 220L) to intArrayOf(0, 255, 0, 180, 60, 255)
        }
        runCatching { device.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1)) }
    }
}
