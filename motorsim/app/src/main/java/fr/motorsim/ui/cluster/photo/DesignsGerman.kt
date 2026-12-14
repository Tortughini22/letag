package fr.motorsim.ui.cluster.photo

import android.graphics.Paint
import android.graphics.RectF
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.Fonts
import fr.motorsim.ui.cluster.Icons
import fr.motorsim.ui.cluster.Kit
import fr.motorsim.ui.material.Materials

/**
 * BMW M5 E60 (2005-2010), d'après la photo de référence V6 (img014) :
 * cadrans graphite, chiffres blancs rétroéclairés orange BMW, aiguilles orange-rouge, grosses lunettes chromées,
 * jauge d'essence dans le compteur, température d'huile dans le compte-tours, zone d'avertissement variable
 * (disque mobile selon la température d'huile, documenté par BMW) ; afficheurs orange au centre (heure,
 * température extérieure, rapport SMG + niveau Drivelogic, totaliseur).
 * Hypothèse : pas de balayage d'aiguilles au contact (non trouvé dans les sources).
 */
fun bmwM5(spec: VehicleSpec): Design = Design(2.7f).apply {
    val orange = col(0xFFFF7A26); val needleC = col(0xFFFF4A14)
    val lcd = col(0xFFFF8C1A)
    housing = Housing(
        outer = { a -> Sh.hood(0.04f, a - 0.04f, 0.995f, 0.17f, a - 0.17f, 0.015f, 0.05f) },
        opening = { a -> Sh.rr(0.13f, 0.075f, a - 0.26f, 0.87f, 0.22f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF1E1E20), texScale = 0.45f, plate = col(0xFF0A0A0B), visor = 0.22f)
    fun style(d: Dial) = d.apply {
        face = col(0xFF34353A); faceEdge = col(0xFF1C1D20); print = col(0xFFF4F4F2); lit = orange; redCol = col(0xFFE8301E)
        bezel = Bez.CHROME; bezelW = 0.085f; tube = 0.05f
        needle(needleC, len = 0.9f, tail = 0.22f, w0 = 0.045f, w1 = 0.012f, tailW = 0.05f)
        hub(0.13f)
    }
    val sp = dial(Q.SPEED, 0.66f, 0.52f, 0.39f) {
        style(this); min = 0f; max = 330f; a0 = 135f; sweep = 270f
        scale(20f, 2, lMaj = 0.12f, lMin = 0.06f, wMaj = 0.028f, wMin = 0.013f)
        numerals(20f, 0.73f, 0.15f, Fonts.din, to = 320f, skip = setOf(1, 3, 5, 7, 9, 11, 13, 15))
        numerals(20f, 0.73f, 0.11f, Fonts.din, from = 20f, to = 320f, skip = setOf(1, 3, 5, 7, 9, 11, 13, 15))
        text("km/h", 0f, -0.3f, 0.075f, Fonts.din)
    }
    // les petites valeurs impaires (20, 60, 100…) en plus petit, comme sur le cadran d'origine
    sp.nums.clear()
    sp.numerals(40f, 0.73f, 0.15f, Fonts.din, to = 320f)
    sp.numerals(40f, 0.75f, 0.1f, Fonts.din, from = 20f, to = 300f)
    insetGauge(sp, Q.FUEL, 0f, 0.52f, 0.34f, 210f, 120f, 0f, 1f, listOf(0f to "0", 0.5f to "", 1f to "1/1"), needleC, Icons.K.FUEL, minor = 0.25f)
    val ta = dial(Q.RPM, 2.04f, 0.52f, 0.39f) {
        style(this); min = 0f; max = 9f; a0 = 135f; sweep = 270f; red = spec.engine.redlineRpm / 1000f
        redBand = floatArrayOf(0.9f, 0.96f)
        scale(1f, 5, lMaj = 0.13f, lMin = 0.06f, wMaj = 0.03f, wMin = 0.013f)
        numerals(1f, 0.71f, 0.2f, Fonts.din)
        text("1/min x 1000", 0f, -0.3f, 0.068f, Fonts.din)
        // zone d'avertissement variable : segments jaunes qui reculent quand l'huile chauffe
        dyn = { d ->
            if (s.ignition) {
                val oil = rt.vals["oilT"] ?: 20f
                val from = lerp(5.5f, 7.8f, (oil - 30f) / 60f)
                val to = d.red
                p.style = Paint.Style.STROKE; p.strokeWidth = u(d.R * 0.05f); p.shader = null
                var v = from
                while (v < to - 0.05f) {
                    val a = d.ang(v); val a2 = d.ang(minOf(v + 0.17f, to))
                    p.color = ink(col(0xFFE0A81C), col(0xFFFFB21E))
                    val rr = u(d.R * 0.83f)
                    c.drawArc(RectF(u(d.cx) - rr, u(d.cy) - rr, u(d.cx) + rr, u(d.cy) + rr), a, (a2 - a) * 0.75f, false, p)
                    v += 0.2f
                }
                p.style = Paint.Style.FILL
            }
        }
    }
    insetGauge(ta, Q.OIL_T, 0f, 0.52f, 0.34f, 210f, 120f, 50f, 150f, listOf(50f to "50", 100f to "", 150f to "150"), needleC, Icons.K.OIL, minor = 25f)
    // ---- centre ----
    lamp(Icons.K.BRAKE, 1.35f, 0.15f, 0.06f, REDW, on = L_BRAKE)
    lamp(Icons.K.TURN_L, 1.17f, 0.15f, 0.05f, GREENW, on = L_NONE)
    lamp(Icons.K.TURN_R, 1.53f, 0.15f, 0.05f, GREENW, on = L_NONE)
    lampRow(0.27f, 1.17f, 0.09f, 0.045f,
        Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL), Triple(Icons.K.ENGINE, AMBER, L_ENGINE),
        Triple(Icons.K.ABS, AMBER, L_NONE), Triple(Icons.K.AIRBAG, REDW, L_NONE), Triple(Icons.K.ESP, AMBER, L_ESP))
    screen(1.14f, 0.35f, 0.42f, 0.17f, ScreenKind.LCD_NEG, lcd, 0.012f) { r ->
        if (rt.b > 0f) {
            val cc = withA(lcd, rt.b)
            text("${if (s.outsideTemp >= 0) "+" else ""}${s.outsideTemp}°C", 1.35f, 0.395f, 0.055f, cc, Fonts.lcd, glow = glowOf(lcd))
            text(s.clock, 1.35f, 0.465f, 0.055f, cc, Fonts.lcd, glow = glowOf(lcd))
        }
    }
    screen(1.14f, 0.56f, 0.42f, 0.2f, ScreenKind.LCD_NEG, lcd, 0.012f) { r ->
        if (rt.b > 0f) {
            val cc = withA(lcd, rt.b)
            val g = if (s.gear == "N" || s.gear == "R") s.gear else if (s.manual) s.gear else "D"
            text(g, 1.28f, 0.66f, 0.15f, cc, Fonts.dinCondBold, glow = glowOf(lcd))
            // niveau Drivelogic : barres croissantes (D1 → D5, S1 → S6)
            val lvl = s.modeName.drop(1).toIntOrNull() ?: 3
            for (k in 0 until 6) {
                val h = 0.025f + k * 0.012f
                rr(rect(1.4f + k * 0.022f, 0.71f - h, 0.015f, h), 0.002f, if (k < lvl) cc else withA(lcd, 0.12f * rt.b))
            }
            if (rt.modeAge < 1.6f) text(s.modeName, 1.47f, 0.6f, 0.045f, cc, Fonts.lcd)
            text(if (s.manual) "S" else "D", 1.17f, 0.6f, 0.04f, cc, Fonts.dinCondBold)
        }
    }
    screen(1.08f, 0.82f, 0.54f, 0.085f, ScreenKind.LCD_NEG, lcd, 0.01f) { _ ->
        if (rt.b > 0f) {
            val cc = withA(lcd, rt.b)
            text(km(s.odometer), 1.11f, 0.865f, 0.05f, cc, Fonts.lcd, Paint.Align.LEFT)
            text(String.format("%.1f", s.trip % 1000.0), 1.6f, 0.865f, 0.05f, cc, Fonts.lcd, Paint.Align.RIGHT)
        }
    }
    startup = Startup(lampTest = 3f, lightFade = 0.3f, sweep = 0f, gaugeTau = 0.8f)
}

