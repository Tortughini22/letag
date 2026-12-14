package fr.motorsim

import fr.motorsim.model.TransType
import fr.motorsim.model.VehicleLoader
import fr.motorsim.sim.Cmd
import fr.motorsim.sim.ManualGearbox
import fr.motorsim.sim.SimCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Vérifie sur la JVM le comportement des modes de conduite et de boîte décrits dans les vehicle.json
 * (programmes Drivelogic, P400/P500, DSC/MDM, rapport de départ, maintien au rupteur, launch control,
 * antipatinage, vitesse de passage, contraintes entre commandes).
 */
class DriveModesTest {
    private val assets = File("src/main/assets/vehicles")
    private fun sim(id: String) = SimCore(VehicleLoader.parse(id, File(assets, "$id/vehicle.json").readText()))

    private fun SimCore.run(sec: Float, each: (SimCore) -> Unit = {}) {
        var t = 0f
        while (t < sec) { each(this); advance(0.005f); t += 0.005f }
    }
    private fun SimCore.axis(id: String) = box.modes.axes.indexOfFirst { it.id == id }
    private fun SimCore.press(id: String, long: Boolean = false) { send(Cmd.Axis(axis(id), 1, long)); run(0.02f) }
    private fun SimCore.start() {
        inputs.brake = 1f; inputs.clutch = 1f
        send(Cmd.Ignition(true)); run(0.3f)
        inputs.starter = true
        var g = 0f; while (!pt.running && g < 4f) { run(0.05f); g += 0.05f }
        inputs.starter = false; inputs.clutch = 0f
        run(1.5f)
        assertTrue("${spec.id} démarre", pt.running)
    }
    private fun SimCore.drive() {
        inputs.brake = 1f
        if ((spec.trans.type == TransType.AUTO || spec.trans.type == TransType.MCT)) send(Cmd.Selector('D')) else send(Cmd.PaddleUp)
        run(0.3f)
        inputs.handbrake = false
    }
    private fun SimCore.timeTo(kmh: Float, max: Float = 30f): Float {
        inputs.brake = 0f
        var t = 0f
        while (pt.speedKmh < kmh && t < max) { inputs.throttle = 1f; advance(0.005f); t += 0.005f }
        return t
    }

    @Test fun bmwM5Drivelogic() {
        val s = sim("bmw_m5_e60")
        s.start()
        assertEquals("programme 3 au démarrage", "D3", s.snap.modeName)
        assertEquals("P400 au démarrage", "P400", s.box.modes.option(s.axis("power")).name)
        // passage en séquentiel : la mémoire S est indépendante (S3 au premier passage)
        s.send(Cmd.ToggleManual); s.run(0.05f)
        assertEquals("S3", s.snap.modeName)
        repeat(4) { s.send(Cmd.NextMode); s.run(0.02f) }
        // S1 → S5 seulement : S6 exige DSC OFF (S3 → S4 → S5 → S1 → S2)
        val seen = mutableSetOf<String>()
        repeat(6) { s.send(Cmd.NextMode); s.run(0.02f); seen += s.snap.modeName }
        assertFalse("S6 inaccessible DSC actif : $seen", "S6" in seen)
        // DSC : appui court = MDM, appui long = DSC OFF
        s.press("dsc"); assertEquals("MDM", s.box.modes.option(s.axis("dsc")).name)
        s.press("dsc", long = true); assertEquals("DSC OFF", s.box.modes.option(s.axis("dsc")).name)
        assertTrue(s.snap.escOff)
        var guard = 0
        while (s.snap.modeName != "S6" && guard++ < 8) { s.send(Cmd.NextMode); s.run(0.02f) }
        assertEquals("S6 disponible DSC OFF", "S6", s.snap.modeName)
        assertEquals(65f, s.box.profile.shiftMs, 0.1f)
        // rallumer le DSC replie S6 en S5
        s.press("dsc"); assertEquals("S5", s.snap.modeName)
        // retour en D : programme D mémorisé (D3)
        s.send(Cmd.ToggleManual); s.run(0.05f); assertEquals("D3", s.snap.modeName)
        // D1 : départ arrêté en 2e
        repeat(3) { s.send(Cmd.NextMode); s.run(0.02f) }
        assertEquals("D1", s.snap.modeName)
        s.drive(); assertEquals("D1 démarre en 2e", 2, s.pt.gear)
        // redémarrage : programme 3, P400, DSC ON
        s.press("power"); s.press("dsc")
        s.inputs.brake = 1f; s.send(Cmd.Selector('N')); s.run(0.2f)
        s.send(Cmd.Ignition(false)); s.run(1f); s.start()
        assertEquals("D3", s.snap.modeName)
        assertEquals("P400", s.box.modes.option(s.axis("power")).name)
        assertEquals("DSC ON", s.box.modes.option(s.axis("dsc")).name)
    }

