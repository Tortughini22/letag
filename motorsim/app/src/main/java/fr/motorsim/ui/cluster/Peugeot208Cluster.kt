package fr.motorsim.ui.cluster

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import fr.motorsim.model.VehicleSpec

/**
 * Combiné « i-Cockpit » de la Peugeot 208 (1re génération, phase 2) : compteur de vitesse à gauche,
 * compte-tours à droite tournant dans le sens antihoraire, cerclages chromés, écran matriciel central
 * (vitesse numérique, indicateur de changement de rapport, totaliseur), jauges à segments.
 * Les aiguilles balaient le cadran à la mise du contact.
 */
class Peugeot208Cluster(spec: VehicleSpec) : ClusterRenderer(spec) {
    override val aspect = 2.7f
    private val tachMax = spec.ui.clusterParams.f("tachMax", 7f)
    private val redFrom = spec.ui.clusterParams.f("redFrom", 6f)
    private val speedMax = spec.ui.clusterParams.f("speedMax", 220f)
    private val nT = Needle(170f); private val nS = Needle(120f)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val white = 0xFFF2F4F8.toInt()
    private val ice = 0xFFD7E4FF.toInt()
    private val red = 0xFFFF3B22.toInt()
    // vitesse : de 7 h vers 2 h (horaire) ; régime : de 5 h vers 10 h (antihoraire)
    private val SA0 = 125f; private val SSW = 245f
    private val TA0 = 55f; private val TSW = -245f

    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val H = r.height(); val W = r.width()
        val R = H * 0.45f
        val cy = r.top + H * 0.52f
        val cxS = r.left + R * 1.08f
        val cxT = r.right - R * 1.08f
        val lit = s.ignition
        val sw = if (lit) Kit.sweep(s.ignitionTime - 0.15f, 1.7f) else 0f
        nS.update(if (sw > 0f) sw * speedMax else s.speed.coerceIn(0f, speedMax), dt)
        nT.update(if (sw > 0f) sw * tachMax else (s.rpm / 1000f).coerceIn(0f, tachMax * 1.02f), dt)

        // visière / fond
        p.style = Paint.Style.FILL; p.shader = LinearGradient(r.left, r.top, r.left, r.bottom, 0xFF101216.toInt(), 0xFF050506.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(r.left, r.top + H * 0.02f, r.right, r.bottom), H * 0.2f, H * 0.2f, p); p.shader = null

        dial(c, cxS, cy, R, lit, false, nS.pos, s)
        dial(c, cxT, cy, R, lit, true, nT.pos, s)

        // écran central
        val dw = W - 4.5f * R; val dh = H * 0.62f
        val dr = RectF(r.centerX() - dw / 2, cy - dh * 0.55f, r.centerX() + dw / 2, cy + dh * 0.45f)
        p.style = Paint.Style.FILL; p.color = 0xFF08090B.toInt(); c.drawRoundRect(dr, R * 0.05f, R * 0.05f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.012f; p.color = 0xFF2A2D33.toInt(); c.drawRoundRect(dr, R * 0.05f, R * 0.05f, p)
        if (lit) {
            val pix = Kit.withAlpha(ice, 0.95f)
            tp.color = pix
            if (s.ignitionTime < 2.2f && !s.running) {
                tp.typeface = Kit.condensedBold; tp.textSize = dh * 0.16f; tp.letterSpacing = 0.25f
                tp.color = Kit.withAlpha(ice, ((s.ignitionTime - 0.2f) / 0.6f).coerceIn(0f, 1f))
                Kit.textCentered(c, "PEUGEOT", dr.centerX(), dr.centerY(), tp)
                tp.letterSpacing = 0f
            } else {
                tp.typeface = Kit.condensed; tp.textSize = dh * 0.1f
                Kit.textCentered(c, s.clock, dr.left + dw * 0.2f, dr.top + dh * 0.12f, tp)
                Kit.textCentered(c, "${s.outsideTemp}°C", dr.right - dw * 0.2f, dr.top + dh * 0.12f, tp)
                tp.typeface = Kit.medium; tp.textSize = dh * 0.36f
                Kit.textCentered(c, "${s.speed.toInt()}", dr.centerX(), dr.top + dh * 0.45f, tp)
                tp.textSize = dh * 0.09f; tp.typeface = Kit.condensed
                Kit.textCentered(c, "km/h", dr.centerX(), dr.top + dh * 0.67f, tp)
                // indicateur de changement de rapport
                if (s.upHint || s.downHint) {
                    tp.textSize = dh * 0.14f; tp.typeface = Kit.condensedBold
                    val g = s.gear.toIntOrNull() ?: 0
                    val txt = if (s.upHint) "▲ ${g + 1}" else "▼ ${(g - 1).coerceAtLeast(1)}"
                    Kit.textCentered(c, txt, dr.left + dw * 0.17f, dr.top + dh * 0.45f, tp)
                }
                tp.textSize = dh * 0.085f; tp.typeface = Kit.condensed
                Kit.textCentered(c, String.format("%d km", s.odometer.toLong()), dr.centerX() - dw * 0.22f, dr.bottom - dh * 0.1f, tp)
                Kit.textCentered(c, String.format("%.1f", s.trip), dr.centerX() + dw * 0.25f, dr.bottom - dh * 0.1f, tp)
            }
        }
        // témoins sous l'écran
        val iy = dr.bottom + H * 0.08f
        val sz = H * 0.075f
        val check = lit && s.ignitionTime < 3f
        val icons = listOf(
            Triple(Icons.K.BRAKE, red, lit && s.handbrake),
            Triple(Icons.K.BATTERY, red, s.battWarn),
            Triple(Icons.K.OIL, red, s.oilWarn),
            Triple(Icons.K.ENGINE, 0xFFFFA000.toInt(), lit && !s.running && s.ignitionTime < 5f),
            Triple(Icons.K.ESP, 0xFFFFA000.toInt(), check || s.running && (s.escOff || s.tcActive && (System.nanoTime() / 125_000_000L) % 2L == 0L)),
            Triple(Icons.K.SEATBELT, red, check),
        )
        var x = dr.centerX() - (icons.size - 1) * sz * 0.65f
        for ((k, col, on) in icons) { Icons.draw(c, k, x, iy, sz, if (on || check) col else 0xFF16181C.toInt()); x += sz * 1.3f }
    }

