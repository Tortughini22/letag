package fr.motorsim.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Petits bruits mécaniques synthétisés : relais, solénoïde du démarreur, levier, palettes,
 * craquement de boîte, frein à main, carillon… Pré-calculés une fois, joués sur des voix.
 */
class Sfx(private val sr: Int) {
    enum class Kind { RELAY, STARTER_ENGAGE, LEVER_IN, LEVER_OUT, PADDLE, GRIND, HANDBRAKE, HANDBRAKE_OFF, EPB, BEEP, STALL, BUTTON, KEY, CHIME, FLAP }

    private val bank = HashMap<Kind, FloatArray>()
    private val voiceBuf = arrayOfNulls<FloatArray>(10)
    private val voicePos = IntArray(10)
    private val voiceGain = FloatArray(10)
    private val pending = java.util.concurrent.ConcurrentLinkedQueue<Pair<Kind, Float>>()

    init {
        bank[Kind.RELAY] = click(0.018f, 3200f, 9f, 0.5f, 900f)
        bank[Kind.KEY] = click(0.03f, 2400f, 6f, 0.35f, 600f)
        bank[Kind.BUTTON] = click(0.025f, 1800f, 5f, 0.35f, 400f)
        bank[Kind.STARTER_ENGAGE] = mix(thump(0.09f, 55f, 0.9f), click(0.03f, 2600f, 7f, 0.6f, 1200f))
        bank[Kind.LEVER_IN] = mix(thump(0.05f, 120f, 0.35f), click(0.045f, 1400f, 4f, 0.5f, 500f))
        bank[Kind.LEVER_OUT] = click(0.03f, 1100f, 4f, 0.3f, 400f)
        bank[Kind.PADDLE] = mix(click(0.02f, 4200f, 10f, 0.55f, 1500f), click(0.03f, 1300f, 4f, 0.25f, 300f))
        bank[Kind.FLAP] = mix(click(0.04f, 900f, 3f, 0.4f, 300f), thump(0.04f, 160f, 0.2f))
        bank[Kind.GRIND] = grind(0.42f)
        bank[Kind.HANDBRAKE] = ratchet(7, 0.028f)
        bank[Kind.HANDBRAKE_OFF] = mix(click(0.03f, 1600f, 5f, 0.35f, 400f), thump(0.06f, 90f, 0.25f))
        bank[Kind.EPB] = motor(0.7f)
        bank[Kind.BEEP] = tone(0.16f, 2050f, 0.25f)
        bank[Kind.CHIME] = mix(tone(0.5f, 1318f, 0.18f), tone(0.5f, 1975f, 0.08f))
        bank[Kind.STALL] = thump(0.32f, 32f, 1.0f)
    }

    fun play(k: Kind, gain: Float = 1f) { pending.add(k to gain) }

    fun render(out: FloatArray, frames: Int) {
        while (true) {
            val (k, g) = pending.poll() ?: break
            var slot = 0
            for (i in voiceBuf.indices) if (voiceBuf[i] == null) { slot = i; break }
            voiceBuf[slot] = bank[k]; voicePos[slot] = 0; voiceGain[slot] = g
        }
        for (i in voiceBuf.indices) {
            val b = voiceBuf[i] ?: continue
            var p = voicePos[i]; val g = voiceGain[i]
            var n = 0
            while (n < frames && p < b.size) {
                val x = b[p] * g
                out[2 * n] += x; out[2 * n + 1] += x
                n++; p++
            }
            voicePos[i] = p
            if (p >= b.size) voiceBuf[i] = null
        }
    }

    // ---------- générateurs ----------
    private fun n(len: Float) = FloatArray((len * sr).toInt())

    private fun click(len: Float, f: Float, q: Float, amp: Float, f2: Float): FloatArray {
        val b = n(len); val bp = Biquad().bandpass(sr, f, q); val bp2 = Biquad().bandpass(sr, f2, 2f); val nz = Noise(f.toInt())
        for (i in b.indices) {
            val t = i / sr.toFloat()
            val ex = if (i < 24) nz.next() * 4f else nz.next() * 0.05f
            b[i] = (bp.process(ex) * 1.2f + bp2.process(ex) * 0.8f) * amp * exp(-t / (len * 0.25f))
        }
        return b
    }

    private fun thump(len: Float, f: Float, amp: Float): FloatArray {
        val b = n(len)
        for (i in b.indices) {
            val t = i / sr.toFloat()
            val fr = f * (1f + 1.5f * exp(-t * 40f))
            b[i] = sin(2 * PI * fr * t).toFloat() * amp * exp(-t / (len * 0.3f))
        }
        return b
    }

    private fun tone(len: Float, f: Float, amp: Float): FloatArray {
        val b = n(len)
        for (i in b.indices) {
            val t = i / sr.toFloat()
            val env = (t / 0.004f).coerceAtMost(1f) * exp(-t / (len * 0.35f))
            b[i] = sin(2 * PI * f * t).toFloat() * amp * env
        }
        return b
    }

    private fun grind(len: Float): FloatArray {
        val b = n(len); val nz = Noise(77); val bp = Biquad().bandpass(sr, 2300f, 1.5f); val bp2 = Biquad().bandpass(sr, 5200f, 3f)
        for (i in b.indices) {
            val t = i / sr.toFloat()
            val am = 0.5f + 0.5f * sin(2 * PI * (85 + 30 * sin(t * 13f)) * t).toFloat()
            val env = (t / 0.02f).coerceAtMost(1f) * (1f - t / len)
            b[i] = (bp.process(nz.next()) * 1.4f + bp2.process(nz.next())) * am * am * env * 0.9f
        }
        return b
    }

    private fun ratchet(count: Int, gap: Float): FloatArray {
        val one = click(0.02f, 2900f, 8f, 0.4f, 1200f)
        val b = n(count * gap + 0.03f)
        for (c in 0 until count) {
            val off = (c * gap * sr).toInt()
            for (i in one.indices) if (off + i < b.size) b[off + i] += one[i] * (0.7f + 0.3f * c / count)
        }
        return b
    }

    private fun motor(len: Float): FloatArray {
        val b = n(len); val nz = Noise(9); val bp = Biquad().bandpass(sr, 600f, 2f)
        for (i in b.indices) {
            val t = i / sr.toFloat()
            val env = (t / 0.05f).coerceAtMost(1f) * ((len - t) / 0.08f).coerceIn(0f, 1f)
            b[i] = (sin(2 * PI * 140 * t).toFloat() * 0.3f + bp.process(nz.next()) * 0.6f) * env * 0.35f
        }
        return b
    }

    private fun mix(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(maxOf(a.size, b.size))
        for (i in a.indices) r[i] += a[i]; for (i in b.indices) r[i] += b[i]
        return r
    }
}
