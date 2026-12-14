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
 * Véhicule sans aucun instrument d'origine (VéloSoleX) : on n'invente pas de compteur. La zone affiche ce que
 * voit réellement le conducteur : le guidon (tube peint noir, poignées caoutchouc), le phare noir au centre et le
 * levier de décompresseur à gauche, leviers de frein. Le phare s'éclaire moteur tournant (alimenté par le volant
 * magnétique : pas d'éclairage moteur arrêté).
 */
class NoCluster(spec: VehicleSpec) : ClusterRenderer(spec) {
    override val aspect = 2.6f
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val H = r.height(); val W = r.width()
        fun X(u: Float) = r.left + u * H
        fun Y(v: Float) = r.top + v * H
        val amb = if (s.night) 0.14f else 1f
        fun sh(col: Int, k: Float = amb) = fr.motorsim.ui.cluster.photo.Ctx.shade(col, k)
        // sol flou (route vue entre les bras du guidon)
        p.style = android.graphics.Paint.Style.FILL
        p.shader = android.graphics.LinearGradient(0f, r.top, 0f, r.bottom, sh(0xFF3A3B3E.toInt()), sh(0xFF151618.toInt()), android.graphics.Shader.TileMode.CLAMP)
        c.drawRoundRect(r, H * 0.05f, H * 0.05f, p)
        p.shader = fr.motorsim.ui.material.Materials.shader(fr.motorsim.ui.material.Materials.Kind.PLASTIC_GRAIN, H / 200f, 0f, 0)
        p.alpha = (90 * amb).toInt(); c.drawRoundRect(r, H * 0.05f, H * 0.05f, p); p.alpha = 255; p.shader = null
        // guidon : tube cintré peint noir
        val bar = android.graphics.Path().apply {
            moveTo(X(0.08f), Y(0.78f)); cubicTo(X(0.5f), Y(0.5f), X(0.9f), Y(0.42f), X(1.3f), Y(0.42f))
            cubicTo(X(1.7f), Y(0.42f), X(2.1f), Y(0.5f), X(2.52f), Y(0.78f))
        }
        p.style = android.graphics.Paint.Style.STROKE; p.strokeCap = android.graphics.Paint.Cap.ROUND
        p.color = 0; p.strokeWidth = H * 0.085f; p.setShadowLayer(H * 0.03f, 0f, H * 0.05f, 0xB0000000.toInt()); c.drawPath(bar, p); p.clearShadowLayer()
        p.color = sh(0xFF0E0E10.toInt()); c.drawPath(bar, p)
        p.strokeWidth = H * 0.02f; p.color = sh(0x40FFFFFF, amb); p.color = android.graphics.Color.argb((70 * amb).toInt(), 255, 255, 255)
        c.save(); c.translate(0f, -H * 0.022f); c.drawPath(bar, p); c.restore()
        // poignées caoutchouc
        p.strokeWidth = H * 0.11f; p.color = sh(0xFF1E1E20.toInt())
        c.drawLine(X(0.1f), Y(0.76f), X(0.36f), Y(0.62f), p); c.drawLine(X(2.5f), Y(0.76f), X(2.24f), Y(0.62f), p)
        p.strokeWidth = H * 0.006f; p.color = sh(0xFF050505.toInt())
        for (k in 0..6) { val t = k / 6f
            c.drawLine(X(0.12f + 0.22f * t) - H * 0.03f, Y(0.75f - 0.12f * t) - H * 0.04f, X(0.12f + 0.22f * t) + H * 0.03f, Y(0.75f - 0.12f * t) + H * 0.04f, p)
            c.drawLine(X(2.48f - 0.22f * t) - H * 0.03f, Y(0.75f - 0.12f * t) + H * 0.04f, X(2.48f - 0.22f * t) + H * 0.03f, Y(0.75f - 0.12f * t) - H * 0.04f, p) }
        // leviers de frein (alliage) et levier de décompresseur à gauche
        p.strokeWidth = H * 0.025f
        p.shader = android.graphics.LinearGradient(0f, Y(0.5f), 0f, Y(0.9f), sh(0xFFD8DADD.toInt()), sh(0xFF5A5C60.toInt()), android.graphics.Shader.TileMode.CLAMP)
        c.drawLine(X(0.42f), Y(0.6f), X(0.2f), Y(0.92f), p); c.drawLine(X(2.18f), Y(0.6f), X(2.4f), Y(0.92f), p)
        p.strokeWidth = H * 0.016f; c.drawLine(X(0.55f), Y(0.53f), X(0.42f), Y(0.36f), p); p.shader = null
        p.style = android.graphics.Paint.Style.FILL; p.color = sh(0xFF101012.toInt()); c.drawCircle(X(0.42f), Y(0.36f), H * 0.025f, p)
        // phare noir au centre
        val lx = X(1.3f); val ly = Y(0.6f); val lr = H * 0.2f
        p.color = 0; p.setShadowLayer(H * 0.03f, 0f, H * 0.04f, 0xC0000000.toInt()); c.drawCircle(lx, ly, lr, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        p.shader = android.graphics.RadialGradient(lx - lr * 0.3f, ly - lr * 0.4f, lr * 1.4f, sh(0xFF3A3B40.toInt()), sh(0xFF060607.toInt()), android.graphics.Shader.TileMode.CLAMP)
        c.drawCircle(lx, ly, lr, p); p.shader = null
        val lampOn = s.running
        p.color = if (lampOn) 0xFFFFE9B0.toInt() else sh(0xFF2A2B2E.toInt())
        if (lampOn) p.setShadowLayer(H * 0.06f, 0f, 0f, 0xC0FFE0A0.toInt())
        c.drawOval(RectF(lx - lr * 0.55f, ly + lr * 0.25f, lx + lr * 0.55f, ly + lr * 0.75f), p); p.clearShadowLayer()
        p.color = android.graphics.Color.argb((120 * amb).toInt(), 255, 255, 255); c.drawOval(RectF(lx - lr * 0.5f, ly - lr * 0.55f, lx - lr * 0.1f, ly - lr * 0.4f), p)
        p.color = sh(0xFF7A7C82.toInt()); p.textAlign = android.graphics.Paint.Align.CENTER; p.textSize = H * 0.05f; p.typeface = Fonts.dinCond
        c.drawText("Aucun instrument d'origine : guidon, phare, décompresseur", r.centerX(), r.top + H * 0.12f, p)
    }
}