/**
 * BMW 330d E46 (2003-2005) — d'après la connaissance générale du combiné E46 (pas de photo dans le dossier V6) :
 * compteur à gauche avec jauge d'essence, compte-tours diesel à droite (0-6) avec température d'eau,
 * afficheurs LCD orange dans le bas des cadrans, éclairage orange-rouge BMW, aiguilles rouge-orange, fins cerclages argent.
 */
fun bmw330dE46(spec: VehicleSpec): Design = Design(2.55f).apply {
    val orange = col(0xFFFF6A1E); val nd = col(0xFFFF3A12); val lcdc = col(0xFFFF7A1A)
    housing = Housing(
        outer = { a -> Sh.hood(0.05f, a - 0.05f, 0.995f, 0.2f, a - 0.2f, 0.02f, 0.07f) },
        opening = { a -> Sh.rr(0.12f, 0.07f, a - 0.24f, 0.88f, 0.3f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF1A1A1C), texScale = 0.45f, plate = col(0xFF08080A), visor = 0.25f)
    fun style(d: Dial) = d.apply {
        face = col(0xFF0D0D0F); print = col(0xFFEFEFEF); lit = orange; redCol = col(0xFFE8281A)
        bezel = Bez.SATIN; bezelW = 0.045f; tube = 0.04f
        needle(nd, len = 0.88f, tail = 0.18f, w0 = 0.04f, w1 = 0.011f, tailW = 0.05f); hub(0.11f)
    }
    val sp = dial(Q.SPEED, 0.73f, 0.51f, 0.41f) {
        style(this); max = 260f; a0 = 130f; sweep = 280f
        scale(20f, 2, lMaj = 0.12f, lMin = 0.06f, wMaj = 0.026f, wMin = 0.012f)
        numerals(20f, 0.73f, 0.13f, Fonts.din)
        text("km/h", 0f, -0.3f, 0.07f)
    }
    insetGauge(sp, Q.FUEL, 0f, 0.6f, 0.3f, 215f, 110f, 0f, 1f, listOf(0f to "0", 0.5f to "", 1f to "1/1"), nd, Icons.K.FUEL, minor = 0.25f, textSize = 0.26f)
    screen(0.73f - 0.13f, 0.51f + 0.08f, 0.26f, 0.075f, ScreenKind.LCD_NEG, lcdc, 0.008f) { _ ->
        if (rt.b > 0f) text(km(s.odometer), 0.73f, 0.627f, 0.05f, withA(lcdc, rt.b), Fonts.lcd, glow = glowOf(lcdc)) }
    val ta = dial(Q.RPM, 2.55f - 0.73f, 0.51f, 0.41f) {
        style(this); max = 6f; a0 = 130f; sweep = 280f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.88f, 0.95f)
        scale(1f, 5, lMaj = 0.13f, lMin = 0.06f, wMaj = 0.03f, wMin = 0.012f)
        numerals(1f, 0.71f, 0.2f, Fonts.din)
        text("1/min x 1000", 0f, -0.3f, 0.065f)
    }
    insetGauge(ta, Q.COOLANT, 0f, 0.6f, 0.3f, 215f, 110f, 50f, 130f, listOf(50f to "", 90f to "", 130f to ""), nd, Icons.K.COOLANT, red = 115f, minor = 10f)
    screen(2.55f - 0.73f - 0.13f, 0.51f + 0.08f, 0.26f, 0.075f, ScreenKind.LCD_NEG, lcdc, 0.008f) { _ ->
        if (rt.b > 0f) text("${s.clock}  ${s.outsideTemp}°C", 2.55f - 0.73f, 0.627f, 0.045f, withA(lcdc, rt.b), Fonts.lcd, glow = glowOf(lcdc)) }
    lampRow(0.24f, 1.1f, 0.09f, 0.045f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.HIGHBEAM, BLUEW, L_NONE), Triple(Icons.K.BRAKE, REDW, L_BRAKE),
        Triple(Icons.K.TURN_R, GREENW, L_NONE))
    lampRow(0.4f, 1.1f, 0.09f, 0.045f, Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL), Triple(Icons.K.GLOW, AMBER, L_GLOW), Triple(Icons.K.ENGINE, AMBER, L_ENGINE))
    lampRow(0.56f, 1.15f, 0.12f, 0.045f, Triple(Icons.K.ABS, AMBER, L_NONE), Triple(Icons.K.AIRBAG, REDW, L_NONE), Triple(Icons.K.ESP, AMBER, L_ESP))
    startup = Startup(lampTest = 3f, lightFade = 0.3f, gaugeTau = 0.8f)
}

/**
 * Mercedes C 63 AMG W204 (photo V6 img016) : trois fûts profonds à lunettes chromées épaisses, compteur central
 * 0-320 km/h avec écran couleur (totaliseur, P R N D + programme C/S/M, heure, température), compte-tours à droite,
 * température d'eau et carburant à gauche, aiguilles rouge-orange lumineuses, visière gainée surpiquée.
 * Le logo AMG n'est pas reproduit.
 */
