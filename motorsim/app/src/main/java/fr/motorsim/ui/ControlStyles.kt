package fr.motorsim.ui

import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.material.Materials

/**
 * Identité des commandes de chaque véhicule : pommeau, soufflet, console, clé/Neiman, bouton de démarrage,
 * pédalier, palettes et frein de stationnement.
 *
 * Ce qui est indiqué « (hyp.) » dans [notes] est une hypothèse de rendu faute de référence vérifiée ; le reste
 * s'appuie sur des caractéristiques largement documentées des modèles (par ex. levier au tableau de bord de la 2CV
 * et de la Civic Type R EP3, grille ouverte Ferrari, pommeau bois de la Carrera GT, sélecteur rotatif à gauche du
 * volant de la 992, bouton ENGINE START rouge au volant des Ferrari récentes, clé et bouton séparés de la S2000 et
 * de la F40, carte mains libres des Renault Sport, contact « STOP / MAR / AVV » du groupe Fiat, « St / A / M / D »
 * Renault, « 0 R 1 2 » BMW, frein de stationnement au pied de la W204, tirette sous la planche de bord de la 2CV,
 * accélérateur articulé au plancher Porsche/BMW/Mercedes). Aucun logo de marque n'est reproduit.
 */
class CtlStyle {
    enum class Knob { BALL, OVOID, MUSHROOM, TEARDROP, TALL, SMALL_BALL, GOLF4, PEUGEOT }
    enum class KnobMat { ALU, LEATHER, LEATHER_ALU, BLACK, WOOD, CHROME }
    enum class Boot { LEATHER, RUBBER, BELLOWS, NONE }
    enum class Key { RUBBER_HEAD, RECT_HEAD, FLIP, METAL, FOB, CARD, NONE }
    enum class Start { NONE, ROUND, ROUND_RED, WHEEL_RED, TWIST, ALU_CONSOLE, PEDAL }
    enum class Brake { LEVER, PULL_T, FOOT, EPB, STAND }
    enum class PaddleMat { ALU, CARBON, BLACK, MAGNESIUM }

    var knob = Knob.OVOID; var knobMat = KnobMat.LEATHER; var knobCol = 0xFF1A1A1C.toInt(); var knobSize = 1f
    var patternCol = 0xFFC8CACF.toInt(); var patternLit = false; var collar = false
    var boot = Boot.LEATHER; var bootCol = 0xFF161618.toInt(); var stitch = 0xFF4A4B50.toInt()
    var console = Materials.Kind.PLASTIC_GRAIN; var consoleTint = 0xFF141416.toInt(); var trim = 0 // 0 chrome, 1 satin, 2 noir, 3 aucune
    var gate = false; var dash = false; var paintedDash = 0
    var key = Key.RUBBER_HEAD; var keyCol = 0xFF141416.toInt(); var column = true
    var keyLabels = listOf("0", "I", "II", "III")
    var start = Start.NONE; var startLabel = listOf("ENGINE", "START", "STOP"); var startCol = 0xFFE6E6E6.toInt()
    var pedals = "generic"; var floorThrottle = false
    var paddle = PaddleMat.ALU; var paddleLong = false
    var brake = Brake.LEVER; var brakeGrip = Materials.Kind.LEATHER
    var notes = ""
    // ---------- habitacle (0.11) : matières de la planche, du jonc décoratif, de la moquette, du tunnel
    var dashKind = Materials.Kind.PLASTIC_GRAIN; var dashTint = 0xFF19191C.toInt(); var dashStitch = 0
    var inlayKind: Materials.Kind? = null; var inlayTint = 0
    var floorKind = Materials.Kind.CARPET; var floorTint = 0xFF151518.toInt()
    /** Habitacle de luxe : surpiqûres, joints plus fins, reflets plus doux. */
    var lux = false
    var cabinNotes = ""
}

object ControlStyles {
    private val JP = listOf("LOCK", "ACC", "ON", "START")
    private val US = listOf("LOCK", "ACC", "ON", "START")
    private val FIAT = listOf("STOP", "MAR", "AVV")
    private val RENAULT = listOf("St", "A", "M", "D")
    private val BMW = listOf("0", "R", "1", "2")
    private val MB = listOf("0", "1", "2", "3")

