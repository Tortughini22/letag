package fr.motorsim

import fr.motorsim.audio.AudioCore
import fr.motorsim.model.TransType
import fr.motorsim.model.VehicleLoader
import fr.motorsim.model.VehicleSpec
import fr.motorsim.sim.Cmd
import fr.motorsim.sim.ManualGearbox
import fr.motorsim.sim.SimCore
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

/**
 * Banc d'essai sur la JVM : vérifie la cohérence de la simulation (démarrage, calage, 0-100,
 * vitesse max, passages) et génère des enregistrements WAV de démonstration de la synthèse.
 */
class SimScenarioTest {
    private val assets = File("src/main/assets/vehicles")
    private val outDir = File(System.getProperty("motorsim.wavdir") ?: "build/sim-wav").apply { mkdirs() }

    private fun load(id: String): VehicleSpec = VehicleLoader.parse(id, File(assets, "$id/vehicle.json").readText())

    /** Pilote automatisé qui enregistre éventuellement le son. */
    inner class Driver(val spec: VehicleSpec, wav: String?) {
        val sim = SimCore(spec)
        val sr = 48000
        val core = AudioCore(sim, sr)
        val frames = 240
        val buf = FloatArray(frames * 2)
        val pcm = if (wav != null) java.io.ByteArrayOutputStream() else null
        val name = wav
        var t = 0f
        fun run(sec: Float, each: (Float) -> Unit = {}) {
            val n = (sec * sr / frames).toInt()
            repeat(n) {
                each(t)
                core.render(buf, frames)
                t += frames / sr.toFloat()
                if (pcm != null) for (x in buf) { val v = (x.coerceIn(-1f, 1f) * 32767).toInt(); pcm.write(v and 0xFF); pcm.write((v shr 8) and 0xFF) }
            }
        }
        fun start() {
            sim.inputs.brake = 1f; sim.inputs.clutch = 1f
            sim.send(Cmd.Ignition(true)); run(0.3f)
            run(spec.engine.glowPlugSec + 0.2f)
            sim.inputs.starter = true
            var guard = 0f
            while (!sim.pt.running && guard < 4f) { run(0.05f); guard += 0.05f }
            sim.inputs.starter = false
            sim.inputs.clutch = 0f; sim.inputs.brake = 0f
        }
        fun save() {
            val data = pcm?.toByteArray() ?: return
            val f = File(outDir, "$name.wav")
            RandomAccessFile(f, "rw").use { r ->
                r.setLength(0)
                fun i32(v: Int) { r.write(v and 0xFF); r.write((v shr 8) and 0xFF); r.write((v shr 16) and 0xFF); r.write((v shr 24) and 0xFF) }
                fun i16(v: Int) { r.write(v and 0xFF); r.write((v shr 8) and 0xFF) }
                r.writeBytes("RIFF"); i32(36 + data.size); r.writeBytes("WAVEfmt "); i32(16); i16(1); i16(2); i32(sr); i32(sr * 4); i16(4); i16(16)
                r.writeBytes("data"); i32(data.size); r.write(data)
            }
            println("WAV -> ${f.absolutePath}")
        }
        fun log(tag: String) = println(String.format("%-28s t=%5.2fs rpm=%5.0f v=%6.1f km/h gear=%s run=%s", tag, t, sim.pt.rpm, sim.pt.speedKmh, sim.box.gearLabel(), sim.pt.running))
    }

    private fun peakCheck(d: Driver) {
        val data = d.pcm?.toByteArray() ?: return
        var peak = 0; var i = 0
        while (i + 1 < data.size) { val v = (data[i].toInt() and 0xFF) or (data[i + 1].toInt() shl 8); peak = maxOf(peak, kotlin.math.abs(v.toShort().toInt())); i += 2 }
        println("  crête audio = ${peak / 327.67f} %")
        assertTrue("silence ?", peak > 1000)
    }

