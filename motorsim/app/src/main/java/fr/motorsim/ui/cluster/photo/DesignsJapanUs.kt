package fr.motorsim.ui.cluster.photo

import android.graphics.Paint
import android.graphics.RectF
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.Fonts
import fr.motorsim.ui.cluster.Icons
import fr.motorsim.ui.cluster.Kit
import fr.motorsim.ui.material.Materials

/** Jauge double carburant (arc gauche) / température (arc droit) dans un même fût, deux aiguilles. */
private fun Design.dualFuelTemp(cx: Float, cy: Float, R: Float, style: (Dial) -> Unit, nd: Int, font: android.graphics.Typeface, letters: Boolean = true) {
    dial(Q.FUEL, cx, cy, R) {
        style(this); min = 0f; max = 1f; a0 = 125f; sweep = 110f; restAt = 0f
        ticks += Tick(0.25f, 0.84f, 0.96f, 0.03f); ticks += Tick(0.5f, 0.78f, 0.96f, 0.05f)
        if (letters) { numerals(1f, 0.66f, 0.17f, font, from = 0f, to = 0f, fmt = { "E" }); numerals(1f, 0.66f, 0.17f, font, from = 1f, to = 1f, fmt = { "F" }) }
        needle(nd, len = 0.9f, tail = 0.12f, w0 = 0.07f, w1 = 0.022f, tailW = 0.07f, height = 0.05f); hub(0.14f)
        extra = { d -> icon(Icons.K.FUEL, d.cx - d.R * 0.45f, d.cy, d.R * 0.2f, ink(d.print, d.lit)) }
    }
    dial(Q.COOLANT, cx, cy, R) {
        style(this); inset = true; bezel = Bez.NONE; tube = 0f; lens = 0f
        min = 50f; max = 130f; a0 = 55f; sweep = -110f; restAt = 50f; red = 118f
        ticks += Tick(20f, 0.84f, 0.96f, 0.03f); ticks += Tick(40f, 0.78f, 0.96f, 0.05f)
        if (letters) { numerals(1f, 0.66f, 0.17f, font, from = 50f, to = 50f, fmt = { "C" }); numerals(1f, 0.66f, 0.17f, font, from = 130f, to = 130f, fmt = { "H" }) }
        needle(nd, len = 0.9f, tail = 0.12f, w0 = 0.07f, w1 = 0.022f, tailW = 0.07f, height = 0.05f); hub(0.14f)
        extra = { d -> icon(Icons.K.COOLANT, d.cx + d.R * 0.45f, d.cy, d.R * 0.2f, ink(d.print, d.lit)) }
    }
}

/**
 * Nissan 350Z (photo V6 img015) : nacelle argentée solidaire de la colonne, trois fûts — grand compte-tours
 * central, compteur à droite avec LCD ambré, carburant / température à gauche ; chiffres orange rétroéclairés,
 * aiguilles orange-rouge, témoin « REV » dans le compte-tours.
 */
