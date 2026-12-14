package fr.motorsim

import fr.motorsim.model.TransType
import fr.motorsim.model.VehicleLoader
import fr.motorsim.sim.AutomatedGearbox
import fr.motorsim.sim.Cmd
import fr.motorsim.sim.SimCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Logique interne des boîtes (V11) : présélection des deux demi-boîtes d'une DCT, file des palettes,
 * rétrogradage multiple palette maintenue, kickdown, roue libre PDK, coup de gaz de la 7G-Tronic.
 * Ces tests vérifient le modèle, pas une mesure sur voiture réelle.
 */
class GearboxLogicTest {
    private val assets = File("src/main/assets/vehicles")
    private fun sim(id: String) = SimCore(VehicleLoader.parse(id, File(assets, "$id/vehicle.json").readText()))
    private val trace = System.getProperty("motorsim.trace") != null

    private fun SimCore.run(sec: Float, each: (SimCore) -> Unit = {}) {
        var t = 0f
        while (t < sec) { each(this); advance(0.005f); t += 0.005f }
    }
    private fun SimCore.axis(id: String) = box.modes.axes.indexOfFirst { it.id == id }
    private fun SimCore.press(id: String) { send(Cmd.Axis(axis(id), 1, false)); run(0.02f) }
    private var warm = true
    private fun SimCore.start() {
        inputs.brake = 1f; inputs.clutch = 1f
        send(Cmd.Ignition(true)); run(0.3f)
        inputs.starter = true
        var g = 0f; while (!pt.running && g < 4f) { run(0.05f); g += 0.05f }
        inputs.starter = false; inputs.clutch = 0f
        run(1.5f)
        assertTrue("${spec.id} démarre", pt.running)
        if (warm) pt.coolant = 88f
        inputs.brake = 1f
        send(Cmd.Selector('D'))
        run(0.3f)
        inputs.handbrake = false; inputs.brake = 0f
    }
    private fun SimCore.accelTo(kmh: Float, thr: Float = 1f) {
        var t = 0f
        while (pt.speedKmh < kmh && t < 40f) { inputs.throttle = thr; advance(0.005f); t += 0.005f }
        assertTrue("${spec.id} atteint $kmh km/h : ${pt.speedKmh} km/h, rapport ${pt.gear}, ${pt.rpm} tr/min, ${box.gearLabel()} ${box.telemetry()} hb=${inputs.handbrake}", pt.speedKmh >= kmh)
    }
    private fun SimCore.settle(max: Float = 2f) { var t = 0f; while (box.shifting && t < max) { advance(0.005f); t += 0.005f } }
    private fun SimCore.paddleTo(gear: Int) {
        var guard = 0
        while (pt.gear != gear && guard++ < 12) {
            send(if (gear > pt.gear) Cmd.PaddleUp else Cmd.PaddleDown); run(0.02f); settle(); run(0.2f)
        }
        assertEquals(gear, pt.gear)
    }
    /** Durée d'un passage demandé maintenant (jusqu'à la fin de la phase de passage). */
    private fun SimCore.shiftTime(c: Cmd): Float {
        send(c); var t = 0f
        advance(0.005f); t += 0.005f
        while (box.shifting && t < 3f) { advance(0.005f); t += 0.005f }
        return t
    }
    /** Suite des rapports engagés pendant [sec] (sans le point mort transitoire des boîtes robotisées). */
    private fun SimCore.gears(sec: Float, each: (SimCore) -> Unit = {}): List<Int> {
        val seq = mutableListOf(pt.gear)
        run(sec) { each(it); if (it.pt.gear > 0 && it.pt.gear != seq.last()) seq += it.pt.gear }
        return seq
    }

