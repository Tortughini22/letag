package fr.motorsim.model

/**
 * Caractère propre à une boîte pilotée (`transmission.logic` dans vehicle.json) : ce qui distingue une ISR
 * Lamborghini, une SMG BMW, une PDK Porsche, une S tronic Audi ou une MCT Mercedes au-delà des temps de passage
 * décrits par les modes. Chaque valeur a un défaut selon la technologie (robotisée, double embrayage, MCT) ; le
 * fichier du véhicule ne précise que ce qui diffère. Voir le README pour ce qui est documenté et ce qui est supposé.
 */
class GearLogic(
    /** Famille : isr, smg, asg, softouch, pdk, stronic, dsg, getrag, ldf, mct… (affichage diagnostic, sons). */
    val family: String,
    /** Nom technique affiché en diagnostic. */
    val label: String,
    /** Train épicycloïdal (MCT) : tout rapport est accessible directement, sans demi-boîte à préparer. */
    val planetary: Boolean,
    /** Rampage frein relâché (fraction du couple de rampage nominal) ; 0 = la voiture reste immobile. */
    val creep: Float,
    /** Coupure pendant un passage montant : "clutch" (embrayage ouvert, coupure totale), "overlap" (transfert
     *  entre deux embrayages, couple réduit), "ignition" (coupure d'allumage brève, MCT en S+ et M). */
    val cut: String,
    /** Intensité du « coup de tête » au réembrayage d'une robotisée (0 = aucun, 1 = très marqué). */
    val jolt: Float,
    /** Double embrayage, rapport visé sur le même arbre que le rapport engagé : "via" (passage par un rapport
     *  de l'autre arbre, sans rupture de couple), "open" (embrayage ouvert le temps de changer de pignon),
     *  "auto" (via sous charge, open pied levé). */
    val sameShaft: String,
    /** Nombre maximal de rapports descendus en un seul passage au kickdown (1 = cran par cran). */
    val kickdownSkip: Int,
    /** Course de pédale déclenchant le kickdown (point dur). */
    val kickdownPedal: Float,
    /** Relèvement des régimes de passage moteur froid (stratégie de chauffe du catalyseur), fraction. */
    val coldShiftRpm: Float,
    /** Allongement des passages à froid (huile hydraulique / embrayages froids), fraction. */
    val coldShiftSlow: Float,
    /** Régime visé par les rétrogradages au freinage dans les programmes sportifs (fraction du régime maxi). */
    val brakeDownRpm: Float,
    /** Kickdown autorisé en mode manuel (rétrogradage forcé pédale au plancher). */
    val manualKickdown: Boolean,
    /** Passage montant automatique au rupteur en mode manuel quand le mode ne précise rien. */
    val manualUpAtLimiter: Boolean,
    /** Fermeture de l'embrayage au départ arrêté : 1 = progressive (double embrayage, MCT), >1 = plus sèche. */
    val launchBite: Float,
    /** Exposant de la loi de passage selon la pédale : >1 = passages tôt à mi-pédale, tardifs seulement à fond. */
    val shiftMapExp: Float,
    /** Durée de synchronisation de l'arbre libre (double embrayage), ms. */
    val preselectMs: Float,
) {
    companion object {
        fun parse(o: JObj, type: TransType, shifter: JObj): GearLogic {
            val dct = type == TransType.DCT; val amt = type == TransType.AMT; val mct = type == TransType.MCT
            return GearLogic(
                family = o.str("family", when (type) { TransType.DCT -> "dct"; TransType.AMT -> "amt"; TransType.MCT -> "mct"; TransType.AUTO -> "auto"; else -> "manual" }),
                label = o.str("label", ""),
                planetary = o.bool("planetary", mct),
                creep = o.f("creep", if (amt) 0f else 1f),
                cut = o.str("cut", if (amt) "clutch" else if (mct) "ignition" else "overlap"),
                jolt = o.f("jolt", if (amt) 0.6f else 0.1f),
                sameShaft = o.str("sameShaft", "auto"),
                kickdownSkip = o.int("kickdownSkip", if (amt) 1 else 3),
                kickdownPedal = o.f("kickdownPedal", 0.92f),
                coldShiftRpm = o.f("coldShiftRpm", 0.15f),
                coldShiftSlow = o.f("coldShiftSlow", if (amt) 0.35f else 0.15f),
                brakeDownRpm = o.f("brakeDownRpm", 0.45f),
                manualKickdown = o.bool("manualKickdown", false),
                manualUpAtLimiter = o.bool("manualUpAtLimiter", true),
                launchBite = o.f("launchBite", if (amt) 1.8f else 1f),
                shiftMapExp = o.f("shiftMapExp", 1.4f),
                preselectMs = o.f("preselectMs", shifter.f("preselectMs", if (dct) 180f else 0f)),
            )
        }
    }
}
