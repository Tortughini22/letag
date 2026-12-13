package fr.motorsim.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Filtre biquadratique (formules RBJ), forme directe transposée II. */
class Biquad {
    private var b0 = 1f; private var b1 = 0f; private var b2 = 0f; private var a1 = 0f; private var a2 = 0f
    private var z1 = 0f; private var z2 = 0f

    fun process(x: Float): Float {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    private fun set(nb0: Double, nb1: Double, nb2: Double, a0: Double, na1: Double, na2: Double) {
        b0 = (nb0 / a0).toFloat(); b1 = (nb1 / a0).toFloat(); b2 = (nb2 / a0).toFloat()
        a1 = (na1 / a0).toFloat(); a2 = (na2 / a0).toFloat()
    }

    fun lowpass(sr: Int, f: Float, q: Float = 0.707f): Biquad {
        val w = 2 * PI * f.coerceIn(10f, sr * 0.45f) / sr; val al = sin(w) / (2 * q); val c = cos(w)
        set((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + al, -2 * c, 1 - al); return this
    }
    fun highpass(sr: Int, f: Float, q: Float = 0.707f): Biquad {
        val w = 2 * PI * f.coerceIn(5f, sr * 0.45f) / sr; val al = sin(w) / (2 * q); val c = cos(w)
        set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al); return this
    }
    fun bandpass(sr: Int, f: Float, q: Float): Biquad {
        val w = 2 * PI * f.coerceIn(10f, sr * 0.45f) / sr; val al = sin(w) / (2 * q); val c = cos(w)
        set(al, 0.0, -al, 1 + al, -2 * c, 1 - al); return this
    }
    fun peaking(sr: Int, f: Float, q: Float, db: Float): Biquad {
        val a = 10.0.pow(db / 40.0); val w = 2 * PI * f.coerceIn(10f, sr * 0.45f) / sr; val al = sin(w) / (2 * q); val c = cos(w)
        set(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a); return this
    }
    fun lowshelf(sr: Int, f: Float, db: Float): Biquad {
        val a = 10.0.pow(db / 40.0); val w = 2 * PI * f / sr; val c = cos(w); val s = sin(w)
        val al = s / 2 * sqrt(2.0); val sa = 2 * sqrt(a) * al
        set(a * ((a + 1) - (a - 1) * c + sa), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - sa),
            (a + 1) + (a - 1) * c + sa, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - sa); return this
    }
    fun reset() { z1 = 0f; z2 = 0f }
}

/** Passe-bas à un pôle, idéal pour lisser des paramètres. */
class OnePole(var a: Float = 0.01f) {
    var y = 0f
    fun process(x: Float): Float { y += (x - y) * a; return y }
    fun setCutoff(sr: Int, f: Float): OnePole { a = (1.0 - exp(-2.0 * PI * f / sr)).toFloat(); return this }
}

/** Générateur de bruit blanc rapide (xorshift). */
class Noise(seed: Int = 0x1234567) {
    private var s = seed
    fun next(): Float {
        s = s xor (s shl 13); s = s xor (s ushr 17); s = s xor (s shl 5)
        return (s and 0xFFFFFF) / 8388608f - 1f
    }
}

/** Ligne à retard circulaire avec lecture interpolée. */
class Delay(maxSamples: Int) {
    private val buf = FloatArray(maxSamples + 2)
    private var w = 0
    fun write(x: Float) { buf[w] = x; w++; if (w >= buf.size) w = 0 }
    fun read(d: Float): Float {
        var r = w - 1 - d
        while (r < 0) r += buf.size
        val i = r.toInt(); val f = r - i
        val a = buf[i]; val b = buf[if (i + 1 >= buf.size) 0 else i + 1]
        return a + (b - a) * f
    }
}

fun softClip(x: Float): Float = when {
    x > 1.5f -> 1f
    x < -1.5f -> -1f
    else -> x - x * x * x * 0.14814815f
}
