package fr.motorsim.ui.cluster

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Chiffres « Lamborghini » (italique anguleux à pans coupés) tirés, sur l'appareil, des grands chiffres de rapport
 * du mod BeamNG importé par l'utilisateur (`huracan_display.png` + masque `huracan_display_opo.png`). Rien de ce
 * qui suit n'est livré dans l'APK ni versionné : les formes sont recalculées à chaque chargement du pack.
 *
 *  - 1 à 7 : silhouette (contour + remplissage) du grand chiffre de chaque rangée de rapport ;
 *  - 9 : le 6 tourné de 180° (une rotation conserve l'inclinaison d'un italique) ;
 *  - 8 et 0 : assemblés à partir de la boucle du 6 après redressement de l'italique : 8 = boucle du 6 retournée
 *    verticalement au-dessus de la boucle du 6 (barre médiane commune) ; 0 = bas de la boucle retourné en haut,
 *    fûts prolongés. Ces trois chiffres sont donc une reconstruction (hyp.) : le mod ne les contient pas en grand.
 *  - P, R, N, A : lettres des mêmes rangées (sélecteur) ;
 *  - « : », « . », « - » : parallélogrammes de la graisse et de l'inclinaison mesurées.
 * Les chiffres ont une chasse fixe (comme un affichage de vitesse), le 1 est centré dans sa case.
 */
