package fr.motorsim.sim

import fr.motorsim.model.Fuel
import fr.motorsim.model.VehicleSpec
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.min

/**
 * Orchestration de la simulation. Elle est avancée depuis le thread audio, par sous-pas de 1 ms,
 * ce qui synchronise exactement le son et la mécanique et la rend indépendante de la fréquence d'affichage.
 */
class SimCore(val spec: VehicleSpec) {
    val pt = Powertrain(spec)
    val box = GearboxController.create(spec, pt)
    val inputs = SimInputs()
    val snap = SimSnapshot()
    private val cmds = ConcurrentLinkedQueue<Cmd>()
    /** Évènements pour l'interface (haptique, indications). */
    val uiEvents = ConcurrentLinkedQueue<Pair<SimEvent, Float>>()
    /** Évènements pour l'audio (consommés dans le même thread). */
    var audioListener: ((SimEvent, Float) -> Unit)? = null

    private var limiterFlash = 0f
    private var telemetryT = 0
    /** Texte de télémétrie construit seulement si le mode diagnostic l'affiche (pas de chaînes dans le fil audio sinon). */
    @Volatile var telemetryOn = true
    /** Le véhicule a-t-il un antipatinage débrayable (au moins une position avec, une sans) ? */
    private val hasTc = spec.trans.driveModes.let { dm -> dm.base.tcSlip > 0f || dm.axes.any { a -> a.options.any { it.over.has("tc") && it.over.f("tc") > 0f } } }
    private var prevStarter = false
    private var acc = 0f

    init {
        val fire: (SimEvent, Float) -> Unit = { ev, x ->
            uiEvents.add(ev to x)
            audioListener?.invoke(ev, x)
            if (ev == SimEvent.LIMITER) limiterFlash = 0.25f
        }
        pt.listener = fire
        box.emit = fire
        Thermal.restore(spec.id)?.let { (temp, odo) -> pt.coolant = temp; pt.odometerKm = odo }
        if (pt.odometerKm == 0.0) pt.odometerKm = spec.ui.clusterParams.num("odometer", 48213.0)
    }

    fun send(c: Cmd) { cmds.add(c) }

    /** Verrou partagé avec le thread audio, pour les actions de l'interface qui demandent une réponse immédiate. */
    val lock = Any()
    fun <T> locked(block: () -> T): T = synchronized(lock) { block() }

    private fun emit(ev: SimEvent, x: Float = 0f) { uiEvents.add(ev to x); audioListener?.invoke(ev, x) }

    private fun handle(c: Cmd) {
        when (c) {
            is Cmd.Ignition -> {
                if (c.on && !pt.ignition) {
                    pt.ignition = true
                    if (spec.engine.fuel == Fuel.DIESEL) pt.glowRemaining = spec.engine.glowPlugSec * (1f - pt.warm * 0.8f)
                    emit(SimEvent.IGNITION_ON)
                } else if (!c.on && pt.ignition) {
                    pt.ignition = false
                    emit(SimEvent.IGNITION_OFF)
                    Thermal.save(spec.id, pt.coolant, pt.odometerKm)
                }
            }
            is Cmd.NextMode -> box.modeCommand(box.modes.mainAxis, 1, false)
            is Cmd.Axis -> box.modeCommand(c.axis, c.dir, c.long)
            else -> box.command(c, inputs)
        }
    }

    /** Avance de [dt] secondes. */
    fun advance(dt: Float) = synchronized(lock) { advanceLocked(dt) }

    private fun advanceLocked(dt: Float) {
        while (true) { val c = cmds.poll() ?: break; handle(c) }
        val starterReq = inputs.starter && pt.ignition && !pt.running
        val allowed = box.canStart(inputs)
        if (starterReq && !prevStarter) {
            if (allowed) emit(SimEvent.STARTER_ON) else emit(SimEvent.START_DENIED)
        }
        if (!starterReq && prevStarter) emit(SimEvent.STARTER_OFF)
        if (starterReq && pt.running) emit(SimEvent.STARTER_OFF)
        prevStarter = starterReq && allowed && !pt.running

        acc += dt
        val h = 0.001f
        while (acc >= h) {
            box.update(h, inputs)
            pt.step(h, inputs, allowed)
            acc -= h
        }
        if (limiterFlash > 0f) limiterFlash -= dt
        publish()
    }

