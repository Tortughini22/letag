package fr.motorsim.ui.cluster

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import fr.motorsim.model.VehicleLoader
import fr.motorsim.model.VehicleSpec

/**
 * Combiné analogique paramétrable — PROVISOIRE pour les véhicules dont la reproduction dédiée
 * n'est pas encore faite. Les couleurs, l'échelle, la zone rouge et la disposition viennent du
 * fichier du véhicule (clusterParams) pour s'approcher du modèle réel, mais ce n'est pas une copie fidèle.
 */
class AnalogCluster(spec: VehicleSpec) : ClusterRenderer(spec) {
    override val bespoke = false
    private val cp = spec.ui.clusterParams
    override val aspect = 2.5f
    private val tachMax = cp.f("tachMax", ((spec.engine.limiterRpm / 1000f) + 1f).toInt().toFloat())
    private val redFrom = cp.f("redFrom", spec.engine.redlineRpm / 1000f)
    private val speedMax = cp.f("speedMax", (((spec.chassis.topSpeedKmh + 30) / 20) * 20).toFloat().coerceAtLeast(160f))
    private val face = VehicleLoader.parseColor(cp.str("face", "#0A0A0C"))
    private val markCol = VehicleLoader.parseColor(cp.str("marks", "#F2F2F2"))
    /** Couleur des textes posés hors cadran (sur fond noir) : jamais sombre, même si le cadran est clair. */
    private val sideCol = if (Kit.luma(markCol) < 0.45f) VehicleLoader.parseColor(cp.str("glow", "#F2F2F2")).let { if (Kit.luma(it) < 0.45f) 0xFFF2F2F2.toInt() else it } else markCol
    private val glowCol = VehicleLoader.parseColor(cp.str("glow", "#FFFFFF"))
    private val needleCol = VehicleLoader.parseColor(cp.str("needle", "#FF3B1E"))
    private val tachLeft = cp.str("layout", "tach-left") == "tach-left"
    private val tachCenter = cp.str("layout", "") == "tach-center"
    private val speedCenter = cp.str("layout", "") == "speed-center"
    private val noTach = cp.bool("noTach", false)
    private val rings = cp.bool("chrome", true)
    private val nT = Needle(160f); private val nS = Needle(120f)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val H = r.height(); val W = r.width()
        val lit = s.ignition
        nT.update((s.rpm / 1000f).coerceIn(0f, tachMax), dt)
        nS.update(s.speed.coerceIn(0f, speedMax), dt)
        p.style = Paint.Style.FILL; p.shader = null; p.color = 0xFF060607.toInt()
        c.drawRoundRect(r, H * 0.2f, H * 0.2f, p)
        if (noTach) {
            val R = H * 0.46f
            gauge(c, r.centerX(), r.top + H * 0.5f, R, false, lit)
        } else if (speedCenter) {
            val R = H * 0.48f
            gauge(c, r.centerX(), r.top + H * 0.5f, R, false, lit)
            gauge(c, r.centerX() - R * 1.75f, r.top + H * 0.55f, R * 0.65f, true, lit)
            digital(c, r.centerX() + R * 1.7f, r.top + H * 0.5f, R * 0.6f, s, lit)
        } else if (tachCenter) {
            val R = H * 0.48f
            gauge(c, r.centerX(), r.top + H * 0.5f, R, true, lit)
            gauge(c, r.centerX() - R * 1.75f, r.top + H * 0.55f, R * 0.65f, false, lit)
            digital(c, r.centerX() + R * 1.7f, r.top + H * 0.5f, R * 0.6f, s, lit)
        } else {
            val R = H * 0.46f
            val lx = r.centerX() - R * 1.15f; val rx = r.centerX() + R * 1.15f
            gauge(c, if (tachLeft) lx else rx, r.top + H * 0.5f, R, true, lit)
            gauge(c, if (tachLeft) rx else lx, r.top + H * 0.5f, R, false, lit)
            gearBox(c, r.centerX(), r.top + H * 0.5f, H * 0.11f, s, lit)
        }
        // témoins
        val check = lit && s.ignitionTime < 3f
        val list = listOf(Icons.K.BRAKE to (lit && s.handbrake), Icons.K.BATTERY to s.battWarn, Icons.K.OIL to s.oilWarn,
            Icons.K.GLOW to s.glow, Icons.K.ENGINE to (lit && !s.running && s.ignitionTime < 5f))
        var x = r.centerX() - 2f * H * 0.09f
        for ((k, on) in list) {
            Icons.draw(c, k, x, r.bottom - H * 0.08f, H * 0.065f, if (on || check) (if (k == Icons.K.GLOW || k == Icons.K.ENGINE) 0xFFFFA000.toInt() else 0xFFFF2A1A.toInt()) else 0xFF18181B.toInt())
            x += H * 0.09f
        }
        tp.textSize = H * 0.04f; tp.typeface = Kit.condensed; tp.color = 0xFF55565C.toInt()
        tp.textAlign = Paint.Align.RIGHT
        c.drawText("compteur générique provisoire", r.right - H * 0.04f, r.bottom - H * 0.035f, tp)
        tp.textAlign = Paint.Align.CENTER
    }

    private fun gearBox(c: Canvas, cx: Float, cy: Float, sz: Float, s: ClusterState, lit: Boolean) {
        if (!lit) return
        tp.typeface = Kit.condensedBold; tp.textSize = sz * 1.4f; tp.color = sideCol
        Kit.textCentered(c, s.gear, cx, cy, tp)
        tp.textSize = sz * 0.45f; tp.typeface = Kit.condensed
        Kit.textCentered(c, String.format("%06d", s.odometer.toLong()), cx, cy + sz * 1.3f, tp)
    }

    private fun digital(c: Canvas, cx: Float, cy: Float, R: Float, s: ClusterState, lit: Boolean) {
        if (!lit) return
        tp.typeface = Kit.condensedBold; tp.textSize = R * 0.6f; tp.color = sideCol
        Kit.textCentered(c, s.gear, cx, cy - R * 0.2f, tp)
        tp.textSize = R * 0.25f; tp.typeface = Kit.condensed
        Kit.textCentered(c, "${(s.coolant).toInt()}°C   ${(s.fuel * 100).toInt()}%", cx, cy + R * 0.45f, tp)
    }

    private fun gauge(c: Canvas, cx: Float, cy: Float, R: Float, tach: Boolean, lit: Boolean) {
        p.style = Paint.Style.FILL; p.shader = Kit.faceGradient(cx, cy, R, Kit.mix(face, 0xFFFFFFFF.toInt(), 0.06f), face)
        c.drawCircle(cx, cy, R, p); p.shader = null
        if (rings) Kit.metalRing(c, cx, cy, R, R * 0.04f, if (lit) 1f else 0.6f)
        val max = if (tach) tachMax else speedMax
        val a0 = 135f; val sw = 270f
        fun ang(v: Float) = a0 + sw * v / max
        val mark = if (lit) markCol else Kit.mix(markCol, 0xFF000000.toInt(), 0.55f)
        val step = if (max > 300f) 50f else 20f
        val majors = if (tach) max.toInt() else (max / step).toInt()
        p.style = Paint.Style.STROKE
        if (lit) p.setShadowLayer(R * 0.015f, 0f, 0f, glowCol)
        for (i in 0..majors * 2) {
            val v = max * i / (majors * 2); val a = ang(v); val major = i % 2 == 0
            p.strokeWidth = if (major) R * 0.025f else R * 0.012f
            p.color = if (tach && v >= redFrom) 0xFFE02020.toInt() else mark
            c.drawLine(Kit.px(cx, R * 0.92f, a), Kit.py(cy, R * 0.92f, a), Kit.px(cx, R * (if (major) 0.78f else 0.85f), a), Kit.py(cy, R * (if (major) 0.78f else 0.85f), a), p)
        }
        p.clearShadowLayer()
        tp.typeface = Kit.medium; tp.textSize = R * (if (tach) 0.15f else 0.11f)
        for (i in 0..majors) {
            val v = if (tach) i.toFloat() else i * step
            tp.color = if (tach && v >= redFrom) 0xFFE02020.toInt() else mark
            Kit.textCentered(c, if (tach) "$i" else "${v.toInt()}", Kit.px(cx, R * 0.62f, ang(v)), Kit.py(cy, R * 0.62f, ang(v)), tp)
        }
        tp.textSize = R * 0.07f; tp.color = mark
        Kit.textCentered(c, if (tach) "x1000 rpm" else "km/h", cx, cy + R * 0.35f, tp)
        Kit.needle(c, cx, cy, R * 0.85f, R * 0.15f, R * 0.045f, ang(if (tach) nT.pos else nS.pos), needleCol, lit)
        p.style = Paint.Style.FILL; p.color = 0xFF111114.toInt(); c.drawCircle(cx, cy, R * 0.09f, p)
    }
}

