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
    private var shifter: ShifterView? = null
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
    private val clockFmt = SimpleDateFormat("HH:mm", Locale.FRANCE)
    private val prefs by lazy { getSharedPreferences("motorsim", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        fr.motorsim.ui.cluster.Fonts.init(assets)
        spec = VehicleRepository.byId(this, intent.getStringExtra("vehicle") ?: "vw_golf4_tdi130")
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
        pedals = PedalView(this, spec) { role, v ->
            when (role) {
                PedalView.CLUTCH -> sim.inputs.clutch = v
                PedalView.BRAKE -> sim.inputs.brake = v
                PedalView.THROTTLE -> sim.inputs.throttle = v
            }
        }
        val lamboFlap = spec.ui.ignition == "flap"
        ignition = if (lamboFlap) LamboStartView(this, spec, this) { next ->
            if (next) sim.send(Cmd.NextMode) else repeat(spec.trans.modes.size - 1) { sim.send(Cmd.NextMode) }
        } else IgnitionView(this, spec, this)
        handbrake = HandbrakeView(this, spec) { on ->
            sim.inputs.handbrake = on
            audio.core.sfx.play(if (spec.ui.handbrake == "epb") Sfx.Kind.EPB else if (on) Sfx.Kind.HANDBRAKE else Sfx.Kind.HANDBRAKE_OFF)
        }
        handbrake.engaged = sim.inputs.handbrake

        if (paddles) {
            root.add(cluster, 0.085f, 0.015f, 0.695f, 0.6f)
            paddleL = PaddleView(this, spec, false) { down ->
                // palette gauche maintenue ≥ 0,6 s : rétrogradage multiple (Ferrari, Lamborghini, Porsche…)
                if (down) { paddle(false); root.postDelayed(holdDown, 600) } else root.removeCallbacks(holdDown)
            }
            paddleR = PaddleView(this, spec, true) { down -> if (down) paddle(true) }
            root.add(paddleL!!, 0.005f, 0.07f, 0.08f, 0.56f)
            root.add(paddleR!!, 0.70f, 0.07f, 0.775f, 0.56f)
        } else root.add(cluster, 0.03f, 0.015f, 0.70f, 0.6f)
        if (lamboFlap) {
            // cache START en 3D : zone élargie, les deux pédales tiennent dans moins de largeur
            root.add(pedals, 0.02f, 0.6f, 0.46f, 1f)
            root.add(ignition as View, 0.465f, 0.605f, 0.795f, 0.995f)
        } else {
            root.add(pedals, 0.02f, 0.6f, 0.56f, 1f)
            root.add(ignition as View, 0.575f, 0.64f, 0.71f, 0.98f)
        }
        if (manual) {
            shifter = ShifterView(this, spec) { g -> sim.locked { (sim.box as ManualGearbox).tryGear(g, sim.inputs) } }
            root.add(shifter!!, 0.72f, 0.09f, 1f, 0.74f)
            root.add(handbrake, 0.74f, 0.75f, 0.99f, 0.99f)
        } else {
            console = ConsoleView(this, spec) { id ->
                when (id) {
                    "P", "R", "N", "D" -> sim.send(Cmd.Selector(id[0]))
                    "AM" -> sim.send(Cmd.ToggleManual)
                    "MODE" -> sim.send(Cmd.NextMode)
                    "UP" -> sim.send(Cmd.PaddleUp)
                    "DOWN" -> sim.send(Cmd.PaddleDown)
                }
            }
            root.add(console!!, 0.80f, 0.09f, 0.99f, 0.74f)
            root.add(handbrake, 0.80f, 0.76f, 0.99f, 0.99f)
        }

        // barre discrète : retour au catalogue, point d'écoute, vibrations
        val back = chip("◀  ${spec.brand}") { finish() }
        root.add(back, 0.0f, 0.0f, 0.12f, 0.07f)
        soundBtn = chip("") { audio.core.interior = !audio.core.interior; prefs.edit().putBoolean("interior", audio.core.interior).apply(); refreshChips() }
        vibBtn = chip("") { haptics.enabled = !haptics.enabled; prefs.edit().putBoolean("vibration", haptics.enabled).apply(); refreshChips() }
        lightBtn = chip("") { nightMode = !nightMode; prefs.edit().putBoolean("night", nightMode).apply(); refreshChips() }
        nightMode = prefs.getBoolean("night", false)
        root.add(lightBtn, 0.575f, 0.0f, 0.715f, 0.075f)
        root.add(soundBtn, 0.72f, 0.0f, 0.86f, 0.075f)
        root.add(vibBtn, 0.865f, 0.0f, 1f, 0.075f)
        // commandes de mode secondaires (POWER, DSC, ESP, vitesse de passage…) ; l'axe principal a sa commande
        // sur la console ou le clapet, sauf sur les boîtes manuelles (Mustang, Mégane RS)
        ModeStripView(this, sim.box.modes, includeMain = manual, speed = { sim.snap.speedKmh }) { axis, long ->
            sim.send(Cmd.Axis(axis, 1, long))
        }.takeIf { !it.isEmpty }?.let { modeStrip = it; root.add(it, 0.125f, 0.0f, 0.57f, 0.075f) }
        refreshChips()

        hint = TextView(this).apply {
            setTextColor(0xFFE8E8E8.toInt()); textSize = 11f; gravity = Gravity.CENTER; maxLines = 1; typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
            alpha = 0f
        }
        root.add(hint, 0.04f, 0.60f, 0.56f, 0.66f)
        // ligne de télémétrie de la boîte : ce que fait réellement la transmission (touchez pour masquer)
        telemetry = TextView(this).apply {
            setTextColor(0xFF8C9096.toInt()); textSize = 9.5f; gravity = Gravity.CENTER; maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
            setOnClickListener { showTelemetry = !showTelemetry; prefs.edit().putBoolean("telemetry", showTelemetry).apply(); if (!showTelemetry) showHint("Télémétrie masquée : touchez ici pour l'afficher", 2f) }
        }
        showTelemetry = prefs.getBoolean("telemetry", true)
        root.add(telemetry, 0.04f, 0.60f, 0.56f, 0.645f)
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

    private lateinit var telemetry: TextView
    private var showTelemetry = true
    private val holdDown = Runnable { if (paddleL?.pressed == true) sim.send(Cmd.PaddleDownHold) }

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
        cs.ignitionTime = ignitionTime; cs.runTime = runTime; cs.clock = clockFmt.format(Date()); cs.interiorView = audio.core.interior; cs.night = nightMode
        cluster.dt = dt
        cluster.invalidate()
        ignition.refresh(s.ignition, s.cranking)
        ignition.setMode(s.modeIndex)
        shifter?.syncGear(s.gear)
        shifter?.night = nightMode
        console?.let { c ->
            if (c.selector != s.selector || c.manual != s.manualMode || c.mode != s.modeIndex || c.modeLabel != s.modeName) {
                c.selector = s.selector; c.manual = s.manualMode; c.mode = s.modeIndex; c.modeLabel = s.modeName; c.invalidate()
            }
        }
        val tText = if (showTelemetry) s.telemetry else "· · ·"
        if (telemetry.text != tText) telemetry.text = tText
        telemetry.alpha = if (hintTimer > 0f) 0f else if (showTelemetry) 1f else 0.35f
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
