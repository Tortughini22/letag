package fr.motorsim.ui.material

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Matériau pour l'ombrage : couleur de base (linéaire 0..1), vernis (f0), métal ou diélectrique,
 * rugosité (0 = miroir, 1 = mat) et part diffuse.
 */
class Mat(val r: Float, val g: Float, val b: Float, val f0: Float = 0.04f, val metal: Boolean = false,
          val rough: Float = 0.1f, val diffuse: Float = 1f, val flake: Float = 0f)

/**
 * Mini moteur 3D pour les commandes en relief : caméra perspective (lacet + inclinaison), projection,
 * ombrage inspiré de la physique (Lambert + réflexion d'un studio : grande boîte à lumière au-dessus,
 * bandeau lumineux vers le pare-brise, Fresnel de Schlick), facettes triées et éliminées si de dos.
 *
 * Repère « monde » : x vers la droite, y vers le conducteur (bas de l'écran), z vers le haut (hors de la console).
 */
class Scene3D {
    var tiltDeg = 40f
    var yawDeg = 0f
    var dist = 5f
    var scale = 100f
    var cx = 0f; var cy = 0f
    var ox = 0f; var oy = 0f
    private var ct = 1f; private var st = 0f; private var cyw = 1f; private var syw = 0f
    val eye = FloatArray(3)

    /** Direction de la lumière principale (vers la source). */
    val light = norm(floatArrayOf(-0.25f, -0.35f, 0.9f))

    fun setup() {
        val t = Math.toRadians(tiltDeg.toDouble()); ct = cos(t).toFloat(); st = sin(t).toFloat()
        val y = Math.toRadians(yawDeg.toDouble()); cyw = cos(y).toFloat(); syw = sin(y).toFloat()
        eye[0] = ox + dist * st * syw; eye[1] = oy + dist * st * cyw; eye[2] = dist * ct
    }

    fun project(x: Float, y: Float, z: Float, out: FloatArray, o: Int = 0) {
        val X = x - ox; val Yw = y - oy
        val xr = X * cyw - Yw * syw; val yr = X * syw + Yw * cyw
        val Y = yr * ct - z * st; val Z = yr * st + z * ct
        val k = dist / (dist - Z)
        out[o] = cx + scale * xr * k; out[o + 1] = cy + scale * Y * k
    }

    /** Profondeur caméra : plus grand = plus proche. */
    fun depth(x: Float, y: Float, z: Float): Float {
        val X = x - ox; val Yw = y - oy
        val yr = X * syw + Yw * cyw
        return yr * st + z * ct
    }

    /** Cadre la caméra pour que les points donnés tiennent dans W×H avec une marge relative. */
    fun fit(pts: List<FloatArray>, W: Float, H: Float, margin: Float = 0.04f) {
        setup()
        scale = 1f; cx = 0f; cy = 0f
        var x0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        val o = FloatArray(2)
        for (p in pts) { project(p[0], p[1], p[2], o); x0 = minOf(x0, o[0]); x1 = maxOf(x1, o[0]); y0 = minOf(y0, o[1]); y1 = maxOf(y1, o[1]) }
        scale = minOf(W * (1 - 2 * margin) / (x1 - x0), H * (1 - 2 * margin) / (y1 - y0))
        cx = W / 2 - scale * (x0 + x1) / 2; cy = H / 2 - scale * (y0 + y1) / 2
    }

    /** Matrice qui envoie le repère local (u, v en unités monde, 1 monde = [unit] px locaux) sur l'écran. */
    fun planeMatrix(o: FloatArray, u: FloatArray, v: FloatArray, unit: Float = 100f): Matrix {
        val d = FloatArray(8)
        project(o[0], o[1], o[2], d, 0)
        project(o[0] + u[0], o[1] + u[1], o[2] + u[2], d, 2)
        project(o[0] + v[0], o[1] + v[1], o[2] + v[2], d, 4)
        project(o[0] + u[0] + v[0], o[1] + u[1] + v[1], o[2] + u[2] + v[2], d, 6)
        val s = floatArrayOf(0f, 0f, unit, 0f, 0f, unit, unit, unit)
        return Matrix().apply { setPolyToPoly(s, 0, d, 0, 4) }
    }

