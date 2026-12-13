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
}

/** Commandes discrètes envoyées par l'interface. */
sealed class Cmd {
    data class Ignition(val on: Boolean) : Cmd()
    data class SelectGear(val gear: Int) : Cmd()          // levier manuel
    object PaddleUp : Cmd()
    object PaddleDown : Cmd()
    object PaddlesBoth : Cmd()
    data class Selector(val pos: Char) : Cmd()             // P R N D
    object ToggleManual : Cmd()
    object NextMode : Cmd()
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