fun nissan350z(spec: VehicleSpec): Design = Design(2.5f).apply {
    val org = col(0xFFFF8A1A); val nd = col(0xFFFF5A1E)
    housing = Housing(
        outer = { _ -> Sh.pods(0.08f, 0.48f, 0.58f, 0.32f, 1.25f, 0.5f, 0.42f, 2.02f, 0.58f, 0.32f, bridge = RectF(0.4f, 0.48f, 2.1f, 0.98f), bridgeR = 0.12f) },
        opening = { _ -> Sh.pods(0.01f, 0.48f, 0.58f, 0.32f, 1.25f, 0.5f, 0.42f, 2.02f, 0.58f, 0.32f) },
        kind = Materials.Kind.BRUSHED_ALU, tint = col(0xFF8E9196), texScale = 0.35f, plate = col(0xFF0A0A0B), visor = 0.1f, lipW = 0.01f)
    fun style(d: Dial) = d.apply {
        face = col(0xFF0C0C0D); print = org; lit = org; redCol = col(0xFFFF2A14)
        bezel = Bez.BLACK; bezelW = 0.025f; tube = 0.09f; tubeCol = col(0xFF55575C)
        needle(nd, len = 0.86f, tail = 0.2f, w0 = 0.05f, w1 = 0.014f, tailW = 0.06f); hub(0.11f)
    }
    dial(Q.RPM, 1.25f, 0.5f, 0.42f) {
        style(this); max = 8f; a0 = 135f; sweep = 270f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.88f, 0.97f)
        scale(1f, 5, lMaj = 0.13f, lMin = 0.065f, wMaj = 0.035f, wMin = 0.014f)
        numerals(1f, 0.68f, 0.19f, Fonts.saira, italic = true)
        text("x1000r/min", 0f, -0.3f, 0.07f, Fonts.saira)
    }
    dial(Q.SPEED, 2.02f, 0.58f, 0.32f) {
        style(this); max = 260f; a0 = 135f; sweep = 270f
        scale(20f, 2, lMaj = 0.13f, lMin = 0.07f, wMaj = 0.035f, wMin = 0.015f)
        numerals(40f, 0.68f, 0.16f, Fonts.saira, italic = true)
        text("km/h", 0f, -0.3f, 0.09f, Fonts.saira)
    }
    screen(2.02f - 0.08f, 0.58f + 0.12f, 0.16f, 0.06f, ScreenKind.LCD_NEG, col(0xFFC8E040), 0.006f) { _ ->
        if (rt.b > 0f) text(km(s.odometer), 2.02f, 0.73f, 0.035f, withA(col(0xFFD8F050), rt.b), Fonts.lcd) }
    dualFuelTemp(0.48f, 0.58f, 0.32f, { style(it) }, nd, Fonts.saira)
    dynExtra = {
        // témoin REV (rouge) dans le bas du compte-tours, allumé à l'approche du régime maxi
        val on = s.ignition && (rt.lampTest || s.rpm > spec.engine.redlineRpm - 300f)
        text("REV", 1.25f, 0.5f + 0.42f * 0.48f, 0.04f, if (on) col(0xFFFF2A14) else withA(col(0xFF3A1A14), 0.6f), Fonts.saira, glow = if (on) withA(col(0xFFFF2A14), 0.7f) else 0)
    }
    lampRow(0.95f, 0.98f, 0.09f, 0.035f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.3f, gaugeTau = 0.8f)
}

/**
 * Honda Civic Type R EP3 (photo V6 img017) : trois cadrans blancs côte à côte (compte-tours, compteur avec LCD,
 * carburant / température), chiffres noirs, aiguilles rouges, fins cerclages chromés. Éclairage de nuit supposé
 * par fond translucide.
 */
fun civicEp3(spec: VehicleSpec): Design = Design(2.9f).apply {
    val blk = col(0xFF151515); val nd = col(0xFFE8251A)
    housing = Housing(
        outer = { a -> Sh.hood(0.03f, a - 0.03f, 0.995f, 0.12f, a - 0.12f, 0.02f, 0.06f) },
        opening = { a -> Sh.rr(0.12f, 0.07f, a - 0.24f, 0.88f, 0.3f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF1A1A1C), texScale = 0.4f, plate = col(0xFF0A0A0B), visor = 0.2f)
    fun style(d: Dial) = d.apply {
        face = col(0xFFEDEBE3); faceEdge = col(0xFFC8C5B8); print = blk; lit = blk; faceLit = col(0xFFFFF2DC); redCol = col(0xFFD8201A)
        bezel = Bez.CHROME; bezelW = 0.035f; tube = 0.04f; tubeCol = col(0xFF2A2B2E)
        needle(nd, len = 0.86f, tail = 0.2f, w0 = 0.05f, w1 = 0.014f, tailW = 0.06f); hub(0.11f, HubKind.PAINT, col(0xFF1A1A1C))
    }
    dial(Q.RPM, 0.7f, 0.52f, 0.38f) {
        style(this); max = 9f; a0 = 135f; sweep = 270f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.86f, 0.96f)
        scale(1f, 5, lMaj = 0.13f, lMin = 0.065f, wMaj = 0.035f, wMin = 0.014f)
        numerals(1f, 0.68f, 0.19f, Fonts.rajdhani)
        text("x1000r/min", 0f, -0.3f, 0.07f, Fonts.rajdhani)
    }
    dial(Q.SPEED, 1.45f, 0.5f, 0.42f) {
        style(this); max = 260f; a0 = 135f; sweep = 270f
        scale(20f, 2, lMaj = 0.12f, lMin = 0.06f, wMaj = 0.03f, wMin = 0.013f)
        numerals(20f, 0.71f, 0.12f, Fonts.rajdhani)
        text("km/h", 0f, -0.3f, 0.08f, Fonts.rajdhani)
    }
    screen(1.45f - 0.12f, 0.5f + 0.15f, 0.24f, 0.07f, ScreenKind.LCD_POS, col(0xFFE8F0FF), 0.006f) { _ ->
        if (s.ignition) text(km(s.odometer), 1.45f, 0.685f, 0.04f, Ctx.shade(col(0xFF101010), if (rt.night) 0.2f else 1f), Fonts.lcd) }
    dualFuelTemp(2.18f, 0.55f, 0.32f, { style(it) }, nd, Fonts.rajdhani)
    lampRow(0.93f, 1.14f, 0.09f, 0.035f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.3f, gaugeTau = 0.8f)
}