    @Test fun dctPreselectionMakesTheShiftInstant() {
        fun upshift(brakeJustBefore: Boolean): Float {
            val s = sim("porsche_911_turbo_s_992")
            s.start()
            s.send(Cmd.PaddleUp); s.run(0.05f) // passage en manuel
            s.accelTo(70f, 0.6f)
            s.paddleTo(3)
            s.inputs.throttle = 0.35f; s.run(1f)
            val box = s.box as AutomatedGearbox
            if (!brakeJustBefore) {
                assertEquals("le 4e est déjà crabotté sur l'arbre pair", 4, box.preselected)
            } else {
                // un coup de frein : la demi-boîte libre prépare le 2e ; on relance aussitôt et on tire la palette
                s.inputs.throttle = 0f; s.inputs.brake = 0.3f; s.run(0.4f)
                assertEquals("au freinage la boîte présélectionne le rapport inférieur", 2, box.preselected)
                s.inputs.brake = 0f; s.inputs.throttle = 0.35f; s.run(0.02f)
                assertTrue("le 4e n'est pas encore prêt", box.preselected != 4)
            }
            val t = s.shiftTime(Cmd.PaddleUp)
            assertEquals(4, s.pt.gear)
            return t
        }
        val ready = upshift(false)
        val notReady = upshift(true)
        if (trace) println("Turbo S 3→4 : présélectionné ${"%.3f".format(ready)} s, non présélectionné ${"%.3f".format(notReady)} s")
        assertTrue("passage non présélectionné plus long ($ready / $notReady)", notReady > ready + 0.12f)
    }

    @Test fun dctSameShaftNeedsIntermediateGear() {
        val s = sim("ferrari_458_speciale")
        s.start()
        s.send(Cmd.PaddleUp); s.run(0.05f)
        s.accelTo(150f)
        s.paddleTo(7)
        s.inputs.throttle = 0.25f
        // deux appuis rapprochés sur la palette gauche : 7 → 5 passe forcément par le 6 (5 et 7 sont sur le même arbre)
        s.send(Cmd.PaddleDown); s.run(0.03f); s.send(Cmd.PaddleDown)
        val seq = s.gears(1.5f)
        if (trace) println("458 double palette : $seq")
        assertEquals(listOf(7, 6, 5), seq)
    }

    @Test fun heldPaddleDropsToLowestSafeGear() {
        val s = sim("ferrari_812_superfast")
        s.start()
        s.send(Cmd.PaddleUp); s.run(0.05f)
        s.accelTo(110f)
        s.paddleTo(7)
        s.inputs.throttle = 0f; s.inputs.brake = 0.6f
        s.send(Cmd.PaddleDown); s.run(0.6f)
        s.send(Cmd.PaddleDownHold)
        val seq = s.gears(2.5f)
        if (trace) println("812 palette maintenue à ${s.pt.speedKmh.toInt()} km/h : $seq, ${s.pt.rpm.toInt()} tr/min")
        assertTrue("descend au moins de 4 rapports : $seq", seq.first() - seq.last() >= 4)
        assertTrue("pas de surrégime", s.pt.rpm < s.spec.engine.limiterRpm)
        // une DCT ne passe jamais directement entre deux rapports du même arbre
        seq.zipWithNext().forEach { (a, b) -> assertTrue("$a→$b même arbre", (a - b) % 2 != 0) }
    }

    @Test fun queuedPaddlePresses() {
        val s = sim("lexus_lfa")
        s.start()
        s.send(Cmd.PaddleUp); s.run(0.05f)
        s.accelTo(60f)
        s.paddleTo(2)
        s.inputs.throttle = 0.5f
        // deux impulsions pendant le premier passage (boîte robotisée lente en vitesse 1) : la seconde est mémorisée
        s.send(Cmd.PaddleUp); s.run(0.05f); s.send(Cmd.PaddleUp)
        val seq = s.gears(2.5f)
        if (trace) println("LFA deux impulsions : $seq")
        assertEquals(listOf(2, 3, 4), seq)
    }

    @Test fun amtKickdownStepsOneGearAtATime() {
        val s = sim("bmw_m5_e60")
        s.start()
        s.accelTo(70f, 0.25f)
        s.inputs.throttle = 0.1f; s.run(2f)
        val before = s.pt.gear
        val seq = s.gears(2.5f) { it.inputs.throttle = 1f }
        if (trace) println("M5 SMG kickdown à 70 km/h : $seq")
        assertTrue("au moins deux rapports de moins : $seq (départ $before)", seq.first() - seq.min() >= 2)
        val downs = seq.zipWithNext().takeWhile { (a, b) -> b < a }
        downs.forEach { (a, b) -> assertEquals("une SMG passe cran par cran", a - 1, b) }
    }

