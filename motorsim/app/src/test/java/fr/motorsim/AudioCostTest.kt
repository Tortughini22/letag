package fr.motorsim

import fr.motorsim.audio.AudioCore
import fr.motorsim.model.VehicleLoader
import fr.motorsim.sim.Cmd
import fr.motorsim.sim.SimCore
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Coût du fil audio (simulation mécanique + synthèse), mesuré sur la JVM : octets alloués par seconde de son
 * (chaque objet créé dans ce fil temps réel finit en travail pour le ramasse-miettes) et temps de calcul par tampon.
 * Le temps JVM n'est pas celui d'un téléphone ; il sert à comparer les véhicules et à repérer les régressions.
 */
class AudioCostTest {
    private val assets = File("src/main/assets/vehicles")
    private val mx = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
    private val getAlloc = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
    private fun allocated() = getAlloc.invoke(mx, Thread.currentThread().id) as Long

    @Test fun audioThreadCost() {
        val ids = (System.getProperty("motorsim.shots") ?: "mercedes_c63_amg_w204,porsche_911_turbo_s_992,lambo_huracan_performante,vw_golf4_tdi130,ferrari_458_speciale,bmw_m5_e60")
            .split(',').filter { it.isNotBlank() }.map { it.substringBefore(':') }
        val sb = StringBuilder(); var worst = 0L
        for (id in ids) {
            val sim = SimCore(VehicleLoader.parse(id, File(assets, "$id/vehicle.json").readText()))
            val sr = 48000; val frames = 1024
            val core = AudioCore(sim, sr); val buf = FloatArray(frames * 2)
            fun run(sec: Float) = repeat((sec * sr / frames).toInt()) { core.render(buf, frames) }
            sim.inputs.brake = 1f; sim.inputs.clutch = 1f; sim.send(Cmd.Ignition(true)); run(0.5f + sim.spec.engine.glowPlugSec)
            sim.inputs.starter = true; var g = 0f; while (!sim.pt.running && g < 4f) { run(0.05f); g += 0.05f }; sim.inputs.starter = false
            sim.inputs.clutch = 0f; sim.inputs.brake = 0f; sim.send(Cmd.Selector('D'))
            sim.inputs.throttle = 0.6f; run(3f)    // chauffe JIT
            val n = (4f * sr / frames).toInt()
            val b0 = allocated(); val t0 = System.nanoTime()
            repeat(n) { i -> sim.inputs.throttle = if ((i / 40) % 2 == 0) 0.8f else 0.1f; core.render(buf, frames) }
            val bytesPerSec = (allocated() - b0) / 4
            val msPerBuf = (System.nanoTime() - t0) / 1e6 / n
            worst = maxOf(worst, bytesPerSec)
            sb.append("%-28s %7d Ko/s alloués   %.2f ms de calcul par tampon de %.1f ms\n".format(id, bytesPerSec / 1024, msPerBuf, frames * 1000.0 / sr))
        }
        File("build/sim-wav").mkdirs(); File("build/sim-wav/audio_cost.txt").writeText(sb.toString())
        println(sb)
        assertTrue("allocations du fil audio raisonnables (${worst / 1024} Ko/s)", worst < 64 * 1024)
    }
}
