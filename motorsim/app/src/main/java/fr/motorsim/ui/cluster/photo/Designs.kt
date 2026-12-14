package fr.motorsim.ui.cluster.photo

import fr.motorsim.model.VehicleSpec

/** Registre des combinés dédiés réalisés avec le moteur photographique. */
object Designs {
    private val table: Map<String, (VehicleSpec) -> Design> = mapOf(
        "bmw_m5_e60" to ::bmwM5,
        "ferrari_f40" to ::ferrariF40,
        "bmw_330d_e46" to ::bmw330dE46,
        "mercedes_c63_amg_w204" to ::mercedesC63,
        "vw_golf4_tdi130" to { s -> golf4(s, false) },
        "vw_golf4_r32" to { s -> golf4(s, true) },
        "porsche_911_turbo_s_992" to { s -> porsche992(s, false) },
        "porsche_911_gt3rs_992" to { s -> porsche992(s, true) },
        "porsche_carrera_gt" to ::porscheCarreraGT,
        "smart_fortwo_451" to ::smart451,
        "bugatti_chiron" to ::bugattiChiron,
        "audi_rs3_8v" to ::audiRs3,
        "ferrari_testarossa" to ::ferrariTestarossa,
        "ferrari_458_speciale" to { s -> ferrariV12V8(s, false) },
        "ferrari_812_superfast" to { s -> ferrariV12V8(s, true) },
        "alfa_156_gta" to ::alfa156Gta,
        "lancia_delta_integrale_evo2" to ::lanciaDelta,
        "fiat_500_12" to ::fiat500,
        "renault_clio3_rs" to { s -> clio3(s, true) },
        "renault_clio3_dci85" to { s -> clio3(s, false) },
        "renault_megane3_rs" to ::megane3Rs,
        "citroen_2cv6" to ::citroen2cv,
        "nissan_350z" to ::nissan350z,
        "honda_civic_typer_ep3" to ::civicEp3,
        "honda_s2000_ap1" to ::hondaS2000,
        "toyota_supra_mk4" to ::toyotaSupra,
        "nissan_skyline_r34_gtr" to ::skylineR34,
        "mazda_rx8" to ::mazdaRx8,
        "subaru_impreza_wrx_sti_gd" to ::subaruSti,
        "dodge_viper_gts" to ::dodgeViper,
        "ford_mustang_gt_s550" to ::mustangS550,
    )

    fun has(id: String) = table.containsKey(id)
    fun build(spec: VehicleSpec): Design = table.getValue(spec.id)(spec)
    val ids: Set<String> get() = table.keys
}