/** Écran numérique générique — PROVISOIRE (voitures récentes à combiné TFT). */
class GenericDigitalCluster(spec: VehicleSpec) : ClusterRenderer(spec) {
    override val bespoke = false
    private val cp = spec.ui.clusterParams
    private val tachMax = cp.f("tachMax", ((spec.engine.limiterRpm / 1000f) + 1f).toInt().toFloat())
    private val redFrom = cp.f("redFrom", spec.engine.redlineRpm / 1000f)
    private val accent = VehicleLoader.parseColor(cp.str("accent", "#E8E8E8"))
    private val n = Needle(200f)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val H = r.height()
        p.style = Paint.Style.FILL; p.shader = null; p.color = 0xFF000000.toInt(); c.drawRoundRect(r, H * 0.05f, H * 0.05f, p)
        if (!s.ignition) return
        n.update((s.rpm / 1000f).coerceIn(0f, tachMax), dt)
        val cx = r.centerX(); val cy = r.top + H * 0.55f; val R = H * 0.44f
        val a0 = 135f; val sw = 270f
        val box = RectF(cx - R, cy - R, cx + R, cy + R)
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.08f
        p.color = 0xFF202226.toInt(); c.drawArc(box, a0, sw, false, p)
        p.color = 0xFFE02020.toInt(); c.drawArc(box, a0 + sw * redFrom / tachMax, sw * (1 - redFrom / tachMax), false, p)
        p.color = accent; c.drawArc(box, a0, sw * n.pos / tachMax, false, p)
        tp.typeface = Kit.condensed; tp.textSize = R * 0.13f; tp.color = 0xFFDDDDDD.toInt()
        for (k in 0..tachMax.toInt()) { val a = a0 + sw * k / tachMax; Kit.textCentered(c, "$k", Kit.px(cx, R * 0.75f, a), Kit.py(cy, R * 0.75f, a), tp) }
        tp.typeface = Kit.condensedBold; tp.textSize = R * 0.5f; tp.color = 0xFFFFFFFF.toInt()
        Kit.textCentered(c, s.gear, cx, cy - R * 0.05f, tp)
        tp.textSize = R * 0.2f
        Kit.textCentered(c, "${s.speed.toInt()} km/h", cx, cy + R * 0.42f, tp)
        tp.typeface = Kit.condensed; tp.textSize = H * 0.045f; tp.color = 0xFF66686E.toInt()
        tp.textAlign = Paint.Align.RIGHT
        c.drawText("compteur générique provisoire", r.right - H * 0.04f, r.bottom - H * 0.035f, tp)
        tp.textAlign = Paint.Align.CENTER
        tp.color = 0xFFBBBBBB.toInt()
        Kit.textCentered(c, "${s.coolant.toInt()}°C", r.left + r.width() * 0.15f, cy, tp)
        Kit.textCentered(c, "${(s.fuel * 100).toInt()}%", r.right - r.width() * 0.15f, cy, tp)
        if (s.modeName.isNotEmpty()) Kit.textCentered(c, s.modeName, cx, r.bottom - H * 0.05f, tp)
    }
}
