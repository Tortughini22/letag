package fr.motorsim.ui.cluster

import android.graphics.Canvas
import android.graphics.RectF
import fr.motorsim.model.VehicleSpec

/** Un combiné d'instruments spécifique à un véhicule. */
abstract class ClusterRenderer(val spec: VehicleSpec) {
    /** Rapport largeur/hauteur naturel du combiné. */
    open val aspect: Float = 2.5f
    /** true si le combiné est une reproduction dédiée ; false = combiné générique provisoire. */
    open val bespoke: Boolean = true

    abstract fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float)

    /** Appui sur le combiné (ex. bouton de remise à zéro du trip, changement de page). */
    open fun onTap(x: Float, y: Float, r: RectF): Boolean = false

    companion object {
        fun create(spec: VehicleSpec): ClusterRenderer = if (fr.motorsim.ui.cluster.photo.Designs.has(spec.id))
            fr.motorsim.ui.cluster.photo.PhotoCluster(spec, fr.motorsim.ui.cluster.photo.Designs.build(spec)) else when (spec.ui.cluster) {
            "peugeot208" -> Peugeot208Cluster(spec)
            "huracan" -> HuracanCluster(spec)
            "aventador" -> AventadorCluster(spec)
            "lfa" -> LfaCluster(spec)
            "none" -> NoCluster(spec)
            else -> NoCluster(spec)
        }
    }
}

/**
 * VéloSoleX 3800 : aucun instrument d'origine, on n'invente ni compteur ni afficheur (consigne V14). La zone
 * centrale montre en vue de côté les vraies pièces mécaniques : roue avant et pneu, fourche, bloc moteur posé
 * au-dessus de la roue (carter noir, cylindre à ailettes, réservoir), phare 3800 à l'avant du bloc, galet strié
 * sous le moteur. Le bloc pivote sur son axe arrière : abaissé, le galet appuie sur le pneu et tourne avec le
 * vilebrequin ; relevé, il s'en écarte (roue libre). Les rayons tournent avec la vitesse. Le phare n'éclaire que
 * moteur tournant (volant magnétique). Proportions dessinées d'après des vues générales, sans relevé (hyp.).
 */