/**
 * Honda S2000 AP1 (photo V6 img019, combiné éteint) : compte-tours à barres en arc (dépêche Honda : 85 pas de
 * 100 tr/min, clignote au régime maxi), vitesse numérique, barres de température et d'essence, totaliseur LCD.
 */
fun hondaS2000(spec: VehicleSpec): Design = Design(2.5f).apply {
    val amber = col(0xFFFF9A1E); val redc = col(0xFFFF2A14); val white = col(0xFFE8ECF0)
    housing = Housing(
        outer = { a -> Sh.hood(0.02f, a - 0.02f, 0.995f, 0.12f, a - 0.12f, 0.02f, 0.14f) },
        opening = { a -> Sh.rr(0.1f, 0.1f, a - 0.2f, 0.85f, 0.2f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF19191B), texScale = 0.4f, plate = col(0xFF070708), visor = 0.2f)
    val cx = 1.25f; val cy = 0.92f; val R0 = 0.5f; val R1 = 0.62f
    val from = 1.5f; val to = 10f
    fun ang(v: Float) = 196f + 148f * ((v - from) / (to - from))
    screen(0.14f, 0.13f, 2.22f, 0.8f, ScreenKind.LCD_NEG, amber, 0.15f, bezel = false, behind = true) { _ ->
        val a = rt.b
        val rpm = s.rpm / 1000f
        val blinkAll = s.limiter && blink(6f)
        p.style = Paint.Style.STROKE; p.shader = null
        // 85 segments de 100 tr/min
        var v = from
        while (v < to - 0.01f) {
            val t0 = ang(v); val t1 = ang(v + 0.1f)
            val on = s.ignition && (rpm >= v + 0.05f || (s.running && v < from + 0.05f) || (rt.lampTest && rt.ignT > 0.3f))
            val c0 = if (v >= spec.engine.redlineRpm / 1000f) redc else amber
            val col = if (on && !blinkAll) c0 else Kit.withAlpha(c0, 0.07f * (0.3f + a))
            val major = ((v * 10).toInt() % 10) == 0
            p.strokeWidth = u(if (major) 0.11f else 0.09f); p.color = col
            if (on && !blinkAll && a > 0f) p.setShadowLayer(u(0.01f), 0f, 0f, withA(c0, 0.6f)) else p.clearShadowLayer()
            val rm = (R0 + R1) / 2f
            c.drawArc(RectF(u(cx - rm), u(cy - rm), u(cx + rm), u(cy + rm)), t0 + 0.12f, (t1 - t0) * 0.62f, false, p)
            v += 0.1f
        }
        p.clearShadowLayer(); p.style = Paint.Style.FILL
        // chiffres imprimés sur le verre (toujours visibles)
        for (k in 2..10) {
            val t = ang(k.toFloat())
            text("$k", Kit.px(cx, R1 + 0.06f, t), Kit.py(cy, R1 + 0.06f, t), 0.055f, ink(col(0xFFCFCFCF), white), Fonts.chakra)
        }
        text("x1000r/min", cx, 0.81f, 0.03f, ink(col(0xFFA0A0A0), white), Fonts.chakra)
        // hachures de zone rouge imprimées
        p.style = Paint.Style.STROKE; p.strokeWidth = u(0.006f); p.color = ink(col(0xFFC83A20), redc)
        for (k in 0..5) { val t = ang(9f + k * 0.2f); c.drawLine(u(Kit.px(cx, R1 + 0.005f, t)), u(Kit.py(cy, R1 + 0.005f, t)), u(Kit.px(cx, R1 + 0.035f, t + 2f)), u(Kit.py(cy, R1 + 0.035f, t + 2f)), p) }
        p.style = Paint.Style.FILL
        if (s.ignition) {
            // vitesse numérique
            seg7("${s.speed.toInt()}".padStart(3, ' '), cx + 0.13f, 0.56f, 0.14f, withA(amber, a), withA(amber, 0.06f * a), alignRight = true)
            text("km/h", cx + 0.2f, 0.67f, 0.035f, withA(amber, a), Fonts.chakra)
            // température (gauche) et essence (droite) en barres
            for (k in 0 until 8) {
                val ton = (s.coolant - 40f) / 85f * 8f > k
                rr(rect(0.38f, 0.78f - k * 0.045f, 0.12f, 0.03f), 0.004f, withA(amber, a * (if (ton) 1f else 0.08f)))
                val fon = s.fuel * 8f > k
                rr(rect(2.0f, 0.78f - k * 0.045f, 0.12f, 0.03f), 0.004f, withA(amber, a * (if (fon) 1f else 0.08f)))
            }
            text("H", 0.32f, 0.47f, 0.035f, withA(amber, a), Fonts.chakra); text("C", 0.32f, 0.8f, 0.035f, withA(amber, a), Fonts.chakra)
            text("F", 2.18f, 0.47f, 0.035f, withA(amber, a), Fonts.chakra); text("E", 2.18f, 0.8f, 0.035f, withA(amber, a), Fonts.chakra)
            text("ODO " + km(s.odometer), 0.62f, 0.88f, 0.035f, withA(amber, a), Fonts.lcd, Paint.Align.LEFT)
            text(String.format("TRIP %.1f", s.trip % 1000.0), 1.88f, 0.88f, 0.035f, withA(amber, a), Fonts.lcd, Paint.Align.RIGHT)
        }
    }
    lampRow(0.155f, 0.95f, 0.1f, 0.036f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.25f, gaugeTau = 0.5f)
}

/** Style commun des combinés japonais à trois cadrans noirs. */
private fun Design.jpTrio(spec: VehicleSpec, print: Int, litc: Int, nd: Int, font: android.graphics.Typeface, leftSpeedo: Boolean, speedMax: Float,
                          tachMax: Float, bez: Bez, bezW: Float, hood: Materials.Kind, hoodTint: Int, italic: Boolean): List<Dial> {
    housing = Housing(
        outer = { a -> Sh.hood(0.03f, a - 0.03f, 0.995f, 0.16f, a - 0.16f, 0.02f, 0.1f) },
        opening = { a -> Sh.rr(0.12f, 0.07f, a - 0.24f, 0.88f, 0.32f) },
        kind = hood, tint = hoodTint, texScale = 0.45f, plate = col(0xFF080809), visor = 0.22f)
    val st: (Dial) -> Unit = { d -> d.apply {
        face = col(0xFF0B0B0C); this.print = print; lit = litc; redCol = col(0xFFFF2A14)
        bezel = bez; bezelW = bezW; tube = 0.05f
        needle(nd, len = 0.87f, tail = 0.2f, w0 = 0.05f, w1 = 0.014f, tailW = 0.06f); hub(0.11f)
    } }
    val ta = dial(Q.RPM, 1.4f, 0.5f, 0.43f) {
        st(this); max = tachMax; a0 = 135f; sweep = 270f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.88f, 0.97f)
        scale(1f, 5, lMaj = 0.13f, lMin = 0.065f, wMaj = 0.035f, wMin = 0.014f)
        numerals(1f, 0.68f, 0.19f, font, italic = italic)
        text("x1000r/min", 0f, -0.3f, 0.065f, font)
    }
    val sx = if (leftSpeedo) 0.62f else 2.18f; val ox = if (leftSpeedo) 2.18f else 0.62f
    val sp = dial(Q.SPEED, sx, 0.56f, 0.33f) {
        st(this); max = speedMax; a0 = 135f; sweep = 270f
        scale(20f, 2, lMaj = 0.13f, lMin = 0.07f, wMaj = 0.03f, wMin = 0.014f)
        numerals(if (speedMax > 200f) 40f else 20f, 0.68f, 0.16f, font, italic = italic)
        text("km/h", 0f, -0.3f, 0.09f, font)
    }
    dualFuelTemp(ox, 0.56f, 0.33f, st, nd, font)
    return listOf(ta, sp)
}

