package fr.motorsim.ui.material

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Textures de matériaux générées procéduralement (aucune image tierce) puis mises en cache sous forme
 * de bitmaps répétables. Toutes les tuiles sont raccordables (bords continus), pour un BitmapShader REPEAT.
 *
 * Ce sont des approximations visuelles : elles reproduisent la structure (tressage 2×2 du carbone,
 * paillettes du carbone forgé, stries de l'aluminium brossé, grain du cuir, fibres de l'Alcantara)
 * mais ne sont pas des scans des matériaux réels.
 */
object Materials {
    enum class Kind { FORGED_CARBON, WOVEN_CARBON, ALCANTARA, BRUSHED_ALU, LEATHER, RUBBER, PLASTIC_GRAIN, PIANO_BLACK, CARPET, PAINT, NAPPA }

    private val cache = HashMap<String, Bitmap>()

    /** Bitmap de la tuile (taille en pixels, puissance de 2 conseillée). */
    @Synchronized
    fun tile(kind: Kind, size: Int = 256, tint: Int = 0): Bitmap {
        val key = "$kind/$size/$tint"
        return cache.getOrPut(key) { generate(kind, size, tint) }
    }

    /** Shader répété, mis à l'échelle (scale = taille d'un pixel de texture à l'écran) et tourné. */
    fun shader(kind: Kind, scale: Float = 1f, rotDeg: Float = 0f, tint: Int = 0, size: Int = 256, dx: Float = 0f, dy: Float = 0f): BitmapShader {
        val s = BitmapShader(tile(kind, size, tint), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val m = Matrix(); m.setScale(scale, scale); m.postRotate(rotDeg); m.postTranslate(dx, dy)
        s.setLocalMatrix(m)
        return s
    }

    // ------------------------------------------------------------------ bruit
    private class Rng(seed: Long) {
        private var s = seed xor 0x5DEECE66DL
        fun next(): Float { s = (s * 6364136223846793005L + 1442695040888963407L); return ((s ushr 40) and 0xFFFFFF).toFloat() / 16777216f }
    }

    /** Bruit de valeur raccordable : grille g×g, interpolation lissée. */
    private class TileNoise(val g: Int, seed: Long) {
        private val v = FloatArray(g * g).also { val r = Rng(seed); for (i in it.indices) it[i] = r.next() }
        fun at(u: Float, w: Float): Float { // u, w dans [0,1)
            val x = u * g; val y = w * g
            val x0 = floor(x).toInt(); val y0 = floor(y).toInt()
            val fx = x - x0; val fy = y - y0
            val sx = fx * fx * (3 - 2 * fx); val sy = fy * fy * (3 - 2 * fy)
            fun c(i: Int, j: Int) = v[((j % g + g) % g) * g + ((i % g + g) % g)]
            val a = c(x0, y0) + (c(x0 + 1, y0) - c(x0, y0)) * sx
            val b = c(x0, y0 + 1) + (c(x0 + 1, y0 + 1) - c(x0, y0 + 1)) * sx
            return a + (b - a) * sy
        }
    }

    private fun fbm(noises: List<TileNoise>, u: Float, w: Float): Float {
        var a = 0f; var amp = 0.5f; var tot = 0f
        for (n in noises) { a += n.at(u, w) * amp; tot += amp; amp *= 0.5f }
        return a / tot
    }

    private fun rgb(r: Float, g: Float, b: Float): Int =
        Color.rgb((r * 255).toInt().coerceIn(0, 255), (g * 255).toInt().coerceIn(0, 255), (b * 255).toInt().coerceIn(0, 255))

    private fun tinted(tint: Int, fallback: Int, l: Float): Int {
        val base = if (tint == 0) fallback else tint
        return rgb(Color.red(base) / 255f * l, Color.green(base) / 255f * l, Color.blue(base) / 255f * l)
    }

    // ------------------------------------------------------------------ génération
    private fun generate(kind: Kind, n: Int, tint: Int): Bitmap {
        val px = IntArray(n * n)
        when (kind) {
            Kind.FORGED_CARBON -> forged(px, n)
            Kind.WOVEN_CARBON -> woven(px, n)
            Kind.ALCANTARA -> alcantara(px, n, tint)
            Kind.BRUSHED_ALU -> brushed(px, n, tint)
            Kind.LEATHER -> leather(px, n, tint)
            Kind.RUBBER -> rubber(px, n)
            Kind.PLASTIC_GRAIN -> plastic(px, n, tint)
            Kind.PIANO_BLACK -> piano(px, n)
            Kind.CARPET -> carpet(px, n, tint)
            Kind.PAINT -> paint(px, n, tint)
            Kind.NAPPA -> nappa(px, n, tint)
        }
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        bmp.setPixels(px, 0, n, 0, 0, n, n)
        return bmp
    }

    /**
     * Carbone forgé : paillettes de fibres coupées, de forme irrégulière, orientées au hasard, plus ou moins
     * profondes sous le vernis. Cellules de Voronoï déformées par du bruit, fibres = stries orientées.
     */
    private fun forged(px: IntArray, n: Int) {
        val r = Rng(17)
        val k = 150
        val sx = FloatArray(k) { r.next() }; val sy = FloatArray(k) { r.next() }
        val ang = FloatArray(k) { r.next() * PI.toFloat() }
        val lum = FloatArray(k) { r.next() }
        val stretch = FloatArray(k) { 0.25f + r.next() * 0.6f }
        val warp = listOf(TileNoise(4, 3), TileNoise(9, 4), TileNoise(19, 5))
        val fine = TileNoise(97, 6); val streak = TileNoise(40, 7)
        for (y in 0 until n) for (x in 0 until n) {
            val u = x / n.toFloat(); val w = y / n.toFloat()
            val du = (fbm(warp, u, w) - 0.5f) * 0.30f; val dw = (fbm(warp, (w + 0.37f) % 1f, (u + 0.11f) % 1f) - 0.5f) * 0.30f
            var best = 9f; var second = 9f; var bi = 0
            for (i in 0 until k) {
                var ddx = (u + du - sx[i]) % 1f; if (ddx < -0.5f) ddx += 1f; if (ddx > 0.5f) ddx -= 1f
                var ddy = (w + dw - sy[i]) % 1f; if (ddy < -0.5f) ddy += 1f; if (ddy > 0.5f) ddy -= 1f
                val ca = cos(ang[i]); val sa = sin(ang[i])
                val along = ddx * ca + ddy * sa; val across = -ddx * sa + ddy * ca
                val d = along * along * stretch[i] + across * across * 1.8f
                if (d < best) { second = best; best = d; bi = i } else if (d < second) second = d
            }
            val edge = ((sqrt(second) - sqrt(best)) * 60f).coerceIn(0f, 1f)
            val ca = cos(ang[bi]); val sa = sin(ang[bi])
            val t = (x * -sa + y * ca)
            val fib = 0.5f + 0.5f * sin(t * 2.3f + fine.at(u, w) * 7f)
            // paillettes : la plupart sombres, certaines gris argenté (fibres orientées vers la lumière)
            val L = lum[bi]
            val silver = if (L > 0.80f) (L - 0.80f) / 0.20f else 0f
            var l = 0.035f + 0.05f * L + 0.26f * silver * (0.55f + 0.45f * fib) + 0.04f * fib * L
            l *= 0.85f + 0.3f * (streak.at(u, w) - 0.5f)
            l *= 0.35f + 0.65f * edge          // joints sombres (résine) entre paillettes
            px[y * n + x] = rgb(l * 0.95f, l * 0.97f, l * 1.04f)
        }
    }

    /**
     * Carbone tissé sergé 2×2 : chaque mèche flotte sur deux mèches, décalage d'un cran par rangée
     * (diagonale caractéristique) ; chaîne et trame n'accrochent pas la lumière de la même façon.
     */
    private fun woven(px: IntArray, n: Int) {
        val cells = 8
        val cs = n / cells.toFloat()
        val fine = TileNoise(128, 9)
        for (y in 0 until n) for (x in 0 until n) {
            val ci = (x / cs).toInt(); val cj = (y / cs).toInt()
            val fx = (x % cs) / cs; val fy = (y % cs) / cs
            val ph = (ci + cj) % 4
            val warpOver = ph < 2
            val across = if (warpOver) fx else fy
            val along = if (warpOver) (ph + fy) / 2f else (ph - 2 + fx) / 2f
            val bulge = sqrt(sin(across * PI.toFloat()).coerceAtLeast(0f))
            val shade = if (warpOver) 0.24f else 0.085f
            val fib = 0.82f + 0.18f * sin((if (warpOver) x else y) * 2.9f + fine.at(x / n.toFloat(), y / n.toFloat()) * 3f)
            val dip = 0.45f + 0.55f * sqrt(sin(along * PI.toFloat()).coerceAtLeast(0f))
            var l = 0.025f + shade * bulge * fib * dip
            l *= 0.6f + 0.4f * smooth(0f, 0.1f, across) * smooth(0f, 0.1f, 1f - across)
            px[y * n + x] = rgb(l * 0.95f, l * 0.97f, l * 1.05f)
        }
    }

    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    /** Alcantara : microfibres mates, sans reflet, légère orientation du poil et nuances douces. */
    private fun alcantara(px: IntArray, n: Int, tint: Int) {
        val low = listOf(TileNoise(4, 21), TileNoise(9, 22))
        val fib = TileNoise(128, 23); val fib2 = TileNoise(64, 24)
        val r = Rng(25)
        for (y in 0 until n) for (x in 0 until n) {
            val u = x / n.toFloat(); val w = y / n.toFloat()
            val nap = fbm(low, u, w)
            val f = fib.at(u, (w * 1f + u * 0.25f) % 1f) * 0.6f + fib2.at(u, w) * 0.4f
            val l = 0.80f + 0.16f * (nap - 0.5f) * 2f + 0.20f * (f - 0.5f) + 0.10f * (r.next() - 0.5f)
            px[y * n + x] = tinted(tint, 0xFF26262A.toInt(), l)
        }
    }

    /** Aluminium brossé : stries longues horizontales, variation fine ligne à ligne. */
    private fun brushed(px: IntArray, n: Int, tint: Int) {
        val r = Rng(31)
        val row = FloatArray(n) { r.next() }
        val row2 = FloatArray(n) { r.next() }
        val along = TileNoise(6, 32); val along2 = TileNoise(24, 33)
        for (y in 0 until n) for (x in 0 until n) {
            val u = x / n.toFloat(); val w = y / n.toFloat()
            val s = (row[y] - 0.5f) * 0.10f + (row2[(y + (along.at(u, w) * 6).toInt()) % n] - 0.5f) * 0.06f
            val l = 0.80f + s + (along2.at(u, (w * 8f) % 1f) - 0.5f) * 0.07f + (r.next() - 0.5f) * 0.03f
            px[y * n + x] = tinted(tint, 0xFFC4C7CC.toInt(), l)
        }
    }

    /** Cuir pleine fleur : grain cellulaire (pores, petites rides) et légère marbrure. */
    private fun leather(px: IntArray, n: Int, tint: Int) {
        val r = Rng(41)
        val k = 260
        val sx = FloatArray(k) { r.next() }; val sy = FloatArray(k) { r.next() }
        val low = listOf(TileNoise(5, 42), TileNoise(13, 43))
        val grid = 16
        // cases de la grille en tableaux d'entiers (pas d'Integer en boîte dans la boucle par pixel)
        val lists = Array(grid * grid) { ArrayList<Int>() }
        for (i in 0 until k) lists[(sy[i] * grid).toInt().coerceIn(0, grid - 1) * grid + (sx[i] * grid).toInt().coerceIn(0, grid - 1)].add(i)
        val buckets = Array(grid * grid) { lists[it].toIntArray() }
        for (y in 0 until n) for (x in 0 until n) {
            val u = x / n.toFloat(); val w = y / n.toFloat()
            var f1 = 9f; var f2 = 9f
            val gi = (u * grid).toInt(); val gj = (w * grid).toInt()
            for (dj in -2..2) for (di in -2..2) {
                val b = buckets[((gj + dj + grid) % grid) * grid + (gi + di + grid) % grid]
                for (i in b) {
                    var ddx = abs(u - sx[i]); if (ddx > 0.5f) ddx = 1f - ddx
                    var ddy = abs(w - sy[i]); if (ddy > 0.5f) ddy = 1f - ddy
                    val d = ddx * ddx + ddy * ddy
                    if (d < f1) { f2 = f1; f1 = d } else if (d < f2) f2 = d
                }
            }
            val crease = ((sqrt(f2) - sqrt(f1)) * 70f).coerceIn(0f, 1f)
            val dome = 1f - (sqrt(f1) * 22f).coerceIn(0f, 1f)
            val l = 0.70f + 0.18f * crease + 0.10f * dome + 0.10f * (fbm(low, u, w) - 0.5f) + (r.next() - 0.5f) * 0.04f
            px[y * n + x] = tinted(tint, 0xFF1E1D1C.toInt(), l)
        }
    }

    /** Caoutchouc : noir mat, micro-texture. */
    private fun rubber(px: IntArray, n: Int) {
        val fine = TileNoise(64, 51); val r = Rng(52)
        for (y in 0 until n) for (x in 0 until n) {
            val l = 0.075f + 0.02f * fine.at(x / n.toFloat(), y / n.toFloat()) + (r.next() - 0.5f) * 0.012f
            px[y * n + x] = rgb(l, l, l * 1.02f)
        }
    }

    /** Plastique grainé (planche de bord années 1990-2000). */
    private fun plastic(px: IntArray, n: Int, tint: Int) {
        val g1 = TileNoise(48, 61); val g2 = TileNoise(96, 62); val r = Rng(63)
        for (y in 0 until n) for (x in 0 until n) {
            val u = x / n.toFloat(); val w = y / n.toFloat()
            val v = g1.at(u, w) * 0.6f + g2.at(u, w) * 0.4f
            val pit = if (v < 0.32f) 0.85f else 1f
            val l = (0.86f + 0.14f * v + (r.next() - 0.5f) * 0.03f) * pit
            px[y * n + x] = tinted(tint, 0xFF2A2B2E.toInt(), l)
        }
    }

    /** Laque noire : quasi uniforme, très légère peau d'orange. */
    private fun piano(px: IntArray, n: Int) {
        val o = TileNoise(32, 71)
        for (y in 0 until n) for (x in 0 until n) {
            val l = 0.03f + 0.008f * o.at(x / n.toFloat(), y / n.toFloat())
            px[y * n + x] = rgb(l, l, l * 1.05f)
        }
    }

    /**
     * Moquette bouclée (velours aiguilleté) : boucles serrées en quinconce, chaque boucle éclairée sur son
     * sommet, fibres de teinte légèrement variable, zones tassées par les pieds (bruit basse fréquence).
     */
    private fun carpet(px: IntArray, n: Int, tint: Int) {
        val r = Rng(81); val low = listOf(TileNoise(3, 82), TileNoise(7, 83)); val fib = TileNoise(128, 84)
        val pitch = 4
        for (y in 0 until n) for (x in 0 until n) {
            val row = y / pitch; val ox = if (row % 2 == 0) 0 else pitch / 2
            val fx = ((x + ox) % pitch) / pitch.toFloat() - 0.5f; val fy = (y % pitch) / pitch.toFloat() - 0.5f
            val loop = 1f - ((fx * fx + fy * fy) * 3.2f).coerceIn(0f, 1f)
            val top = (1f - ((fx + 0.15f) * (fx + 0.15f) + (fy + 0.2f) * (fy + 0.2f)) * 9f).coerceIn(0f, 1f)
            val crush = fbm(low, x / n.toFloat(), y / n.toFloat())
            val l = 0.55f + 0.30f * loop + 0.18f * top + 0.20f * (crush - 0.5f) + 0.14f * (fib.at(x / n.toFloat(), y / n.toFloat()) - 0.5f) + (r.next() - 0.5f) * 0.10f
            px[y * n + x] = tinted(tint, 0xFF1A1A1D.toInt(), l)
        }
    }

    /** Peinture carrosserie (planche peinte) : teinte unie, très légère peau d'orange du vernis. */
    private fun paint(px: IntArray, n: Int, tint: Int) {
        val o = TileNoise(24, 91); val o2 = TileNoise(64, 92)
        for (y in 0 until n) for (x in 0 until n) {
            val u = x / n.toFloat(); val w = y / n.toFloat()
            val l = 0.95f + 0.035f * (o.at(u, w) - 0.5f) + 0.02f * (o2.at(u, w) - 0.5f)
            px[y * n + x] = tinted(tint, 0xFF8E9094.toInt(), l)
        }
    }

    /** Cuir nappa (planches de bord gainées) : grain fin et régulier, plus lisse que le cuir pleine fleur. */
    private fun nappa(px: IntArray, n: Int, tint: Int) {
        val g = TileNoise(80, 101); val g2 = TileNoise(160, 102); val low = TileNoise(6, 103); val r = Rng(104)
        for (y in 0 until n) for (x in 0 until n) {
            val u = x / n.toFloat(); val w = y / n.toFloat()
            val v = g.at(u, w) * 0.6f + g2.at(u, w) * 0.4f
            val pore = if (v < 0.30f) 0.88f else 1f
            val l = (0.84f + 0.12f * v + 0.06f * (low.at(u, w) - 0.5f) + (r.next() - 0.5f) * 0.02f) * pore
            px[y * n + x] = tinted(tint, 0xFF1E1D1C.toInt(), l)
        }
    }

    @Suppress("unused")
    private fun gauss(x: Float, s: Float) = exp(-(x * x) / (2 * s * s))
}