fun mercedesC63(spec: VehicleSpec): Design = Design(2.9f).apply {
    val white = col(0xFFF2F2F2); val nd = col(0xFFFF3A1E)
    housing = Housing(
        outer = { a -> Sh.hood(0.03f, a - 0.03f, 0.995f, 0.18f, a - 0.18f, 0.01f, 0.08f) },
        opening = { a -> Sh.pods(0.045f, 0.62f, 0.58f, 0.3f, 1.45f, 0.5f, 0.43f, 2.28f, 0.58f, 0.3f, bridge = RectF(0.62f, 0.3f, 2.28f, 0.9f), bridgeR = 0.12f) },
        kind = Materials.Kind.LEATHER, tint = col(0xFF141416), texScale = 0.6f, plate = col(0xFF070708), stitch = col(0xFF7A7B80), visor = 0.2f)
    fun style(d: Dial) = d.apply {
        face = col(0xFF0B0B0D); print = white; lit = white; redCol = col(0xFFE8301E)
        bezel = Bez.CHROME; bezelW = 0.1f; tube = 0.11f; tubeCol = col(0xFF2A2B30)
        needle(nd, len = 0.9f, tail = 0.16f, w0 = 0.04f, w1 = 0.012f, tailW = 0.045f); hub(0.1f)
    }
    dial(Q.SPEED, 1.45f, 0.5f, 0.43f) {
        style(this); max = 320f; a0 = 125f; sweep = 290f
        scale(20f, 2, lMaj = 0.1f, lMin = 0.05f, wMaj = 0.024f, wMin = 0.011f)
        numerals(20f, 0.8f, 0.095f, Fonts.din, from = 20f)
        hub(0.08f)
    }
    screen(1.45f - 0.14f, 0.27f, 0.28f, 0.45f, ScreenKind.TFT, white, 0.015f) { r ->
        if (rt.b > 0f) {
            val a = rt.b; val wc = withA(white, a)
            text("${String.format("%.1f", s.trip % 10000.0)} km", 1.45f, 0.32f, 0.032f, wc, Fonts.din)
            text("${s.odometer.toLong()} km", 1.45f, 0.36f, 0.03f, withA(col(0xFFB8B8B8), a), Fonts.din)
            // P R N D + programme
            val sel = "PRND"; var x = 1.36f
            for (ch in sel) {
                val on = s.selector == ch
                if (on) rr(rect(x - 0.019f, 0.575f, 0.038f, 0.05f), 0.006f, withA(col(0xFFE6E6E6), a))
                text("$ch", x, 0.6f, 0.04f, if (on) withA(col(0xFF101010), a) else withA(col(0xFF8A8A8A), a), Fonts.dinCondBold)
                x += 0.045f
            }
            val prog = s.modeName.ifEmpty { "C" }
            text(prog, 1.55f, 0.6f, 0.042f, withA(if (rt.modeAge < 2f && blink(3f)) col(0xFFFFFFFF) else col(0xFFE6E6E6), a), Fonts.dinCondBold)
            if (s.selector == 'D') text(if (s.manual || s.gear.firstOrNull()?.isLetter() == true) s.gear else "D" + s.gear, 1.45f, 0.42f, 0.045f, wc, Fonts.dinCondBold)
            text("${s.clock}   ${s.outsideTemp}.0°C", 1.45f, 0.67f, 0.03f, wc, Fonts.din)
        }
    }
    dial(Q.RPM, 2.28f, 0.58f, 0.3f) {
        style(this); max = 8f; a0 = 125f; sweep = 290f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.86f, 0.95f)
        scale(1f, 5, lMaj = 0.14f, lMin = 0.07f, wMaj = 0.035f, wMin = 0.015f)
        numerals(1f, 0.66f, 0.2f, Fonts.din)
        text("1/min x1000", 0f, -0.3f, 0.08f)
        text("6.3 V8", 0.32f, 0.55f, 0.1f, Fonts.din)
    }
    val lt = dial(Q.COOLANT, 0.62f, 0.58f, 0.3f) {
        style(this); min = 40f; max = 120f; a0 = 205f; sweep = 130f; restAt = 40f
        ticks += Tick(10f, 0.86f, 0.95f, 0.02f); ticks += Tick(40f, 0.8f, 0.95f, 0.035f)
        numerals(1f, 0.66f, 0.17f, Fonts.din, from = 40f, to = 40f); numerals(1f, 0.66f, 0.17f, Fonts.din, from = 120f, to = 120f)
        numerals(1f, 0.66f, 0.17f, Fonts.din, from = 80f, to = 80f)
        text("°C", 0.3f, 0.06f, 0.12f)
    }
    dial(Q.FUEL, 0.62f, 0.58f, 0.3f) {
        styleFrom(lt); inset = true; bezel = Bez.NONE; tube = 0f; lens = 0f; min = 0f; max = 1f; a0 = 155f; sweep = -130f; restAt = 0f
        ticks += Tick(0.25f, 0.86f, 0.95f, 0.02f); ticks += Tick(0.5f, 0.8f, 0.95f, 0.035f)
        text("0", -0.6f, 0.36f, 0.15f); text("1/1", 0.6f, 0.36f, 0.15f)
        needle(nd, len = 0.9f, tail = 0.16f, w0 = 0.04f, w1 = 0.012f, tailW = 0.045f); hub(0.12f)
        extra = { d -> icon(Icons.K.FUEL, d.cx, d.cy + d.R * 0.42f, d.R * 0.18f, ink(d.print, d.lit)) }
    }
    lamp(Icons.K.TURN_L, 1.1f, 0.88f, 0.04f, GREENW, on = L_NONE); lamp(Icons.K.TURN_R, 1.8f, 0.88f, 0.04f, GREENW, on = L_NONE)
    lampRow(0.84f, 0.47f, 0.08f, 0.04f, Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.ABS, AMBER, L_NONE))
    lampRow(0.84f, 2.13f, 0.08f, 0.04f, Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL), Triple(Icons.K.ESP, AMBER, L_ESP))
    startup = Startup(lampTest = 2.5f, lightFade = 0.6f, sweep = 0f, home = 4f, gaugeTau = 0.7f)
}

/**
 * Volkswagen Golf IV (1J) — TDI : cadrans noirs à éclairage bleu, aiguilles rouges ; R32 (photo V6 img032) :
 * fonds bleus, chiffres blancs, cerclages chromés, inscription R32. Deux petites jauges (température, carburant)
 * au-dessus de l'afficheur multifonction rouge central, LCD rouges en bas des cadrans. Pas de balayage d'aiguilles.
 */