    @Test fun bmwM5Power() {
        fun run(p500: Boolean): Float {
            val s = sim("bmw_m5_e60"); s.start()
            if (p500) s.press("power")
            s.drive(); return s.timeTo(160f)
        }
        val p400 = run(false); val p500 = run(true)
        println("M5 0-160 km/h : P400 = ${p400}s, P500 = ${p500}s")
        assertTrue("P500 plus rapide que P400 ($p500 vs $p400)", p500 < p400 * 0.95f)
    }

    @Test fun c63StartGear() {
        val s = sim("mercedes_c63_amg_w204"); s.start()
        assertEquals("C", s.snap.modeName)
        s.drive(); assertEquals("C : départ en 2e", 2, s.pt.gear)
        s.inputs.brake = 1f; s.send(Cmd.NextMode); s.run(0.3f)
        assertEquals("S", s.snap.modeName); assertEquals("S : départ en 1re", 1, s.pt.gear)
        s.send(Cmd.NextMode); s.run(0.1f)
        assertEquals("S+", s.snap.modeName)
        s.send(Cmd.NextMode); s.run(0.1f)
        assertEquals("M", s.snap.modeName); assertTrue("M = manuel", s.box.manual)
        // en M, la boîte ne passe pas seule au rupteur
        s.inputs.brake = 0f
        var maxGear = 0; var limiterTime = 0f
        s.run(6f) { it.inputs.throttle = 1f; maxGear = maxOf(maxGear, it.pt.gear); if (it.pt.rpm > it.spec.engine.limiterRpm - 300f) limiterTime += 0.005f }
        println("C63 M : rapport maxi ${maxGear}, temps au rupteur ${limiterTime}s")
        assertEquals("reste en 1re", 1, maxGear)
        assertTrue(limiterTime > 1f)
    }

    private fun limiterUpshift(id: String, mode: String): Boolean {
        val s = sim(id); s.start()
        var g = 0; while (s.snap.modeName != mode && g++ < 6) { s.send(Cmd.NextMode); s.run(0.02f) }
        assertEquals(mode, s.snap.modeName)
        if (!s.box.manual) { s.send(Cmd.ToggleManual); s.run(0.02f) }
        s.drive()
        s.inputs.brake = 0f
        var maxGear = 0
        s.run(5f) { it.inputs.throttle = 1f; maxGear = maxOf(maxGear, it.pt.gear) }
        println("$id $mode manuel : rapport maxi $maxGear")
        return maxGear > 1
    }

    @Test fun ferrariRaceHoldsLimiter() {
        assertTrue("SPORT : passage automatique au rupteur", limiterUpshift("ferrari_458_speciale", "SPORT"))
        assertFalse("RACE : pas de passage automatique au rupteur", limiterUpshift("ferrari_458_speciale", "RACE"))
        assertFalse("PDK GT3 RS : pas de passage au rupteur en manuel", limiterUpshift("porsche_911_gt3rs_992", "NORMAL"))
    }

    @Test fun launchControl() {
        val s = sim("porsche_911_turbo_s_992"); s.start(); s.drive()
        // NORMAL : pas de launch control, frein + gaz bridé par la protection d'embrayage
        s.run(1.5f) { it.inputs.brake = 1f; it.inputs.throttle = 1f }
        println("Turbo S NORMAL frein + gaz : ${s.pt.rpm} tr/min, launch=${s.snap.launch}")
        assertEquals(0, s.snap.launch); assertTrue(s.pt.rpm < 2800f)
        s.inputs.throttle = 0f; s.run(0.5f)
        s.send(Cmd.NextMode); s.send(Cmd.NextMode); s.run(0.1f)
        assertEquals("SPORT+", s.snap.modeName)
        s.run(1.5f) { it.inputs.brake = 1f; it.inputs.throttle = 1f }
        println("Turbo S SPORT+ launch : ${s.pt.rpm} tr/min, launch=${s.snap.launch}")
        assertEquals(1, s.snap.launch)
        assertTrue(s.pt.rpm in 4000f..4800f)
        s.inputs.brake = 0f
        var t = 0f; var seen2 = false
        while (s.pt.speedKmh < 100f && t < 6f) { s.inputs.throttle = 1f; s.advance(0.005f); t += 0.005f; if (s.snap.launch == 2) seen2 = true }
        println("Turbo S 0-100 en launch control : ${t}s (constructeur 2,7 s)")
        assertTrue(seen2); assertTrue(t < 4.5f)
    }

