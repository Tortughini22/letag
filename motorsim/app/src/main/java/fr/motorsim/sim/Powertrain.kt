package fr.motorsim.sim

import fr.motorsim.model.Drive
import fr.motorsim.model.Fuel
import fr.motorsim.model.VehicleSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

const val RPM2RAD = (2.0 * PI / 60.0).toFloat()
const val G = 9.81f

/**
 * Modèle physique de la chaîne de traction :
 * moteur (inertie, courbe de couple, frottements, pompage, turbo, ralenti régulé, démarreur, rupteur)
 * ↔ embrayage (couple transmissible limité, patinage, verrouillage) ou convertisseur de couple
 * ↔ boîte + pont ↔ véhicule (masse, aéro, roulement, freins, limite d'adhérence).
 *
 * Le couplage embrayage/freins est résolu par impulsions bornées (Gauss-Seidel projeté) :
 * c'est exact pour un frottement sec et stable quel que soit le rapport engagé.
 */
class Powertrain(val v: VehicleSpec) {
    val e = v.engine
    val tr = v.trans
    val ch = v.chassis

    // --- état ---
    var omega = 0f              // rad/s moteur
    var crankDeg = 0f           // position vilebrequin (0..720)
    var speed = 0f              // m/s (+ marche avant)
    var gear = 0                // -1 = R, 0 = N, 1..n
    var running = false
    var ignition = false
    var cranking = false
    var crankTimer = 0f
    var throttleAct = 0f
    var effThrottle = 0f        // ouverture réelle (pédale + régulation de ralenti + talon-pointe)
    var boost = 0f
    var fuelCut = false
    var idleI = 0f
    var coolant = 20f
    var fuel = 0.62f
    var odometerKm = 0.0
    var tripKm = 0.0
    var glowRemaining = 0f
    var sinceStart = 99f
    var parkLock = false
    private var caught = false

    // --- commandes du contrôleur de boîte ---
    var clutchCap = 0f          // N·m transmissibles
    var torqueCut = 0f          // 0..1 réduction de couple (coupure d'allumage pendant un passage)
    var throttleOverride = -1f  // coup de gaz automatique au rétrogradage
    var tcActive = false        // convertisseur hydraulique actif (boîte auto)
    var lockup = false
    /** Profil du mode actif (cartographie de pédale, puissance, antipatinage, vitesse maxi). */
    var mode: fr.motorsim.model.DriveProfile = fr.motorsim.model.DriveProfile(tcSlip = 0f, autoUpAtLimiter = false)
    /** Limiteur de régime temporaire (launch control, protection frein + gaz), 0 = aucun. */
    var revCap = 0f

    // --- antipatinage ---
    /** Glissement des roues motrices (0..1) quand l'adhérence est la limite. */
    var wheelSlip = 0f
    var tcCut = 0f
    val tcIntervening: Boolean get() = tcCut > 0.04f

    // --- sorties ---
    var combustion = 0f         // N·m de combustion
    var load = 0f               // 0..1 intensité de combustion
    var clutchTorque = 0f
    var locked = false
    var slipRpm = 0f
    var accel = 0f              // m/s²
    var jerk = 0f
    private var lastAccel = 0f

    var listener: ((SimEvent, Float) -> Unit)? = null

    val rpm: Float get() = omega / RPM2RAD
    val speedKmh: Float get() = speed * 3.6f
    val wheelOmega: Float get() = speed / ch.tyreRadius
    val vehicleInertia: Float get() = ch.massKg * ch.tyreRadius * ch.tyreRadius + ch.wheelInertia
    val warm: Float get() = ((coolant - 20f) / 65f).coerceIn(0f, 1f)

    fun idleTarget(): Float {
        val base = e.coldIdleRpm + (e.idleRpm - e.coldIdleRpm) * warm
        val flare = if (sinceStart < 4f) (if (e.fuel == Fuel.DIESEL) 250f else 650f) * exp(-sinceStart / 0.9f) * (1.2f - 0.4f * warm) else 0f
        return base + flare
    }

    /** Report de charge longitudinal (h/L ≈ 0,2) : charge l'essieu arrière en accélération. */
    private fun loadTransfer(): Float =
        when (tr.drive) { Drive.RWD -> 0.2f; Drive.FWD -> -0.2f; else -> 0f } * (accel / G).coerceIn(-1f, 1.5f)

    private fun lossTorque(rpmv: Float, thr: Float): Float {
        val k = rpmv / 1000f
        val fr = e.friction0 + e.frictionK * k + e.frictionQ * k * k
        val pump = e.pumping * (k / 3f).coerceAtLeast(0f).pow(0.8f) * (1f - thr)
        val coldDrag = (1f - warm) * e.friction0 * 0.6f
        return fr + pump + coldDrag
    }

