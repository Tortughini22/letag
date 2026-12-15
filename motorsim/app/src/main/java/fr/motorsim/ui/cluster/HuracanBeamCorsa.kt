package fr.motorsim.ui.cluster

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Vue CORSA de la Huracán rendue avec le maillage et les textures du mod BeamNG fournis par l'utilisateur
 * ([HuracanPack]). Composition, du fond vers l'avant (ordre lu dans gauge.dae : décalages des pièces le long de
 * la normale du cadran) :
 *  1. tuiles en relief (atlas, rangée « tiles »), éteintes ;
 *  2. les mêmes tuiles éclairées, découpées par la luminance de l'aiguille « comète » (INT_Display_new :
 *     dégradé blanc → noir sur 131°, tête à droite) qui tourne autour de l'axe du nœud huracan_needle_rpm ;
 *  3. trait rouge de l'aiguille (2 triangles de la même pièce) ;
 *  4. treillis des tuiles puis façade (chiffres, jauges latérales, plaques brossées) avec sa fenêtre en arc ;
 *  5. chiffres de rapport (huracan_display, une rangée par rapport, comme display.lua du mod), voyants de
 *     régime (seuils de rpmlight.lua), pictogrammes essence / feux, témoins.
 *
 * Écarts assumés par rapport au mod : dans BeamNG la comète est opaque (alpha test) et recouvre les tuiles ;
 * ici elle module leur éclairage, ce qui garde le relief et les tuiles rouges rouges, comme sur la photo de
 * l'écran réel (img004). La loi angle/régime est mesurée sur les chiffres de l'atlas (0 à 149,8°, 10 à 31,3°)
 * et non reprise du JBeam (rotation −0,011°/tr/min autour d'un axe redressé par le moteur de BeamNG).
 */
class HuracanBeamCorsa(private val d: HuracanPack.Data) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val face = d.parts["face"]!!
    // cadre de la façade (plan du cadran, m)
    private val bx0: Float; private val by0: Float; private val bx1: Float; private val by1: Float
    init {
        val b = face.bounds(); val t = d.parts["tiles"]?.bounds() ?: b
        bx0 = min(b[0], t[0]); by0 = min(b[1], t[1]); bx1 = max(b[2], t[2]); by1 = max(b[3], t[3])
    }
    val aspect get() = (bx1 - bx0) / (by1 - by0)

    // cache à la taille d'affichage
    private var k = 0f; private var bw = 0; private var bh = 0
    private var back: Bitmap? = null; private var front: Bitmap? = null; private var comet: Bitmap? = null
    private var cometR = 0
    private val tipAngle: Float
    init {
        val tip = d.parts["tip"]
        tipAngle = if (tip != null) {
            var sx = 0f; var sy = 0f; var i = 0
            while (i < tip.xy.size) { sx += tip.xy[i]; sy += tip.xy[i + 1]; i += 2 }
            // + 1,5° : le trait rouge n'est pas exactement au centre de son quadrilatère (mesuré sur rendu)
            Math.toDegrees(atan2(sy.toDouble(), sx.toDouble())).toFloat() + 1.5f
        } else 110f
    }

    /** Origine de la façade à l'écran et échelle (px/m), mises à jour par [layout]. */
    var ox = 0f; private set
    var oy = 0f; private set

    /** Angle (°, sens trigo, Y vers le haut) du régime [rpm] sur la graduation de l'atlas. */
    fun angleOf(rpm: Float) = 149.8f - 0.01185f * rpm.coerceIn(0f, 10000f)

    /** Point du plan du cadran → écran. */
    fun sx(X: Float) = ox + (X - bx0) * k
    fun sy(Y: Float) = oy + (by1 - Y) * k
    /** Repères relevés sur le rendu déplié de référence (4000 px/m, X0 = −0,165 m, Y1 = 0,13 m). */
    fun rx(px: Float) = sx(px / 4000f - 0.165f)
    fun ry(py: Float) = sy(0.13f - py / 4000f)
    fun scale() = k

    fun layout(r: RectF) {
        val kk = min(r.width() * 0.985f / (bx1 - bx0), r.height() * 0.97f / (by1 - by0))
        val w = ceil((bx1 - bx0) * kk).toInt(); val h = ceil((by1 - by0) * kk).toInt()
        ox = r.centerX() - w / 2f; oy = r.centerY() - h / 2f
        if (w == bw && h == bh && back != null) { k = kk; return }
        k = kk; bw = w; bh = h
        back = bake(listOf("tiles"))
        front = bake(listOf("lattice", "face")).also { patchOdometer(it) }
        bakeComet()
    }

    private fun shader(b: Bitmap) = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)

    /** Dessine une pièce : positions en px locaux (origine = coin haut-gauche de la façade). */
    private fun mesh(c: Canvas, part: HuracanPack.Part, tex: Bitmap, dx: Float = 0f, dy: Float = 0f, upright: Boolean = false, alpha: Int = 255) {
        val n = part.count
        val v = FloatArray(n * 2); val t = FloatArray(n * 2)
        for (i in 0 until n) {
            v[i * 2] = if (upright) dx + part.xy[i * 2] * k else (part.xy[i * 2] - bx0) * k + dx
            v[i * 2 + 1] = if (upright) dy - part.xy[i * 2 + 1] * k else (by1 - part.xy[i * 2 + 1]) * k + dy
            t[i * 2] = part.uv[i * 2] * tex.width
            t[i * 2 + 1] = part.uv[i * 2 + 1] * tex.height
        }
        p.shader = shader(tex); p.alpha = alpha
        c.drawVertices(Canvas.VertexMode.TRIANGLES, v.size, v, 0, t, 0, null, 0, null, 0, 0, p)
        p.shader = null; p.alpha = 255
    }

    private fun bake(keys: List<String>): Bitmap {
        val b = Bitmap.createBitmap(max(1, bw), max(1, bh), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        for (key in keys) d.parts[key]?.let { mesh(c, it, d.atlas) }
        return b
    }

    /** Masque de lumière de la comète, au repos, centré sur l'axe. */
    private fun bakeComet() {
        val part = d.parts["comet"] ?: return
        var r = 0f; var i = 0
        while (i < part.xy.size) { r = max(r, kotlin.math.hypot(part.xy[i], part.xy[i + 1])); i += 2 }
        cometR = ceil(r * k + 2).toInt()
        val b = Bitmap.createBitmap(cometR * 2, cometR * 2, Bitmap.Config.ARGB_8888)
        mesh(Canvas(b), part, d.light, cometR.toFloat(), cometR.toFloat(), upright = true)
        comet = b
    }

    /**
     * L'atlas porte un odomètre figé « 000350 » : on le recouvre d'un morceau de plaque brossée vierge pris à
     * droite du libellé « km », pour y écrire le vrai kilométrage.
     */
    private fun patchOdometer(b: Bitmap) {
        val c = Canvas(b)
        fun lx(px: Float) = (px / 4000f - 0.165f - bx0) * k
        fun ly(py: Float) = (by1 - (0.13f - py / 4000f)) * k
        val src = Rect(lx(428f).toInt(), ly(353f).toInt(), lx(490f).toInt(), ly(389f).toInt())
        val dst = RectF(lx(286f), ly(353f), lx(376f), ly(389f))
        val copy = Bitmap.createBitmap(b, src.left, src.top, max(1, src.width()), max(1, src.height()))
        c.drawBitmap(copy, null, dst, p)
    }

    private val litTiles = ColorMatrixColorFilter(ColorMatrix().apply { setScale(2.7f, 2.7f, 2.7f, 1f) })
    private val litBars = ColorMatrixColorFilter(ColorMatrix().apply { setScale(2.1f, 2.1f, 2.1f, 1f) })
    private val dstIn = PorterDuffXfermode(PorterDuff.Mode.DST_IN)

    /**
     * Façade, tuiles éclairées et aiguille. [rpm] en tr/min (déjà amorti), [a] opacité globale.
     * [bars] : remplissage 0..1 des quatre jauges hachurées (temp. huile, press. huile, essence, temp. eau).
     */
    fun drawDial(c: Canvas, rpm: Float, a: Float, bars: FloatArray) {
        val back = back ?: return; val front = front ?: return
        val al = (a * 255).toInt().coerceIn(0, 255)
        p.alpha = al
        c.drawBitmap(back, ox, oy, p)
        // tuiles éclairées sous la comète
        val pvx = sx(0f); val pvy = sy(0f)
        val rot = angleOf(rpm) - tipAngle
        c.saveLayerAlpha(ox, oy, ox + bw, oy + bh, al)
        p.alpha = 255; p.colorFilter = litTiles
        c.drawBitmap(back, ox, oy, p)
        p.colorFilter = null
        comet?.let { cb ->
            c.save(); c.rotate(-rot, pvx, pvy)
            p.xfermode = dstIn
            c.drawBitmap(cb, pvx - cometR, pvy - cometR, p)
            p.xfermode = null
            c.restore()
        }
        c.restore()
        // trait rouge
        d.parts["tip"]?.let { tip ->
            c.save(); c.rotate(-rot, pvx, pvy); mesh(c, tip, d.needle, pvx, pvy, upright = true, alpha = al); c.restore()
        }
        p.alpha = al
        c.drawBitmap(front, ox, oy, p)
        // jauges hachurées : les hachures s'allument jusqu'à la valeur (barres relevées sur la façade)
        val spans = arrayOf(floatArrayOf(136f, 268f, 214f, 244f, 0f), floatArrayOf(100f, 240f, 266f, 296f, 0f),
            floatArrayOf(1050f, 1186f, 212f, 232f, 0f), floatArrayOf(1083f, 1219f, 266f, 288f, 1f))
        p.colorFilter = litBars
        for (i in 0 until 4) {
            val s = spans[i]; val f = bars.getOrElse(i) { 0f }.coerceIn(0f, 1f)
            if (f <= 0.01f) continue
            val x0 = rx(s[0]); val x1 = rx(s[1])
            c.save()
            if (s[4] == 0f) c.clipRect(x0, ry(s[2]), x0 + (x1 - x0) * f, ry(s[3]))
            else c.clipRect(x1 - (x1 - x0) * f, ry(s[2]), x1, ry(s[3]))
            c.drawBitmap(front, ox, oy, p)
            c.restore()
        }
        p.colorFilter = null; p.alpha = 255
    }

    /** Voyants de régime du mod : bleus à 4 500 / 7 500 / 8 000 tr/min, bandeau rouge à 8 500 (rpmlight.lua). */
    fun drawShiftLights(c: Canvas, rpm: Float, a: Float, flash: Boolean) {
        val al = (a * 255).toInt()
        c.save(); c.translate(ox, oy)
        if (rpm > 8500f) { if (flash) d.parts["rpm4"]?.let { mesh(c, it, d.red, alpha = al) } }
        else {
            if (rpm > 4500f) d.parts["rpm1"]?.let { mesh(c, it, d.needle, alpha = al) }
            if (rpm > 7500f) d.parts["rpm2"]?.let { mesh(c, it, d.needle, alpha = al) }
            if (rpm > 8000f) d.parts["rpm3"]?.let { mesh(c, it, d.needle, alpha = al) }
        }
        c.restore()
    }

    /** Rangée de chiffres de rapport (P, R, N, 1–7, D = « A ») ; [scale] et [alpha] pour l'animation. */
    fun drawGear(c: Canvas, gear: String, a: Float, scale: Float = 1f) {
        val part = d.parts["gear_$gear"] ?: d.parts["gear_N"] ?: return
        val b = part.bounds()
        val cx = sx((b[0] + b[2]) / 2); val cy = sy((b[1] + b[3]) / 2)
        c.save(); c.scale(scale, scale, cx, cy); c.translate(ox, oy)
        mesh(c, part, d.gears, alpha = (a * 255).toInt().coerceIn(0, 255))
        c.restore()
    }

    fun gearCenter(): FloatArray {
        val b = (d.parts["gear_N"] ?: face).bounds()
        return floatArrayOf(sx((b[0] + b[2]) / 2), sy((b[1] + b[3]) / 2), (b[3] - b[1]) * k)
    }

    /** Bandeau « CORSA » en fibre (pièce du mod placée hors écran) ramené sur la ligne des rapports. */
    fun drawBadge(c: Canvas, a: Float, scale: Float) {
        val part = d.parts["badge"] ?: return
        val b = part.bounds()
        val g = gearCenter()
        val w = (b[2] - b[0]) * k; val h = (b[3] - b[1]) * k
        val gb = (d.parts["gear_N"] ?: face).bounds()
        val s = scale * min(1f, (gb[2] - gb[0]) * k * 1.05f / w)
        c.save()
        c.translate(g[0], g[1]); c.scale(s, s); c.translate(-w / 2 - (b[0] - bx0) * k, -h / 2 - (by1 - b[3]) * k)
        mesh(c, part, d.atlas, alpha = (a * 255).toInt().coerceIn(0, 255))
        c.restore()
    }

    fun drawIcon(c: Canvas, key: String, a: Float) {
        val part = d.parts[key] ?: return
        c.save(); c.translate(ox, oy); mesh(c, part, d.icons, alpha = (a * 255).toInt().coerceIn(0, 255)); c.restore()
    }

    /** Témoin : pictogramme du mod centré dans le quadrilatère de la pièce « lamp_<nom> ». */
    fun drawLamp(c: Canvas, lamp: String, decal: String, a: Float, mirror: Boolean = false) {
        val part = d.parts["lamp_$lamp"] ?: return; val bmp = d.decals[decal] ?: return
        val b = part.bounds()
        val cx = sx((b[0] + b[2]) / 2); val cy = sy((b[1] + b[3]) / 2)
        val h = (b[3] - b[1]) * k * 1.05f; val w = h * bmp.width / bmp.height
        p.alpha = (a * 255).toInt().coerceIn(0, 255)
        c.save(); if (mirror) c.scale(-1f, 1f, cx, cy)
        c.drawBitmap(bmp, null, RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), p)
        c.restore(); p.alpha = 255
    }

}
