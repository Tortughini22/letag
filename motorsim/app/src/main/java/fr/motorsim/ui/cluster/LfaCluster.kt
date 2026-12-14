package fr.motorsim.ui.cluster

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import fr.motorsim.model.VehicleSpec
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Lexus LFA — compte-tours TFT circulaire sous une bague chromée mobile (photo V6 img012) :
 * face noire au centre, couronne bleu ardoise, chiffres 0–10 blancs (0 en bas, 6 en haut, sens horaire,
 * environ 30° par millier), zone rouge 9–10, aiguille rouge fine, vitesse numérique « 248 km/h » au centre,
 * rapport sous un filet avec R/N grisés, TRIP A et autonomie en bas ; arcs latéraux : eau (40–130 °C) et
 * carburant (E–1/1) à gauche avec la température extérieure, huile (40–160 °C), heure et pression d'huile
 * (0–8 ×100 kPa) à droite.
 *
 * La bague chromée glisse vers la droite (appui sur le combiné) pour dégager un panneau d'informations,
 * comme sur la voiture ; le contenu exact de ce panneau n'est pas documenté par les références (approximation).
 *
 * Séquence d'éveil d'après le dossier de presse Lexus (2009) : au contact, le tachymètre numérique s'allume
 * et l'indicateur de rapport clignote ; quand on actionne les palettes, l'aiguille s'illumine et les index du
 * compte-tours s'allument en séquence de 0 à 10. Les durées sont estimées. Si les palettes ne sont pas
 * touchées, l'appli déclenche l'éveil au démarrage du moteur (choix de l'appli, non documenté).
 */
class LfaCluster(spec: VehicleSpec) : ClusterRenderer(spec) {
    override val aspect = 2.1f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val needle = Needle(900f, 2f * kotlin.math.sqrt(900f) * 0.85f)   // aiguille numérique très vive
    private val power = ScreenPower(0.2f, 0.6f)
    private var shift = 0f; private var shiftTarget = 0f
    private var wakeT = -1f            // s depuis l'éveil du compte-tours (-1 = endormi)
    private var gearAtOn = ""; private var wasOn = false
    private val tachMax = spec.ui.clusterParams.f("tachMax", 10f)
    private val redFrom = spec.ui.clusterParams.f("redFrom", 9f)
    private val range = spec.ui.clusterParams.f("rangeKm", 480f)

    /** Pavé de commande du volant : menu affiché, la bague se déplace vers la droite ; second appui, retour.
     *  (Le toucher du cadran ne fait plus rien : la bague ne bouge que par sa commande d'origine.) */
    fun toggleMenu() { shiftTarget = if (shiftTarget > 0.5f) 0f else 1f }

    private fun ang(v: Float) = 90f + 302f * v / tachMax

    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val H = r.height(); val W = r.width()
        val lit = power.update(s.ignition, dt)
        shift += (shiftTarget - shift) * min(1f, dt * 7f)
        p.style = Paint.Style.FILL; p.shader = null; p.color = 0xFF000000.toInt()
        c.drawRoundRect(r, H * 0.06f, H * 0.06f, p)
        // visière : léger dégradé de cuir noir en haut
        p.shader = LinearGradient(0f, r.top, 0f, r.top + H * 0.12f, 0xFF1A1A1C.toInt(), 0xFF000000.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(r, H * 0.06f, H * 0.06f, p); p.shader = null

        // éveil : actionnement des palettes (changement de rapport) ou, à défaut, démarrage du moteur
        if (s.ignition && !wasOn) { gearAtOn = s.gear; wakeT = -1f }
        wasOn = s.ignition
        if (!s.ignition) { if (power.level <= 0f) wakeT = -1f }
        else if (wakeT < 0f && (s.gear != gearAtOn || (s.running && s.runTime > 0.8f))) wakeT = 0f
        if (wakeT >= 0f && s.ignition) wakeT += dt
        val cx = r.centerX() + W * 0.20f * shift
        val cy = r.top + H * 0.52f; val R = H * 0.44f
        needle.update((s.rpm / 1000f).coerceIn(0f, tachMax), dt)

        sides(c, r, s, lit * (1f - shift))
        if (shift > 0.02f) infoPanel(c, r, s, lit * shift)
        face(c, cx, cy, R, s, lit, wakeT)
        bezelRing(c, cx, cy, R)
        val glassP = Path().apply { addCircle(cx, cy, R * 0.97f, Path.Direction.CW) }
        Scr.glass(c, glassP, RectF(cx - R, cy - R, cx + R, cy + R), 0.8f)
    }

    private fun face(c: Canvas, cx: Float, cy: Float, R: Float, s: ClusterState, litAll: Float, wake: Float) {
        p.style = Paint.Style.FILL
        p.color = 0xFF030304.toInt(); c.drawCircle(cx, cy, R * 0.97f, p)
        if (litAll <= 0f) return
        // progression de l'éveil : couronne, index 0→10 en séquence, puis aiguille
        val ringA = if (wake < 0f) 0f else (wake / 0.25f).coerceIn(0f, 1f)
        val seq = if (wake < 0f) -1f else tachMax * (1f - (1f - (wake / 1.1f).coerceIn(0f, 1f)).let { it * it })
        val needleA = if (wake < 0f) 0f else ((wake - 0.35f) / 0.5f).coerceIn(0f, 1f)
        var lit = litAll * ringA
        if (lit > 0f) {
        p.shader = RadialGradient(cx, cy, R * 0.97f, intArrayOf(Scr.a(0xFF000000.toInt(), lit), Scr.a(0xFF05070A.toInt(), lit), Scr.a(0xFF3C4A64.toInt(), lit), Scr.a(0xFF5D6E8C.toInt(), lit), Scr.a(0xFF1C2230.toInt(), lit)),
            floatArrayOf(0f, 0.52f, 0.80f, 0.93f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, R * 0.97f, p); p.shader = null
        }
        // points de graduation fins
        val n = (tachMax * 10).toInt()
        for (i in 0..n) {
            val v = tachMax * i / n; val g = Kit.rad(ang(v))
            val major = i % 10 == 0; val half = i % 5 == 0
            val la = litAll * ((seq - v) / 0.35f + 1f).coerceIn(0f, 1f)
            if (la <= 0f) continue
            // l'index qui vient de s'allumer brille un instant plus fort
            if (major && seq - v in 0f..0.8f) {
                p.color = Scr.a(0x70BFD6FF, la * (1f - (seq - v) / 0.8f)); c.drawCircle(cx + R * 0.925f * cos(g), cy + R * 0.925f * sin(g), R * 0.05f, p)
            }
            p.color = Scr.a(if (v >= redFrom) 0xFFFF4A3A.toInt() else 0xFFF2F4F8.toInt(), la)
            val rr = R * 0.90f
            if (major) { p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.016f; c.drawLine(cx + rr * cos(g), cy + rr * sin(g), cx + R * 0.95f * cos(g), cy + R * 0.95f * sin(g), p); p.style = Paint.Style.FILL }
            else c.drawCircle(cx + rr * cos(g), cy + rr * sin(g), R * (if (half) 0.010f else 0.006f), p)
        }
        // zone rouge (s'allume quand la séquence l'atteint)
        val redA = litAll * ((seq - redFrom) / (tachMax - redFrom)).coerceIn(0f, 1f)
        if (redA > 0f) {
            p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.035f; p.color = Scr.a(0xFFE5241C.toInt(), redA)
            c.drawArc(RectF(cx - R * 0.935f, cy - R * 0.935f, cx + R * 0.935f, cy + R * 0.935f), ang(redFrom), (ang(tachMax) - ang(redFrom)) * ((seq - redFrom) / (tachMax - redFrom)).coerceIn(0f, 1f), false, p)
        }
        p.style = Paint.Style.FILL
        for (k in 0..tachMax.toInt()) {
            val g = ang(k.toFloat())
            val la = litAll * ((seq - k) / 0.35f + 1f).coerceIn(0f, 1f)
            if (la > 0f) Scr.text(c, "$k", Kit.px(cx, R * 0.76f, g), Kit.py(cy, R * 0.76f, g), R * 0.13f, Scr.a(0xFFFFFFFF.toInt(), la), tf = Kit.medium)
        }
        Scr.text(c, "×1000", cx + R * 0.20f, cy + R * 0.80f, R * 0.06f, Scr.a(0xFFFFFFFF.toInt(), lit), Paint.Align.LEFT)
        Scr.text(c, "r/min", cx + R * 0.22f, cy + R * 0.87f, R * 0.055f, Scr.a(0xFFFFFFFF.toInt(), lit), Paint.Align.LEFT)
        lit = litAll * needleA
        // aiguille rouge fine, naît près du centre (masquée par les lectures)
        val g = Kit.rad(ang(needle.pos))
        val r0 = R * 0.06f; val r1 = R * 0.93f
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = R * 0.05f; p.color = Scr.a(0x30FF3010, lit); c.drawLine(cx + r0 * cos(g), cy + r0 * sin(g), cx + r1 * cos(g), cy + r1 * sin(g), p)
        p.strokeWidth = R * 0.022f
        p.shader = LinearGradient(cx + r0 * cos(g), cy + r0 * sin(g), cx + r1 * cos(g), cy + r1 * sin(g), Scr.a(0xFF9A1808.toInt(), lit), Scr.a(0xFFFF5A2A.toInt(), lit), Shader.TileMode.CLAMP)
        c.drawLine(cx + r0 * cos(g), cy + r0 * sin(g), cx + r1 * cos(g), cy + r1 * sin(g), p)
        p.shader = null; p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        // halo d'« allumage » de l'aiguille pendant l'éveil
        if (needleA in 0.01f..0.99f) {
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = R * 0.09f
            p.color = Scr.a(0x80FF4A20.toInt(), litAll * kotlin.math.sin(needleA * Math.PI.toFloat()))
            c.drawLine(cx + r0 * cos(g), cy + r0 * sin(g), cx + r1 * cos(g), cy + r1 * sin(g), p)
            p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        }
        lit = litAll
        // lectures centrales (par-dessus l'aiguille, comme sur l'écran réel)
        p.shader = RadialGradient(cx, cy, R * 0.5f, Scr.a(0xD0000000.toInt(), lit), 0, Shader.TileMode.CLAMP); c.drawCircle(cx, cy, R * 0.5f, p); p.shader = null
        Scr.text(c, "${s.speed.toInt()}", cx, cy - R * 0.30f, R * 0.30f, Scr.a(0xFFFFFFFF.toInt(), lit), tf = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD))
        Scr.text(c, "km/h", cx, cy - R * 0.08f, R * 0.07f, Scr.a(0xFFFFFFFF.toInt(), lit), bold = true)
        p.color = Scr.a(0xFF9AA6BC.toInt(), lit); c.drawRect(cx - R * 0.36f, cy + R * 0.005f, cx + R * 0.36f, cy + R * 0.015f, p)
        val cur = if (s.selector == 'P') "P" else s.gear
        // avant l'éveil, l'indicateur de rapport clignote (dossier de presse)
        val gearA = if (wake < 0f) (if ((s.ignitionTime * 2.4f).toInt() % 2 == 0) 1f else 0.08f) else 1f
        Scr.text(c, cur, cx, cy + R * 0.14f, R * 0.22f, Scr.a(0xFFFFFFFF.toInt(), lit * gearA), tf = Kit.medium)
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.008f; p.color = Scr.a(0xFF4A5060.toInt(), lit)
        c.drawRect(cx - R * 0.30f, cy + R * 0.08f, cx - R * 0.19f, cy + R * 0.20f, p); p.style = Paint.Style.FILL
        Scr.text(c, "R", cx - R * 0.245f, cy + R * 0.14f, R * 0.08f, Scr.a(0xFF4A5060.toInt(), lit), bold = true)
        Scr.text(c, if (cur == "N") "1" else "N", cx + R * 0.25f, cy + R * 0.14f, R * 0.08f, Scr.a(0xFF5A6070.toInt(), lit), bold = true)
        Scr.text(c, "TRIP A", cx - R * 0.42f, cy + R * 0.42f, R * 0.075f, Scr.a(0xFFFFFFFF.toInt(), lit), Paint.Align.LEFT)
        Scr.text(c, "%.0f km".format(s.trip), cx + R * 0.46f, cy + R * 0.42f, R * 0.075f, Scr.a(0xFFFFFFFF.toInt(), lit), Paint.Align.RIGHT)
        Scr.text(c, "${(s.fuel * range).toInt()} km", cx + R * 0.30f, cy + R * 0.55f, R * 0.075f, Scr.a(0xFFFFFFFF.toInt(), lit), Paint.Align.RIGHT)
        Scr.text(c, spec.trans.modes.getOrElse(s.mode) { "" }, cx - R * 0.42f, cy + R * 0.55f, R * 0.06f, Scr.a(if (s.mode == 2) 0xFFFF6A3A.toInt() else 0xFF9AA6BC.toInt(), lit), Paint.Align.LEFT)
        if (s.ignition && s.handbrake) Icons.draw(c, Icons.K.PARK, cx - R * 0.45f, cy - R * 0.45f, R * 0.11f, Scr.a(0xFFFF2A1A.toInt(), lit))
        if (s.ignition && !s.running) {
            Icons.draw(c, Icons.K.BATTERY, cx - R * 0.15f, cy - R * 0.62f, R * 0.09f, Scr.a(0xFFFF2A1A.toInt(), lit))
            Icons.draw(c, Icons.K.OIL, cx + R * 0.15f, cy - R * 0.62f, R * 0.09f, Scr.a(0xFFFF2A1A.toInt(), lit))
        }
        if (s.manual && s.running && s.rpm > (redFrom - 0.3f) * 1000f) {
            p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.06f; p.color = Scr.a(0x90FF3010.toInt(), lit)
            c.drawCircle(cx, cy, R * 0.99f, p); p.style = Paint.Style.FILL
        }
    }

    /** Bague chromée physique : dégradé circulaire de reflets, épaisseur, et 12 index en saillie. */
    private fun bezelRing(c: Canvas, cx: Float, cy: Float, R: Float) {
        p.style = Paint.Style.STROKE
        // ombre de contact sur la face
        p.strokeWidth = R * 0.06f; p.color = 0x99000000.toInt(); c.drawCircle(cx, cy, R * 0.95f, p)
        p.strokeWidth = R * 0.085f
        p.shader = SweepGradient(cx, cy, intArrayOf(0xFF5A5D63.toInt(), 0xFFF2F3F5.toInt(), 0xFF6E7176.toInt(), 0xFF2A2C30.toInt(), 0xFFD8DADE.toInt(), 0xFF505358.toInt(), 0xFFF8F8FA.toInt(), 0xFF5A5D63.toInt()), null)
        c.drawCircle(cx, cy, R * 1.02f, p)
        p.strokeWidth = R * 0.012f
        p.shader = LinearGradient(0f, cy - R, 0f, cy + R, 0xFFFFFFFF.toInt(), 0xFF303236.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, R * 1.065f, p)
        p.shader = LinearGradient(0f, cy - R, 0f, cy + R, 0xFF202226.toInt(), 0xFFE0E2E6.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, R * 0.975f, p)
        p.shader = null; p.style = Paint.Style.FILL
        for (k in 0 until 12) {
            val g = Kit.rad(90f + k * 30f)
            val x0 = cx + R * 1.08f * cos(g); val y0 = cy + R * 1.08f * sin(g)
            val x1 = cx + R * 1.17f * cos(g); val y1 = cy + R * 1.17f * sin(g)
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = R * 0.028f
            p.shader = LinearGradient(x0, y0, x1, y1, 0xFFF4F5F7.toInt(), 0xFF7A7D83.toInt(), Shader.TileMode.CLAMP)
            c.drawLine(x0, y0, x1, y1, p)
        }
        p.shader = null; p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
    }

    /** Arc de jauge latéral (concave vers l'extérieur) avec remplissage bleu, graduations et repères. */
    private fun sideArc(c: Canvas, ccx: Float, ccy: Float, R: Float, a0: Float, sweep: Float, v: Float, labels: List<String>, lit: Float, leftSide: Boolean) {
        val o = RectF(ccx - R, ccy - R, ccx + R, ccy + R)
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.008f; p.color = Scr.a(0xFFDDE2EA.toInt(), lit)
        c.drawArc(o, a0, sweep, false, p)
        for (i in 0..8) {
            val g = Kit.rad(a0 + sweep * i / 8f)
            val l = if (i % 4 == 0) 0.04f else 0.02f
            c.drawLine(ccx + R * cos(g), ccy + R * sin(g), ccx + R * (1f + l) * cos(g), ccy + R * (1f + l) * sin(g), p)
        }
        val ri = RectF(ccx - R * 0.965f, ccy - R * 0.965f, ccx + R * 0.965f, ccy + R * 0.965f)
        p.strokeWidth = R * 0.035f; p.strokeCap = Paint.Cap.BUTT
        p.shader = LinearGradient(ccx, ccy - R, ccx, ccy + R, Scr.a(0xFFDDE6F6.toInt(), lit), Scr.a(0xFF7FA2E0.toInt(), lit), Shader.TileMode.CLAMP)
        c.drawArc(ri, a0, sweep * v.coerceIn(0f, 1f), false, p); p.shader = null
        p.style = Paint.Style.FILL
        for ((i, s) in labels.withIndex()) {
            if (s.isEmpty()) continue
            val g = a0 + sweep * i / (labels.size - 1f)
            val rr = R * 1.09f
            Scr.text(c, s, Kit.px(ccx, rr, g), Kit.py(ccy, rr, g), R * 0.045f, Scr.a(0xFFFFFFFF.toInt(), lit), if (leftSide) Paint.Align.RIGHT else Paint.Align.LEFT)
        }
    }

    private fun sides(c: Canvas, r: RectF, s: ClusterState, lit: Float) {
        if (lit <= 0f) return
        val H = r.height(); val W = r.width()
        val RR = H * 0.78f
        val ly = r.top + H * 0.5f
        // gauche : eau (milieu → haut) et carburant (bas → milieu), arcs centrés vers le cadran
        val lc = r.left + W * 0.10f + RR
        sideArc(c, lc, ly, RR, 186f, 23f, ((s.coolant - 40f) / 90f), listOf("40", "70", "100", "130 °C"), lit, true)
        sideArc(c, lc, ly, RR, 151f, 23f, s.fuel, listOf("E", "", "", "1/1"), lit, true)
        Scr.text(c, "%d °C".format(s.outsideTemp), r.left + W * 0.075f, ly, H * 0.05f, Scr.a(0xFFFFFFFF.toInt(), lit))
        Icons.draw(c, Icons.K.COOLANT, r.left + W * 0.165f, r.top + H * 0.30f, H * 0.06f, Scr.a(0xFFFFFFFF.toInt(), lit))
        Icons.draw(c, Icons.K.FUEL, r.left + W * 0.165f, r.top + H * 0.72f, H * 0.06f, Scr.a(0xFFFFFFFF.toInt(), lit))
        // droite : huile (milieu → haut) et pression d'huile (bas → milieu)
        val rc = r.right - W * 0.10f - RR
        val oilT = s.coolant + if (s.running) 10f else 0f
        val oilP = if (s.running) (1.2f + s.rpm / 1500f).coerceAtMost(7.5f) else 0f
        sideArc(c, rc, ly, RR, 354f, -23f, (oilT - 40f) / 120f, listOf("40", "", "100", "160 °C"), lit, false)
        sideArc(c, rc, ly, RR, 29f, -23f, oilP / 8f, listOf("0", "", "4", "8"), lit, false)
        Scr.text(c, s.clock, r.right - W * 0.075f, ly, H * 0.055f, Scr.a(0xFFFFFFFF.toInt(), lit))
        Icons.draw(c, Icons.K.OIL, r.right - W * 0.165f, r.top + H * 0.30f, H * 0.06f, Scr.a(0xFFFFFFFF.toInt(), lit))
        Scr.text(c, "×100kPa", r.right - W * 0.05f, r.bottom - H * 0.05f, H * 0.035f, Scr.a(0xFFFFFFFF.toInt(), lit))
    }

    /** Panneau révélé quand la bague glisse : trajet, consommation, mode (contenu approximatif). */
    private fun infoPanel(c: Canvas, r: RectF, s: ClusterState, a: Float) {
        val H = r.height(); val W = r.width()
        val x = r.left + W * 0.08f
        Scr.text(c, "INFORMATION", x, r.top + H * 0.22f, H * 0.06f, Scr.a(0xFF9AA6BC.toInt(), a), Paint.Align.LEFT, spacing = 0.2f)
        p.color = Scr.a(0xFF5D6E8C.toInt(), a); c.drawRect(x, r.top + H * 0.27f, x + W * 0.33f, r.top + H * 0.275f, p)
        val rows = listOf("TRIP A" to "%.1f km".format(s.trip), "ODO" to "%d km".format(s.odometer.toLong()),
            "RANGE" to "${(s.fuel * range).toInt()} km", "MODE" to spec.trans.modes.getOrElse(s.mode) { "" },
            "OIL" to "%.0f °C".format(s.coolant + if (s.running) 10f else 0f))
        for ((i, rw) in rows.withIndex()) {
            val y = r.top + H * (0.36f + 0.11f * i)
            Scr.text(c, rw.first, x, y, H * 0.055f, Scr.a(0xFFB8C2D4.toInt(), a), Paint.Align.LEFT)
            Scr.text(c, rw.second, x + W * 0.33f, y, H * 0.06f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.RIGHT)
        }
        max(0f, 0f)
    }
}
