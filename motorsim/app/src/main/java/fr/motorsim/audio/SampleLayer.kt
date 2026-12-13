package fr.motorsim.audio

import fr.motorsim.model.JObj
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Lecteur d'enregistrements réels (optionnel). Si un véhicule fournit
 * assets/vehicles/<id>/audio/samples.json + des boucles WAV enregistrées à régime stabilisé,
 * en charge (« on ») et pied levé (« off »), elles remplacent la synthèse de l'échappement :
 * les deux boucles encadrant le régime courant sont lues avec une légère correction de hauteur
 * et mélangées à puissance constante, puis on mélange les jeux en charge / hors charge.
 *
 * Format : {"exterior":[{"file":"on_3000.wav","rpm":3000,"load":1}, …], "interior":[…]}
 * Aucune boucle n'est livrée par défaut : voir CREDITS.md (droits d'utilisation).
 */
class SampleLayer(private val sr: Int) {
    private class Loop(val data: FloatArray, val rate: Float, val rpm: Float, val on: Boolean) { var pos = 0.0 }

    private val ext = ArrayList<Loop>()
    private val int = ArrayList<Loop>()
    val available get() = ext.isNotEmpty()
    var interior = false

    fun load(manifest: String, open: (String) -> ByteArray) {
        val j = JObj.parse(manifest)
        for ((key, list) in listOf("exterior" to ext, "interior" to int)) {
            for (o in j.objs(key)) {
                val (d, rate) = decodeWav(open(o.str("file")))
                list.add(Loop(d, rate, o.f("rpm"), o.f("load", 1f) > 0.5f))
            }
            list.sortBy { it.rpm }
        }
    }

    fun render(out: FloatArray, frames: Int, rpm: Float, load: Float, gain: Float) {
        val set = if (interior && int.isNotEmpty()) int else ext
        if (set.isEmpty() || rpm < 50f) return
        val wOn = load.coerceIn(0f, 1f)
        renderSet(out, frames, set.filter { it.on }, rpm, gain * sqrt(wOn))
        renderSet(out, frames, set.filter { !it.on }, rpm, gain * sqrt(1f - wOn))
    }

    private fun renderSet(out: FloatArray, frames: Int, loops: List<Loop>, rpm: Float, gain: Float) {
        if (loops.isEmpty() || gain < 0.001f) return
        var hi = loops.indexOfFirst { it.rpm >= rpm }
        if (hi < 0) hi = loops.size - 1
        val lo = if (hi > 0) hi - 1 else 0
        val a = loops[lo]; val b = loops[hi]
        val t = if (b.rpm > a.rpm) ((rpm - a.rpm) / (b.rpm - a.rpm)).coerceIn(0f, 1f) else 0f
        play(out, frames, a, rpm, gain * sqrt(1f - t))
        if (b !== a) play(out, frames, b, rpm, gain * sqrt(t))
    }

    private fun play(out: FloatArray, frames: Int, l: Loop, rpm: Float, g: Float) {
        val step = rpm / l.rpm * l.rate / sr
        val d = l.data
        for (n in 0 until frames) {
            val i = l.pos.toInt(); val f = (l.pos - i).toFloat()
            val x = d[i % d.size] + (d[(i + 1) % d.size] - d[i % d.size]) * f
            out[2 * n] += x * g; out[2 * n + 1] += x * g
            l.pos += step
            if (l.pos >= d.size) l.pos -= d.size
        }
    }

    companion object {
        /** Décode un WAV PCM 16 bits (mono ou stéréo, mixé en mono). */
        fun decodeWav(b: ByteArray): Pair<FloatArray, Float> {
            val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
            var pos = 12; var ch = 1; var rate = 44100; var bits = 16
            while (pos + 8 <= b.size) {
                val id = String(b, pos, 4); val sz = bb.getInt(pos + 4)
                if (id == "fmt ") { ch = bb.getShort(pos + 10).toInt(); rate = bb.getInt(pos + 12); bits = bb.getShort(pos + 22).toInt() }
                if (id == "data") {
                    require(bits == 16) { "WAV 16 bits requis" }
                    val frames = sz / (2 * ch)
                    val outA = FloatArray(frames)
                    for (i in 0 until frames) {
                        var acc = 0f
                        for (c in 0 until ch) acc += bb.getShort(pos + 8 + (i * ch + c) * 2) / 32768f
                        outA[i] = acc / ch
                    }
                    return outA to rate.toFloat()
                }
                pos += 8 + sz + (sz and 1)
            }
            error("WAV invalide")
        }
    }
}