    @Test fun tractionControl() {
        fun maxSlip(escOff: Boolean): Pair<Float, Boolean> {
            val s = sim("ferrari_812_superfast"); s.start()
            if (escOff) { repeat(3) { s.send(Cmd.NextMode); s.run(0.02f) }; assertEquals("ESC OFF", s.snap.modeName); assertTrue(s.snap.escOff) }
            else assertEquals("SPORT", s.snap.modeName)
            s.drive(); s.inputs.brake = 0f
            var m = 0f; var tc = false; var n = 0; var k = 0
            s.run(3f) {
                it.inputs.throttle = 1f; m += it.pt.wheelSlip; n++; if (it.snap.tcActive) tc = true
                if (System.getProperty("motorsim.trace") != null && k++ % 40 == 0) println(String.format("   t=%.2f v=%.1f rpm=%.0f g=%d slip=%.3f tcCut=%.2f clutchCap=%.0f ct=%.0f", k * 0.005f, it.pt.speedKmh, it.pt.rpm, it.pt.gear, it.pt.wheelSlip, it.pt.tcCut, it.pt.clutchCap, it.pt.clutchTorque))
            }
            return m / n to tc
        }
        val (on, tcOn) = maxSlip(false); val (off, tcOff) = maxSlip(true)
        println("812 : glissement moyen SPORT = $on (intervention $tcOn), ESC OFF = $off (intervention $tcOff)")
        assertTrue(tcOn); assertFalse(tcOff)
        assertTrue("l'antipatinage limite le glissement", on < off)
    }

    @Test fun chironTopSpeedKey() {
        val s = sim("bugatti_chiron"); s.start(); s.drive()
        assertEquals("EB", s.snap.modeName)
        s.timeTo(190f)
        s.run(0.1f) { it.inputs.throttle = 1f }
        assertEquals("AUTOBAHN au-delà de 180 km/h", "AUTOBAHN", s.snap.modeName)
        s.send(Cmd.NextMode); s.run(0.02f); assertEquals("HANDLING", s.snap.modeName)
        s.send(Cmd.NextMode); s.run(0.02f)
        assertTrue("TOP SPEED refusé en roulant", s.snap.modeName != "TOP SPEED")
        assertEquals(380f, s.box.profile.vmaxKmh, 0.1f)
    }

    @Test fun chironSpeedKeyAndLift() {
        val s = sim("bugatti_chiron"); s.start()
        // sans la clé, le sélecteur passe LIFT → EB → HANDLING sans proposer TOP SPEED
        val seen = HashSet<String>()
        repeat(4) { s.send(Cmd.NextMode); s.run(0.02f); seen += s.box.modes.option(s.box.modes.mainAxis).name }
        assertTrue("LIFT existe", "LIFT" in seen); assertFalse("TOP SPEED sans clé", "TOP SPEED" in seen)
        // Speed Key tournée à l'arrêt : TOP SPEED, 420 km/h
        s.press("speedkey")
        assertEquals("TOP SPEED", s.box.modes.option(s.box.modes.mainAxis).name)
        assertEquals(420f, s.box.profile.vmaxKmh, 0.1f)
        assertTrue(s.box.modes.summary(0f).contains("SPEED KEY"))
        // clé retirée : repli en EB, 380 km/h
        s.send(Cmd.Axis(s.axis("speedkey"), -1)); s.run(0.02f)
        assertEquals("EB", s.box.modes.option(s.box.modes.mainAxis).name)
        assertEquals(380f, s.box.profile.vmaxKmh, 0.1f)
        assertEquals("aucun axe affiché sans la clé", "", s.box.modes.summary(0f))
    }

