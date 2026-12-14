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

    protected fun hexPath(cx: Float, cy: Float, r: Float, flat: Boolean = true): Path = Path().apply {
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
            Triple(Icons.K.ESP, 0xFFFFA000.toInt(), check),
            Triple(Icons.K.SEATBELT, 0xFFFF3020.toInt(), check),
        )
        var x = cx - (list.size - 1) * sz * 0.7f
        for ((k, col, on) in list) { if (on || check) Icons.draw(c, k, x, y, sz, col); x += sz * 1.4f }
    }

    /** Opacité globale : écran éteint sans contact, allumage progressif. */
    protected fun litLevel(s: ClusterState) = if (!s.ignition) 0f else min(1f, s.ignitionTime / 0.35f)
}

/**
 * Huracán Performante — « Lamborghini Virtual Cockpit » 12,3" : grand compte-tours central circulaire
 * (STRADA, SPORT) et barre horizontale en CORSA, couleurs liées au mode ANIMA, rapport au centre
 * d'un hexagone, vitesse numérique, animation d'accueil.
 */
class HuracanCluster(spec: VehicleSpec) : LamboTft(spec) {
    private val modeCol = intArrayOf(0xFFDDEBFF.toInt(), 0xFFFFB400.toInt(), 0xFFFF2B2B.toInt())

    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val H = r.height(); val W = r.width()
        // cadre de l'écran
        p.style = Paint.Style.FILL; p.shader = null; p.color = 0xFF000000.toInt()
        c.drawRoundRect(r, H * 0.05f, H * 0.05f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.012f; p.color = 0xFF1C1D20.toInt()
        c.drawRoundRect(r, H * 0.05f, H * 0.05f, p)
        val lit = litLevel(s)
        if (lit <= 0f) return
        val accent = modeCol[s.mode.coerceIn(0, 2)]
        c.save(); c.clipRect(r)
        hexGrid(c, r, H * 0.06f, Kit.withAlpha(0xFF101215.toInt(), lit))

        val t = s.ignitionTime
        // accueil : logo HURACÁN puis balayage
        if (!s.running && t < 1.6f) {
            tp.typeface = Kit.condensedBold; tp.textSize = H * 0.14f; tp.letterSpacing = 0.35f
            tp.color = Kit.withAlpha(0xFFE8E8E8.toInt(), (t / 0.5f).coerceIn(0f, 1f) * (1f - ((t - 1.2f) / 0.4f).coerceIn(0f, 1f)))
            Kit.textCentered(c, "HURACÁN", r.centerX(), r.centerY() - H * 0.05f, tp)
            tp.textSize = H * 0.05f
            Kit.textCentered(c, "PERFORMANTE", r.centerX(), r.centerY() + H * 0.1f, tp)
            tp.letterSpacing = 0f
            c.restore(); return
        }
        val sw = Kit.sweep(t - 1.6f, 1.3f)
        val rpmK = if (sw > 0f) sw * tachMax else s.rpm / 1000f
        nR.update(rpmK.coerceIn(0f, tachMax), dt)
        val shiftLight = s.manual && s.running && s.rpm > (redFrom - 0.5f) * 1000f
        flash += dt * 14f

        if (s.mode == 2) corsa(c, r, s, accent, lit, shiftLight) else round(c, r, s, accent, lit, shiftLight)

        // bas d'écran : mode ANIMA, A/M, totaliseur
        tp.typeface = Kit.condensedBold; tp.textSize = H * 0.055f; tp.color = Kit.withAlpha(accent, lit); tp.letterSpacing = 0.2f
        Kit.textCentered(c, s.modeName, r.centerX(), r.bottom - H * 0.06f, tp)
        tp.letterSpacing = 0f
        tp.typeface = Kit.condensed; tp.textSize = H * 0.045f; tp.color = Kit.withAlpha(0xFFBFC2C8.toInt(), lit)
        Kit.textCentered(c, String.format("%d km", s.odometer.toLong()), r.left + W * 0.12f, r.bottom - H * 0.06f, tp)
        Kit.textCentered(c, s.clock, r.right - W * 0.1f, r.bottom - H * 0.06f, tp)
        warnings(c, r.centerX(), r.top + H * 0.07f, H * 0.06f, s)
        c.restore()
    }

