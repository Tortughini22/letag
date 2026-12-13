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
            "digital" -> GenericDigitalCluster(spec)
            else -> AnalogCluster(spec)
        }
    }
}