/**
 * Toyota Supra A80 (connaissance générale ; photo V6 img023 trop lointaine pour les détails) : compte-tours central,
 * compteur à gauche, carburant / température à droite ; chiffres blancs, aiguilles orangées.
 */
fun toyotaSupra(spec: VehicleSpec): Design = Design(2.8f).apply {
    val (_, sp) = jpTrio(spec, col(0xFFF0F0F0), col(0xFFF4F4F4), col(0xFFFF6A1A), Fonts.din, true, 300f, 9f, Bez.BLACK, 0.03f, Materials.Kind.LEATHER, col(0xFF141416), false)
    screen(sp.cx - 0.09f, sp.cy + 0.13f, 0.18f, 0.06f, ScreenKind.LCD_NEG, col(0xFF9AF0B0), 0.006f) { _ ->
        if (rt.b > 0f) text(km(s.odometer), sp.cx, sp.cy + 0.16f, 0.033f, withA(col(0xFFB0F8C0), rt.b), Fonts.lcd) }
    lampRow(0.93f, 1.15f, 0.1f, 0.035f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.2f, stepper = false, crankDim = 0.35f, gaugeTau = 1.2f)
}

/**
 * Nissan Skyline GT-R R34 (connaissance générale, pas de photo) : compte-tours central, compteur 180 km/h
 * (limitation japonaise) à gauche, manomètre de suralimentation et carburant / température à droite ;
 * éclairage blanc, aiguilles rouges. Disposition de la jauge de suralimentation à confirmer.
 */