    @Test fun turboSWetMode() {
        val s = sim("porsche_911_turbo_s_992"); s.start()
        val m = s.box.modes; val main = m.mainAxis; val psm = s.axis("psm")
        s.press("psm", long = true); assertEquals("PSM OFF", m.option(psm).name)
        repeat(3) { s.send(Cmd.NextMode); s.run(0.02f) }
        assertEquals("WET", m.option(main).name)
        assertEquals("WET rallume le PSM", "PSM ON", m.option(psm).name)
        assertTrue("réponse adoucie", s.box.profile.throttleExp > 1f)
        s.press("psm", long = true)
        assertEquals("PSM OFF refusé en WET", "PSM ON", m.option(psm).name)
        // Sport Response : réactivité maximale tant que l'axe est actif
        s.press("sresp"); assertEquals(1f, s.box.profile.aggr, 0.01f)
        s.press("sresp"); assertEquals("", m.option(s.axis("sresp")).name)
    }

    @Test fun meganeEspButton() {
        val s = sim("renault_megane3_rs"); s.start()
        val a = s.axis("esp")
        fun name() = s.box.modes.option(a).name
        assertEquals("ESP ON", name())
        s.press("esp"); assertEquals("SPORT", name())
        assertTrue(s.box.profile.throttleExp < 1f)
        s.press("esp"); assertEquals("appui court : retour ESP ON", "ESP ON", name())
        s.press("esp", long = true); assertEquals("ESP OFF", name()); assertTrue(s.snap.escOff)
        s.press("esp"); assertEquals("ESP ON", name())
    }

    @Test fun lamboCorsaForcesManual() {
        val s = sim("lambo_aventador_ultimae"); s.start()
        assertFalse("STRADA : automatique", s.box.manual)
        s.send(Cmd.NextMode); s.send(Cmd.NextMode); s.run(0.05f)
        assertEquals("CORSA", s.snap.modeName); assertTrue(s.box.manual)
        s.send(Cmd.ToggleManual); s.run(0.05f)
        assertTrue("CORSA : bascule en auto refusée", s.box.manual)
        s.send(Cmd.NextMode); s.run(0.05f)
        assertEquals("EGO", s.snap.modeName)
        assertTrue("EGO : axe personnalisé visible", s.box.modes.visible(s.axis("ego")))
        s.send(Cmd.NextMode); s.run(0.05f)
        assertEquals("STRADA", s.snap.modeName); assertFalse("STRADA rétablit l'automatique", s.box.manual)
    }

    @Test fun lfaShiftSpeed() {
        fun shiftDuration(speedIdx: Int): Float {
            val s = sim("lexus_lfa"); s.start()
            val a = s.axis("speed")
            while (s.box.modes.cur(a) != speedIdx) s.press("speed")
            s.send(Cmd.ToggleManual); s.run(0.02f)
            s.drive(); s.inputs.brake = 0f
            s.run(1.2f) { it.inputs.throttle = 1f }
            s.send(Cmd.PaddleUp)
            var t = 0f; s.run(0.01f); while (s.box.shifting && t < 2f) { s.inputs.throttle = 1f; s.advance(0.001f); t += 0.001f }
            return t
        }
        val slow = shiftDuration(0); val fast = shiftDuration(6)
        println("LFA passage 1→2 : vitesse 1 = ${slow}s, vitesse 7 = ${fast}s")
        assertTrue(fast < slow * 0.6f)
    }

    @Test fun mustangModes() {
        val s = sim("ford_mustang_gt_s550"); s.start()
        assertEquals("NORMAL", s.snap.modeName)
        s.inputs.clutch = 1f; s.run(0.5f) { it.inputs.throttle = 0.4f }
        val normal = s.pt.effThrottle
        repeat(4) { s.send(Cmd.NextMode); s.run(0.02f) }
        assertEquals("SNOW/WET", s.snap.modeName)
        s.run(0.5f) { it.inputs.throttle = 0.4f }
        println("Mustang pédale 40 % : NORMAL ${normal}, SNOW/WET ${s.pt.effThrottle}")
        assertTrue(s.pt.effThrottle < normal * 0.85f)
        // launch control boîte manuelle (TRACK) : embrayage enfoncé + pied au plancher → régime tenu
        s.inputs.throttle = 0f; s.run(0.5f)
        repeat(3) { s.send(Cmd.NextMode); s.run(0.02f) }
        assertEquals("TRACK", s.snap.modeName)
        (s.box as ManualGearbox).tryGear(1, s.inputs)
        s.run(1.5f) { it.inputs.clutch = 1f; it.inputs.throttle = 1f }
        println("Mustang launch control : ${s.pt.rpm} tr/min")
        assertEquals(1, s.snap.launch)
        assertTrue(s.pt.rpm in 2600f..3300f)
    }
}