    /** Plan horizontal z = h. */
    fun floorMatrix(h: Float, unit: Float = 100f) =
        planeMatrix(floatArrayOf(0f, 0f, h), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 1f, 0f), unit)

    // ------------------------------------------------------------------ éclairage
    /**
     * Lumières du studio, à distance finie (les reflets se déplacent donc aussi avec la position du point) :
     * grande boîte à lumière au-dessus à gauche, bandeau vers le pare-brise, lumière d'appoint côté conducteur.
     */
    private val lights = arrayOf(
        // x, y, z, intensité, suit x (bandeau), taille angulaire
        floatArrayOf(-0.5f, -1.0f, 3.2f, 2.3f, 0f, 0.30f),   // grande boîte à lumière au-dessus, un peu en avant
        floatArrayOf(0f, -3.0f, 1.4f, 1.0f, 1f, 0.22f),      // bandeau bas vers le pare-brise
        floatArrayOf(1.2f, 3.5f, 3.0f, 1.1f, 0f, 0.22f),     // appoint au-dessus de l'épaule du conducteur
    )

    fun env(rx: Float, ry: Float, rz: Float, rough: Float, px: Float, py: Float, pz: Float): Float {
        val w0 = 0.05f + rough * 0.8f
        var e = 0f
        for (L in lights) {
            var lx = (if (L[4] > 0f) px else L[0]) - px; var ly = L[1] - py; var lz = L[2] - pz
            val l = sqrt(lx * lx + ly * ly + lz * lz); lx /= l; ly /= l; lz /= l
            val d = 1f - (rx * lx + ry * ly + rz * lz)
            val w2 = w0 * w0 + L[5] * L[5]
            // énergie conservée approximativement : un lobe plus large est moins intense
            e += L[3] * (L[5] * L[5] / w2) * exp(-d / (w2 * 0.5f))
        }
        // ciel diffus du studio et sol sombre
        e += 0.10f * smooth(-0.3f, 0.8f, rz) + 0.02f
        return e
    }

    /** Couleur (ARGB) d'un point de normale n vu depuis l'œil. */
    fun shade(nx: Float, ny: Float, nz: Float, px: Float, py: Float, pz: Float, m: Mat, glow: Float = 0f): Int {
        var vx = eye[0] - px; var vy = eye[1] - py; var vz = eye[2] - pz
        val vl = sqrt(vx * vx + vy * vy + vz * vz); vx /= vl; vy /= vl; vz /= vl
        val ndv = max(nx * vx + ny * vy + nz * vz, 0f)
        val rx = 2 * ndv * nx - vx; val ry = 2 * ndv * ny - vy; val rz = 2 * ndv * nz - vz
        var lx = lights[0][0] - px; var ly = lights[0][1] - py; var lz = lights[0][2] - pz
        val ll = sqrt(lx * lx + ly * ly + lz * lz); lx /= ll; ly /= ll; lz /= ll
        val ndl = max(nx * lx + ny * ly + nz * lz, 0f)
        val fill = max(nx * 0.2f + ny * 0.8f + nz * 0.55f, 0f) * 0.25f
        val e = env(rx, ry, rz, m.rough, px, py, pz)
        val amb = 0.10f + 0.06f * nz
        var r: Float; var g: Float; var b: Float
        if (m.metal) {
            val f = m.f0 + (1 - m.f0) * (1 - ndv).pow(5)
            val k = e * (0.75f + 0.25f * f)
            r = m.r * (k + amb * 0.3f * m.diffuse); g = m.g * (k + amb * 0.3f * m.diffuse); b = m.b * (k + amb * 0.3f * m.diffuse)
        } else {
            val f = m.f0 + (1 - m.f0) * (1 - ndv).pow(5)
            val d = m.diffuse * (amb + 0.75f * ndl + fill)
            val spec = f * e * (1f - m.rough * 0.6f)
            val fl = m.flake * e * 0.3f
            r = m.r * (d + fl) + spec; g = m.g * (d + fl) + spec; b = m.b * (d + fl) + spec
        }
        r += glow; g += glow * 0.2f; b += glow * 0.2f
        return Color.rgb(tone(r), tone(g), tone(b))
    }

    private fun tone(x: Float): Int {
        val v = if (x < 0.8f) x else 0.8f + (1 - exp(-(x - 0.8f) * 2.2f)) * 0.2f
        return (255f * v.coerceIn(0f, 1f).pow(1f / 1.15f)).toInt()
    }

    // ------------------------------------------------------------------ facettes
    private val tmp = FloatArray(2)
    private val path = Path()

    /** Normale (Newell) d'un polygone 3D ; renvoie false si dégénéré. */
    fun normal(pts: List<FloatArray>, out: FloatArray): Boolean {
        var nx = 0f; var ny = 0f; var nz = 0f
        for (i in pts.indices) {
            val a = pts[i]; val b = pts[(i + 1) % pts.size]
            nx += (a[1] - b[1]) * (a[2] + b[2]); ny += (a[2] - b[2]) * (a[0] + b[0]); nz += (a[0] - b[0]) * (a[1] + b[1])
        }
        val l = sqrt(nx * nx + ny * ny + nz * nz)
        if (l < 1e-9f) return false
        out[0] = nx / l; out[1] = ny / l; out[2] = nz / l
        return true
    }

    fun facing(pts: List<FloatArray>, n: FloatArray): Boolean {
        var x = 0f; var y = 0f; var z = 0f
        for (p in pts) { x += p[0]; y += p[1]; z += p[2] }
        x /= pts.size; y /= pts.size; z /= pts.size
        return (eye[0] - x) * n[0] + (eye[1] - y) * n[1] + (eye[2] - z) * n[2] > 0f
    }

    fun avgDepth(pts: List<FloatArray>): Float { var d = 0f; for (p in pts) d += depth(p[0], p[1], p[2]); return d / pts.size }

    fun addPoly(pts: List<FloatArray>, into: Path) {
        for ((i, p) in pts.withIndex()) { project(p[0], p[1], p[2], tmp); if (i == 0) into.moveTo(tmp[0], tmp[1]) else into.lineTo(tmp[0], tmp[1]) }
        into.close()
    }

    /**
     * Remplit une facette ombrée : la couleur est évaluée à chaque sommet (la réflexion varie avec la position
     * de l'œil) et interpolée par un dégradé entre les sommets le plus sombre et le plus clair.
     * Renvoie false si la facette est vue de dos.
     */
    fun face(c: Canvas, pts: List<FloatArray>, m: Mat, p: Paint, holes: List<List<FloatArray>> = emptyList(),
             twoSided: Boolean = false, glow: Float = 0f, alpha: Int = 255, nOverride: FloatArray? = null): Boolean {
        val n = FloatArray(3)
        if (nOverride != null) { n[0] = nOverride[0]; n[1] = nOverride[1]; n[2] = nOverride[2] } else if (!normal(pts, n)) return false
        if (!facing(pts, n)) { if (!twoSided) return false; n[0] = -n[0]; n[1] = -n[1]; n[2] = -n[2] }
        var lo = 0; var hi = 0; var lL = 9f; var hL = -1f
        val cols = IntArray(pts.size)
        for ((i, q) in pts.withIndex()) {
            val col = shade(n[0], n[1], n[2], q[0], q[1], q[2], m, glow); cols[i] = col
            val L = luma(col)
            if (L < lL) { lL = L; lo = i }; if (L > hL) { hL = L; hi = i }
        }
        path.reset(); path.fillType = Path.FillType.EVEN_ODD
        addPoly(pts, path); for (h in holes) addPoly(h, path)
        val a = FloatArray(2); val b = FloatArray(2)
        project(pts[lo][0], pts[lo][1], pts[lo][2], a); project(pts[hi][0], pts[hi][1], pts[hi][2], b)
        p.style = Paint.Style.FILL; p.alpha = 255
        if (lo == hi || (a[0] == b[0] && a[1] == b[1])) { p.shader = null; p.color = cols[lo] }
        else {
            // dégradé multi-points entre les sommets extrêmes : capte un maximum situé entre les deux
            val k = 6; val cc = IntArray(k); val pos = FloatArray(k)
            val A = pts[lo]; val B = pts[hi]
            for (j in 0 until k) {
                val t = j / (k - 1f)
                cc[j] = shade(n[0], n[1], n[2], A[0] + (B[0] - A[0]) * t, A[1] + (B[1] - A[1]) * t, A[2] + (B[2] - A[2]) * t, m, glow); pos[j] = t
            }
            p.shader = LinearGradient(a[0], a[1], b[0], b[1], cc, pos, Shader.TileMode.CLAMP)
        }
        p.alpha = alpha
        c.drawPath(path, p)
        p.shader = null; p.alpha = 255
        if (m.rough < 0.2f && !m.metal) highlight(c, pts, n, m, p)
        return true
    }

    /** Reflet net de la boîte à lumière dans le vernis (clear-coat) : seul le terme spéculaire. */
    fun spec(nx: Float, ny: Float, nz: Float, px: Float, py: Float, pz: Float, rough: Float, f0: Float): Float {
        var vx = eye[0] - px; var vy = eye[1] - py; var vz = eye[2] - pz
        val vl = sqrt(vx * vx + vy * vy + vz * vz); vx /= vl; vy /= vl; vz /= vl
        val ndv = max(nx * vx + ny * vy + nz * vz, 0f)
        val rx = 2 * ndv * nx - vx; val ry = 2 * ndv * ny - vy; val rz = 2 * ndv * nz - vz
        val f = f0 + (1 - f0) * (1 - ndv).pow(5)
        return f * env(rx, ry, rz, rough, px, py, pz)
    }

    /**
     * Tache de reflet : cherche sur la facette le point où la lumière se réfléchit le mieux vers l'œil
     * et y pose un halo elliptique découpé à la facette. Le reflet glisse donc quand la pièce tourne.
     */
    private fun highlight(c: Canvas, pts: List<FloatArray>, n: FloatArray, m: Mat, p: Paint) {
        val cen = FloatArray(3); for (q in pts) { cen[0] += q[0]; cen[1] += q[1]; cen[2] += q[2] }
        cen[0] /= pts.size; cen[1] /= pts.size; cen[2] /= pts.size
        var best = 0f; val bp = FloatArray(3)
        for (q in pts) for (t in floatArrayOf(0f, 0.3f, 0.6f, 0.85f)) {
            val x = cen[0] + (q[0] - cen[0]) * t; val y = cen[1] + (q[1] - cen[1]) * t; val z = cen[2] + (q[2] - cen[2]) * t
            val s = spec(n[0], n[1], n[2], x, y, z, 0.0f, 0.06f)
            if (s > best) { best = s; bp[0] = x; bp[1] = y; bp[2] = z }
        }
        if (best < 0.03f) return
        val o = FloatArray(2); project(bp[0], bp[1], bp[2], o)
        // rayon : fraction de la taille apparente de la facette
        var rr = 0f; val t = FloatArray(2)
        for (q in pts) { project(q[0], q[1], q[2], t); rr = max(rr, sqrt((t[0] - o[0]) * (t[0] - o[0]) + (t[1] - o[1]) * (t[1] - o[1]))) }
        val a = (255 * (best * 1.1f).coerceAtMost(0.85f)).toInt()
        c.save(); c.clipPath(path)
        p.shader = android.graphics.RadialGradient(o[0], o[1], max(rr * 0.55f, 1f), intArrayOf(Color.argb(a, 255, 244, 240), Color.argb(a / 3, 255, 235, 230), 0), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawPaint(p); p.shader = null
        c.restore()
    }

    /** Reflet d'arête arrondie : trait ombré avec la normale moyenne des deux faces voisines. */
    fun edge(c: Canvas, a: FloatArray, b: FloatArray, n1: FloatArray, n2: FloatArray, m: Mat, p: Paint, width: Float, alpha: Int = 200) {
        var nx = n1[0] + n2[0]; var ny = n1[1] + n2[1]; var nz = n1[2] + n2[2]
        val l = sqrt(nx * nx + ny * ny + nz * nz); if (l < 1e-6f) return
        nx /= l; ny /= l; nz /= l
        val ca = shade(nx, ny, nz, a[0], a[1], a[2], m); val cb = shade(nx, ny, nz, b[0], b[1], b[2], m)
        val pa = FloatArray(2); val pb = FloatArray(2)
        project(a[0], a[1], a[2], pa); project(b[0], b[1], b[2], pb)
        p.style = Paint.Style.STROKE; p.strokeWidth = width; p.strokeCap = Paint.Cap.ROUND
        p.shader = LinearGradient(pa[0], pa[1], pb[0], pb[1], ca, cb, Shader.TileMode.CLAMP)
        p.alpha = alpha
        c.drawLine(pa[0], pa[1], pb[0], pb[1], p)
        p.shader = null; p.alpha = 255; p.style = Paint.Style.FILL
    }

    /** Ombre douce projetée sur le plan z = h selon la lumière principale (flou simulé par couches). */
    fun shadow(c: Canvas, pts: List<FloatArray>, h: Float, p: Paint, strength: Float, soft: Float) {
        val proj = pts.map { q -> val t = (q[2] - h) / light[2]; floatArrayOf(q[0] - light[0] * t, q[1] - light[1] * t, h) }
        path.reset(); path.fillType = Path.FillType.WINDING
        // enveloppe approximative : on relie les points projetés dans l'ordre fourni
        addPoly(proj, path)
        p.shader = null; p.style = Paint.Style.FILL; p.color = Color.BLACK
        p.alpha = (255 * strength * 0.55f).toInt(); c.drawPath(path, p)
        p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND
        for (k in 1..4) { p.strokeWidth = soft * k; p.alpha = (255 * strength * 0.12f).toInt(); c.drawPath(path, p) }
        p.style = Paint.Style.FILL; p.alpha = 255
    }

    companion object {
        fun norm(v: FloatArray): FloatArray { val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); return floatArrayOf(v[0] / l, v[1] / l, v[2] / l) }
        fun luma(c: Int) = 0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)
        fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
        fun v(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)

        /** Polygone 2D à coins arrondis échantillonné (même nombre de points pour un même nombre de sommets). */
        fun rounded(xy: List<Pair<Float, Float>>, radius: Float, seg: Int = 6): List<Pair<Float, Float>> {
            val out = ArrayList<Pair<Float, Float>>()
            val n = xy.size
            for (i in 0 until n) {
                val (px, py) = xy[(i + n - 1) % n]; val (x, y) = xy[i]; val (nx, ny) = xy[(i + 1) % n]
                var ax = px - x; var ay = py - y; val la = sqrt(ax * ax + ay * ay); ax /= la; ay /= la
                var bx = nx - x; var by = ny - y; val lb = sqrt(bx * bx + by * by); bx /= lb; by /= lb
                val r = minOf(radius, la * 0.45f, lb * 0.45f)
                val sx = x + ax * r; val sy = y + ay * r; val ex = x + bx * r; val ey = y + by * r
                for (k in 0..seg) {
                    val t = k / seg.toFloat(); val u = 1 - t
                    // courbe de Bézier quadratique : départ, sommet, arrivée
                    out.add(Pair(u * u * sx + 2 * u * t * x + t * t * ex, u * u * sy + 2 * u * t * y + t * t * ey))
                }
            }
            return out
        }
    }
}