    /**
     * Remplissage en charge partielle : le débit d'air dépend de la section ouverte du papillon rapportée au débit que le
     * moteur aspire, proportionnel au régime. Une petite ouverture suffit à remplir presque les cylindres à bas régime ;
     * il en faut beaucoup plus à haut régime. Courbe exponentielle normalisée (1 → 1) dont la pente dépend du régime.
     */
    private fun partLoad(p: Float, rpmv: Float): Float {
        if (p <= 0f || p >= 1f) return p.coerceIn(0f, 1f)
        val a = (2.5f * (3000f / max(rpmv, 600f)).pow(0.8f)).coerceIn(0.8f, 4.5f)
        return (1f - exp(-a * p)) / (1f - exp(-a))
    }

    private var spinNow = 0f

    /**
     * Pneu : au-delà du pic d'adhérence (≈ 8–10 % de glissement), le coefficient décroît progressivement vers sa valeur
     * de glissement pur (≈ 80 % du pic, roues qui patinent franchement). C'est ce qui rend l'antipatinage utile : tenir le glissement près du pic donne plus de motricité.
     */
    private fun gripFactor(): Float {
        val x = ((wheelSlip - 0.12f) / 0.6f).coerceIn(0f, 1f)
        return 1f - 0.2f * x * x * (3f - 2f * x)
    }

    private val starterTorque: Float by lazy { lossTorque(e.starterRpm, 0f) * 1.35f / 0.25f }