class NoCluster(spec: VehicleSpec) : ClusterRenderer(spec) {
    override val aspect = 2.6f
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val path = android.graphics.Path()
    private var wheelA = 0f; private var rollA = 0f; private var lift = 1f
    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val H = r.height()
        // composition centrée : l'ensemble roue + moteur occupe x ∈ [0,34 ; 1,62] H, décalé au centre de la zone
        val ox = (r.width() / H - 1.98f) / 2f
        fun X(u: Float) = r.left + (u + ox) * H
        fun Y(v: Float) = r.top + (v + 0.04f) * H
        val amb = if (s.night) 0.16f else 1f
        fun sh(col: Int) = fr.motorsim.ui.cluster.photo.Ctx.shade(col, amb)
        val S = android.graphics.Paint.Style.STROKE; val F = android.graphics.Paint.Style.FILL
        // états mécaniques
        val engaged = s.gear != "N"
        lift += ((if (engaged) 0f else 1f) - lift) * kotlin.math.min(1f, dt * 6f)
        val wheelR = 0.31f   // rayon pneu (unités H)
        wheelA += (s.speed / 3.6f / 0.29f) * dt * 57.3f
        rollA += s.rpm / 60f * 360f * dt
        wheelA %= 360f; rollA %= 360f
        // fond : pénombre neutre, aucune route
        p.style = F
        p.shader = android.graphics.LinearGradient(0f, r.top, 0f, r.bottom, sh(0xFF26272A.toInt()), sh(0xFF0C0C0E.toInt()), android.graphics.Shader.TileMode.CLAMP)
        c.drawRoundRect(r, H * 0.05f, H * 0.05f, p); p.shader = null
        // roue avant
        val wx = X(1.18f); val wy = Y(0.64f); val wr = wheelR * H
        p.color = 0x80000000.toInt(); c.drawOval(RectF(wx - wr * 1.05f, wy + wr * 0.92f, wx + wr * 1.05f, wy + wr * 1.08f), p)
        p.style = S; p.strokeWidth = H * 0.055f
        p.shader = fr.motorsim.ui.material.Materials.shader(fr.motorsim.ui.material.Materials.Kind.RUBBER, H / 500f, 0f, 0)
        c.drawCircle(wx, wy, wr - H * 0.0275f, p); p.shader = null
        p.strokeWidth = H * 0.004f; p.color = sh(0x50FFFFFF); c.drawCircle(wx, wy, wr - H * 0.006f, p)
        p.color = sh(0xFF0A0A0B.toInt()); c.drawCircle(wx, wy, wr - H * 0.05f, p)
        // jante acier et rayons
        p.strokeWidth = H * 0.014f; p.color = sh(0xFFB4B6BA.toInt()); c.drawCircle(wx, wy, wr - H * 0.062f, p)
        p.strokeWidth = H * 0.0035f; p.color = sh(0xFF9A9CA0.toInt())
        for (k in 0 until 18) {
            val a = Math.toRadians((wheelA + k * 20f).toDouble()); val off = if (k % 2 == 0) 0.02f else -0.02f
            val hx = wx + H * off * kotlin.math.cos(a + 1.57).toFloat(); val hy = wy + H * off * kotlin.math.sin(a + 1.57).toFloat()
            c.drawLine(hx, hy, wx + (wr - H * 0.068f) * kotlin.math.cos(a).toFloat(), wy + (wr - H * 0.068f) * kotlin.math.sin(a).toFloat(), p)
        }
        p.style = F; p.shader = android.graphics.RadialGradient(wx - H * 0.01f, wy - H * 0.01f, H * 0.04f, sh(0xFFD0D2D6.toInt()), sh(0xFF3A3C40.toInt()), android.graphics.Shader.TileMode.CLAMP)
        c.drawCircle(wx, wy, H * 0.035f, p); p.shader = null
        // fourche (tubes noirs) vers la colonne de direction, à l'arrière du bloc
        p.style = S; p.strokeCap = android.graphics.Paint.Cap.ROUND; p.strokeWidth = H * 0.03f; p.color = sh(0xFF141416.toInt())
        c.drawLine(wx, wy, X(1.52f), Y(0.12f), p)
        p.strokeWidth = H * 0.008f; p.color = sh(0x30FFFFFF); c.drawLine(wx - H * 0.01f, wy, X(1.51f), Y(0.12f), p)
        p.strokeWidth = H * 0.045f; p.color = sh(0xFF101012.toInt()); c.drawLine(X(1.52f), Y(0.14f), X(1.62f), Y(-0.02f).coerceAtLeast(r.top + H * 0.02f), p)
        // bloc moteur : pivote autour de l'axe arrière (px, py)
        val px = X(1.45f); val py = Y(0.22f)
        c.save(); c.rotate(-9f * lift, px, py)
        // galet strié, sous le moteur, au contact du sommet du pneu quand le bloc est abaissé
        val gx = wx - H * 0.02f; val gy = wy - wr - H * 0.042f; val gr = H * 0.042f
        p.style = F; p.color = sh(0xFF2A2B2E.toInt()); c.drawCircle(gx, gy, gr, p)
        p.style = S; p.strokeWidth = H * 0.004f; p.color = sh(0xFF8A8C90.toInt())
        for (k in 0 until 10) { val a = Math.toRadians((rollA + k * 36f).toDouble())
            c.drawLine(gx + gr * 0.4f * kotlin.math.cos(a).toFloat(), gy + gr * 0.4f * kotlin.math.sin(a).toFloat(), gx + gr * 0.95f * kotlin.math.cos(a).toFloat(), gy + gr * 0.95f * kotlin.math.sin(a).toFloat(), p) }
        p.style = F
        // carter noir peint
        val cr = RectF(X(0.80f), Y(0.10f), X(1.50f), Y(0.30f))
        p.color = 0; p.setShadowLayer(H * 0.03f, 0f, H * 0.03f, 0xB0000000.toInt()); c.drawRoundRect(cr, H * 0.08f, H * 0.08f, p); p.clearShadowLayer()
        p.shader = android.graphics.LinearGradient(0f, cr.top, 0f, cr.bottom, intArrayOf(sh(0xFF3C3D42.toInt()), sh(0xFF141416.toInt()), sh(0xFF060607.toInt())), floatArrayOf(0f, 0.45f, 1f), android.graphics.Shader.TileMode.CLAMP)
        c.drawRoundRect(cr, H * 0.08f, H * 0.08f, p); p.shader = null
        p.style = S; p.strokeWidth = H * 0.005f; p.color = sh(0x40FFFFFF)
        c.drawRoundRect(RectF(cr.left + H * 0.01f, cr.top + H * 0.01f, cr.right - H * 0.01f, cr.bottom - H * 0.01f), H * 0.07f, H * 0.07f, p)
        p.style = F
        // vis du carter
        for (k in 0 until 4) { val vx = cr.left + cr.width() * (0.15f + 0.23f * k); val vy = cr.bottom - H * 0.03f
            p.color = sh(0xFF707276.toInt()); c.drawCircle(vx, vy, H * 0.009f, p); p.color = sh(0xFF1A1A1C.toInt()); c.drawRect(vx - H * 0.006f, vy - H * 0.0015f, vx + H * 0.006f, vy + H * 0.0015f, p) }
        // cylindre à ailettes, aluminium mat, vers l'avant
        val fx0 = X(0.48f); val fx1 = X(0.82f); val fy = Y(0.20f)
        for (k in 0 until 9) {
            val t = k / 8f; val xk = fx0 + (fx1 - fx0) * t; val hh = H * (0.075f + 0.012f * (1 - kotlin.math.abs(t - 0.5f) * 2))
            p.shader = android.graphics.LinearGradient(0f, fy - hh, 0f, fy + hh, intArrayOf(sh(0xFFC8CACE.toInt()), sh(0xFF8A8C90.toInt()), sh(0xFF3A3C40.toInt())), floatArrayOf(0f, 0.45f, 1f), android.graphics.Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(xk - H * 0.011f, fy - hh, xk + H * 0.011f, fy + hh), H * 0.008f, H * 0.008f, p)
        }
        p.shader = null; p.color = sh(0xFF55575C.toInt()); c.drawRect(fx0, fy - H * 0.04f, fx1, fy + H * 0.04f, p)
        // réservoir (cylindre noir) au-dessus du carter
        val tk = RectF(X(0.98f), Y(0.02f), X(1.40f), Y(0.12f))
        p.shader = android.graphics.LinearGradient(0f, tk.top, 0f, tk.bottom, intArrayOf(sh(0xFF4A4B50.toInt()), sh(0xFF101012.toInt())), null, android.graphics.Shader.TileMode.CLAMP)
        c.drawRoundRect(tk, H * 0.05f, H * 0.05f, p); p.shader = null
        p.color = sh(0xFF8A8C90.toInt()); c.drawCircle(X(1.06f), Y(0.035f), H * 0.014f, p)
        // levier de relevage, sur le flanc du bloc
        p.style = S; p.strokeWidth = H * 0.016f; p.color = sh(0xFFB0B2B6.toInt())
        c.drawLine(X(1.30f), Y(0.26f), X(1.40f + 0.06f * lift), Y(0.40f - 0.06f * lift), p); p.style = F
        p.color = sh(0xFF1A1A1C.toInt()); c.drawCircle(X(1.40f + 0.06f * lift), Y(0.40f - 0.06f * lift), H * 0.018f, p)
        // phare 3800 à l'avant du bloc
        val lx = X(0.42f); val ly = Y(0.20f); val lr = H * 0.085f
        p.color = 0; p.setShadowLayer(H * 0.02f, 0f, H * 0.02f, 0xC0000000.toInt()); c.drawCircle(lx, ly, lr, p); p.clearShadowLayer()
        p.shader = android.graphics.RadialGradient(lx - lr * 0.3f, ly - lr * 0.4f, lr * 1.4f, sh(0xFF3A3B40.toInt()), sh(0xFF060607.toInt()), android.graphics.Shader.TileMode.CLAMP)
        c.drawCircle(lx, ly, lr, p); p.shader = null
        val lit = s.running
        p.color = if (lit) 0xFFFFE6A8.toInt() else sh(0xFF2E3034.toInt())
        c.drawOval(RectF(lx - lr * 0.95f, ly - lr * 0.75f, lx - lr * 0.55f, ly + lr * 0.75f), p)
        // verre strié du phare
        p.style = S; p.strokeWidth = H * 0.003f; p.color = if (lit) 0x60B08040 else sh(0x30FFFFFF)
        for (k in 1 until 5) { val yy = ly - lr * 0.75f + lr * 1.5f * k / 5; c.drawLine(lx - lr * 0.92f, yy, lx - lr * 0.58f, yy, p) }
        p.style = F
        c.restore()
    }
}