fun golf4(spec: VehicleSpec, r32: Boolean): Design = Design(2.75f).apply {
    val blue = col(0xFF5A7CFF); val redc = col(0xFFFF2410); val lcdc = col(0xFFFF3418)
    val cp = spec.ui.clusterParams
    housing = Housing(
        outer = { a -> Sh.hood(0.04f, a - 0.04f, 0.995f, 0.16f, a - 0.16f, 0.02f, 0.09f) },
        opening = { a -> Sh.pods(0.03f, 0.66f, 0.52f, 0.41f, a - 0.66f, 0.52f, 0.41f, bridge = RectF(0.66f, 0.12f, a - 0.66f, 0.9f), bridgeR = 0.05f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF18181A), texScale = 0.4f, plate = col(0xFF070708), visor = 0.2f)
    fun style(d: Dial) = d.apply {
        if (r32) { face = col(0xFF22357E); faceEdge = col(0xFF0E1838); print = col(0xFFF0F2FA); lit = col(0xFFC8D4FF) }
        else { face = col(0xFF0C0C0E); print = col(0xFFB9C2E8); lit = blue }
        redCol = redc; bezel = if (r32) Bez.CHROME else Bez.BLACK; bezelW = if (r32) 0.05f else 0.03f; tube = 0.035f
        needle(redc, len = 0.86f, tail = 0.2f, w0 = 0.05f, w1 = 0.014f, tailW = 0.06f); hub(0.11f, if (r32) HubKind.CHROME else HubKind.DOME_BLACK)
    }
    val tmax = if (r32) 8f else cp.f("tachMax", 6f)
    dial(Q.RPM, 0.66f, 0.52f, 0.41f) {
        style(this); max = tmax; a0 = 132f; sweep = 276f; red = cp.f("redFrom", spec.engine.redlineRpm / 1000f); redBand = floatArrayOf(0.89f, 0.95f)
        scale(1f, 4, lMaj = 0.14f, lMin = 0.08f, wMaj = 0.03f, wMin = 0.013f)
        numerals(1f, 0.64f, 0.18f, Fonts.dinCond)
        text("1/min x 1000", 0f, -0.3f, 0.06f, Fonts.dinCond)
        if (r32) text("R32", 0f, -0.45f, 0.1f, Fonts.exoItalic, color = col(0xFFE8EAF2))
    }
    val smax = if (r32) 300f else cp.f("speedMax", 240f)
    dial(Q.SPEED, 2.09f, 0.52f, 0.41f) {
        style(this); max = smax; a0 = 132f; sweep = 276f
        scale(20f, 2, lMaj = 0.13f, lMin = 0.07f, wMaj = 0.028f, wMin = 0.012f)
        numerals(20f, 0.66f, 0.11f, Fonts.dinCond, from = 20f)
        text("km/h", 0f, -0.3f, 0.06f, Fonts.dinCond)
    }
    // LCD en bas des cadrans
    screen(0.66f - 0.13f, 0.52f + 0.17f, 0.26f, 0.08f, ScreenKind.LCD_NEG, lcdc, 0.008f) { _ ->
        if (rt.b > 0f) seg7(s.clock, 0.66f - 0.075f, 0.52f + 0.185f, 0.05f, withA(lcdc, rt.b), withA(lcdc, 0.08f * rt.b)) }
    screen(2.09f - 0.13f, 0.52f + 0.17f, 0.26f, 0.08f, ScreenKind.LCD_NEG, lcdc, 0.008f) { _ ->
        if (rt.b > 0f) seg7(km(s.odometer), 2.09f + 0.115f, 0.52f + 0.185f, 0.05f, withA(lcdc, rt.b), withA(lcdc, 0.08f * rt.b), alignRight = true) }
    // petites jauges au centre
    for ((q, x) in listOf(Q.COOLANT to 1.265f, Q.FUEL to 1.485f)) dial(q, x, 0.235f, 0.095f) {
        style(this); bezelW = 0.08f; tube = 0.06f; lens = 0.6f
        if (q == Q.COOLANT) { min = 50f; max = 130f; restAt = 50f; red = 115f } else { min = 0f; max = 1f }
        a0 = 220f; sweep = 100f
        ticks += Tick((max - min) / 4f, 0.8f, 0.96f, 0.05f)
        needle(redc, len = 0.95f, tail = 0.15f, w0 = 0.09f, w1 = 0.03f, tailW = 0.09f, height = 0.06f); hub(0.16f)
        extra = { d -> icon(if (d.q == Q.COOLANT) Icons.K.COOLANT else Icons.K.FUEL, d.cx, d.cy + d.R * 0.45f, d.R * 0.35f, ink(d.print, d.lit)) }
    }
    screen(1.185f, 0.42f, 0.38f, 0.32f, ScreenKind.DOT, lcdc, 0.012f) { _ ->
        if (rt.b > 0f) {
            val cc = withA(lcdc, rt.b); val g = glowOf(lcdc, 0.7f)
            text("${s.outsideTemp}.0 °C", 1.375f, 0.48f, 0.045f, cc, Fonts.lcd, glow = g)
            text(String.format("%.1f km", s.trip % 1000.0), 1.375f, 0.55f, 0.045f, cc, Fonts.lcd, glow = g)
            text(if (s.running) "${(s.speed / 2.2f).toInt()} km/h ø" else "---", 1.375f, 0.62f, 0.04f, cc, Fonts.lcd, glow = g)
            text(s.gear, 1.375f, 0.69f, 0.04f, cc, Fonts.lcd, glow = g)
        }
    }
    lampRow(0.84f, 1.15f, 0.045f, 0.04f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(if (r32) Icons.K.ENGINE else Icons.K.GLOW, AMBER, if (r32) L_ENGINE else L_GLOW), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.25f, sweep = 0f, gaugeTau = 2.2f)
}

/**
 * Porsche 911 (992.1) Turbo S et GT3 RS (photo V6 img026, Turbo S) : compte-tours physique central à bande
 * gris clair et chiffres noirs, disque noir intérieur (vitesse numérique, rapport, nom du modèle), aiguille blanche à
 * gros moyeu ; écrans latéraux : compteur virtuel à gauche, informations véhicule à droite avec le mode.
 * GT3 RS en mode TRACK : « Track Screen » (écrans latéraux réduits à l'essentiel). Pas de logo Porsche.
 */
fun porsche992(spec: VehicleSpec, gt3: Boolean): Design = Design(3.3f).apply {
    val band = col(0xFFC9CBCD); val blk = col(0xFF111214); val nd = col(0xFFF4F4F4); val redc = col(0xFFE0281A)
    val cx = 1.65f; val cy = 0.5f; val R = 0.42f
    housing = Housing(
        outer = { a -> Sh.hood(0.02f, a - 0.02f, 0.995f, 0.12f, a - 0.12f, 0.01f, 0.06f) },
        opening = { a -> Sh.rr(0.09f, 0.06f, a - 0.18f, 0.9f, 0.12f) },
        kind = Materials.Kind.LEATHER, tint = col(0xFF111113), texScale = 0.55f, plate = col(0xFF040405), stitch = col(0xFF3C3D42), visor = 0.18f)
    val tmax = if (gt3) 10f else 8f
    dial(Q.RPM, cx, cy, R) {
        face = band; faceEdge = col(0xFF9EA1A4); print = blk; lit = blk; redCol = redc; light = Light.TRANS
        faceLit = col(0xFFE4E6E8)
        bezel = Bez.CHROME; bezelW = 0.06f; tube = 0.06f; tubeCol = col(0xFF1E1F22)
        max = tmax; a0 = 145f; sweep = 250f; red = spec.engine.redlineRpm / 1000f
        ticks += Tick(1f, 0.82f, 0.98f, 0.03f); ticks += Tick(0.5f, 0.88f, 0.98f, 0.018f); ticks += Tick(0.25f, 0.92f, 0.98f, 0.01f)
        numerals(1f, 0.71f, 0.17f, Fonts.din)
        needle(nd, len = 0.93f, tail = 0.12f, w0 = 0.04f, w1 = 0.02f, tailW = 0.05f, height = 0.03f, round = true)
        hub(0.14f, HubKind.CHROME)
        extra = { d ->
            // disque intérieur noir
            p.shader = null; p.style = android.graphics.Paint.Style.FILL; p.color = amb(col(0xFF0B0B0D))
            c.drawCircle(u(d.cx), u(d.cy), u(d.R * 0.58f), p)
            text(if (gt3) "GT3 RS" else "Turbo S", d.cx + d.R * 0.05f, d.cy - d.R * 0.2f, d.R * 0.12f, ink(col(0xFFD8D8D8), col(0xFFE8E8E8)), Fonts.exoItalic)
            text("1/min x 1000", d.cx, d.cy + d.R * 0.86f, d.R * 0.05f, ink(blk, blk))
        }
        top = { d ->
            if (rt.b > 0f) {
                val a = rt.b
                text("${s.speed.toInt()}", d.cx - d.R * 0.05f, d.cy + d.R * 0.33f, d.R * 0.2f, withA(col(0xFFF2F2F2), a), Fonts.din, android.graphics.Paint.Align.RIGHT)
                text("km/h", d.cx - d.R * 0.16f, d.cy + d.R * 0.45f, d.R * 0.06f, withA(col(0xFFB0B0B0), a), Fonts.din)
                val g = if (s.selector == 'P' || s.selector == 'R' || s.selector == 'N') "${s.selector}" else if (s.manual) s.gear else s.gear
                text(g, d.cx + d.R * 0.2f, d.cy + d.R * 0.33f, d.R * 0.2f, withA(if (s.selector == 'P') redc else col(0xFFF2F2F2), a), Fonts.din)
                text(if (s.manual) "M" else "PRND", d.cx + d.R * 0.2f, d.cy + d.R * 0.45f, d.R * 0.05f, withA(col(0xFF9A9A9A), a), Fonts.din)
                if (s.handbrake) text("BRAKE", d.cx - d.R * 0.28f, d.cy - d.R * 0.02f, d.R * 0.06f, withA(redc, a), Fonts.din)
            }
        }
    }
    // écran gauche : compteur virtuel (cadran partiellement caché par la courbure de la dalle)
    screen(0.12f, 0.08f, 1.02f, 0.86f, ScreenKind.TFT, nd, 0.04f, bezel = false) { _ ->
        if (rt.b > 0f) {
            val a = rt.b
            val track = gt3 && s.modeName == "TRACK"
            if (!track) {
                val vcx = 0.62f; val vcy = 0.5f; val vr = 0.38f
                p.style = android.graphics.Paint.Style.STROKE; p.shader = null
                for (v in 0..330 step 5) {
                    val ang = 140f + 260f * v / 330f
                    val maj = v % 25 == 0
                    p.strokeWidth = u(if (maj) 0.005f else 0.0025f); p.color = withA(col(0xFFE8E8E8), a * (if (maj) 1f else 0.6f))
                    val r0 = if (maj) vr - 0.04f else vr - 0.02f
                    c.drawLine(u(Kit.px(vcx, vr, ang)), u(Kit.py(vcy, vr, ang)), u(Kit.px(vcx, r0, ang)), u(Kit.py(vcy, r0, ang)), p)
                    if (v % 50 == 0) text("$v", Kit.px(vcx, vr - 0.085f, ang), Kit.py(vcy, vr - 0.085f, ang), 0.042f, withA(col(0xFFE8E8E8), a), Fonts.din)
                }
                val ang = 140f + 260f * (s.speed.coerceIn(0f, 330f)) / 330f
                p.strokeWidth = u(0.008f); p.color = withA(col(0xFFF4F4F4), a); p.strokeCap = android.graphics.Paint.Cap.ROUND
                c.drawLine(u(vcx), u(vcy), u(Kit.px(vcx, vr - 0.03f, ang)), u(Kit.py(vcy, vr - 0.03f, ang)), p)
                p.style = android.graphics.Paint.Style.FILL; p.color = withA(col(0xFF9A9A9A), a); c.drawCircle(u(vcx), u(vcy), u(0.022f), p)
                p.strokeCap = android.graphics.Paint.Cap.BUTT
                text("km/h", vcx + 0.2f, vcy + 0.28f, 0.035f, withA(col(0xFFB8B8B8), a), Fonts.din)
            }
            text(String.format("%.1f km", s.trip % 1000.0), 0.3f, 0.82f, 0.04f, withA(col(0xFFE8E8E8), a), Fonts.din)
            text("${s.odometer.toLong()} km", 0.3f, 0.88f, 0.04f, withA(col(0xFFE8E8E8), a), Fonts.din)
            if (track) for ((i, t) in listOf("2.3", "2.3", "2.1", "2.1").withIndex()) {
                val x = 0.45f + (i % 2) * 0.3f; val y = 0.3f + (i / 2) * 0.3f
                rr(rect(x - 0.08f, y - 0.1f, 0.16f, 0.2f), 0.03f, withA(col(0xFF1C1D20), a))
                text(t, x, y, 0.06f, withA(col(0xFFE8E8E8), a), Fonts.din); text("bar", x, y + 0.06f, 0.03f, withA(col(0xFF9A9A9A), a), Fonts.din)
            }
        }
    }
    // écran droit : informations véhicule, mode de conduite
    screen(2.16f, 0.08f, 1.02f, 0.86f, ScreenKind.TFT, nd, 0.04f, bezel = false) { _ ->
        if (rt.b > 0f) {
            val a = rt.b; val wc = withA(col(0xFFEDEDED), a)
            text("Véhicule", 2.9f, 0.2f, 0.05f, wc, Fonts.din, android.graphics.Paint.Align.RIGHT)
            text("Général", 2.9f, 0.27f, 0.04f, withA(col(0xFFB0B0B0), a), Fonts.din, android.graphics.Paint.Align.RIGHT)
            val oil = rt.vals["oilT"] ?: 20f
            val bars = listOf(Icons.K.FUEL to s.fuel, Icons.K.COOLANT to ((s.coolant - 40f) / 90f), Icons.K.OIL to ((oil - 40f) / 100f), Icons.K.BATTERY to (if (s.running) 0.72f else 0.6f))
            for ((i, b) in bars.withIndex()) {
                val y = 0.38f + i * 0.1f
                icon(b.first, 2.38f, y, 0.045f, wc, false)
                rr(rect(2.46f, y - 0.012f, 0.42f, 0.024f), 0.004f, withA(col(0xFF3A3B40), a))
                rr(rect(2.46f, y - 0.012f, 0.42f * b.second.coerceIn(0.02f, 1f), 0.024f), 0.004f, wc)
                rr(rect(2.46f + 0.42f * 0.85f, y - 0.016f, 0.006f, 0.032f), 0.001f, withA(redc, a))
            }
            val big = rt.modeAge < 1.8f
            val wet = s.modeName == "WET"
            text(s.modeName.uppercase(), 2.95f, 0.86f, if (big) 0.06f else 0.045f, if (wet) withA(col(0xFF5AA8FF), a) else wc, Fonts.dinCondBold, android.graphics.Paint.Align.RIGHT)
            if (wet) text("PSM actif · réponse adoucie", 2.95f, 0.785f, 0.028f, withA(col(0xFF9CC8FF), a), Fonts.din, android.graphics.Paint.Align.RIGHT)
            if (s.sportResponse > 0f) {
                // Sport Response : bandeau et compte à rebours des 20 s (présentation hyp.)
                rr(rect(2.30f, 0.69f, 0.65f, 0.06f), 0.01f, withA(col(0xFF5A1410), a))
                rr(rect(2.30f, 0.69f, 0.65f * (s.sportResponse / 20f).coerceIn(0f, 1f), 0.06f), 0.01f, withA(redc, a))
                text("SPORT RESPONSE  ${kotlin.math.ceil(s.sportResponse).toInt()} s", 2.625f, 0.72f, 0.032f, wc, Fonts.dinCondBold)
            }
        }
    }
    lamp(Icons.K.TURN_L, 1.27f, 0.1f, 0.035f, GREENW, on = L_NONE); lamp(Icons.K.TURN_R, 2.03f, 0.1f, 0.035f, GREENW, on = L_NONE)
    lampRow(0.92f, 1.4f, 0.085f, 0.035f, Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL), Triple(Icons.K.ESP, AMBER, L_ESP))
    startup = Startup(lampTest = 2.5f, lightFade = 0.8f, sweep = 1.9f, sweepDelay = 0.35f, gaugeTau = 0.6f)
}

