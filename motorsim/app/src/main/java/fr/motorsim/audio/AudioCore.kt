package fr.motorsim.audio

import fr.motorsim.sim.SimCore
import fr.motorsim.sim.SimEvent
import kotlin.math.abs
import kotlin.math.tanh

/**
 * Relie la simulation et le son, sans dépendance Android (testable sur la JVM).
 * À chaque bloc : avance la mécanique, puis synthétise le son correspondant.
 */
class AudioCore(val sim: SimCore, val sr: Int) {
    val synth = EngineSynth(sim.spec, sr)
    val sfx = Sfx(sr)
    val samples = SampleLayer(sr)
    private val p0 = SynthParams()
    private val p1 = SynthParams()
    @Volatile var masterGain = 0.75f
    @Volatile var interior = false
        set(v) { field = v; synth.interior = v; samples.interior = v }

    init {
        sim.audioListener = { ev, x ->
            when (ev) {
                SimEvent.IGNITION_ON -> sfx.play(Sfx.Kind.RELAY, 0.8f)
                SimEvent.IGNITION_OFF -> sfx.play(Sfx.Kind.RELAY, 0.5f)
                SimEvent.STARTER_ON -> sfx.play(Sfx.Kind.STARTER_ENGAGE, 0.9f)
                SimEvent.STARTER_OFF -> sfx.play(Sfx.Kind.RELAY, 0.4f)
                SimEvent.GEAR_IN -> sfx.play(Sfx.Kind.LEVER_IN, if (sim.spec.trans.type == fr.motorsim.model.TransType.MANUAL) 0.9f else 0.25f)
                SimEvent.GEAR_OUT -> sfx.play(Sfx.Kind.LEVER_OUT, if (sim.spec.trans.type == fr.motorsim.model.TransType.MANUAL) 0.8f else 0.2f)
                SimEvent.GRIND -> sfx.play(Sfx.Kind.GRIND, x)
                SimEvent.PADDLE -> sfx.play(Sfx.Kind.PADDLE, 1f)
                SimEvent.TORQUE_CUT -> synth.crack(0.6f + 0.6f * x)
                SimEvent.STALL -> sfx.play(Sfx.Kind.STALL, 0.9f)
                SimEvent.BEEP, SimEvent.START_DENIED -> sfx.play(Sfx.Kind.BEEP, 0.7f)
                SimEvent.SELECTOR, SimEvent.MODE -> sfx.play(Sfx.Kind.BUTTON, 0.7f)
                else -> {}
            }
        }
    }

    private fun fill(p: SynthParams) {
        val pt = sim.pt
        p.rpm = pt.rpm
        p.load = pt.load
        p.running = pt.running
        p.fuelCut = pt.fuelCut || pt.torqueCut > 0.95f
        p.cranking = pt.cranking
        p.boost = pt.boost
        p.throttle = pt.effThrottle
        p.speed = pt.speed
        p.gearRatio = if (pt.locked) sim.spec.trans.ratio(pt.gear) else 0f
        p.locked = pt.locked
        p.warm = pt.warm
    }

    fun render(out: FloatArray, frames: Int) {
        java.util.Arrays.fill(out, 0, frames * 2, 0f)
        sim.advance(frames / sr.toFloat())
        p0.copyFrom(p1)
        fill(p1)
        if (samples.available) {
            synth.exhaustGain = 0f
            samples.render(out, frames, p1.rpm, p1.load, if (p1.running || p1.cranking || p1.rpm > 100f) 0.8f else 0f)
        }
        synth.valve = sim.box.profile.exhaust
        synth.crackle = sim.box.profile.crackle
        synth.render(out, frames, p0, p1)
        sfx.render(out, frames)
        val g = masterGain
        for (i in 0 until frames * 2) {
            val x = out[i] * g
            out[i] = if (abs(x) < 0.6f) x else (tanh(x.toDouble()).toFloat())
        }
    }
}
