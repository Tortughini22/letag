package fr.motorsim.sim

/** Entrées pilote, écrites par l'interface (thread UI) et lues par la simulation (thread audio). */
class SimInputs {
    @Volatile var throttle = 0f
    @Volatile var brake = 0f
    @Volatile var clutch = 0f       // 1 = pédale enfoncée (débrayé)
    @Volatile var handbrake = true
    @Volatile var starter = false
}

enum class SimEvent {
    IGNITION_ON, IGNITION_OFF, STARTER_ON, STARTER_OFF, FIRED, STALL, ENGINE_OFF, LIMITER,
    SHIFT_UP, SHIFT_DOWN, GEAR_IN, GEAR_OUT, GRIND, TORQUE_CUT, CLUTCH_JOLT, BOV, POP,
    START_DENIED, SELECTOR, PADDLE, BEEP, MODE,
    /** Launch control : 0 = armé (régime de départ tenu), 1 = départ. */
    LAUNCH,
}

/** Commandes discrètes envoyées par l'interface. */
sealed class Cmd {
    data class Ignition(val on: Boolean) : Cmd()
    data class SelectGear(val gear: Int) : Cmd()          // levier manuel
    object PaddleUp : Cmd()
    object PaddleDown : Cmd()
    object PaddlesBoth : Cmd()
    /** Palette gauche maintenue : rétrogradage multiple jusqu'au rapport le plus bas autorisé. */
    object PaddleDownHold : Cmd()
    data class Selector(val pos: Char) : Cmd()             // P R N D
    object ToggleManual : Cmd()
    object NextMode : Cmd()
    /** Commande d'un axe de mode : [dir] ±1, [long] = appui long (DSC OFF, ESP OFF…). */
    data class Axis(val axis: Int, val dir: Int, val long: Boolean = false) : Cmd()
}

/** Ce que l'interface affiche, rafraîchi à chaque bloc audio. */
class SimSnapshot {
    @Volatile var rpm = 0f
    @Volatile var speedKmh = 0f
    @Volatile var gear = 0
    @Volatile var gearLabel = "N"
    @Volatile var selector = 'N'
    @Volatile var manualMode = false
    @Volatile var modeIndex = 0
    @Volatile var modeName = ""
    /** Axes secondaires (« P500 · MDM »). */
    @Volatile var modeSummary = ""
    @Volatile var modeVersion = 0
    /** Antipatinage en action (voyant clignotant). */
    @Volatile var tcActive = false
    /** Contrôle de stabilité / antipatinage désactivé (voyant fixe). */
    @Volatile var escOff = false
    /** 0 = rien, 1 = launch control armé, 2 = départ en cours. */
    @Volatile var launch = 0
    /** État interne de la boîte, lisible (télémétrie). */
    @Volatile var telemetry = ""
    @Volatile var message = ""
    @Volatile var messageSeq = 0
    @Volatile var running = false
    @Volatile var ignition = false
    @Volatile var cranking = false
    @Volatile var coolant = 20f
    @Volatile var fuel = 0.6f
    @Volatile var boost = 0f
    @Volatile var load = 0f
    @Volatile var throttle = 0f
    @Volatile var clutchSlip = 0f
    @Volatile var clutchTorque = 0f
    @Volatile var locked = false
    @Volatile var odometer = 0.0
    @Volatile var trip = 0.0
    @Volatile var glow = false
    @Volatile var shifting = false
    @Volatile var limiter = false
    @Volatile var accel = 0f
    @Volatile var parkLock = false
    @Volatile var upHint = false
    @Volatile var downHint = false
    @Volatile var oilWarn = true
    @Volatile var battWarn = true
}