/**
 * Porsche Carrera GT (2004-2006) — connaissance générale, pas de photo dans le dossier : trois cadrans noirs à
 * cerclages aluminium satiné dans une visière cuir surpiquée, compte-tours central (affichage numérique de la vitesse
 * intégré), compteur à gauche, température d'eau et carburant à droite. Disposition et graduations à confirmer.
 */
fun porscheCarreraGT(spec: VehicleSpec): Design = Design(2.8f).apply {
    val white = col(0xFFF0F0F0); val nd = col(0xFFF04A1E)
    housing = Housing(
        outer = { a -> Sh.hood(0.03f, a - 0.03f, 0.995f, 0.2f, a - 0.2f, 0.02f, 0.1f) },
        opening = { a -> Sh.pods(0.03f, 0.62f, 0.58f, 0.33f, 1.4f, 0.5f, 0.43f, 2.18f, 0.58f, 0.33f, bridge = RectF(0.62f, 0.4f, 2.18f, 0.9f), bridgeR = 0.1f) },
        kind = Materials.Kind.LEATHER, tint = col(0xFF2A1E18), texScale = 0.6f, plate = col(0xFF070708), stitch = col(0xFF8A6A52), visor = 0.22f)
    fun style(d: Dial) = d.apply {
        face = col(0xFF0C0C0D); print = white; lit = white; redCol = col(0xFFE0301E)
        bezel = Bez.SATIN; bezelW = 0.06f; tube = 0.08f; tubeCol = col(0xFF202124)
        needle(nd, len = 0.9f, tail = 0.15f, w0 = 0.04f, w1 = 0.012f, tailW = 0.05f); hub(0.1f)
    }
    dial(Q.SPEED, 0.62f, 0.58f, 0.33f) {
        style(this); max = 360f; a0 = 135f; sweep = 270f
        scale(20f, 2, lMaj = 0.12f, lMin = 0.06f, wMaj = 0.03f, wMin = 0.014f)
        numerals(40f, 0.7f, 0.15f, Fonts.din)
        text("km/h", 0f, 0.4f, 0.09f)
    }
    dial(Q.RPM, 1.4f, 0.5f, 0.43f) {
        style(this); max = 10f; a0 = 135f; sweep = 270f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.88f, 0.96f)
        scale(1f, 5, lMaj = 0.13f, lMin = 0.065f, wMaj = 0.03f, wMin = 0.013f)
        numerals(1f, 0.71f, 0.17f, Fonts.din)
        text("1/min x 1000", 0f, -0.3f, 0.06f)
        top = { d -> if (rt.b > 0f) {
            rr(rect(d.cx - 0.1f, d.cy + d.R * 0.32f, 0.2f, 0.08f), 0.01f, withA(col(0xFF050506), 0.9f))
            text("${s.speed.toInt()}", d.cx + 0.07f, d.cy + d.R * 0.32f + 0.04f, 0.06f, withA(white, rt.b), Fonts.dinCond, android.graphics.Paint.Align.RIGHT)
            text("km/h", d.cx + 0.08f, d.cy + d.R * 0.32f + 0.055f, 0.022f, withA(col(0xFFA0A0A0), rt.b), Fonts.din, android.graphics.Paint.Align.LEFT)
        } }
    }
    dial(Q.COOLANT, 2.18f, 0.58f, 0.33f) {
        style(this); min = 50f; max = 130f; a0 = 205f; sweep = 130f; restAt = 50f; red = 120f
        ticks += Tick(10f, 0.86f, 0.96f, 0.025f); ticks += Tick(40f, 0.8f, 0.96f, 0.04f)
        numerals(40f, 0.66f, 0.15f, Fonts.din, from = 50f, to = 130f, fmt = { v -> if (v == 90f) "90" else if (v == 50f) "50" else "130" })
        text("°C", 0f, 0.18f, 0.11f)
    }
    dial(Q.FUEL, 2.18f, 0.58f, 0.33f) {
        style(this); inset = true; bezel = Bez.NONE; tube = 0f; lens = 0f; min = 0f; max = 1f; a0 = 155f; sweep = -130f; restAt = 0f
        ticks += Tick(0.25f, 0.86f, 0.96f, 0.025f)
        text("0", -0.62f, 0.36f, 0.14f); text("1/1", 0.6f, 0.36f, 0.14f)
        extra = { d -> icon(Icons.K.FUEL, d.cx, d.cy + d.R * 0.42f, d.R * 0.18f, ink(d.print, d.lit)) }
    }
    lampRow(0.92f, 1.13f, 0.09f, 0.04f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.4f, gaugeTau = 0.8f)
}

