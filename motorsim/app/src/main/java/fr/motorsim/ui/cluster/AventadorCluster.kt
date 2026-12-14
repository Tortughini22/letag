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
        // le tunnel accélère pendant un changement de mode (le décor « fonce » vers l'avant)
        val rush = if (fade.from != fade.to && fade.t < 1f) kotlin.math.sin(fade.t * Math.PI.toFloat()) else 0f
        phase += dt * (1f + 7f * rush)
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
            val intro = !s.running && t < INTRO && power.offFor == 0f
            c.save(); c.clipPath(mainP)
            if (intro) welcome(c, main, s, t, lit)
            else {
                // après l'accueil : le cercle de l'accueil devient le compte-tours, les graduations
                // se dessinent en tournant depuis 0 et l'index balaie l'échelle (hyp. de chronologie)
                val build = if (s.running) 1f else ((t - INTRO) / 0.5f).coerceIn(0f, 1f)
                val sw = if (s.running) 0f else Kit.sweep(t - INTRO - 0.3f, 1.2f)
                nR.update((if (sw > 0f) sw * tachMax else s.rpm / 1000f).coerceIn(0f, tachMax), dt)
                this.build = Kit.easeInOut(build)
                val a = lit * (0.35f + 0.65f * build)
                val k = fade.k
                if (fade.from != fade.to && k < 1f) {
                    // transition de mode : l'ancien écran file vers le conducteur et s'efface, le nouveau
                    // arrive du fond du tunnel (zoom 0,9 → 1) — pas un simple fondu (hyp. de mise en scène)
                    val cx = main.centerX(); val cy = main.centerY()
                    c.save(); val so = 1f + 0.22f * k; c.scale(so, so, cx, cy); page(c, main, s, fade.from, a * (1 - k) * (1 - k)); c.restore()
                    c.save(); val sn = 0.86f + 0.14f * k; c.scale(sn, sn, cx, cy); page(c, main, s, fade.to, a * k); c.restore()
                    // éclair bleu au point de fuite au milieu de la transition
                    p.style = Paint.Style.FILL
                    p.shader = RadialGradient(cx, cy, main.height() * 0.9f, intArrayOf(Scr.a(0xFFBFE4FF.toInt(), lit * rush * 0.55f), Scr.a(blue, lit * rush * 0.2f), 0), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
                    c.drawRect(main, p); p.shader = null
                } else page(c, main, s, fade.to, a)
            }
            c.restore()
            c.save(); c.clipPath(leftP); sideLeft(c, left, s, lit); c.restore()
            c.save(); c.clipPath(rightP); sideRight(c, right, s, lit); c.restore()
        }
        for ((path, rr) in listOf(mainP to main, leftP to left, rightP to right)) Scr.glass(c, path, rr)
    }

    private var build = 1f

    private fun key(c: Canvas, x: Float, y: Float, H: Float, s: String) {
        val w = H * 0.07f; val h = H * 0.035f
        val path = Path().apply { moveTo(x - w, y + h); lineTo(x - w * 0.8f, y - h); lineTo(x + w * 0.8f, y - h); lineTo(x + w, y + h); close() }
        p.style = Paint.Style.FILL; p.shader = LinearGradient(0f, y - h, 0f, y + h, 0xFF3A3B3F.toInt(), 0xFF0E0E10.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = h * 0.08f; p.color = 0x50FFFFFF
        c.drawLine(x - w * 0.78f, y - h * 0.92f, x + w * 0.78f, y - h * 0.92f, p); p.style = Paint.Style.FILL
        Scr.text(c, s, x, y, h * 1.1f, 0xFFD8D8DC.toInt(), bold = true)
    }

    /** Fond : noir bleuté, tunnel de lignes en perspective, brume bleue de part et d'autre du cadran (img009). */
    private fun backdrop(c: Canvas, r: RectF, a: Float, vy: Float = r.centerY(), haze: Boolean = true) {
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(r.centerX(), vy, r.width() * 0.6f, intArrayOf(Scr.a(0xFF0A1A36.toInt(), a), Scr.a(0xFF030A18.toInt(), a), Scr.a(0xFF010205.toInt(), a)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
        Scr.tunnel(c, r, r.centerX(), vy, blue, a, phase * 0.6f)
        if (haze) for (side in floatArrayOf(-1f, 1f)) {
            val hx = r.centerX() + side * r.height() * 0.62f
            c.save(); c.scale(1.6f, 1f, hx, vy)
            // img009 : halo bleu intense qui déborde du cadran de chaque côté
            p.shader = RadialGradient(hx, vy, r.height() * 0.42f, intArrayOf(Scr.a(0xFF3A8CFF.toInt(), a * 0.78f), Scr.a(0xFF1650C8.toInt(), a * 0.32f), 0), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(hx, vy, r.height() * 0.42f, p); c.restore()
        }
        p.shader = null
    }

    /** Trait néon : halo bleu large + âme blanche fine. */
    private fun neon(c: Canvas, path: Path, w: Float, a: Float, core: Int = 0xFFE6F4FF.toInt(), glow: Int = blue) {
        p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.MITER; p.strokeCap = Paint.Cap.BUTT; p.shader = null
        p.strokeWidth = w * 5f; p.color = Scr.a(glow, a * 0.12f); c.drawPath(path, p)
        p.strokeWidth = w * 2.4f; p.color = Scr.a(glow, a * 0.35f); c.drawPath(path, p)
        p.strokeWidth = w; p.color = Scr.a(core, a); c.drawPath(path, p)
        p.style = Paint.Style.FILL
    }

    /**
     * Couronne « crénelée » des cadrans Aventador (img009, img011) : un cercle interrompu par des
     * redans rectangulaires réguliers ([bumps] sur 360°), dessinée de [a0] sur [sweep] degrés.
     */
    private fun cog(R: Float, cx: Float, cy: Float, a0: Float, sweep: Float, bumps: Int, depth: Float): Path {
        val path = Path(); val step = 360f / bumps; val bw = step * 0.24f
        val end = a0 + sweep
        var first = true
        fun pt(rr: Float, d: Float) { val g = Kit.rad(d); val x = cx + rr * cos(g); val y = cy + rr * sin(g); if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y) }
        fun arc(rr: Float, d0: Float, d1: Float) { var d = d0; pt(rr, d); while (d < d1) { d = kotlin.math.min(d1, d + 2f); pt(rr, d) } }
        // redans indexés par un entier : pas d'accumulation d'erreurs (et donc pas de boucle sans fin)
        val k0 = kotlin.math.floor((a0 - a0) / step).toInt()
        var k = k0
        while (true) {
            val s0 = a0 + k * step
            if (s0 >= end) break
            val b0 = kotlin.math.max(a0, s0); val b1 = kotlin.math.min(end, s0 + bw)
            if (b1 > b0) { arc(R + depth, b0, b1); if (b1 < end) pt(R, b1) }
            val g0 = kotlin.math.max(a0, s0 + bw); val g1 = kotlin.math.min(end, s0 + step)
            if (g1 > g0) { arc(R, g0, g1); if (g1 < end) pt(R + depth, g1) }
            k++
            if (k - k0 > 400) break
        }
        return path
    }

    /** Ailes lumineuses horizontales de part et d'autre du cercle (img009/img011). */
    private fun wings(c: Canvas, r: RectF, cx: Float, R: Float, a: Float, reach: Float = 1f) {
        val H = r.height()
        for ((v, bend) in listOf(0.22f to 1f, 0.44f to 0f, 0.475f to 0f, 0.70f to -1f)) {
            val y = r.top + H * v
            for (side in floatArrayOf(-1f, 1f)) {
                val x0 = cx + side * R * 1.03f
                val xEnd = if (side < 0) r.left + r.width() * 0.05f else r.right - r.width() * 0.05f
                val x1 = x0 + (xEnd - x0) * reach
                val path = Path().apply { moveTo(x0, y + bend * H * 0.05f); lineTo(x0 + side * R * 0.18f, y); lineTo(x1, y) }
                // l'aile s'estompe vers le bord de l'écran (img009) : on peint le néon puis on l'efface en dégradé
                val l = c.saveLayer(r, null)
                neon(c, path, H * 0.006f, a)
                p.shader = LinearGradient(x0, 0f, x1, 0f, intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0x30000000), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
                p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
                c.drawRect(minOf(x0, x1) - H * 0.05f, y - H * 0.1f, maxOf(x0, x1) + H * 0.05f, y + H * 0.1f, p)
                p.xfermode = null; p.shader = null
                c.restoreToCount(l)
            }
        }
    }

    private fun welcome(c: Canvas, r: RectF, s: ClusterState, t: Float, lit: Float) {
        // Accueil (photo img011 : image fixe). Chronologie supposée : tunnel qui s'éclaire depuis le point
        // de fuite, couronne qui se trace depuis le bas des deux côtés, ailes qui s'étirent vers l'extérieur,
        // AVENTADOR qui se resserre, liseré tricolore tiré depuis le centre, ULTIMAE, puis passage au cadran.
        val H = r.height()
        val dawn = Kit.easeInOut((t / 0.7f).coerceIn(0f, 1f))
        backdrop(c, r, lit * dawn, haze = false)
        val cx = r.centerX(); val cy = r.centerY(); val R = H * 0.46f
        val draw = Kit.easeInOut(((t - 0.2f) / 0.7f).coerceIn(0f, 1f))
        if (draw > 0f) {
            neon(c, cog(R, cx, cy, 90f, 180f * draw, 14, R * 0.045f), H * 0.006f, lit)
            neon(c, cog(R, cx, cy, 90f - 180f * draw, 180f * draw, 14, R * 0.045f), H * 0.006f, lit)
        }
        val reach = Kit.easeInOut(((t - 0.6f) / 0.5f).coerceIn(0f, 1f))
        if (reach > 0f) wings(c, r, cx, R, lit, reach)
        val out = 1f - ((t - (INTRO - 0.35f)) / 0.35f).coerceIn(0f, 1f)
        val ta = lit * ((t - 0.9f) / 0.45f).coerceIn(0f, 1f) * out
        val sp = 0.32f - 0.14f * Kit.easeInOut(((t - 0.9f) / 0.8f).coerceIn(0f, 1f))
        Scr.text(c, "AVENTADOR", cx, cy + R * 0.42f, H * 0.075f, Scr.a(0xFFF4F6FA.toInt(), ta), spacing = sp, tf = Fonts.euro)
        val line = Kit.easeInOut(((t - 1.25f) / 0.45f).coerceIn(0f, 1f))
        if (line > 0f) {
            val lw = R * 0.56f * line; val y0 = cy + R * 0.555f; val hh = R * 0.022f
            p.style = Paint.Style.FILL; p.shader = null
            p.color = Scr.a(0xFF1FB45A.toInt(), lit * out); c.drawRect(cx - lw, y0, cx - lw / 3 - R * 0.02f, y0 + hh, p)
            p.color = Scr.a(0xFFF0F0F0.toInt(), lit * out); c.drawRect(cx - lw / 3, y0, cx + lw / 3, y0 + hh, p)
            p.color = Scr.a(0xFFE8327A.toInt(), lit * out); c.drawRect(cx + lw / 3 + R * 0.02f, y0, cx + lw, y0 + hh, p)
        }
        Scr.text(c, "ULTIMAE", cx, cy + R * 0.71f, H * 0.05f, Scr.a(0xFFD8DCE4.toInt(), lit * ((t - 1.5f) / 0.4f).coerceIn(0f, 1f) * out), spacing = 0.22f, tf = Fonts.euro)
        val info = lit * ((t - 0.5f) / 0.5f).coerceIn(0f, 1f)
        Scr.text(c, "%06d km".format(s.odometer.toLong()), r.left + r.width() * 0.14f, cy + R * 0.45f, H * 0.055f, Scr.a(0xFFFFFFFF.toInt(), info), bold = true, italic = true, tf = Fonts.exoItalic)
        Scr.text(c, modeName(s.mode), cx + R * 0.95f, cy + R * 0.82f, H * 0.05f, Scr.a(0xFFFFFFFF.toInt(), info), bold = true)
    }

    private fun page(c: Canvas, r: RectF, s: ClusterState, mode: Int, a: Float) {
        if (a <= 0.002f) return
        if (modeName(mode) == "CORSA") corsa(c, r, s, mode, a) else round(c, r, s, mode, a)
    }

    /** STRADA / SPORT / EGO : cadran circulaire crénelé (img009). */
    private fun round(c: Canvas, r: RectF, s: ClusterState, mode: Int, a: Float) {
        val H = r.height(); val W = r.width()
        val cx = r.centerX(); val cy = r.top + H * 0.50f; val R = H * 0.47f
        backdrop(c, r, a, cy)
        wings(c, r, cx, R, a)
        val acc = accent(mode)
        val redK = red(s)
        val b = build
        fun ang(v: Float) = 90f + 270f * v / tachMax
        val rIn = R * 0.66f; val rOut = R * 0.95f
        // fond de la couronne : bleu nuit translucide, le tunnel reste visible au centre
        p.style = Paint.Style.STROKE; p.shader = null
        p.strokeWidth = rOut - rIn; p.color = Scr.a(0xC0040C1E.toInt(), a)
        c.drawCircle(cx, cy, (rIn + rOut) / 2, p)
        // graduations radiales fines (bleu clair) et zone rouge en hachures denses (6/8,5 → 10)
        val n = (tachMax * 10).toInt()
        val shown = (n * b).toInt()
        for (i in 0..shown) {
            val v = tachMax * i / n; val g = Kit.rad(ang(v)); val major = i % 10 == 0
            val hot = v >= redK
            p.strokeWidth = H * (if (major) 0.007f else if (hot) 0.0045f else 0.0025f)
            p.color = Scr.a(if (hot) 0xFFFF2A3A.toInt() else if (major) 0xFFE6F2FF.toInt() else 0xFF5E8CCC.toInt(), a * (if (hot || major) 1f else 0.8f))
            val r0 = if (major) rIn + (rOut - rIn) * 0.55f else if (hot) rIn + (rOut - rIn) * 0.35f else rIn + (rOut - rIn) * 0.75f
            c.drawLine(cx + r0 * cos(g), cy + r0 * sin(g), cx + rOut * cos(g), cy + rOut * sin(g), p)
        }
        // filets : bord intérieur, bord rouge extérieur de la zone rouge, couronne crénelée
        neon(c, Path().apply { addArc(RectF(cx - rIn, cy - rIn, cx + rIn, cy + rIn), ang(0f), 270f * b) }, H * 0.004f, a * 0.9f)
        neon(c, Path().apply { addArc(RectF(cx - rOut, cy - rOut, cx + rOut, cy + rOut), ang(redK), (ang(tachMax) - ang(redK)) * b) }, H * 0.006f, a, 0xFFFF3646.toInt(), 0xFFFF1A2E.toInt())
        neon(c, cog(R, cx, cy, ang(0f), 270f * b, 14, R * 0.032f), H * 0.006f, a)
        // chiffres : blancs, rouges dans la zone rouge (police carrée large)
        for (k in 0..tachMax.toInt()) {
            if (k > tachMax * b + 0.01f) continue
            val g = ang(k.toFloat()); val rr = rIn + (rOut - rIn) * 0.30f
            Scr.text(c, "$k", Kit.px(cx, rr, g), Kit.py(cy, rr, g), R * 0.15f,
                Scr.a(if (k >= redK) 0xFFFF2E40.toInt() else 0xFFFFFFFF.toInt(), a), tf = Fonts.euro, weight = 0.06f)
        }
        Scr.text(c, "RPM x 1000", cx, cy - R * 0.43f, R * 0.075f, Scr.a(0xFFFFFFFF.toInt(), a), tf = Fonts.din)
        // index rouge du régime : trait radial qui traverse la couronne, avec halo
        val g = Kit.rad(ang(nR.pos))
        val x0 = cx + rIn * 0.97f * cos(g); val y0 = cy + rIn * 0.97f * sin(g); val x1 = cx + R * 1.06f * cos(g); val y1 = cy + R * 1.06f * sin(g)
        neon(c, Path().apply { moveTo(x0, y0); lineTo(x1, y1) }, H * 0.010f, a, 0xFFFF3040.toInt(), 0xFFFF1A2E.toInt())
        // rapport : grand caractère italique, contour épais, intérieur sombre laissant voir le tunnel
        val cur = if (s.selector == 'P') "P" else s.gear
        Scr.gear(c, cur, cx - R * 0.02f, cy + R * 0.03f, R * 0.36f, acc, 0xB0040A16.toInt(), 0.7f, a, 0.075f, Fonts.exoItalic, 1.12f)
        Scr.gear(c, if (s.manual) "M" else "A", cx + R * 0.41f, cy + R * 0.05f, R * 0.11f, acc, 0, 0.4f, a, 0.10f, Fonts.exoItalic)
        // « 0 STRADA » : nom du mode accolé au pied de l'échelle
        Scr.text(c, modeName(mode), cx + R * 0.12f, cy + R * 0.84f, R * 0.11f, Scr.a(if (mode == 0) 0xFFFFFFFF.toInt() else acc, a), Paint.Align.LEFT, bold = true)
        if (modeName(mode) == "EGO" && s.modeSummary.isNotBlank())
            Scr.text(c, s.modeSummary, cx, cy + R * 0.40f, R * 0.07f, Scr.a(0xFFCFE6FF.toInt(), a))
        // odomètre (gauche) et vitesse (droite), sous les ailes
        Scr.text(c, "%06d km".format(s.odometer.toLong()), r.left + W * 0.14f, cy + R * 0.62f, H * 0.055f, Scr.a(0xFFFFFFFF.toInt(), a), bold = true, italic = true, tf = Fonts.exoItalic)
        Scr.text(c, "${s.speed.toInt()}", r.right - W * 0.17f, cy + R * 0.64f, H * 0.12f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.RIGHT, italic = true, tf = Fonts.exoItalic)
        Scr.text(c, "km/h", r.right - W * 0.165f, cy + R * 0.56f, H * 0.05f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.LEFT, bold = true)
        warnings(c, cx, r.top + H * 0.07f, H * 0.05f, s)
        if (s.ignition && s.handbrake) Icons.draw(c, Icons.K.PARK, r.left + W * 0.10f, r.top + H * 0.15f, H * 0.07f, Scr.a(0xFFFF2A1A.toInt(), a))
    }

    /** CORSA : grand arc crénelé sur toute la largeur, chiffres dans la bande, rapport rouge (img006). */
    private fun corsa(c: Canvas, r: RectF, s: ClusterState, mode: Int, a: Float) {
        val H = r.height(); val W = r.width()
        backdrop(c, r, a, r.top + H * 0.55f, haze = false)
        // géométrie relevée sur img006 : « 5 » au sommet, « 0 » à ≈ 61° à gauche du sommet, rayon ≈ hauteur d'écran
        val cx = r.centerX(); val cy = r.top + H * 1.12f; val R = H * 1.02f
        val a0 = 209f; val sweep = 122f
        fun ang(v: Float) = a0 + sweep * v / tachMax
        val redK = red(s); val b = build
        val rIn = R * 0.84f; val rOut = R * 0.985f
        p.style = Paint.Style.STROKE; p.shader = null
        p.strokeWidth = rOut - rIn; p.color = Scr.a(0xB0040C1E.toInt(), a)
        c.drawArc(RectF(cx - (rIn + rOut) / 2, cy - (rIn + rOut) / 2, cx + (rIn + rOut) / 2, cy + (rIn + rOut) / 2), a0, sweep * b, false, p)
        // lueur ambrée dans la bande, du début de l'échelle jusqu'au régime (img006 : orange vers l'index)
        val rv = nR.pos
        val p0 = a0 / 360f; val p1 = kotlin.math.max(ang(rv) / 360f, p0 + 0.002f)
        p.strokeWidth = rOut - rIn
        p.shader = android.graphics.SweepGradient(cx, cy, intArrayOf(0x00FF8A00, 0x00FF8A00, Scr.a(0x30FF9A20, a), Scr.a(0xD0FFB040.toInt(), a), 0x00FF8A00, 0x00FF8A00),
            floatArrayOf(0f, p0, (p0 + p1) / 2, p1, (p1 + 0.0005f).coerceAtMost(1f), 1f))
        val mid = (rIn + rOut) / 2
        c.drawArc(RectF(cx - mid, cy - mid, cx + mid, cy + mid), a0, ang(rv) - a0, false, p); p.shader = null
        // graduations fines radiales
        val n = (tachMax * 10).toInt()
        for (i in 0..(n * b).toInt()) {
            val v = tachMax * i / n; val g = Kit.rad(ang(v)); val major = i % 10 == 0; val hot = v >= redK
            p.strokeWidth = H * (if (major) 0.006f else 0.0025f)
            p.color = Scr.a(if (hot) 0xFFFF2A3A.toInt() else if (major) 0xFFE6F2FF.toInt() else 0xFF4E7CBC.toInt(), a)
            val r0 = if (major || hot) rIn else rOut - (rOut - rIn) * 0.3f
            c.drawLine(cx + r0 * cos(g), cy + r0 * sin(g), cx + rOut * cos(g), cy + rOut * sin(g), p)
        }
        neon(c, Path().apply { addArc(RectF(cx - rIn, cy - rIn, cx + rIn, cy + rIn), a0, sweep * b) }, H * 0.004f, a * 0.9f)
        neon(c, Path().apply { addArc(RectF(cx - rOut, cy - rOut, cx + rOut, cy + rOut), ang(redK), (ang(tachMax) - ang(redK)) * b) }, H * 0.007f, a, 0xFFFF3646.toInt(), 0xFFFF1A2E.toInt())
        neon(c, cog(R, cx, cy, a0, sweep * b, 36, H * 0.022f), H * 0.005f, a)
        for (k in 0..tachMax.toInt()) {
            if (k > tachMax * b + 0.01f) continue
            val gg = ang(k.toFloat()); val rr = (rIn + rOut) / 2
            Scr.text(c, "$k", Kit.px(cx, rr, gg), Kit.py(cy, rr, gg), H * 0.085f, Scr.a(if (k >= redK) 0xFFFF2E40.toInt() else 0xFFFFFFFF.toInt(), a), tf = Fonts.euro, weight = 0.06f)
        }
        // index rouge
        val g = Kit.rad(ang(rv))
        neon(c, Path().apply { moveTo(cx + rIn * 0.985f * cos(g), cy + rIn * 0.985f * sin(g)); lineTo(cx + R * 1.02f * cos(g), cy + R * 1.02f * sin(g)) }, H * 0.010f, a, 0xFFFF3040.toInt(), 0xFFFF1A2E.toInt())
        val red = 0xFFFF2236.toInt()
        val cur = if (s.selector == 'P') "P" else s.gear
        Scr.gear(c, cur, cx, r.top + H * 0.50f, H * 0.27f, red, 0xA0040A16.toInt(), 0.8f, a, 0.06f, Fonts.exoItalic, 1.12f)
        Scr.text(c, "ESC", cx - W * 0.05f, r.top + H * 0.30f, H * 0.042f, Scr.a(red, a))
        Scr.text(c, "CORSA", cx - W * 0.05f, r.top + H * 0.345f, H * 0.042f, Scr.a(red, a))
        Scr.text(c, "CORSA", cx - W * 0.135f, r.top + H * 0.50f, H * 0.065f, Scr.a(red, a))
        Scr.gear(c, if (s.manual) "M" else "A", cx + W * 0.105f, r.top + H * 0.50f, H * 0.075f, red, 0, 0.4f, a, 0.10f, Fonts.exoItalic)
        gMeter(c, cx, r.top + H * 0.80f, H, W, a)
        // odomètre avec son filet qui se termine en biais (img006)
        val oy = r.top + H * 0.86f
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.006f; p.color = Scr.a(0xFFE6ECF6.toInt(), a)
        c.drawPath(Path().apply { moveTo(r.left, oy - H * 0.075f); lineTo(r.left + W * 0.18f, oy - H * 0.075f); lineTo(r.left + W * 0.235f, oy + H * 0.03f) }, p)
        p.style = Paint.Style.FILL
        Scr.text(c, "%06d km".format(s.odometer.toLong()), r.left + W * 0.095f, oy, H * 0.06f, Scr.a(0xFFFFFFFF.toInt(), a), italic = true, tf = Fonts.exoItalic)
        Scr.text(c, "${s.speed.toInt()}", r.right - W * 0.12f, r.top + H * 0.84f, H * 0.11f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.RIGHT, italic = true, tf = Fonts.exoItalic)
        Scr.text(c, "km/h", r.right - W * 0.115f, r.top + H * 0.80f, H * 0.05f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.LEFT, bold = true)
        if (s.manual && s.running && s.rpm > (redFrom - 0.4f) * 1000f && (phase * 8f).toInt() % 2 == 0) { p.color = Scr.a(0x38FF1A2E, a); c.drawRect(r, p) }
        warnings(c, cx, r.top + H * 0.95f, H * 0.045f, s)
    }

    /** Accéléromètre en croix : trapèzes autour d'un « G », valeurs aux quatre extrémités (img006). */
    private fun gMeter(c: Canvas, cx: Float, cy: Float, H: Float, W: Float, a: Float) {
        val wc = Scr.a(0xFFE6F2FF.toInt(), a)
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.005f; p.color = wc; p.strokeJoin = Paint.Join.MITER
        val hw = W * 0.045f; val hh = H * 0.035f
        // trapèzes gauche / droite (horizontaux) et haut / bas
        c.drawPath(Path().apply { moveTo(cx - hw * 0.55f, cy - hh * 0.5f); lineTo(cx - hw * 1.9f, cy - hh * 0.5f); lineTo(cx - hw * 2.2f, cy + hh * 0.5f); lineTo(cx - hw * 0.55f, cy + hh * 0.5f) }, p)
        c.drawPath(Path().apply { moveTo(cx + hw * 0.55f, cy - hh * 0.5f); lineTo(cx + hw * 1.9f, cy - hh * 0.5f); lineTo(cx + hw * 2.2f, cy + hh * 0.5f); lineTo(cx + hw * 0.55f, cy + hh * 0.5f) }, p)
        c.drawPath(Path().apply { moveTo(cx - hw * 0.4f, cy - hh * 0.6f); lineTo(cx - hw * 0.3f, cy - hh * 1.4f); lineTo(cx + hw * 0.3f, cy - hh * 1.4f); lineTo(cx + hw * 0.4f, cy - hh * 0.6f) }, p)
        c.drawPath(Path().apply { moveTo(cx - hw * 0.5f, cy + hh * 0.6f); lineTo(cx - hw * 0.7f, cy + hh * 1.7f); lineTo(cx + hw * 0.7f, cy + hh * 1.7f); lineTo(cx + hw * 0.5f, cy + hh * 0.6f) }, p)
        p.style = Paint.Style.FILL
        Scr.text(c, "G", cx, cy, H * 0.05f, wc, bold = true, tf = Fonts.euro)
        val gl = kotlin.math.abs(gLong)
        Scr.text(c, "%.1f".format(if (gLong > 0f) gl else 0f), cx, cy - hh * 2.1f, H * 0.035f, wc, italic = true, tf = Fonts.exoItalic)
        Scr.text(c, "%.1f".format(if (gLong < 0f) gl else 0f), cx, cy + hh * 2.5f, H * 0.035f, wc, italic = true, tf = Fonts.exoItalic)
        Scr.text(c, "0.0", cx - hw * 2.9f, cy, H * 0.035f, wc, italic = true, tf = Fonts.exoItalic)
        Scr.text(c, "0.0", cx + hw * 2.9f, cy, H * 0.035f, wc, italic = true, tf = Fonts.exoItalic)
    }

    private companion object { const val INTRO = 2.9f }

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
