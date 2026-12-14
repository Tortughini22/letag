package fr.motorsim.sim

import fr.motorsim.model.DriveProfile
import fr.motorsim.model.TransType
import fr.motorsim.model.VehicleSpec
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Logique propre à chaque type de transmission. */
abstract class GearboxController(val spec: VehicleSpec, val pt: Powertrain) {
    var selector = 'N'
    /** Positions des commandes de mode (programme, manettino, POWER, DSC…) et profil effectif. */
    val modes = ModeState(spec.trans.driveModes)
    var manual = false
        set(v) { field = v; modes.manual = v }
    /** Position de l'axe principal (compatibilité des combinés : indice du mode affiché). */
    val modeIndex: Int get() = if (modes.mainAxis >= 0) modes.cur(modes.mainAxis) else 0
    val profile: DriveProfile get() = modes.profile
    open val shifting: Boolean get() = false
    /** 0 = rien, 1 = launch control armé, 2 = départ en cours. */
    open val launchState: Int get() = 0
    /** État interne lisible de la boîte (télémétrie affichée sous le combiné). */
    open fun telemetry(): String = ""
    var emit: ((SimEvent, Float) -> Unit)? = null
    var message = ""; var messageSeq = 0
    private var wasRunning = false

    abstract fun update(dt: Float, inp: SimInputs)
    abstract fun command(c: Cmd, inp: SimInputs)
    /** Le démarreur est-il autorisé (verrouillages de sécurité de la vraie voiture) ? */
    abstract fun canStart(inp: SimInputs): Boolean
    open fun gearLabel(): String = when {
        pt.gear < 0 -> "R"; pt.gear == 0 -> "N"; else -> pt.gear.toString()
    }

    fun say(m: String) { message = m; messageSeq++ }

    /** À appeler en tête de chaque [update] : démarrage moteur (remises à zéro) et transmission du profil. */
    protected fun common() {
        if (pt.running && !wasRunning) onEngineStart()
        wasRunning = pt.running
        pt.mode = profile
    }

    protected open fun onEngineStart() { modes.onEngineStart() }

    /** Commande d'un axe de mode ([Cmd.Axis], [Cmd.NextMode]). */
    fun modeCommand(axis: Int, dir: Int, long: Boolean) {
        if (axis < 0) return
        val r = modes.press(axis, dir, long, abs(pt.speedKmh))
        if (r != null) { emit?.invoke(SimEvent.BEEP, 0f); say(r); return }
        val o = modes.option(axis)
        // certains modes imposent ou rétablissent la boîte manuelle / automatique (CORSA, STRADA…)
        if (o.over.has("manual") && spec.trans.hasManualMode && spec.trans.type != TransType.MANUAL) when (o.over.str("manual")) {
            "force" -> manual = true
            "auto" -> manual = false
        }
        emit?.invoke(SimEvent.MODE, modeIndex.toFloat())
        val ax = modes.axes[axis]
        say((if (ax.control == "main") modes.label(axis, abs(pt.speedKmh)) else modes.titled(axis, abs(pt.speedKmh)).replace("  ", " ")) + if (o.info.isNotEmpty()) " — " + o.info else "")
    }

    /** Bascule automatique / manuel, sauf si le mode l'interdit. */
    protected fun toggleManual() {
        if (!spec.trans.hasManualMode) { emit?.invoke(SimEvent.BEEP, 0f); return }
        if (manual && profile.manual == "force") {
            emit?.invoke(SimEvent.BEEP, 0f)
            say("Passages manuels imposés en ${modes.label(max(0, modes.mainAxis), 0f)}"); return
        }
        manual = !manual
        emit?.invoke(SimEvent.MODE, modeIndex.toFloat())
        say(if (manual) "Passages manuels" else "Passages automatiques")
    }

    fun rpmInGear(g: Int): Float = abs(spec.trans.ratio(g) * pt.wheelOmega) / RPM2RAD

    companion object {
        fun create(spec: VehicleSpec, pt: Powertrain): GearboxController = when (spec.trans.type) {
            TransType.MANUAL -> ManualGearbox(spec, pt)
            TransType.DCT, TransType.AMT, TransType.MCT -> AutomatedGearbox(spec, pt)
            TransType.AUTO -> TorqueConverterGearbox(spec, pt)
        }
    }
}

/** Boîte manuelle : levier en H, embrayage à pédale, synchros. */
class ManualGearbox(spec: VehicleSpec, pt: Powertrain) : GearboxController(spec, pt) {
    var requiresClutchToStart = spec.ui.shifter.bool("startNeedsClutch", false)
    private var lc = 0
    override val launchState get() = lc