/**
 * smart fortwo 451 (photo V6 img034) : demi-cadran blanc (échelle non linéaire, plus étalée jusqu'à 60 km/h),
 * flèches de clignotants et triangle de détresse imprimés, aiguille rouge sortant de sous l'afficheur, grand
 * LCD positif gris-vert : jauge d'essence en segments, rapport (A/N/R), totaliseur, heure.
 */
fun smart451(spec: VehicleSpec): Design = Design(1.7f).apply {
    val nd = col(0xFFE8251A)
    housing = Housing(
        outer = { _ -> Sh.union(Sh.circle(0.85f, 0.58f, 0.52f), Sh.rr(0.12f, 0.42f, 1.46f, 0.57f, 0.16f)) },
        opening = { _ -> Sh.union(Sh.circle(0.85f, 0.6f, 0.43f), Sh.rr(0.3f, 0.52f, 1.1f, 0.41f, 0.08f)) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF141416), texScale = 0.35f, plate = col(0xFF0B0B0C), visor = 0.16f)
    dial(Q.SPEED, 0.85f, 0.66f, 0.4f) {
        face = col(0xFFF1F1EE); faceEdge = col(0xFFCFCFCB); print = col(0xFF141414); lit = col(0xFFF4F4F4); redCol = nd
        bezel = Bez.BLACK; bezelW = 0.03f; tube = 0.04f; tubeCol = col(0xFF1A1A1C)
        max = 160f; a0 = 180f; sweep = 180f
        map = { v -> if (v <= 60f) v / 60f * 0.45f else 0.45f + (v - 60f) / 100f * 0.55f }
        ticks += Tick(10f, 0.86f, 0.97f, 0.02f, to = 60f); ticks += Tick(20f, 0.86f, 0.97f, 0.02f, from = 60f)
        ticks += Tick(5f, 0.91f, 0.97f, 0.01f, to = 60f); ticks += Tick(10f, 0.91f, 0.97f, 0.01f, from = 60f)
        numerals(10f, 0.75f, 0.1f, Fonts.futura, from = 10f, to = 60f)
        numerals(20f, 0.75f, 0.1f, Fonts.futura, from = 80f, to = 160f)
        numerals(1f, 0.8f, 0.08f, Fonts.futura, from = 0f, to = 0f, color = nd)
        needle(nd, len = 0.93f, tail = 0f, w0 = 0.03f, w1 = 0.012f, tailW = 0.03f, height = 0.025f); hub(0f, HubKind.NONE)
        extra = { d ->
            text("km/h", d.cx, d.cy - d.R * 0.45f, d.R * 0.06f, ink(d.print, d.lit), Fonts.futura)
        }
    }
    lamp(Icons.K.TURN_L, 0.66f, 0.5f, 0.05f, GREENW, on = L_NONE)
    lamp(Icons.K.TURN_R, 1.04f, 0.5f, 0.05f, GREENW, on = L_NONE)
    lamp(Icons.K.BRAKE, 0.85f, 0.48f, 0.045f, REDW, on = L_BRAKE)
    screen(0.36f, 0.67f, 0.98f, 0.24f, ScreenKind.LCD_POS, col(0xFFB8F0C0), 0.02f) { _ ->
        val on = s.ignition
        val segOn = Ctx.shade(col(0xFF101410), if (rt.night) 0.3f else 1f); val segOff = withA(col(0xFF101410), 0.06f)
        // essence : 8 segments
        for (k in 0 until 8) rr(rect(0.42f + k * 0.032f, 0.835f - k * 0.006f, 0.022f, 0.025f + k * 0.006f), 0.003f, if (on && s.fuel * 8f > k) segOn else segOff)
        if (on) {
            text(if (s.selector == 'N' || s.selector == 'R') "${s.selector}" else (if (s.manual) "" else "A") + s.gear, 0.85f, 0.8f, 0.09f, segOn, Fonts.lcd)
            text(km(s.odometer), 1.28f, 0.86f, 0.045f, segOn, Fonts.lcd, android.graphics.Paint.Align.RIGHT)
            text(s.clock, 1.28f, 0.74f, 0.045f, segOn, Fonts.lcd, android.graphics.Paint.Align.RIGHT)
            text("${s.outsideTemp}°C", 0.42f, 0.74f, 0.04f, segOn, Fonts.lcd, android.graphics.Paint.Align.LEFT)
        }
    }
    lampRow(0.955f, 0.6f, 0.08f, 0.035f, Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL), Triple(Icons.K.ENGINE, AMBER, L_ENGINE),
        Triple(Icons.K.ABS, AMBER, L_NONE), Triple(Icons.K.AIRBAG, REDW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.3f, gaugeTau = 0.6f)
}

