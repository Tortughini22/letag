package fr.motorsim.model

/**
 * Modes de conduite et de boîte, décrits par les données (vehicle.json → transmission.driveModes).
 *
 * Un véhicule a un ou plusieurs AXES indépendants, comme sur la vraie voiture :
 *  - BMW M5 E60 : programme Drivelogic (D1–D5 en automatique, S1–S6 en séquentiel), bouton POWER (P400/P500), DSC (ON/MDM/OFF) ;
 *  - Ferrari : manettino (+ bouton AUTO, géré par la boîte) ;
 *  - Lexus LFA : molette de mode + sélecteur de vitesse de passage 1–7 ;
 *  - Renault Mégane III RS : bouton ESP (appui court = Sport, appui long = ESP off).
 * Chaque position d'un axe surcharge une partie du [DriveProfile] ; le profil effectif est la fusion
 * des positions actives, dans l'ordre des axes.
 */
class DriveProfile(
    var shiftMs: Float = 200f,
    var cutMs: Float = 100f,
    /** 0 = stratégie de passage économique (passages tôt), 1 = sportive (passages hauts, rétrogradages anticipés). */
    var aggr: Float = 0f,
    /** Dureté de l'enclenchement (à-coup ressenti) 0..1. */
    var kick: Float = 0.3f,
    /** "" = libre, "auto" = repasse en automatique en entrant dans le mode, "force" = manuel imposé. */
    var manual: String = "",
    /** En manuel, la boîte passe-t-elle seule le rapport supérieur au rupteur ? */
    var autoUpAtLimiter: Boolean = true,
    /** Cartographie de pédale : exposant (>1 progressive, <1 incisive). */
    var throttleExp: Float = 1f,
    /** Puissance plafonnée (ch, 0 = aucune) : BMW P400. */
    var powerCapHp: Float = 0f,
    /** Antipatinage : patinage toléré (fraction de glissement des roues motrices) avant intervention ; 0 = désactivé. */
    var tcSlip: Float = 0.06f,
    /** Contrôle de stabilité désactivé (voyant fixe). */
    var escOff: Boolean = false,
    /** Launch control disponible dans ce profil. */
    var launch: Boolean = false,
    /** Une position d'un autre axe interdit le launch control (ex. ESC ON sur l'Audi). */
    var launchBlock: Boolean = false,
    /** Le launch control exige le mode manuel (Ferrari). */
    var launchManual: Boolean = false,
    var launchRpm: Float = 0f,
    /** Rapport de départ arrêté (BMW D1, Mercedes C : 2e). */
    var startGear: Int = 1,
    /** Garde le rapport au lever de pied (modes sportifs). */
    var holdOnLift: Boolean = false,
    /** Intensité du coup de gaz au rétrogradage. */
    var blip: Float = 1f,
    /** Ouverture de la valve d'échappement 0..1 (-1 = selon la charge). */
    var exhaust: Float = -1f,
    /** Vitesse maxi électronique propre au mode (km/h, 0 = celle du véhicule). */
    var vmaxKmh: Float = 0f,
    /** Couple de rampage (fraction du rampage nominal). */
    var creep: Float = 1f,
    /** Roue libre au lever de pied (embrayages ouverts, moteur au ralenti) : Porsche PDK en Normal. */
    var coast: Boolean = false,
    /** Pétarades à la décélération et claquement au passage (multiplicateur du réglage sonore du véhicule). */
    var crackle: Float = 1f,
    /** Pontage du convertisseur dès ce rapport (boîte automatique). */
    var lockupGear: Int = 3,
) {
    fun copy() = DriveProfile(shiftMs, cutMs, aggr, kick, manual, autoUpAtLimiter, throttleExp, powerCapHp, tcSlip, escOff,
        launch, launchBlock, launchManual, launchRpm, startGear, holdOnLift, blip, exhaust, vmaxKmh, creep, coast, crackle, lockupGear)

    fun apply(o: JObj) {
        if (o.has("shiftMs")) shiftMs = o.f("shiftMs")
        if (o.has("cutMs")) cutMs = o.f("cutMs")
        if (o.has("aggr")) aggr = o.f("aggr")
        if (o.has("kick")) kick = o.f("kick")
        if (o.has("manual")) manual = o.str("manual")
        if (o.has("autoUpAtLimiter")) autoUpAtLimiter = o.bool("autoUpAtLimiter")
        if (o.has("throttleExp")) throttleExp = o.f("throttleExp")
        if (o.has("powerCapHp")) powerCapHp = o.f("powerCapHp")
        if (o.has("tc")) tcSlip = o.f("tc") / 100f   // en % dans le JSON
        if (o.has("escOff")) escOff = o.bool("escOff")
        if (o.has("launch")) launch = o.bool("launch")
        if (o.has("launchBlock")) launchBlock = o.bool("launchBlock")
        if (o.has("launchManual")) launchManual = o.bool("launchManual")
        if (o.has("launchRpm")) launchRpm = o.f("launchRpm")
        if (o.has("startGear")) startGear = o.int("startGear")
        if (o.has("holdOnLift")) holdOnLift = o.bool("holdOnLift")
        if (o.has("blip")) blip = o.f("blip")
        if (o.has("exhaust")) exhaust = o.f("exhaust")
        if (o.has("vmax")) vmaxKmh = o.f("vmax")
        if (o.has("creep")) creep = o.f("creep")
        if (o.has("coast")) coast = o.bool("coast")
        if (o.has("crackle")) crackle = o.f("crackle")
        if (o.has("lockupGear")) lockupGear = o.int("lockupGear")
    }
}