    fun engagement(pedal: Float): Float {
        val u = 1f - pedal
        val a = spec.trans.bitePoint; val w = spec.trans.biteWidth
        val x = ((u - a) / w).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    override fun update(dt: Float, inp: SimInputs) {
        common()
        lastClutch = inp.clutch
        val e = engagement(inp.clutch)
        pt.clutchCap = spec.trans.clutchTorque * e.pow(1.5f) + if (inp.clutch < 0.98f) 0.6f else 0f
        // launch control des boîtes manuelles (Ford Mustang GT 2018) : régime de départ tenu pédale d'embrayage enfoncée
        val p = profile
        val avail = p.launch && pt.running && pt.gear == 1
        when (lc) {
            0 -> if (avail && abs(pt.speedKmh) < 1f && inp.clutch > 0.8f && inp.throttle > 0.85f) {
                lc = 1; emit?.invoke(SimEvent.LAUNCH, 0f); say("Launch control : régime de départ tenu, lâchez l'embrayage")
            }
            1 -> if (!avail || inp.throttle < 0.6f) lc = 0 else if (inp.clutch < 0.5f) { lc = 2; emit?.invoke(SimEvent.LAUNCH, 1f) }
            2 -> if (inp.throttle < 0.5f || inp.clutch > 0.6f || pt.locked || pt.gear != 1) lc = 0
        }
        pt.revCap = when (lc) { 1 -> p.launchRpm; 2 -> if (!pt.locked) p.launchRpm * 1.05f else 0f; else -> 0f }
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

    override fun telemetry(): String {
        val e = (engagement(lastClutch) * 100).toInt()
        val st = when { pt.gear == 0 -> "point mort"; e <= 2 -> "débrayé"; pt.locked -> "embrayé"; else -> "patinage embrayage (${abs(pt.slipRpm).toInt()} tr/min)" }
        return "Manuelle ${spec.trans.gears} rapports  ·  ${gearLabel()}  ·  embrayage $e %  ·  $st"
    }
    private var lastClutch = 0f
}

/**
 * Boîtes pilotées : double embrayage (DCT : LDF, PDK, S tronic, DCT Ferrari…) et
 * robotisées à simple embrayage (AMT : ISR, SMG, ASG, Softouch…).
 * Gère la mise en mouvement (embrayage piloté), le rampage, les modes, les palettes,
 * la coupure de couple, le coup de gaz au rétrogradage, les passages automatiques, le kickdown,
 * le maintien ou non du rapport au rupteur en manuel et le launch control.
 */
class AutomatedGearbox(spec: VehicleSpec, pt: Powertrain) : GearboxController(spec, pt) {
    private val t = spec.trans
    private val e = spec.engine
    private val dct = t.type == TransType.DCT
    /** Caractère de la boîte (ISR, SMG, PDK, S tronic, MCT…). */
    private val L = t.logic
    /** MCT : train épicycloïdal, passages d'un embrayage à l'autre sans demi-boîte à préparer. */
    private val planetary = L.planetary
    /** Passage par transfert de couple entre deux embrayages (double embrayage ou épicycloïdal). */
    private val twin get() = (dct || planetary) && !openPath
    /** Double embrayage : passage vers un pignon du même arbre, embrayage ouvert (rupture de couple). */
    private var openPath = false
    private var lastThr = 0f
    /** 0 = moteur chaud, 1 = froid (liquide à 20 °C). */
    private val cold get() = 1f - pt.warm

    private enum class Phase { NONE, PRESEL, CUT, OPEN, SELECT, ENGAGE }
    private var phase = Phase.NONE
    private var timer = 0f
    private var target = 0
    private var upshift = true
    private var launchLocked = false
    private var cooldown = 0f
    private var lc = 0
    private var lcT = 0f
    private val startManual = spec.ui.shifter.bool("startManual", false)

    // ---------- double embrayage : deux demi-boîtes ----------
    // Rapports impairs (+ R selon les boîtes) sur l'arbre de l'embrayage K1, pairs sur celui de K2. Le rapport
    // « présélectionné » est déjà crabotté sur l'arbre libre : seul un passage vers lui est un simple transfert
    // d'embrayage. Tout autre rapport de l'autre arbre doit d'abord être synchronisé (≈ preselectMs) ; un rapport
    // du même arbre (7 → 5) impose de passer par un rapport intermédiaire de l'autre arbre.
    var preselected = 0; private set
    private var preselGoal = 0
    private var preselTimer = 0f
    private val preselectSec get() = L.preselectMs / 1000f * (1f + L.coldShiftSlow * cold)
    /** Rapport final visé au-delà du passage en cours (rétrogradage multiple, palette tirée pendant un passage). */
    var pending = 0; private set
    private var coasting = false
    private var resync = 0f

    override val shifting get() = phase != Phase.NONE
    override val launchState get() = lc

    init {
        // MCT : sélecteur P / R / N / D d'automatique, en P au démarrage
        if (planetary) { selector = 'P'; pt.parkLock = true } else selector = 'N'
        manual = startManual
    }

    // palette en mode automatique : manuel temporaire (AMG) au lieu d'une bascule définitive
    private val tempManualOn = spec.ui.shifter.bool("tempManual", false)
    private var tempManual = 0f
    private fun paddleTakesManual() {
        if (manual && tempManual <= 0f) return
        if (tempManualOn && profile.manual != "force") { manual = true; tempManual = spec.ui.shifter.f("tempManualSec", 8f) }
        else if (!manual) { manual = true; emit?.invoke(SimEvent.MODE, 0f) }
    }

    private val aggressive get() = profile.aggr
    /** Rapport de départ arrêté : celui du programme (D1 de la M5 en 2e), 1re en manuel et en launch control. */
    private fun startGear() = if (manual || lc > 0 || lastThr > L.kickdownPedal) 1 else profile.startGear.coerceIn(1, t.gears)

    override fun onEngineStart() {
        super.onEngineStart()
        // Ferrari « Auto easy exit », PDK, S tronic… : la boîte se réveille en automatique
        if (spec.ui.shifter.bool("autoAtStart", false)) manual = false
    }

    override fun canStart(inp: SimInputs) = (selector == 'N' || selector == 'P') && inp.brake > 0.2f

    override fun gearLabel(): String = when (selector) {
        'P' -> "P"; 'R' -> "R"; 'N' -> "N"
        else -> if (shifting && !upshift && target > 0) target.toString() else pt.gear.coerceAtLeast(1).toString()
    }

    override fun command(c: Cmd, inp: SimInputs) {
        lastThr = inp.throttle
        when (c) {
            is Cmd.PaddleUp -> {
                emit?.invoke(SimEvent.PADDLE, 1f)
                if (selector == 'N' || selector == 'P') { engageDrive(inp); return }
                if (selector == 'D') {
                    // à l'arrêt, embrayage ouvert, la première impulsion fait seulement passer en manuel (départ en 1re)
                    val switching = !manual
                    paddleTakesManual()
                    if (abs(pt.speedKmh) < 4f && !launchLocked) { if (!switching) { emit?.invoke(SimEvent.BEEP, 0f); say("Départ arrêté en 1re") } }
                    else paddle(+1)
                }
            }
            is Cmd.PaddleDown -> {
                emit?.invoke(SimEvent.PADDLE, -1f)
                if (selector == 'D') { paddleTakesManual(); paddle(-1) }
            }
            is Cmd.PaddleDownHold -> if (selector == 'D' && pt.running) {
                // palette gauche maintenue : rétrogradage jusqu'au rapport le plus bas que le régime autorise
                var g = pt.gear
                while (g > 1 && rpmInGear(g - 1) < e.limiterRpm - 500f) g--
                if (g < (if (shifting) target else pt.gear)) {
                    pending = g; if (!shifting) requestShift(nextStep(pt.gear, g))
                    say("Rétrogradage multiple jusqu'en ${g}e")
                }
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
            is Cmd.ToggleManual -> toggleManual()
            else -> {}
        }
    }

    private fun setNeutral() {
        selector = 'N'; pt.gear = 0; pt.parkLock = false; phase = Phase.NONE; pt.torqueCut = 0f; pt.throttleOverride = -1f; lc = 0
        pending = 0; preselected = 0; preselGoal = 0; coasting = false
        emit?.invoke(SimEvent.SELECTOR, 0f)
    }

    private fun engageDrive(inp: SimInputs) {
        if (!pt.running) { emit?.invoke(SimEvent.BEEP, 0f); return }
        if (selector == 'P' && inp.brake < 0.2f) { emit?.invoke(SimEvent.BEEP, 0f); return }
        selector = 'D'; pt.parkLock = false
        // choisit le rapport adapté à la vitesse (roue libre en N puis D)
        var g = startGear()
        while (g < t.gears && rpmInGear(g) > e.redlineRpm * 0.7f) g++
        pt.gear = g; launchLocked = false; phase = Phase.NONE; pending = 0; coasting = false
        // D engagé : la demi-boîte libre prépare le rapport supérieur
        preselected = 0; preselGoal = 0
        emit?.invoke(SimEvent.SELECTOR, 0f)
    }

    /** Palette : passage immédiat, ou mémorisé (un cran de plus) si un passage est en cours. */
    private fun paddle(dir: Int) {
        if (shifting || cooldown > 0f) {
            val base = if (pending != 0) pending else target
            val q = base + dir
            if (q in 1..t.gears) pending = q else emit?.invoke(SimEvent.BEEP, 0f)
            return
        }
        pending = 0
        val g = pt.gear + dir
        if (g > t.gears) { emit?.invoke(SimEvent.BEEP, 0f); return }
        if (g < 1) return
        if (dir < 0 && rpmInGear(g) > e.limiterRpm - 150f) {
            emit?.invoke(SimEvent.BEEP, 0f)
            say("Rétrogradage refusé : ${(rpmInGear(g) / 100f).toInt() * 100} tr/min en ${g}e dépasseraient le régime maxi")
            return
        }
        requestShift(g)
    }

    /** Prochain rapport à engager pour aller de [from] à [to] : un cran à la fois (boîtes séquentielles) ; une DCT
     *  saute directement vers l'autre demi-boîte, mais doit passer par un intermédiaire pour un rapport du même arbre. */
    private fun nextStep(from: Int, to: Int): Int {
        if (to == from) return to
        val dir = if (to > from) 1 else -1
        if (!dct && !planetary) return from + dir
        // saut maximal en un passage (7G-Tronic / MCT : 7→5, 6→2 ; double embrayage selon la boîte)
        var n = if (abs(to - from) > L.kickdownSkip) from + dir * L.kickdownSkip else to
        if (planetary || (n - from) % 2 != 0) return n
        // même arbre : par un rapport de l'autre arbre (sans rupture de couple), ou directement embrayage ouvert
        val via = when (L.sameShaft) { "via" -> true; "open" -> false; else -> lastThr > 0.3f }
        if (via) n -= dir
        return n
    }

    private fun requestShift(g: Int) {
        if (selector != 'D' || g < 1 || g > t.gears || cooldown > 0f || g == pt.gear) { if (g > t.gears || g < 1) emit?.invoke(SimEvent.BEEP, 0f); return }
        if (g < pt.gear && rpmInGear(g) > e.limiterRpm - 150f) { emit?.invoke(SimEvent.BEEP, 0f); pending = 0; return } // refus anti-surrégime
        coasting = false
        // départ en cours (embrayage de démarrage encore en patinage) : le rapport est simplement présélectionné,
        // c'est l'embrayage piloté qui gère la mise en mouvement
        if (!launchLocked && abs(pt.speedKmh) < 8f) { pt.gear = g; pending = 0; return }
        target = g; upshift = g > pt.gear; timer = 0f
        openPath = dct && (g - pt.gear) % 2 == 0
        phase = when {
            planetary -> Phase.CUT
            dct && !openPath -> if (preselected == g) Phase.CUT else Phase.PRESEL
            else -> Phase.OPEN
        }
        emit?.invoke(if (upshift) SimEvent.SHIFT_UP else SimEvent.SHIFT_DOWN, profile.kick)
        if (upshift) emit?.invoke(SimEvent.TORQUE_CUT, profile.kick)
    }

    override fun update(dt: Float, inp: SimInputs) {
        common()
        pt.revCap = 0f
        if (cooldown > 0f) cooldown -= dt
        if (tempManual > 0f) {
            if (shifting || inp.throttle > 0.9f) tempManual = max(tempManual, 1f) else tempManual -= dt
            if (tempManual <= 0f) { tempManual = 0f; if (manual && profile.manual != "force") { manual = false; emit?.invoke(SimEvent.MODE, modeIndex.toFloat()) } }
        }
        val maxT = e.maxCurveTorque
        val p = profile
        if (selector == 'N' || selector == 'P' || (pt.gear == 0 && phase == Phase.NONE)) {
            pt.clutchCap = 0f; pt.torqueCut = 0f; pt.throttleOverride = -1f
            if (selector != 'P') pt.parkLock = false
            lc = 0
            return
        }
        if (!pt.running) { pt.clutchCap = 0f; launchLocked = false; lc = 0; return }

        // à froid, huile hydraulique et embrayages plus lents (robotisées surtout)
        val slow = 1f + L.coldShiftSlow * cold
        val shiftMs = p.shiftMs / 1000f * slow
        val cutMs = p.cutMs / 1000f * slow
        val kick = p.kick
        lastThr = inp.throttle
        timer += dt
        when (phase) {
            Phase.NONE -> {}
            Phase.PRESEL -> {
                // le rapport visé n'est pas prêt sur l'arbre libre : synchronisation et crabotage d'abord, couple maintenu
                val need = if (preselGoal == target) preselTimer else preselectSec
                pt.clutchCap = t.clutchTorque; pt.torqueCut = 0f; pt.throttleOverride = -1f
                if (timer >= need) { preselected = target; preselGoal = target; phase = Phase.CUT; timer = 0f }
            }
            Phase.CUT -> { // DCT / MCT : réduction de couple puis transfert d'un embrayage à l'autre
                if (upshift) pt.torqueCut = when (L.cut) {
                    // MCT : coupure d'allumage franche mais très brève (S+, M), simple réduction en C
                    "ignition" -> if (timer < cutMs * 0.35f) 0.45f + 0.5f * kick else 0.25f * kick
                    else -> 0.55f + 0.4f * kick
                } else {
                    pt.torqueCut = 0f
                    pt.throttleOverride = blipFor(target)
                }
                if (timer >= cutMs * 0.5f) {
                    // transfert : l'ancien rapport reste crabotté sur son arbre, il devient le rapport présélectionné
                    val old = pt.gear
                    pt.gear = target; phase = Phase.ENGAGE; timer = 0f
                    preselected = old; preselGoal = old; preselTimer = 0f
                }
                pt.clutchCap = t.clutchTorque
            }
            Phase.OPEN -> { // AMT (ou DCT vers un pignon du même arbre) : ouverture de l'embrayage avec coupure
                val tOpen = if (openPath) cutMs * 0.6f else shiftMs * 0.3f
                pt.torqueCut = if (upshift) 1f else 0f
                val k = (1f - timer / tOpen).coerceIn(0f, 1f)
                pt.clutchCap = t.clutchTorque * k * k
                if (!upshift) pt.throttleOverride = blipFor(target) * (timer / tOpen).coerceIn(0f, 1f)
                if (timer >= tOpen) { phase = Phase.SELECT; timer = 0f; pt.gear = 0; emit?.invoke(SimEvent.GEAR_OUT, 0f) }
            }
            Phase.SELECT -> {
                // DCT : synchronisation du nouveau pignon sur l'arbre qui vient d'être libéré
                val tSel = if (openPath) preselectSec else shiftMs * 0.35f
                pt.clutchCap = 0f
                if (!upshift) pt.throttleOverride = blipFor(target)
                pt.torqueCut = if (upshift) 1f else 0f
                if (timer >= tSel) { pt.gear = target; phase = Phase.ENGAGE; timer = 0f; emit?.invoke(SimEvent.GEAR_IN, 0f); if (openPath) { preselected = 0; preselGoal = 0 } }
            }
            Phase.ENGAGE -> {
                val dur = if (twin) max(0.03f, shiftMs - cutMs * 0.5f) else if (openPath) max(0.04f, shiftMs * 0.4f) else shiftMs * 0.35f
                val k = (timer / dur).coerceIn(0f, 1f)
                // enclenchement doux (confort : remontée progressive du couple) ou sec (course : embrayage refermé d'un
                // coup) ; une robotisée « à coup de tête » (SMG, ISR) referme plus brutalement
                val kk = k.pow(((1.6f - 1.2f * kick) * (if (twin) 1f else 1.25f - 0.6f * L.jolt)).coerceAtLeast(0.15f))
                pt.clutchCap = if (twin) maxT * (0.8f + 0.9f * kick) + t.clutchTorque * kk * kk else t.clutchTorque * (0.15f + 0.85f * kk)
                pt.torqueCut = if (upshift) (if (twin) (if (L.cut == "ignition") 0.25f * kick else 0.5f + 0.4f * kick) * (1f - k) else (1f - k) * (0.95f - 0.4f * kick)) else 0f
                if (!upshift) pt.throttleOverride = if (pt.slipRpm < -150f) blipFor(target) * (1f - k) else -1f
                if (k >= 1f && abs(pt.slipRpm) < 250f) {
                    phase = Phase.NONE; pt.torqueCut = 0f; pt.throttleOverride = -1f
                    launchLocked = launchLocked || pt.rpm > e.idleRpm * 1.1f
                    cooldown = if (pending != 0) 0.02f else 0.12f
                    if (!twin && upshift && L.jolt * (0.4f + kick) > 0.3f) emit?.invoke(SimEvent.CLUTCH_JOLT, (L.jolt * (0.4f + kick)).coerceAtMost(1f))
                    openPath = false
                } else if (timer > dur * 4f) { phase = Phase.NONE; pt.torqueCut = 0f; pt.throttleOverride = -1f; openPath = false }
            }
        }
        if (phase != Phase.NONE) return

        // ---------- passage mémorisé / rétrogradage multiple ----------
        if (pending != 0) {
            if (pending == pt.gear || selector != 'D') pending = 0
            else if (cooldown <= 0f) {
                val nx = nextStep(pt.gear, pending)
                if (nx < pt.gear && rpmInGear(nx) > e.limiterRpm - 150f) pending = 0 else { requestShift(nx); if (phase != Phase.NONE) return }
            }
        }

        // ---------- présélection de la demi-boîte libre (DCT) ----------
        if (dct && selector == 'D') {
            val g0 = pt.gear
            val decel = inp.brake > 0.08f || (inp.throttle < 0.05f && pt.accel < -0.4f)
            var goal = if (decel) g0 - 1 else g0 + 1
            if (goal < 1) goal = g0 + 1
            if (goal > t.gears) goal = g0 - 1
            if (goal != preselGoal) { preselGoal = goal; preselected = 0; preselTimer = preselectSec }
            if (preselTimer > 0f) { preselTimer -= dt; if (preselTimer <= 0f) preselected = preselGoal }
        }

        // ---------- roue libre (Porsche PDK en Normal : embrayages ouverts au lever de pied) ----------
        if (p.coast && !manual && selector == 'D' && launchLocked && lc == 0) {
            val wantCoast = inp.throttle < 0.02f && inp.brake < 0.02f && pt.speedKmh > 25f
            if (!coasting && wantCoast && coastArm > 0.6f) { coasting = true; emit?.invoke(SimEvent.GEAR_OUT, 0f) }
            coastArm = if (inp.throttle < 0.02f && inp.brake < 0.02f) coastArm + dt else 0f
            if (coasting && !wantCoast) {
                coasting = false
                // reprise : rapport adapté à la vitesse, régime moteur recalé par un coup de gaz avant de refermer
                var g = t.gears
                while (g > 1 && rpmInGear(g) < e.idleRpm * 1.5f) g--
                pt.gear = g; resync = 0.7f; preselGoal = 0
            }
            if (coasting) { pt.clutchCap = 0f; pt.torqueCut = 0f; pt.throttleOverride = -1f; return }
        } else if (coasting) { coasting = false; resync = 0.7f }
        if (resync > 0f) {
            resync -= dt
            val need = rpmInGear(pt.gear)
            pt.throttleOverride = blipFor(pt.gear)
            pt.clutchCap = e.maxCurveTorque * 0.12f
            if (abs(pt.rpm - need) < 150f || resync <= 0f) { resync = 0f; launchLocked = true; pt.throttleOverride = -1f; emit?.invoke(SimEvent.GEAR_IN, 0f) }
            else return
        }

        val engRpm = pt.rpm
        val inRpm = rpmInGear(pt.gear)
        val thr = inp.throttle
        val stopped = abs(pt.speedKmh) < 1f

        // ---------- launch control ----------
        val lcAvail = p.launch && !p.launchBlock && (!p.launchManual || manual) && selector == 'D'
        when (lc) {
            0 -> if (lcAvail && stopped && pt.gear == 1 && inp.brake > 0.5f && thr > 0.85f) {
                lc = 1; lcT = 0f; launchLocked = false; emit?.invoke(SimEvent.LAUNCH, 0f)
                say("Launch control : régime de départ ${p.launchRpm.toInt()} tr/min — relâchez le frein")
            } else if (!lcAvail && p.launch && stopped && inp.brake > 0.5f && thr > 0.85f && p.launchManual && !manual && lcHintT <= 0f) {
                lcHintT = 3f; say("Launch control : passez en mode manuel")
            }
            1 -> if (!lcAvail || thr < 0.6f) { lc = 0; say("Launch control annulé") }
                 else if (inp.brake < 0.15f) { lc = 2; lcT = 0f; emit?.invoke(SimEvent.LAUNCH, 1f) }
            2 -> { lcT += dt; if (thr < 0.5f || launchLocked || pt.speedKmh > 90f || lcT > 1.5f) { lc = 0; if (lcT > 0.3f) launchLocked = true } }
        }
        if (lcHintT > 0f) lcHintT -= dt
        when (lc) {
            1 -> { pt.revCap = p.launchRpm; pt.clutchCap = 0f; pt.torqueCut = 0f; pt.throttleOverride = -1f; return }
            2 -> {
                // embrayage refermé en ~0,3 s en laissant patiner juste ce qu'il faut ; le reste est l'affaire de l'antipatinage
                pt.revCap = if (lcT < 0.3f) p.launchRpm * 1.08f else 0f
                pt.clutchCap = min(t.clutchTorque, pt.combustion * 0.9f + maxT * (0.4f + 3.5f * lcT) * L.launchBite)
                pt.torqueCut = 0f; pt.throttleOverride = -1f
                if (abs(engRpm - inRpm) < 150f) { launchLocked = true; lc = 0 }
                return
            }
        }

        // ---------- mise en mouvement / rampage ----------
        if (launchLocked) {
            pt.clutchCap = t.clutchTorque
            // ré-ouverture avant de caler (arrêt en 1ère / R)
            if (engRpm < e.idleRpm * 0.92f) launchLocked = false
        } else {
            // embrayage piloté : régulation du régime moteur autour du régime de décollage
            val idleT = pt.idleTarget()
            val launchRpm = max(idleT + 150f, e.idleRpm + thr.pow(1.3f) * (spec.ui.shifter.f("launchRpm", 3000f) * (0.8f + 0.5f * aggressive) - e.idleRpm))
            // rampage : simulé en faisant patiner l'embrayage (absent des robotisées SMG / ISR : la voiture reste immobile)
            val creep = (if (inp.brake > 0.15f) maxT * 0.025f else maxT * 0.11f * (if (engRpm > e.idleRpm * 0.85f) 1f else 0.3f)) * p.creep * L.creep
            val ctl = if (thr > 0.02f) pt.combustion * 0.92f + maxT / 900f * L.launchBite * (engRpm - launchRpm) else 0f
            pt.clutchCap = min(t.clutchTorque, max(creep, ctl))
            if (abs(engRpm - inRpm) < 120f && engRpm > e.idleRpm * 1.05f && thr > 0.02f) launchLocked = true
            // frein + accélérateur à l'arrêt sans launch control : la boîte protège l'embrayage en bridant le régime
            if (stopped && inp.brake > 0.5f && thr > 0.3f) pt.revCap = spec.ui.shifter.f("brakeHoldRpm", 2500f)
        }
        pt.torqueCut = 0f; pt.throttleOverride = -1f

        val sg = startGear()
        if (!launchLocked && selector == 'D' && pt.gear != sg && (pt.gear > sg && abs(pt.speedKmh) < 8f || stopped)) pt.gear = sg

        // ---------- passages automatiques ----------
        if (selector != 'D') return
        val g = pt.gear
        if (!manual) {
            val upHi = e.limiterRpm - 180f
            // moteur froid : passages plus haut dans les tours (chauffe du catalyseur)
            val upLo = (spec.ui.shifter.f("upLo", e.idleRpm * 2.6f) * (1f + 0.6f * aggressive) * (1f + L.coldShiftRpm * cold)).coerceAtMost(upHi * 0.9f)
            val up = upLo + (upHi - upLo) * thr.pow(L.shiftMapExp)
            val downLo = e.idleRpm * 1.35f * (1f + 0.4f * aggressive)
            val downHi = e.limiterRpm * 0.55f
            var down = downLo + (downHi - downLo) * thr.pow(2f)
            // programmes sportifs : rétrogradages au freinage pour garder le moteur dans les tours
            if (aggressive > 0.5f && inp.brake > 0.3f) down = max(down, e.limiterRpm * L.brakeDownRpm * (0.75f + 0.25f * aggressive))
            // et maintien du rapport au lever de pied
            val hold = p.holdOnLift && thr < 0.05f && engRpm < e.limiterRpm - 300f
            val kickdown = launchLocked && g > 1 && thr > L.kickdownPedal && rpmInGear(g - 1) < e.limiterRpm * 0.86f && engRpm < e.limiterRpm * 0.7f
            if (g < t.gears && engRpm > up && !hold && launchLocked && rpmInGear(g + 1) > downLo * 1.15f) requestShift(g + 1)
            else if (g > sg && engRpm < down && !kickdown && rpmInGear(g - 1) < up * 0.95f && rpmInGear(g - 1) < e.limiterRpm - 400f) requestShift(g - 1)
            else if (kickdown) {
                // kickdown : directement le rapport le plus court utilisable (enchaîné cran par cran sur une boîte séquentielle)
                // robotisée : jusqu'à près du rupteur ; double embrayage et MCT : régime de puissance maxi
                val kdLim = if (planetary || dct) 0.8f else 0.86f
                var kd = g - 1
                while (kd > max(1, sg) && rpmInGear(kd - 1) < e.limiterRpm * kdLim) kd--
                pending = kd; requestShift(nextStep(g, kd))
            }
        } else {
            // en manuel : selon le mode, passage automatique au rupteur… ou le moteur reste au rupteur
            if (p.autoUpAtLimiter && L.manualUpAtLimiter && g < t.gears && launchLocked && engRpm > e.limiterRpm - 60f) requestShift(g + 1)
            // rétrogradage automatique pour ne pas caler
            else if (g > 1 && engRpm < e.idleRpm * 1.15f && rpmInGear(g - 1) < e.limiterRpm * 0.8f) requestShift(g - 1)
            // kickdown en manuel, sur les boîtes qui l'autorisent
            else if (L.manualKickdown && g > 1 && thr > L.kickdownPedal && rpmInGear(g - 1) < e.limiterRpm * 0.8f && kdArm) { kdArm = false; requestShift(g - 1) }
            if (thr < 0.8f) kdArm = true
        }
    }
    private var lcHintT = 0f
    private var kdArm = true
    private var coastArm = 0f

    override fun telemetry(): String {
        val sb = StringBuilder()
        if (L.label.isNotEmpty()) sb.append(L.label).append("  ·  ")
        if (planetary) sb.append("rapport ${pt.gear.coerceAtLeast(0)}  ·  embrayage de démarrage ${if (launchLocked) "fermé" else "en patinage"}")
        else if (dct) {
            val odd = pt.gear % 2 == 1
            val active = if (pt.gear <= 0) "—" else if (odd) "K1" else "K2"
            sb.append("DCT  rapport ${pt.gear.coerceAtLeast(0)} ($active)  ·  présélection ")
            sb.append(if (preselected > 0) "${preselected} prête" else if (preselGoal > 0) "$preselGoal en cours" else "—")
        } else sb.append(if (t.type == TransType.AMT) "Robotisée  rapport ${pt.gear.coerceAtLeast(0)}" else "Rapport ${pt.gear}")
        sb.append("  ·  ").append(when {
            coasting -> "roue libre (embrayages ouverts)"
            resync > 0f -> "reprise : recalage du régime"
            phase == Phase.PRESEL -> "synchronisation du ${target}e"
            phase == Phase.CUT -> if (upshift) (if (L.cut == "ignition") "coupure d'allumage + transfert" else "coupure + transfert") else "coup de gaz + transfert"
            phase == Phase.OPEN -> if (openPath) "même arbre : embrayage ouvert" else "ouverture embrayage"
            phase == Phase.SELECT -> "crabotage du ${target}e"
            phase == Phase.ENGAGE -> "réembrayage"
            lc == 1 -> "launch control armé"
            lc == 2 -> "départ launch control"
            !launchLocked && selector == 'D' -> "embrayage piloté (patinage)"
            else -> "embrayé"
        })
        if (pending != 0) sb.append("  ·  visé ${pending}e")
        if (cold > 0.3f) sb.append("  ·  moteur froid : passages relevés")
        return sb.toString()
    }

    private fun blipFor(g: Int): Float {
        val need = rpmInGear(g) + 150f
        val err = need - pt.rpm
        return if (err > 0f) ((0.25f + err / 1500f) * profile.blip).coerceIn(0f, 1f) else 0f
    }
}

/** Boîte automatique à convertisseur (ex. AMG SPEEDSHIFT 7G-TRONIC). */
class TorqueConverterGearbox(spec: VehicleSpec, pt: Powertrain) : GearboxController(spec, pt) {
    private val t = spec.trans
    private val e = spec.engine
    private var shiftTimer = 0f
    private var shiftUp = true
    /** Manuel temporaire : palette actionnée en programme automatique. */
    private var tempManual = 0f

    override val shifting get() = shiftTimer > 0f
    init { selector = 'P'; pt.parkLock = true; pt.tcActive = true }

    private fun startGear() = if (manual) 1 else profile.startGear.coerceIn(1, t.gears)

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
                pt.gear = when (c.pos) { 'R' -> -1; 'D' -> startGear(); else -> 0 }
                emit?.invoke(SimEvent.SELECTOR, 0f)
            }
            is Cmd.PaddleUp -> if (selector == 'D') { paddleManual(); shift(pt.gear + 1, true) }
            is Cmd.PaddleDown -> if (selector == 'D') { paddleManual(); shift(pt.gear - 1, true) }
            is Cmd.ToggleManual -> toggleManual()
            else -> {}
        }
    }

