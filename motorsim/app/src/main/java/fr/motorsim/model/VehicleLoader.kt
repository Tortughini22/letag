package fr.motorsim.model

/**
 * Construit un [VehicleSpec] à partir du fichier vehicle.json d'un véhicule.
 * Chaque véhicule vit dans son propre dossier (assets/vehicles/<id>/) : ajouter une voiture
 * revient à ajouter un dossier, sans toucher au code (sauf pour un nouveau style de combiné).
 */
object VehicleLoader {

    fun parse(id: String, text: String): VehicleSpec {
        val j = JObj.parse(text)
        val e = j.obj("engine")
        val t = j.obj("transmission")
        val c = j.obj("chassis")
        val s = j.obj("sound")
        val u = j.obj("ui")

        val fuel = when (e.str("fuel", "petrol")) { "diesel" -> Fuel.DIESEL; "rotary" -> Fuel.ROTARY; else -> Fuel.PETROL }
        val cyl = e.int("cylinders", 4)
        val curve = j.obj("engine").floatPairs("torqueCurve")
        val turbo = e.bool("turbo", false)
        val diesel = fuel == Fuel.DIESEL
        val idle = e.f("idleRpm", if (diesel) 850f else 800f)
        val limiter = e.f("limiterRpm", 6500f)
        val maxT = curve.maxOf { it[1] }

        val engine = EngineSpec(
            name = e.str("name"), code = e.str("code"), layout = e.str("layout", "L$cyl"), cylinders = cyl,
            displacementCc = e.int("displacementCc"), fuel = fuel, aspiration = e.str("aspiration", if (turbo) "turbo" else "atmosphérique"),
            powerHp = e.int("powerHp"), powerRpm = e.int("powerRpm"), torqueNm = e.int("torqueNm"), torqueRpm = e.int("torqueRpm"),
            idleRpm = idle, coldIdleRpm = e.f("coldIdleRpm", idle + if (diesel) 100f else 350f),
            limiterRpm = limiter, redlineRpm = e.f("redlineRpm", limiter - 200f),
            limiterHysteresis = e.f("limiterHysteresis", if (diesel) 250f else 180f),
            curveRpm = curve.map { it[0] }.toFloatArray(), curveNm = curve.map { it[1] }.toFloatArray(),
            inertia = e.f("inertia", 0.12f + e.int("displacementCc", 2000) / 1000f * 0.03f),
            friction0 = e.f("friction0", maxT * 0.035f), frictionK = e.f("frictionK", maxT * 0.012f),
            frictionQ = e.f("frictionQ", maxT * 0.0022f),
            pumping = e.f("pumping", if (diesel) maxT * 0.03f else maxT * 0.075f),
            throttleLag = e.f("throttleLag", if (diesel) 0.09f else 0.05f),
            turbo = turbo, boostLag = e.f("boostLag", 0.6f), boostOnsetRpm = e.f("boostOnsetRpm", 1800f),
            naFraction = e.f("naFraction", if (turbo) 0.5f else 1f),
            stallRpm = e.f("stallRpm", idle * 0.45f), idleAuthority = e.f("idleAuthority", if (diesel) 0.4f else 0.32f),
            starterRpm = e.f("starterRpm", if (diesel) 220f else 250f),
            crankTimeWarm = e.f("crankTime", if (diesel) 0.7f else 0.55f),
            crankTimeCold = e.f("crankTimeCold", if (diesel) 1.6f else 1.0f),
            glowPlugSec = e.f("glowPlugSec", if (diesel) 2.5f else 0f),
        )

        val type = when (t.str("type", "manual")) { "dct" -> TransType.DCT; "amt" -> TransType.AMT; "auto" -> TransType.AUTO; "mct" -> TransType.MCT; else -> TransType.MANUAL }
        val ratios = t.floats("ratios")
        val shiftMs = if (t.has("shiftMs")) t.floats("shiftMs") else floatArrayOf(250f, 150f, 80f)
        val cutMs = if (t.has("cutMs")) t.floats("cutMs") else floatArrayOf(120f, 80f, 50f)
        val driveModes = DriveModes.parse(t, u.obj("shifter"), type, t.strings("modes"), shiftMs, cutMs)
        // liste historique des noms de l'axe principal (combinés, console)
        val modes = driveModes.axes.firstOrNull { it.control == "main" }?.options?.map { it.name }
            ?: t.strings("modes").ifEmpty { listOf("NORMAL") }
        val trans = TransmissionSpec(
            type = type, name = t.str("name"), ratios = ratios, reverse = t.f("reverse", 3.3f),
            finalDrive = if (t.list("final").isNotEmpty()) t.floats("final") else floatArrayOf(t.f("final", 3.5f)),
            drive = when (t.str("drive", "fwd")) { "rwd" -> Drive.RWD; "awd" -> Drive.AWD; else -> Drive.FWD },
            clutchTorque = t.f("clutchTorque", maxT * 1.5f),
            bitePoint = t.f("bitePoint", 0.35f), biteWidth = t.f("biteWidth", 0.3f),
            gates = buildGates(ratios.size, t.str("pattern", "standard"), t.str("reversePos", "left-up")),
            reverseLockout = t.str("reverseLockout", "none"),
            shiftMs = shiftMs, cutMs = cutMs, modes = modes,
            hasManualMode = t.bool("manualMode", type != TransType.MANUAL),
            selector = t.str("selector", if (type == TransType.MANUAL) "h" else "generic"),
            tcStallRpm = t.f("tcStallRpm", 2200f), tcStallRatio = t.f("tcStallRatio", 2.0f),
            driveModes = driveModes,
            logic = GearLogic.parse(t.obj("logic"), type, u.obj("shifter")),
        )

        val tyre = c.str("tyre", "205/55R16")
        val mass = c.f("massKg", 1300f)
        val chassis = ChassisSpec(
            massKg = mass, cd = c.f("cd", 0.32f), frontalArea = c.f("frontalArea", 2.1f), crr = c.f("crr", 0.012f),
            tyre = tyre, tyreRadius = c.f("tyreRadius", tyreRadius(tyre)),
            wheelInertia = c.f("wheelInertia", 4f * 1.1f + mass * 0.0008f),
            brakeDecel = c.f("brakeDecel", 1.0f),
            driveLoad = c.f("driveLoad", when (trans.drive) { Drive.AWD -> 1f; Drive.FWD -> 0.6f; Drive.RWD -> 0.55f }),
            mu = c.f("mu", 1.05f), topSpeedKmh = c.int("topSpeedKmh"), zeroTo100 = c.f("zeroTo100"),
            speedLimiterKmh = c.f("speedLimiterKmh", 0f),
        )

        val n = if (s.has("firingAngles")) s.floats("firingAngles").size else s.int("events", cyl)
        val cycle = s.f("cycle", 720f)
        val angles = if (s.has("firingAngles")) s.floats("firingAngles") else FloatArray(n) { it * cycle / n }
        val vlike = engine.layout.startsWith("V") && !engine.layout.startsWith("VR") || engine.layout.startsWith("W") || engine.layout.startsWith("Flat") || engine.layout.startsWith("Boxer")
        val banks = s.str("banks", if (vlike) (0 until n).joinToString("") { if (it % 2 == 0) "L" else "R" } else "L".repeat(n))
        val sound = SoundSpec(
            cycleDeg = cycle, firingAngles = angles, banks = banks.padEnd(n, 'L'),
            delaysMs = if (s.has("delaysMs")) s.floats("delaysMs") else FloatArray(n) { 0.12f * spread(it, 7) },
            cylGains = if (s.has("cylGains")) s.floats("cylGains") else FloatArray(n) { 1f + 0.05f * spread(it, 3) },
            pulseWidthDeg = s.f("pulseWidthDeg", 170f),
            pipeLenL = s.f("pipeLen", 2.4f), pipeLenR = s.f("pipeLenR", s.f("pipeLen", 2.4f) * 1.07f),
            pipeFeedback = s.f("pipeFeedback", 0.45f),
            formants = s.floatPairs("formants").ifEmpty { listOf(floatArrayOf(220f, 1.2f, 4f), floatArrayOf(1100f, 1.5f, 2f)) },
            brightness = s.f("brightness", 0.5f), bass = s.f("bass", 0.5f), roughness = s.f("roughness", 0.12f),
            intake = s.f("intake", 0.3f), mech = s.f("mech", 0.2f),
            turboWhistle = s.f("turboWhistle", if (turbo) 0.3f else 0f),
            turboFreqLo = s.f("turboFreqLo", 1800f), turboFreqHi = s.f("turboFreqHi", 7500f),
            bov = s.str("bov", if (turbo) "recirc" else "none"),
            diesel = s.f("diesel", if (diesel) 0.7f else 0f), pops = s.f("pops", 0f), shiftCrack = s.f("shiftCrack", 0f),
            rotary = fuel == Fuel.ROTARY, cabinBoomHz = s.f("cabinBoomHz", 70f), starterHz = s.f("starterHz", 160f),
            gearWhine = s.f("gearWhine", 0.15f), volume = s.f("volume", 1f), vtecRpm = s.f("vtecRpm", 0f), sampleSet = s.str("samples", ""),
        )

        val accent = parseColor(u.str("accent", "#FF3B30"))
        val ui = UiSpec(
            cluster = u.str("cluster", "analog"), clusterParams = u.obj("clusterParams"),
            pedals = u.obj("pedals"), shifter = u.obj("shifter"),
            ignition = u.str("ignition", "key"), handbrake = u.str("handbrake", "lever"), accent = accent,
        )

        return VehicleSpec(
            id = id, brand = j.str("brand"), model = j.str("model"), version = j.str("version"), years = j.str("years"),
            category = j.str("category", "atmo"), engine = engine, trans = trans, chassis = chassis, sound = sound, ui = ui,
            photo = j.str("photo"), photoCredit = j.str("photoCredit"), sources = j.strings("sources"), notes = j.str("notes"),
        )
    }

