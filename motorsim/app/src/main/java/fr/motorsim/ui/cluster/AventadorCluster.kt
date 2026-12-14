package fr.motorsim.ui.cluster

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.material.Materials
import kotlin.math.cos
import kotlin.math.sin

/**
 * Aventador LP 780-4 Ultimae — combiné TFT dans un cadre noir vissé à touches SET / 0.0, avec deux
 * petits écrans latéraux. Dessiné d'après les photos V6 : img010 (accueil : cercle crénelé, tunnel de
 * lignes bleues, ailes lumineuses horizontales, inscription AVENTADOR / ULTIMAE soulignée), img008
 * (STRADA : compte-tours circulaire 0–10, chiffres 6–10 rouges, index rouge du régime, grand « N »
 * italique et « A », odomètre à gauche, vitesse à droite, jauges verticales sur les écrans latéraux),
 * img005 (CORSA : grand arc en haut, rapport rouge, traînée orange jusqu'au régime, accéléromètre).
 *
 * SPORT : même composition que STRADA, chiffre du rapport en jaune (essai Gigazine de l'Aventador S, 2017 :
 * « pas de grand changement, mais la couleur du rapport devient jaune »). EGO : aucune source sur un écran
 * propre ; la composition STRADA est gardée, sans couleur inventée, avec les réglages choisis (traction,
 * direction, suspension) écrits sous le compte-tours.
 * Hypothèses (non visibles sur les photos) :
 * zone rouge abaissée à 6 000 tr/min moteur froid (la photo img008 la montre ainsi), 8 500 à chaud.
 */
class AventadorCluster(spec: VehicleSpec) : LamboTft(spec) {
    override val aspect = 3.0f
    private val power = ScreenPower()
    private val fade = Crossfade()
    private var phase = 0f
    private var lastSpeed = 0f; private var gLong = 0f
    private val range = spec.ui.clusterParams.f("rangeKm", 380f)
    private val blue = 0xFF2E8BFF.toInt()

    private fun modeName(m: Int) = spec.trans.modes.getOrElse(m) { "STRADA" }
    private fun accent(m: Int) = when (modeName(m)) { "SPORT" -> 0xFFFFC81E.toInt(); "CORSA" -> 0xFFFF2236.toInt(); else -> 0xFFFFFFFF.toInt() }
    private fun red(s: ClusterState) = if (s.coolant < 60f) 6f else redFrom

    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val H = r.height(); val W = r.width()
        val lit = power.update(s.ignition, dt)
        fade.update(s.mode, dt)
        phase += dt
        if (dt > 0f) gLong += ((s.speed - lastSpeed) / 3.6f / dt / 9.81f - gLong) * kotlin.math.min(1f, dt * 4f)
        lastSpeed = s.speed

        // ---- cadre en plastique noir grainé, chanfreins, vis
        val frame = Scr.poly(r, 0.03f, 0.10f, 0.97f, 0.10f, 1.0f, 0.55f, 0.94f, 0.92f, 0.60f, 0.92f, 0.56f, 1.0f, 0.44f, 1.0f, 0.40f, 0.92f, 0.06f, 0.92f, 0.0f, 0.55f)
        Scr.hood(c, frame, r, Materials.Kind.PLASTIC_GRAIN, 0xFF1A1B1E.toInt(), H / 700f)
        Scr.lip(c, frame, r, H * 0.02f)
        for ((u, v) in listOf(0.06f to 0.16f, 0.94f to 0.16f, 0.03f to 0.55f, 0.97f to 0.55f, 0.08f to 0.86f, 0.92f to 0.86f, 0.36f to 0.14f, 0.64f to 0.14f))
            Scr.screw(c, r.left + W * u, r.top + H * v, H * 0.018f)
        key(c, r.left + W * 0.465f, r.top + H * 0.955f, H, "SET")
        key(c, r.left + W * 0.535f, r.top + H * 0.955f, H, "0.0")

