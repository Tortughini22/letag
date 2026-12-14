package fr.motorsim.model

import kotlin.math.PI

enum class Fuel { PETROL, DIESEL, ROTARY }
/** MCT : automatique épicycloïdale à embrayage de démarrage humide (AMG SPEEDSHIFT MCT), sans convertisseur. */
enum class TransType { MANUAL, DCT, AMT, AUTO, MCT }
enum class Drive { FWD, RWD, AWD }

/** Caractéristiques moteur. Les couples sont en N·m, les régimes en tr/min. */
class EngineSpec(
    val name: String,
    val code: String,
    val layout: String,           // "V10", "L4", "VR6", "Wankel 2 rotors"…
    val cylinders: Int,
    val displacementCc: Int,
    val fuel: Fuel,
    val aspiration: String,       // "atmosphérique", "turbo", "biturbo", "quadri-turbo"
    val powerHp: Int, val powerRpm: Int,
    val torqueNm: Int, val torqueRpm: Int,
    val idleRpm: Float,
    val coldIdleRpm: Float,
    val limiterRpm: Float,
    val redlineRpm: Float,
    val limiterHysteresis: Float,  // tr/min : rebond du rupteur
    val curveRpm: FloatArray,      // courbe de couple pleine charge (pleine pression de suralimentation)
    val curveNm: FloatArray,
    val inertia: Float,            // kg·m² (vilebrequin + volant moteur + embrayage)
    val friction0: Float,          // N·m
    val frictionK: Float,          // N·m par 1000 tr/min
    val frictionQ: Float,          // N·m par (1000 tr/min)²
    val pumping: Float,            // N·m de frein moteur supplémentaire pied levé à 3000 tr/min
    val throttleLag: Float,        // s
    val turbo: Boolean,
    val boostLag: Float,           // s (constante de temps de montée en pression à 3000 tr/min)
    val boostOnsetRpm: Float,
    val naFraction: Float,         // fraction du couple disponible sans pression
    val stallRpm: Float,
    val idleAuthority: Float,      // couple max du régulateur de ralenti (fraction du couple max)
    val starterRpm: Float,
    val crankTimeWarm: Float,      // s de lancement nécessaires à chaud
    val crankTimeCold: Float,
    val glowPlugSec: Float,        // préchauffage diesel (0 = aucun)
) {
    fun fullTorque(rpm: Float): Float {
        val n = curveRpm.size
        if (rpm <= curveRpm[0]) return curveNm[0] * (rpm / curveRpm[0]).coerceIn(0f, 1f).let { 0.55f + 0.45f * it }
        if (rpm >= curveRpm[n - 1]) {
            // au-delà du dernier point : chute rapide (respiration)
            val over = (rpm - curveRpm[n - 1]) / 1000f
            return (curveNm[n - 1] * (1f - 0.6f * over)).coerceAtLeast(0f)
        }
        var k = 1
        while (curveRpm[k] < rpm) k++
        val t = (rpm - curveRpm[k - 1]) / (curveRpm[k] - curveRpm[k - 1])
        // interpolation cosinus pour une courbe lisse
        val tt = (1f - kotlin.math.cos(t * PI.toFloat())) * 0.5f
        return curveNm[k - 1] + (curveNm[k] - curveNm[k - 1]) * tt
    }
    /** Couple maxi de la courbe (calculé une fois : lu à chaque pas de simulation). */
    val maxCurveTorque: Float by lazy { curveNm.maxOrNull() ?: 100f }
}

/** Une position de levier dans la grille (x = couloir, y = -1 haut / +1 bas). */
class GatePos(val gear: Int, val x: Int, val y: Int)