/**
 * Bugatti Chiron (photo V6 img024) : compteur mécanique central gradué jusqu'à 500 km/h (documenté par Bugatti),
 * cadran bleu nuit à graduations fines, lunette chromée, vitesse et sélecteur numériques sous le moyeu ; deux écrans
 * latéraux (puissance à gauche, menus à droite) qui s'épurent quand la vitesse augmente (rapporté par la presse).
 * Le macaron Bugatti n'est pas reproduit.
 */
fun bugattiChiron(spec: VehicleSpec): Design = Design(3.0f).apply {
    val white = col(0xFFF2F4F8); val blue = col(0xFF3A8CFF)
    housing = Housing(
        outer = { a -> Sh.hood(0.02f, a - 0.02f, 0.995f, 0.15f, a - 0.15f, 0.01f, 0.07f) },
        opening = { a -> Sh.rr(0.1f, 0.06f, a - 0.2f, 0.9f, 0.14f) },
        kind = Materials.Kind.LEATHER, tint = col(0xFF16181C), texScale = 0.55f, plate = col(0xFF05070B), stitch = col(0xFF8A96A8), visor = 0.16f)
    dial(Q.SPEED, 1.5f, 0.5f, 0.44f) {
        face = col(0xFF0E1626); faceEdge = col(0xFF04070D); print = white; lit = white; redCol = col(0xFFE0301E)
        bezel = Bez.CHROME; bezelW = 0.07f; tube = 0.05f; tubeCol = col(0xFF1A1E26)
        max = 500f; a0 = 135f; sweep = 270f; sweeps = false
        ticks += Tick(50f, 0.84f, 0.97f, 0.022f); ticks += Tick(10f, 0.89f, 0.97f, 0.012f); ticks += Tick(2f, 0.93f, 0.97f, 0.005f)
        numerals(50f, 0.73f, 0.1f, Fonts.din)
        needle(white, len = 0.93f, tail = 0.2f, w0 = 0.025f, w1 = 0.008f, tailW = 0.03f, height = 0.04f); hub(0.07f, HubKind.CHROME)
        top = { d -> if (rt.b > 0f) {
            val a = rt.b
            text("%03d".format(s.speed.toInt()), d.cx, d.cy + d.R * 0.42f, d.R * 0.15f, withA(white, a), Fonts.din)
            text("km/h", d.cx + d.R * 0.23f, d.cy + d.R * 0.45f, d.R * 0.05f, withA(col(0xFFB0B8C8), a), Fonts.din)
            var x = d.cx - d.R * 0.15f
            for (ch in "PRNDS") { text("$ch", x, d.cy + d.R * 0.58f, d.R * 0.06f, withA(if (s.selector == ch || (ch == 'S' && s.manual)) white else col(0xFF56607A), a), Fonts.din); x += d.R * 0.07f }
            if (s.selector == 'D') text(s.gear, x, d.cy + d.R * 0.58f, d.R * 0.06f, withA(white, a), Fonts.din)
        } }
    }
    // écran gauche : puissance (PS) en arc, températures
    screen(0.16f, 0.1f, 0.86f, 0.82f, ScreenKind.TFT, white, 0.05f, bezel = false) { _ ->
        if (rt.b > 0f) {
            val a = rt.b * (if (s.speed > 300f) 0.55f else 1f)
            val pw = (s.throttle * s.rpm / 6700f * 1500f).coerceIn(0f, 1500f)
            for (k in 0..30) {
                val y = 0.82f - k * 0.022f
                val on = pw / 1500f * 30f > k
                rr(rect(0.8f, y, 0.06f, 0.014f), 0.003f, withA(if (on) blue else col(0xFF1E2636), a))
            }
            text("1500", 0.74f, 0.17f, 0.035f, withA(white, a), Fonts.din, android.graphics.Paint.Align.RIGHT)
            text("PS", 0.74f, 0.21f, 0.025f, withA(col(0xFF9AA4B8), a), Fonts.din, android.graphics.Paint.Align.RIGHT)
            if (s.speed < 250f) {
                icon(Icons.K.COOLANT, 0.3f, 0.45f, 0.04f, withA(white, a), false); text("${s.coolant.toInt()}°C", 0.36f, 0.45f, 0.035f, withA(white, a), Fonts.din, android.graphics.Paint.Align.LEFT)
                icon(Icons.K.OIL, 0.3f, 0.55f, 0.04f, withA(white, a), false); text("${(rt.vals["oilT"] ?: 20f).toInt()}°C", 0.36f, 0.55f, 0.035f, withA(white, a), Fonts.din, android.graphics.Paint.Align.LEFT)
                text(String.format("%.1f km", s.trip % 1000.0), 0.24f, 0.86f, 0.035f, withA(white, a), Fonts.din, android.graphics.Paint.Align.LEFT)
                text("Trip", 0.24f, 0.9f, 0.025f, withA(col(0xFF9AA4B8), a), Fonts.din, android.graphics.Paint.Align.LEFT)
            }
        }
    }
    // écran droit : mode, menus (masqués au-delà de 200 km/h)
    screen(1.98f, 0.1f, 0.86f, 0.82f, ScreenKind.TFT, white, 0.05f, bezel = false) { _ ->
        if (rt.b > 0f) {
            val a = rt.b
            val m = s.modeName.ifEmpty { "EB" }
            val key = s.modeSummary.contains("SPEED KEY")
            val top = m == "TOP SPEED"
            // programme courant ; TOP SPEED en bleu avec sa limite (dossier de presse : 420 km/h, sinon 380)
            text(m, 2.2f, 0.2f, if (rt.modeAge < 2f) 0.055f else 0.04f, withA(if (top) blue else white, a), Fonts.dinCondBold, android.graphics.Paint.Align.LEFT)
            text(if (top) "v max 420 km/h" else "v max 380 km/h", 2.2f, 0.26f, 0.026f, withA(col(0xFF8A96AA), a), Fonts.din, android.graphics.Paint.Align.LEFT)
            if (key) {
                // témoin de la seconde clé (pictogramme et libellé : hyp.)
                rr(rect(2.58f, 0.155f, 0.14f, 0.05f), 0.012f, withA(col(0xFF0E2A5C), a))
                text("SPEED KEY", 2.65f, 0.19f, 0.026f, withA(blue, a), Fonts.dinCondBold)
            }
            // « plus la Chiron roule vite, plus la présentation se simplifie » (dossier de presse)
            if (s.speed < 200f && !top) {
                text("Réglages", 2.2f, 0.4f, 0.04f, withA(white, a), Fonts.din, android.graphics.Paint.Align.LEFT)
                for ((i, t) in listOf("Véhicule", "Appareils", "Audio").withIndex()) {
                    rr(rect(2.2f, 0.47f + i * 0.08f, 0.03f, 0.03f), 0.004f, withA(col(0xFF5A6478), a))
                    text(t, 2.26f, 0.485f + i * 0.08f, 0.032f, withA(col(0xFFC8D0DE), a), Fonts.din, android.graphics.Paint.Align.LEFT)
                }
            }
            text("${s.outsideTemp}.0°C", 2.78f, 0.88f, 0.035f, withA(white, a), Fonts.din, android.graphics.Paint.Align.RIGHT)
        }
    }
    lampRow(0.12f, 1.2f, 0.6f, 0.04f, Triple(Icons.K.HIGHBEAM, BLUEW, L_NONE), Triple(Icons.K.ESP, AMBER, L_ESP))
    startup = Startup(lampTest = 2f, lightFade = 1.0f, gaugeTau = 0.6f)
}

