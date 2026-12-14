package fr.motorsim

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import fr.motorsim.sim.Cmd
import fr.motorsim.ui.MenuActivity
import fr.motorsim.ui.SimActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.Duration

/** Captures d'écran rendues sur la JVM (Robolectric, rendu natif) pour contrôler l'interface. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land-xhdpi")
class ScreenshotTest {
    private val out = File(System.getProperty("motorsim.shotdir") ?: "build/screenshots").apply { mkdirs() }

    private fun save(v: android.view.View, name: String) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        // sous Robolectric, invalidate() ne redessine pas : on laisse les aiguilles se stabiliser
        repeat(90) { v.draw(Canvas(b)) }
        v.draw(Canvas(b))
        FileOutputStream(File(out, "$name.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("PNG -> ${File(out, "$name.png").absolutePath}")
    }

    private fun frames(sec: Float) {
        val n = (sec * 60).toInt()
        repeat(n) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
    }

    private fun shoot(id: String, setup: (SimActivity) -> Unit = {}) {
        org.robolectric.shadows.ShadowChoreographer.setPaused(true)
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val ctl = Robolectric.buildActivity(SimActivity::class.java, Intent().putExtra("vehicle", id)).setup()
        val a = ctl.get()
        val simF = SimActivity::class.java.getDeclaredField("sim").apply { isAccessible = true }
        val sim = simF.get(a) as fr.motorsim.sim.SimCore
        frames(0.3f)
        save(a.window.decorView, "${id}_0_off")
        // contact + démarrage + régime (on fait avancer la mécanique à la main : pas d'audio sous Robolectric)
        sim.inputs.brake = 1f; sim.inputs.clutch = 1f
        sim.send(Cmd.Ignition(true))
        repeat(150) { sim.advance(0.02f) }
        frames(3.2f)
        save(a.window.decorView, "${id}_1_contact")
        sim.inputs.starter = true
        repeat(200) { sim.advance(0.01f); if (sim.pt.running) return@repeat }
        sim.inputs.starter = false
        repeat(100) { sim.advance(0.01f) }
        setup(a)
        sim.inputs.throttle = 0.7f
        repeat(40) { sim.advance(0.01f) }
        frames(1.5f)
        println("$id : running=${sim.pt.running} rpm=${sim.pt.rpm} needle-dt=${a.javaClass.getDeclaredField("cluster").apply { isAccessible = true }.get(a).let { (it as fr.motorsim.ui.ClusterView).dt }}")
        save(a.window.decorView, "${id}_2_running")
        ctl.pause().stop().destroy()
    }

    @Test fun golf() = shoot("vw_golf4_tdi130")
    @Test fun p208() = shoot("peugeot_208_puretech110")
    @Test fun huracan() = shoot("lambo_huracan_performante")
    @Test fun aventador() = shoot("lambo_aventador_ultimae")

    /** Une capture « moteur tournant » par véhicule du catalogue (contrôle visuel rapide). */
    @Test fun catalog() {
        val ids = (System.getProperty("motorsim.shots") ?: "").split(',').filter { it.isNotBlank() }
        for (id in ids) shootRunning(id)
    }

    private fun shootRunning(idMode: String) {
        // format : id[:nombre d'appuis MODE[:axe+axe…[:secondes de roulage en D]]] (ex. bmw_m5_e60:0:power+dsc:4)
        val parts = idMode.split(":")
        val id = parts[0]; val modeN = parts.getOrNull(1)?.toInt() ?: 0
        val extra = parts.getOrNull(2)?.split("+")?.filter { it.isNotBlank() } ?: emptyList()
        org.robolectric.shadows.ShadowChoreographer.setPaused(true)
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val ctl = Robolectric.buildActivity(SimActivity::class.java, Intent().putExtra("vehicle", id)).setup()
        val a = ctl.get()
        val sim = SimActivity::class.java.getDeclaredField("sim").apply { isAccessible = true }.get(a) as fr.motorsim.sim.SimCore
        sim.inputs.brake = 1f; sim.inputs.clutch = 1f
        sim.send(Cmd.Ignition(true))
        repeat(150) { sim.advance(0.02f) }
        sim.inputs.starter = true
        repeat(200) { sim.advance(0.01f) }
        sim.inputs.starter = false
        repeat(100) { sim.advance(0.01f) }
        repeat(modeN) { sim.send(Cmd.NextMode) }
        for (ax in extra) sim.send(Cmd.Axis(sim.box.modes.axes.indexOfFirst { it.id == ax }, 1))
        val drive = parts.getOrNull(3)?.toFloatOrNull() ?: 0f
        if (drive > 0f) {
            // roulage : D engagé, frein relâché, accélération modérée ; l'aide affichée au démarrage est masquée
            sim.send(Cmd.Selector('D')); repeat(30) { sim.advance(0.01f) }
            sim.inputs.handbrake = false; sim.inputs.brake = 0f; sim.inputs.clutch = 0f
            sim.inputs.throttle = 0.45f
            repeat((drive * 100).toInt()) { sim.advance(0.01f) }
            sim.inputs.throttle = 0f
            repeat(80) { sim.advance(0.01f) }
            SimActivity::class.java.getDeclaredField("hintTimer").apply { isAccessible = true }.setFloat(a, 0.01f)
            (SimActivity::class.java.getDeclaredField("handbrake").apply { isAccessible = true }.get(a) as fr.motorsim.ui.HandbrakeView).engaged = false
        } else {
            sim.inputs.throttle = 0.6f
            repeat(40) { sim.advance(0.01f) }
        }
        frames(if (drive > 0f) 6f else 1.5f)
        if (System.getProperty("motorsim.trace") != null) println("$id : ${sim.pt.rpm.toInt()} tr/min, ${sim.pt.speedKmh.toInt()} km/h, rapport ${sim.pt.gear}, ${sim.snap.telemetry}")
        save(a.window.decorView, "cat_${id}_m$modeN" + (if (extra.isEmpty()) "" else "_" + extra.joinToString("_")) + if (drive > 0f) "_drive" else "")
        ctl.pause().stop().destroy()
    }

    /**
     * Planche de contrôle V14 : pour chaque véhicule demandé (-Dmotorsim.planche=id,id… ou « all »), états
     * OFF, contact, moteur tournant de jour, de nuit, chaque position réelle du mode principal, puis extinction.
     * Les images sont assemblées ensuite (script docs) ; ce sont des rendus JVM, pas des captures d'appareil.
     */
    @Test fun planche() {
        val arg = System.getProperty("motorsim.planche") ?: return
        val ids = if (arg == "all") File("src/main/assets/vehicles").list()!!.sorted() else arg.split(',').filter { it.isNotBlank() }
        val dir = File(out, "planche").apply { mkdirs() }
        for (id in ids) {
            org.robolectric.shadows.ShadowChoreographer.setPaused(true)
            org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            val ctl = Robolectric.buildActivity(SimActivity::class.java, Intent().putExtra("vehicle", id)).setup()
            val a = ctl.get()
            val sim = SimActivity::class.java.getDeclaredField("sim").apply { isAccessible = true }.get(a) as fr.motorsim.sim.SimCore
            val nightF = SimActivity::class.java.getDeclaredField("nightMode").apply { isAccessible = true }
            val hintF = SimActivity::class.java.getDeclaredField("hintTimer").apply { isAccessible = true }
            val chips = SimActivity::class.java.getDeclaredMethod("refreshChips").apply { isAccessible = true }
            fun shot(tag: String) { chips.invoke(a); hintF.setFloat(a, 0.01f); frames(0.4f); savePlanche(a.window.decorView, File(dir, "${id}__$tag.png")) }
            nightF.setBoolean(a, false)
            frames(0.3f); shot("1_off")
            sim.inputs.brake = 1f; sim.inputs.clutch = 1f
            sim.send(Cmd.Ignition(true)); repeat(150) { sim.advance(0.02f) }; frames(3f); shot("2_contact")
            sim.inputs.starter = true; repeat(200) { sim.advance(0.01f) }; sim.inputs.starter = false
            repeat(150) { sim.advance(0.01f) }; frames(1.5f); shot("3_jour")
            nightF.setBoolean(a, true); frames(0.5f); shot("4_nuit"); nightF.setBoolean(a, false)
            val ax = sim.box.modes.mainAxis
            if (ax >= 0) {
                val n = sim.box.modes.axes[ax].options.size.coerceAtMost(6)
                for (i in 0 until n) {
                    if (i > 0) { sim.send(Cmd.Axis(ax, 1)); repeat(30) { sim.advance(0.02f) } }
                    frames(1.2f); shot("5_mode${i}_" + sim.box.modes.axes[ax].options[sim.box.modes.cur(ax)].name.replace(Regex("[^A-Za-z0-9+]"), ""))
                }
            }
            sim.send(Cmd.Ignition(false)); repeat(100) { sim.advance(0.02f) }; frames(2f); shot("6_extinction")
            ctl.pause().stop().destroy()
        }
    }

    private fun savePlanche(v: android.view.View, f: File) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        repeat(30) { v.draw(Canvas(b)) }
        FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun menu() {
        val ctl = Robolectric.buildActivity(MenuActivity::class.java).setup()
        val a = ctl.get()
        frames(2.5f)
        save(a.window.decorView, "menu_0")
        val sel = MenuActivity::class.java.getDeclaredMethod("select", fr.motorsim.model.VehicleSpec::class.java, Boolean::class.java).apply { isAccessible = true }
        val ids = (System.getProperty("motorsim.menu") ?: "ferrari_f40,citroen_2cv6,porsche_carrera_gt,velosolex_3800").split(',')
        for ((i, id) in ids.withIndex()) {
            val v = fr.motorsim.ui.VehicleRepository.all(a).first { it.id == id }
            sel.invoke(a, v, true)
            frames(0.25f); save(a.window.decorView, "menu_${i + 1}a_transition")
            frames(2.5f); save(a.window.decorView, "menu_${i + 1}_$id")
        }
    }
}