    /** Palette en programme automatique : manuel permanent (mode M) ou temporaire (selon les données). */
    private fun paddleManual() {
        if (manual && tempManual <= 0f) return
        if (spec.ui.shifter.bool("tempManual", false) && profile.manual != "force") { manual = true; tempManual = spec.ui.shifter.f("tempManualSec", 8f) }
        else manual = true
    }

    private fun shift(g: Int, fromPaddle: Boolean = false) {
        // impulsion pendant un passage : mémorisée et exécutée à la fin de celui-ci
        if (fromPaddle && shiftTimer > 0f) { if (g in 1..t.gears) queued = g; return }
        if (g < 1 || g > t.gears || shiftTimer > 0f) return
        if (g < pt.gear && rpmInGear(g) > e.limiterRpm - 200f) {
            emit?.invoke(SimEvent.BEEP, 0f)
            if (fromPaddle) say("Rétrogradage refusé : ${(rpmInGear(g) / 100f).toInt() * 100} tr/min en ${g}e dépasseraient le régime maxi")
            return
        }
        shiftUp = g > pt.gear
        // la 7G-Tronic peut sauter des rapports au rétrogradage (7→5, 6→2) : un seul passage, un peu plus long
        val skip = abs(g - pt.gear)
        from = pt.gear
        pt.gear = g
        shiftTimer = profile.shiftMs / 1000f * (1f + 0.25f * (skip - 1))
        shiftTotal = shiftTimer
        emit?.invoke(if (shiftUp) SimEvent.SHIFT_UP else SimEvent.SHIFT_DOWN, profile.kick)
    }
    private var from = 0
    private var shiftTotal = 0f
    private var queued = 0