fun skylineR34(spec: VehicleSpec): Design = Design(2.8f).apply {
    val (_, sp) = jpTrio(spec, col(0xFFF0F0F0), col(0xFFF6F6F6), col(0xFFFF2A14), Fonts.chakra, true, 180f, 10f, Bez.GUN, 0.035f, Materials.Kind.PLASTIC_GRAIN, col(0xFF161618), false)
    // remplace la jauge double de droite par la suralimentation (haut) au-dessus d'un écran
    dials.removeAll { it.cx > 2f }
    dial(Q.BOOST, 2.18f, 0.56f, 0.33f) {
        face = col(0xFF0B0B0C); print = col(0xFFF0F0F0); lit = col(0xFFF6F6F6); redCol = col(0xFFFF2A14); bezel = Bez.GUN; bezelW = 0.035f; tube = 0.05f
        min = -1f; max = 1f; a0 = 135f; sweep = 270f; restAt = 0f
        value = { s, _ -> if (s.running) (-0.55f + s.boost * 1.45f) else 0f }
        ticks += Tick(0.5f, 0.82f, 0.96f, 0.035f); ticks += Tick(0.1f, 0.89f, 0.96f, 0.014f)
        numerals(0.5f, 0.66f, 0.15f, Fonts.chakra, fmt = { v -> if (v == 0f) "0" else "%.1f".format(v) })
        text("x100kPa", 0f, -0.32f, 0.09f, Fonts.chakra); text("BOOST", 0f, 0.35f, 0.1f, Fonts.chakra)
        needle(col(0xFFFF2A14), len = 0.87f, tail = 0.2f, w0 = 0.05f, w1 = 0.014f, tailW = 0.06f); hub(0.11f)
    }
    screen(sp.cx - 0.09f, sp.cy + 0.13f, 0.18f, 0.06f, ScreenKind.LCD_NEG, col(0xFFFF9A2A), 0.006f) { _ ->
        if (rt.b > 0f) text(km(s.odometer), sp.cx, sp.cy + 0.16f, 0.033f, withA(col(0xFFFFAA3A), rt.b), Fonts.lcd) }
    dynExtra = {
        if (s.ignition) for (k in 0 until 6) {
            rr(rect(1.97f + k * 0.03f, 0.93f, 0.02f, 0.025f), 0.003f, if (s.fuel * 6 > k) ink(col(0xFFF0F0F0), col(0xFFF6F6F6)) else withA(col(0xFFF0F0F0), 0.08f))
            rr(rect(2.2f + k * 0.03f, 0.93f, 0.02f, 0.025f), 0.003f, if ((s.coolant - 50f) / 75f * 6 > k) ink(col(0xFFF0F0F0), col(0xFFF6F6F6)) else withA(col(0xFFF0F0F0), 0.08f))
        }
    }
    lampRow(0.93f, 1.15f, 0.1f, 0.035f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.3f, gaugeTau = 1f)
}