    @Test fun golfManual() {
        val d = Driver(load("vw_golf4_tdi130"), "golf4_tdi_demo")
        d.start(); d.log("démarré")
        assertTrue(d.sim.pt.running)
        d.sim.inputs.brake = 0f
        d.run(2.5f); d.log("ralenti")
        // coups de gaz au point mort
        d.run(1.2f) { t -> d.sim.inputs.throttle = if ((t * 2).toInt() % 2 == 0) 1f else 0f }
        d.sim.inputs.throttle = 0f; d.run(1.5f); d.log("après coups de gaz")
        // calage volontaire : 1ère, embrayage lâché d'un coup sans gaz
        d.sim.inputs.clutch = 1f; d.run(0.3f)
        (d.sim.box as ManualGearbox).tryGear(1, d.sim.inputs)
        d.sim.inputs.handbrake = true; d.sim.inputs.clutch = 0f; d.run(1.5f); d.log("embrayage lâché (frein à main)")
        assertTrue("devrait caler", !d.sim.pt.running)
        d.sim.inputs.clutch = 1f; d.start(); d.sim.inputs.clutch = 1f; d.sim.inputs.handbrake = false; d.run(1f)
        // départ normal
        val box = d.sim.box as ManualGearbox
        box.tryGear(1, d.sim.inputs)
        var t0 = d.t; var reached100 = -1f
        var g = 1
        d.run(30f) { _ ->
            val pt = d.sim.pt
            if (reached100 < 0 && pt.speedKmh >= 100f) reached100 = d.t - t0
            if (g == 1 && pt.speedKmh < 12f) {
                d.sim.inputs.throttle = 0.6f
                d.sim.inputs.clutch = (d.sim.inputs.clutch - 0.004f).coerceAtLeast(0f)
            } else if (pt.rpm > 4300f && g < 6 && d.sim.inputs.clutch < 0.05f) {
                d.sim.inputs.throttle = 0f; d.sim.inputs.clutch = 1f
                g++; box.tryGear(g, d.sim.inputs)
            } else {
                d.sim.inputs.clutch = (d.sim.inputs.clutch - 0.05f).coerceAtLeast(0f)
                if (d.sim.inputs.clutch < 0.3f) d.sim.inputs.throttle = 1f
            }
        }
        d.log("après 30 s plein gaz")
        println("  0-100 km/h Golf IV TDI : ${reached100}s (constructeur 9,0 s)")
        assertTrue(reached100 in 7f..14f)
        // freinage, rétrogradage, arrêt, coupure
        d.sim.inputs.throttle = 0f; d.sim.inputs.brake = 0.6f
        d.run(6f) { _ ->
            val pt = d.sim.pt
            if (pt.rpm < 1300f && g > 1) { d.sim.inputs.clutch = 1f; g--; box.tryGear(g, d.sim.inputs) } else if (g > 1) d.sim.inputs.clutch = 0f
            if (pt.speedKmh < 15f) { d.sim.inputs.clutch = 1f; box.tryGear(0, d.sim.inputs) }
        }
        d.log("arrêt")
        d.sim.send(fr.motorsim.sim.Cmd.Ignition(false)); d.run(2f); d.log("coupé")
        d.save(); peakCheck(d)
    }

    private fun autoLaunch(id: String, expect: Float, wav: String) {
        val d = Driver(load(id), wav)
        d.start(); d.log("démarré")
        assertTrue(d.sim.pt.running)
        d.run(2f); d.log("ralenti à froid")
        d.run(1.5f) { t -> d.sim.inputs.throttle = if (t % 1f < 0.4f) 1f else 0f }
        d.sim.inputs.throttle = 0f; d.run(1f)
        d.sim.inputs.brake = 1f
        d.sim.send(Cmd.PaddleUp); d.run(0.3f); d.log("D engagé")
        d.sim.inputs.brake = 0f; d.sim.inputs.handbrake = false
        val t0 = d.t; var r100 = -1f; var r200 = -1f; var lastGear = 0
        d.run(25f) { _ ->
            d.sim.inputs.throttle = 1f
            val pt = d.sim.pt
            if (r100 < 0 && pt.speedKmh >= 100f) r100 = d.t - t0
            if (r200 < 0 && pt.speedKmh >= 200f) r200 = d.t - t0
            if (pt.gear != lastGear) { lastGear = pt.gear; d.log("  rapport") }
        }
        d.log("après 25 s plein gaz")
        println("  0-100 ${d.spec.displayName}: ${r100}s / 0-200 : ${r200}s (constructeur 0-100 $expect s)")
        assertTrue(r100 > 0 && r100 < expect * 1.8f)
        d.sim.inputs.throttle = 0f; d.sim.inputs.brake = 0.8f
        d.run(9f)
        d.log("freinage")
        d.sim.inputs.brake = 0f
        d.save(); peakCheck(d)
    }