/**
 * Audi RS 3 8V (2017-2020), Audi virtual cockpit 12,3" — connaissance générale, pas de photo : vue « RS » avec
 * grand compte-tours central, vitesse numérique, rapport, couple / puissance en % et pression des pneus.
 * Documenté (Audi MediaCenter) : en mode manuel, segments verts, orange puis rouges qui s'allument avec le
 * régime, toute l'échelle clignote en rouge juste avant le limiteur. Changement de mode Audi drive select :
 * bandeau en bas d'écran. Appui sur le combiné : vue classique (deux cadrans) / vue RS, comme la touche VIEW.
 */
fun audiRs3(spec: VehicleSpec): Design = Design(2.9f).apply {
    val white = col(0xFFF0F0F0); val redc = col(0xFFE8231A)
    housing = Housing(
        outer = { a -> Sh.hood(0.02f, a - 0.02f, 0.995f, 0.12f, a - 0.12f, 0.01f, 0.05f) },
        opening = { a -> Sh.rr(0.09f, 0.07f, a - 0.18f, 0.88f, 0.05f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF151517), texScale = 0.4f, plate = col(0xFF030304), visor = 0.12f)
    val shiftFrom = spec.engine.redlineRpm / 1000f - 1.6f
    fun tach(d: Dial) = d.apply {
        face = 0; print = white; lit = white; redCol = redc; inset = true; bezel = Bez.NONE; tube = 0f; lens = 0f; light = Light.EMISSIVE
        max = 8f; a0 = 140f; sweep = 260f; red = spec.engine.redlineRpm / 1000f
        ticks += Tick(1f, 0.86f, 1f, 0.02f); ticks += Tick(0.5f, 0.92f, 1f, 0.012f); ticks += Tick(0.1f, 0.96f, 1f, 0.005f)
        needle(redc, len = 1.0f, tail = -0.62f, w0 = 0.025f, w1 = 0.012f, tailW = 0.04f, height = 0.01f); hub(0f, HubKind.NONE)
    }
    dial(Q.RPM, 1.45f, 0.5f, 0.4f) {
        tach(this); numerals(1f, 0.74f, 0.13f, Fonts.din)
        dyn = { d -> if (rt.b > 0f && rt.page == 0) {
            val v = s.rpm / 1000f
            val flash = v > d.red - 0.15f
            p.style = android.graphics.Paint.Style.STROKE; p.shader = null; p.strokeWidth = u(d.R * 0.07f)
            val rr0 = u(d.R * 1.08f)
            val box = RectF(u(d.cx) - rr0, u(d.cy) - rr0, u(d.cx) + rr0, u(d.cy) + rr0)
            if (s.manual) {
                var k = shiftFrom
                while (k < d.red) {
                    val t = (k - shiftFrom) / 1.6f
                    val cc = if (t < 0.4f) col(0xFF28D24A) else if (t < 0.75f) col(0xFFFF9A1A) else redc
                    val on = v >= k
                    p.color = withA(if (flash) (if (blink(6f)) redc else col(0xFF2A0A08)) else cc, rt.b * (if (on || flash) 1f else 0.12f))
                    c.drawArc(box, d.ang(k), (d.ang(k + 0.16f) - d.ang(k)) * 0.8f, false, p)
                    k += 0.2f
                }
            }
            // anneau de progression du régime
            p.strokeWidth = u(d.R * 0.025f); p.color = withA(col(0xFF9AA2AE), 0.5f * rt.b)
            val rr1 = u(d.R * 0.82f)
            c.drawArc(RectF(u(d.cx) - rr1, u(d.cy) - rr1, u(d.cx) + rr1, u(d.cy) + rr1), d.a0, d.ang(v.coerceIn(0f, d.max)) - d.a0, false, p)
            p.style = android.graphics.Paint.Style.FILL
        } }
        top = { d -> if (rt.b > 0f) {
            val a = rt.b
            text("${s.speed.toInt()}", d.cx, d.cy - d.R * 0.05f, d.R * 0.32f, withA(white, a), Fonts.dinLight)
            text("km/h", d.cx, d.cy + d.R * 0.22f, d.R * 0.07f, withA(col(0xFFA0A4AA), a), Fonts.din)
            val g = if (s.selector == 'D') (if (s.gear.firstOrNull()?.isLetter() == true) s.gear else if (s.manual) "M${s.gear}" else "D${s.gear}") else "${s.selector}"
            text(g, d.cx, d.cy + d.R * 0.45f, d.R * 0.13f, withA(white, a), Fonts.din)
        } }
    }
    screen(0.12f, 0.1f, 2.66f, 0.82f, ScreenKind.TFT, white, 0.02f, bezel = false, behind = true) { _ ->
        if (rt.b > 0f) {
            val a = rt.b
            // couple / puissance (%)
            val tq = (s.throttle * 100f).coerceIn(0f, 100f); val pw = (s.throttle * s.rpm / 7000f * 100f).coerceIn(0f, 100f)
            for ((i, pr) in listOf("Couple" to tq, "Puissance" to pw).withIndex()) {
                val y = 0.38f + i * 0.2f
                text(pr.first, 0.3f, y, 0.032f, withA(col(0xFFA0A4AA), a), Fonts.din, android.graphics.Paint.Align.LEFT)
                text("${pr.second.toInt()} %", 0.82f, y, 0.045f, withA(white, a), Fonts.din, android.graphics.Paint.Align.RIGHT)
                rr(rect(0.3f, y + 0.035f, 0.52f, 0.012f), 0.004f, withA(col(0xFF2A2D33), a))
                rr(rect(0.3f, y + 0.035f, 0.52f * pr.second / 100f, 0.012f), 0.004f, withA(redc, a))
            }
            // pression des pneus
            rr(rect(2.27f, 0.36f, 0.16f, 0.3f), 0.05f, withA(col(0xFF22252B), a))
            for ((i, t) in listOf("2.4", "2.4", "2.6", "2.6").withIndex()) {
                val x = if (i % 2 == 0) 2.17f else 2.53f; val y = if (i < 2) 0.42f else 0.62f
                text(t, x, y, 0.04f, withA(white, a), Fonts.din); text("bar", x, y + 0.04f, 0.022f, withA(col(0xFF8A8E96), a), Fonts.din)
            }
            text(km(s.odometer) + " km", 0.3f, 0.86f, 0.03f, withA(col(0xFFC8CCD2), a), Fonts.din, android.graphics.Paint.Align.LEFT)
            text("${s.clock}   ${s.outsideTemp}.0°C", 2.66f, 0.86f, 0.03f, withA(col(0xFFC8CCD2), a), Fonts.din, android.graphics.Paint.Align.RIGHT)
            if (rt.modeAge < 2.2f) {
                val k = (if (rt.modeAge < 0.2f) rt.modeAge / 0.2f else if (rt.modeAge > 1.9f) (2.2f - rt.modeAge) / 0.3f else 1f) * a
                rr(rect(1.1f, 0.8f, 0.7f, 0.09f), 0.02f, withA(col(0xFF22252B), k))
                text("Audi drive select : ${s.modeName.lowercase()}", 1.45f, 0.845f, 0.032f, withA(white, k), Fonts.din)
            }
        }
    }
    lampRow(0.12f, 1.1f, 0.7f, 0.035f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    lampRow(0.9f, 1.25f, 0.1f, 0.035f, Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.ESP, AMBER, L_ESP))
    startup = Startup(lampTest = 2.5f, lightFade = 1.2f, gaugeTau = 0.4f)
}
