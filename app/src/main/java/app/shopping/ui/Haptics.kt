package app.shopping.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/**
 * Haptics with fallbacks: predefined effects (API 29+), amplitude one-shots where the
 * motor supports amplitude control, plain one-shots otherwise, and View feedback if
 * there is no vibrator.
 */
class Haptics(context: Context, private val view: View) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    private val amp = vibrator?.hasAmplitudeControl() == true

    private fun play(predefined: Int?, ms: Long, amplitude: Int, fallback: Int) {
        val v = vibrator
        if (v == null || !v.hasVibrator()) {
            view.performHapticFeedback(fallback)
            return
        }
        val effect = if (predefined != null && Build.VERSION.SDK_INT >= 29) {
            VibrationEffect.createPredefined(predefined)
        } else {
            VibrationEffect.createOneShot(ms, if (amp) amplitude else VibrationEffect.DEFAULT_AMPLITUDE)
        }
        runCatching { v.vibrate(effect) }.onFailure { view.performHapticFeedback(fallback) }
    }

    /** Light tick: add item, theme select. */
    fun tick() = play(if (Build.VERSION.SDK_INT >= 29) VibrationEffect.EFFECT_TICK else null, 12, 90,
        HapticFeedbackConstants.CLOCK_TICK)

    /** Short burst: item completed. */
    fun complete() {
        val v = vibrator
        if (v == null || !v.hasVibrator()) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            return
        }
        val effect = if (amp) {
            VibrationEffect.createWaveform(longArrayOf(0, 18, 45, 26), intArrayOf(0, 200, 0, 120), -1)
        } else {
            VibrationEffect.createWaveform(longArrayOf(0, 18, 45, 22), -1)
        }
        runCatching { v.vibrate(effect) }.onFailure { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
    }

    /** Lighter than complete: untick. */
    fun untick() = play(null, 10, 60, HapticFeedbackConstants.CLOCK_TICK)

    /** Soft: delete. */
    fun soft() = play(null, 24, 70, HapticFeedbackConstants.LONG_PRESS)
}

@Composable
fun rememberHaptics(): Haptics {
    val context = LocalContext.current
    val view = LocalView.current
    return remember(context, view) { Haptics(context, view) }
}
