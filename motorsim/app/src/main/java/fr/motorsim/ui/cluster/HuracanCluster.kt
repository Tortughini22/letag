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
import fr.motorsim.ui.material.Materials
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Huracán Performante — combiné TFT 12,3" (« Lamborghini Virtual Cockpit »), dessiné d'après les photos
 * de référence V6 : img002 (vue SPORT : compte-tours rond à gauche gradué 0–10, 9 et 10 rouges, bande
 * ambre en bas, rapport en italique au centre du cadran, barres eau/essence en haut, panneau hexagonal
 * central, heure/autonomie/température à droite, vitesse « 000 km/h » en bas) et img003 (vue CORSA :
 * grand arc de segments en relief 0–10, énorme rapport orange au centre, bandeau « PRN / 2345 »,
 * jauges huile/eau/essence latérales, plaques blanches odomètre et vitesse en bas).
 *
 * La vue STRADA a sa propre composition (compte-tours au centre) d'après la description de l'essai Gigazine ;
 * non vérifiée sur photo. Non vérifiés non plus :
 * l'animation d'accueil exacte (logo non reproduit : texte HURACÁN), le menu du panneau central.
 */
class HuracanCluster(spec: VehicleSpec) : LamboTft(spec) {
    // 0.11.2 : combiné agrandi (le cadre épouse l'écran au lieu d'occuper un quart de la surface)
    override val aspect = 2.70f
    private val power = ScreenPower()
    private val fade = Crossfade(0.8f)   // deux temps de 0,4 s : effacement par alvéoles puis apparition
    private var phase = 0f
    private var vmax = 0f; private var vsum = 0.0; private var vn = 0
    private var lastSpeed = 0f; private var gLong = 0f
    private val range = spec.ui.clusterParams.f("rangeKm", 420f)

    private fun accent(m: Int) = when (m) { 0 -> 0xFFF2F4F8.toInt(); 1 -> 0xFFFFC21A.toInt(); else -> 0xFFFF4A1A.toInt() }

    // ---- repère commun : px du rendu déplié de la façade du mod (4000 px/m), boîte utile 99..1220 × 21..424.
    // Toutes les vues (et le cadre) s'y rapportent, qu'il y ait ou non les fichiers du mod.
    private var q = 1f; private var qx = 0f; private var qy = 0f
    private val frameR = RectF(); private var opening = Path(); private val sr = RectF()
    private fun X(px: Float) = qx + px * q
    private fun Y(py: Float) = qy + py * q

    private fun frame(r: RectF) {
        if (frameR == r) return
        frameR.set(r)
        q = min(r.width() * 0.95f / 1121f, r.height() * 0.865f / 403f)
        qx = r.centerX() - 659.5f * q
        qy = r.centerY() - 220.5f * q
        sr.set(X(99f), Y(21f), X(1220f), Y(424f))
        opening = openingPath()
    }

    /**
     * Ouverture de la visière = forme visible de l'écran. Dessin d'après la texture de référence de l'archive
     * (Huracan_compteur_circulaire_texture_originale.png : partie centrale haute, épaules obliques, ailes latérales
     * plus basses, coins inférieurs chanfreinés), élargie juste assez pour contenir la façade CORSA du mod.
     */
    private fun openingPath(): Path {
        val pts = Path()
        fun half(m: Boolean) {
            fun x(v: Float) = X(if (m) 1319f - v else v)
            if (!m) pts.moveTo(X(659.5f), Y(7f))
            if (!m) {
                pts.lineTo(x(435f), Y(7f))
                pts.cubicTo(x(362f), Y(7f), x(298f), Y(30f), x(267f), Y(61f))
                pts.lineTo(x(205f), Y(166f))
                pts.cubicTo(x(192f), Y(189f), x(132f), Y(196f), x(104f), Y(196f))
                pts.quadTo(x(86f), Y(196f), x(86f), Y(214f))
                pts.lineTo(x(86f), Y(360f))
                pts.quadTo(x(86f), Y(370f), x(95f), Y(376f))
                pts.lineTo(x(178f), Y(428f))
                pts.quadTo(x(186f), Y(434f), x(198f), Y(434f))
                pts.lineTo(X(659.5f), Y(434f))
            } else {
                pts.lineTo(x(198f), Y(434f))
                pts.quadTo(x(186f), Y(434f), x(178f), Y(428f))
                pts.lineTo(x(95f), Y(376f))
                pts.quadTo(x(86f), Y(370f), x(86f), Y(360f))
                pts.lineTo(x(86f), Y(214f))
                pts.quadTo(x(86f), Y(196f), x(104f), Y(196f))
                pts.cubicTo(x(132f), Y(196f), x(192f), Y(189f), x(205f), Y(166f))
                pts.lineTo(x(267f), Y(61f))
                pts.cubicTo(x(298f), Y(30f), x(362f), Y(7f), x(435f), Y(7f))
                pts.close()
            }
        }
        half(false); half(true)
        return pts
    }