    fun step(dt: Float, inp: SimInputs, canCrank: Boolean) {
        val rpm0 = rpm

        // ---------- accélérateur ----------
        // cartographie de pédale du mode (WET / P400 progressives, SPORT+ incisive)
        var ped = inp.throttle.coerceIn(0f, 1f).let { if (mode.throttleExp != 1f && it > 0f) it.pow(mode.throttleExp) else it }
        // limiteur de régime temporaire : launch control (régime de départ), protection d'embrayage
        if (revCap > 0f) ped *= ((revCap - rpm0) / 250f).coerceIn(0f, 1f)
        if (throttleOverride >= 0f) ped = max(ped, throttleOverride)
        throttleAct += (ped - throttleAct) * min(1f, dt / e.throttleLag)

        // ---------- régulation du ralenti ----------
        var thr = 0f
        if (running) {
            val err = idleTarget() - rpm0
            val kp = 0.0009f; val ki = 0.0016f
            // enrichissement au démarrage et à froid : la régulation dispose de plus de marge
            val auth = e.idleAuthority * (if (sinceStart < 1.2f) 2.2f else 1f) * (1f + 0.4f * (1f - warm))
            idleI = (idleI + err * ki * dt * 60f).coerceIn(0f, auth)
            val idleCmd = (idleI + err * kp).coerceIn(0f, auth * 1.4f)
            thr = max(partLoad(throttleAct, rpm0), idleCmd)
        }
        effThrottle = thr

        // ---------- turbo ----------
        if (e.turbo) {
            val rpmFac = ((rpm0 - e.boostOnsetRpm * 0.55f) / (e.boostOnsetRpm * 0.7f)).coerceIn(0f, 1f)
            val target = if (running && !fuelCut) thr.pow(0.8f) * rpmFac * (1f - torqueCut * 0.5f) else 0f
            val tau = e.boostLag * (3000f / max(rpm0, 900f)).pow(0.75f)
            val rate = if (target > boost) dt / tau else dt / 0.18f
            boost += (target - boost) * min(1f, rate)
        }
        val boostFac = if (e.turbo) e.naFraction + (1f - e.naFraction) * boost else 1f

        // ---------- combustion ----------
        val full = e.fullTorque(rpm0)
        // la courbe constructeur est un couple effectif (au vilebrequin) : la combustion fournit en plus
        // de quoi vaincre les frottements internes, si bien qu'à pleine charge le couple net = courbe.
        val fric = lossTorque(rpm0, 1f)
        // limiteur de vitesse électronique (250 km/h des allemandes, 180 km/h des japonaises JDM…)
        val vLim = if (mode.vmaxKmh > 0f) mode.vmaxKmh else ch.speedLimiterKmh
        val vmaxCut = if (vLim > 0f) ((speed * 3.6f - vLim + 2f) / 4f).coerceIn(0f, 1f) else 0f
        combustion = if (running && !fuelCut) thr.pow(1.1f) * (full * boostFac + fric) * (1f - torqueCut) * (1f - vmaxCut) * (1f - tcCut) else 0f
        // puissance plafonnée par le mode (BMW M5 : P400 à chaque démarrage)
        if (mode.powerCapHp > 0f && omega > 50f) combustion = min(combustion, mode.powerCapHp * 745.7f / omega + fric)
        load = if (full > 1f) (combustion / (full + fric)).coerceIn(0f, 1f) else 0f

        // ---------- démarreur ----------
        var tStart = 0f
        cranking = inp.starter && ignition && canCrank && !running
        if (cranking) {
            tStart = starterTorque * (1f - rpm0 / (e.starterRpm * 1.33f)).coerceAtLeast(0f)
            // compression des cylindres : ondulation du couple résistant
            val n = if (e.fuel == Fuel.ROTARY) 6f else e.cylinders.toFloat()
            tStart -= starterTorque * 0.22f * sin(crankDeg * PI.toFloat() / 180f * n / 2f)
        }

        // ---------- intégration moteur ----------
        val loss = lossTorque(rpm0, thr)
        val net = combustion + tStart - loss * sign(omega + 1e-3f)
        omega += net / e.inertia * dt
        if (omega < 0f) omega = 0f
        if (omega < 3f && combustion == 0f && tStart <= 0f) omega = max(0f, omega - 30f * dt)

        // ---------- véhicule : résistances ----------
        val iv = vehicleInertia
        var ww = wheelOmega
        val drag = 0.5f * 1.2f * ch.cd * ch.frontalArea * speed * speed
        val roll = if (abs(speed) > 0.05f) ch.crr * ch.massKg * G else 0f
        // pertes de la chaîne cinématique (engrenages, roulements, barbotage) : ≈ 8 % (2 roues motrices), 11 % (intégrale)
        val eta = if (tr.drive == Drive.AWD) 0.89f else 0.92f
        val drivelineLoss = (1f - eta) * abs(clutchTorque * tr.ratio(gear))
        val resist = (drag + roll) * ch.tyreRadius * dt + drivelineLoss * dt
        val dww = resist / iv
        ww = if (abs(ww) <= dww) 0f else ww - dww * sign(ww)

        // ---------- convertisseur hydraulique ----------
        val gr = tr.ratio(gear)
        if (tcActive && gr != 0f && !lockup) {
            val wt = gr * ww
            val sr = if (omega > 1f) wt / omega else 2f
            val c = e.maxCurveTorque * 0.95f / (tr.tcStallRpm * RPM2RAD).let { it * it }
            val f = if (sr <= 1f) ((1f - sr) / 0.4f).coerceIn(0f, 1f).pow(0.7f) else -((sr - 1f) / 0.4f).coerceIn(0f, 1f).pow(0.7f) * 0.6f
            val tp = c * omega * omega * f
            val trq = if (sr < 0.85f) tr.tcStallRatio - (tr.tcStallRatio - 1f) * (sr / 0.85f).coerceIn(0f, 1f) else 1f
            omega -= tp / e.inertia * dt
            if (omega < 0f) omega = 0f
            // couple aux roues limité par l'adhérence (au-delà : patinage, énergie dissipée)
            val tw = gr * tp * (if (tp > 0) trq else 1f)
            val twMax = ch.mu * gripFactor() * ch.massKg * G * (ch.driveLoad + loadTransfer()).coerceIn(0.3f, 1f) * ch.tyreRadius
            ww += tw.coerceIn(-twMax, twMax) / iv * dt
            spinNow = if (tw > twMax) ((tw - twMax) / twMax * 0.25f).coerceIn(0f, 1f) else 0f
            clutchTorque = tp
            slipRpm = (omega - wt) / RPM2RAD
            locked = false
        }

        // ---------- embrayage + freins (impulsions bornées) ----------
        val r = ch.tyreRadius
        val brakeT = (inp.brake.coerceIn(0f, 1f).pow(1.2f) * ch.brakeDecel * ch.massKg * G +
                (if (inp.handbrake) 0.32f * ch.massKg * G else 0f)) * r
        val brakeCap = if (parkLock && abs(speed) < 1.2f) 1e7f else brakeT
        val tractionT = ch.mu * gripFactor() * ch.massKg * G * (ch.driveLoad + loadTransfer()).coerceIn(0.3f, 1f) * r
        val useClutch = gr != 0f && (!tcActive || lockup)
        val capC = if (useClutch) min(clutchCap, tractionT / abs(gr)) else 0f
        var jc = 0f; var jb = 0f
        val mEff = if (useClutch) 1f / (1f / e.inertia + gr * gr / iv) else 0f
        for (it in 0 until 6) {
            if (useClutch && capC > 0f) {
                val s = omega - gr * ww
                val old = jc
                jc = (jc - s * mEff).coerceIn(-capC * dt, capC * dt)
                val d = jc - old
                omega += d / e.inertia
                ww -= gr * d / iv
            }
            if (brakeCap > 0f) {
                val old = jb
                jb = (jb - ww * iv).coerceIn(-brakeCap * dt, brakeCap * dt)
                ww += (jb - old) / iv
            }
        }
        if (useClutch) {
            clutchTorque = jc / dt
            locked = capC > 0f && abs(jc) < capC * dt * 0.995f
            slipRpm = (omega - gr * ww) / RPM2RAD
            // l'adhérence (et non l'embrayage) limite : le glissement est celui des roues motrices
            val tractionLimited = clutchCap > tractionT / abs(gr) * 1.001f
            spinNow = if (tractionLimited && !locked && slipRpm > 0f) (slipRpm * RPM2RAD / max(omega, 1f)).coerceIn(0f, 1f) else 0f
        } else if (!tcActive) spinNow = 0f else if (!tcActive || gr == 0f) {
            clutchTorque = 0f; locked = false; slipRpm = 0f
        }
        if (omega < 0f) omega = 0f
        omega = min(omega, e.limiterRpm * 1.45f * RPM2RAD)

        // ---------- antipatinage (ASR / F1-Trac / PTM…) ----------
        wheelSlip = spinNow
        val allow = mode.tcSlip
        // régulation intégrale : la coupure monte tant que le glissement dépasse la consigne du mode et se relâche
        // dès qu'il repasse dessous (≈0,2 s pour rendre tout le couple), ce qui tient les roues près du pic d'adhérence
        tcCut = if (allow > 0f && running && gear != 0) {
            val err = wheelSlip - allow
            (tcCut + dt * (if (err > 0f) 1.5f + 18f * err else -5f)).coerceIn(0f, 0.85f)
        } else max(0f, tcCut - dt * 5f)

        val newSpeed = ww * r
        val a = (newSpeed - speed) / dt
        accel += (a - accel) * min(1f, dt / 0.04f)
        jerk = (accel - lastAccel) / dt
        lastAccel = accel
        speed = newSpeed

        // ---------- vilebrequin ----------
        crankDeg += omega / RPM2RAD * 6f * dt
        if (crankDeg >= 720f) crankDeg -= 720f

        // ---------- rupteur ----------
        val rpmN = rpm
        if (running) {
            if (!fuelCut && rpmN > e.limiterRpm) { fuelCut = true; listener?.invoke(SimEvent.LIMITER, 1f) }
            else if (fuelCut && rpmN < e.limiterRpm - e.limiterHysteresis) fuelCut = false
        } else fuelCut = false

        // ---------- démarrage / calage ----------
        if (running) {
            sinceStart += dt
            if (!ignition) { running = false; listener?.invoke(SimEvent.ENGINE_OFF, 0f) }
            else {
                if (rpmN > e.stallRpm * 1.6f) caught = true
                // pendant le démarrage, le moteur a 0,8 s pour « prendre » avant de pouvoir caler
                if ((caught || sinceStart > 0.8f) && rpmN < e.stallRpm) { running = false; caught = false; idleI = 0f; listener?.invoke(SimEvent.STALL, 1f) }
            }
        } else if (ignition && (cranking || (rpmN > e.starterRpm * 1.6f && v.trans.type == fr.motorsim.model.TransType.MANUAL))) {
            if (rpmN > e.starterRpm * 0.6f) crankTimer += dt
            val need = (e.crankTimeCold + (e.crankTimeWarm - e.crankTimeCold) * warm) *
                    (if (glowRemaining > 0f) 1f + 2.5f * glowRemaining / max(e.glowPlugSec, 0.1f) else 1f)
            if (crankTimer > need) {
                running = true; crankTimer = 0f; sinceStart = 0f; caught = false
                idleI = e.idleAuthority * 0.9f
                listener?.invoke(SimEvent.FIRED, 1f)
            }
        } else crankTimer = 0f

        // ---------- températures, carburant, compteurs ----------
        if (running) {
            if (coolant < 90f) coolant += dt * (0.22f + 0.03f * rpmN / 1000f + 0.6f * load)
            else coolant += (90f + 6f * load - coolant) * dt * 0.05f
            fuel = (fuel - combustion * omega * dt * 2.2e-10f - 1e-7f * dt).coerceAtLeast(0f)
        } else coolant -= (coolant - 20f) * dt / 1500f
        val dKm = abs(speed) * dt / 1000.0
        odometerKm += dKm; tripKm += dKm
        if (glowRemaining > 0f) glowRemaining = max(0f, glowRemaining - dt)
    }
}
