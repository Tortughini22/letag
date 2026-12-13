package fr.motorsim.sim

import fr.motorsim.model.TransType
import fr.motorsim.model.VehicleSpec
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Logique propre à chaque type de transmission. */
abstract class GearboxController(val spec: VehicleSpec, val pt: Powertrain) {
    var selector = 'N'
    var manual = false
    var modeIndex = 0
    open val shifting: Boolean get() = false
    var emit: ((SimEvent, Float) -> Unit)? = null

    abstract fun update(dt: Float, inp: SimInputs)
    abstract fun command(c: Cmd, inp: SimInputs)
    /** Le démarreur est-il autorisé (verrouillages de sécurité de la vraie voiture) ? */
    abstract fun canStart(inp: SimInputs): Boolean
    open fun gearLabel(): String = when {
        pt.gear < 0 -> "R"; pt.gear == 0 -> "N"; else -> pt.gear.toString()
    }

    protected fun rpmInGear(g: Int): Float = abs(spec.trans.ratio(g) * pt.wheelOmega) / RPM2RAD

    companion object {
        fun create(spec: VehicleSpec, pt: Powertrain): GearboxController = when (spec.trans.type) {
            TransType.MANUAL -> ManualGearbox(spec, pt)
            TransType.DCT, TransType.AMT -> AutomatedGearbox(spec, pt)
            TransType.AUTO -> TorqueConverterGearbox(spec, pt)
        }
    }
}

/** Boîte manuelle : levier en H, embrayage à pédale, synchros. */
class ManualGearbox(spec: VehicleSpec, pt: Powertrain) : GearboxController(spec, pt) {
    var requiresClutchToStart = spec.ui.shifter.bool("startNeedsClutch", false)

    fun engagement(pedal: Float): Float {
        val u = 1f - pedal
        val a = spec.trans.bitePoint; val w = spec.trans.biteWidth
        val x = ((u - a) / w).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    override fun update(dt: Float, inp: SimInputs) {
        val e = engagement(inp.clutch)
        pt.clutchCap = spec.trans.clutchTorque * e.pow(1.5f) + if (inp.clutch < 0.98f) 0.6f else 0f
    }

    /** Retourne true si le rapport s'engage, false s'il craque (ou est refusé). */
    fun tryGear(g: Int, inp: SimInputs): Boolean {
        if (g == pt.gear) return true
        if (g == 0) { pt.gear = 0; emit?.invoke(SimEvent.GEAR_OUT, 0f); return true }
        val declutched = engagement(inp.clutch) < 0.02f
        if (g < 0 && abs(pt.speedKmh) > 2.5f) { emit?.invoke(SimEvent.GRIND, 1f); return false }
        if (g > 0 && pt.speedKmh < -2.5f) { emit?.invoke(SimEvent.GRIND, 1f); return false }
        if (!declutched) {
            // passage sans embrayer : seulement si les régimes sont quasiment synchronisés
            val need = rpmInGear(g)
            if (!pt.running || abs(need - pt.rpm) > 180f || g < 0) { emit?.invoke(SimEvent.GRIND, 0.7f); return false }
        }
        // synchros : l'arbre primaire est mis au bon régime pendant l'engagement (embrayage débrayé)
        pt.gear = g
        emit?.invoke(SimEvent.GEAR_IN, 0f)
        return true
    }

    override fun command(c: Cmd, inp: SimInputs) {
        if (c is Cmd.SelectGear) tryGear(c.gear, inp)
    }

    override fun canStart(inp: SimInputs) = !requiresClutchToStart || inp.clutch > 0.85f
}

/**
 * Boîtes pilotées : double embrayage (DCT : LDF, PDK, S tronic, DCT Ferrari…) et
 * robotisées à simple embrayage (AMT : ISR, SMG, ASG, Softouch…).
 * Gère la mise en mouvement (embrayage piloté), le rampage, les modes, les palettes,
 * la coupure de couple, le coup de gaz au rétrogradage, les passages automatiques et le kickdown.
 */
class AutomatedGearbox(spec: VehicleSpec, pt: Powertrain) : GearboxController(spec, pt) {
    private val t = spec.trans
    private val e = spec.engine
    private val dct = t.type == TransType.DCT