class HuracanDigits private constructor(
    private val glyphs: Map<Char, Bitmap>,
    /** Largeur redressée des lettres (P, R, N, A), en fraction de la hauteur. */
    private val letterW: Map<Char, Float>,
    /** Hauteur de référence des glyphes (px source). */
    private val ref: Float,
    /** Inclinaison mesurée (décalage x par px de hauteur). */
    val slant: Float,
    /** Chasse d'un chiffre, en fraction de la hauteur. */
    private val cell: Float,
    /** Graisse d'un fût, en fraction de la hauteur. */
    private val stem: Float,
) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val dst = RectF()

    fun width(s: String, h: Float, track: Float = 0.10f): Float {
        var w = 0f
        for (ch in s) w += adv(ch) * h + track * h
        return max(0f, w - track * h) + slant * h
    }

    private fun adv(ch: Char) = when (ch) {
        in '0'..'9' -> cell
        in letterW -> letterW[ch]!!
        ':', '.' -> stem * 1.35f
        '-' -> cell * 0.62f
        ' ' -> cell * 0.45f
        else -> cell * 0.5f
    }

    /**
     * Écrit [s] (chiffres, « : », « . », « - », espace) ; [x] selon [align], [cy] = milieu vertical des chiffres,
     * [h] = hauteur des chiffres en px, [color] avec son alpha.
     */
    fun draw(c: Canvas, s: String, x: Float, cy: Float, h: Float, color: Int, align: Paint.Align = Paint.Align.LEFT, track: Float = 0.10f) {
        if ((color ushr 24) == 0 || h <= 0.5f) return
        val w = width(s, h, track)
        var pen = when (align) { Paint.Align.LEFT -> x; Paint.Align.CENTER -> x - w / 2; else -> x - w }
        val base = cy + h / 2
        p.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        for (ch in s) {
            val a = adv(ch) * h
            val g = glyphs[ch]
            if (g != null) {
                val k = h / ref
                val gw = g.width * k; val gh = g.height * k
                // le bitmap est incliné : sa colonne 0 au pied du glyphe ; on centre la partie droite dans la case
                val body = gw - slant * gh
                val left = pen + (a - body) / 2
                dst.set(left, base - gh, left + gw, base)
                c.drawBitmap(g, null, dst, p)
            } else if (ch == ':' || ch == '.' || ch == '-') {
                p.colorFilter = null; p.color = color; p.style = Paint.Style.FILL
                val d = stem * h * 0.95f
                fun box(x0: Float, yb: Float, w: Float, hh: Float) {
                    path.reset()
                    path.moveTo(x0, yb); path.lineTo(x0 + w, yb)
                    path.lineTo(x0 + w + slant * hh, yb - hh); path.lineTo(x0 + slant * hh, yb - hh); path.close()
                    c.drawPath(path, p)
                }
                val x0 = pen + (a - d) / 2
                when (ch) {
                    '.' -> box(x0, base, d, d)
                    ':' -> { box(x0 + slant * h * 0.16f, base - h * 0.16f, d, d); box(x0 + slant * h * 0.62f, base - h * 0.62f, d, d) }
                    else -> box(pen + a * 0.08f + slant * h * 0.38f, base - h * 0.38f, a * 0.84f, h * 0.22f)
                }
                p.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
            }
            pen += a + track * h
        }
        p.colorFilter = null
    }

    companion object {
        /** Construit les chiffres à partir des rangées de rapport ; null si les pièces manquent. */
        fun from(d: HuracanPack.Data): HuracanDigits? = try { build(d).also { if (it == null) why = why ?: "pièces ou mesures hors limites" } }
            catch (e: Exception) { why = e.toString(); null }
        /** Raison du dernier échec (diagnostic). */
        @Volatile var why: String? = null; private set

        private class M(val w: Int, val h: Int, val a: FloatArray = FloatArray(w * h)) {
            operator fun get(x: Int, y: Int) = if (x in 0 until w && y in 0 until h) a[y * w + x] else 0f
            operator fun set(x: Int, y: Int, v: Float) { a[y * w + x] = v }
            fun sample(x: Float, y: Int): Float {
                val x0 = kotlin.math.floor(x).toInt(); val f = x - x0
                return this[x0, y] * (1 - f) + this[x0 + 1, y] * f
            }
            fun rows(y0: Int, y1: Int, flip: Boolean = false): M {
                val o = M(w, y1 - y0)
                for (y in 0 until o.h) for (x in 0 until w) o[x, y] = this[x, if (flip) y1 - 1 - y else y0 + y]
                return o
            }
            fun rot180(): M { val o = M(w, h); for (y in 0 until h) for (x in 0 until w) o[x, y] = this[w - 1 - x, h - 1 - y]; return o }
            fun trim(): M {
                var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
                for (y in 0 until h) for (x in 0 until w) if (this[x, y] > 0.02f) { x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }
                if (x1 < 0) return this
                val o = M(x1 - x0 + 1, y1 - y0 + 1)
                for (y in 0 until o.h) for (x in 0 until o.w) o[x, y] = this[x0 + x, y0 + y]
                return o
            }
            /** Décale chaque ligne de s·(h−1−y) px (s < 0 : redresse un italique penché à droite). */
            fun shear(s: Float): M {
                val pad = (kotlin.math.abs(s) * h).toInt() + 2
                val o = M(w + pad, h)
                for (y in 0 until h) {
                    val d = s * (h - 1 - y)
                    val off = if (s < 0) -(s * (h - 1)) else 0f
                    for (x in 0 until o.w) o[x, y] = sample(x - d - off, y)
                }
                return o.trim()
            }
            fun scaleH(nh: Int): M {
                val o = M(w, nh)
                for (y in 0 until nh) {
                    val sy = (y + 0.5f) * h / nh - 0.5f
                    val y0 = kotlin.math.floor(sy).toInt().coerceIn(0, h - 1); val y1 = (y0 + 1).coerceAtMost(h - 1); val f = (sy - y0).coerceIn(0f, 1f)
                    for (x in 0 until w) o[x, y] = this[x, y0] * (1 - f) + this[x, y1] * f
                }
                return o
            }
            fun filledAt(y: Int, fx0: Float, fx1: Float): Boolean {
                for (x in (w * fx0).toInt() until (w * fx1).toInt()) if (this[x, y] > 0.5f) return true
                return false
            }
            fun toBitmap(): Bitmap {
                val px = IntArray(w * h) { ((a[it].coerceIn(0f, 1f) * 255).roundToInt() shl 24) or 0xFFFFFF }
                return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            }
        }

        private fun build(d: HuracanPack.Data): HuracanDigits? {
            val tex = d.gears
            val tw = tex.width; val th = tex.height
            val all = IntArray(tw * th); tex.getPixels(all, 0, tw, 0, 0, tw, th)
            val src = HashMap<Char, M>()
            for (ch in listOf('1', '2', '3', '4', '5', '6', '7', 'P', 'R', 'N', 'A')) {
                val key = if (ch == 'A') "gear_D" else "gear_$ch"
                val part = d.parts[key] ?: run { why = "$key absent"; return null }
                var v0 = 1f; var v1 = 0f
                var i = 1
                while (i < part.uv.size) { v0 = min(v0, part.uv[i]); v1 = max(v1, part.uv[i]); i += 2 }
                val y0 = (v0 * th).toInt().coerceIn(0, th - 1); val y1 = (v1 * th).toInt().coerceIn(y0 + 1, th)
                // colonnes centrales : le grand chiffre (les petits « PRN… » de la rangée sont sur les côtés)
                val x0 = tw * 60 / 256; val x1 = tw * 200 / 256
                val m = M(x1 - x0, y1 - y0)
                for (y in 0 until m.h) for (x in 0 until m.w) m[x, y] = (all[(y0 + y) * tw + x0 + x] ushr 24) / 255f
                src[ch] = largest(m).trim()
            }
            val one = src['1'] ?: return null
            val slant = measureSlant(one)
            if (slant !in 0.05f..0.8f) { why = "inclinaison $slant"; return null }
            val up = src.mapValues { it.value.shear(-slant) }
            val s6 = up['6'] ?: return null
            val h = s6.h; val w = s6.w
            // barre médiane du 6 (haut de la boucle) puis bas de la boucle
            val cbTop = (h / 4 until h).firstOrNull { s6.filledAt(it, 0.6f, 1f) } ?: run { why = "barre du 6"; return null }
            val cbBot = (cbTop until h).firstOrNull { !s6.filledAt(it, 0.45f, 0.55f) } ?: run { why = "boucle du 6"; return null }
            val bbTop = (cbBot until h).firstOrNull { s6.filledAt(it, 0.45f, 0.55f) } ?: run { why = "pied du 6"; return null }
            val g = HashMap<Char, M>(up)
            g['9'] = s6.rot180()
            g['8'] = stack(s6.rows(cbTop, h, flip = true), s6.rows(cbBot, h)).scaleH(h)
            val mid = (cbBot + bbTop) / 2
            val bot = s6.rows(mid, h)
            val zero = M(w, h)
            val top = s6.rows(mid, h, flip = true)
            for (y in 0 until h) for (x in 0 until w) zero[x, y] = when {
                y < top.h -> top[x, y]
                y >= h - bot.h -> bot[x, y - (h - bot.h)]
                else -> bot[x, 0]
            }
            g['0'] = zero
            var cell = 0f
            for (ch in '0'..'9') if (ch != '1') cell = max(cell, g[ch]!!.w.toFloat())
            val stem = (0 until s6.h).asSequence().map { y -> (0 until s6.w).count { s6[it, y] > 0.5f } }.toList()
                .let { it.subList(it.size / 4, it.size / 3).minOrNull() ?: (w / 3) }.toFloat()
            val bmps = g.mapValues { it.value.shear(slant).toBitmap() }
            val letters = g.filterKeys { it !in '0'..'9' }.mapValues { it.value.w / h.toFloat() + 0.02f }
            return HuracanDigits(bmps, letters, h.toFloat(), slant, cell / h + 0.02f, stem / h)
        }

        private fun stack(a: M, b: M): M {
            val o = M(max(a.w, b.w), a.h + b.h)
            for (y in 0 until a.h) for (x in 0 until a.w) o[x, y] = a[x, y]
            for (y in 0 until b.h) for (x in 0 until b.w) o[x, a.h + y] = b[x, y]
            return o
        }

        /** Plus grande composante 4-connexe (alpha > 0,5), dilatée d'1 px pour garder l'antialiasing. */
        private fun largest(m: M): M {
            val lab = IntArray(m.w * m.h); var n = 0; var best = 0; var bestN = 0
            val q = IntArray(m.w * m.h)
            for (s in 0 until m.w * m.h) {
                if (m.a[s] <= 0.5f || lab[s] != 0) continue
                n++; var qh = 0; var qt = 0; q[qt++] = s; lab[s] = n
                while (qh < qt) {
                    val c = q[qh++]; val cx = c % m.w; val cy = c / m.w
                    fun push(x: Int, y: Int) { if (x in 0 until m.w && y in 0 until m.h) { val k = y * m.w + x; if (m.a[k] > 0.5f && lab[k] == 0) { lab[k] = n; q[qt++] = k } } }
                    push(cx + 1, cy); push(cx - 1, cy); push(cx, cy + 1); push(cx, cy - 1)
                }
                if (qt > best) { best = qt; bestN = n }
            }
            val o = M(m.w, m.h)
            for (y in 0 until m.h) for (x in 0 until m.w) {
                var keep = false
                for (dy in -1..1) for (dx in -1..1) { val xx = x + dx; val yy = y + dy
                    if (xx in 0 until m.w && yy in 0 until m.h && lab[yy * m.w + xx] == bestN) keep = true }
                if (keep) o[x, y] = m[x, y]
            }
            return o
        }

        /** Pente du bord gauche du « 1 » (moindres carrés) : décalage x par ligne, positif = penché à droite. */
        private fun measureSlant(m: M): Float {
            var sy = 0.0; var sx = 0.0; var syy = 0.0; var sxy = 0.0; var n = 0
            for (y in 3 until m.h - 3) {
                val x = (0 until m.w).firstOrNull { m[it, y] > 0.5f } ?: continue
                sy += y; sx += x; syy += y.toDouble() * y; sxy += y.toDouble() * x; n++
            }
            if (n < 5) return 0f
            val b = (n * sxy - sy * sx) / (n * syy - sy * sy)
            return (-b).toFloat()
        }
    }
}
