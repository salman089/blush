package com.blushstudio.draw.ui.kit

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Taps you can feel. This drives the vibration motor directly with a short, crisp effect, so it works even on phones that quietly
 * switch off the system's "touch feedback". The Comfort switch in Profile turns it off.
 */
object Haptics {
    var enabled = true
    private var vibrator: Vibrator? = null

    fun init(context: Context) {
        if (vibrator != null) return
        val app = context.applicationContext
        vibrator = if (Build.VERSION.SDK_INT >= 31) (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        else @Suppress("DEPRECATION") (app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
    }

    /** A light tick: taps, tab changes, passing over an option. */
    fun tick() = play(0)

    /** A firmer click: switches, long-press, shape snapping into place. */
    fun click() = play(1)

    private fun play(kind: Int) {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            val effect = if (Build.VERSION.SDK_INT >= 29) {
                VibrationEffect.createPredefined(if (kind == 0) VibrationEffect.EFFECT_TICK else VibrationEffect.EFFECT_CLICK)
            } else {
                VibrationEffect.createOneShot(if (kind == 0) 10L else 22L, if (kind == 0) 70 else 140)
            }
            v.vibrate(effect)
        }
    }
}