    private enum class Phase { NONE, CUT, OPEN, SELECT, ENGAGE }
    private var phase = Phase.NONE
    private var timer = 0f
    private var target = 0
    private var upshift = true
    private var launchLocked = false
    private var cooldown = 0f
    private var bothPaddlesTimer = 0f

    override val shifting get() = phase != Phase.NONE

    init {
        selector = 'N'
        manual = spec.ui.shifter.bool("startManual", false)
    }

    private fun modeShiftMs() = t.shiftMs[min(modeIndex, t.shiftMs.size - 1)]
    private fun modeCutMs() = t.cutMs[min(modeIndex, t.cutMs.size - 1)]
    private val aggressive get() = modeIndex.toFloat() / max(1, t.modes.size - 1)

    override fun canStart(inp: SimInputs) = (selector == 'N' || selector == 'P') && inp.brake > 0.2f

    override fun gearLabel(): String = when (selector) {
        'P' -> "P"; 'R' -> "R"; 'N' -> "N"
        else -> if (shifting && !upshift && target > 0) target.toString() else pt.gear.coerceAtLeast(1).toString()
    }

    override fun command(c: Cmd, inp: SimInputs) {
        when (c) {
            is Cmd.PaddleUp -> {
                emit?.invoke(SimEvent.PADDLE, 1f)
                if (selector == 'N' || selector == 'P') { engageDrive(inp); return }
                if (selector == 'D') { if (!manual) { manual = true; emit?.invoke(SimEvent.MODE, 0f) }; requestShift(pt.gear + 1) }
            }
            is Cmd.PaddleDown -> {
                emit?.invoke(SimEvent.PADDLE, -1f)
                if (selector == 'D') { if (!manual) { manual = true; emit?.invoke(SimEvent.MODE, 0f) }; requestShift(pt.gear - 1) }
            }
            is Cmd.PaddlesBoth -> { setNeutral(); }
            is Cmd.Selector -> when (c.pos) {
                'P' -> if (abs(pt.speedKmh) < 3f) { selector = 'P'; pt.gear = 0; pt.parkLock = true; phase = Phase.NONE; emit?.invoke(SimEvent.SELECTOR, 0f) } else emit?.invoke(SimEvent.BEEP, 0f)
                'R' -> if (abs(pt.speedKmh) < 3f && inp.brake > 0.2f && pt.running) {
                    selector = 'R'; pt.parkLock = false; pt.gear = -1; launchLocked = false; phase = Phase.NONE; emit?.invoke(SimEvent.SELECTOR, 0f)
                } else emit?.invoke(SimEvent.BEEP, 0f)
                'N' -> setNeutral()
                'D' -> engageDrive(inp)
            }
            is Cmd.ToggleManual -> { manual = !manual; emit?.invoke(SimEvent.MODE, 0f) }
            is Cmd.NextMode -> {
                modeIndex = (modeIndex + 1) % t.modes.size
                // certains modes imposent le manuel (CORSA sur les Lamborghini)
                if (spec.ui.shifter.list("forceManualModes").any { (it as Number).toInt() == modeIndex }) manual = true
                emit?.invoke(SimEvent.MODE, modeIndex.toFloat())
            }
            else -> {}
        }
    }

    private fun setNeutral() {
        selector = 'N'; pt.gear = 0; pt.parkLock = false; phase = Phase.NONE; pt.torqueCut = 0f; pt.throttleOverride = -1f
        emit?.invoke(SimEvent.SELECTOR, 0f)
    }

