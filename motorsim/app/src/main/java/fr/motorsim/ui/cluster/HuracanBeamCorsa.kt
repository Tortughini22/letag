package fr.motorsim.ui.cluster

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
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
 * Toutes les pièces sont précalculées en images à la taille d'affichage : au dessin, il n'y a plus que des
 * drawBitmap, que les découpes (transition alvéolaire entre vues) respectent partout.
 *
 * Écarts assumés par rapport au mod : dans BeamNG la comète est opaque (alpha test) et recouvre les tuiles ;
 * ici elle module leur éclairage, ce qui garde le relief et les tuiles rouges rouges, comme sur la photo de
 * l'écran réel (img004). La loi angle/régime est mesurée sur les chiffres de l'atlas (0 à 149,8°, 10 à 31,3°)
 * et non reprise du JBeam (rotation −0,011°/tr/min autour d'un axe redressé par le moteur de BeamNG).
 * Réglages d'image propres à MotorSim (hyp., d'après les photos de l'écran réel) : tuiles métalliques
 * éclaircies, liseré du rapport viré du rouge à l'orange et doté d'un halo, jauges latérales éclaircies.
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

    /** Chiffres « Lamborghini » tirés des grands chiffres de rapport du mod (null si impossible). */
    val digits: HuracanDigits? by lazy { HuracanDigits.from(d) }

    // cache à la taille d'affichage
    private var k = 0f; private var bw = 0; private var bh = 0
    private var back: Bitmap? = null; private var front: Bitmap? = null; private var comet: Bitmap? = null
    private var cometR = 0
    private class Sprite(val bmp: Bitmap, val left: Float, val top: Float)
    private val sprites = HashMap<String, Sprite>()
    private val glows = HashMap<String, Sprite>()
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

    /** Origine de la façade à l'écran et échelle (px/m), mises à jour par [place]. */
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

    /**
     * Place la façade : [q] px écran par px de référence, ([x0], [y0]) = position écran du point de référence (0, 0).
     * Les images ne sont recalculées que si l'échelle change.
     */
    fun place(q: Float, x0: Float, y0: Float) {
        val kk = q * 4000f
        ox = x0 + (bx0 + 0.165f) * kk; oy = y0 + (0.13f - by1) * kk
        if (back != null && abs(kk - k) < 0.01f) return
        k = kk
        bw = ceil((bx1 - bx0) * k).toInt(); bh = ceil((by1 - by0) * k).toInt()
        back = filtered(bake(listOf("tiles")), tilesBase)
        front = bake(listOf("lattice", "face")).also { patchOdometer(it); brightenSideGauges(it) }
        bakeComet()
        sprites.clear(); glows.clear()
        d.parts["tip"]?.let { sprites["tip"] = sprite(it, d.needle) }
        for (i in 1..3) d.parts["rpm$i"]?.let { sprites["rpm$i"] = sprite(it, d.needle) }
        d.parts["rpm4"]?.let { sprites["rpm4"] = sprite(it, d.red) }
        for (key in listOf("fuel", "headlight")) d.parts[key]?.let { sprites[key] = sprite(it, d.icons) }
        for ((key, part) in d.parts) if (key.startsWith("gear_")) {
            val s = sprite(part, gearsX2, orange, pad = (bh * 0.03f).toInt() + 2)
            sprites[key] = s; glows[key] = glow(s)
        }
        bakes++
        bakeInfo = "façade ${bw}×${bh} px (cuisson n° $bakes) : tuiles ${opaque(back)} %, trame+face ${opaque(front)} %, comète ${opaque(comet)} % de pixels visibles · ${sprites.size} sprites"
    }

    /** Auto-contrôle (mode diagnostic) : part des pixels non transparents d'une image cuite, sur un pixel sur 16. */
    private fun opaque(b: Bitmap?): String {
        b ?: return "—"
        var n = 0; var tot = 0; var y = 0
        while (y < b.height) { var x = 0; while (x < b.width) { tot++; if (b.getPixel(x, y) ushr 24 > 8) n++; x += 4 }; y += 4 }
        return "%.1f".format(java.util.Locale.ROOT, n * 100f / maxOf(1, tot))
    }
    var bakeInfo = "pas encore cuite"; private set
    private var bakes = 0

    /** Texture des rapports agrandie ×2 avec filtrage : liseré net une fois le chiffre affiché en grand. */
    private val gearsX2: Bitmap by lazy { Bitmap.createScaledBitmap(d.gears, d.gears.width * 2, d.gears.height * 2, true) }

    private fun shader(b: Bitmap) = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)

    /** Dessine une pièce : positions en px locaux (origine = coin haut-gauche de la façade). */
    private fun mesh(c: Canvas, part: HuracanPack.Part, tex: Bitmap, dx: Float = 0f, dy: Float = 0f, upright: Boolean = false) {
        val n = part.count
        val v = FloatArray(n * 2); val t = FloatArray(n * 2)
        for (i in 0 until n) {
            v[i * 2] = if (upright) dx + part.xy[i * 2] * k else (part.xy[i * 2] - bx0) * k + dx
            v[i * 2 + 1] = if (upright) dy - part.xy[i * 2 + 1] * k else (by1 - part.xy[i * 2 + 1]) * k + dy
            t[i * 2] = part.uv[i * 2] * tex.width
            t[i * 2 + 1] = part.uv[i * 2 + 1] * tex.height
        }
        p.shader = shader(tex)
        c.drawVertices(Canvas.VertexMode.TRIANGLES, v.size, v, 0, t, 0, null, 0, null, 0, 0, p)
        p.shader = null
    }

    private fun bake(keys: List<String>): Bitmap {
        val b = Bitmap.createBitmap(max(1, bw), max(1, bh), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        for (key in keys) d.parts[key]?.let { mesh(c, it, d.atlas) }
        return b
    }

    /** Copie filtrée d'une image (les filtres de couleur sont appliqués sur image, jamais sur drawVertices). */
    private fun filtered(src: Bitmap, f: ColorFilter): Bitmap {
        val o = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(o).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = f })
        src.recycle()
        return o
    }

    /** Pièce précalculée dans sa propre image (coordonnées locales de la façade). */
    private fun sprite(part: HuracanPack.Part, tex: Bitmap, filter: ColorFilter? = null, pad: Int = 2): Sprite {
        val b = part.bounds()
        val l = floor((b[0] - bx0) * k) - pad; val t = floor((by1 - b[3]) * k) - pad
        val w = ceil((b[2] - b[0]) * k).toInt() + 2 * pad + 2; val h = ceil((b[3] - b[1]) * k).toInt() + 2 * pad + 2
        val bmp = Bitmap.createBitmap(max(1, w), max(1, h), Bitmap.Config.ARGB_8888)
        mesh(Canvas(bmp), part, tex, -l, -t)
        return Sprite(if (filter != null) filtered(bmp, filter) else bmp, l, t)
    }

    /**
     * Halo du liseré : alpha = saturation orange du chiffre, flouté par réduction puis agrandissement filtrés.
     */
    private fun glow(s: Sprite): Sprite {
        val w = s.bmp.width; val h = s.bmp.height
        val px = IntArray(w * h); s.bmp.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]; val a = c ushr 24; val r = (c shr 16) and 255; val bl = c and 255
            val sat = ((r - bl).coerceAtLeast(0) * a / 255).coerceIn(0, 255)
            px[i] = (sat shl 24) or 0xFF8A1E
        }
        val sharp = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        val f = 5
        val small = Bitmap.createScaledBitmap(sharp, max(1, w / f), max(1, h / f), true)
        val tiny = Bitmap.createScaledBitmap(small, max(1, w / (f * 2)), max(1, h / (f * 2)), true)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); val q = Paint(Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(tiny, null, Rect(0, 0, w, h), q)
        c.drawBitmap(small, null, Rect(0, 0, w, h), q)
        return Sprite(out, s.left, s.top)
    }

    private fun draw(c: Canvas, s: Sprite?, al: Int) {
        s ?: return
        p.alpha = al; c.drawBitmap(s.bmp, ox + s.left, oy + s.top, p); p.alpha = 255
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
        val src = Rect(lx(428f).toInt(), ly(353f).toInt(), lx(490f).toInt(), ly(389f).toInt())
        val dst = RectF(lx(286f), ly(353f), lx(376f), ly(389f))
        val copy = Bitmap.createBitmap(b, src.left, src.top, max(1, src.width()), max(1, src.height()))
        c.drawBitmap(copy, null, dst, p)
    }

    private fun lx(px: Float) = (px / 4000f - 0.165f - bx0) * k
    private fun ly(py: Float) = (by1 - (0.13f - py / 4000f)) * k

    /**
     * Lisibilité des jauges latérales : libellés, graduations et hachures éteintes de la façade éclaircis
     * (zones relevées sur le rendu déplié, hors fenêtre des tuiles).
     */
    private fun brightenSideGauges(b: Bitmap) {
        // courbe par pixel : seuls les tracés clairs (chiffres, libellés, hachures) sont relevés, le fond reste noir
        for (z in arrayOf(floatArrayOf(84f, 176f, 330f, 344f), floatArrayOf(1088f, 176f, 1240f, 344f))) {
            val x0 = lx(z[0]).toInt().coerceIn(0, b.width - 1); val x1 = lx(z[2]).toInt().coerceIn(x0 + 1, b.width)
            val y0 = ly(z[1]).toInt().coerceIn(0, b.height - 1); val y1 = ly(z[3]).toInt().coerceIn(y0 + 1, b.height)
            val w = x1 - x0; val h = y1 - y0
            val px = IntArray(w * h); b.getPixels(px, 0, w, x0, y0, w, h)
            for (i in px.indices) {
                val c = px[i]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val bl = c and 255
                val l = max(r, max(g, bl))
                val t = ((l - 55f) / 90f).coerceIn(0f, 1f)
                val f = 1f + 0.75f * t * t * (3 - 2 * t)
                px[i] = (c and 0xFF000000.toInt()) or ((r * f).toInt().coerceAtMost(255) shl 16) or
                    ((g * f).toInt().coerceAtMost(255) shl 8) or (bl * f).toInt().coerceAtMost(255)
            }
            b.setPixels(px, 0, w, x0, y0, w, h)
        }
    }

    /** Tuiles éteintes : métal brossé éclairci (l'atlas brut est sombre une fois sur fond noir). */
    private val tilesBase = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
        1.42f, 0f, 0f, 0f, 6f, 0f, 1.42f, 0f, 0f, 6f, 0f, 0f, 1.42f, 0f, 8f, 0f, 0f, 0f, 1f, 0f)))
    private val litTiles = ColorMatrixColorFilter(ColorMatrix().apply { setScale(2.05f, 2.05f, 2.1f, 1f) })
    private val litBars = ColorMatrixColorFilter(ColorMatrix().apply { setScale(2.1f, 2.1f, 2.1f, 1f) })
    /** Liseré rouge des chiffres de rapport → orange (le gris et le noir sont inchangés). */
    private val orange = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
        1.05f, 0f, 0f, 0f, 0f, 0.50f, 0.50f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
    private val dstIn = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)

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
        c.save(); c.rotate(-rot, pvx, pvy); draw(c, sprites["tip"], al); c.restore()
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
        val al = (a * 255).toInt().coerceIn(0, 255)
        if (rpm > 8500f) { if (flash) draw(c, sprites["rpm4"], al) }
        else {
            if (rpm > 4500f) draw(c, sprites["rpm1"], al)
            if (rpm > 7500f) draw(c, sprites["rpm2"], al)
            if (rpm > 8000f) draw(c, sprites["rpm3"], al)
        }
    }

    /**
     * Rangée de chiffres de rapport (P, R, N, 1–7, D = « A ») ; [scale] et [a] pour l'animation, [glow] = intensité
     * du halo orange du liseré.
     */
    fun drawGear(c: Canvas, gear: String, a: Float, scale: Float = 1f, glow: Float = 1f) {
        val key = if (sprites.containsKey("gear_$gear")) "gear_$gear" else "gear_N"
        val s = sprites[key] ?: return
        val cx = ox + s.left + s.bmp.width / 2f; val cy = oy + s.top + s.bmp.height / 2f
        c.save(); c.scale(scale, scale, cx, cy)
        val al = (a * 255).toInt().coerceIn(0, 255)
        glows[key]?.let { g ->
            p.xfermode = add
            draw(c, g, (al * 0.85f * glow).toInt())
            p.xfermode = null
        }
        draw(c, s, al)
        glows[key]?.let { g ->
            p.xfermode = add
            draw(c, g, (al * 0.30f * glow).toInt())
            p.xfermode = null
        }
        c.restore()
    }

    fun drawIcon(c: Canvas, key: String, a: Float) = draw(c, sprites[key], (a * 255).toInt().coerceIn(0, 255))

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