    override fun telemetry(): String {
        val state = when {
            shiftTimer > 0f -> (if (shiftUp) "passage ${from}→${pt.gear} (embrayages en chevauchement)" else "rétrogradage ${from}→${pt.gear}" + if (profile.blip > 0f) " avec coup de gaz" else "")
            selector != 'D' -> "convertisseur, sélecteur $selector"
            pt.lockup -> "convertisseur ponté"
            else -> "convertisseur ouvert, glissement ${abs(pt.slipRpm).toInt()} tr/min"
        }
        return "Automatique ${t.gears} rapports  ·  ${gearLabel()}  ·  $state" + if (tempManual > 0f) "  ·  manuel temporaire ${tempManual.toInt()} s" else ""
    }

    override fun update(dt: Float, inp: SimInputs) {
        common()
        pt.revCap = 0f
        pt.tcActive = true
        val p = profile
        if (tempManual > 0f) {
            // retour automatique au programme après quelques secondes sans palette, à charge stabilisée
            if (inp.throttle < 0.9f) tempManual -= dt
            if (tempManual <= 0f && manual && p.manual != "force") { manual = false; tempManual = 0f; emit?.invoke(SimEvent.MODE, modeIndex.toFloat()) }
        }
        if (shiftTimer > 0f) {
            shiftTimer -= dt
            pt.torqueCut = if (shiftUp) 0.35f - 0.25f * p.kick else 0f
            pt.lockup = false
            // rétrogradage avec coup de gaz (programmes S et M des AMG) : le moteur rejoint le régime du rapport inférieur
            if (!shiftUp && p.blip > 0f && shiftTimer > shiftTotal * 0.2f) {
                val err = rpmInGear(pt.gear) + 100f - pt.rpm
                pt.throttleOverride = if (err > 0f) ((0.3f + err / 1200f) * p.blip).coerceIn(0f, 1f) else -1f
            } else pt.throttleOverride = -1f
            return
        }
        pt.throttleOverride = -1f
        pt.torqueCut = 0f
        if (queued != 0) { val q = queued; queued = 0; if (selector == 'D') { shift(q, true); if (shiftTimer > 0f) return } }
        if (selector != 'D') { pt.lockup = false; return }
        val g = pt.gear
        val thr = inp.throttle
        val sg = startGear()
        // pontage du convertisseur
        val lockMax = if (p.aggr > 0.5f) 0.97f else 0.85f
        pt.lockup = g >= p.lockupGear && pt.rpm > 1250f && thr < lockMax
        // embrayage de pontage : capacité supérieure au couple maxi (il ne glisse pas une fois fermé)
        pt.clutchCap = if (pt.lockup) e.maxCurveTorque * 1.6f else 0f
        if (abs(pt.speedKmh) < 2f && g != sg) { pt.gear = sg; return }
        if (!manual) {
            val upLo = e.idleRpm * 2.4f * (1f + 0.5f * p.aggr)
            val up = upLo + (e.limiterRpm - 250f - upLo) * thr.pow(1.5f)
            var down = e.idleRpm * 1.4f * (1f + 0.3f * p.aggr) + (e.limiterRpm * 0.5f - e.idleRpm * 1.4f) * thr.pow(2f)
            if (p.aggr > 0.5f && inp.brake > 0.3f) down = max(down, e.limiterRpm * 0.35f)
            val outRpm = rpmInGear(g)
            val hold = p.holdOnLift && thr < 0.05f && outRpm < e.limiterRpm - 300f
            val kickdown = g > 1 && thr > 0.95f && rpmInGear(g - 1) < e.limiterRpm * 0.85f && outRpm < e.limiterRpm * 0.65f
            if (g < t.gears && outRpm > up && !hold && rpmInGear(g + 1) > e.idleRpm * 1.4f) shift(g + 1)
            else if (g > sg && outRpm < down && !kickdown) shift(g - 1)
            else if (kickdown) {
                // kickdown : saut direct vers le rapport qui place le moteur près de sa puissance maxi (pas au rupteur)
                var kd = g - 1
                while (kd > max(1, sg) && rpmInGear(kd - 1) < e.limiterRpm * 0.78f) kd--
                shift(kd)
            }
        } else {
            val outRpm = rpmInGear(g)
            if (p.autoUpAtLimiter && g < t.gears && pt.rpm > e.limiterRpm - 80f) shift(g + 1)
            else if (g > 1 && outRpm < e.idleRpm * 1.1f) shift(g - 1)
        }
    }
}