    @Test fun huracan() = autoLaunch("lambo_huracan_performante", 2.9f, "huracan_performante_demo")
    @Test fun aventador() = autoLaunch("lambo_aventador_ultimae", 2.8f, "aventador_ultimae_demo")

    @Test fun p208() {
        val d = Driver(load("peugeot_208_puretech110"), "peugeot208_demo")
        d.sim.inputs.clutch = 0f
        d.sim.send(Cmd.Ignition(true)); d.run(0.3f)
        d.sim.inputs.starter = true; d.run(1f); d.sim.inputs.starter = false
        assertTrue("démarrage refusé sans embrayage", !d.sim.pt.running)
        d.start(); assertTrue(d.sim.pt.running); d.run(2f); d.log("ralenti")
        d.sim.inputs.handbrake = false; d.sim.inputs.brake = 0f
        val box = d.sim.box as ManualGearbox
        d.sim.inputs.clutch = 1f; box.tryGear(1, d.sim.inputs)
        var g = 1; val t0 = d.t; var r100 = -1f
        d.run(25f) { _ ->
            val pt = d.sim.pt
            if (r100 < 0 && pt.speedKmh >= 100f) r100 = d.t - t0
            if (g == 1 && pt.speedKmh < 10f) { d.sim.inputs.throttle = 0.5f; d.sim.inputs.clutch = (d.sim.inputs.clutch - 0.005f).coerceAtLeast(0f) }
            else if (pt.rpm > 5900f && g < 6 && d.sim.inputs.clutch < 0.05f) { d.sim.inputs.throttle = 0f; d.sim.inputs.clutch = 1f; g++; box.tryGear(g, d.sim.inputs) }
            else { d.sim.inputs.clutch = (d.sim.inputs.clutch - 0.05f).coerceAtLeast(0f); if (d.sim.inputs.clutch < 0.3f) d.sim.inputs.throttle = 1f }
        }
        d.log("fin")
        println("  0-100 208 PureTech 110 : ${r100}s (constructeur 9,6 s)")
        assertTrue(r100 in 7f..15f)
        d.save(); peakCheck(d)
    }

    @Test fun allVehiclesLoadAndIdle() {
        for (dir in assets.listFiles()!!.sortedBy { it.name }) {
            if (!File(dir, "vehicle.json").exists()) continue
            val spec = VehicleLoader.parse(dir.name, File(dir, "vehicle.json").readText())
            val d = Driver(spec, null)
            d.start()
            d.run(3f)
            val ok = d.sim.pt.running && kotlin.math.abs(d.sim.pt.rpm - d.sim.pt.idleTarget()) < 400f
            println(String.format("%-34s idle=%5.0f (cible %5.0f) %s  %s", dir.name, d.sim.pt.rpm, d.sim.pt.idleTarget(), if (ok) "OK" else "ÉCHEC", spec.trans.type))
            assertTrue("${dir.name} ne tient pas le ralenti", ok)
            // montée en régime au point mort jusqu'au rupteur
            var maxRpm = 0f
            if (spec.trans.type == TransType.MANUAL) d.sim.inputs.clutch = 1f
            d.run(3f) { d.sim.inputs.throttle = 1f; maxRpm = maxOf(maxRpm, d.sim.pt.rpm) }
            d.sim.inputs.throttle = 0f
            assertTrue("${dir.name} rupteur", maxRpm > spec.engine.limiterRpm * 0.97f && maxRpm < spec.engine.limiterRpm * 1.06f)
        }
    }
}