    /**
     * Visière noire : bandeau d'Alcantara qui épouse l'ouverture, paroi intérieure qui plonge vers l'écran
     * (ombre portée par la visière en haut, plus claire en bas), lèvre de plastique noir brillant avec un
     * reflet fin, puis l'écran lui-même (noir profond).
     */
    private fun binnacle(c: Canvas, r: RectF) {
        val u = q
        p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeCap = Paint.Cap.ROUND; p.shader = null
        // ombre portée sur la planche
        for (k in 3 downTo 1) { p.strokeWidth = u * (64f + 14f * k); p.color = 0x22000000; c.drawPath(opening, p) }
        // arête extérieure à peine éclairée puis bandeau d'Alcantara noir
        p.strokeWidth = u * 66f
        p.shader = LinearGradient(0f, Y(-30f), 0f, Y(470f), intArrayOf(0xFF3A3B40.toInt(), 0xFF1A1B1E.toInt(), 0xFF0C0C0D.toInt()), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(opening, p)
        p.strokeWidth = u * 62f
        p.shader = Materials.shader(Materials.Kind.ALCANTARA, r.height() / 900f, 0f, 0xFF0F0F11.toInt()); c.drawPath(opening, p)
        p.shader = LinearGradient(0f, Y(-30f), 0f, Y(470f), intArrayOf(0x2AFFFFFF, 0x08FFFFFF, 0x00000000, 0x70000000), floatArrayOf(0f, 0.18f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(opening, p)
        // paroi intérieure (profondeur) : noire sous la visière, grise en bas où la lumière l'atteint
        p.strokeWidth = u * 30f
        p.shader = LinearGradient(0f, Y(0f), 0f, Y(440f), intArrayOf(0xFF000000.toInt(), 0xFF050506.toInt(), 0xFF141518.toInt(), 0xFF26272B.toInt()), floatArrayOf(0f, 0.45f, 0.85f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(opening, p)
        // lèvre en plastique noir brillant
        p.strokeWidth = u * 11f
        p.shader = LinearGradient(0f, Y(0f), 0f, Y(440f), intArrayOf(0xFF1C1D20.toInt(), 0xFF070708.toInt(), 0xFF040405.toInt(), 0xFF2A2B2F.toInt()), floatArrayOf(0f, 0.3f, 0.8f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(opening, p)
        p.strokeWidth = u * 6.6f
        p.shader = LinearGradient(0f, Y(0f), 0f, Y(440f), intArrayOf(0x50FFFFFF, 0x10FFFFFF, 0x00FFFFFF, 0x18FFFFFF), floatArrayOf(0f, 0.25f, 0.7f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(opening, p)
        p.strokeWidth = u * 5f; p.shader = null; p.color = 0xFF050506.toInt(); c.drawPath(opening, p)
        p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT; p.strokeJoin = Paint.Join.MITER
        // touches CHK et 0.0 en plastique noir dans les coins bas de la visière
        smallKey(c, X(122f), Y(431f), u, "CHK")
        smallKey(c, X(1197f), Y(431f), u, "0.0")
    }

    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val lit = power.update(s.ignition, dt)
        fade.update(s.mode.coerceIn(0, 2), dt)
        phase += dt; gearT += dt
        // statistiques de roulage pour V MAX / V MED et g longitudinal
        if (s.running) { vmax = max(vmax, s.speed); if (s.speed > 2f) { vsum += s.speed; vn++ } }
        if (dt > 0f) gLong += ((s.speed - lastSpeed) / 3.6f / dt / 9.81f - gLong) * min(1f, dt * 4f)
        lastSpeed = s.speed

        frame(r)
        HuracanPack.data?.let { d ->
            if (beamFor !== d) { beamFor = d; beam = null; beamError = null
                beam = try { HuracanBeamCorsa(d) } catch (e: Throwable) { beamError = e.toString(); android.util.Log.w("MotorSim", "combiné BeamNG", e); null } }
            try { beam?.place(q, qx, qy) } catch (e: Throwable) { beamError = e.toString(); beam = null; android.util.Log.w("MotorSim", "cuisson BeamNG", e) }
        }
        if (HuracanPack.data == null) { beam = null; beamFor = null }
        canvasInfo = "${if (c.isHardwareAccelerated) "accélération matérielle" else "canevas logiciel"} · ${r.width().toInt()}×${r.height().toInt()} px · écran ${sr.width().toInt()}×${sr.height().toInt()} px"
        drawn++

        // ---- visière noire et écran
        binnacle(c, r)
        p.style = Paint.Style.FILL; p.shader = null; p.color = 0xFF010102.toInt(); c.drawPath(opening, p)

        if (lit <= 0f) view = "écran éteint (contact coupé)"
        if (lit > 0f) {
            c.save(); c.clipPath(opening)
            val t = s.ignitionTime
            val intro = !s.running && t < 2.2f && power.offFor == 0f
            if (intro) { view = "accueil"; welcome(c, sr, t, lit) }
            else {
                // apparition des éléments après l'accueil, balayage de l'aiguille
                val build = if (s.running) 1f else ((t - 2.2f) / 0.6f).coerceIn(0f, 1f)
                val sw = if (s.running) 0f else Kit.sweep(t - 2.5f, 1.2f)
                val rpmK = if (sw > 0f) sw * tachMax else s.rpm / 1000f
                nR.update(rpmK.coerceIn(0f, tachMax), dt)
                val a = lit * build
                val k = fade.k
                if (fade.from != fade.to && k < 1f) hexWipe(c, sr, s, fade.from, fade.to, k, a)
                else layout(c, sr, s, fade.to, a)
            }
            c.restore()
        }
        Scr.glass(c, opening, sr, 0.8f)
    }

    /**
     * Changement de mode ANIMA, en deux temps qui ne superposent jamais les deux vues : des alvéoles hexagonales
     * noires naissent au centre et recouvrent l'ancienne vue, puis la nouvelle vue se découvre par des alvéoles
     * qui grossissent depuis le centre ; un liseré de la couleur du mode court sur le front de l'onde.
     * Animation originale (la vraie transition n'a pas pu être relevée image par image).
     */
    private fun hexWipe(c: Canvas, r: RectF, s: ClusterState, from: Int, to: Int, k: Float, a: Float) {
        val e = k.coerceIn(0f, 1f)
        val first = e < 0.5f
        val t = Kit.easeInOut(if (first) e * 2f else (e - 0.5f) * 2f)
        val cell = r.height() * 0.085f
        val dx = cell * 1.5f; val dy = cell * 1.7320508f
        val maxD = kotlin.math.hypot(r.width() / 2, r.height() / 2 * 1.6f) + cell * 3f
        val front = t * maxD
        val mask = Path(); val edge = Path()
        var col = 0; var x = r.left - cell
        while (x < r.right + cell) {
            var y = r.top - cell + if (col % 2 == 0) 0f else dy / 2
            while (y < r.bottom + cell) {
                val d = kotlin.math.hypot(x - r.centerX(), (y - r.centerY()) * 1.6f)
                val g = ((front - d) / (cell * 3f)).coerceIn(0f, 1f)
                if (g > 0f) {
                    mask.addPath(hexPath(x, y, cell * 1.02f * g))
                    if (g < 1f) edge.addPath(hexPath(x, y, cell * 0.98f * g))
                }
                y += dy
            }
            x += dx; col++
        }
        p.style = Paint.Style.FILL; p.shader = null
        if (first) {
            layout(c, r, s, from, a)
            p.color = 0xFF010102.toInt(); c.drawPath(mask, p)
        } else {
            c.save(); c.clipPath(mask)
            layout(c, r, s, to, a)
            c.restore()
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = cell * 0.06f
        p.color = Scr.a(accent(if (first) from else to), a * 0.9f * (1f - 0.6f * t))
        c.drawPath(edge, p); p.style = Paint.Style.FILL
    }

    private fun smallKey(c: Canvas, x: Float, y: Float, u: Float, s: String) {
        val w = u * 30f; val h = u * 11f
        p.style = Paint.Style.FILL
        p.color = 0x66000000; c.drawRoundRect(x - w - u, y - h + u * 1.5f, x + w + u, y + h + u * 2.5f, h * 0.6f, h * 0.6f, p)
        p.shader = LinearGradient(0f, y - h, 0f, y + h, intArrayOf(0xFF2E2F33.toInt(), 0xFF141416.toInt(), 0xFF0A0A0B.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(x - w, y - h, x + w, y + h, h * 0.55f, h * 0.55f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = u * 0.8f; p.color = 0x40FFFFFF
        c.drawLine(x - w + h * 0.5f, y - h + u * 0.6f, x + w - h * 0.5f, y - h + u * 0.6f, p); p.style = Paint.Style.FILL
        Scr.text(c, s, x, y, h * 0.95f, 0xFFA8AAB0.toInt(), bold = true)
    }

    /** Accueil : hexagones qui s'allument depuis le centre puis inscription HURACÁN. */
    private fun welcome(c: Canvas, r: RectF, t: Float, lit: Float) {
        val H = r.height()
        p.shader = RadialGradient(r.centerX(), r.centerY(), r.width() * 0.6f, 0xFF10141C.toInt(), 0xFF020203.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
        val cell = H * 0.075f
        val dx = cell * 1.5f; val dy = cell * 1.7320508f
        val wave = t / 1.1f * r.width() * 0.6f
        var col = 0; var x = r.left
        p.style = Paint.Style.STROKE; p.strokeWidth = cell * 0.05f
        while (x < r.right + cell) {
            var y = r.top + if (col % 2 == 0) 0f else dy / 2
            while (y < r.bottom + cell) {
                val d = Kit.mix(0, 0, 0f).let { kotlin.math.hypot(x - r.centerX(), y - r.centerY()) }
                val e = ((wave - d) / (H * 0.6f)).coerceIn(0f, 1f) * (1f - ((t - 1.3f) / 0.6f).coerceIn(0f, 1f))
                if (e > 0f) {
                    val ring = (1f - abs(wave - d) / (H * 0.35f)).coerceIn(0f, 1f)
                    p.color = Scr.a(0xFFFFB21A.toInt(), lit * (0.12f * e + 0.6f * ring * e))
                    c.drawPath(hexPath(x, y, cell * 0.92f), p)
                }
                y += dy
            }
            x += dx; col++
        }
        p.style = Paint.Style.FILL
        val a = ((t - 0.5f) / 0.5f).coerceIn(0f, 1f) * (1f - ((t - 1.8f) / 0.4f).coerceIn(0f, 1f))
        val spacing = 0.55f - 0.25f * Kit.easeInOut(((t - 0.5f) / 1.2f).coerceIn(0f, 1f))
        Scr.text(c, "HURACÁN", r.centerX(), r.centerY() - H * 0.04f, H * 0.16f, Scr.a(0xFFF0F0F2.toInt(), lit * a), spacing = spacing, tf = Kit.light)
        Scr.text(c, "PERFORMANTE", r.centerX(), r.centerY() + H * 0.13f, H * 0.055f, Scr.a(0xFFFFB21A.toInt(), lit * a), spacing = 0.6f, tf = Kit.medium)
    }

    private fun layout(c: Canvas, r: RectF, s: ClusterState, mode: Int, a: Float) {
        if (a <= 0.002f) return
        view = when (mode) { 2 -> if (beam != null) "CORSA · ressources BeamNG" else "CORSA · dessin de SECOURS"; 0 -> "STRADA (dessiné)"; else -> "SPORT (dessiné)" }
        when (mode) { 2 -> corsa(c, r, s, a); 0 -> strada(c, r, s, a); else -> round(c, r, s, mode, a) }
    }

    // ------------------------------------------------------------------ vue STRADA / SPORT
    private fun round(c: Canvas, r: RectF, s: ClusterState, mode: Int, a: Float) {
        val W = r.width(); val H = r.height()
        val acc = accent(mode)
        p.style = Paint.Style.FILL
        // fond noir (img003 : vue SPORT sur fond noir, sans trame)
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(Scr.a(0xFF08090C.toInt(), a), Scr.a(0xFF030304.toInt(), a)), null, Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
        p.style = Paint.Style.FILL

        // panneau gauche : vue de dessus de la voiture sur fond bleu clair dégradé (img003)
        val bp = Path().apply { moveTo(r.left, r.top + H * 0.40f); lineTo(r.left + W * 0.135f, r.top + H * 0.40f); lineTo(r.left + W * 0.150f, r.top + H * 0.50f)
            lineTo(r.left + W * 0.150f, r.top + H * 0.86f); lineTo(r.left, r.top + H * 0.86f); close() }
        p.shader = LinearGradient(r.left, 0f, r.left + W * 0.15f, 0f, intArrayOf(Scr.a(0xFF2E4A78.toInt(), a), Scr.a(0xFF6E92C8.toInt(), a), Scr.a(0xFF203656.toInt(), a)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(bp, p)
        p.shader = LinearGradient(0f, r.top + H * 0.40f, 0f, r.top + H * 0.86f, intArrayOf(Scr.a(0x40FFFFFF, a), 0, Scr.a(0x60000000, a)), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(bp, p); p.shader = null
        carTop(c, r.left + W * 0.075f, r.top + H * 0.63f, H * 0.36f, a)

        // ---- compte-tours rond
        val cx = r.left + W * 0.30f; val cy = r.top + H * 0.51f; val R = H * 0.47f
        tach(c, cx, cy, R, s, mode, acc, a)

        // ---- barres eau / essence en haut
        val bx = r.left + W * 0.445f; val bw = W * 0.145f
        bar2(c, bx, r.top + H * 0.10f, bw, H * 0.035f, ((s.coolant - 50f) / 80f), listOf("50", "90 °C", "130"), a, 0xFFF0C030.toInt())
        bar2(c, bx, r.top + H * 0.23f, bw, H * 0.035f, s.fuel, listOf("0", "50 %", "100"), a, if (s.fuel < 0.15f) 0xFFE8301C.toInt() else 0xFFF0C030.toInt())
        Scr.text(c, "Temp.", bx + bw + W * 0.03f, r.top + H * 0.09f, H * 0.04f, Scr.a(0xFFCFD2D8.toInt(), a), Paint.Align.LEFT)
        Scr.text(c, "Acqua", bx + bw + W * 0.03f, r.top + H * 0.135f, H * 0.04f, Scr.a(0xFFCFD2D8.toInt(), a), Paint.Align.LEFT)
        Scr.text(c, "Benzina", bx + bw + W * 0.03f, r.top + H * 0.245f, H * 0.04f, Scr.a(0xFFCFD2D8.toInt(), a), Paint.Align.LEFT)
        Icons.draw(c, Icons.K.COOLANT, bx + bw + W * 0.018f, r.top + H * 0.11f, H * 0.05f, Scr.a(0xFFE8E8EA.toInt(), a))
        Icons.draw(c, Icons.K.FUEL, bx + bw + W * 0.018f, r.top + H * 0.245f, H * 0.05f, Scr.a(0xFFE8E8EA.toInt(), a))
        Icons.draw(c, Icons.K.HIGHBEAM, r.left + W * 0.735f, r.top + H * 0.10f, H * 0.055f, Scr.a(0xFF34D058.toInt(), a))

        // ---- panneau central hexagonal
        val px0 = r.left + W * 0.48f; val px1 = r.left + W * 0.79f; val py0 = r.top + H * 0.41f; val py1 = r.top + H * 0.75f
        val hex = Path().apply {
            moveTo(px0 + (px1 - px0) * 0.08f, py0); lineTo(px1 - (px1 - px0) * 0.08f, py0); lineTo(px1, (py0 + py1) / 2)
            lineTo(px1 - (px1 - px0) * 0.08f, py1); lineTo(px0 + (px1 - px0) * 0.08f, py1); lineTo(px0, (py0 + py1) / 2); close()
        }
        p.style = Paint.Style.FILL; p.shader = LinearGradient(0f, py0, 0f, py1, Scr.a(0xFF1B2232.toInt(), a), Scr.a(0xFF0B0F17.toInt(), a), Shader.TileMode.CLAMP)
        c.drawPath(hex, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.006f; p.color = Scr.a(0xFF8FA0BC.toInt(), a * 0.7f); c.drawPath(hex, p)
        p.strokeWidth = H * 0.012f; p.color = Scr.a(0xFF5BE35B.toInt(), a)
        c.drawLine(px0 + (px1 - px0) * 0.12f, py0 - H * 0.055f, px0 + (px1 - px0) * 0.3f, py0 - H * 0.055f, p)
        c.drawLine(px1 - (px1 - px0) * 0.3f, py0 - H * 0.055f, px1 - (px1 - px0) * 0.12f, py0 - H * 0.055f, p)
        c.drawLine(px0 + (px1 - px0) * 0.12f, py1 + H * 0.035f, px1 - (px1 - px0) * 0.12f, py1 + H * 0.035f, p)
        p.style = Paint.Style.FILL
        Scr.text(c, "Car", (px0 + px1) / 2, py0 - H * 0.055f, H * 0.05f, Scr.a(0xFF5BE35B.toInt(), a))
        sideCar(c, (px0 + px1) / 2, (py0 + py1) / 2 - H * 0.03f, (px1 - px0) * 0.34f, a)
        Scr.text(c, "ANIMA  ${if (mode == 1) "SPORT" else "STRADA"}", (px0 + px1) / 2, py1 - H * 0.06f, H * 0.045f, Scr.a(0xFFDDE2EA.toInt(), a))

        // ---- colonne droite : heure, autonomie, température extérieure
        val rx = r.left + W * 0.885f
        num(c, s.clock, rx, r.top + H * 0.465f, H * 0.062f, Scr.a(0xFFFFFFFF.toInt(), a))
        Icons.draw(c, Icons.K.FUEL, rx - W * 0.072f, r.top + H * 0.585f, H * 0.05f, Scr.a(0xFFFFFFFF.toInt(), a))
        num(c, "${(s.fuel * range).toInt()}", rx + W * 0.012f, r.top + H * 0.585f, H * 0.055f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.RIGHT)
        Scr.text(c, "km", rx + W * 0.018f, r.top + H * 0.592f, H * 0.045f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.LEFT, italic = true)
        num(c, "%.1f".format(java.util.Locale.ROOT, s.outsideTemp.toFloat()), rx + W * 0.012f, r.top + H * 0.695f, H * 0.045f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.RIGHT)
        Scr.text(c, "°C", rx + W * 0.018f, r.top + H * 0.70f, H * 0.042f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.LEFT)

        // ---- bas : odomètre et vitesse
        num(c, "%06d".format(s.odometer.toLong()), r.left + W * 0.565f, r.top + H * 0.88f, H * 0.042f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.RIGHT)
        Scr.text(c, "km", r.left + W * 0.570f, r.top + H * 0.885f, H * 0.04f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.LEFT, italic = true)
        num(c, "%03d".format(s.speed.toInt()), r.left + W * 0.775f, r.top + H * 0.875f, H * 0.12f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.RIGHT)
        Scr.text(c, "km/h", r.left + W * 0.78f, r.top + H * 0.84f, H * 0.04f, Scr.a(0xFFFFFFFF.toInt(), a), Paint.Align.LEFT)
        lamps(c, r.left + W * 0.215f, r.top + H * 0.13f, H * 0.06f, s)
        if (s.ignition && s.handbrake) Icons.draw(c, Icons.K.PARK, r.right - W * 0.06f, r.top + H * 0.86f, H * 0.07f, Scr.a(0xFFFF2A1A.toInt(), a))
    }


    /** Compte-tours rond (vues STRADA et SPORT) : lunette, zones, graduations, chiffres, rapport, aiguille. */
    private fun tach(c: Canvas, cx: Float, cy: Float, R: Float, s: ClusterState, mode: Int, acc: Int, a: Float) {
        fun ang(v: Float) = 90f + 270f * v / tachMax
        // halo lavande autour de la lunette (img003 : lunette blanche légèrement violacée)
        p.style = Paint.Style.STROKE
        for (k in 1..4) { p.strokeWidth = R * 0.025f * k; p.color = Scr.a(0xFFB4A8F0.toInt(), a * 0.06f); c.drawCircle(cx, cy, R * 1.0f, p) }
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy - R * 0.2f, R * 1.1f, intArrayOf(Scr.a(0xFF1A1D24.toInt(), a), Scr.a(0xFF07080B.toInt(), a), Scr.a(0xFF000000.toInt(), a)), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, R, p); p.shader = null
        // lunette blanche
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.035f
        p.shader = SweepGradient(cx, cy, intArrayOf(Scr.a(0xFFFFFFFF.toInt(), a), Scr.a(0xFFB9C4D6.toInt(), a), Scr.a(0xFFFFFFFF.toInt(), a), Scr.a(0xFF9FAEC6.toInt(), a), Scr.a(0xFFFFFFFF.toInt(), a)), null)
        c.drawCircle(cx, cy, R * 0.985f, p); p.shader = null
        // zones : rouge (redFrom→max) et ambre (bas de l'échelle, comme sur la photo)
        val oval = RectF(cx - R * 0.90f, cy - R * 0.90f, cx + R * 0.90f, cy + R * 0.90f)
        p.strokeWidth = R * 0.075f; p.strokeCap = Paint.Cap.BUTT
        p.color = Scr.a(0xFFE81E14.toInt(), a); c.drawArc(oval, ang(redFrom), ang(tachMax) - ang(redFrom), false, p)
        p.color = Scr.a(0xFFFFB400.toInt(), a); c.drawArc(oval, ang(0f), ang(1f) - ang(0f), false, p)
        // graduations
        p.color = Scr.a(0xFFF4F5F7.toInt(), a)
        val n = (tachMax * 4).toInt()
        for (i in 0..n) {
            val v = tachMax * i / n; val major = i % 4 == 0
            val aa = Kit.rad(ang(v)); val r0 = R * (if (major) 0.82f else 0.87f); val r1 = R * 0.94f
            p.strokeWidth = R * (if (major) 0.022f else 0.010f)
            p.color = Scr.a(if (v >= redFrom) 0xFFFF5040.toInt() else 0xFFF4F5F7.toInt(), a)
            c.drawLine(cx + r0 * cos(aa), cy + r0 * sin(aa), cx + r1 * cos(aa), cy + r1 * sin(aa), p)
        }
        p.style = Paint.Style.FILL
        // le « 0 » tomberait sous le rapport engagé (axe vertical) : l'échelle chiffrée commence à 1
        for (k in 1..tachMax.toInt()) {
            val aa = ang(k.toFloat())
            num(c, "$k", Kit.px(cx, R * 0.66f, aa), Kit.py(cy, R * 0.66f, aa), R * 0.15f,
                Scr.a(if (k >= kotlin.math.ceil(redFrom)) 0xFFFF3A2A.toInt() else 0xFFFFFFFF.toInt(), a))
        }
        Scr.text(c, "Giri / min x 1000", cx, cy - R * 0.40f, R * 0.075f, Scr.a(0xFFDADCE0.toInt(), a))
        if (mode == 1) {
            Scr.text(c, "ESC", cx, cy - R * 0.28f, R * 0.075f, Scr.a(acc, a), bold = true)
            Scr.text(c, "SPORT", cx, cy - R * 0.19f, R * 0.075f, Scr.a(acc, a), bold = true)
        }
        // rapport « P R [N] 1 2 » et mode
        gearStrip(c, cx + R * 0.05f, cy + R * 0.40f, R, s, acc, a)
        Scr.text(c, if (mode == 1) "SPORT" else "STRADA", cx + R * 0.05f, cy + R * 0.70f, R * 0.085f, Scr.a(acc, a), bold = true)
        // aiguille
        needle(c, cx, cy, R, ang(nR.pos), a)

    }

    /**
     * Vue STRADA, distincte de SPORT. Seule description trouvée : l'essai de Gigazine (2017) dit qu'en STRADA
     * « un compte-tours circulaire est affiché au centre de l'écran, et la température d'eau, l'essence restante,
     * la vitesse, etc. sont affichées à gauche et à droite ». Composition faite d'après cette phrase :
     * proportions, couleurs (blanc et gris bleuté) et typographie sont supposées.
     */
    private fun strada(c: Canvas, r: RectF, s: ClusterState, a: Float) {
        val W = r.width(); val H = r.height()
        val acc = accent(0)
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(Scr.a(0xFF101722.toInt(), a), Scr.a(0xFF0A0E16.toInt(), a), Scr.a(0xFF04060A.toInt(), a)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
        hexGrid(c, r, H * 0.05f, Scr.a(0xFF101824.toInt(), a))
        p.style = Paint.Style.FILL
        // compte-tours au centre
        val cx = r.left + W * 0.5f; val cy = r.top + H * 0.51f; val R = H * 0.47f
        tach(c, cx, cy, R, s, 0, acc, a)
        // gauche : température d'eau et essence, en arcs gradués qui épousent le cadran
        val lx = r.left + W * 0.205f
        arcGauge(c, lx, r.top + H * 0.33f, H * 0.2f, ((s.coolant - 50f) / 80f), "50", "130", Icons.K.COOLANT, a, 0xFFF0F2F6.toInt())
        arcGauge(c, lx, r.top + H * 0.75f, H * 0.2f, s.fuel, "0", "1/1", Icons.K.FUEL, a, if (s.fuel < 0.15f) 0xFFE8301C.toInt() else 0xFFF0F2F6.toInt())
        carTop(c, r.left + W * 0.075f, r.top + H * 0.55f, H * 0.26f, a)
        // droite : vitesse en grand, heure, autonomie, odomètre
        val rx = r.left + W * 0.80f
        num(c, "%03d".format(s.speed.toInt()), rx, r.top + H * 0.50f, H * 0.18f, Scr.a(0xFFFFFFFF.toInt(), a))
        Scr.text(c, "km/h", rx, r.top + H * 0.63f, H * 0.05f, Scr.a(0xFFB8C2D2.toInt(), a))
        num(c, s.clock, rx, r.top + H * 0.17f, H * 0.055f, Scr.a(0xFFFFFFFF.toInt(), a))
        num(c, "${(s.fuel * range).toInt()}", rx + W * 0.012f, r.top + H * 0.78f, H * 0.045f, Scr.a(0xFFDDE2EA.toInt(), a), Paint.Align.RIGHT)
        Scr.text(c, "km", rx + W * 0.018f, r.top + H * 0.785f, H * 0.04f, Scr.a(0xFFDDE2EA.toInt(), a), Paint.Align.LEFT, italic = true)
        num(c, "%06d".format(s.odometer.toLong()), rx + W * 0.012f, r.top + H * 0.89f, H * 0.036f, Scr.a(0xFF9AA4B4.toInt(), a), Paint.Align.RIGHT)
        Scr.text(c, "km", rx + W * 0.018f, r.top + H * 0.895f, H * 0.034f, Scr.a(0xFF9AA4B4.toInt(), a), Paint.Align.LEFT, italic = true)
        // filets de séparation bleutés
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.004f; p.color = Scr.a(0xFF3C5A86.toInt(), a * 0.8f)
        c.drawLine(r.left + W * 0.69f, r.top + H * 0.24f, r.left + W * 0.91f, r.top + H * 0.24f, p)
        c.drawLine(r.left + W * 0.69f, r.top + H * 0.70f, r.left + W * 0.91f, r.top + H * 0.70f, p)
        p.style = Paint.Style.FILL
        lamps(c, r.left + W * 0.30f, r.top + H * 0.10f, H * 0.06f, s)
        if (s.ignition && s.handbrake) Icons.draw(c, Icons.K.PARK, r.right - W * 0.06f, r.top + H * 0.86f, H * 0.07f, Scr.a(0xFFFF2A1A.toInt(), a))
    }

    /** Petit arc gradué (demi-cercle ouvert vers le compte-tours) avec index lumineux. */
    private fun arcGauge(c: Canvas, cx: Float, cy: Float, R: Float, v: Float, lo: String, hi: String, icon: Icons.K, a: Float, col: Int) {
        val vv = v.coerceIn(0f, 1f)
        val oval = RectF(cx - R, cy - R, cx + R, cy + R)
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT
        p.strokeWidth = R * 0.12f; p.color = Scr.a(0xFF1E2430.toInt(), a); c.drawArc(oval, 120f, 120f, false, p)
        p.color = Scr.a(col, a); c.drawArc(oval, 240f - 120f * vv, 120f * vv, false, p)
        p.strokeWidth = R * 0.03f; p.color = Scr.a(0xFFE8301C.toInt(), a); c.drawArc(RectF(cx - R * 1.12f, cy - R * 1.12f, cx + R * 1.12f, cy + R * 1.12f), 120f, 14f, false, p)
        for (k in 0..4) {
            val ang = Kit.rad(120f + 30f * k)
            p.strokeWidth = R * 0.025f; p.color = Scr.a(0xFFDDE2EA.toInt(), a)
            c.drawLine(cx + R * 0.82f * cos(ang), cy + R * 0.82f * sin(ang), cx + R * 0.94f * cos(ang), cy + R * 0.94f * sin(ang), p)
        }
        p.style = Paint.Style.FILL
        Scr.text(c, hi, Kit.px(cx, R * 0.62f, 125f), Kit.py(cy, R * 0.62f, 125f), R * 0.2f, Scr.a(0xFFDDE2EA.toInt(), a))
        Scr.text(c, lo, Kit.px(cx, R * 0.62f, 235f), Kit.py(cy, R * 0.62f, 235f) + R * 0.08f, R * 0.2f, Scr.a(0xFFDDE2EA.toInt(), a))
        Icons.draw(c, icon, cx - R * 0.2f, cy, R * 0.32f, Scr.a(0xFFE8E8EA.toInt(), a))
    }

    private fun bar2(c: Canvas, x: Float, y: Float, w: Float, h: Float, v: Float, labels: List<String>, a: Float, col: Int) {
        p.style = Paint.Style.FILL; p.shader = null
        p.color = Scr.a(0xFF1B1E24.toInt(), a); c.drawRect(x, y, x + w, y + h, p)
        val vv = v.coerceIn(0f, 1f)
        p.shader = LinearGradient(x, 0f, x + w, 0f, Scr.a(col, a), Scr.a(Kit.mix(col, 0xFFE8301C.toInt(), 0.5f), a), Shader.TileMode.CLAMP)
        c.drawRect(x, y, x + w * vv, y + h, p); p.shader = null
        p.color = Scr.a(0xFFE8301C.toInt(), a); c.drawRect(x + w * 0.9f, y, x + w, y + h, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = h * 0.12f; p.color = Scr.a(0xFFE6E8EC.toInt(), a); c.drawRect(x, y, x + w, y + h, p)
        p.color = Scr.a(0xFFFF3020.toInt(), a); p.strokeWidth = h * 0.18f; c.drawLine(x + w * 0.5f, y - h * 0.4f, x + w * 0.5f, y + h * 1.4f, p)
        p.style = Paint.Style.FILL
        for ((i, s) in labels.withIndex()) {
            val tx = x + w * i / (labels.size - 1f)
            Scr.text(c, s, tx, y - h * 0.9f, h * 0.95f, Scr.a(if (i == labels.size - 1) 0xFFFF6040.toInt() else 0xFFE6E8EC.toInt(), a))
        }
    }

    /**
     * Témoins des vues STRADA / SPORT : pictogrammes du mod (decals_gauges_*) quand ils sont importés, sinon les
     * pictogrammes vectoriels de MotorSim. Mêmes conditions d'allumage que [warnings].
     */
    private fun lamps(c: Canvas, cx: Float, y: Float, sz: Float, s: ClusterState) {
        val dec = HuracanPack.data?.decals
        if (dec == null) { warnings(c, cx, y, sz, s); return }
        val check = s.ignition && s.ignitionTime < 3f
        val list = listOf(
            Triple("ebrake", Icons.K.PARK, s.ignition && s.handbrake),
            Triple("bat", Icons.K.BATTERY, s.battWarn),
            Triple("", Icons.K.OIL, s.oilWarn),
            Triple("eng", Icons.K.ENGINE, s.ignition && !s.running && s.ignitionTime < 5f),
            Triple("esc", Icons.K.ESP, check || s.running && (s.escOff || s.tcActive && (phase * 4f).toInt() % 2 == 0)),
            Triple("", Icons.K.SEATBELT, check),
        )
        var x = cx - (list.size - 1) * sz * 0.7f
        for ((key, k, on) in list) {
            if (on || check) {
                val b = dec[key]
                if (b != null) {
                    val h = sz * 1.05f; val w = h * b.width / b.height
                    c.drawBitmap(b, null, RectF(x - w / 2, y - h / 2, x + w / 2, y + h / 2), bp)
                } else Icons.draw(c, k, x, y, sz, if (k == Icons.K.OIL || k == Icons.K.SEATBELT) 0xFFFF3020.toInt() else 0xFFFFA000.toInt())
            }
            x += sz * 1.4f
        }
    }
    private val bp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private fun gearStrip(c: Canvas, cx: Float, cy: Float, R: Float, s: ClusterState, acc: Int, a: Float) {
        val list = listOf("P", "R", "N") + (1..spec.trans.gears).map { "$it" }
        val cur = if (s.selector == 'P') "P" else s.gear
        val i = list.indexOf(cur).coerceAtLeast(0)
        val step = R * 0.19f
        for (d in -2..2) {
            if (d == 0) continue
            val j = i + d; if (j !in list.indices) continue
            val gx = cx + d * step + (if (d > 0) step * 0.35f else -step * 0.35f)
            if (beam?.digits != null) num(c, list[j], gx, cy, R * 0.075f, Scr.a(0xFF7C8494.toInt(), a))
            else Scr.text(c, list[j], gx, cy, R * 0.10f, Scr.a(0xFF7C8494.toInt(), a), bold = true, italic = true)
        }
        val dg = beam?.digits
        if (dg != null) {
            // rapport en lettres/chiffres « Lamborghini », plein, avec un léger halo de la couleur du mode
            val gl = if (cur == "D") "A" else cur
            for (k in 3 downTo 1) dg.draw(c, gl, cx + R * 0.004f * k, cy, R * (0.25f + 0.012f * k), Scr.a(acc, a * 0.07f), Paint.Align.CENTER)
            dg.draw(c, gl, cx, cy, R * 0.25f, Scr.a(acc, a), Paint.Align.CENTER)
        } else Scr.gear(c, cur, cx, cy, R * 0.25f, acc, 0xFF060608.toInt(), 0.35f, a, 0.07f, Fonts.exoItalic, 0.95f)
        if (s.manual && s.running) Scr.text(c, "M", cx + R * 0.24f, cy - R * 0.14f, R * 0.07f, Scr.a(acc, a), bold = true)
    }

    private fun needle(c: Canvas, cx: Float, cy: Float, R: Float, deg: Float, a: Float) {
        val rad = Kit.rad(deg)
        val tx = cx + R * 0.90f * cos(rad); val ty = cy + R * 0.90f * sin(rad)
        val bx = cx - R * 0.10f * cos(rad); val by = cy - R * 0.10f * sin(rad)
        val nx = -sin(rad); val ny = cos(rad)
        // ombre portée (décalée vers le bas)
        val sh = Path().apply { moveTo(bx + nx * R * 0.035f + R * 0.02f, by + ny * R * 0.035f + R * 0.035f); lineTo(tx + R * 0.02f, ty + R * 0.035f); lineTo(bx - nx * R * 0.035f + R * 0.02f, by - ny * R * 0.035f + R * 0.035f); close() }
        p.style = Paint.Style.FILL; p.shader = null; p.color = Scr.a(0xFF000000.toInt(), a * 0.55f); c.drawPath(sh, p)
        val path = Path().apply { moveTo(bx + nx * R * 0.04f, by + ny * R * 0.04f); lineTo(tx + nx * R * 0.006f, ty + ny * R * 0.006f); lineTo(tx - nx * R * 0.006f, ty - ny * R * 0.006f); lineTo(bx - nx * R * 0.04f, by - ny * R * 0.03f); close() }
        p.shader = LinearGradient(bx + nx * R * 0.03f, by + ny * R * 0.03f, bx - nx * R * 0.03f, by - ny * R * 0.03f, Scr.a(0xFFFF8A60.toInt(), a), Scr.a(0xFFC8200C.toInt(), a), Shader.TileMode.CLAMP)
        c.drawPath(path, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.012f; p.color = Scr.a(0x66FF6A40, a)
        c.drawLine(bx, by, tx, ty, p); p.style = Paint.Style.FILL
        // moyeu argenté
        p.shader = RadialGradient(cx - R * 0.02f, cy - R * 0.02f, R * 0.09f, intArrayOf(Scr.a(0xFFFFFFFF.toInt(), a), Scr.a(0xFF9AA0A8.toInt(), a), Scr.a(0xFF3A3D42.toInt(), a)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, R * 0.065f, p); p.shader = null
        p.color = Scr.a(0xFF15161A.toInt(), a); c.drawCircle(cx, cy, R * 0.03f, p)
    }

    /**
     * Voiture vue de dessus (indicateur portes/capots, img003) : caisse en coin argentée, pare-brise et vitres
     * fumés, capot moteur à persiennes, ailes arrière larges, rétroviseurs. Dessin d'interprétation, pas l'image d'origine.
     */
    private fun carTop(c: Canvas, cx: Float, cy: Float, h: Float, a: Float) {
        val w = h * 0.46f
        fun X(f: Float) = cx + w * f
        fun Y(f: Float) = cy + h * f
        val body = Path().apply {
            moveTo(X(-0.18f), Y(-0.50f)); lineTo(X(0.18f), Y(-0.50f))                      // nez
            cubicTo(X(0.36f), Y(-0.49f), X(0.44f), Y(-0.42f), X(0.46f), Y(-0.30f))         // aile avant
            lineTo(X(0.42f), Y(-0.08f)); lineTo(X(0.50f), Y(0.12f))                          // taille de guêpe, prise d'air
            lineTo(X(0.52f), Y(0.36f)); cubicTo(X(0.52f), Y(0.46f), X(0.44f), Y(0.50f), X(0.30f), Y(0.50f))
            lineTo(X(-0.30f), Y(0.50f)); cubicTo(X(-0.44f), Y(0.50f), X(-0.52f), Y(0.46f), X(-0.52f), Y(0.36f))
            lineTo(X(-0.50f), Y(0.12f)); lineTo(X(-0.42f), Y(-0.08f)); lineTo(X(-0.46f), Y(-0.30f))
            cubicTo(X(-0.44f), Y(-0.42f), X(-0.36f), Y(-0.49f), X(-0.18f), Y(-0.50f)); close()
        }
        p.style = Paint.Style.FILL
        p.color = Scr.a(0x60000000, a); c.save(); c.translate(w * 0.05f, h * 0.03f); c.drawPath(body, p); c.restore()
        p.shader = LinearGradient(X(-0.5f), 0f, X(0.5f), 0f, intArrayOf(Scr.a(0xFF8E96A6.toInt(), a), Scr.a(0xFFF4F6FA.toInt(), a), Scr.a(0xFFFFFFFF.toInt(), a), Scr.a(0xFF7A8292.toInt(), a)), floatArrayOf(0f, 0.4f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(body, p); p.shader = null
        // habitacle : pare-brise, toit, lunette
        val glass = Path().apply { moveTo(X(-0.30f), Y(-0.20f)); lineTo(X(0.30f), Y(-0.20f)); lineTo(X(0.34f), Y(0.02f)); lineTo(X(0.26f), Y(0.14f)); lineTo(X(-0.26f), Y(0.14f)); lineTo(X(-0.34f), Y(0.02f)); close() }
        p.shader = LinearGradient(0f, Y(-0.2f), 0f, Y(0.14f), Scr.a(0xFF2A3446.toInt(), a), Scr.a(0xFF0C1018.toInt(), a), Shader.TileMode.CLAMP); c.drawPath(glass, p); p.shader = null
        p.color = Scr.a(0xFF9AA2B2.toInt(), a); c.drawRect(X(-0.24f), Y(-0.07f), X(0.24f), Y(0.05f), p)
        // persiennes du capot moteur
        p.color = Scr.a(0xFF2A303C.toInt(), a)
        for (k in 0 until 5) { val y = Y(0.20f + k * 0.05f); c.drawRect(X(-0.22f), y, X(0.22f), y + h * 0.018f, p) }
        // rétroviseurs et nervures du capot avant
        for (sx in floatArrayOf(-1f, 1f)) { c.drawPath(Path().apply { moveTo(X(sx * 0.42f), Y(-0.17f)); lineTo(X(sx * 0.58f), Y(-0.15f)); lineTo(X(sx * 0.42f), Y(-0.11f)); close() }, p) }
        p.style = Paint.Style.STROKE; p.strokeWidth = h * 0.008f; p.color = Scr.a(0x80505868.toInt(), a)
        c.drawLine(X(-0.12f), Y(-0.46f), X(-0.18f), Y(-0.24f), p); c.drawLine(X(0.12f), Y(-0.46f), X(0.18f), Y(-0.24f), p)
        p.style = Paint.Style.FILL
    }

    /** Profil en coin (panneau « Car ») : silhouette d'interprétation d'une berlinette à moteur central, pas une image du véhicule. */
    private fun sideCar(c: Canvas, cx: Float, cy: Float, w: Float, a: Float) {
        val h = w * 0.30f
        fun X(f: Float) = cx + w * f
        fun Y(f: Float) = cy + h * f
        val body = Path().apply {
            moveTo(X(-1.0f), Y(0.30f)); lineTo(X(-0.98f), Y(0.02f)); lineTo(X(-0.62f), Y(-0.18f))      // nez bas, capot
            lineTo(X(-0.30f), Y(-0.30f)); lineTo(X(-0.02f), Y(-0.82f))                              // pare-brise très incliné
            quadTo(X(0.20f), Y(-0.90f), X(0.38f), Y(-0.70f)); lineTo(X(0.86f), Y(-0.40f))            // toit, capot moteur
            lineTo(X(0.98f), Y(-0.36f)); lineTo(X(1.0f), Y(0.10f)); lineTo(X(0.96f), Y(0.42f))
            lineTo(X(0.78f), Y(0.42f)); arcTo(RectF(X(0.44f), Y(-0.05f), X(0.80f), Y(0.95f)), 0f, -180f)
            lineTo(X(-0.42f), Y(0.42f)); arcTo(RectF(X(-0.78f), Y(-0.05f), X(-0.44f), Y(0.95f)), 0f, -180f)
            lineTo(X(-0.98f), Y(0.42f)); close()
        }
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, Y(-0.9f), 0f, Y(0.45f), intArrayOf(Scr.a(0xFFE8ECF2.toInt(), a), Scr.a(0xFFA8B0BE.toInt(), a), Scr.a(0xFF3E4450.toInt(), a)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(body, p); p.shader = null
        // vitrage latéral et prise d'air
        p.color = Scr.a(0xFF141922.toInt(), a)
        c.drawPath(Path().apply { moveTo(X(-0.22f), Y(-0.33f)); lineTo(X(0.0f), Y(-0.72f)); quadTo(X(0.18f), Y(-0.78f), X(0.32f), Y(-0.62f)); lineTo(X(0.30f), Y(-0.34f)); close() }, p)
        c.drawPath(Path().apply { moveTo(X(0.30f), Y(-0.18f)); lineTo(X(0.52f), Y(-0.30f)); lineTo(X(0.44f), Y(0.05f)); close() }, p)
        // ligne de caisse claire
        p.style = Paint.Style.STROKE; p.strokeWidth = h * 0.05f; p.color = Scr.a(0xB0FFFFFF.toInt(), a)
        c.drawLine(X(-0.95f), Y(0.03f), X(0.95f), Y(-0.30f), p); p.style = Paint.Style.FILL
        // roues
        for (x in floatArrayOf(-0.61f, 0.62f)) {
            p.color = Scr.a(0xFF0A0C10.toInt(), a); c.drawCircle(X(x), Y(0.45f), h * 0.42f, p)
            p.shader = SweepGradient(X(x), Y(0.45f), intArrayOf(Scr.a(0xFF6A7080.toInt(), a), Scr.a(0xFFD0D6E0.toInt(), a), Scr.a(0xFF6A7080.toInt(), a)), null)
            c.drawCircle(X(x), Y(0.45f), h * 0.28f, p); p.shader = null
            p.color = Scr.a(0xFF1A1E26.toInt(), a); c.drawCircle(X(x), Y(0.45f), h * 0.08f, p)
        }
    }

    /** Panneau latéral CORSA : fond bleu clair dégradé, plus clair côté bord d'écran (img004). */
    private fun sidePanel(c: Canvas, r: RectF, left: Boolean, a: Float) {
        val W = r.width(); val H = r.height()
        val x0 = if (left) r.left else r.right - W * 0.16f; val x1 = if (left) r.left + W * 0.16f else r.right
        val path = Path().apply {
            if (left) { moveTo(x0, r.top + H * 0.26f); lineTo(x1 - W * 0.02f, r.top + H * 0.26f); lineTo(x1, r.top + H * 0.34f); lineTo(x1, r.top + H * 0.70f); lineTo(x0, r.top + H * 0.70f) }
            else { moveTo(x1, r.top + H * 0.26f); lineTo(x0 + W * 0.02f, r.top + H * 0.26f); lineTo(x0, r.top + H * 0.34f); lineTo(x0, r.top + H * 0.70f); lineTo(x1, r.top + H * 0.70f) }
            close()
        }
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(if (left) x0 else x1, 0f, if (left) x1 else x0, 0f, intArrayOf(Scr.a(0xFF4A6EA6.toInt(), a), Scr.a(0xFF1C2A44.toInt(), a), Scr.a(0xFF0A0F18.toInt(), a)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        p.shader = LinearGradient(0f, r.top + H * 0.26f, 0f, r.top + H * 0.70f, intArrayOf(Scr.a(0x30FFFFFF, a), 0, Scr.a(0x50000000, a)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p); p.shader = null
    }

    /** Jauge horizontale hachurée (img004) : traits obliques blancs, zone rouge finale, index rouge oblique. */
    private fun hatchBar(c: Canvas, x: Float, y: Float, w: Float, h: Float, v: Float, redFrom: Float, labels: List<String>, redLeft: Boolean, a: Float) {
        val n = 34; val step = w / n
        p.style = Paint.Style.STROKE; p.strokeWidth = step * 0.42f; p.strokeCap = Paint.Cap.BUTT
        for (i in 0 until n) {
            val f = (i + 0.5f) / n
            val red = if (redFrom < 0f) false else if (redLeft) f < 1f - redFrom else f >= redFrom
            val filled = if (redLeft) f >= 1f - v.coerceIn(0f, 1f) else f <= v.coerceIn(0f, 1f)
            p.color = Scr.a(when { red -> 0xFFFF4A24.toInt(); filled -> 0xFFF2F4F8.toInt(); else -> 0xFF8A93A6.toInt() }, a * (if (filled || red) 1f else 0.55f))
            val xx = x + i * step
            c.drawLine(xx, y + h * 0.5f, xx + step * 0.6f, y - h * 0.5f, p)
        }
        // index (position courante) : trait rouge oblique qui dépasse
        val vx = x + w * (if (redLeft) 1f - v.coerceIn(0f, 1f) else v.coerceIn(0f, 1f))
        p.strokeWidth = h * 0.16f; p.color = Scr.a(0xFFFF2A14.toInt(), a)
        c.drawLine(vx - h * 0.35f, y + h * 0.9f, vx + h * 0.35f, y - h * 0.9f, p)
        p.style = Paint.Style.FILL
        labels.forEachIndexed { i, l ->
            val lx = x + w * i / (labels.size - 1)
            val red = (if (redLeft) i == 0 else i == labels.size - 1) && redFrom >= 0f
            Scr.text(c, l, lx, y - h * 1.25f, h * 0.85f, Scr.a(if (red) 0xFFFF4A24.toInt() else 0xFFFFFFFF.toInt(), a), tf = Fonts.exoItalic)
        }
    }

    /** Emblème ailé de l'accéléromètre CORSA (img004) : corps central « G », ailes rayées, valeurs 0.0 autour. */
    private fun gWings(c: Canvas, cx: Float, cy: Float, W: Float, H: Float, a: Float) {
        val col = Scr.a(0xFFF2F4F8.toInt(), a)
        p.style = Paint.Style.FILL; p.color = col
        // ailes : bandes horizontales de plus en plus courtes vers le bas, pointes biseautées
        for (side in intArrayOf(-1, 1)) for (k in 0..3) {
            val y0 = cy - H * 0.035f + k * H * 0.018f; val hh = H * 0.010f
            val inner = W * 0.022f; val outer = W * (0.085f - 0.016f * k)
            c.drawPath(Path().apply {
                moveTo(cx + side * inner, y0); lineTo(cx + side * outer, y0); lineTo(cx + side * (outer - W * 0.012f), y0 + hh); lineTo(cx + side * inner, y0 + hh); close()
            }, p)
        }
        // corps central et queue en marches
        c.drawPath(Path().apply { moveTo(cx - W * 0.02f, cy - H * 0.045f); lineTo(cx + W * 0.02f, cy - H * 0.045f); lineTo(cx + W * 0.024f, cy + H * 0.02f); lineTo(cx - W * 0.024f, cy + H * 0.02f); close() }, p)
        for (k in 0..3) { val w = W * (0.012f + 0.006f * k); val y0 = cy + H * (0.03f + 0.02f * k); c.drawRect(cx - w, y0, cx + w, y0 + H * 0.008f, p) }
        Scr.text(c, "G", cx, cy - H * 0.012f, H * 0.04f, Scr.a(0xFF15161A.toInt(), a), tf = Fonts.euro)
        val v = "%.1f".format(abs(gLong))
        Scr.text(c, v, cx, cy - H * 0.085f, H * 0.032f, col, tf = Fonts.exoItalic)
        Scr.text(c, "0.0", cx - W * 0.11f, cy - H * 0.02f, H * 0.032f, col, tf = Fonts.exoItalic)
        Scr.text(c, "0.0", cx + W * 0.11f, cy - H * 0.02f, H * 0.032f, col, tf = Fonts.exoItalic)
        Scr.text(c, "0.0", cx, cy + H * 0.12f, H * 0.032f, col, tf = Fonts.exoItalic)
    }

    // ------------------------------------------------------------------ vue CORSA (ressources du mod BeamNG)
    private var beam: HuracanBeamCorsa? = null
    private var beamFor: HuracanPack.Data? = null

    // ---- mode diagnostic (temporaire) : chemin de rendu réellement emprunté sur l'appareil ----
    private var beamError: String? = null
    private var view = "aucune vue dessinée"
    private var canvasInfo = "jamais dessiné"
    private var drawn = 0L

    /** Moteur de rendu actif et raison d'un éventuel retour au combiné de secours. */
    fun report(): List<String> {
        val why = when {
            beam != null -> null
            beamError != null -> "échec de la cuisson : $beamError"
            HuracanPack.data != null -> "ressources chargées, cuisson pas encore faite"
            HuracanPack.isLoading -> "ressources en cours de chargement"
            HuracanPack.status.startsWith("incomplet") -> "fichiers manquants : ${HuracanPack.missing.joinToString()}"
            HuracanPack.status.startsWith("erreur") -> HuracanPack.status
            else -> "aucune ressource importée (menu Huracán → « importer… »)"
        }
        return listOf(
            "rendu : HuracanCluster · vue $view · $canvasInfo · images ${drawn}",
            "combiné CORSA : " + (beam?.let { "BeamNG actif · ${it.bakeInfo} · chiffres : ${if (it.digits != null) "glyphes du mod" else "Exo (repli : ${HuracanDigits.why})"}" } ?: "SECOURS · raison : $why"),
        )
    }
    private var shownGear = ""; private var prevGear = ""; private var gearT = 1f

    /**
     * Vue CORSA à partir du maillage et des textures du mod fournis par l'utilisateur (voir [HuracanPack]) :
     * façade, tuiles, aiguille comète, chiffres de rapport et témoins viennent de ses fichiers ; MotorSim n'ajoute
     * que les valeurs vivantes (vitesse, odomètre, heure, autonomie, température, chrono, V MED / V MAX).
     */
    private fun corsaPack(c: Canvas, r: RectF, s: ClusterState, a: Float, b: HuracanBeamCorsa) {
        p.style = Paint.Style.FILL; p.shader = null; p.color = Scr.a(0xFF010102.toInt(), a); c.drawRect(r, p)
        val rpm = nR.pos * 1000f
        val oilT = s.coolant + if (s.running) 8f else 0f
        val oilP = if (s.running) (1.5f + s.rpm / 1000f).coerceAtMost(6.5f) else 0f
        b.drawDial(c, rpm, a, floatArrayOf((oilT - 50f) / 120f, oilP / 10f, s.fuel, (s.coolant - 50f) / 80f))
        b.drawShiftLights(c, rpm, a, (phase * 9f).toInt() % 2 == 0)
        // rapport : une rangée de la texture par rapport (display.lua), apparition en 0,18 s. Pas de bandeau
        // « CORSA » par-dessus : il masquait le rapport et le nom du mode est déjà inscrit en rouge près du 10.
        val g = when {
            s.selector == 'P' || s.gear == "P" -> "P"
            s.gear == "R" -> "R"; s.gear == "N" || s.gear.isEmpty() -> "N"
            s.gear.toIntOrNull() != null -> s.gear
            else -> "D"
        }
        if (g != shownGear) { prevGear = shownGear; shownGear = g; gearT = 0f }
        // deux temps sans superposition : l'ancien rapport s'éteint (0,07 s), puis le nouveau apparaît (0,13 s)
        val go = (gearT / 0.07f).coerceIn(0f, 1f)
        val ge = Kit.easeInOut(((gearT - 0.07f) / 0.13f).coerceIn(0f, 1f))
        // halo : bouffée à l'engagement puis lueur stable
        val glow = 1f + 0.6f * (1f - ((gearT - 0.2f) / 0.35f).coerceIn(0f, 1f)) * ge
        if (go < 1f && prevGear.isNotEmpty()) b.drawGear(c, prevGear, a * (1f - go), 1f - 0.05f * go, 1f - go)
        if (go >= 1f || prevGear.isEmpty()) b.drawGear(c, g, a * (if (prevGear.isEmpty()) 1f else ge), 1.10f - 0.10f * ge, glow * ge)
        // pictogrammes et témoins (contrôle des ampoules contact mis, moteur arrêté)
        val bulb = s.ignition && !s.running
        val early = bulb && s.ignitionTime < 4.5f
        val blink = (phase * 3f).toInt() % 2 == 0
        if (s.fuel < 0.12f || early) b.drawIcon(c, "fuel", a)
        if (s.night || early) b.drawIcon(c, "headlight", a)
        if (s.battWarn || bulb) b.drawLamp(c, "battery", "bat", a)
        if (bulb) b.drawLamp(c, "checkengine", "eng", a)
        if (s.handbrake) b.drawLamp(c, "parkingbrake", "ebrake", a)
        if (s.escOff || (s.tcActive && blink) || early) b.drawLamp(c, "esc", "esc", a)
        if (early) {
            b.drawLamp(c, "lowpressure", "tire", a); b.drawLamp(c, "highbeam", "fbeam", a)
            b.drawLamp(c, "signal_L", "turn", a); b.drawLamp(c, "signal_R", "turn", a, mirror = true)
        }
        // valeurs vivantes, aux emplacements laissés libres par la texture, en chiffres « Lamborghini »
        val u = q
        val ink = Scr.a(0xFF141519.toInt(), a); val white = Scr.a(0xFFF4F5F7.toInt(), a)
        num(c, "%06d".format(s.odometer.toLong()), b.rx(372f), b.ry(371f), 19f * u, ink, Paint.Align.RIGHT)
        num(c, "${(s.fuel * range).toInt()}", b.rx(494f), b.ry(371f), 18f * u, ink, Paint.Align.RIGHT)
        num(c, s.clock, b.rx(372f), b.ry(404f), 17f * u, ink, Paint.Align.CENTER)
        num(c, "%.1f".format(java.util.Locale.ROOT, s.outsideTemp.toFloat()), b.rx(545f), b.ry(405f), 15f * u, ink, Paint.Align.RIGHT)
        num(c, "%03d".format(s.speed.toInt().coerceIn(0, 999)), b.rx(982f), b.ry(387f), 37f * u, ink, Paint.Align.RIGHT)
        val lap = s.runTime
        num(c, if (s.running) "%d:%02d.%d".format((lap / 60).toInt(), (lap % 60).toInt(), ((lap * 10) % 10).toInt()) else "-:--.-",
            b.rx(483f), b.ry(315f), 14f * u, white, Paint.Align.CENTER)
        val vmed = if (vn > 0) (vsum / vn).toInt() else 0
        num(c, "$vmed", b.rx(851f), b.ry(320f), 12f * u, white, Paint.Align.RIGHT)
        num(c, "${vmax.toInt()}", b.rx(928f), b.ry(320f), 12f * u, white, Paint.Align.RIGHT)
        num(c, "%.1f".format(java.util.Locale.ROOT, abs(gLong)), b.rx(660f), b.ry(336f), 11f * u, white, Paint.Align.CENTER)
        if (s.manual && s.running && s.rpm > (redFrom - 0.4f) * 1000f && (phase * 8f).toInt() % 2 == 0) {
            p.color = Scr.a(0x30FF2A14, a); c.drawRect(r, p)
        }
    }

    /**
     * Nombre en chiffres « Lamborghini » ([HuracanDigits], tirés des fichiers du mod) ; à défaut, police libre
     * italique. [h] = hauteur des chiffres, [cy] = leur milieu.
     */
    private fun num(c: Canvas, s: String, x: Float, cy: Float, h: Float, color: Int, align: Paint.Align = Paint.Align.CENTER) {
        val dg = beam?.digits
        if (dg != null) dg.draw(c, s, x, cy, h, color, align)
        else Scr.text(c, s, x, cy, h * 1.38f, color, align, tf = Fonts.exoItalic, weight = 0.04f)
    }

    // ------------------------------------------------------------------ vue CORSA dessinée (sans ressources)
    private fun corsa(c: Canvas, r: RectF, s: ClusterState, a: Float) {
        beam?.let { corsaPack(c, r, s, a, it); return }
        val W = r.width(); val H = r.height()
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(Scr.a(0xFF141619.toInt(), a), Scr.a(0xFF08090B.toInt(), a)), null, Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
        c.save(); c.clipRect(r.left, r.top, r.right, r.top + H * 0.45f)
        hexGrid(c, r, H * 0.09f, Scr.a(0xFF2A2D33.toInt(), a))
        c.restore()
        p.style = Paint.Style.FILL
        val cx = r.centerX(); val cy = r.top + H * 0.76f; val R = H * 0.90f; val th = H * 0.14f
        val a0 = 184f; val sweep = 172f
        fun ang(v: Float) = a0 + sweep * v / tachMax
        // tuiles : ≈ 2,5 par millier de tr/min comme sur img004 ; éteintes anthracite, allumées argent
        val n = (tachMax * 2.5f).toInt()
        val rpmK = nR.pos
        for (i in 0 until n) {
            val v0 = tachMax * i / n; val v1 = tachMax * (i + 1) / n
            val g0 = ang(v0) + 0.9f; val g1 = ang(v1) - 0.9f
            val on = rpmK > v0 + 0.01f
            val red = v0 >= redFrom - 0.01f
            val path = Path().apply {
                arcTo(RectF(cx - R, cy - R, cx + R, cy + R), g0, g1 - g0)
                arcTo(RectF(cx - R + th, cy - R + th, cx + R - th, cy + R - th), g1, g0 - g1)
                close()
            }
            val cols = when {
                red && on -> intArrayOf(0xFF6A0A04.toInt(), 0xFFFF4A2A.toInt(), 0xFFFF9A70.toInt(), 0xFF9A1408.toInt())
                red -> intArrayOf(0xFF4A0802.toInt(), 0xFFC8240E.toInt(), 0xFFEE5A3A.toInt(), 0xFF6A0C04.toInt())
                on -> intArrayOf(0xFF6E7278.toInt(), 0xFFF4F6F8.toInt(), 0xFFFFFFFF.toInt(), 0xFF8A8E94.toInt())
                else -> intArrayOf(0xFF0C0D10.toInt(), 0xFF2E3036.toInt(), 0xFF6A6D74.toInt(), 0xFF141518.toInt())
            }
            // dégradé radial : segment bombé (cylindre)
            p.shader = RadialGradient(cx, cy, R, cols.map { Scr.a(it, a) }.toIntArray(), floatArrayOf((R - th) / R, (R - th * 0.55f) / R, (R - th * 0.3f) / R, 1f), Shader.TileMode.CLAMP)
            c.drawPath(path, p)
        }
        p.shader = null
        // filet intérieur et index rouge du régime
        // filet intérieur cranté : il remonte en créneau autour de chaque chiffre (img004)
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.007f; p.color = Scr.a(0xFFE4E6EA.toInt(), a); p.strokeJoin = Paint.Join.MITER
        val rimIn = R - th * 1.25f; val rimOut = R - th * 1.02f
        val rim = Path()
        val nk = tachMax.toInt()
        for (k in 0..nk) {
            val g = ang(k.toFloat()); val hw = 3.2f
            val gs = if (k == 0) a0 else g - hw
            if (k == 0) rim.moveTo(Kit.px(cx, rimOut, a0), Kit.py(cy, rimOut, a0))
            else {
                rim.lineTo(Kit.px(cx, rimIn, gs - 1.2f), Kit.py(cy, rimIn, gs - 1.2f))
                rim.lineTo(Kit.px(cx, rimOut, gs), Kit.py(cy, rimOut, gs))
            }
            rim.arcTo(RectF(cx - rimOut, cy - rimOut, cx + rimOut, cy + rimOut), gs, (if (k == nk) g else g + hw) - gs)
            if (k < nk) {
                rim.lineTo(Kit.px(cx, rimIn, g + hw + 1.2f), Kit.py(cy, rimIn, g + hw + 1.2f))
                val gn = ang(k + 1f) - hw - 1.2f
                rim.arcTo(RectF(cx - rimIn, cy - rimIn, cx + rimIn, cy + rimIn), g + hw + 1.2f, gn - (g + hw + 1.2f))
            }
        }
        c.drawPath(rim, p)
        val ra = Kit.rad(ang(rpmK))
        p.strokeWidth = H * 0.012f; p.color = Scr.a(0xFFFF2A14.toInt(), a)
        c.drawLine(cx + (R - th * 1.4f) * cos(ra), cy + (R - th * 1.4f) * sin(ra), cx + (R + th * 0.05f) * cos(ra), cy + (R + th * 0.05f) * sin(ra), p)
        p.style = Paint.Style.FILL
        for (k in 0..tachMax.toInt()) {
            val g = ang(k.toFloat())
            Scr.text(c, "$k", Kit.px(cx, R - th * 1.62f, g), Kit.py(cy, R - th * 1.62f, g), H * 0.085f,
                Scr.a(if (k >= kotlin.math.ceil(redFrom)) 0xFFFF5A2A.toInt() else 0xFFFFFFFF.toInt(), a), tf = Fonts.exoItalic, weight = 0.05f)
        }
        Scr.text(c, "Giri x 1000", r.left + W * 0.215f, r.top + H * 0.745f, H * 0.04f, Scr.a(0xFFDADCE0.toInt(), a), Paint.Align.RIGHT)
        Scr.text(c, "CORSA", r.left + W * 0.79f, r.top + H * 0.745f, H * 0.045f, Scr.a(0xFFFF4A1A.toInt(), a), Paint.Align.LEFT, bold = true, italic = true)
        // bandeau des rapports + grand rapport
        val list = listOf("P", "R", "N") + (1..spec.trans.gears).map { "$it" }
        val cur = if (s.selector == 'P') "P" else s.gear
        val i = list.indexOf(cur).coerceAtLeast(0)
        p.shader = LinearGradient(r.left + W * 0.3f, 0f, r.left + W * 0.7f, 0f, intArrayOf(0, Scr.a(0xFF5A5D63.toInt(), a * 0.8f), Scr.a(0xFF5A5D63.toInt(), a * 0.8f), 0), floatArrayOf(0f, 0.2f, 0.8f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r.left + W * 0.30f, r.top + H * 0.40f, r.left + W * 0.70f, r.top + H * 0.50f, p); p.shader = null
        Scr.text(c, list.subList(0, i).joinToString(""), cx - W * 0.06f, r.top + H * 0.45f, H * 0.06f, Scr.a(0xFF2A2C30.toInt(), a), Paint.Align.RIGHT, bold = true, italic = true, spacing = 0.4f)
        Scr.text(c, list.subList(min(i + 1, list.size), list.size).joinToString(""), cx + W * 0.06f, r.top + H * 0.45f, H * 0.06f, Scr.a(0xFF2A2C30.toInt(), a), Paint.Align.LEFT, bold = true, italic = true, spacing = 0.4f)
        Scr.gear(c, cur, cx, r.top + H * 0.42f, H * 0.30f, 0xFFFF4A1A.toInt(), 0xFF0E0F11.toInt(), 0.25f, a, 0.045f, Fonts.exoItalic, 0.78f)
        Scr.text(c, "ESC", cx + W * 0.07f, r.top + H * 0.24f, H * 0.04f, Scr.a(0xFFFF4A1A.toInt(), a), bold = true)
        Scr.text(c, "CORSA", cx + W * 0.07f, r.top + H * 0.285f, H * 0.04f, Scr.a(0xFFFF4A1A.toInt(), a), bold = true)
        // chrono / vitesses moyenne et maxi
        Scr.text(c, "GIRO 1", r.left + W * 0.36f, r.top + H * 0.58f, H * 0.032f, Scr.a(0xFFBFC2C8.toInt(), a))
        Scr.text(c, "1) --.--.--", r.left + W * 0.36f, r.top + H * 0.63f, H * 0.045f, Scr.a(0xFFFFFFFF.toInt(), a), italic = true)
        val vmed = if (vn > 0) (vsum / vn).toInt() else 0
        Scr.text(c, "$vmed km/h", r.left + W * 0.62f, r.top + H * 0.60f, H * 0.045f, Scr.a(0xFFFFFFFF.toInt(), a), italic = true)
        Scr.text(c, "${vmax.toInt()} km/h", r.left + W * 0.69f, r.top + H * 0.60f, H * 0.045f, Scr.a(0xFFFFFFFF.toInt(), a), italic = true)
        Scr.text(c, "V MED", r.left + W * 0.62f, r.top + H * 0.655f, H * 0.03f, Scr.a(0xFFBFC2C8.toInt(), a))
        Scr.text(c, "V MAX", r.left + W * 0.69f, r.top + H * 0.655f, H * 0.03f, Scr.a(0xFFBFC2C8.toInt(), a))
        // accéléromètre (g longitudinal mesuré sur la vitesse)
        gWings(c, cx, r.top + H * 0.715f, W, H, a)
        // jauges latérales
        val oilT = (s.coolant + if (s.running) 8f else 0f)
        val oilP = if (s.running) (1.5f + s.rpm / 1000f).coerceAtMost(6.5f) else 0f
        sidePanel(c, r, true, a); sidePanel(c, r, false, a)
        hatchBar(c, r.left + W * 0.04f, r.top + H * 0.40f, W * 0.11f, H * 0.035f, (oilT - 50f) / 120f, 0.67f, listOf("50", "130", "170"), false, a)
        hatchBar(c, r.left + W * 0.04f, r.top + H * 0.56f, W * 0.11f, H * 0.035f, oilP / 10f, 0.75f, listOf("0", "5", "10"), false, a)
        Scr.text(c, "Temp. Olio", r.left + W * 0.09f, r.top + H * 0.31f, H * 0.032f, Scr.a(0xFFBFC2C8.toInt(), a))
        Scr.text(c, "Press. Olio", r.left + W * 0.09f, r.top + H * 0.655f, H * 0.032f, Scr.a(0xFFBFC2C8.toInt(), a))
        hatchBar(c, r.right - W * 0.15f, r.top + H * 0.40f, W * 0.11f, H * 0.035f, s.fuel, -0.15f, listOf("0", "50", "100"), false, a)
        hatchBar(c, r.right - W * 0.15f, r.top + H * 0.56f, W * 0.11f, H * 0.035f, (s.coolant - 50f) / 80f, 0.75f, listOf("130", "90", "50"), true, a)
        Scr.text(c, "Benzina", r.right - W * 0.09f, r.top + H * 0.31f, H * 0.032f, Scr.a(0xFFBFC2C8.toInt(), a))
        Scr.text(c, "Temp. Acqua", r.right - W * 0.09f, r.top + H * 0.655f, H * 0.032f, Scr.a(0xFFBFC2C8.toInt(), a))
        // plaques blanches en bas
        val pl = Path().apply { moveTo(r.left + W * 0.12f, r.top + H * 0.80f); lineTo(r.left + W * 0.45f, r.top + H * 0.80f); lineTo(r.left + W * 0.48f, r.bottom); lineTo(r.left + W * 0.15f, r.bottom); close() }
        val pr = Path().apply { moveTo(r.left + W * 0.55f, r.top + H * 0.80f); lineTo(r.left + W * 0.88f, r.top + H * 0.80f); lineTo(r.left + W * 0.85f, r.bottom); lineTo(r.left + W * 0.52f, r.bottom); close() }
        p.shader = LinearGradient(0f, r.top + H * 0.8f, 0f, r.bottom, Scr.a(0xFFF4F5F7.toInt(), a), Scr.a(0xFFC8CACF.toInt(), a), Shader.TileMode.CLAMP)
        c.drawPath(pl, p); c.drawPath(pr, p); p.shader = null
        val ink = Scr.a(0xFF15161A.toInt(), a)
        Scr.text(c, "%06d km".format(s.odometer.toLong()), r.left + W * 0.22f, r.top + H * 0.86f, H * 0.055f, ink, bold = true, italic = true)
        Scr.text(c, "${(s.fuel * range).toInt()} km", r.left + W * 0.39f, r.top + H * 0.86f, H * 0.06f, ink, bold = true, italic = true)
        Scr.text(c, s.clock, r.left + W * 0.24f, r.top + H * 0.94f, H * 0.065f, ink, bold = true, italic = true)
        Scr.text(c, "%.1f °C".format(s.outsideTemp.toFloat()), r.left + W * 0.39f, r.top + H * 0.94f, H * 0.05f, ink, bold = true, italic = true)
        Scr.text(c, "%03d".format(s.speed.toInt()), r.left + W * 0.70f, r.top + H * 0.905f, H * 0.15f, ink, bold = true, italic = true)
        Scr.text(c, "km/h", r.left + W * 0.79f, r.top + H * 0.86f, H * 0.04f, ink, Paint.Align.LEFT)
        if (s.manual && s.running && s.rpm > (redFrom - 0.4f) * 1000f && (phase * 8f).toInt() % 2 == 0) {
            p.color = Scr.a(0x40FF2A14, a); c.drawRect(r, p)
        }
        warnings(c, cx, r.top + H * 0.75f, H * 0.05f, s)
    }
}