    private fun gearBlock(c: Canvas, cx: Float, cy: Float, size: Float, s: ClusterState, accent: Int, lit: Float) {
        p.style = Paint.Style.STROKE; p.strokeWidth = size * 0.04f; p.shader = null
        p.color = Kit.withAlpha(accent, lit * 0.9f)
        c.drawPath(hexPath(cx, cy, size, false), p)
        tp.typeface = Kit.condensedBold; tp.textSize = size * 1.15f; tp.color = Kit.withAlpha(0xFFFFFFFF.toInt(), lit)
        Kit.textCentered(c, s.gear, cx, cy, tp)
        tp.textSize = size * 0.28f; tp.color = Kit.withAlpha(accent, lit)
        if (s.selector == 'D') Kit.textCentered(c, if (s.manual) "M" else "A", cx + size * 0.62f, cy - size * 0.55f, tp)
    }

    private fun round(c: Canvas, r: RectF, s: ClusterState, accent: Int, lit: Float, shift: Boolean) {
        val H = r.height(); val W = r.width()
        val cx = r.centerX(); val cy = r.top + H * 0.48f
        val R = H * 0.39f
        val a0 = 140f; val sw = 260f
        fun ang(v: Float) = a0 + sw * v / tachMax
        // anneau extérieur
        p.style = Paint.Style.FILL; p.shader = RadialGradient(cx, cy, R, intArrayOf(0xFF000000.toInt(), 0xFF0B0C0E.toInt(), 0xFF15171A.toInt()), floatArrayOf(0f, 0.8f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, R, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.008f; p.color = Kit.withAlpha(if (shift && (flash.toInt() % 2 == 0)) 0xFFFF2020.toInt() else accent, lit)
        c.drawCircle(cx, cy, R, p)
        // traînée balayée
        val rr = R * 0.88f
        p.strokeWidth = R * 0.12f; p.strokeCap = Paint.Cap.BUTT
        p.shader = LinearGradient(cx - R, cy, cx + R, cy, Kit.withAlpha(accent, 0.15f * lit), Kit.withAlpha(accent, 0.55f * lit), Shader.TileMode.CLAMP)
        c.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), a0, sw * nR.pos / tachMax, false, p)
        p.shader = null
        // zone rouge
        p.color = Kit.withAlpha(0xFFFF1E1E.toInt(), lit * 0.85f)
        c.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), ang(redFrom), ang(tachMax) - ang(redFrom), false, p)
        // graduations
        p.strokeWidth = H * 0.006f
        for (i in 0..(tachMax * 4).toInt()) {
            val v = i / 4f; val a = ang(v); val major = i % 4 == 0
            p.color = Kit.withAlpha(if (v >= redFrom) 0xFFFF4040.toInt() else 0xFFE6E8EC.toInt(), lit)
            val r0 = R * 0.96f; val r1 = if (major) R * 0.8f else R * 0.9f
            p.strokeWidth = if (major) H * 0.009f else H * 0.004f
            c.drawLine(Kit.px(cx, r0, a), Kit.py(cy, r0, a), Kit.px(cx, r1, a), Kit.py(cy, r1, a), p)
        }
        tp.typeface = Kit.condensedBold; tp.textSize = R * 0.15f
        for (k in 0..tachMax.toInt()) {
            val a = ang(k.toFloat())
            tp.color = Kit.withAlpha(if (k >= redFrom) 0xFFFF4040.toInt() else 0xFFF2F2F2.toInt(), lit)
            Kit.textCentered(c, "$k", Kit.px(cx, R * 0.66f, a), Kit.py(cy, R * 0.66f, a), tp)
        }
        // pointeur
        val a = ang(nR.pos)
        p.strokeWidth = H * 0.016f; p.strokeCap = Paint.Cap.ROUND; p.color = Kit.withAlpha(0xFFFFFFFF.toInt(), lit)
        c.drawLine(Kit.px(cx, R * 0.74f, a), Kit.py(cy, R * 0.74f, a), Kit.px(cx, R * 0.99f, a), Kit.py(cy, R * 0.99f, a), p)
        p.strokeWidth = H * 0.03f; p.color = Kit.withAlpha(accent, lit * 0.35f)
        c.drawLine(Kit.px(cx, R * 0.74f, a), Kit.py(cy, R * 0.74f, a), Kit.px(cx, R * 0.99f, a), Kit.py(cy, R * 0.99f, a), p)
        p.strokeCap = Paint.Cap.BUTT

        gearBlock(c, cx, cy - R * 0.05f, R * 0.26f, s, accent, lit)
        tp.typeface = Kit.condensedBold; tp.textSize = R * 0.2f; tp.color = Kit.withAlpha(0xFFFFFFFF.toInt(), lit)
        Kit.textCentered(c, "${s.speed.toInt()}", cx, cy + R * 0.42f, tp)
        tp.typeface = Kit.condensed; tp.textSize = R * 0.07f; tp.color = Kit.withAlpha(0xFFA0A4AA.toInt(), lit)
        Kit.textCentered(c, "km/h", cx, cy + R * 0.56f, tp)

        // panneaux latéraux
        val bw = W * 0.17f; val bh = H * 0.018f
        val lx = r.left + W * 0.06f
        bar(c, lx, r.top + H * 0.38f, bw, bh, (s.coolant - 40f) / 90f, Kit.mix(0xFF4AA3FF.toInt(), 0xFFE8E8E8.toInt(), (s.coolant - 40f) / 50f), "H2O", "${s.coolant.toInt()}°C", lit)
        bar(c, lx, r.top + H * 0.55f, bw, bh, (s.coolant * 1.05f - 40f) / 100f, 0xFFE8E8E8.toInt(), "OIL", "${(s.coolant * 1.05f).toInt()}°C", lit)
        val rx = r.right - W * 0.06f - bw
        bar(c, rx, r.top + H * 0.38f, bw, bh, s.fuel, if (s.fuel < 0.12f) 0xFFFFA000.toInt() else 0xFFE8E8E8.toInt(), "FUEL", "${(s.fuel * 83).toInt()} L", lit)
        bar(c, rx, r.top + H * 0.55f, bw, bh, (s.throttle), accent, "THROTTLE", "${(s.throttle * 100).toInt()}%", lit)
    }

    /**
     * CORSA d'après la photo de référence du dossier V6 : large arc de compte-tours (0 en bas à gauche,
     * 10 en bas à droite, zone rouge en fin d'arc), grand rapport rouge au centre, vitesse numérique en bas.
     * Disposition recréée à la main d'après une photo ; les détails (petits afficheurs latéraux) sont simplifiés.
     */
    private fun corsa(c: Canvas, r: RectF, s: ClusterState, accent: Int, lit: Float, shift: Boolean) {
        val H = r.height(); val W = r.width()
        val cx = r.centerX(); val cy = r.top + H * 0.74f; val R = H * 0.62f
        val a0 = 172f; val sw = 196f
        fun ang(v: Float) = a0 + sw * v / tachMax
        val rr = R * 0.94f
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT
        // rail de l'arc
        p.strokeWidth = H * 0.05f; p.color = Kit.withAlpha(0xFF15171A.toInt(), lit)
        c.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), a0, sw, false, p)
        // remplissage jusqu'au régime courant (blanc), zone rouge en fin d'arc
        p.color = Kit.withAlpha(0xFFE9EBEE.toInt(), lit * 0.9f)
        val fill = sw * nR.pos / tachMax
        c.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), a0, minOf(fill, ang(redFrom) - a0), false, p)
        p.color = Kit.withAlpha(if (shift && flash.toInt() % 2 == 0) 0xFFFFFFFF.toInt() else 0xFFFF2020.toInt(), lit)
        if (fill > ang(redFrom) - a0) c.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), ang(redFrom), fill - (ang(redFrom) - a0), false, p)
        p.strokeWidth = H * 0.008f; p.color = Kit.withAlpha(0x88FF2020.toInt(), lit)
        val rr2 = R * 1.0f
        c.drawArc(RectF(cx - rr2, cy - rr2, cx + rr2, cy + rr2), ang(redFrom), ang(tachMax) - ang(redFrom), false, p)
        // graduations et chiffres
        for (i in 0..(tachMax * 2).toInt()) {
            val v = i / 2f; val a = ang(v); val major = i % 2 == 0
            p.color = Kit.withAlpha(if (v >= redFrom) 0xFFFF4040.toInt() else 0xFFEDEDED.toInt(), lit)
            p.strokeWidth = if (major) H * 0.008f else H * 0.004f
            val r0 = R * 0.84f; val r1 = if (major) R * 0.76f else R * 0.80f
            c.drawLine(Kit.px(cx, r0, a), Kit.py(cy, r0, a), Kit.px(cx, r1, a), Kit.py(cy, r1, a), p)
        }
        tp.typeface = Kit.condensedBold; tp.textSize = H * 0.075f
        for (k in 1..tachMax.toInt()) {
            val a = ang(k.toFloat())
            tp.color = Kit.withAlpha(if (k >= redFrom) 0xFFFF4040.toInt() else 0xFFF2F2F2.toInt(), lit)
            Kit.textCentered(c, "$k", Kit.px(cx, R * 0.66f, a), Kit.py(cy, R * 0.66f, a), tp)
        }
        // rapport : grand chiffre rouge
        tp.typeface = Kit.condensedBold; tp.textSize = H * 0.5f; tp.color = Kit.withAlpha(0xFFFF2B2B.toInt(), lit)
        Kit.textCentered(c, s.gear, cx, r.top + H * 0.5f, tp)
        // vitesse numérique, en bas au centre
        tp.textSize = H * 0.13f; tp.color = Kit.withAlpha(0xFFFFFFFF.toInt(), lit)
        Kit.textCentered(c, String.format("%03d", s.speed.toInt()), cx + W * 0.05f, r.top + H * 0.82f, tp)
        tp.textSize = H * 0.045f; tp.typeface = Kit.condensed; tp.color = Kit.withAlpha(0xFFA0A4AA.toInt(), lit)
        Kit.textCentered(c, "km/h", cx + W * 0.15f, r.top + H * 0.84f, tp)
    }
}