    private fun engageDrive(inp: SimInputs) {
        if (!pt.running) { emit?.invoke(SimEvent.BEEP, 0f); return }
        if (selector == 'P' && inp.brake < 0.2f) { emit?.invoke(SimEvent.BEEP, 0f); return }
        selector = 'D'; pt.parkLock = false
        // choisit le rapport adapté à la vitesse (roue libre en N puis D)
        var g = 1
        while (g < t.gears && rpmInGear(g) > e.redlineRpm * 0.7f) g++
        pt.gear = g; launchLocked = false; phase = Phase.NONE
        emit?.invoke(SimEvent.SELECTOR, 0f)
    }

    private fun requestShift(g: Int) {
        if (selector != 'D' || g < 1 || g > t.gears || cooldown > 0f) { if (g > t.gears || g < 1) emit?.invoke(SimEvent.BEEP, 0f); return }
        if (g < pt.gear && rpmInGear(g) > e.limiterRpm - 150f) { emit?.invoke(SimEvent.BEEP, 0f); return } // refus anti-surrégime
        target = g; upshift = g > pt.gear; timer = 0f
        phase = if (dct) Phase.CUT else Phase.OPEN
        emit?.invoke(if (upshift) SimEvent.SHIFT_UP else SimEvent.SHIFT_DOWN, aggressive)
        if (upshift) emit?.invoke(SimEvent.TORQUE_CUT, aggressive)
    }