        val main = RectF(r.left + W * 0.17f, r.top + H * 0.17f, r.right - W * 0.17f, r.top + H * 0.88f)
        val mainP = Scr.poly(main, 0.0f, 0.0f, 1.0f, 0.0f, 1.0f, 0.78f, 0.93f, 1.0f, 0.07f, 1.0f, 0.0f, 0.78f)
        val left = RectF(r.left + W * 0.045f, r.top + H * 0.30f, r.left + W * 0.155f, r.top + H * 0.84f)
        val right = RectF(r.right - W * 0.155f, r.top + H * 0.30f, r.right - W * 0.045f, r.top + H * 0.84f)
        val leftP = Scr.poly(left, 0.0f, 0.0f, 1.0f, 0.0f, 1.0f, 1.0f, 0.12f, 1.0f, 0.0f, 0.85f)
        val rightP = Scr.poly(right, 0.0f, 0.0f, 1.0f, 0.0f, 1.0f, 0.85f, 0.88f, 1.0f, 0.0f, 1.0f)
        p.style = Paint.Style.FILL; p.shader = null; p.color = 0xFF020203.toInt()
        for (path in listOf(mainP, leftP, rightP)) { c.drawPath(path, p) }
        for ((path, rr) in listOf(mainP to main, leftP to left, rightP to right)) Scr.lip(c, path, rr, H * 0.018f)