    /** Rayon sous charge d'un pneu "245/30R20" (m). */
    fun tyreRadius(size: String): Float {
        val m = Regex("""(\d+)/(\d+)\s*Z?R\s*(\d+)""").find(size) ?: return 0.31f
        val w = m.groupValues[1].toFloat(); val ar = m.groupValues[2].toFloat(); val rim = m.groupValues[3].toFloat()
        return ((rim * 25.4f / 2f + w * ar / 100f) / 1000f) * 0.97f
    }

    fun parseColor(s: String): Int {
        val h = s.removePrefix("#")
        val v = h.toLong(16)
        return if (h.length == 6) (0xFF000000 or v).toInt() else v.toInt()
    }

    /**
     * Génère la grille du levier. Colonnes x : 0 = couloir 1-2 (ou couloir de la 1ère pour les dogleg),
     * y : -1 = haut, +1 = bas. La marche arrière est placée selon [reversePos].
     */
    /** Dispersion déterministe dans [-1, 1] : chaque cylindre a une longueur de branche et un remplissage légèrement différents. */
    private fun spread(i: Int, salt: Int): Float { val h = (i * 2654435761L + salt * 40503L) and 0xFFFF; return h / 32767.5f - 1f }

    fun buildGates(n: Int, pattern: String, reversePos: String): List<GatePos> {
        val g = ArrayList<GatePos>()
        if (pattern == "dogleg") {
            // 1ère en bas à gauche, R en haut à gauche, puis 2-3, 4-5 (Ferrari F40, Testarossa…)
            g.add(GatePos(-1, 0, -1)); g.add(GatePos(1, 0, 1))
            var gear = 2; var x = 1
            while (gear <= n) { g.add(GatePos(gear, x, if ((gear % 2) == 0) -1 else 1)); gear++; if (gear % 2 == 0) x++ }
            return g
        }
        if (pattern == "2cv") {
            // Citroën 2CV : levier « parapluie ». R et 1ère dans le couloir de gauche, 2-3 au centre, 4 à droite.
            g.add(GatePos(-1, 0, -1)); g.add(GatePos(1, 0, 1)); g.add(GatePos(2, 1, -1)); g.add(GatePos(3, 1, 1)); g.add(GatePos(4, 2, -1))
            return g
        }
        val shift = if (reversePos.startsWith("left")) 1 else 0
        for (gear in 1..n) {
            val x = (gear - 1) / 2 + shift
            val y = if (gear % 2 == 1) -1 else 1
            g.add(GatePos(gear, x, y))
        }
        val lastX = (n - 1) / 2 + shift
        val lastY = if (n % 2 == 1) -1 else 1
        when (reversePos) {
            "left-up" -> g.add(GatePos(-1, 0, -1))
            "left-down" -> g.add(GatePos(-1, 0, 1))
            "right-down" -> if (lastY == -1) g.add(GatePos(-1, lastX, 1)) else g.add(GatePos(-1, lastX + 1, 1))
            "right-up" -> g.add(GatePos(-1, lastX + 1, -1))
        }
        return g
    }
}