    override fun update(dt: Float, inp: SimInputs) {
        if (cooldown > 0f) cooldown -= dt
        val maxT = e.maxCurveTorque
        if (selector == 'N' || selector == 'P' || (pt.gear == 0 && phase == Phase.NONE)) {
            pt.clutchCap = 0f; pt.torqueCut = 0f; pt.throttleOverride = -1f
            if (selector != 'P') pt.parkLock = false
            return
        }
        if (!pt.running) { pt.clutchCap = 0f; launchLocked = false; return }

        val shiftMs = modeShiftMs() / 1000f
        val cutMs = modeCutMs() / 1000f
        timer += dt
        when (phase) {
            Phase.NONE -> {}
            Phase.CUT -> { // DCT : réduction de couple puis transfert d'un embrayage à l'autre
                if (upshift) pt.torqueCut = 0.55f + 0.4f * aggressive else {
                    pt.torqueCut = 0f
                    pt.throttleOverride = blipFor(target)
                }
                if (timer >= cutMs * 0.5f) {
                    pt.gear = target; phase = Phase.ENGAGE; timer = 0f
                }
                pt.clutchCap = t.clutchTorque
            }
            Phase.OPEN -> { // AMT : ouverture de l'embrayage avec coupure
                pt.torqueCut = if (upshift) 1f else 0f
                val k = (1f - timer / (shiftMs * 0.3f)).coerceIn(0f, 1f)
                pt.clutchCap = t.clutchTorque * k * k
                if (!upshift) pt.throttleOverride = blipFor(target) * (timer / (shiftMs * 0.3f)).coerceIn(0f, 1f)
                if (timer >= shiftMs * 0.3f) { phase = Phase.SELECT; timer = 0f; pt.gear = 0; emit?.invoke(SimEvent.GEAR_OUT, 0f) }
            }
            Phase.SELECT -> {
                pt.clutchCap = 0f
                if (!upshift) pt.throttleOverride = blipFor(target)
                pt.torqueCut = if (upshift) 1f else 0f
                if (timer >= shiftMs * 0.35f) { pt.gear = target; phase = Phase.ENGAGE; timer = 0f; emit?.invoke(SimEvent.GEAR_IN, 0f) }
            }
            Phase.ENGAGE -> {
                val dur = if (dct) max(0.03f, shiftMs - cutMs * 0.5f) else shiftMs * 0.35f
                val k = (timer / dur).coerceIn(0f, 1f)
                pt.clutchCap = if (dct) maxT * (0.8f + 0.9f * aggressive) + t.clutchTorque * k * k else t.clutchTorque * (0.15f + 0.85f * k)
                pt.torqueCut = if (upshift) (if (dct) (0.5f + 0.4f * aggressive) * (1f - k) else (1f - k) * 0.8f) else 0f
                if (!upshift) pt.throttleOverride = if (pt.slipRpm < -150f) blipFor(target) * (1f - k) else -1f
                if (k >= 1f && abs(pt.slipRpm) < 250f) {
                    phase = Phase.NONE; pt.torqueCut = 0f; pt.throttleOverride = -1f; launchLocked = true
                    cooldown = 0.12f
                    if (!dct && upshift && aggressive > 0.5f) emit?.invoke(SimEvent.CLUTCH_JOLT, 0.8f)
                } else if (timer > dur * 4f) { phase = Phase.NONE; pt.torqueCut = 0f; pt.throttleOverride = -1f }
            }
        }
        if (phase != Phase.NONE) return

        // ---------- mise en mouvement / rampage ----------
        val engRpm = pt.rpm
        val inRpm = rpmInGear(pt.gear)
        val thr = inp.throttle
        if (launchLocked) {
            pt.clutchCap = t.clutchTorque
            // ré-ouverture avant de caler (arrêt en 1ère / R)
            if (engRpm < e.idleRpm * 0.92f) launchLocked = false
        } else {
            // embrayage piloté : régulation du régime moteur autour du régime de décollage
            val idleT = pt.idleTarget()
            val launchRpm = max(idleT + 150f, e.idleRpm + thr.pow(1.3f) * (spec.ui.shifter.f("launchRpm", 3000f) * (0.8f + 0.5f * aggressive) - e.idleRpm))
            val creep = if (inp.brake > 0.15f) maxT * 0.025f else maxT * 0.11f * (if (engRpm > e.idleRpm * 0.85f) 1f else 0.3f)
            val ctl = if (thr > 0.02f) pt.combustion * 0.92f + maxT / 900f * (engRpm - launchRpm) else 0f
            pt.clutchCap = min(t.clutchTorque, max(creep, ctl))
            if (abs(engRpm - inRpm) < 120f && engRpm > e.idleRpm * 1.05f && thr > 0.02f) launchLocked = true
        }
        pt.torqueCut = 0f; pt.throttleOverride = -1f

        if (!launchLocked && pt.gear > 1 && abs(pt.speedKmh) < 8f && selector == 'D') { pt.gear = 1 }

        // ---------- passages automatiques ----------
        if (selector != 'D') return
        val g = pt.gear
        if (!manual) {
            val upLo = spec.ui.shifter.f("upLo", e.idleRpm * 2.6f) * (1f + 0.6f * aggressive)
            val upHi = e.limiterRpm - 180f
            val up = upLo + (upHi - upLo) * thr.pow(1.4f)
            val downLo = e.idleRpm * 1.35f * (1f + 0.4f * aggressive)
            val downHi = e.limiterRpm * 0.55f
            val down = downLo + (downHi - downLo) * thr.pow(2f)
            if (g < t.gears && engRpm > up && launchLocked && rpmInGear(g + 1) > downLo * 1.15f) requestShift(g + 1)
            else if (g > 1 && engRpm < down && rpmInGear(g - 1) < up * 0.95f) requestShift(g - 1)
            else if (g > 1 && thr > 0.92f && rpmInGear(g - 1) < e.limiterRpm * 0.86f && engRpm < e.limiterRpm * 0.7f) requestShift(g - 1) // kickdown
        } else {
            // en manuel : rétrogradage automatique pour ne pas caler
            if (g > 1 && engRpm < e.idleRpm * 1.15f && rpmInGear(g - 1) < e.limiterRpm * 0.8f) requestShift(g - 1)
        }
    }