class TransmissionSpec(
    val type: TransType,
    val name: String,
    val ratios: FloatArray,       // 1ère..nième
    val reverse: Float,
    val finalDrive: FloatArray,   // 1 valeur, ou 1 par rapport (boîtes à double pont)
    val drive: Drive,
    val clutchTorque: Float,      // capacité max de l'embrayage (N·m)
    val bitePoint: Float,         // 0..1 course de pédale relâchée où l'embrayage commence à mordre
    val biteWidth: Float,
    val gates: List<GatePos>,     // grille du levier (manuelle)
    val reverseLockout: String,   // "none", "lift" (bague), "push" (enfoncer)
    val shiftMs: FloatArray,      // temps de passage par mode (auto/robot) [confort, sport, course]
    val cutMs: FloatArray,        // coupure de couple par mode
    val modes: List<String>,      // modes de conduite réellement présents (ex. STRADA, SPORT, CORSA)
    val hasManualMode: Boolean,
    val selector: String,         // style du sélecteur
    val tcStallRpm: Float,        // convertisseur (boîte auto)
    val tcStallRatio: Float,
    /** Modes de conduite / de boîte réels du véhicule (axes indépendants). */
    val driveModes: DriveModes,
    /** Caractère de la boîte pilotée (rampage, coupures, kickdown, froid…). */
    val logic: GearLogic,
) {
    val gears: Int get() = ratios.size
    fun final(gear: Int): Float = if (finalDrive.size == 1 || gear <= 0) finalDrive[0] else finalDrive[(gear - 1).coerceAtMost(finalDrive.size - 1)]
    fun ratio(gear: Int): Float = when {
        gear > 0 -> ratios[gear - 1] * final(gear)
        gear < 0 -> -reverse * final(1)
        else -> 0f
    }
}

class ChassisSpec(
    val massKg: Float,            // masse en ordre de marche + conducteur
    val cd: Float,
    val frontalArea: Float,
    val crr: Float,
    val tyre: String,             // dimension des pneus moteurs
    val tyreRadius: Float,        // m
    val wheelInertia: Float,      // kg·m² cumulés (roues + transmission)
    val brakeDecel: Float,        // décélération max en g
    val driveLoad: Float,         // fraction de la masse sur les roues motrices
    val mu: Float,                // adhérence
    val topSpeedKmh: Int,
    val zeroTo100: Float,
    val speedLimiterKmh: Float,   // limiteur électronique (0 = aucun)
)

/** Paramètres de synthèse sonore (voir audio/EngineSynth). */
class SoundSpec(
    val cycleDeg: Float,          // 720 (4 temps), 360 (rotatif : par tour d'arbre excentrique)
    val firingAngles: FloatArray, // angles de combustion dans le cycle
    val banks: String,            // 'L'/'R' par évènement (sortie d'échappement)
    val delaysMs: FloatArray,     // retards d'arrivée des impulsions (collecteurs de longueurs inégales)
    val cylGains: FloatArray,
    val pulseWidthDeg: Float,
    val pipeLenL: Float, val pipeLenR: Float, val pipeFeedback: Float,
    val formants: List<FloatArray>, // [fréquence Hz, Q, gain dB]
    val brightness: Float,        // 0..1
    val bass: Float,
    val roughness: Float,
    val intake: Float,
    val mech: Float,
    val turboWhistle: Float,
    val turboFreqLo: Float, val turboFreqHi: Float,
    val bov: String,              // none | recirc | atmo
    val diesel: Float,
    val pops: Float,
    val shiftCrack: Float,
    val rotary: Boolean,
    val cabinBoomHz: Float,
    val starterHz: Float,
    val gearWhine: Float,
    val volume: Float,
    val vtecRpm: Float,           // bascule de came (Honda VTEC) : timbre plus agressif au-delà (0 = aucune)
    val sampleSet: String,        // dossier d'échantillons optionnel ("" = synthèse)
)

class UiSpec(
    val cluster: String,          // identifiant du rendu de combiné
    val clusterParams: JObj,
    val pedals: JObj,
    val shifter: JObj,
    val ignition: String,         // key | button | flap
    val handbrake: String,        // lever | epb
    val accent: Int,
)

class VehicleSpec(
    val id: String,
    val brand: String,
    val model: String,
    val version: String,
    val years: String,
    val category: String,
    val engine: EngineSpec,
    val trans: TransmissionSpec,
    val chassis: ChassisSpec,
    val sound: SoundSpec,
    val ui: UiSpec,
    val photo: String,            // chemin d'asset ("" si aucune)
    val photoCredit: String,
    val sources: List<String>,
    val notes: String,            // fiabilité des données, approximations
) {
    val displayName get() = "$brand $model"
}
