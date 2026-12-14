package fr.motorsim.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import fr.motorsim.model.Fuel
import fr.motorsim.model.VehicleSpec
import fr.motorsim.sim.SimEvent
import fr.motorsim.sim.SimSnapshot
import kotlin.math.abs
import kotlin.math.min

/**
 * Retour haptique : démarrage, ralenti (plus marqué pour un diesel ou un trois-cylindres),
 * point de patinage, passages, coupures de couple, rupteur, calage. Désactivable.
 */
class Haptics(ctx: Context, private val spec: VehicleSpec) {
    private val vib: Vibrator? = if (Build.VERSION.SDK_INT >= 31)
        (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
    private val amp = vib?.hasAmplitudeControl() == true
    var enabled = true
    private var idleTimer = 0f
    private var busy = 0f

    /** Intensité de base du moteur : petits cylindres et diesels vibrent davantage. */
    private val roughness: Float = when {
        spec.engine.fuel == Fuel.DIESEL -> 1f
        spec.engine.cylinders <= 3 -> 0.9f
        spec.engine.cylinders == 4 -> 0.6f
        spec.engine.cylinders <= 6 -> 0.45f
        else -> 0.35f
    }

    private fun shot(ms: Long, a: Int) {
        if (!enabled) return
        val v = vib ?: return
        v.vibrate(VibrationEffect.createOneShot(ms, if (amp) a.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun wave(t: LongArray, a: IntArray) {
        if (!enabled) return
        val v = vib ?: return
        if (amp) v.vibrate(VibrationEffect.createWaveform(t, a, -1)) else v.vibrate(VibrationEffect.createWaveform(t, -1))
    }

    fun event(ev: SimEvent, x: Float) {
        when (ev) {
            SimEvent.FIRED -> { wave(longArrayOf(0, 40, 30, 70, 40, 50), intArrayOf(0, 200, 0, 255, 0, 120)); busy = 0.3f }
            SimEvent.STARTER_ON -> shot(25, 120)
            SimEvent.STALL -> { wave(longArrayOf(0, 60, 40, 90, 60, 60), intArrayOf(0, 255, 0, 220, 0, 120)); busy = 0.4f }
            SimEvent.ENGINE_OFF -> { wave(longArrayOf(0, 50, 50, 40), intArrayOf(0, 160, 0, 80)); busy = 0.2f }
            SimEvent.GEAR_IN -> shot(18, 160)
            SimEvent.GEAR_OUT -> shot(10, 90)
            SimEvent.GRIND -> { wave(longArrayOf(0, 15, 10, 15, 10, 15, 10, 15, 10, 15), intArrayOf(0, 255, 0, 255, 0, 255, 0, 255, 0, 255)); busy = 0.2f }
            SimEvent.SHIFT_UP, SimEvent.SHIFT_DOWN -> shot(22, (120 + 120 * x).toInt())
            SimEvent.TORQUE_CUT -> shot(30, (150 + 100 * x).toInt())
            SimEvent.CLUTCH_JOLT -> shot(45, (120 + 135 * x).toInt())
            SimEvent.LAUNCH -> if (x < 0.5f) wave(longArrayOf(0, 20, 40, 20), intArrayOf(0, 120, 0, 120)) else shot(60, 255)
            SimEvent.LIMITER -> { shot(14, 200); busy = 0.03f }
            SimEvent.PADDLE, SimEvent.SELECTOR, SimEvent.MODE -> shot(8, 140)
            SimEvent.BEEP, SimEvent.START_DENIED -> shot(12, 100)
            else -> {}
        }
    }

    /** Vibrations continues : ralenti et patinage d'embrayage. */
    fun tick(dt: Float, s: SimSnapshot) {
        if (!enabled || vib == null) return
        if (busy > 0f) { busy -= dt; return }
        idleTimer -= dt
        if (idleTimer > 0f) return
        if (s.running) {
            val slipTorque = if (!s.locked && abs(s.clutchSlip) > 80f) abs(s.clutchTorque) else 0f
            if (slipTorque > 20f && s.gear != 0) {
                val a = (60 + min(1f, slipTorque / spec.engine.maxCurveTorque) * 160).toInt()
                shot(12, a); idleTimer = 0.045f
            } else if (s.rpm < spec.engine.idleRpm * 1.4f) {
                val a = (35 + 70 * roughness * (if (s.coolant < 50f) 1.3f else 1f)).toInt()
                shot(7, a); idleTimer = 0.11f - 0.03f * roughness
            } else idleTimer = 0.1f
        } else idleTimer = 0.2f
    }
}
