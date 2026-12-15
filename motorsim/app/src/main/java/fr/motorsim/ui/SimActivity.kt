package fr.motorsim.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.TextView
import fr.motorsim.audio.AudioEngine
import fr.motorsim.audio.Sfx
import fr.motorsim.model.Fuel
import fr.motorsim.model.TransType
import fr.motorsim.model.VehicleSpec
import fr.motorsim.sim.Cmd
import fr.motorsim.sim.ManualGearbox
import fr.motorsim.sim.SimCore
import fr.motorsim.sim.SimEvent
import fr.motorsim.ui.cluster.ClusterRenderer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Écran de simulation : combiné, pédalier, levier ou palettes, contact, frein à main.
 * Aucune route ni décor : uniquement les commandes et les instruments.
 */
class SimActivity : Activity(), Choreographer.FrameCallback, IgnitionView.Listener {
    private lateinit var spec: VehicleSpec
    private lateinit var sim: SimCore
    private lateinit var audio: AudioEngine
    private lateinit var haptics: Haptics
    private lateinit var cluster: ClusterView
    private lateinit var pedals: PedalView
    private lateinit var throttlePedal: PedalView
    private var shifter: ShifterView? = null
    private lateinit var cabin: CabinView
    private var speedKey: SpeedKeyView? = null
    private var mfd: MfdView? = null
    private var mfdOn = false
    /** Fin de la fenêtre Sport Response (horloge de la simulation, ms), 0 = inactive. */
    private var srespUntil = 0L

    /** Porsche : réactivité maximale pendant 20 s ; second appui = arrêt anticipé. */
    private fun sportResponse() {
        val a = sim.box.modes.axes.indexOfFirst { it.id == "sresp" }
        if (a < 0) return
        val on = sim.box.modes.cur(a) == 1
        if (!on && !sim.snap.running) { showHint("Sport Response : moteur en marche", 2f); return }
        sim.send(Cmd.Axis(a, 1))
        srespUntil = if (on) 0L else android.os.SystemClock.uptimeMillis() + 20_000L
    }
    private var console: ConsoleView? = null
    private var modeStrip: ModeStripView? = null
    private var lastMsgSeq = 0
    private var paddleL: PaddleView? = null
    private var paddleR: PaddleView? = null
    private lateinit var ignition: IgnitionControl
    private lateinit var handbrake: HandbrakeView
    private lateinit var hint: TextView
    private lateinit var soundBtn: TextView
    private lateinit var vibBtn: TextView