/**
 * Mazda RX-8 (connaissance générale, pas de photo) : compte-tours central avec vitesse numérique au centre,
 * manomètre d'huile (présent selon le manuel du propriétaire) à gauche, carburant / température à droite ;
 * éclairage rouge, aiguilles rouges.
 */
fun mazdaRx8(spec: VehicleSpec): Design = Design(2.8f).apply {
    val redl = col(0xFFFF3A2A)
    val (ta, _) = jpTrio(spec, col(0xFFF2E6E4), redl, col(0xFFFF2414), Fonts.din, false, 260f, 10f, Bez.SATIN, 0.04f, Materials.Kind.PLASTIC_GRAIN, col(0xFF141416), false)
    dials.removeAll { it.q == Q.SPEED }
    dial(Q.OIL_P, 2.18f, 0.56f, 0.33f) {
        face = col(0xFF0B0B0C); print = col(0xFFF2E6E4); lit = redl; redCol = col(0xFFFF2A14); bezel = Bez.SATIN; bezelW = 0.04f; tube = 0.05f
        min = 0f; max = 6f; a0 = 150f; sweep = 240f; restAt = 0f
        ticks += Tick(1f, 0.82f, 0.96f, 0.035f); ticks += Tick(0.5f, 0.89f, 0.96f, 0.015f)
        numerals(2f, 0.66f, 0.17f, Fonts.din)
        extra = { d -> icon(Icons.K.OIL, d.cx, d.cy + d.R * 0.42f, d.R * 0.22f, ink(d.print, d.lit)) }
        needle(col(0xFFFF2414), len = 0.87f, tail = 0.2f, w0 = 0.05f, w1 = 0.014f, tailW = 0.06f); hub(0.11f)
    }
    ta.top = { d -> if (rt.b > 0f) {
        rr(rect(d.cx - 0.1f, d.cy + d.R * 0.28f, 0.2f, 0.1f), 0.01f, col(0xFF050505))
        seg7("${s.speed.toInt()}".padStart(3, ' '), d.cx + 0.08f, d.cy + d.R * 0.28f + 0.015f, 0.07f, withA(redl, rt.b), withA(redl, 0.06f * rt.b), alignRight = true)
        text("km/h", d.cx + 0.07f, d.cy + d.R * 0.28f + 0.115f, 0.025f, withA(redl, rt.b), Fonts.din)
    } }
    lampRow(0.93f, 1.15f, 0.1f, 0.035f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.3f, gaugeTau = 0.8f)
}

/**
 * Subaru Impreza WRX STI GD (2005-2007) — connaissance générale : compte-tours central, compteur à droite,
 * carburant / température à gauche, chiffres à éclairage rouge, aiguilles blanches.
 */
fun subaruSti(spec: VehicleSpec): Design = Design(2.8f).apply {
    val (_, sp) = jpTrio(spec, col(0xFFF0E8E6), col(0xFFFF4A2A), col(0xFFF4F4F4), Fonts.din, false, 260f, 9f, Bez.CHROME, 0.04f, Materials.Kind.PLASTIC_GRAIN, col(0xFF161618), true)
    screen(sp.cx - 0.09f, sp.cy + 0.13f, 0.18f, 0.06f, ScreenKind.LCD_NEG, col(0xFFFF4A2A), 0.006f) { _ ->
        if (rt.b > 0f) text(km(s.odometer), sp.cx, sp.cy + 0.16f, 0.033f, withA(col(0xFFFF5A3A), rt.b), Fonts.lcd) }
    lampRow(0.93f, 1.15f, 0.1f, 0.035f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.3f, gaugeTau = 0.8f)
}

/**
 * Dodge Viper GTS (1996-2002) : compte-tours et compteur blancs à cerclages chromés dans la nacelle, et les
 * quatre manomètres de la console centrale (photo V6 img020 : fonds blancs, aiguilles rouges) — eau, pression
 * d'huile, voltmètre, carburant — regroupés à droite.
 */
