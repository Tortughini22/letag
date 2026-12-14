package fr.motorsim.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.material.Mat
import fr.motorsim.ui.material.Materials
import fr.motorsim.ui.material.Scene3D
import fr.motorsim.ui.material.Scene3D.Companion.rounded
import fr.motorsim.ui.material.Scene3D.Companion.v
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Commande de contact commune (clé, bouton, cache Lamborghini). */
interface IgnitionControl {
    fun refresh(on: Boolean, cranking: Boolean)
    fun setMode(i: Int) {}
}

/**
 * Cache rouge basculant + bouton START ENGINE STOP des Lamborghini (Huracán, Aventador), rendu en 3D :
 * le cache est un solide facetté qui pivote autour de sa charnière réelle (bord côté pare-brise),
 * en perspective, avec reflets et ombre qui évoluent avec l'angle. Le bouton est un prisme hexagonal
 * qui s'enfonce physiquement ; son marquage est rétroéclairé.
 *
 * Géométries dessinées d'après les photographies de référence du dossier V6 (img004 Huracán,
 * img006/img011 Aventador) : proportions estimées à l'œil, pas de cotes constructeur.
 * Le dessous du cache et le bouton de l'Aventador ne sont pas visibles sur ces photos : ils sont supposés.
 *
 * Gestes : faire glisser le cache vers le haut pour le relever (il suit le doigt), le relâcher au-delà
 * de ~35° le laisse s'ouvrir jusqu'à sa butée, en deçà il retombe. Un simple appui l'ouvre aussi.
 * Cache ouvert : appui sur le bouton = START/STOP ; glisser le cache vers le bas le referme.
 * Aventador : le basculeur STRADA/SPORT/EGO/CORSA au-dessus (gauche = mode précédent, droite = suivant).
 */