    @Test fun mctKickdownSkipsGears() {
        val s = sim("mercedes_c63_amg_w204")
        s.start()
        s.accelTo(80f, 0.2f)
        s.inputs.throttle = 0.1f; s.run(2.5f)
        val seq = s.gears(1.5f) { it.inputs.throttle = 1f }
        if (trace) println("C63 MCT kickdown à 80 km/h : $seq")
        assertTrue("saute au moins un rapport en un seul passage : $seq", seq.size >= 2 && seq[0] - seq[1] >= 2)
    }

    @Test fun c63BlipsOnlyInSportPrograms() {
        fun maxBlip(presses: Int): Float {
            val s = sim("mercedes_c63_amg_w204")
            s.start()
            repeat(presses) { s.press("prog") }
            s.accelTo(75f, 0.5f)
            s.inputs.throttle = 0f; s.run(0.3f)
            var m = 0f
            s.send(Cmd.PaddleDown)
            val g0 = s.pt.gear
            s.run(0.6f) { m = maxOf(m, it.pt.throttleOverride) }
            if (trace) println("C63 ${s.snap.modeName} : ${g0} → ${s.pt.gear} à ${s.pt.speedKmh.toInt()} km/h, ${s.box.telemetry()}")
            assertEquals("rétrogradage effectué", g0 - 1, s.pt.gear)
            return m
        }
        val c = maxBlip(0); val sport = maxBlip(1)
        if (trace) println("C63 coup de gaz au rétrogradage : C $c, S $sport")
        assertTrue("pas de coup de gaz en C", c <= 0f)
        assertTrue("coup de gaz en S", sport > 0.2f)
    }

    @Test fun pdkCoastingInNormalOnly() {
        fun coast(sport: Boolean): Pair<Float, Float> {
            val s = sim("porsche_911_turbo_s_992")
            s.start()
            if (sport) s.press("mode")
            s.accelTo(110f, 0.4f)
            s.inputs.throttle = 0.15f; s.run(2f)
            s.inputs.throttle = 0f; s.run(2f)
            val rpm = s.pt.rpm; val v = s.pt.speedKmh
            if (!sport) {
                assertTrue("télémétrie : ${s.snap.telemetry}", "roue libre" in (s.box.telemetry()))
                // reprise : un rapport adapté et le régime recalé avant de refermer l'embrayage
                s.inputs.throttle = 0.3f; s.run(1.2f)
                assertFalse("roue libre terminée", "roue libre" in s.box.telemetry())
                assertTrue("embrayé après la reprise (${s.pt.rpm} / ${s.box.rpmInGear(s.pt.gear)})",
                    kotlin.math.abs(s.pt.rpm - s.box.rpmInGear(s.pt.gear)) < 200f)
            }
            return rpm to v
        }
        val (rN, vN) = coast(false); val (rS, vS) = coast(true)
        if (trace) println("Turbo S lever de pied 2 s depuis ~110 km/h : NORMAL $rN tr/min, ${vN} km/h ; SPORT $rS tr/min, ${vS} km/h")
        assertTrue("NORMAL : moteur au ralenti en roue libre", rN < 1200f)
        assertTrue("SPORT : frein moteur, régime tenu", rS > 1600f)
        assertTrue("la roue libre perd moins de vitesse", vN > vS + 1f)
    }

    /** Durée pendant laquelle la transmission ne transmet presque plus de couple lors d'un passage 2→3 à fond. */
    private fun interruption(id: String): Pair<Float, Float> {
        val s = sim(id); s.start()
        s.accelTo(25f)
        var gap = 0f; var minA = 99f; var seen = false; var t = 0f
        while (t < 8f && !(seen && !s.box.shifting && s.pt.gear >= 3)) {
            s.inputs.throttle = 1f; s.advance(0.005f); t += 0.005f
            if (s.pt.gear == 2 || s.box.shifting) {
                if (s.box.shifting) { seen = true; minA = minOf(minA, s.pt.accel) }
                if (s.box.shifting && (s.pt.torqueCut > 0.6f || s.pt.clutchCap < s.spec.engine.maxCurveTorque * 0.2f)) gap += 0.005f
            }
        }
        return gap to minA
    }
    private fun creepKmh(id: String): Float {
        val s = sim(id); s.start(); s.inputs.throttle = 0f
        s.run(5f)
        return s.pt.speedKmh
    }