    private var labelKey = -1L
    private fun publish() {
        val e = spec.engine
        snap.rpm = pt.rpm
        snap.speedKmh = abs(pt.speedKmh)
        snap.gear = pt.gear
        snap.gearLabel = box.gearLabel()
        snap.selector = box.selector
        snap.manualMode = box.manual
        snap.modeIndex = box.modeIndex
        val m = box.modes
        // libellés recalculés seulement quand les modes ou la tranche de vitesse changent (pas de chaîne par pas)
        val lk = m.version * 100000L + (abs(pt.speedKmh) / 2f).toLong()
        if (lk != labelKey) {
            labelKey = lk
            snap.modeName = if (m.mainAxis >= 0) m.label(m.mainAxis, abs(pt.speedKmh)) else ""
            snap.modeSummary = m.summary(abs(pt.speedKmh))
        }
        snap.modeVersion = m.version
        snap.tcActive = pt.tcIntervening
        snap.escOff = box.profile.escOff || (hasTc && box.profile.tcSlip == 0f)
        snap.launch = box.launchState
        telemetryT -= 1
        if (telemetryOn && telemetryT <= 0) {
            telemetryT = 10
            val tc = if (pt.mode.tcSlip > 0f || pt.tcCut > 0f) "  ·  antipatinage ${if (pt.tcCut > 0.04f) "coupe ${(pt.tcCut * 100).toInt()} %" else "veille"}" else ""
            val slip = if (pt.wheelSlip > 0.02f) "  ·  patinage roues ${(pt.wheelSlip * 100).toInt()} %" else ""
            val cut = if (pt.torqueCut > 0.02f) "  ·  coupure ${(pt.torqueCut * 100).toInt()} %" else ""
            snap.telemetry = box.telemetry() + cut + tc + slip
        }
        snap.message = box.message
        snap.messageSeq = box.messageSeq
        snap.running = pt.running
        snap.ignition = pt.ignition
        snap.cranking = pt.cranking
        snap.coolant = pt.coolant
        snap.fuel = pt.fuel
        snap.boost = pt.boost
        snap.load = pt.load
        snap.throttle = pt.effThrottle
        snap.clutchSlip = pt.slipRpm
        snap.clutchTorque = pt.clutchTorque
        snap.locked = pt.locked
        snap.odometer = pt.odometerKm
        snap.trip = pt.tripKm
        snap.glow = pt.glowRemaining > 0f && pt.ignition
        snap.shifting = box.shifting
        snap.limiter = limiterFlash > 0f
        snap.accel = pt.accel
        snap.parkLock = pt.parkLock
        snap.oilWarn = pt.ignition && (!pt.running || pt.rpm < e.stallRpm * 1.3f)
        snap.battWarn = pt.ignition && !pt.running
        // indicateur de changement de rapport (éco pour les voitures du quotidien, performance sinon)
        val eco = spec.ui.clusterParams.bool("ecoShiftIndicator", false)
        if (pt.running && pt.gear > 0 && box.selector != 'D' || (box.manual && pt.gear > 0)) {
            val up = if (eco) (if (e.fuel == Fuel.DIESEL) 2100f else 2600f) else e.redlineRpm - 300f
            snap.upHint = pt.gear < spec.trans.gears && pt.rpm > up && (!eco || pt.effThrottle < 0.7f)
            snap.downHint = eco && pt.gear > 1 && pt.rpm < e.idleRpm * 1.5f && pt.speedKmh > 5f
        } else { snap.upHint = false; snap.downHint = false }
    }

    fun shutdown() { Thermal.save(spec.id, pt.coolant, pt.odometerKm) }

    /** Couple total disponible au moteur à ce régime (pour les jauges). */
    fun clutchEngagement(): Float = (box as? ManualGearbox)?.engagement(inputs.clutch) ?: 1f
}

/** Mémoire de la température moteur et du kilométrage entre deux sélections (démarrage à chaud). */
object Thermal {
    private val map = HashMap<String, Triple<Float, Double, Long>>()
    @Synchronized fun save(id: String, temp: Float, odo: Double) { map[id] = Triple(temp, odo, System.currentTimeMillis()) }
    @Synchronized fun restore(id: String): Pair<Float, Double>? {
        val (t, o, ts) = map[id] ?: return null
        val minutes = (System.currentTimeMillis() - ts) / 60000f
        val temp = 20f + (t - 20f) * kotlin.math.exp(-minutes / 25f)
        return min(temp, 95f) to o
    }
}