    fun of(spec: VehicleSpec): CtlStyle = CtlStyle().apply {
        val st = spec.ui.shifter.str("style", "generic")
        pedals = spec.ui.pedals.str("style", "generic")
        start = if (spec.ui.ignition == "button") CtlStyle.Start.ROUND else CtlStyle.Start.NONE
        if (spec.ui.ignition == "button") key = CtlStyle.Key.NONE
        if (spec.ui.handbrake == "epb") brake = CtlStyle.Brake.EPB
        when (st) { "alu_ball" -> { knob = CtlStyle.Knob.BALL; knobMat = CtlStyle.KnobMat.ALU }; "wood" -> { knob = CtlStyle.Knob.BALL; knobMat = CtlStyle.KnobMat.WOOD }
            "gated" -> { gate = true; boot = CtlStyle.Boot.NONE }; "vw_golf4" -> knob = CtlStyle.Knob.GOLF4; "peugeot208" -> knob = CtlStyle.Knob.PEUGEOT }
        when (spec.id) {
            "alfa_156_gta" -> { knob = CtlStyle.Knob.BALL; knobMat = CtlStyle.KnobMat.ALU; stitch = 0xFF8A8C90.toInt(); keyLabels = FIAT; key = CtlStyle.Key.RECT_HEAD
                notes = "Pommeau sphérique aluminium, soufflet cuir, contact STOP/MAR/AVV ; tête de clé (hyp.)" }
            "audi_rs3_8v" -> { start = CtlStyle.Start.ROUND; startLabel = listOf("ENGINE", "START", "STOP"); paddle = CtlStyle.PaddleMat.ALU
                notes = "Bouton ENGINE START STOP sur console, palettes effet aluminium, pédalier inox à pastilles caoutchouc (hyp. de forme)" }
            "bmw_330d_e46" -> { knob = CtlStyle.Knob.OVOID; patternLit = true; keyLabels = BMW; column = false; floorThrottle = true; key = CtlStyle.Key.RUBBER_HEAD
                notes = "Pommeau cuir à grille rétroéclairée, contact au tableau à droite de la colonne (0-R-1-2), accélérateur au plancher" }
            "bmw_m5_e60" -> { start = CtlStyle.Start.ROUND; startLabel = listOf("START", "STOP"); key = CtlStyle.Key.FOB; floorThrottle = true; paddle = CtlStyle.PaddleMat.BLACK
                notes = "Clé-télécommande insérée dans la fente, bouton START/STOP, palettes SMG, accélérateur au plancher" }
            "bugatti_chiron" -> { start = CtlStyle.Start.ALU_CONSOLE; startLabel = listOf("START", "ENGINE"); paddle = CtlStyle.PaddleMat.ALU; paddleLong = true
                notes = "Bouton de démarrage aluminium sur la console centrale, grandes palettes aluminium (forme hyp.)" }
            "citroen_2cv6" -> { dash = true; paintedDash = 0xFF8E9094.toInt(); knob = CtlStyle.Knob.MUSHROOM; knobMat = CtlStyle.KnobMat.BLACK; knobSize = 0.8f
                boot = CtlStyle.Boot.BELLOWS; trim = 3; key = CtlStyle.Key.METAL; column = false; keyLabels = listOf("0", "1", "2"); brake = CtlStyle.Brake.PULL_T
                pedals = "2cv"
                notes = "Levier « parapluie » sortant de la planche de bord peinte, soufflet caoutchouc, frein à main à tirette sous la planche ; pédales articulées au plancher (hyp.)" }
            "dodge_viper_gts" -> { knob = CtlStyle.Knob.BALL; knobMat = CtlStyle.KnobMat.ALU; keyLabels = US; knob = CtlStyle.Knob.TALL
                notes = "Grand levier T56, soufflet cuir, contact LOCK/ACC/ON/START (pommeau hyp.)" }
            "ferrari_458_speciale", "ferrari_812_superfast" -> { start = CtlStyle.Start.WHEEL_RED; startLabel = listOf("ENGINE", "START"); paddle = CtlStyle.PaddleMat.CARBON; paddleLong = true
                notes = "Bouton ENGINE START rouge au volant, longues palettes carbone fixées à la colonne" }
            "ferrari_f40" -> { gate = true; boot = CtlStyle.Boot.NONE; knob = CtlStyle.Knob.BALL; knobMat = CtlStyle.KnobMat.ALU; console = Materials.Kind.ALCANTARA; consoleTint = 0xFF2A2B2E.toInt()
                start = CtlStyle.Start.ROUND; startLabel = listOf("START"); pedals = "drilled"
                notes = "Grille ouverte chromée, console feutrée, clé puis bouton de démarrage séparé, pédales aluminium percées (pommeau hyp.)" }
            "ferrari_testarossa" -> { gate = true; boot = CtlStyle.Boot.NONE; knob = CtlStyle.Knob.BALL; knobMat = CtlStyle.KnobMat.BLACK; console = Materials.Kind.LEATHER; consoleTint = 0xFF2A1E16.toInt()
                key = CtlStyle.Key.RECT_HEAD
                notes = "Grille ouverte chromée sur console cuir, pommeau boule noire (hyp.)" }
            "fiat_500_12" -> { knob = CtlStyle.Knob.SMALL_BALL; knobMat = CtlStyle.KnobMat.BLACK; boot = CtlStyle.Boot.RUBBER; console = Materials.Kind.RUBBER; consoleTint = 0xFF1C1C1C.toInt(); trim = 3
                key = CtlStyle.Key.METAL; column = false; keyLabels = listOf("0", "1", "2"); pedals = "500"
                notes = "Fin levier au tunnel, boule noire, petit soufflet caoutchouc, tapis caoutchouc ; pédales au plancher (hyp.)" }
            "ford_mustang_gt_s550" -> { knob = CtlStyle.Knob.TEARDROP; knobMat = CtlStyle.KnobMat.LEATHER_ALU; start = CtlStyle.Start.ROUND; startLabel = listOf("ENGINE", "START", "STOP")
                notes = "Bouton ENGINE START STOP sur la console centrale, pommeau cuir/alu (forme hyp.)" }
            "honda_civic_typer_ep3" -> { dash = true; knob = CtlStyle.Knob.BALL; knobMat = CtlStyle.KnobMat.ALU; keyLabels = JP; paintedDash = 0xFF2A2B2F.toInt()
                notes = "Levier haut placé dans la planche de bord, pommeau sphérique aluminium" }
            "honda_s2000_ap1" -> { knob = CtlStyle.Knob.BALL; knobMat = CtlStyle.KnobMat.ALU; start = CtlStyle.Start.ROUND_RED; startLabel = listOf("ENGINE", "START"); key = CtlStyle.Key.RUBBER_HEAD
                notes = "Clé de contact puis bouton ENGINE START rouge à gauche de la colonne, pommeau sphérique" }
            "lancia_delta_integrale_evo2" -> { keyLabels = FIAT; key = CtlStyle.Key.RECT_HEAD; console = Materials.Kind.ALCANTARA; consoleTint = 0xFF1E1E22.toInt()
                notes = "Contact STOP/MAR/AVV ; pommeau cuir, console Alcantara (hyp.)" }
            "lexus_lfa" -> { paddle = CtlStyle.PaddleMat.MAGNESIUM; paddleLong = true; start = CtlStyle.Start.ROUND_RED; startLabel = listOf("ENGINE", "START", "STOP")
                notes = "Longues palettes fixées à la colonne (teinte hyp.), bouton rouge (emplacement hyp.)" }
            "mazda_rx8" -> { knob = CtlStyle.Knob.BALL; knobMat = CtlStyle.KnobMat.LEATHER_ALU; keyLabels = JP
                notes = "Pommeau cuir à bague aluminium (hyp.), contact LOCK/ACC/ON/START" }
            "mercedes_c63_amg_w204" -> { key = CtlStyle.Key.FOB; keyLabels = MB; column = false; brake = CtlStyle.Brake.FOOT; floorThrottle = true
                notes = "Clé-télécommande tournée dans le tableau (0-1-2-3), frein de stationnement au pied, accélérateur au plancher" }
            "nissan_350z" -> { knob = CtlStyle.Knob.TEARDROP; knobMat = CtlStyle.KnobMat.LEATHER_ALU; keyLabels = JP
                notes = "Pommeau cuir à calotte aluminium (hyp.), contact LOCK/ACC/ON/START" }
            "nissan_skyline_r34_gtr" -> { knob = CtlStyle.Knob.OVOID; keyLabels = JP; notes = "Pommeau cuir (hyp.), contact LOCK/ACC/ON/START" }
            "porsche_911_turbo_s_992", "porsche_911_gt3rs_992" -> { start = CtlStyle.Start.TWIST; floorThrottle = true; paddle = CtlStyle.PaddleMat.BLACK
                notes = "Commande rotative de démarrage à gauche du volant, accélérateur articulé au plancher" }
            "porsche_carrera_gt" -> { knob = CtlStyle.Knob.BALL; knobMat = CtlStyle.KnobMat.WOOD; column = false; floorThrottle = true; console = Materials.Kind.BRUSHED_ALU; consoleTint = 0
                notes = "Pommeau bois, console magnésium/aluminium, clé à gauche du volant, accélérateur au plancher" }
            "renault_clio3_dci85" -> { keyLabels = RENAULT; key = CtlStyle.Key.RECT_HEAD; knob = CtlStyle.Knob.OVOID; knobMat = CtlStyle.KnobMat.BLACK; boot = CtlStyle.Boot.RUBBER; collar = true
                notes = "Contact St/A/M/D, pommeau noir, bague de marche arrière à soulever" }
            "renault_clio3_rs", "renault_megane3_rs" -> { key = CtlStyle.Key.CARD; start = CtlStyle.Start.ROUND; startLabel = listOf("START", "STOP"); knob = CtlStyle.Knob.BALL; knobMat = CtlStyle.KnobMat.LEATHER_ALU
                collar = true; stitch = if (spec.id == "renault_megane3_rs") 0xFFB01818.toInt() else 0xFFE0B000.toInt()
                notes = "Carte mains libres et bouton START, bague de marche arrière ; couleur des surpiqûres (hyp.)" }
            "smart_fortwo_451" -> { column = false; key = CtlStyle.Key.FOB; notes = "Contact dans la console centrale entre les sièges" }
            "subaru_impreza_wrx_sti_gd" -> { knob = CtlStyle.Knob.TEARDROP; knobMat = CtlStyle.KnobMat.LEATHER_ALU; keyLabels = JP
                notes = "Pédalier aluminium, contact LOCK/ACC/ON/START, pommeau (hyp.)" }
            "toyota_supra_mk4" -> { knob = CtlStyle.Knob.OVOID; keyLabels = JP; notes = "Pommeau cuir (hyp.), contact LOCK/ACC/ON/START" }
            "vw_golf4_tdi130" -> { key = CtlStyle.Key.FLIP; notes = "Clé à lame repliable, pommeau à grille gravée" }
            "vw_golf4_r32" -> { key = CtlStyle.Key.FLIP; knob = CtlStyle.Knob.OVOID; knobMat = CtlStyle.KnobMat.LEATHER_ALU; stitch = 0xFF6A6C72.toInt()
                notes = "Clé à lame repliable, pommeau cuir/aluminium, pédalier aluminium" }
            "velosolex_3800" -> { start = CtlStyle.Start.PEDAL; key = CtlStyle.Key.NONE; brake = CtlStyle.Brake.STAND; pedals = "solex"
                notes = "Pas de clé ni de pédales automobiles : démarrage au pédalage, levier de galet, leviers au guidon, béquille" }
        }
        cabin(spec.id)
    }