    private fun dial(c: Canvas, cx: Float, cy: Float, R: Float, lit: Boolean, tach: Boolean, v: Float, s: ClusterState) {
        p.style = Paint.Style.FILL; p.shader = Kit.faceGradient(cx, cy, R, 0xFF16181D.toInt(), 0xFF040405.toInt())
        c.drawCircle(cx, cy, R, p); p.shader = null
        Kit.metalRing(c, cx, cy, R, R * 0.05f, if (lit) 1f else 0.6f)
        Kit.metalRing(c, cx, cy, R * 0.55f, R * 0.012f, 0.5f)

        val max = if (tach) tachMax else speedMax
        val a0 = if (tach) TA0 else SA0; val swp = if (tach) TSW else SSW
        fun ang(x: Float) = a0 + swp * x / max
        val mark = if (lit) white else 0xFF55585E.toInt()
        val steps = if (tach) (max * 2).toInt() else (max / 10f).toInt()
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT
        if (lit) p.setShadowLayer(R * 0.015f, 0f, 0f, ice) else p.clearShadowLayer()
        for (i in 0..steps) {
            val x = max * i / steps
            val major = if (tach) i % 2 == 0 else i % 2 == 0
            val a = ang(x)
            p.strokeWidth = if (major) R * 0.022f else R * 0.01f
            p.color = if (tach && x >= redFrom) (if (lit) red else 0xFF3A1210.toInt()) else mark
            val r0 = R * 0.9f; val r1 = if (major) R * 0.78f else R * 0.84f
            c.drawLine(Kit.px(cx, r0, a), Kit.py(cy, r0, a), Kit.px(cx, r1, a), Kit.py(cy, r1, a), p)
        }
        p.clearShadowLayer()
        tp.typeface = Kit.light; tp.textSize = if (tach) R * 0.16f else R * 0.12f
        if (lit) tp.setShadowLayer(R * 0.02f, 0f, 0f, ice) else tp.clearShadowLayer()
        val nums = if (tach) max.toInt() else (max / 20f).toInt()
        for (i in 0..nums) {
            val x = if (tach) i.toFloat() else i * 20f
            val a = ang(x)
            tp.color = if (tach && x >= redFrom) (if (lit) red else 0xFF3A1210.toInt()) else mark
            Kit.textCentered(c, if (tach) "$i" else "${x.toInt()}", Kit.px(cx, R * 0.64f, a), Kit.py(cy, R * 0.64f, a), tp)
        }
        tp.clearShadowLayer()
        tp.textSize = R * 0.07f; tp.typeface = Kit.condensed; tp.color = Kit.withAlpha(mark, 0.8f)
        Kit.textCentered(c, if (tach) "x1000 tr/min" else "km/h", cx, cy + R * 0.3f, tp)

        // jauge à segments (carburant sous la vitesse, température sous le régime)
        val segs = 8
        val lvl = if (!lit) 0f else if (tach) ((s.coolant - 40f) / 80f).coerceIn(0f, 1f) else s.fuel
        val on = (lvl * segs + 0.5f).toInt()
        p.strokeWidth = R * 0.05f
        for (i in 0 until segs) {
            val a = if (tach) 112f - i * 6f else 68f + i * 6f
            p.color = when {
                !lit -> 0xFF1A1B1F.toInt()
                i < on -> if (tach && i >= 7) red else if (!tach && i == 0 && s.fuel < 0.12f) 0xFFFFA000.toInt() else ice
                else -> 0xFF22252B.toInt()
            }
            c.drawArc(RectF(cx - R * 0.95f, cy - R * 0.95f, cx + R * 0.95f, cy + R * 0.95f), a - 2.2f, 4.4f, false, p)
        }
        Icons.draw(c, if (tach) Icons.K.COOLANT else Icons.K.FUEL, cx, cy + R * 0.8f, R * 0.1f, mark)

        // aiguille blanche à pointe rouge
        c.save(); c.rotate(ang(v), cx, cy)
        p.style = Paint.Style.FILL
        if (lit) { p.color = Kit.withAlpha(ice, 0.25f); c.drawRoundRect(RectF(cx - R * 0.15f, cy - R * 0.045f, cx + R * 0.9f, cy + R * 0.045f), R * 0.04f, R * 0.04f, p) }
        p.color = if (lit) white else 0xFF8A8C92.toInt()
        c.drawRoundRect(RectF(cx - R * 0.15f, cy - R * 0.022f, cx + R * 0.72f, cy + R * 0.022f), R * 0.02f, R * 0.02f, p)
        p.color = if (lit) red else 0xFF6A2A20.toInt()
        c.drawRoundRect(RectF(cx + R * 0.7f, cy - R * 0.018f, cx + R * 0.9f, cy + R * 0.018f), R * 0.02f, R * 0.02f, p)
        c.restore()
        p.shader = Kit.faceGradient(cx, cy, R * 0.12f, 0xFF3A3C42.toInt(), 0xFF0A0A0C.toInt())
        c.drawCircle(cx, cy, R * 0.12f, p); p.shader = null
    }
}