class LamboStartView(ctx: Context, private val spec: VehicleSpec, private val listener: IgnitionView.Listener,
                     private val onMode: ((Boolean) -> Unit)? = null) : View(ctx), IgnitionControl {

    private val aventador = spec.ui.cluster == "aventador"
    /** Basculeur de modes dessiné ici seulement s'il est branché (0.11 : il est passé sur le tunnel, LamboTunnel.kt). */
    private val hasRocker = aventador && onMode != null
    private val sc = Scene3D()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    // ------------------------------------------------------------------ état animé
    /** Angle du cache (degrés, 0 = fermé). */
    var flapAngle = 0f
    private var flapVel = 0f
    private var flapTarget = 0f
    private var dragging = false
    private var downX = 0f; private var downY = 0f; private var downAngle = 0f; private var moved = false
    /** Enfoncement du bouton 0..1. */
    var press = 0f
    private var pressVel = 0f
    private var pressing = false
    private var on = false
    private var running = false
    private var lit = 0f
    private var mode = 0
    private var last = 0L
    private val OPEN = 78f

    // ------------------------------------------------------------------ géométrie (repère monde)
    private class Geo(
        val top: List<FloatArray>, val base: List<FloatArray>,
        val hole: List<Pair<Float, Float>>?, val pit: List<Pair<Float, Float>>?, val pitDepth: Float, val shell: Float,
        val hingeY: Float, val hingeZ: Float,
        val button: List<Pair<Float, Float>>, val btnTop: Float, val btnBase: Float, val btnCenter: Pair<Float, Float>,
        val bezelOuter: List<Pair<Float, Float>>, val bezelInner: List<Pair<Float, Float>>, val floorZ: Float
    )

    private val geo: Geo = if (aventador) aventadorGeo() else huracanGeo()

    private fun huracanGeo(): Geo {
        // 0.11 : cache affiné (largeur × 0,88) pour retrouver la proportion plus haute que large de img005
        val h = 0.20f; val b = -0.06f
        val top = listOf(v(-0.317f, 0.04f, h), v(0.317f, 0.04f, h), v(0.396f, 0.14f, h), v(0.396f, 0.50f, h),
            v(0.273f, 0.62f, h), v(-0.273f, 0.62f, h), v(-0.396f, 0.50f, h), v(-0.396f, 0.14f, h))
        val base = listOf(v(-0.378f, -0.02f, b), v(0.378f, -0.02f, b), v(0.466f, 0.11f, b), v(0.466f, 0.58f, b),
            v(0.264f, 0.82f, b), v(-0.264f, 0.82f, b), v(-0.466f, 0.58f, b), v(-0.466f, 0.11f, b))
        val hole = listOf(-0.167f to 0.17f, 0.167f to 0.17f, 0.255f to 0.31f, 0.167f to 0.45f, -0.167f to 0.45f, -0.255f to 0.31f)
        val btn = listOf(-0.145f to 0.19f, 0.145f to 0.19f, 0.224f to 0.31f, 0.145f to 0.43f, -0.145f to 0.43f, -0.224f to 0.31f)
        val outer = rounded(listOf(-0.70f to -0.42f, 0.70f to -0.42f, 0.88f to -0.18f, 0.62f to 1.45f, -0.62f to 1.45f, -0.88f to -0.18f), 0.22f, 7)
        val inner = rounded(listOf(-0.52f to -0.22f, 0.52f to -0.22f, 0.68f to -0.04f, 0.45f to 1.28f, -0.45f to 1.28f, -0.68f to -0.04f), 0.15f, 7)
        return Geo(top, base, hole, null, 0f, 0.05f, 0f, b, btn, 0.13f, -0.16f, 0f to 0.31f, outer, inner, -0.16f)
    }

    private fun aventadorGeo(): Geo {
        val h = 0.18f; val b = -0.05f
        val top = listOf(v(-0.24f, 0.04f, h), v(0.24f, 0.04f, h), v(0.37f, 0.21f, h), v(0.37f, 0.60f, h),
            v(0.20f, 0.84f, h), v(-0.20f, 0.84f, h), v(-0.37f, 0.60f, h), v(-0.37f, 0.21f, h))
        val base = listOf(v(-0.30f, -0.03f, b), v(0.30f, -0.03f, b), v(0.48f, 0.16f, b), v(0.48f, 0.66f, b),
            v(0.26f, 0.98f, b), v(-0.26f, 0.98f, b), v(-0.48f, 0.66f, b), v(-0.48f, 0.16f, b))
        val pit = rounded(listOf(-0.15f to 0.52f, 0.15f to 0.52f, 0.17f to 0.74f, -0.17f to 0.74f), 0.03f, 3)
        val btn = listOf(-0.13f to 0.24f, 0.13f to 0.24f, 0.21f to 0.40f, 0.13f to 0.56f, -0.13f to 0.56f, -0.21f to 0.40f)
        val outer = rounded(listOf(-0.42f to -0.24f, 0.42f to -0.24f, 0.70f to 0.08f, 0.70f to 0.78f, 0.40f to 1.24f, -0.40f to 1.24f, -0.70f to 0.78f, -0.70f to 0.08f), 0.14f, 6)
        val inner = rounded(listOf(-0.34f to -0.10f, 0.34f to -0.10f, 0.54f to 0.13f, 0.54f to 0.70f, 0.31f to 1.06f, -0.31f to 1.06f, -0.54f to 0.70f, -0.54f to 0.13f), 0.10f, 6)
        return Geo(top, base, null, pit, 0.075f, 0.04f, 0f, b, btn, 0.06f, -0.14f, 0f to 0.40f, outer, inner, -0.14f)
    }

    // ------------------------------------------------------------------ matériaux
    private val redPaint = if (aventador) Mat(0.78f, 0.015f, 0.07f, f0 = 0.05f, rough = 0.05f, flake = 0.25f)
                           else Mat(0.70f, 0.03f, 0.025f, f0 = 0.06f, rough = 0.05f, flake = 0.5f)
    private val redInner = Mat(0.20f, 0.01f, 0.01f, f0 = 0.03f, rough = 0.55f, diffuse = 0.8f)
    // aluminium satiné clair (img005) : traité en diffus + spéculaire large (un métal pur, sans studio à refléter, sortait gris foncé)
    private val alu = Mat(0.66f, 0.67f, 0.70f, f0 = 0.35f, rough = 0.40f, diffuse = 1.05f)
    private val aluPolished = Mat(0.80f, 0.81f, 0.83f, f0 = 0.95f, metal = true, rough = 0.12f)
    private val satinBlack = Mat(0.035f, 0.035f, 0.04f, f0 = 0.04f, rough = 0.45f)
    private val glassBlack = Mat(0.012f, 0.012f, 0.016f, f0 = 0.05f, rough = 0.03f)
    private val wellBlack = Mat(0.02f, 0.02f, 0.022f, f0 = 0.03f, rough = 0.6f, diffuse = 0.7f)

    // ------------------------------------------------------------------ cadrage + fond figé
    private var bg: Bitmap? = null
    private val wellPath = Path()
    private val rockerRect = RectF()

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (w <= 0 || h <= 0) return
        if (aventador) { sc.tiltDeg = 46f; sc.yawDeg = -12f; sc.dist = 4.5f; sc.ox = -0.45f; sc.oy = 0.2f }
        else { sc.tiltDeg = 24f; sc.yawDeg = 0f; sc.dist = 3.6f; sc.ox = 0f; sc.oy = 0.5f }
        val pts = ArrayList<FloatArray>()
        if (aventador) {
            for ((x, y) in geo.bezelOuter) pts.add(v(x, y, 0f))
            pts.add(v(-2.05f, -1.05f, 0.1f)); pts.add(v(-0.10f, -1.40f, 0.1f))
        } else for ((x, y) in geo.bezelOuter) pts.add(v(x, y, 0f))
        pts.add(v(0f, -0.1f, 0.24f))
        // le cache relevé doit rester dans le cadre
        val thO = Math.toRadians(OPEN.toDouble()).toFloat()
        for (q in geo.base) pts.add(rot(q, thO))
        sc.fit(pts, w.toFloat(), h.toFloat(), if (aventador) 0.03f else 0.035f)
        wellPath.reset(); sc.addPoly(geo.bezelInner.map { v(it.first, it.second, -0.03f) }, wellPath)
        bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { drawStatic(Canvas(it), w.toFloat(), h.toFloat()) }
    }

    private fun drawStatic(c: Canvas, W: Float, H: Float) {
        val pp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.drawColor(0xFF050506.toInt())
        if (aventador) staticAventador(c, pp) else staticHuracan(c, pp)
        // vignettage léger
        pp.shader = RadialGradient(W / 2, H / 2, maxOf(W, H) * 0.75f, 0x00000000, 0x99000000.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, pp); pp.shader = null
    }

    /** Vernis : reflet du studio sur une surface plane brillante (calque « écran » échantillonné le long de y). */
    private fun glossOverlay(c: Canvas, poly: List<FloatArray>, rough: Float, strength: Float, pp: Paint) {
        val path = Path(); sc.addPoly(poly, path)
        val dark = Mat(0f, 0f, 0f, f0 = 0.05f, rough = rough)
        var y0 = Float.MAX_VALUE; var y1 = -Float.MAX_VALUE; var xs = 0f
        for (q in poly) { y0 = minOf(y0, q[1]); y1 = maxOf(y1, q[1]); xs += q[0] }
        val x = (xs / poly.size).coerceIn(-1.5f, 1.5f); val z = poly[0][2]
        val n = 14
        val cols = IntArray(n); val pos = FloatArray(n)
        val a = FloatArray(2); val b = FloatArray(2)
        sc.project(x, y0, z, a); sc.project(x, y1, z, b)
        for (k in 0 until n) {
            val t = k / (n - 1f); val y = y0 + (y1 - y0) * t
            cols[k] = sc.shade(0f, 0f, 1f, x, y, z, dark)
            val o = FloatArray(2); sc.project(x, y, z, o)
            pos[k] = if (b[1] != a[1]) ((o[1] - a[1]) / (b[1] - a[1])).coerceIn(0f, 1f) else t
        }
        pp.shader = LinearGradient(a[0], a[1], b[0], b[1], cols, pos, Shader.TileMode.CLAMP)
        pp.alpha = (255 * strength).toInt()
        pp.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN)
        c.drawPath(path, pp)
        pp.xfermode = null; pp.shader = null; pp.alpha = 255
    }

    private fun texturedPlane(c: Canvas, poly: List<FloatArray>, z: Float, kind: Materials.Kind, texScale: Float, rot: Float, pp: Paint, tint: Int = 0) {
        c.save()
        c.concat(sc.floorMatrix(z))
        val path = Path(); for ((i, q) in poly.withIndex()) { if (i == 0) path.moveTo(q[0] * 100, q[1] * 100) else path.lineTo(q[0] * 100, q[1] * 100) }; path.close()
        pp.shader = Materials.shader(kind, texScale, rot, tint)
        c.drawPath(path, pp); pp.shader = null
        c.restore()
    }

    private fun staticHuracan(c: Canvas, pp: Paint) {
        // laque noire centrale
        val center = listOf(v(-1.05f, -2.5f, 0f), v(1.05f, -2.5f, 0f), v(0.95f, 3f, 0f), v(-0.95f, 3f, 0f))
        texturedPlane(c, center, 0f, Materials.Kind.PIANO_BLACK, 0.4f, 0f, pp)
        glossOverlay(c, center, 0.04f, 0.85f, pp)
        // bandes latérales en carbone forgé, légèrement convergentes, avec chanfrein
        for (sgn in floatArrayOf(-1f, 1f)) {
            val strip = listOf(v(sgn * 1.12f, -2.5f, 0.02f), v(sgn * 3.5f, -2.5f, 0.02f), v(sgn * 3.5f, 3f, 0.02f), v(sgn * 1.00f, 3f, 0.02f))
            texturedPlane(c, strip, 0.02f, Materials.Kind.FORGED_CARBON, 0.20f, 17f * sgn, pp)
            glossOverlay(c, strip, 0.07f, 0.9f, pp)
            val ch = listOf(v(sgn * 1.05f, -2.5f, 0f), v(sgn * 1.12f, -2.5f, 0.02f), v(sgn * 1.00f, 3f, 0.02f), v(sgn * 0.95f, 3f, 0f))
            sc.face(c, ch, Mat(0.03f, 0.03f, 0.035f, rough = 0.08f), pp, twoSided = true)
        }
        bezel(c, pp, alu, aluPolished, true)
    }

    private fun staticAventador(c: Canvas, pp: Paint) {
        // fond carbone tissé (sergé 2×2) verni
        val all = listOf(v(-4f, -3f, 0f), v(3f, -3f, 0f), v(3f, 3f, 0f), v(-4f, 3f, 0f))
        texturedPlane(c, all, -0.02f, Materials.Kind.WOVEN_CARBON, 0.115f, 45f, pp)
        glossOverlay(c, all.map { v(it[0], it[1], -0.02f) }, 0.06f, 0.8f, pp)
        // platine noire satinée qui porte le basculeur et le cache (chanfreinée)
        val plate = rounded(listOf(-2.25f to -1.55f, 0.55f to -1.75f, 0.98f to -1.25f, 1.00f to 1.45f, -1.60f to 1.60f, -2.35f to -0.30f), 0.18f, 5)
        val plateIn = rounded(listOf(-2.17f to -1.47f, 0.50f to -1.66f, 0.90f to -1.20f, 0.92f to 1.37f, -1.55f to 1.52f, -2.27f to -0.30f), 0.15f, 5)
        for (i in plate.indices) {
            val j = (i + 1) % plate.size
            sc.face(c, listOf(v(plate[i].first, plate[i].second, -0.02f), v(plate[j].first, plate[j].second, -0.02f),
                v(plateIn[j].first, plateIn[j].second, 0.03f), v(plateIn[i].first, plateIn[i].second, 0.03f)), Mat(0.04f, 0.04f, 0.045f, rough = 0.18f), pp, twoSided = true)
        }
        val plateTop = plateIn.map { v(it.first, it.second, 0.03f) }
        texturedPlane(c, plateTop, 0.03f, Materials.Kind.PLASTIC_GRAIN, 0.15f, 0f, pp, 0xFF141416.toInt())
        glossOverlay(c, plateTop, 0.5f, 0.6f, pp)
        bezel(c, pp, satinBlack, Mat(0.06f, 0.06f, 0.065f, rough = 0.12f), false)
        if (hasRocker) rockerBody(c, pp)
    }

    /** Entourage en relief (entonnoir) et puits, facette par facette pour que les reflets glissent. */
    private fun bezel(c: Canvas, pp: Paint, main: Mat, lip: Mat, brushed: Boolean) {
        val o = geo.bezelOuter; val i = geo.bezelInner
        val n = o.size
        fun lerp(a: Pair<Float, Float>, b: Pair<Float, Float>, t: Float) = Pair(a.first + (b.first - a.first) * t, a.second + (b.second - a.second) * t)
        val crest = o.indices.map { lerp(o[it], i[it], 0.10f) }
        val wallB = i.indices.map { lerp(i[it], Pair(0f, 0.55f), 0.025f) }
        val zO = 0.0f; val zC = 0.05f; val zI = -0.05f; val zF = geo.floorZ
        // puits (fond) d'abord
        val floor = wallB.map { v(it.first, it.second, zF) }
        sc.face(c, floor, wellBlack, pp)
        glossOverlay(c, floor, 0.25f, 0.35f, pp)
        for (k in 0 until n) {
            val m = (k + 1) % n
            sc.face(c, listOf(v(i[k].first, i[k].second, zI), v(i[m].first, i[m].second, zI), v(wallB[m].first, wallB[m].second, zF), v(wallB[k].first, wallB[k].second, zF)),
                Mat(0.05f, 0.05f, 0.055f, rough = 0.35f, diffuse = 0.6f), pp)
        }
        for (k in 0 until n) {
            val m = (k + 1) % n
            sc.face(c, listOf(v(o[k].first, o[k].second, zO), v(o[m].first, o[m].second, zO), v(crest[m].first, crest[m].second, zC), v(crest[k].first, crest[k].second, zC)), lip, pp)
            sc.face(c, listOf(v(crest[k].first, crest[k].second, zC), v(crest[m].first, crest[m].second, zC), v(i[m].first, i[m].second, zI), v(i[k].first, i[k].second, zI)), main, pp)
        }
        if (brushed) {
            // stries de brossage concentriques (suivent la forme) : texture appliquée sur la pente principale
            c.save(); c.concat(sc.floorMatrix(0.01f))
            val ring = Path().apply {
                fillType = Path.FillType.EVEN_ODD
                crest.forEachIndexed { k, q -> if (k == 0) moveTo(q.first * 100, q.second * 100) else lineTo(q.first * 100, q.second * 100) }; close()
                i.forEachIndexed { k, q -> if (k == 0) moveTo(q.first * 100, q.second * 100) else lineTo(q.first * 100, q.second * 100) }; close()
            }
            pp.shader = Materials.shader(Materials.Kind.BRUSHED_ALU, 0.5f, 90f)
            pp.alpha = 150; fr.motorsim.ui.cluster.Kit.multiply(pp)
            c.drawPath(ring, pp); pp.xfermode = null; pp.alpha = 255; pp.shader = null
            c.restore()
            // arête vive polie (reflet fin) sur la crête
            for (k in 0 until n) {
                val m = (k + 1) % n
                sc.edge(c, v(crest[k].first, crest[k].second, zC), v(crest[m].first, crest[m].second, zC), floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, 0f, 1f), aluPolished, pp, sc.scale * 0.008f, 150)
            }
        }
    }

    // ------------------------------------------------------------------ basculeur de modes (Aventador)
    private val rockerC = Pair(-1.18f, -0.80f)
    private val rockerAng = -11f
    private fun rk(x: Float, y: Float, z: Float): FloatArray {
        val a = Math.toRadians(rockerAng.toDouble()); val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
        return v(rockerC.first + x * ca - y * sa, rockerC.second + x * sa + y * ca, z)
    }
    private val rockerTopZ = 0.16f
    private val rockerShape = listOf(-0.80f to -0.17f, 0.80f to -0.24f, 0.88f to 0.02f, 0.74f to 0.22f, -0.74f to 0.22f, -0.88f to 0.06f)

    private fun rockerBody(c: Canvas, pp: Paint) {
        val sh = rounded(rockerShape, 0.07f, 4)
        // ombre portée sur la platine
        sc.shadow(c, sh.map { rk(it.first, it.second, rockerTopZ) }, 0.03f, pp, 0.6f, sc.scale * 0.02f)
        val body = Mat(0.03f, 0.03f, 0.034f, rough = 0.28f)
        for (k in sh.indices) {
            val m = (k + 1) % sh.size
            sc.face(c, listOf(rk(sh[k].first, sh[k].second, 0.03f), rk(sh[m].first, sh[m].second, 0.03f), rk(sh[m].first * 0.97f, sh[m].second * 0.9f, rockerTopZ), rk(sh[k].first * 0.97f, sh[k].second * 0.9f, rockerTopZ)), body, pp)
        }
        val top = sh.map { rk(it.first * 0.97f, it.second * 0.9f, rockerTopZ) }
        sc.face(c, top, Mat(0.025f, 0.025f, 0.03f, rough = 0.22f), pp)
        // palettes de bascule aux deux extrémités (flèches gravées)
        for (sgn in floatArrayOf(-1f, 1f)) {
            val tab = listOf(rk(sgn * 0.86f, -0.20f, rockerTopZ + 0.02f), rk(sgn * 1.04f, -0.16f, rockerTopZ + 0.05f), rk(sgn * 1.04f, 0.16f, rockerTopZ + 0.05f), rk(sgn * 0.86f, 0.20f, rockerTopZ + 0.02f))
            sc.face(c, tab, Mat(0.04f, 0.04f, 0.045f, rough = 0.2f), pp, twoSided = true)
        }
        val o = FloatArray(2); val q = FloatArray(2)
        sc.project(rk(-1.04f, 0f, 0f)[0], rk(-1.04f, 0f, 0f)[1], 0.1f, o)
        sc.project(rk(1.04f, 0f, 0f)[0], rk(1.04f, 0f, 0f)[1], 0.1f, q)
        rockerRect.set(minOf(o[0], q[0]), minOf(o[1], q[1]) - sc.scale * 0.35f, maxOf(o[0], q[0]), maxOf(o[1], q[1]) + sc.scale * 0.3f)
    }

    private val modeLabels = listOf(Triple("STRADA", -0.50f, 0.10f), Triple("SPORT", -0.05f, -0.10f), Triple("CORSA", 0.48f, -0.14f), Triple("EGO", 0.02f, 0.11f))

    private fun rockerLabels(c: Canvas) {
        // le marquage est sur le dessus incliné du basculeur : on dessine dans le plan de ce dessus
        val a = Math.toRadians(rockerAng.toDouble()); val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
        val m = sc.planeMatrix(rk(0f, 0f, rockerTopZ), v(ca, sa, 0f), v(-sa, ca, 0f))
        c.save(); c.concat(m)
        tp.typeface = Typeface.create("sans-serif", Typeface.BOLD); tp.letterSpacing = 0.06f; tp.textSize = 10.5f
        val names = spec.trans.modes
        for ((label, x, y) in modeLabels) {
            val idx = names.indexOf(label)
            val sel = idx == mode && on
            val base = if (sel) 0xFFFF4A86.toInt() else 0xFFC9C4D8.toInt()
            val alpha = when { !on -> 0.30f; sel -> 1f; else -> 0.55f + 0.2f * lit }
            if (sel) { // halo du rétroéclairage
                tp.style = Paint.Style.STROKE; tp.strokeWidth = 3.5f; tp.color = Color.argb((90 * lit).toInt(), 255, 40, 110)
                c.drawText(label, x * 100, y * 100 + 4f, tp); tp.style = Paint.Style.FILL
            }
            tp.color = Color.argb((255 * alpha).toInt(), Color.red(base), Color.green(base), Color.blue(base))
            c.drawText(label, x * 100, y * 100 + 4f, tp)
        }
        // flèches gravées sur les palettes
        tp.letterSpacing = 0f; tp.textSize = 12f; tp.color = 0x99A8A8B0.toInt()
        c.drawText("‹", -95f, 4f, tp); c.drawText("›", 95f, 4f, tp)
        c.restore()
    }

    // ------------------------------------------------------------------ cache rotatif
    private fun rot(q: FloatArray, th: Float): FloatArray {
        val y = q[1] - geo.hingeY; val z = q[2] - geo.hingeZ
        val cth = cos(th); val sth = sin(th)
        return v(q[0], geo.hingeY + y * cth - z * sth, geo.hingeZ + y * sth + z * cth)
    }

    private fun orient(pts: List<FloatArray>, ref: FloatArray): FloatArray {
        val n = FloatArray(3); sc.normal(pts, n)
        if (n[0] * ref[0] + n[1] * ref[1] + n[2] * ref[2] < 0) { n[0] = -n[0]; n[1] = -n[1]; n[2] = -n[2] }
        return n
    }

    private fun centroid(pts: List<FloatArray>): FloatArray {
        val o = FloatArray(3); for (q in pts) { o[0] += q[0]; o[1] += q[1]; o[2] += q[2] }
        o[0] /= pts.size; o[1] /= pts.size; o[2] /= pts.size; return o
    }

    private fun sub(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])

    private fun drawFlap(c: Canvas) {
        val th = Math.toRadians(flapAngle.toDouble()).toFloat()
        val top = geo.top.map { rot(it, th) }
        val base = geo.base.map { rot(it, th) }
        val center = centroid(top + base)
        val upN = floatArrayOf(0f, -sin(th), cos(th))
        val hTop = geo.top[0][2]
        // creux / fenêtre dans la face supérieure
        val holeTop = geo.hole?.map { rot(v(it.first, it.second, hTop), th) }
        val holeBot = geo.hole?.map { rot(v(it.first, it.second, hTop - geo.shell), th) }
        val pitTop = geo.pit?.map { rot(v(it.first, it.second, hTop), th) }
        val pitBot = geo.pit?.map { rot(v(it.first * 0.92f, it.second + 0.012f, hTop - geo.pitDepth), th) }

        // 1) parois de la fenêtre ou du creux (vues à travers l'ouverture)
        fun walls(t: List<FloatArray>, b: List<FloatArray>, mat: Mat) {
            val hc = centroid(t)
            for (k in t.indices) {
                val m = (k + 1) % t.size
                val q = listOf(t[k], t[m], b[m], b[k])
                val n = orient(q, sub(hc, centroid(q)))
                sc.face(c, q, mat, p, nOverride = n)
            }
        }
        if (holeTop != null && holeBot != null) walls(holeTop, holeBot, redInner)
        if (pitTop != null && pitBot != null) {
            walls(pitTop, pitBot, Mat(0.30f, 0.01f, 0.03f, f0 = 0.04f, rough = 0.25f))
            sc.face(c, pitBot, Mat(0.06f, 0.005f, 0.01f, rough = 0.5f), p, nOverride = upN)
        }
        // 2) dessous (visible cache relevé)
        val under = geo.base.map { rot(v(it[0] * 0.97f, it[1], it[2] + 0.005f), th) }
        val holesUnder = if (geo.hole != null) listOf(geo.hole.map { rot(v(it.first, it.second, geo.base[0][2] + 0.005f), th) }) else emptyList()
        val downN = floatArrayOf(-upN[0], -upN[1], -upN[2])
        if (sc.facing(under, downN)) {
            sc.face(c, under, redInner, p, holes = holesUnder, nOverride = downN)
            // nervures de rigidité moulées sous le cache
            p.style = Paint.Style.STROKE; p.strokeWidth = sc.scale * 0.012f; p.color = 0x55000000
            val path = Path(); val a = FloatArray(2)
            for (x in floatArrayOf(-0.25f, 0.25f)) {
                sc.project(rot(v(x, 0.05f, geo.base[0][2]), th)[0], rot(v(x, 0.05f, geo.base[0][2]), th)[1], rot(v(x, 0.05f, geo.base[0][2]), th)[2], a); path.moveTo(a[0], a[1])
                val e = rot(v(x * 0.8f, 0.85f, geo.base[0][2]), th); sc.project(e[0], e[1], e[2], a); path.lineTo(a[0], a[1])
            }
            c.drawPath(path, p); p.style = Paint.Style.FILL
        }
        // 3) facettes latérales, triées
        data class F(val q: List<FloatArray>, val n: FloatArray, val d: Float)
        val sides = ArrayList<F>()
        for (k in top.indices) {
            val m = (k + 1) % top.size
            val q = listOf(base[k], base[m], top[m], top[k])
            val n = orient(q, sub(centroid(q), center))
            if (sc.facing(q, n)) sides.add(F(q, n, sc.avgDepth(q)))
        }
        sides.sortBy { it.d }
        for (f in sides) sc.face(c, f.q, redPaint, p, nOverride = f.n)
        // 4) face supérieure (avec ouverture)
        val holes = listOfNotNull(holeTop, pitTop)
        val topVisible = sc.facing(top, upN)
        if (topVisible) sc.face(c, top, redPaint, p, holes = holes, nOverride = upN)
        // 5) arêtes arrondies : reflets fins le long des arêtes vives
        val w = sc.scale * 0.011f
        for (f in sides) {
            // arête entre le côté et la face supérieure = segment top[k]-top[m] du quad
            if (topVisible) sc.edge(c, f.q[3], f.q[2], f.n, upN, redPaint, p, w, 210)
        }
        for (k in sides.indices) for (j in k + 1 until sides.size) {
            val a = sides[k]; val b = sides[j]
            // arêtes verticales partagées
            if (a.q[1] === b.q[0] || a.q[0] === b.q[1]) {
                val s0 = if (a.q[1] === b.q[0]) a.q[1] else a.q[0]; val s1 = if (a.q[1] === b.q[0]) a.q[2] else a.q[3]
                sc.edge(c, s0, s1, a.n, b.n, redPaint, p, w * 0.8f, 170)
            }
        }
        if (topVisible && holeTop != null) for (k in holeTop.indices) {
            val m = (k + 1) % holeTop.size
            val inward = Scene3D.norm(sub(centroid(holeTop), centroid(listOf(holeTop[k], holeTop[m]))))
            sc.edge(c, holeTop[k], holeTop[m], upN, inward, redPaint, p, w * 0.7f, 150)
        }
        if (topVisible && pitTop != null) for (k in pitTop.indices) {
            val m = (k + 1) % pitTop.size
            val inward = Scene3D.norm(sub(centroid(pitTop), centroid(listOf(pitTop[k], pitTop[m]))))
            sc.edge(c, pitTop[k], pitTop[m], upN, inward, redPaint, p, w * 0.6f, 120)
        }
    }

    private fun flapShadow(c: Canvas) {
        val th = Math.toRadians(flapAngle.toDouble()).toFloat()
        // silhouette approximative : contour supérieur projeté sur le fond du puits
        val outline = geo.top.map { rot(it, th) }
        c.save(); c.clipPath(wellPath)
        sc.shadow(c, outline, geo.floorZ, p, 0.75f, sc.scale * 0.03f)
        c.restore()
    }

    // ------------------------------------------------------------------ bouton START ENGINE STOP
    private fun drawButton(c: Canvas) {
        val zt = geo.btnTop - press * 0.035f
        val b = geo.button
        val topF = b.map { v(it.first, it.second, zt) }
        val bot = b.map { v(it.first * 1.06f, it.second + (it.second - geo.btnCenter.second) * 0.06f, geo.btnBase) }
        c.save(); c.clipPath(wellPath)
        sc.shadow(c, topF, geo.floorZ, p, 0.5f, sc.scale * 0.015f)
        c.restore()
        // collerette chromée autour du bouton (Huracán) / noire (Aventador)
        val ring = b.map { v(it.first * 1.16f, geo.btnCenter.second + (it.second - geo.btnCenter.second) * 1.16f, geo.btnBase + 0.04f) }
        val ringIn = b.map { v(it.first * 1.05f, geo.btnCenter.second + (it.second - geo.btnCenter.second) * 1.05f, geo.btnBase + 0.04f) }
        sc.face(c, ring, if (aventador) satinBlack else Mat(0.09f, 0.09f, 0.10f, rough = 0.3f), p, holes = listOf(ringIn))
        val hc = centroid(topF)
        val sides = ArrayList<Pair<List<FloatArray>, FloatArray>>()
        for (k in b.indices) {
            val m = (k + 1) % b.size
            val q = listOf(bot[k], bot[m], topF[m], topF[k])
            sides.add(q to orient(q, sub(centroid(q), hc)))
        }
        for ((q, n) in sides.sortedBy { sc.avgDepth(it.first) }) sc.face(c, q, satinBlack, p, nOverride = n)
        val up = floatArrayOf(0f, 0f, 1f)
        sc.face(c, topF, glassBlack, p, nOverride = up)
        for ((q, n) in sides) sc.edge(c, q[3], q[2], n, up, Mat(0.2f, 0.2f, 0.22f, rough = 0.15f), p, sc.scale * 0.006f, 160)
        // marquage rétroéclairé
        val m = sc.planeMatrix(v(geo.btnCenter.first, geo.btnCenter.second, zt), v(1f, 0f, 0f), v(0f, 1f, 0f))
        c.save(); c.concat(m)
        val glow = 0.35f + 0.65f * lit
        val red = Color.rgb((150 + 105 * glow).toInt(), (20 + 40 * glow).toInt(), (28 + 40 * glow).toInt())
        tp.typeface = Typeface.create("sans-serif", Typeface.NORMAL); tp.letterSpacing = 0.04f
        fun line(s: String, y: Float, size: Float) {
            tp.textSize = size
            if (lit > 0.05f) { tp.style = Paint.Style.STROKE; tp.strokeWidth = size * 0.22f; tp.color = Color.argb((70 * lit).toInt(), 255, 30, 40); c.drawText(s, 0f, y, tp); tp.style = Paint.Style.FILL }
            tp.color = red; c.drawText(s, 0f, y, tp)
        }
        if (aventador) { line("START", -1.5f, 7.0f); line("ENGINE", 4.4f, 3.2f); line("STOP", 11f, 7.0f) }
        else { line("START", -2.6f, 7.4f); line("ENGINE", 2.8f, 3.0f); line("STOP", 10.2f, 7.4f) }
        tp.letterSpacing = 0f
        c.restore()
    }

    // ------------------------------------------------------------------ rendu
    override fun onDraw(c: Canvas) {
        step()
        val b = bg ?: return
        c.drawBitmap(b, 0f, 0f, null)
        if (hasRocker) rockerLabels(c)
        // ombre de contact du cache fermé dans le puits
        flapShadow(c)
        if (flapAngle < 50f) { drawButton(c); drawFlap(c) } else { drawFlap(c); drawButton(c) }
        if (animating()) postInvalidateOnAnimation()
    }

    private fun animating() = dragging || abs(flapAngle - flapTarget) > 0.05f || abs(flapVel) > 0.5f ||
        abs(press - (if (pressing) 1f else 0f)) > 0.002f || abs(lit - litTarget()) > 0.01f

    private fun litTarget() = if (running) 1f else if (on) 0.85f else 0f

    private fun step() {
        val now = SystemClock.uptimeMillis()
        val dt = if (last == 0L) 0f else ((now - last) / 1000f).coerceIn(0f, 0.05f)
        last = now
        if (dt <= 0f) return
        advance(dt)
    }

    /** Fait avancer les animations (ressort amorti du cache avec butées élastiques, bouton, rétroéclairage). */
    fun advance(dt: Float) {
        val n = 8; val h = dt / n
        repeat(n) {
            if (!dragging) {
                val k = 160f; val d = 2f * sqrt(k) * 0.62f
                flapVel += (k * (flapTarget - flapAngle) - d * flapVel) * h
                flapAngle += flapVel * h
                if (flapAngle < 0f) { flapAngle = 0f; if (flapVel < -40f) bump(); flapVel = -flapVel * 0.22f }
                if (flapAngle > OPEN + 4f) { flapAngle = OPEN + 4f; if (flapVel > 40f) bump(); flapVel = -flapVel * 0.3f }
            }
            val pt = if (pressing) 1f else 0f
            val kp = if (pressing) 2200f else 900f
            pressVel += (kp * (pt - press) - 2f * sqrt(kp) * 0.7f * pressVel) * h
            press = (press + pressVel * h).coerceIn(-0.05f, 1f)
            lit += (litTarget() - lit) * (h * 6f).coerceAtMost(1f)
        }
    }

    private fun bump() { if (isAttachedToWindow) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }

    override fun refresh(on: Boolean, cranking: Boolean) {
        val r = listener.isRunning()
        if (on != this.on || r != running) { this.on = on; running = r; invalidate() }
    }

    override fun setMode(i: Int) { if (i != mode) { mode = i; invalidate() } }

    /** Pour les captures de contrôle : fixe l'état sans animation. */
    fun pose(angle: Float, pressDepth: Float, ignitionOn: Boolean, isRunning: Boolean, litLevel: Float, modeIndex: Int = mode) {
        flapAngle = angle; flapTarget = if (angle > 35f) OPEN else 0f; flapVel = 0f
        press = pressDepth; pressing = pressDepth > 0.5f; pressVel = 0f
        on = ignitionOn; running = isRunning; lit = litLevel; mode = modeIndex; last = 0L
        invalidate()
    }

    // ------------------------------------------------------------------ gestes
    private fun flapScreenRect(): RectF {
        val th = Math.toRadians(flapAngle.toDouble()).toFloat()
        val r = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        val o = FloatArray(2)
        for (q in geo.top + geo.base) { val w = rot(q, th); sc.project(w[0], w[1], w[2], o); r.union(o[0], o[1]) }
        r.inset(-sc.scale * 0.08f, -sc.scale * 0.08f)
        return r
    }

    private fun buttonScreenRect(): RectF {
        val r = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        val o = FloatArray(2)
        for ((x, y) in geo.button) { sc.project(x, y, geo.btnTop, o); r.union(o[0], o[1]) }
        r.inset(-sc.scale * 0.1f, -sc.scale * 0.1f)
        return r
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val len = sc.scale * 0.85f   // longueur apparente du cache : course du doigt pour ~90°
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; downAngle = flapAngle; moved = false
                if (hasRocker && rockerRect.contains(e.x, e.y)) return true
                val onButton = flapAngle > 55f && buttonScreenRect().contains(e.x, e.y)
                if (onButton) { pressing = true; listener.startStop(); performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
                else dragging = true
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> if (dragging) {
                val dy = downY - e.y
                if (abs(dy) > sc.scale * 0.04f) moved = true
                if (moved) {
                    val prev = flapAngle
                    flapAngle = (downAngle + dy / len * 90f).coerceIn(0f, OPEN + 3f)
                    flapVel = 0f
                    if ((prev > 0.5f && flapAngle <= 0.5f) || (prev < OPEN && flapAngle >= OPEN)) bump()
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (hasRocker && !dragging && !pressing && rockerRect.contains(downX, downY) && e.actionMasked == MotionEvent.ACTION_UP) {
                    onMode?.invoke(downX > rockerRect.centerX()); performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
                if (dragging) {
                    dragging = false
                    flapTarget = if (!moved) { if (flapAngle < 35f) OPEN else 0f } else if (flapAngle > 35f) OPEN else 0f
                    if (!moved) flapVel = if (flapTarget > 0f) 120f else -60f
                }
                pressing = false
                invalidate()
            }
        }
        return true
    }
}