        if (lit > 0f) {
            val t = s.ignitionTime
            val intro = !s.running && t < 2.6f && power.offFor == 0f
            c.save(); c.clipPath(mainP)
            if (intro) welcome(c, main, s, t, lit)
            else {
                val build = if (s.running) 1f else ((t - 2.6f) / 0.4f).coerceIn(0f, 1f)
                val sw = if (s.running) 0f else Kit.sweep(t - 2.8f, 1.2f)
                nR.update((if (sw > 0f) sw * tachMax else s.rpm / 1000f).coerceIn(0f, tachMax), dt)
                val a = lit * (0.35f + 0.65f * build)
                val k = fade.k
                if (fade.from != fade.to && k < 1f) { page(c, main, s, fade.from, a * (1 - k)); page(c, main, s, fade.to, a * k) }
                else page(c, main, s, fade.to, a)
            }
            c.restore()
            c.save(); c.clipPath(leftP); sideLeft(c, left, s, lit); c.restore()
            c.save(); c.clipPath(rightP); sideRight(c, right, s, lit); c.restore()
        }
        for ((path, rr) in listOf(mainP to main, leftP to left, rightP to right)) Scr.glass(c, path, rr)
    }

    private fun key(c: Canvas, x: Float, y: Float, H: Float, s: String) {
        val w = H * 0.07f; val h = H * 0.035f
        val path = Path().apply { moveTo(x - w, y + h); lineTo(x - w * 0.8f, y - h); lineTo(x + w * 0.8f, y - h); lineTo(x + w, y + h); close() }
        p.style = Paint.Style.FILL; p.shader = LinearGradient(0f, y - h, 0f, y + h, 0xFF3A3B3F.toInt(), 0xFF0E0E10.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, p); p.shader = null
        Scr.text(c, s, x, y, h * 1.1f, 0xFFD8D8DC.toInt(), bold = true)
    }

    private fun backdrop(c: Canvas, r: RectF, a: Float, vy: Float = r.centerY()) {
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(r.centerX(), vy, r.width() * 0.6f, intArrayOf(Scr.a(0xFF0A1830.toInt(), a), Scr.a(0xFF040A16.toInt(), a), Scr.a(0xFF010205.toInt(), a)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
        Scr.tunnel(c, r, r.centerX(), vy, blue, a, phase * 0.6f)
    }

    /** Ailes lumineuses horizontales de part et d'autre du cercle (img008/img010). */
    private fun wings(c: Canvas, r: RectF, cx: Float, R: Float, a: Float) {
        val H = r.height()
        p.style = Paint.Style.STROKE
        for ((v, bend) in listOf(0.24f to 1f, 0.42f to 0f, 0.56f to 0f, 0.74f to -1f)) {
            val y = r.top + H * v
            for (side in floatArrayOf(-1f, 1f)) {
                val x0 = cx + side * R * 1.02f; val x1 = if (side < 0) r.left + r.width() * 0.04f else r.right - r.width() * 0.04f
                val path = Path().apply { moveTo(x0, y + bend * H * 0.04f); lineTo(x0 + side * R * 0.25f, y); lineTo(x1, y) }
                p.strokeWidth = H * 0.018f; p.color = Scr.a(blue, a * 0.25f); c.drawPath(path, p)
                p.strokeWidth = H * 0.006f
                p.shader = LinearGradient(x0, y, x1, y, Scr.a(0xFFBFE2FF.toInt(), a), Scr.a(blue, a * 0.5f), Shader.TileMode.CLAMP)
                c.drawPath(path, p); p.shader = null
            }
        }
        p.style = Paint.Style.FILL
    }

    private fun welcome(c: Canvas, r: RectF, s: ClusterState, t: Float, lit: Float) {
        val H = r.height()
        backdrop(c, r, lit)
        val cx = r.centerX(); val cy = r.centerY(); val R = H * 0.46f
        val grow = Kit.easeInOut((t / 0.8f).coerceIn(0f, 1f))
        Scr.serrated(c, cx, cy, R * grow, 36, R * 0.03f, -90f, 360f * grow, Scr.a(0xFFE0F0FF.toInt(), lit), H * 0.008f)
        wings(c, r, cx, R, lit * ((t - 0.4f) / 0.5f).coerceIn(0f, 1f))
        val a = lit * ((t - 0.8f) / 0.5f).coerceIn(0f, 1f) * (1f - ((t - 2.3f) / 0.3f).coerceIn(0f, 1f))
        Scr.text(c, "AVENTADOR", cx, cy + R * 0.42f, H * 0.085f, Scr.a(0xFFF4F6FA.toInt(), a), bold = true, spacing = 0.12f)
        val lw = R * 0.62f
        p.style = Paint.Style.FILL
        p.color = Scr.a(0xFF1FB45A.toInt(), a); c.drawRect(cx - lw, cy + R * 0.56f, cx - lw / 3, cy + R * 0.585f, p)
        p.color = Scr.a(0xFFF0F0F0.toInt(), a); c.drawRect(cx - lw / 3, cy + R * 0.56f, cx + lw / 3, cy + R * 0.585f, p)
        p.color = Scr.a(0xFFE8327A.toInt(), a); c.drawRect(cx + lw / 3, cy + R * 0.56f, cx + lw, cy + R * 0.585f, p)
        Scr.text(c, "ULTIMAE", cx, cy + R * 0.70f, H * 0.06f, Scr.a(0xFFD8DCE4.toInt(), a), spacing = 0.35f, tf = Kit.light)
        Scr.text(c, "%06d km".format(s.odometer.toLong()), r.left + r.width() * 0.13f, cy + R * 0.45f, H * 0.055f, Scr.a(0xFFFFFFFF.toInt(), lit), bold = true, italic = true)
        Scr.text(c, modeName(s.mode), r.left + r.width() * 0.75f, cy + R * 0.82f, H * 0.05f, Scr.a(0xFFFFFFFF.toInt(), lit), bold = true)
    }

    private fun page(c: Canvas, r: RectF, s: ClusterState, mode: Int, a: Float) {
        if (a <= 0.002f) return
        if (modeName(mode) == "CORSA") corsa(c, r, s, mode, a) else round(c, r, s, mode, a)
    }

    private fun round(c: Canvas, r: RectF, s: ClusterState, mode: Int, a: Float) {
        val H = r.height(); val W = r.width()
        val cx = r.centerX(); val cy = r.top + H * 0.50f; val R = H * 0.47f
        backdrop(c, r, a, cy)
        wings(c, r, cx, R, a)
        val acc = accent(mode)
        val redK = red(s)
        fun ang(v: Float) = 90f + 270f * v / tachMax
        // couronne crénelée et graduations
        Scr.serrated(c, cx, cy, R, 40, R * 0.035f, ang(0f), 270f, Scr.a(0xFFD6ECFF.toInt(), a), H * 0.007f)
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.006f; p.color = Scr.a(0xFFBFE2FF.toInt(), a)
        c.drawCircle(cx, cy, R * 0.62f, p)
        val ring = RectF(cx - R * 0.93f, cy - R * 0.93f, cx + R * 0.93f, cy + R * 0.93f)
        p.strokeWidth = R * 0.05f; p.color = Scr.a(0xFFE0182A.toInt(), a)
        c.drawArc(ring, ang(redK), ang(tachMax) - ang(redK), false, p)
        val n = (tachMax * 5).toInt()
        for (i in 0..n) {
            val v = tachMax * i / n; val g = Kit.rad(ang(v)); val major = i % 5 == 0
            p.strokeWidth = H * (if (major) 0.008f else 0.004f)
            p.color = Scr.a(if (v >= redK) 0xFFFF3A48.toInt() else 0xFFE6F2FF.toInt(), a)
            val r0 = R * (if (major) 0.86f else 0.89f)
            c.drawLine(cx + r0 * cos(g), cy + r0 * sin(g), cx + R * 0.95f * cos(g), cy + R * 0.95f * sin(g), p)
        }
        p.style = Paint.Style.FILL
        for (k in 0..tachMax.toInt()) {
            val g = ang(k.toFloat())
            Scr.text(c, "$k", Kit.px(cx, R * 0.75f, g), Kit.py(cy, R * 0.75f, g), R * 0.16f,
                Scr.a(if (k >= redK) 0xFFFF2E40.toInt() else 0xFFFFFFFF.toInt(), a), bold = true)
        }
        Scr.text(c, "RPM x 1000", cx, cy - R * 0.42f, R * 0.075f, Scr.a(0xFFFFFFFF.toInt(), a))
        // index rouge du régime
        val g = Kit.rad(ang(nR.pos))
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT
        p.strokeWidth = H * 0.03f; p.color = Scr.a(0x55FF1A2E, a)
        c.drawLine(cx + R * 0.64f * cos(g), cy + R * 0.64f * sin(g), cx + R * 1.0f * cos(g), cy + R * 1.0f * sin(g), p)
        p.strokeWidth = H * 0.010f; p.color = Scr.a(0xFFFF2236.toInt(), a)
        c.drawLine(cx + R * 0.64f * cos(g), cy + R * 0.64f * sin(g), cx + R * 1.0f * cos(g), cy + R * 1.0f * sin(g), p)
        p.style = Paint.Style.FILL
        // rapport
        val cur = if (s.selector == 'P') "P" else s.gear
        Scr.gear(c, cur, cx - R * 0.02f, cy + R * 0.03f, R * 0.36f, acc, 0xCC050A14.toInt(), 0.7f, a, 0.08f)
        Scr.gear(c, if (s.manual) "M" else "A", cx + R * 0.40f, cy + R * 0.05f, R * 0.11f, acc, 0, 0.4f, a, 0.10f)
        Scr.text(c, modeName(mode), cx + R * 0.55f, cy + R * 0.86f, R * 0.11f, Scr.a(if (mode == 0) 0xFFFFFFFF.toInt() else acc, a), bold = true)
        if (modeName(mode) == "EGO" && s.modeSummary.isNotBlank())
            Scr.text(c, s.modeSummary, cx, cy + R * 1.0f, R * 0.075f, Scr.a(0xFFCFE6FF.toInt(), a))
        Scr.text(c, "%06d km".format(s.odometer.toLong()), r.left + W * 0.13f, cy + R * 0.62f, H * 0.055f, Scr.a(0xFFFFFFFF.toInt(), a), bold = true, italic = true)
        Scr.text(c, "${s.speed.toInt()}", r.right - W * 0.17f, cy + R * 0.62f, H * 0.11f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.RIGHT, bold = true, italic = true)
        Scr.text(c, "km/h", r.right - W * 0.165f, cy + R * 0.58f, H * 0.05f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.LEFT, bold = true)
        warnings(c, cx, r.top + H * 0.07f, H * 0.05f, s)
        if (s.ignition && s.handbrake) Icons.draw(c, Icons.K.PARK, r.left + W * 0.10f, r.top + H * 0.15f, H * 0.07f, Scr.a(0xFFFF2A1A.toInt(), a))
    }

    private fun corsa(c: Canvas, r: RectF, s: ClusterState, mode: Int, a: Float) {
        val H = r.height(); val W = r.width()
        backdrop(c, r, a, r.top + H * 0.55f)
        val cx = r.centerX(); val cy = r.top + H * 1.30f; val R = H * 1.18f
        val a0 = 200f; val sweep = 140f
        fun ang(v: Float) = a0 + sweep * v / tachMax
        val redK = red(s)
        Scr.serrated(c, cx, cy, R, 60, H * 0.02f, a0, sweep, Scr.a(0xFFD6ECFF.toInt(), a), H * 0.007f)
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.006f; p.color = Scr.a(0xFF9CCBFF.toInt(), a)
        c.drawArc(RectF(cx - R * 0.86f, cy - R * 0.86f, cx + R * 0.86f, cy + R * 0.86f), a0, sweep, false, p)
        p.strokeWidth = H * 0.035f; p.color = Scr.a(0xFFE0182A.toInt(), a)
        c.drawArc(RectF(cx - R * 0.97f, cy - R * 0.97f, cx + R * 0.97f, cy + R * 0.97f), ang(redK), ang(tachMax) - ang(redK), false, p)
        // traînée orange jusqu'au régime (img005)
        val rv = nR.pos
        p.strokeWidth = R * 0.10f
        val p0 = a0 / 360f; val p1 = kotlin.math.max(ang(rv) / 360f, p0 + 0.002f)
        p.shader = android.graphics.SweepGradient(cx, cy, intArrayOf(0x00FF8A00, 0x00FF8A00, Scr.a(0xFFFFA020.toInt(), a * 0.75f), 0x00FF8A00, 0x00FF8A00),
            floatArrayOf(0f, p0, p1, (p1 + 0.001f).coerceAtMost(1f), 1f))
        c.drawArc(RectF(cx - R * 0.91f, cy - R * 0.91f, cx + R * 0.91f, cy + R * 0.91f), a0, ang(rv) - a0, false, p)
        p.shader = null
        val g = Kit.rad(ang(rv))
        p.strokeWidth = H * 0.012f; p.color = Scr.a(0xFFFF2236.toInt(), a)
        c.drawLine(cx + R * 0.84f * cos(g), cy + R * 0.84f * sin(g), cx + R * 1.0f * cos(g), cy + R * 1.0f * sin(g), p)
        p.style = Paint.Style.FILL
        for (k in 0..tachMax.toInt()) {
            val gg = ang(k.toFloat())
            Scr.text(c, "$k", Kit.px(cx, R * 1.07f, gg), Kit.py(cy, R * 1.07f, gg), H * 0.085f,
                Scr.a(if (k >= redK) 0xFFFF2E40.toInt() else 0xFFFFFFFF.toInt(), a), bold = true)
        }
        val cur = if (s.selector == 'P') "P" else s.gear
        Scr.gear(c, cur, cx + W * 0.04f, r.top + H * 0.56f, H * 0.28f, 0xFFFF2236.toInt(), 0xCC050A14.toInt(), 0.8f, a, 0.07f)
        Scr.text(c, "ESC", cx - W * 0.10f, r.top + H * 0.33f, H * 0.04f, Scr.a(0xFFFF2236.toInt(), a), bold = true)
        Scr.text(c, "CORSA", cx - W * 0.10f, r.top + H * 0.375f, H * 0.04f, Scr.a(0xFFFF2236.toInt(), a), bold = true)
        Scr.text(c, "CORSA", cx - W * 0.22f, r.top + H * 0.52f, H * 0.065f, Scr.a(0xFFFF2236.toInt(), a), bold = true)
        Scr.gear(c, if (s.manual) "M" else "A", cx + W * 0.19f, r.top + H * 0.52f, H * 0.075f, 0xFFFF2236.toInt(), 0, 0.4f, a, 0.10f)
        // accéléromètre
        val gy = r.top + H * 0.84f
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.006f; p.color = Scr.a(0xFFE6F2FF.toInt(), a)
        val trap = Path().apply { moveTo(cx - W * 0.10f, gy); lineTo(cx - W * 0.05f, gy - H * 0.05f); lineTo(cx + W * 0.05f, gy - H * 0.05f); lineTo(cx + W * 0.10f, gy); close() }
        c.drawPath(trap, p); p.style = Paint.Style.FILL
        Scr.text(c, "G", cx, gy - H * 0.025f, H * 0.04f, Scr.a(0xFFFFFFFF.toInt(), a), bold = true)
        Scr.text(c, "%.1f".format(kotlin.math.abs(gLong)), cx, gy - H * 0.09f, H * 0.035f, Scr.a(0xFFFFFFFF.toInt(), a))
        Scr.text(c, "0.0", cx - W * 0.14f, gy - H * 0.02f, H * 0.035f, Scr.a(0xFFFFFFFF.toInt(), a))
        Scr.text(c, "0.0", cx + W * 0.14f, gy - H * 0.02f, H * 0.035f, Scr.a(0xFFFFFFFF.toInt(), a))
        Scr.text(c, "%06d km".format(s.odometer.toLong()), r.left + W * 0.24f, r.top + H * 0.92f, H * 0.055f, Scr.a(0xFFFFFFFF.toInt(), a), bold = true, italic = true)
        Scr.text(c, "${s.speed.toInt()}", r.right - W * 0.28f, r.top + H * 0.90f, H * 0.11f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.RIGHT, bold = true, italic = true)
        Scr.text(c, "km/h", r.right - W * 0.275f, r.top + H * 0.87f, H * 0.05f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.LEFT, bold = true)
        if (s.manual && s.running && s.rpm > (redFrom - 0.4f) * 1000f && (phase * 8f).toInt() % 2 == 0) { p.color = Scr.a(0x38FF1A2E, a); c.drawRect(r, p) }
        warnings(c, cx, r.top + H * 0.93f, H * 0.045f, s)
    }

    /** Échelle verticale à barreaux (écrans latéraux img008). */
    private fun vScale(c: Canvas, x: Float, top: Float, bottom: Float, w: Float, v: Float, labels: List<String>, unit: String, a: Float) {
        val n = 16; val h = (bottom - top) / n
        p.style = Paint.Style.FILL
        for (i in 0 until n) {
            val y = bottom - (i + 1) * h
            val t = (i + 0.5f) / n
            val hot = t > 0.8f
            val on = t <= v.coerceIn(0f, 1f)
            p.color = Scr.a(if (hot) 0xFFE8303C.toInt() else if (on) 0xFFE8EEFA.toInt() else 0xFF3A4252.toInt(), a * (if (on || hot) 1f else 0.8f))
            c.drawRect(x, y + h * 0.25f, x + w * (if (i % 4 == 0) 1f else 0.6f), y + h * 0.75f, p)
        }
        p.color = Scr.a(0xFF8FA6C8.toInt(), a); c.drawRect(x - w * 0.12f, top, x - w * 0.04f, bottom, p)
        for ((i, s) in labels.withIndex()) {
            val y = bottom - (bottom - top) * i / (labels.size - 1f)
            Scr.text(c, s, x - w * 0.25f, y, h * 1.6f, Scr.a(if (i == labels.size - 1) 0xFFFF4050.toInt() else 0xFFE6ECF6.toInt(), a), Paint.Align.RIGHT, italic = true)
        }
        Scr.text(c, unit, x + w * 0.3f, top - h * 2.2f, h * 1.8f, Scr.a(0xFFFFFFFF.toInt(), a))
    }

    private fun sidePanel(c: Canvas, r: RectF, lit: Float) {
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, Scr.a(0xFF08101E.toInt(), lit), Scr.a(0xFF02040A.toInt(), lit), Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
    }

    private fun sideLeft(c: Canvas, r: RectF, s: ClusterState, lit: Float) {
        sidePanel(c, r, lit)
        val W = r.width(); val H = r.height()
        val oilT = s.coolant + if (s.running) 8f else 0f
        val oilP = if (s.running) (1.5f + s.rpm / 1000f).coerceAtMost(6.5f) else 0f
        Scr.text(c, s.clock, r.left + W * 0.5f, r.top + H * 0.10f, H * 0.075f, Scr.a(0xFFFFFFFF.toInt(), lit), bold = true)
        vScale(c, r.left + W * 0.30f, r.top + H * 0.38f, r.bottom - H * 0.08f, W * 0.18f, (oilT - 50f) / 80f, listOf("50", "", "130"), "°C", lit)
        vScale(c, r.left + W * 0.72f, r.top + H * 0.38f, r.bottom - H * 0.08f, W * 0.18f, oilP / 10f, listOf("0", "4", "10"), "Bar", lit)
        Icons.draw(c, Icons.K.OIL, r.left + W * 0.5f, r.top + H * 0.25f, H * 0.08f, Scr.a(0xFFE6ECF6.toInt(), lit))
    }

    private fun sideRight(c: Canvas, r: RectF, s: ClusterState, lit: Float) {
        sidePanel(c, r, lit)
        val W = r.width(); val H = r.height()
        Icons.draw(c, Icons.K.FUEL, r.left + W * 0.22f, r.top + H * 0.10f, H * 0.07f, Scr.a(0xFFFFFFFF.toInt(), lit))
        Scr.text(c, "${(s.fuel * range).toInt()} km", r.left + W * 0.62f, r.top + H * 0.10f, H * 0.075f, Scr.a(0xFFFFFFFF.toInt(), lit), bold = true, italic = true)
        vScale(c, r.left + W * 0.30f, r.top + H * 0.38f, r.bottom - H * 0.08f, W * 0.18f, (s.coolant - 50f) / 80f, listOf("50", "90", "130"), "°C", lit)
        vScale(c, r.left + W * 0.72f, r.top + H * 0.38f, r.bottom - H * 0.08f, W * 0.18f, s.fuel, listOf("0", "50", "100"), "%", lit)
        Icons.draw(c, Icons.K.COOLANT, r.left + W * 0.5f, r.top + H * 0.25f, H * 0.08f, Scr.a(0xFFE6ECF6.toInt(), lit))
    }
}