    private fun blipFor(g: Int): Float {
        val need = rpmInGear(g) + 150f
        val err = need - pt.rpm
        return if (err > 0f) (0.25f + err / 1500f).coerceIn(0f, 1f) else 0f
    }
}

/** Boîte automatique à convertisseur (ex. AMG SPEEDSHIFT 7G-TRONIC). */
class TorqueConverterGearbox(spec: VehicleSpec, pt: Powertrain) : GearboxController(spec, pt) {
    private val t = spec.trans
    private val e = spec.engine
    private var shiftTimer = 0f
    private var shiftUp = true

    override val shifting get() = shiftTimer > 0f
    init { selector = 'P'; pt.parkLock = true; pt.tcActive = true }

    override fun canStart(inp: SimInputs) = (selector == 'P' || selector == 'N') && inp.brake > 0.2f
    override fun gearLabel(): String = when (selector) {
        'D' -> if (manual) "M${pt.gear}" else "D${pt.gear}"; else -> selector.toString()
    }

    override fun command(c: Cmd, inp: SimInputs) {
        when (c) {
            is Cmd.Selector -> {
                if (c.pos != 'N' && selector == 'P' && inp.brake < 0.2f) { emit?.invoke(SimEvent.BEEP, 0f); return }
                if ((c.pos == 'P' || c.pos == 'R') && abs(pt.speedKmh) > 3f) { emit?.invoke(SimEvent.BEEP, 0f); return }
                selector = c.pos
                pt.parkLock = c.pos == 'P'
                pt.gear = when (c.pos) { 'R' -> -1; 'D' -> 1; else -> 0 }
                emit?.invoke(SimEvent.SELECTOR, 0f)
            }
            is Cmd.PaddleUp -> if (selector == 'D') { manual = true; shift(pt.gear + 1) }
            is Cmd.PaddleDown -> if (selector == 'D') { manual = true; shift(pt.gear - 1) }
            is Cmd.ToggleManual -> manual = !manual
            is Cmd.NextMode -> { modeIndex = (modeIndex + 1) % t.modes.size; emit?.invoke(SimEvent.MODE, modeIndex.toFloat()) }
            else -> {}
        }
    }

    private fun shift(g: Int) {
        if (g < 1 || g > t.gears || shiftTimer > 0f) return
        if (g < pt.gear && rpmInGear(g) > e.limiterRpm - 200f) { emit?.invoke(SimEvent.BEEP, 0f); return }
        shiftUp = g > pt.gear
        pt.gear = g
        shiftTimer = t.shiftMs[min(modeIndex, t.shiftMs.size - 1)] / 1000f
        emit?.invoke(if (shiftUp) SimEvent.SHIFT_UP else SimEvent.SHIFT_DOWN, 0f)
    }

    override fun update(dt: Float, inp: SimInputs) {
        pt.tcActive = true
        if (shiftTimer > 0f) { shiftTimer -= dt; pt.torqueCut = if (shiftUp) 0.35f else 0f; pt.lockup = false; return }
        pt.torqueCut = 0f
        if (selector != 'D') { pt.lockup = false; return }
        val g = pt.gear
        val thr = inp.throttle
        // pontage du convertisseur
        pt.lockup = g >= 3 && pt.rpm > 1250f && thr < 0.85f
        if (!manual) {
            val up = e.idleRpm * 2.4f + (e.limiterRpm - 250f - e.idleRpm * 2.4f) * thr.pow(1.5f)
            val down = e.idleRpm * 1.4f + (e.limiterRpm * 0.5f - e.idleRpm * 1.4f) * thr.pow(2f)
            val outRpm = rpmInGear(g)
            if (g < t.gears && outRpm > up && rpmInGear(g + 1) > e.idleRpm * 1.4f) shift(g + 1)
            else if (g > 1 && outRpm < down) shift(g - 1)
            else if (g > 1 && thr > 0.95f && rpmInGear(g - 1) < e.limiterRpm * 0.85f && outRpm < e.limiterRpm * 0.65f) shift(g - 1)
        } else if (g > 1 && rpmInGear(g) < e.idleRpm * 1.1f) shift(g - 1)
    }
}
