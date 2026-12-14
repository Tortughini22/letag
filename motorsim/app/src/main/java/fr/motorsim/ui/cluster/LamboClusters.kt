package fr.motorsim.ui.cluster

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import fr.motorsim.model.VehicleSpec
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Outils communs aux écrans TFT Lamborghini (formes hexagonales, barres, chiffres). */
abstract class LamboTft(spec: VehicleSpec) : ClusterRenderer(spec) {
    override val aspect = 2.65f
    protected val p = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    protected val nR = Needle(260f)
    protected val tachMax = spec.ui.clusterParams.f("tachMax", 9f)
    protected val redFrom = spec.ui.clusterParams.f("redFrom", 8.5f)
    protected var flash = 0f

    private val hexP = Path()
    /** Hexagone dans un chemin réutilisé (aucune allocation par image) : à dessiner aussitôt. */
    protected fun hexPath(cx: Float, cy: Float, r: Float, flat: Boolean = true): Path = hexP.apply {
        reset()
        for (i in 0 until 6) {
            val a = Kit.rad(60f * i + if (flat) 0f else 30f)
            val x = cx + r * cos(a); val y = cy + r * sin(a)
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    protected fun hexGrid(c: Canvas, r: RectF, cell: Float, color: Int) {
        p.style = Paint.Style.STROKE; p.strokeWidth = cell * 0.04f; p.color = color; p.shader = null
        val dx = cell * 1.5f; val dy = cell * sqrt(3f)
        var col = 0; var x = r.left
        while (x < r.right + cell) {
            var y = r.top + if (col % 2 == 0) 0f else dy / 2
            while (y < r.bottom + cell) { c.drawPath(hexPath(x, y, cell * 0.95f), p); y += dy }
            x += dx; col++
        }
    }

    /** Barre de régime horizontale (vue CORSA), segments hexagonaux allongés. */
    protected fun horizontalTach(c: Canvas, r: RectF, rpmK: Float, accent: Int, lit: Float) {
        val n = (tachMax * 4).toInt()
        val gap = r.width() * 0.004f
        val w = (r.width() - gap * (n - 1)) / n
        for (i in 0 until n) {
            val v0 = tachMax * i / n
            val x = r.left + i * (w + gap)
            val on = rpmK > v0
            val col = when {
                v0 >= redFrom -> 0xFFFF2020.toInt()
                v0 >= redFrom - 1.5f -> 0xFFFFC000.toInt()
                else -> accent
            }
            val skew = r.height() * 0.25f
            val path = Path().apply { moveTo(x + skew, r.top); lineTo(x + w + skew, r.top); lineTo(x + w, r.bottom); lineTo(x, r.bottom); close() }
            p.style = Paint.Style.FILL; p.shader = null
            p.color = if (on) Kit.withAlpha(col, lit) else Kit.withAlpha(0xFF2A2C30.toInt(), lit)
            c.drawPath(path, p)
        }
        tp.typeface = Kit.condensedBold; tp.textSize = r.height() * 0.55f
        for (k in 0..tachMax.toInt()) {
            val x = r.left + r.width() * k / tachMax
            tp.color = Kit.withAlpha(if (k >= redFrom) 0xFFFF3030.toInt() else 0xFFE8E8E8.toInt(), lit)
            Kit.textCentered(c, "$k", x, r.bottom + r.height() * 0.75f, tp)
        }
    }

    protected fun bar(c: Canvas, x: Float, y: Float, w: Float, h: Float, v: Float, col: Int, label: String, value: String, lit: Float) {
        p.style = Paint.Style.FILL; p.shader = null
        p.color = Kit.withAlpha(0xFF24262A.toInt(), lit); c.drawRect(x, y, x + w, y + h, p)
        p.color = Kit.withAlpha(col, lit); c.drawRect(x, y, x + w * v.coerceIn(0f, 1f), y + h, p)
        tp.textAlign = Paint.Align.LEFT; tp.typeface = Kit.condensed; tp.textSize = h * 2.2f
        tp.color = Kit.withAlpha(0xFF9A9CA2.toInt(), lit); c.drawText(label, x, y - h * 0.8f, tp)
        tp.textAlign = Paint.Align.RIGHT; tp.color = Kit.withAlpha(0xFFEDEDED.toInt(), lit); c.drawText(value, x + w, y - h * 0.8f, tp)
        tp.textAlign = Paint.Align.CENTER
    }

    protected fun warnings(c: Canvas, cx: Float, y: Float, sz: Float, s: ClusterState) {
        val check = s.ignition && s.ignitionTime < 3f
        val list = listOf(
            Triple(Icons.K.PARK, 0xFFFF3020.toInt(), s.ignition && s.handbrake),
            Triple(Icons.K.BATTERY, 0xFFFF3020.toInt(), s.battWarn),
            Triple(Icons.K.OIL, 0xFFFF3020.toInt(), s.oilWarn),
            Triple(Icons.K.ENGINE, 0xFFFFA000.toInt(), s.ignition && !s.running && s.ignitionTime < 5f),
            Triple(Icons.K.ESP, 0xFFFFA000.toInt(), check || s.running && (s.escOff || s.tcActive && (System.nanoTime() / 125_000_000L) % 2L == 0L)),
            Triple(Icons.K.SEATBELT, 0xFFFF3020.toInt(), check),
        )
        var x = cx - (list.size - 1) * sz * 0.7f
        for ((k, col, on) in list) { if (on || check) Icons.draw(c, k, x, y, sz, col); x += sz * 1.4f }
    }

    /** Opacité globale : écran éteint sans contact, allumage progressif. */
    protected fun litLevel(s: ClusterState) = if (!s.ignition) 0f else min(1f, s.ignitionTime / 0.35f)
}

