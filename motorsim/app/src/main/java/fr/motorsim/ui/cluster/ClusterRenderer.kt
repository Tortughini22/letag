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
        fun create(spec: VehicleSpec): ClusterRenderer = when (spec.ui.cluster) {
            "golf4" -> Golf4Cluster(spec)
            "peugeot208" -> Peugeot208Cluster(spec)
            "huracan" -> HuracanCluster(spec)
            "aventador" -> AventadorCluster(spec)
            "lfa" -> LfaCluster(spec)
            "digital" -> GenericDigitalCluster(spec)
            "none" -> NoCluster(spec)
            else -> AnalogCluster(spec)
        }
    }
}

/**
 * Véhicule sans aucun instrument d'origine (VéloSoleX) : on n'invente pas de compteur.
 * Affiche seulement un cadre sombre et une mention.
 */
class NoCluster(spec: VehicleSpec) : ClusterRenderer(spec) {
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        p.style = android.graphics.Paint.Style.FILL; p.color = 0xFF0A0A0B.toInt()
        c.drawRoundRect(r, r.height() * 0.05f, r.height() * 0.05f, p)
        p.color = 0xFF55565C.toInt(); p.textAlign = android.graphics.Paint.Align.CENTER; p.textSize = r.height() * 0.06f
        c.drawText("Aucun instrument d'origine sur ce véhicule", r.centerX(), r.centerY(), p)
        // seul témoin plausible : le moteur tourne
        p.color = if (s.running) 0xFF39D353.toInt() else 0xFF222428.toInt()
        c.drawCircle(r.centerX(), r.centerY() + r.height() * 0.15f, r.height() * 0.025f, p)
    }
}