    /**
     * Matières de l'habitacle par véhicule. Ce sont des choix d'après les intérieurs de série connus ; teintes
     * et coutures exactes (options, séries limitées) ne sont pas vérifiées sur la voiture d'origine.
     */
    private fun CtlStyle.cabin(id: String) {
        val L = Materials.Kind.LEATHER; val N = Materials.Kind.NAPPA; val A = Materials.Kind.ALCANTARA; val P = Materials.Kind.PLASTIC_GRAIN
        val CF = Materials.Kind.WOVEN_CARBON; val FC = Materials.Kind.FORGED_CARBON; val AL = Materials.Kind.BRUSHED_ALU; val PB = Materials.Kind.PIANO_BLACK
        fun set(dk: Materials.Kind, dt: Int, st: Int = 0, ik: Materials.Kind? = null, it: Int = 0, lx: Boolean = false, n: String = "") {
            dashKind = dk; dashTint = dt; dashStitch = st; inlayKind = ik; inlayTint = it; lux = lx; cabinNotes = n
        }
        when (id) {
            "lambo_huracan_performante" -> set(A, 0xFF17171A.toInt(), 0xFF8A8C90.toInt(), FC, lx = true, n = "Alcantara et carbone forgé (Performante)")
            "lambo_aventador_ultimae" -> set(N, 0xFF161616.toInt(), 0xFFB8BAC0.toInt(), CF, lx = true, n = "cuir et carbone tissé")
            "lexus_lfa" -> set(N, 0xFF141416.toInt(), 0xFF6A6C72.toInt(), CF, lx = true, n = "cuir et carbone (CFRP)")
            "porsche_carrera_gt" -> set(N, 0xFF1C1712.toInt(), 0xFF5A4A3A.toInt(), AL, lx = true, n = "cuir, console magnésium/aluminium")
            "ferrari_458_speciale" -> set(A, 0xFF161618.toInt(), 0xFFB01A14.toInt(), CF, lx = true, n = "Alcantara et carbone ; couture rouge (hyp.)")
            "ferrari_812_superfast" -> set(N, 0xFF161616.toInt(), 0xFF7A7C80.toInt(), CF, lx = true, n = "cuir et carbone")
            "bugatti_chiron" -> set(N, 0xFF1A1612.toInt(), 0xFF9A8A72.toInt(), AL, lx = true, n = "cuir, aluminium usiné (teintes hyp.)")
            "porsche_911_turbo_s_992" -> set(N, 0xFF141416.toInt(), 0xFF5A5C62.toInt(), AL, lx = true, n = "cuir, inserts aluminium (hyp.)")
            "porsche_911_gt3rs_992" -> set(A, 0xFF141416.toInt(), 0xFF2A6A3A.toInt(), CF, lx = true, n = "Race-Tex et carbone ; couture (hyp.)")
            "ferrari_f40" -> { set(A, 0xFF4A4C50.toInt(), n = "planche gainée de feutre gris, plancher composite apparent")
                floorKind = CF; floorTint = 0 }
            "ferrari_testarossa" -> set(L, 0xFF2A2018.toInt(), 0xFF4A3A2C.toInt(), lx = true, n = "cuir (teinte hyp.)")
            "bmw_m5_e60" -> set(N, 0xFF161616.toInt(), 0, AL, n = "planche gainée, inserts aluminium (hyp.)")
            "mercedes_c63_amg_w204" -> set(P, 0xFF17171A.toInt(), 0, CF, n = "plastique moussé, inserts carbone AMG (hyp.)")
            "audi_rs3_8v" -> set(P, 0xFF151517.toInt(), 0, AL, n = "plastique moussé, inserts aluminium")
            "ford_mustang_gt_s550" -> set(P, 0xFF17171A.toInt(), 0, AL, n = "plastique, jonc aluminium")
            "nissan_skyline_r34_gtr" -> set(P, 0xFF1A1A1D.toInt(), n = "plastique grainé")
            "toyota_supra_mk4" -> set(P, 0xFF1B1B1E.toInt(), n = "plastique grainé")
            "nissan_350z" -> set(P, 0xFF1A1A1D.toInt(), 0, AL, n = "plastique, inserts aluminium")
            "honda_s2000_ap1" -> set(P, 0xFF19191C.toInt(), 0, AL, n = "plastique, inserts aluminium")
            "honda_civic_typer_ep3" -> set(P, 0xFF2A2B2F.toInt(), 0, AL, n = "plastique gris, console argent")
            "mazda_rx8" -> set(P, 0xFF18181B.toInt(), 0, PB, n = "plastique, laque noire")
            "subaru_impreza_wrx_sti_gd" -> set(P, 0xFF19191C.toInt(), 0, CF, n = "plastique, inserts façon carbone")
            "dodge_viper_gts" -> set(P, 0xFF1A1A1D.toInt(), n = "plastique grainé")
            "alfa_156_gta" -> set(P, 0xFF18181B.toInt(), 0, AL, n = "plastique, inserts aluminium")
            "lancia_delta_integrale_evo2" -> set(P, 0xFF1C1C1F.toInt(), n = "plastique grainé")
            "renault_clio3_rs" -> set(P, 0xFF17171A.toInt(), 0, PB, n = "plastique, laque noire")
            "renault_megane3_rs" -> set(P, 0xFF17171A.toInt(), 0, PB, n = "plastique, laque noire")
            "renault_clio3_dci85" -> set(P, 0xFF242428.toInt(), n = "plastique gris")
            "peugeot_208_puretech110" -> set(P, 0xFF19191C.toInt(), 0, PB, n = "plastique, laque noire")
            "vw_golf4_tdi130", "vw_golf4_r32" -> set(P, 0xFF1A1A1D.toInt(), 0, if (id == "vw_golf4_r32") AL else null, n = "plastique grainé Golf IV")
            "bmw_330d_e46" -> set(P, 0xFF1A1A1D.toInt(), 0, AL, n = "plastique, inserts aluminium (hyp.)")
            "smart_fortwo_451" -> set(P, 0xFF202024.toInt(), n = "plastique")
            "fiat_500_12" -> { set(Materials.Kind.PAINT, 0xFFA81C1C.toInt(), n = "bandeau de planche peint couleur carrosserie (rouge, hyp.)"); floorKind = Materials.Kind.RUBBER; floorTint = 0 }
            "citroen_2cv6" -> { set(Materials.Kind.PAINT, 0xFF8E9094.toInt(), n = "planche en tôle peinte, tapis caoutchouc"); floorKind = Materials.Kind.RUBBER; floorTint = 0 }
        }
    }
}
