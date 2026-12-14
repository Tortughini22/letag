package fr.motorsim.sim

import fr.motorsim.model.AxisCond
import fr.motorsim.model.DriveModes
import fr.motorsim.model.DriveProfile
import fr.motorsim.model.ModeOption

/**
 * État des commandes de mode d'un véhicule (positions de chaque axe) et profil effectif qui en découle.
 * Règles réelles reproduites, quand elles sont décrites dans les données :
 * positions dépendantes d'un autre axe (S6 de la M5 seulement DSC OFF, repli en S5 au rallumage du DSC),
 * appui long (DSC OFF, ESP OFF), sélection à l'arrêt seulement (Bugatti TOP SPEED),
 * remise à zéro au démarrage (programme 3, P400, DSC ON), mémoire séparée D/S (Drivelogic).
 */
class ModeState(val dm: DriveModes) {
    val axes = dm.axes
    private val idx = IntArray(axes.size) { axes[it].defaultIdx }
    private val idxM = IntArray(axes.size) { axes[it].defaultManualIdx }
    var manual = false
        set(v) { if (field != v) { field = v; enforce(); recompute() } }
    var profile: DriveProfile = dm.base.copy()
        private set
    /** Compteur de changements (l'interface redessine quand il bouge). */
    var version = 0
        private set
    val mainAxis = axes.indexOfFirst { it.control == "main" }

    init { enforce(); recompute() }

    fun cur(a: Int): Int = if (manual && axes[a].manualOptions != null) idxM[a] else idx[a]
    private fun setCur(a: Int, v: Int) { if (manual && axes[a].manualOptions != null) idxM[a] = v else idx[a] = v }
    fun option(a: Int): ModeOption = axes[a].list(manual)[cur(a).coerceIn(0, axes[a].list(manual).size - 1)]
    fun index(id: String): Int = axes.indexOfFirst { it.id == id }.let { if (it < 0) -1 else cur(it) }

    private fun ok(c: AxisCond?): Boolean {
        if (c == null) return true
        val i = axes.indexOfFirst { it.id == c.axis }
        return i < 0 || cur(i) in c.indices
    }
    fun visible(a: Int) = ok(axes[a].visibleIf)

    /** Libellé affiché (avec substitution au-delà d'une vitesse : EB → AUTOBAHN). */
    fun label(a: Int, speedKmh: Float): String {
        val o = option(a)
        return if (o.aboveKmh > 0f && speedKmh > o.aboveKmh && o.aboveName.isNotEmpty()) o.aboveName else o.name
    }

    /**
     * Action sur la commande d'un axe. [dir] = +1 (position suivante) / -1 (précédente) ; [long] = appui long.
     * Retourne un message d'explication du refus, ou null si la position a changé.
     */
    fun press(a: Int, dir: Int, long: Boolean, speedKmh: Float): String? {
        if (a !in axes.indices || !visible(a)) return "—"
        val list = axes[a].list(manual)
        val c = cur(a)
        if (list[c].longPress) { setCur(a, 0); changed(); return null } // tout appui depuis « OFF » rallume
        val target: Int = if (long) {
            list.indexOfFirst { it.longPress }.takeIf { it >= 0 } ?: return "Appui long sans effet"
        } else {
            var t = -1; var k = c
            for (n in 1 until list.size) {
                k = (k + dir + list.size) % list.size
                val o = list[k]
                if (o.longPress) continue
                if (!ok(o.requires)) continue
                if (o.needsStop && speedKmh > 1f) continue
                t = k; break
            }
            if (t < 0) return "Aucune autre position disponible"
            t
        }
        val o = list[target]
        if (!ok(o.requires)) return "${o.name} indisponible dans la configuration actuelle"
        if (o.needsStop && speedKmh > 1f) return "${o.name} : uniquement à l'arrêt"
        setCur(a, target)
        // position liée sur un autre axe (Speed Key tournée → TOP SPEED), si elle est permise maintenant
        o.selects?.let { sel ->
            val b = axes.indexOfFirst { it.id == sel.axis }
            val t = sel.indices.firstOrNull()
            if (b >= 0 && t != null) {
                setCur(b, t)
                val ob = option(b)
                if (!ok(ob.requires) || (ob.needsStop && speedKmh > 1f)) { setCur(b, ob.fallback); changed(); return "${ob.name} : uniquement à l'arrêt" }
            }
        }
        changed(); return null
    }

    /** Positions qui ne sont plus permises (S6 quand le DSC est rallumé) → position de repli. */
    private fun enforce() {
        repeat(3) {
            for (a in axes.indices) {
                val o = option(a)
                if (!ok(o.requires)) setCur(a, o.fallback)
            }
        }
    }

    private fun changed() { enforce(); recompute() }

    fun onEngineStart() {
        var any = false
        for (a in axes.indices) if (axes[a].resetAtStart) { idx[a] = axes[a].defaultIdx; idxM[a] = axes[a].defaultManualIdx; any = true }
        if (any) changed()
    }

    private fun recompute() {
        val p = dm.base.copy()
        for (a in axes.indices) if (visible(a)) p.apply(option(a).over)
        profile = p
        version++
    }

    /** « DSC MDM », mais « ESC OFF » plutôt que « ESC ESC OFF » quand la position porte déjà le nom de la commande. */
    fun titled(a: Int, speedKmh: Float): String {
        val l = label(a, speedKmh); val n = axes[a].name
        return if (l.startsWith(n)) l else "$n  $l"
    }

    /** Résumé des axes secondaires pour le combiné (ex. « P500 · MDM »). */
    fun summary(speedKmh: Float): String =
        axes.indices.filter { it != mainAxis && visible(it) && label(it, speedKmh).isNotEmpty() }.joinToString(" · ") { label(it, speedKmh) }
}