    @Test fun gearboxPersonalities() {
        val ids = listOf("lambo_aventador_ultimae" to "ISR", "bmw_m5_e60" to "SMG III", "porsche_911_turbo_s_992" to "PDK",
            "audi_rs3_8v" to "S tronic", "mercedes_c63_amg_w204" to "MCT", "ferrari_458_speciale" to "Getrag DCT")
        val sb = StringBuilder("| Boîte | Véhicule | Rampage (5 s, frein relâché) | Rupture de couple 2→3 à fond | Décélération mini pendant le passage |\n|---|---|---|---|---|\n")
        val res = HashMap<String, Pair<Float, Float>>()
        for ((id, name) in ids) {
            val c = creepKmh(id); val (gap, minA) = interruption(id)
            res[name] = c to gap
            sb.append("| $name | ${sim(id).spec.model} | ${"%.1f".format(c)} km/h | ${(gap * 1000).toInt()} ms | ${"%.1f".format(minA)} m/s² |\n")
        }
        File("build/sim-wav").mkdirs(); File("build/sim-wav/gearbox_personalities.md").writeText(sb.toString())
        if (trace) println(sb)
        assertTrue("SMG : pas de rampage", res["SMG III"]!!.first < 0.5f)
        assertTrue("ISR : pas de rampage", res["ISR"]!!.first < 0.5f)
        for (n in listOf("PDK", "S tronic", "MCT")) assertTrue("$n rampe", res[n]!!.first > 3f)
        assertTrue("ISR : rupture de couple bien plus longue qu'une PDK", res["ISR"]!!.second > res["PDK"]!!.second * 3f)
        assertTrue("SMG : rupture plus longue qu'une S tronic", res["SMG III"]!!.second > res["S tronic"]!!.second * 2f)
    }

    @Test fun coldEngineRaisesShiftPoints() {
        fun firstUpshiftRpm(cold: Boolean): Float {
            warm = !cold
            val s = sim("porsche_911_turbo_s_992"); s.start()
            var rpm = 0f
            s.run(8f) { if (rpm == 0f && it.box.shifting && it.pt.gear == 1) rpm = it.pt.rpm; it.inputs.throttle = 0.3f }
            warm = true
            return rpm
        }
        val c = firstUpshiftRpm(true); val w = firstUpshiftRpm(false)
        if (trace) println("Turbo S, 30 % de pédale : passage 1→2 à $c tr/min moteur froid, $w tr/min chaud")
        assertTrue("froid : passage plus haut ($c / $w)", c > w + 250f)
    }

    @Test fun dctSameShaftStrategyDependsOnLoad() {
        // palette maintenue en 7e, rapport le plus bas autorisé = 5e (même arbre que le 7e)
        fun seqAndNeutral(thr: Float): Pair<List<Int>, Boolean> {
            val s = sim("porsche_911_gt3rs_992"); s.start()
            s.accelTo(235f); s.paddleTo(7)
            assertTrue("fenêtre atteignable", s.box.rpmInGear(4) > s.spec.engine.limiterRpm - 440f)
            val lim = s.spec.engine.limiterRpm
            s.inputs.throttle = 0f
            var t = 0f
            while (s.box.rpmInGear(4) > lim - 440f && t < 20f) { s.inputs.brake = 0.5f; s.advance(0.005f); t += 0.005f }
            s.inputs.brake = 0f; s.inputs.throttle = thr
            var neutral = false
            s.send(Cmd.PaddleDownHold)
            val seq = s.gears(1.2f) { it.inputs.throttle = thr; if (it.pt.gear == 0) neutral = true }
            return seq to neutral
        }
        val (lift, nLift) = seqAndNeutral(0f)
        val (load, nLoad) = seqAndNeutral(0.6f)
        if (trace) println("GT3 RS palette maintenue, 7→5 pied levé : $lift (point mort transitoire $nLift) ; sous charge : $load ($nLoad)")
        assertEquals("pied levé : saut direct, embrayage ouvert", listOf(7, 5), lift); assertTrue(nLift)
        assertEquals("sous charge : par le 6, sans rupture", listOf(7, 6, 5), load); assertFalse(nLoad)
    }
}