fun dodgeViper(spec: VehicleSpec): Design = Design(3.3f).apply {
    val white = col(0xFFF2F0E8); val blk = col(0xFF121212); val nd = col(0xFFE0201A)
    housing = Housing(
        outer = { a -> Sh.union(Sh.hood(0.03f, 2.1f, 0.995f, 0.14f, 2.0f, 0.02f, 0.08f), Sh.rr(2.18f, 0.05f, a - 2.2f, 0.92f, 0.12f)) },
        opening = { a -> Sh.union(Sh.pods(0.015f, 0.6f, 0.5f, 0.4f, 1.5f, 0.5f, 0.4f, bridge = RectF(0.6f, 0.2f, 1.5f, 0.8f)), Sh.rr(2.25f, 0.1f, a - 2.34f, 0.82f, 0.08f)) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF19191B), texScale = 0.45f, plate = col(0xFF0B0B0C), visor = 0.18f)
    fun style(d: Dial) = d.apply {
        face = white; faceEdge = col(0xFFC8C4B4); print = blk; lit = blk; faceLit = col(0xFFF8F0DC); redCol = col(0xFFD8201A)
        bezel = Bez.CHROME; bezelW = 0.06f; tube = 0.06f; tubeCol = col(0xFF2A2B2E)
        needle(nd, len = 0.86f, tail = 0.2f, w0 = 0.05f, w1 = 0.014f, tailW = 0.06f); hub(0.11f)
    }
    dial(Q.RPM, 0.6f, 0.5f, 0.4f) {
        style(this); max = 7f; a0 = 135f; sweep = 270f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.86f, 0.97f)
        scale(1f, 5, lMaj = 0.13f, lMin = 0.065f, wMaj = 0.035f, wMin = 0.014f)
        numerals(1f, 0.68f, 0.2f, Fonts.oswald)
        text("RPM X 1000", 0f, -0.3f, 0.07f, Fonts.oswald)
    }
    dial(Q.SPEED, 1.5f, 0.5f, 0.4f) {
        style(this); max = 320f; a0 = 135f; sweep = 270f
        scale(20f, 2, lMaj = 0.12f, lMin = 0.06f, wMaj = 0.03f, wMin = 0.014f)
        numerals(40f, 0.7f, 0.15f, Fonts.oswald)
        text("KM/H", 0f, -0.3f, 0.08f, Fonts.oswald)
    }
    screen(1.5f - 0.1f, 0.5f + 0.15f, 0.2f, 0.06f, ScreenKind.LCD_NEG, col(0xFF60E080), 0.006f) { _ ->
        if (rt.b > 0f) text(km(s.odometer), 1.5f, 0.68f, 0.035f, withA(col(0xFF70F090), rt.b), Fonts.lcd) }
    val small = listOf(Triple(Q.COOLANT, 2.48f to 0.3f, floatArrayOf(40f, 130f)), Triple(Q.OIL_P, 2.98f to 0.3f, floatArrayOf(0f, 6f)),
        Triple(Q.VOLT, 2.48f to 0.73f, floatArrayOf(8f, 18f)), Triple(Q.FUEL, 2.98f to 0.73f, floatArrayOf(0f, 1f)))
    for ((q, pos, rg) in small) dial(q, pos.first, pos.second, 0.17f) {
        style(this); min = rg[0]; max = rg[1]; a0 = 135f; sweep = 270f; restAt = rg[0]; bezelW = 0.09f
        ticks += Tick((max - min) / 4f, 0.78f, 0.96f, 0.05f); ticks += Tick((max - min) / 8f, 0.86f, 0.96f, 0.025f)
        numerals((max - min) / 2f, 0.56f, 0.22f, Fonts.oswald, fmt = { v -> if (q == Q.FUEL) (if (v == 0f) "E" else if (v == 1f) "F" else "½") else "${v.toInt()}" })
        text(when (q) { Q.COOLANT -> "°C"; Q.OIL_P -> "BAR"; Q.VOLT -> "VOLTS"; else -> "FUEL" }, 0f, 0.48f, 0.16f, Fonts.oswald)
        needle(nd, len = 0.88f, tail = 0.15f, w0 = 0.08f, w1 = 0.025f, tailW = 0.08f, height = 0.05f); hub(0.14f)
    }
    lampRow(0.93f, 0.75f, 0.12f, 0.035f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.2f, stepper = false, crankDim = 0.35f, gaugeTau = 1f)
}

/**
 * Ford Mustang GT S550 phase 2 (2018-2023), combiné numérique 12,4" — connaissance générale, pas de photo :
 * compte-tours et compteur virtuels circulaires, informations au centre. Vue « Normal » seule.
 */