    private var lastFrame = 0L
    private var ignitionTime = 0f
    private var runTime = 0f
    private var autoCrank = 0f
    private var hintTimer = 0f
    private companion object {
        /** Bandeau supérieur (retour, modes, réglages) et haut du combiné, juste en dessous : aucun chevauchement. */
        const val BAR = 0.062f
        const val TOP = 0.07f
        /** bas de la rangée haute (combiné, transmission) et haut de la rangée des pédales */
        const val ROW = 0.565f
        const val LOW = 0.63f
    }
    private val clockFmt = SimpleDateFormat("HH:mm", Locale.FRANCE)
    private var clockText = ""; private var clockMin = -1L
    /** Heure du combiné, formatée une fois par minute (et non à chaque image). */
    private fun clock(): String {
        val m = System.currentTimeMillis() / 60000L
        if (m != clockMin) { clockMin = m; clockText = clockFmt.format(Date()) }
        return clockText
    }
    private val prefs by lazy { getSharedPreferences("motorsim", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        fr.motorsim.ui.cluster.Fonts.init(assets)
        spec = VehicleRepository.byId(this, intent.getStringExtra("vehicle") ?: "vw_golf4_tdi130")
        if (huracan) fr.motorsim.ui.cluster.HuracanPack.init(this)
        sim = SimCore(spec)
        audio = AudioEngine(this, sim)
        VehicleRepository.samplesManifest(this, spec)?.let { m ->
            try { audio.core.samples.load(m) { f -> assets.open("vehicles/${spec.id}/audio/$f").use { it.readBytes() } } }
            catch (e: Exception) { android.util.Log.w("MotorSim", "échantillons ignorés", e) }
        }
        haptics = Haptics(this, spec)
        haptics.enabled = prefs.getBoolean("vibration", true)
        audio.core.interior = prefs.getBoolean("interior", false)

        val root = CockpitLayout(this)
        root.setBackgroundColor(Color.BLACK)
        val paddles = spec.trans.type != TransType.MANUAL && spec.ui.shifter.str("style").startsWith("paddles")
        val manual = spec.trans.type == TransType.MANUAL

        cluster = ClusterView(this, ClusterRenderer.create(spec))
        // Disposition V14 (paysage) : combiné centré en haut ; embrayage puis frein en bas à gauche ;
        // accélérateur seul en bas à droite, la commande de transmission juste au-dessus ; palettes isolées
        // de part et d'autre du combiné ; contact dans la colonne gauche ; frein de parking en bas au centre.
        val onPedal: (Int, Float) -> Unit = { role, v ->
            when (role) {
                PedalView.CLUTCH -> sim.inputs.clutch = v
                PedalView.BRAKE -> sim.inputs.brake = v
                PedalView.THROTTLE -> sim.inputs.throttle = v
            }
        }
        val leftW = if (manual) 0.42f else 0.40f
        // Bugatti : bandeau de commandes à gauche du siège, avec la serrure de la Speed Key (dossier de presse)
        val keyAxis = sim.box.modes.axes.indexOfFirst { it.control == "key" }
        val pedX0 = if (keyAxis >= 0) 0.125f else 0f
        pedals = PedalView(this, spec, setOf(PedalView.CLUTCH, PedalView.BRAKE), leftW - pedX0, onPedal)
        throttlePedal = PedalView(this, spec, setOf(PedalView.THROTTLE), 0.20f, onPedal)
        val lamboFlap = spec.ui.ignition == "flap"
        ignition = if (lamboFlap) LamboStartView(this, spec, this) else IgnitionView(this, spec, this)
        handbrake = HandbrakeView(this, spec) { on ->
            sim.inputs.handbrake = on
            audio.core.sfx.play(if (spec.ui.handbrake == "epb") Sfx.Kind.EPB else if (on) Sfx.Kind.HANDBRAKE else Sfx.Kind.HANDBRAKE_OFF)
        }
        handbrake.engaged = sim.inputs.handbrake

        val colR0 = if (paddles) 0.862f else 0.80f
        cabin = CabinView(this, spec, TOP, ROW, LOW, leftW, colR0, BAR)
        cabin.tag = "backdrop"   // décor sous toutes les commandes : exclu du contrôle des chevauchements
        root.add(cabin, 0f, 0f, 1f, 1f)
        root.add(cluster, 0.20f, TOP, 0.80f, ROW)
        if (paddles) {
            paddleL = PaddleView(this, spec, false) { down ->
                // palette gauche maintenue ≥ 0,6 s : rétrogradage multiple (Ferrari, Lamborghini, Porsche…)
                if (down) { paddle(false); root.postDelayed(holdDown, 600) } else root.removeCallbacks(holdDown)
            }
            paddleR = PaddleView(this, spec, true) { down -> if (down) paddle(true) }
            root.add(paddleL!!, 0.142f, TOP + 0.01f, 0.198f, ROW - 0.04f)
            root.add(paddleR!!, 0.802f, TOP + 0.01f, 0.858f, ROW - 0.04f)
        }
        val colR = if (paddles) 0.862f else 0.80f
        root.add(pedals, pedX0, LOW, leftW, 1f)
        if (keyAxis >= 0) {
            speedKey = SpeedKeyView(this) { on -> sim.send(Cmd.Axis(keyAxis, if (on) 1 else -1)); audio.core.sfx.play(Sfx.Kind.KEY) }
            root.add(speedKey!!, 0.008f, LOW + 0.035f, 0.118f, 0.995f)
        }
        root.add(throttlePedal, 0.80f, LOW, 1f, 1f)
        if (lamboFlap) {
            // cache START en 3D (console centrale) : bas, au centre ; frein de parking électrique à côté
            root.add(ignition as View, leftW + 0.005f, LOW, 0.655f, 0.995f)
            root.add(handbrake, 0.66f, LOW + 0.03f, 0.795f, 0.98f)
        } else {
            root.add(ignition as View, 0.01f, TOP + 0.07f, if (paddles) 0.138f else 0.19f, ROW - 0.04f)
            root.add(handbrake, 0.47f, LOW + 0.04f, 0.74f, 0.985f)
        }
        if (manual) {
            shifter = ShifterView(this, spec) { g -> sim.locked { (sim.box as ManualGearbox).tryGear(g, sim.inputs) } }
            if (spec.id == "nissan_skyline_r34_gtr") {
                // R34 : écran multifonction en haut de la console, levier en dessous
                mfd = MfdView(this, cluster.state)
                root.add(mfd!!, colR + 0.004f, TOP, 0.996f, TOP + 0.185f)
                root.add(shifter!!, colR, TOP + 0.19f, 1f, ROW)
            } else root.add(shifter!!, colR, TOP, 1f, ROW)
        } else {
            console = ConsoleView(this, spec) { id ->
                when (id) {
                    "P", "R", "N", "D" -> sim.send(Cmd.Selector(id[0]))
                    "AM" -> sim.send(Cmd.ToggleManual)
                    "MODE" -> sim.send(Cmd.NextMode)
                    "MODE+", "MODE-" -> sim.send(Cmd.Axis(sim.box.modes.mainAxis, if (id == "MODE+") 1 else -1))
                    // touche LAUNCH du pont Ferrari : le départ s'arme dans le programme qui l'autorise, frein + accélérateur
                    "LAUNCH" -> showHint(if (sim.snap.launch > 0) "Launch control armé : relâchez le frein" else "Launch : programme qui l'autorise, pied sur le frein, accélérateur à fond, puis relâchez le frein", 3f)
                    "SRESP" -> sportResponse()
                    "MENU" -> (cluster.renderer as? fr.motorsim.ui.cluster.LfaCluster)?.toggleMenu()
                    "UP" -> sim.send(Cmd.PaddleUp)
                    "DOWN" -> sim.send(Cmd.PaddleDown)
                }
            }
            root.add(console!!, colR, TOP, 0.995f, ROW)
        }

        // barre discrète : retour au catalogue, point d'écoute, vibrations
        val back = chip("◀  ${spec.brand}") { finish() }
        root.add(back, 0.0f, 0.0f, 0.12f, BAR)
        soundBtn = chip("") { audio.core.interior = !audio.core.interior; prefs.edit().putBoolean("interior", audio.core.interior).apply(); refreshChips() }
        vibBtn = chip("") { haptics.enabled = !haptics.enabled; prefs.edit().putBoolean("vibration", haptics.enabled).apply(); refreshChips() }
        lightBtn = chip("") { nightMode = !nightMode; prefs.edit().putBoolean("night", nightMode).apply(); refreshChips() }
        nightMode = prefs.getBoolean("night", false)
        root.add(lightBtn, 0.575f, 0.0f, 0.715f, BAR)
        root.add(soundBtn, 0.72f, 0.0f, 0.86f, BAR)
        root.add(vibBtn, 0.865f, 0.0f, 1f, BAR)
        // commandes de mode secondaires (POWER, DSC, ESP, vitesse de passage…) ; l'axe principal a sa commande
        // sur la console ou le clapet, sauf sur les boîtes manuelles (Mustang, Mégane RS)
        ModeStripView(this, sim.box.modes, includeMain = manual, speed = { sim.snap.speedKmh }) { axis, long ->
            sim.send(Cmd.Axis(axis, 1, long))
        }.takeIf { !it.isEmpty }?.let { modeStrip = it; root.add(it, 0.125f, 0.0f, 0.57f, BAR) }
        refreshChips()

        hint = TextView(this).apply {
            setTextColor(0xFFE8E8E8.toInt()); textSize = 11f; gravity = Gravity.CENTER; maxLines = 1; typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
            alpha = 0f
            // message passager (2 à 5 s) : bandeau sombre posé au-dessus du pédalier, identifié comme superposition
            background = GradientDrawable().apply { cornerRadius = 60f; setColor(0xD80A0A0C.toInt()) }
            tag = "overlay"
        }
        root.add(hint, 0.24f, ROW + 0.006f, 0.76f, LOW - 0.004f)
        // mode diagnostic : masqué par défaut ; appui long sur « ◀ Marque » pour l'afficher ou le masquer
        diag = DiagnosticView(this).apply { tag = "overlay" }
        diagOn = intent.getBooleanExtra("diag", prefs.getBoolean("diagnostic", false))
        diag.visibility = if (diagOn) View.VISIBLE else View.GONE
        sim.telemetryOn = diagOn
        // Huracán : panneau agrandi (rapport du combiné BeamNG), posé sous le combiné pour ne pas le masquer
        if (huracan) root.add(diag, 0.205f, 0.64f, 0.795f, 0.985f) else root.add(diag, 0.21f, 0.085f, 0.79f, 0.33f)
        back.setOnLongClickListener {
            diagOn = !diagOn; prefs.edit().putBoolean("diagnostic", diagOn).apply()
            diag.visibility = if (diagOn) View.VISIBLE else View.GONE
            sim.telemetryOn = diagOn
            showHint(if (diagOn) "Mode diagnostic affiché" else "Mode diagnostic masqué", 1.5f); true
        }
        hint.bringToFront()
        setContentView(root)
        immersive()
        showHint(firstHint(), 5f)
    }

    private fun firstHint(): String = when {
        spec.id == "velosolex_3800" -> "Maintenez le pédalier pour lancer le moteur, puis abaissez le galet"
        spec.ui.ignition == "key" && spec.engine.fuel == Fuel.DIESEL -> "Clé : contact, attendez la fin du préchauffage, puis maintenez la clé"
        spec.ui.ignition == "key" && spec.ui.shifter.bool("startNeedsClutch") -> "Embrayage enfoncé, clé : contact, puis maintenez pour démarrer"
        spec.ui.ignition == "key" -> "Clé : un appui = contact, appui maintenu = démarreur"
        spec.ui.ignition == "flap" -> "Relevez le cache rouge, pied sur le frein, puis START"
        else -> "Pied sur le frein, puis START"
    }

    private lateinit var lightBtn: TextView
    private var nightMode = false

    private fun chip(text: String, onClick: () -> Unit) = TextView(this).apply {
        this.text = text; setTextColor(0xFF9EA0A6.toInt()); textSize = 11f; gravity = Gravity.CENTER
        background = GradientDrawable().apply { cornerRadius = 40f; setColor(0xFF111113.toInt()); setStroke(2, 0xFF222226.toInt()) }
        setOnClickListener { onClick() }
    }

    private fun refreshChips() {
        soundBtn.text = if (audio.core.interior) "Son : habitacle" else "Son : échappement"
        lightBtn.text = if (nightMode) "Feux : allumés (nuit)" else "Feux : éteints (jour)"
        vibBtn.text = if (haptics.enabled) "Vibrations : oui" else "Vibrations : non"
    }

    private fun paddle(up: Boolean) {
        val other = if (up) paddleL else paddleR
        if (other?.pressed == true) sim.send(Cmd.PaddlesBoth) else sim.send(if (up) Cmd.PaddleUp else Cmd.PaddleDown)
    }

    private val huracan get() = spec.id == "lambo_huracan_performante"
    /** Huracán sans ressources BeamNG : un avertissement visible remplace le repli silencieux (une fois par ouverture). */
    private var packWarned = false
    private var startT = 0f
    /** Version et commit inscrits dans l'APK (vérification que l'APK installé est bien celui attendu). */
    private val build by lazy {
        val pi = packageManager.getPackageInfo(packageName, 0)
        @Suppress("DEPRECATION") val code = if (android.os.Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
        "MotorSim ${pi.versionName} (code $code) · commit ${fr.motorsim.BuildConfig.GIT_COMMIT} · ${if (fr.motorsim.BuildConfig.DEBUG) "debug" else "release"} · Android ${android.os.Build.VERSION.RELEASE} / API ${android.os.Build.VERSION.SDK_INT} · ${android.os.Build.MODEL}"
    }

    private lateinit var diag: DiagnosticView
    private var diagOn = false
    private var diagLog = 0f
    private val holdDown = Runnable { if (paddleL?.pressed == true) sim.send(Cmd.PaddleDownHold) }

    private fun diagnostic(s: fr.motorsim.sim.SimSnapshot, dt: Float) {
        val rt = Runtime.getRuntime()
        val heap = (rt.totalMemory() - rt.freeMemory()) / 1048576f
        val native = android.os.Debug.getNativeHeapAllocatedSize() / 1048576f
        val a = audio
        val hr = (cluster.renderer as? fr.motorsim.ui.cluster.HuracanCluster)
        val head = listOf("$build · combiné ${cluster.renderer.javaClass.simpleName}") +
            (if (hr != null) hr.report() + fr.motorsim.ui.cluster.HuracanPack.report() else emptyList())
        diag.lines = head + listOf(
            s.telemetry.ifEmpty { "—" },
            "moteur ${s.rpm.toInt()} tr/min  ·  pédale ${(sim.inputs.throttle * 100).toInt()} %  ·  frein ${(sim.inputs.brake * 100).toInt()} %  ·  liquide ${s.coolant.toInt()} °C",
            "affichage ${"%.0f".format(diag.fps)} i/s  ·  95e centile ${"%.1f".format(diag.p95)} ms  ·  pire ${"%.0f".format(diag.worst)} ms  ·  images > 25 ms : ${diag.late}/${diag.frames}",
            "audio : tampon ${"%.1f".format(a.bufferMs)} ms, calcul ${"%.2f".format(a.renderMsAvg)} ms (maxi ${"%.1f".format(a.renderMsMax)})  ·  sous-alimentations ${a.underruns}",
            "mémoire : tas Java ${"%.0f".format(heap)} Mo  ·  natif ${"%.0f".format(native)} Mo  ·  doigts posés ${touches}",
        )
        diag.invalidate()
        diagLog += dt
        if (diagLog > 2f) { diagLog = 0f; android.util.Log.i("MotorSimDiag", diag.lines.drop(head.size + 2).joinToString("  |  ")); head.forEach { android.util.Log.i("MotorSimDiag", it) } }
    }
    /** Nombre de doigts posés sur l'écran (vérification du multitouch). */
    private var touches = 0
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        touches = if (ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) 0
            else if (ev.actionMasked == android.view.MotionEvent.ACTION_POINTER_UP) ev.pointerCount - 1 else ev.pointerCount
        return super.dispatchTouchEvent(ev)
    }

    private fun showHint(t: String, sec: Float = 2.5f) { hint.text = t; hint.alpha = 1f; hintTimer = sec }

    // ---------- contact ----------
    override fun ignition(on: Boolean) { sim.send(Cmd.Ignition(on)); if (on && spec.ui.ignition == "key") audio.core.sfx.play(Sfx.Kind.KEY) }
    override fun starter(on: Boolean) { sim.inputs.starter = on }
    override fun isOn() = sim.snap.ignition
    override fun isRunning() = sim.snap.running
    override fun startStop() {
        audio.core.sfx.play(Sfx.Kind.BUTTON)
        val s = sim.snap
        when {
            s.running -> sim.send(Cmd.Ignition(false))
            sim.inputs.brake > 0.2f -> { sim.send(Cmd.Ignition(true)); autoCrank = 3.5f }
            !s.ignition -> { sim.send(Cmd.Ignition(true)); showHint("Contact mis — appuyez sur le frein puis START pour démarrer") }
            else -> sim.send(Cmd.Ignition(false))
        }
    }

    // ---------- boucle d'affichage ----------
    override fun doFrame(now: Long) {
        val dt = if (lastFrame == 0L) 1f / 60f else ((now - lastFrame) / 1e9f).coerceIn(0.001f, 0.1f)
        lastFrame = now
        val s = sim.snap
        if (autoCrank > 0f) {
            autoCrank -= dt
            sim.inputs.starter = !s.running && autoCrank > 0f && s.ignition
            if (s.running || autoCrank <= 0f) { sim.inputs.starter = false; autoCrank = 0f }
        }
        while (true) {
            val (ev, x) = sim.uiEvents.poll() ?: break
            haptics.event(ev, x)
            when (ev) {
                SimEvent.STALL -> showHint("Calé !")
                SimEvent.START_DENIED -> showHint(when {
                    spec.trans.type == TransType.MANUAL -> "Enfoncez l'embrayage pour démarrer"
                    else -> "Frein enfoncé et sélecteur sur P ou N pour démarrer"
                })
                SimEvent.GRIND -> showHint("Craquement : débrayez avant de passer le rapport", 1.5f)
                SimEvent.BEEP -> if (!s.running) showHint("Démarrez le moteur d'abord", 1.5f)
                SimEvent.MODE -> if (spec.trans.type != TransType.MANUAL) showHint(s.modeName + if (s.manualMode) " · manuel" else " · auto", 1.2f)
                else -> {}
            }
        }
        // explications des modes, refus (S6 sans DSC OFF, TOP SPEED en roulant…), launch control
        if (s.messageSeq != lastMsgSeq) { lastMsgSeq = s.messageSeq; if (s.message.isNotEmpty()) showHint(s.message, 2.8f) }
        modeStrip?.refresh()
        haptics.tick(dt, s)
        if (spec.id == "velosolex_3800") {
            // VéloSoleX : embrayage centrifuge automatique (pas de commande d'embrayage)
            val k = ((s.rpm - 1700f) / 900f).coerceIn(0f, 1f)
            sim.inputs.clutch = 1f - k * k * (3f - 2f * k)
        }
        if (s.ignition) ignitionTime += dt else ignitionTime = 0f
        if (s.running) runTime += dt else runTime = 0f

        val cs = cluster.state
        cs.rpm = s.rpm; cs.speed = s.speedKmh; cs.gear = s.gearLabel; cs.selector = s.selector; cs.manual = s.manualMode
        cs.mode = s.modeIndex; cs.modeName = s.modeName; cs.modeSummary = s.modeSummary
        cs.tcActive = s.tcActive; cs.escOff = s.escOff; cs.launch = s.launch
        cs.running = s.running; cs.ignition = s.ignition; cs.cranking = s.cranking; cs.coolant = s.coolant; cs.fuel = s.fuel
        cs.boost = s.boost; cs.odometer = s.odometer; cs.trip = s.trip; cs.glow = s.glow; cs.oilWarn = s.oilWarn; cs.battWarn = s.battWarn
        cs.handbrake = sim.inputs.handbrake; cs.parkLock = s.parkLock; cs.upHint = s.upHint; cs.downHint = s.downHint
        cs.limiter = s.limiter; cs.shifting = s.shifting; cs.throttle = s.throttle
        cs.ignitionTime = ignitionTime; cs.runTime = runTime; cs.clock = clock(); cs.interiorView = audio.core.interior; cs.night = nightMode
        cluster.dt = dt
        cluster.invalidate()
        ignition.refresh(s.ignition, s.cranking)
        ignition.setMode(s.modeIndex)
        shifter?.syncGear(s.gear)
        shifter?.night = nightMode
        if (srespUntil > 0L) {
            val left = (srespUntil - android.os.SystemClock.uptimeMillis()) / 1000f
            if (left <= 0f || !s.running) { srespUntil = 0L; sim.box.modes.axes.indexOfFirst { it.id == "sresp" }.let { a -> if (a >= 0 && sim.box.modes.cur(a) == 1) sim.send(Cmd.Axis(a, 1)) } }
            console?.sportResponse = left.coerceAtLeast(0f); cs.sportResponse = left.coerceAtLeast(0f)
        } else if (cs.sportResponse != 0f) { cs.sportResponse = 0f; console?.sportResponse = 0f }
        mfd?.let { if (s.ignition != mfdOn) { mfdOn = s.ignition; it.invalidate() } }
        cabin.night = nightMode; speedKey?.night = nightMode; cabin.glow = if (nightMode && sim.snap.ignition) 1f else 0f
        console?.let { c ->
            if (c.selector != s.selector || c.manual != s.manualMode || c.mode != s.modeIndex || c.modeLabel != s.modeName || c.launch != s.launch || c.ignition != s.ignition) {
                c.selector = s.selector; c.manual = s.manualMode; c.mode = s.modeIndex; c.modeLabel = s.modeName; c.launch = s.launch; c.ignition = s.ignition; c.invalidate()
            }
        }
        diag.frame(dt)
        if (diagOn) diagnostic(s, dt)
        if (huracan && !packWarned) {
            startT += dt
            val P = fr.motorsim.ui.cluster.HuracanPack
            if (startT > 1.5f && !P.isLoading && P.data == null) {
                packWarned = true
                val why = if (P.status == "absent") "ressources BeamNG non importées" else "ressources BeamNG : ${P.status}"
                showHint("CORSA : combiné de secours ($why)", 6f)
                android.util.Log.w("MotorSimDiag", "Huracán : combiné CORSA de secours — $why · ${P.report().joinToString(" | ")}")
            } else if (P.data != null) packWarned = true
        }
        if (hintTimer > 0f) { hintTimer -= dt; if (hintTimer < 0.5f) hint.alpha = (hintTimer / 0.5f).coerceAtLeast(0f) }
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onResume() {
        super.onResume()
        audio.start()
        lastFrame = 0L
        Choreographer.getInstance().postFrameCallback(this)
        immersive()
    }

    override fun onPause() {
        super.onPause()
        Choreographer.getInstance().removeFrameCallback(this)
        audio.stop()
        sim.shutdown()
    }

    override fun onDestroy() { super.onDestroy(); haptics.release() }

    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) immersive() }

    @Suppress("DEPRECATION")
    private fun immersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
        }
    }
}
