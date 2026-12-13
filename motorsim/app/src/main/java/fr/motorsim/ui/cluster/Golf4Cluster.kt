package fr.motorsim.ui.cluster

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import fr.motorsim.model.VehicleSpec
import kotlin.math.max
import kotlin.math.min

/**
 * Combiné Volkswagen Golf IV (1J, 1998-2004) : deux grands cadrans noirs,
 * graduations à éclairage bleu, aiguilles rouges, petits cadrans de température et de carburant,
 * afficheurs LCD rouges (horloge / totaliseur), colonne de témoins entre les cadrans.
 * Pas de balayage des aiguilles au contact (comportement d'origine).
 */
class Golf4Cluster(spec: VehicleSpec) : ClusterRenderer(spec) {
    override val aspect = 2.55f
    private val tachMax = spec.ui.clusterParams.f("tachMax", 7f)
    private val redFrom = spec.ui.clusterParams.f("redFrom", 6f)
    private val speedMax = spec.ui.clusterParams.f("speedMax", 240f)
    private val nTach = Needle(160f); private val nSpeed = Needle(120f)
    private val nTemp = Needle(8f); private val nFuel = Needle(6f)

    private val blue = 0xFF5A78FF.toInt()
    private val red = 0xFFFF2A14.toInt()
    private val lcdRed = 0xFFFF3A1E.toInt()
    private val A0 = 132f; private val SW = 276f

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Kit.medium }

    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val H = r.height(); val W = r.width()
        val R = H * 0.47f
        val cy = r.top + H * 0.5f
        val cxT = r.left + W * 0.5f - R * 1.17f
        val cxS = r.left + W * 0.5f + R * 1.17f
        val lit = s.ignition
        val mark = if (lit) blue else 0xFF4A4A50.toInt()

        // ---- boîtier ----
        p.style = Paint.Style.FILL; p.shader = null
        val housing = Path().apply {
            addCircle(cxT, cy, R * 1.04f, Path.Direction.CW); addCircle(cxS, cy, R * 1.04f, Path.Direction.CW)
            addRect(cxT, cy - R * 0.8f, cxS, cy + R * 0.86f, Path.Direction.CW)
        }
        p.color = 0xFF0B0B0D.toInt(); c.drawPath(housing, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.025f; p.color = 0xFF2B2B30.toInt(); c.drawPath(housing, p)

        // ---- aiguilles (dynamique) ----
        val rpmK = s.rpm / 1000f
        nTach.update(rpmK.coerceIn(0f, tachMax * 1.02f), dt)
        nSpeed.update(s.speed.coerceIn(0f, speedMax * 1.02f), dt)
        val tempV = if (lit) ((s.coolant - 50f) / 80f).coerceIn(0f, 1f) else 0f
        nTemp.update(tempV, dt); nFuel.update(if (lit) s.fuel else 0f, dt)

        dial(c, cxT, cy, R, s, mark, lit, true)
        dial(c, cxS, cy, R, s, mark, lit, false)

        // ---- témoins centraux ----
        val ix = r.left + W * 0.5f
        val sz = R * 0.15f
        val t = s.ignitionTime
        val check = lit && t < 3f
        val ic = listOf(
            Triple(Icons.K.GLOW, 0xFFFFB000.toInt(), s.glow),
            Triple(Icons.K.BATTERY, 0xFFFF2A14.toInt(), s.battWarn),
            Triple(Icons.K.OIL, 0xFFFF2A14.toInt(), s.oilWarn),
            Triple(Icons.K.BRAKE, 0xFFFF2A14.toInt(), lit && s.handbrake),
            Triple(Icons.K.ABS, 0xFFFFB000.toInt(), check),
            Triple(Icons.K.AIRBAG, 0xFFFF2A14.toInt(), check),
            Triple(Icons.K.ENGINE, 0xFFFFB000.toInt(), lit && !s.running && t < 4f),
        )
        var y = cy - R * 0.62f
        Icons.draw(c, Icons.K.TURN_L, ix - sz * 0.6f, y - sz * 1.2f, sz, if (check) 0xFF20E040.toInt() else 0xFF15201A.toInt())
        Icons.draw(c, Icons.K.TURN_R, ix + sz * 0.6f, y - sz * 1.2f, sz, if (check) 0xFF20E040.toInt() else 0xFF15201A.toInt())
        for ((k, col, on) in ic) {
            Icons.draw(c, k, ix, y, sz * 0.95f, if (on || check) col else 0xFF1A1A1E.toInt())
            y += sz * 1.25f
        }
        // logo
        tp.textSize = R * 0.07f; tp.color = Kit.withAlpha(mark, 0.6f); tp.typeface = Kit.medium
    }

    private fun dial(c: Canvas, cx: Float, cy: Float, R: Float, s: ClusterState, mark: Int, lit: Boolean, tach: Boolean) {
        // cadran
        p.style = Paint.Style.FILL; p.shader = Kit.faceGradient(cx, cy, R, 0xFF141418.toInt(), 0xFF050506.toInt())
        c.drawCircle(cx, cy, R * 0.99f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.018f; p.color = 0xFF2E2E34.toInt(); c.drawCircle(cx, cy, R * 0.99f, p)

        val max = if (tach) tachMax else speedMax
        fun ang(v: Float) = A0 + SW * (v / max)

        // zone rouge
        if (tach) {
            p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.05f; p.color = if (lit) red else 0xFF3A1210.toInt()
            val rr = R * 0.9f
            c.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), ang(redFrom), ang(tachMax) - ang(redFrom), false, p)
        }
        // graduations
        p.strokeCap = Paint.Cap.BUTT
        val majors = if (tach) tachMax.toInt() else (speedMax / 20f).toInt()
        val minorsPer = if (tach) 4 else 2
        if (lit) p.setShadowLayer(R * 0.02f, 0f, 0f, mark) else p.clearShadowLayer()
        for (i in 0..majors * minorsPer) {
            val v = max * i / (majors * minorsPer)
            val a = ang(v)
            val major = i % minorsPer == 0
            p.strokeWidth = if (major) R * 0.028f else R * 0.012f
            p.color = if (tach && v >= redFrom - 1e-3f) (if (lit) red else 0xFF3A1210.toInt()) else mark
            val r0 = R * 0.95f; val r1 = if (major) R * 0.81f else if (!tach && i % 2 == 1) R * 0.88f else R * 0.87f
            c.drawLine(Kit.px(cx, r0, a), Kit.py(cy, r0, a), Kit.px(cx, r1, a), Kit.py(cy, r1, a), p)
        }
        p.clearShadowLayer()
        // chiffres
        tp.typeface = Kit.medium
        tp.textSize = if (tach) R * 0.17f else R * 0.12f
        if (lit) tp.setShadowLayer(R * 0.03f, 0f, 0f, mark) else tp.clearShadowLayer()
        for (i in 0..majors) {
            val v = if (tach) i.toFloat() else i * 20f
            val a = ang(v)
            tp.color = if (tach && v >= redFrom) (if (lit) red else 0xFF3A1210.toInt()) else mark
            val rr = if (tach) R * 0.64f else R * 0.66f
            Kit.textCentered(c, if (tach) "$i" else "${v.toInt()}", Kit.px(cx, rr, a), Kit.py(cy, rr, a), tp)
        }
        tp.clearShadowLayer()
        tp.textSize = R * 0.065f; tp.color = Kit.withAlpha(mark, 0.85f); tp.typeface = Kit.condensed
        if (tach) {
            Kit.textCentered(c, "1/min x1000", cx, cy - R * 0.3f, tp)
        } else Kit.textCentered(c, "km/h", cx, cy - R * 0.3f, tp)

        // petit cadran (température / carburant) dans la zone basse
        val a0 = 72f; val a1 = 108f
        val rr = R * 0.84f
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.012f; p.color = mark
        if (lit) p.setShadowLayer(R * 0.015f, 0f, 0f, mark)
        for (i in 0..4) {
            val a = a1 - (a1 - a0) * i / 4f
            val major = i % 2 == 0
            p.strokeWidth = if (major) R * 0.022f else R * 0.012f
            p.color = if (tach && i == 4) (if (lit) red else 0xFF3A1210.toInt()) else mark
            c.drawLine(Kit.px(cx, rr, a), Kit.py(cy, rr, a), Kit.px(cx, rr + R * (if (major) 0.08f else 0.05f), a), Kit.py(cy, rr + R * (if (major) 0.08f else 0.05f), a), p)
        }
        p.clearShadowLayer()
        tp.textSize = R * 0.06f; tp.color = mark; tp.typeface = Kit.condensed
        if (tach) {
            Kit.textCentered(c, "50", Kit.px(cx, rr - R * 0.06f, a1), Kit.py(cy, rr - R * 0.06f, a1), tp)
            Kit.textCentered(c, "130", Kit.px(cx, rr - R * 0.06f, a0), Kit.py(cy, rr - R * 0.06f, a0), tp)
            Icons.draw(c, Icons.K.COOLANT, cx, cy + R * 0.7f, R * 0.09f, mark)
        } else {
            Kit.textCentered(c, "0", Kit.px(cx, rr - R * 0.06f, a1), Kit.py(cy, rr - R * 0.06f, a1), tp)
            Kit.textCentered(c, "1/1", Kit.px(cx, rr - R * 0.06f, a0), Kit.py(cy, rr - R * 0.06f, a0), tp)
            Icons.draw(c, Icons.K.FUEL, cx, cy + R * 0.7f, R * 0.09f, if (lit && s.fuel < 0.12f) 0xFFFFB000.toInt() else mark)
        }
        val subV = if (tach) nTemp.pos else nFuel.pos
        val sa = a1 - (a1 - a0) * subV
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = R * 0.03f; p.color = if (lit) red else 0xFF5A1A14.toInt()
        c.drawLine(Kit.px(cx, R * 0.78f, sa), Kit.py(cy, R * 0.78f, sa), Kit.px(cx, R * 0.93f, sa), Kit.py(cy, R * 0.93f, sa), p)

        // afficheur LCD
        val lw = R * 0.62f; val lh = R * 0.17f; val ly = cy + R * 0.3f
        p.style = Paint.Style.FILL; p.color = 0xFF0E0605.toInt()
        c.drawRoundRect(RectF(cx - lw / 2, ly, cx + lw / 2, ly + lh), R * 0.02f, R * 0.02f, p)
        val on = if (lit) lcdRed else 0xFF1E0D0A.toInt(); val off = if (lit) 0xFF2A0C08.toInt() else 0xFF140807.toInt()
        val txt = if (tach) s.clock else String.format("%06d", (s.odometer.toLong() % 1000000))
        val sh = lh * 0.62f
        val tw = Kit.sevenSegWidth(txt, sh)
        Kit.sevenSeg(c, txt, cx - tw / 2, ly + (lh - sh) / 2, sh, on, off)
        if (!tach) {
            tp.textSize = R * 0.055f; tp.color = on
            c.drawText("km", cx + lw / 2 - R * 0.06f, ly + lh * 0.95f, tp)
            // trip
            val trip = String.format("%5.1f", s.trip % 1000.0)
            val sh2 = lh * 0.42f
            val tw2 = Kit.sevenSegWidth(trip, sh2)
            p.color = 0xFF0E0605.toInt()
            c.drawRoundRect(RectF(cx - lw * 0.35f, ly + lh * 1.08f, cx + lw * 0.35f, ly + lh * 1.75f), R * 0.02f, R * 0.02f, p)
            Kit.sevenSeg(c, trip, cx - tw2 / 2, ly + lh * 1.14f, sh2, on, off)
        } else {
            tp.textSize = R * 0.05f; tp.color = on
            c.drawText("${s.outsideTemp}°C", cx, ly + lh * 1.55f, tp)
        }

        // aiguille + cache
        val v = if (tach) nTach.pos else nSpeed.pos
        Kit.needle(c, cx, cy, R * 0.86f, R * 0.17f, R * 0.05f, ang(v), if (lit) red else 0xFF8A1E12.toInt(), lit)
        p.style = Paint.Style.FILL; p.shader = Kit.faceGradient(cx, cy, R * 0.1f, 0xFF2A2A30.toInt(), 0xFF060607.toInt())
        c.drawCircle(cx, cy, R * 0.1f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.01f; p.color = 0xFF3A3A40.toInt(); c.drawCircle(cx, cy, R * 0.1f, p)
    }
}