fun mustangS550(spec: VehicleSpec): Design = Design(3.0f).apply {
    val white = col(0xFFEFF2F6); val blue = col(0xFF3AA0FF); val redc = col(0xFFFF3A2A)
    housing = Housing(
        outer = { a -> Sh.hood(0.02f, a - 0.02f, 0.995f, 0.14f, a - 0.14f, 0.01f, 0.08f) },
        opening = { a -> Sh.rr(0.1f, 0.07f, a - 0.2f, 0.88f, 0.08f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF141416), texScale = 0.4f, plate = col(0xFF030405), visor = 0.12f)
    screen(0.12f, 0.09f, 2.76f, 0.84f, ScreenKind.TFT, white, 0.05f, bezel = false, behind = true) { _ ->
        if (rt.b > 0f) {
            val a = rt.b
            text(s.gear, 1.5f, 0.42f, 0.2f, withA(white, a), Fonts.teko)
            text("${s.speed.toInt()} km/h", 1.5f, 0.62f, 0.06f, withA(col(0xFFB8C4D0), a), Fonts.teko)
            text(km(s.odometer) + " km", 1.5f, 0.86f, 0.035f, withA(col(0xFF8A96A4), a), Fonts.din)
            // mode de conduite sélectionné (affiché en couleur sur l'écran central)
            if (s.modeName.isNotEmpty()) {
                val mc = when (s.modeName) { "TRACK", "DRAG STRIP" -> redc; "SPORT+" -> col(0xFFFFB020); "SNOW/WET" -> blue; else -> white }
                text(s.modeName, 1.5f, 0.2f, 0.05f, withA(mc, a), Fonts.teko)
            }
            if (s.launch == 1) text("LAUNCH CONTROL", 1.5f, 0.74f, 0.04f, withA(if (blink(3f)) redc else white, a), Fonts.teko)
        }
    }
    fun virt(d: Dial) = d.apply {
        face = 0; print = white; lit = white; redCol = redc; inset = true; bezel = Bez.NONE; tube = 0f; lens = 0f; light = Light.EMISSIVE
        needle(white, len = 1.0f, tail = -0.55f, w0 = 0.03f, w1 = 0.015f, tailW = 0.04f, height = 0.01f); hub(0f, HubKind.NONE)
        dyn = { dd -> if (rt.b > 0f) {
            val v = if (dd.q == Q.RPM) s.rpm / 1000f else s.speed
            p.style = Paint.Style.STROKE; p.shader = null; p.strokeWidth = u(dd.R * 0.05f)
            p.color = withA(blue, 0.85f * rt.b); p.setShadowLayer(u(0.01f), 0f, 0f, withA(blue, rt.b))
            val rr0 = u(dd.R * 0.8f)
            c.drawArc(RectF(u(dd.cx) - rr0, u(dd.cy) - rr0, u(dd.cx) + rr0, u(dd.cy) + rr0), dd.a0, dd.ang(v.coerceIn(dd.min, dd.max)) - dd.a0, false, p)
            p.clearShadowLayer(); p.style = Paint.Style.FILL
        } }
    }
    dial(Q.RPM, 0.68f, 0.5f, 0.38f) {
        virt(this); max = 8f; a0 = 140f; sweep = 260f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.92f, 1f)
        ticks += Tick(1f, 0.86f, 1f, 0.03f); ticks += Tick(0.5f, 0.92f, 1f, 0.015f)
        numerals(1f, 0.68f, 0.17f, Fonts.teko)
        text("RPM x1000", 0f, 0.42f, 0.08f, Fonts.teko)
    }
    dial(Q.SPEED, 2.32f, 0.5f, 0.38f) {
        virt(this); max = 260f; a0 = 140f; sweep = 260f
        ticks += Tick(20f, 0.86f, 1f, 0.03f); ticks += Tick(10f, 0.92f, 1f, 0.015f)
        numerals(40f, 0.68f, 0.15f, Fonts.teko)
        text("KM/H", 0f, 0.42f, 0.08f, Fonts.teko)
    }
    lampRow(0.14f, 1.25f, 0.1f, 0.035f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.ESP, AMBER, L_ESP), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 2.5f, lightFade = 0.9f, gaugeTau = 0.5f)
}