/**
 * Aventador LP 780-4 Ultimae — écran TFT : compte-tours en arc à segments dans un cadre angulaire
 * en « Y », rapport dans un hexagone, ailes latérales (températures, carburant), modes
 * STRADA / SPORT / CORSA (barre horizontale) / EGO, accueil « ULTIMAE ».
 */
class AventadorCluster(spec: VehicleSpec) : LamboTft(spec) {
    private val modeCol = intArrayOf(0xFFF0F0F0.toInt(), 0xFFFFA000.toInt(), 0xFFFF2B2B.toInt(), 0xFF39D0E0.toInt())
    private val bronze = 0xFFC8A24A.toInt()

    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val H = r.height(); val W = r.width()
        p.style = Paint.Style.FILL; p.shader = null; p.color = 0xFF000000.toInt()
        val frame = Path().apply {
            moveTo(r.left + W * 0.04f, r.top); lineTo(r.right - W * 0.04f, r.top); lineTo(r.right, r.top + H * 0.3f)
            lineTo(r.right - W * 0.03f, r.bottom); lineTo(r.left + W * 0.03f, r.bottom); lineTo(r.left, r.top + H * 0.3f); close()
        }
        c.drawPath(frame, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.012f; p.color = 0xFF1E1F22.toInt(); c.drawPath(frame, p)
        val lit = litLevel(s)
        if (lit <= 0f) return
        c.save(); c.clipPath(frame)
        val mode = s.mode.coerceIn(0, 3)
        val accent = modeCol[mode]
        val t = s.ignitionTime
        if (!s.running && t < 1.8f) {
            hexGrid(c, r, H * 0.05f, Kit.withAlpha(bronze, 0.12f * (t / 1.8f)))
            tp.typeface = Kit.condensedBold; tp.textSize = H * 0.16f; tp.letterSpacing = 0.4f
            tp.color = Kit.withAlpha(bronze, (t / 0.6f).coerceIn(0f, 1f) * (1f - ((t - 1.4f) / 0.4f).coerceIn(0f, 1f)))
            Kit.textCentered(c, "ULTIMAE", r.centerX(), r.centerY() - H * 0.04f, tp)
            tp.textSize = H * 0.05f; tp.letterSpacing = 0.3f
            Kit.textCentered(c, "LP 780-4", r.centerX(), r.centerY() + H * 0.12f, tp)
            tp.letterSpacing = 0f
            c.restore(); return
        }
        val sw = Kit.sweep(t - 1.8f, 1.4f)
        nR.update((if (sw > 0f) sw * tachMax else s.rpm / 1000f).coerceIn(0f, tachMax), dt)
        flash += dt * 14f
        val shift = s.manual && s.running && s.rpm > (redFrom - 0.4f) * 1000f

        // lignes en Y caractéristiques
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.006f; p.color = Kit.withAlpha(bronze, 0.35f * lit)
        c.drawLine(r.left + W * 0.03f, r.top + H * 0.3f, r.left + W * 0.32f, r.top + H * 0.5f, p)
        c.drawLine(r.right - W * 0.03f, r.top + H * 0.3f, r.right - W * 0.32f, r.top + H * 0.5f, p)

        if (mode == 2) {
            val br = RectF(r.left + W * 0.08f, r.top + H * 0.12f, r.right - W * 0.08f, r.top + H * 0.24f)
            horizontalTach(c, br, nR.pos, 0xFFF0F0F0.toInt(), lit)
            if (shift && flash.toInt() % 2 == 0) {
                p.style = Paint.Style.FILL; p.color = 0x66FF2020; c.drawRect(br, p)
            }
            gear(c, r.centerX(), r.top + H * 0.58f, H * 0.2f, s, accent, lit)
            tp.typeface = Kit.condensedBold; tp.textSize = H * 0.15f; tp.color = Kit.withAlpha(0xFFFFFFFF.toInt(), lit)
            Kit.textCentered(c, "${s.speed.toInt()}", r.left + W * 0.26f, r.top + H * 0.6f, tp)
            tp.textSize = H * 0.045f; tp.typeface = Kit.condensed; tp.color = Kit.withAlpha(0xFF9A9A9A.toInt(), lit)
            Kit.textCentered(c, "km/h", r.left + W * 0.26f, r.top + H * 0.72f, tp)
        } else {
            val cx = r.centerX(); val cy = r.top + H * 0.56f; val R = H * 0.46f
            val a0 = 150f; val swp = 240f
            fun ang(v: Float) = a0 + swp * v / tachMax
            // segments de l'arc
            val n = (tachMax * 5).toInt()
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT; p.strokeWidth = R * 0.13f
            val rr = R * 0.86f
            val box = RectF(cx - rr, cy - rr, cx + rr, cy + rr)
            for (i in 0 until n) {
                val v = tachMax * i / n
                val on = nR.pos > v
                p.color = when {
                    !on -> Kit.withAlpha(0xFF1C1D21.toInt(), lit)
                    v >= redFrom -> Kit.withAlpha(0xFFFF2020.toInt(), lit)
                    shift && flash.toInt() % 2 == 0 -> Kit.withAlpha(0xFFFF2020.toInt(), lit)
                    else -> Kit.withAlpha(accent, lit * (0.55f + 0.45f * i / n))
                }
                c.drawArc(box, ang(v) + 0.6f, swp / n - 1.2f, false, p)
            }
            // repères et chiffres
            tp.typeface = Kit.condensedBold; tp.textSize = R * 0.13f
            p.strokeWidth = H * 0.006f
            for (k in 0..tachMax.toInt()) {
                val a = ang(k.toFloat())
                p.color = Kit.withAlpha(0xFFDADADA.toInt(), lit)
                c.drawLine(Kit.px(cx, R * 1.0f, a), Kit.py(cy, R * 1.0f, a), Kit.px(cx, R * 0.94f, a), Kit.py(cy, R * 0.94f, a), p)
                tp.color = Kit.withAlpha(if (k >= redFrom) 0xFFFF3030.toInt() else 0xFFEFEFEF.toInt(), lit)
                Kit.textCentered(c, "$k", Kit.px(cx, R * 0.62f, a), Kit.py(cy, R * 0.62f, a), tp)
            }
            gear(c, cx, cy + R * 0.02f, R * 0.25f, s, accent, lit)
            tp.typeface = Kit.condensedBold; tp.textSize = R * 0.17f; tp.color = Kit.withAlpha(0xFFFFFFFF.toInt(), lit)
            Kit.textCentered(c, "${s.speed.toInt()}", cx, cy - R * 0.42f, tp)
            tp.typeface = Kit.condensed; tp.textSize = R * 0.065f; tp.color = Kit.withAlpha(0xFF9A9A9A.toInt(), lit)
            Kit.textCentered(c, "km/h", cx, cy - R * 0.3f, tp)
            // ailes
            val bw = W * 0.16f; val bh = H * 0.016f
            bar(c, r.left + W * 0.07f, r.top + H * 0.62f, bw, bh, (s.coolant - 40f) / 90f, accent, "H2O", "${s.coolant.toInt()}°C", lit)
            bar(c, r.left + W * 0.07f, r.top + H * 0.78f, bw, bh, (s.coolant * 1.07f - 40f) / 100f, accent, "OIL", "${(s.coolant * 1.07f).toInt()}°C", lit)
            bar(c, r.right - W * 0.07f - bw, r.top + H * 0.62f, bw, bh, s.fuel, if (s.fuel < 0.12f) 0xFFFFA000.toInt() else accent, "FUEL", "${(s.fuel * 90).toInt()} L", lit)
            bar(c, r.right - W * 0.07f - bw, r.top + H * 0.78f, bw, bh, s.boost.coerceAtLeast(s.throttle), accent, "LOAD", "${(s.throttle * 100).toInt()}%", lit)
        }
        tp.typeface = Kit.condensedBold; tp.textSize = H * 0.055f; tp.color = Kit.withAlpha(accent, lit); tp.letterSpacing = 0.25f
        Kit.textCentered(c, s.modeName, r.centerX(), r.bottom - H * 0.07f, tp)
        tp.letterSpacing = 0f
        tp.typeface = Kit.condensed; tp.textSize = H * 0.042f; tp.color = Kit.withAlpha(0xFFB0B0B0.toInt(), lit)
        Kit.textCentered(c, String.format("%d km", s.odometer.toLong()), r.left + W * 0.16f, r.top + H * 0.2f, tp)
        Kit.textCentered(c, s.clock, r.right - W * 0.16f, r.top + H * 0.2f, tp)
        warnings(c, r.centerX(), r.bottom - H * 0.17f, H * 0.05f, s)
        c.restore()
    }

    private fun gear(c: Canvas, cx: Float, cy: Float, size: Float, s: ClusterState, accent: Int, lit: Float) {
        p.style = Paint.Style.FILL; p.shader = null; p.color = Kit.withAlpha(0xFF0C0C0E.toInt(), lit)
        c.drawPath(hexPath(cx, cy, size, true), p)
        p.style = Paint.Style.STROKE; p.strokeWidth = size * 0.05f; p.color = Kit.withAlpha(bronze, lit)
        c.drawPath(hexPath(cx, cy, size, true), p)
        tp.typeface = Kit.condensedBold; tp.textSize = size * 1.1f; tp.color = Kit.withAlpha(0xFFFFFFFF.toInt(), lit)
        Kit.textCentered(c, s.gear, cx, cy, tp)
        if (s.selector == 'D') {
            tp.textSize = size * 0.3f; tp.color = Kit.withAlpha(accent, lit)
            Kit.textCentered(c, if (s.manual) "M" else "A", cx, cy + size * 0.68f, tp)
        }
    }
}