/** Condition sur la position d'un autre axe. */
class AxisCond(val axis: String, val indices: List<Int>)

class ModeOption(
    val name: String,
    /** Explication affichée brièvement au changement (ce que fait réellement le mode). */
    val info: String,
    val over: JObj,
    /** Position accessible seulement si une condition est remplie (ex. S6 de la M5 : DSC OFF). */
    val requires: AxisCond?,
    /** Position de repli quand la condition cesse d'être remplie. */
    val fallback: Int,
    /** Sélection possible seulement à l'arrêt (Bugatti TOP SPEED). */
    val needsStop: Boolean,
    /** Position atteinte par un appui long (DSC OFF, ESP OFF). */
    val longPress: Boolean,
    /** Libellé substitué au-delà d'une vitesse (Bugatti EB → AUTOBAHN au-delà de 180 km/h). */
    val aboveKmh: Float, val aboveName: String,
    /** En atteignant cette position, sélectionne aussi une position d'un autre axe (Speed Key tournée → TOP SPEED). */
    val selects: AxisCond? = null,
)

class ModeAxis(
    val id: String,
    val name: String,
    val options: List<ModeOption>,
    /** Positions utilisées en mode manuel (BMW SMG : S1–S6), null = les mêmes. */
    val manualOptions: List<ModeOption>?,
    val defaultIdx: Int,
    val defaultManualIdx: Int,
    /** Revient à la position par défaut à chaque démarrage (BMW : programme 3, P400, DSC ON). */
    val resetAtStart: Boolean,
    /** L'axe n'existe que si un autre axe est dans une position donnée (Lamborghini EGO). */
    val visibleIf: AxisCond?,
    /** Commande physique : "main" (bouton MODE de la console / clapet), "button" (bande de commandes), "key" (clé dédiée, hors bande). */
    val control: String,
) {
    fun list(manual: Boolean) = if (manual && manualOptions != null) manualOptions else options
}

class DriveModes(val axes: List<ModeAxis>, val base: DriveProfile) {
    fun axis(id: String) = axes.indexOfFirst { it.id == id }

    companion object {
        private fun opt(o: JObj) = ModeOption(
            name = o.str("name"), info = o.str("info"), over = o,
            requires = if (o.has("requires")) o.obj("requires").let { r -> AxisCond(r.str("axis"), r.list("in").map { (it as Number).toInt() }) } else null,
            fallback = o.int("fallback", 0), needsStop = o.bool("needsStop", false), longPress = o.bool("long", false),
            aboveKmh = o.f("aboveKmh", 0f), aboveName = o.str("aboveName"),
            selects = if (o.has("selects")) o.obj("selects").let { r -> AxisCond(r.str("axis"), r.list("in").map { (it as Number).toInt() }) } else null,
        )

        /**
         * Lit transmission.driveModes ; sans cette clé, reconstruit l'ancien modèle (liste "modes" + shiftMs/cutMs par mode
         * + forceManualModes) pour rester compatible avec les véhicules non décrits finement.
         */
        fun parse(t: JObj, shifter: JObj, type: TransType, modes: List<String>, shiftMs: FloatArray, cutMs: FloatArray): DriveModes {
            val base = DriveProfile(shiftMs = shiftMs.first(), cutMs = cutMs.first(), launchRpm = shifter.f("launchRpm", 3000f))
            if (type == TransType.MANUAL) { base.autoUpAtLimiter = false; base.tcSlip = if (t.bool("asr", false)) 0.06f else 0f }
            val dm = t.obj("driveModes")
            if (dm.has("axes")) {
                base.apply(dm.obj("base"))
                val axes = dm.objs("axes").map { a ->
                    ModeAxis(
                        id = a.str("id"), name = a.str("name"), options = a.objs("options").map(::opt),
                        manualOptions = if (a.has("manualOptions")) a.objs("manualOptions").map(::opt) else null,
                        defaultIdx = a.int("default", 0), defaultManualIdx = a.int("defaultManual", a.int("default", 0)),
                        resetAtStart = a.bool("resetAtStart", false),
                        visibleIf = if (a.has("visibleIf")) a.obj("visibleIf").let { r -> AxisCond(r.str("axis"), r.list("in").map { (it as Number).toInt() }) } else null,
                        control = a.str("control", "button"),
                    )
                }
                return DriveModes(axes, base)
            }
            if (modes.size <= 1) return DriveModes(emptyList(), base)
            val forced = shifter.list("forceManualModes").map { (it as Number).toInt() }
            val n = modes.size
            val options = modes.mapIndexed { i, name ->
                val m = HashMap<String, Any?>()
                m["name"] = name
                m["shiftMs"] = shiftMs[minOf(i, shiftMs.size - 1)].toDouble()
                m["cutMs"] = cutMs[minOf(i, cutMs.size - 1)].toDouble()
                m["aggr"] = i.toDouble() / maxOf(1, n - 1)
                if (i in forced) m["manual"] = "force"
                opt(JObj(m))
            }
            return DriveModes(listOf(ModeAxis("mode", "MODE", options, null, 0, 0, false, null, "main")), base)
        }
    }
}
