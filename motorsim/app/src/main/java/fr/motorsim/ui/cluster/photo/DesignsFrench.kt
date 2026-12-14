package fr.motorsim.ui.cluster.photo

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.Fonts
import fr.motorsim.ui.cluster.Icons
import fr.motorsim.ui.cluster.Kit
import fr.motorsim.ui.material.Materials

/**
 * Renault Clio III — RS (photo V6 img018) : compte-tours à fond jaune, compteur noir, cerclages chromés,
 * afficheur rouge au centre ; dCi 85 (photo V6 img030) : deux cadrans noirs à larges cerclages argent satiné,
 * bloc central argenté avec écran, jauges d'essence et de température imprimées dans les cadrans.
 */
fun clio3(spec: VehicleSpec, rs: Boolean): Design = Design(2.6f).apply {
    val white = col(0xFFF0F0F0); val nd = col(0xFFFF3A12); val redLcd = col(0xFFFF3020)
    housing = Housing(
        outer = { a -> Sh.union(Sh.rr(0.03f, 0.12f, a - 0.06f, 0.87f, 0.4f), Sh.rr(0.3f, 0.01f, a - 0.6f, 0.5f, 0.25f)) },
        opening = { a -> Sh.rr(0.13f, 0.1f, a - 0.26f, 0.84f, 0.38f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF2A2B2E), texScale = 0.4f, plate = col(0xFF0B0B0C), visor = 0.2f)
    fun style(d: Dial) = d.apply {
        face = col(0xFF0C0C0E); print = white; lit = white; redCol = col(0xFFE8281A)
        bezel = if (rs) Bez.CHROME else Bez.SATIN; bezelW = if (rs) 0.05f else 0.1f; tube = 0.04f
        needle(nd, len = 0.86f, tail = 0.18f, w0 = 0.05f, w1 = 0.014f, tailW = 0.06f); hub(0.12f)
    }
    val tmax = spec.ui.clusterParams.f("tachMax", 6f)
    val ta = dial(Q.RPM, 0.66f, 0.52f, 0.38f) {
        style(this); max = tmax; a0 = 135f; sweep = 270f; red = spec.engine.redlineRpm / 1000f
        if (rs) { face = col(0xFFE9C41E); faceEdge = col(0xFFB89400); print = col(0xFF121212); lit = col(0xFF121212); faceLit = col(0xFFFFD84A) }
        redBand = floatArrayOf(0.86f, 0.96f)
        scale(1f, 4, lMaj = 0.13f, lMin = 0.07f, wMaj = 0.035f, wMin = 0.015f)
        numerals(1f, 0.68f, 0.2f, Fonts.dinCond)
        text("x1000 tr/min", 0f, -0.3f, 0.065f, Fonts.dinCond)
    }
    if (!rs) insetGauge(ta, Q.COOLANT, 0f, 0.56f, 0.3f, 215f, 110f, 50f, 130f, listOf(50f to "", 90f to "", 130f to ""), nd, Icons.K.COOLANT, red = 115f)
    val sp = dial(Q.SPEED, 1.94f, 0.52f, 0.38f) {
        style(this); max = spec.ui.clusterParams.f("speedMax", 240f); a0 = 135f; sweep = 270f
        scale(20f, 2, lMaj = 0.12f, lMin = 0.06f, wMaj = 0.03f, wMin = 0.014f)
        numerals(20f, 0.7f, 0.12f, Fonts.dinCond, skip = setOf(0), from = 10f)
        numerals(40f, 0.71f, 0.14f, Fonts.dinCond, from = 10f)
        text("km/h", 0f, -0.3f, 0.07f, Fonts.dinCond)
    }
    sp.nums.clear(); sp.numerals(20f, 0.7f, 0.12f, Fonts.dinCond, from = 10f)
    if (!rs) insetGauge(sp, Q.FUEL, 0f, 0.56f, 0.3f, 215f, 110f, 0f, 1f, listOf(0f to "", 0.5f to "", 1f to ""), nd, Icons.K.FUEL)
    if (rs) {
        screen(1.12f, 0.2f, 0.36f, 0.11f, ScreenKind.LCD_NEG, redLcd, 0.01f) { _ ->
            if (rt.b > 0f) {
                text("${s.outsideTemp}°C  ${s.clock}", 1.3f, 0.235f, 0.036f, withA(redLcd, rt.b), Fonts.lcd, glow = glowOf(redLcd, 0.6f))
                text(String.format("%.1f km", s.trip % 1000.0), 1.3f, 0.285f, 0.036f, withA(redLcd, rt.b), Fonts.lcd, glow = glowOf(redLcd, 0.6f))
            }
        }
        screen(1.2f, 0.4f, 0.2f, 0.22f, ScreenKind.LCD_NEG, redLcd, 0.01f) { _ ->
            if (rt.b > 0f) {
                text(s.gear, 1.3f, 0.5f, 0.12f, withA(redLcd, rt.b), Fonts.dinCondBold, glow = glowOf(redLcd))
                if (s.upHint) text("▲", 1.3f, 0.43f, 0.04f, withA(redLcd, rt.b), Fonts.din)
            }
        }
    } else {
        plateExtra = {
            // bloc central argenté
            val r = rect(1.1f, 0.32f, 0.4f, 0.36f)
            p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(amb(col(0xFFD8DADD)), amb(col(0xFF8E9195)), amb(col(0xFFB8BBBF))), null, Shader.TileMode.CLAMP)
            c.drawRoundRect(r, u(0.04f), u(0.04f), p); p.shader = null
        }
        screen(1.15f, 0.36f, 0.3f, 0.26f, ScreenKind.LCD_NEG, white, 0.02f) { _ ->
            if (rt.b > 0f) {
                val cc = withA(col(0xFFE8ECF0), rt.b)
                text(km(s.odometer) + " km", 1.3f, 0.44f, 0.035f, cc, Fonts.lcd)
                text(s.clock, 1.3f, 0.5f, 0.035f, cc, Fonts.lcd)
                if (s.upHint) text("▲ ${(s.gear.toIntOrNull() ?: 0) + 1}", 1.3f, 0.57f, 0.04f, cc, Fonts.din)
            }
        }
    }
    lampRow(0.86f, 1.06f, 0.08f, 0.04f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(if (rs) Icons.K.ENGINE else Icons.K.GLOW, AMBER, if (rs) L_ENGINE else L_GLOW), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.3f, gaugeTau = 0.8f)
}

/**
 * Renault Mégane III RS (photo V6 img025) : trois nacelles à cerclages chromés — compte-tours jaune à gauche,
 * compteur noir central, écran (totaliseur, essence, température) dans la nacelle droite ; aiguilles rouges.
 */
fun megane3Rs(spec: VehicleSpec): Design = Design(2.8f).apply {
    val nd = col(0xFFFF2A12); val white = col(0xFFF0F0F0)
    housing = Housing(
        outer = { a -> Sh.hood(0.03f, a - 0.03f, 0.995f, 0.16f, a - 0.16f, 0.02f, 0.1f) },
        opening = { _ -> Sh.pods(0.035f, 0.65f, 0.56f, 0.33f, 1.4f, 0.5f, 0.4f, 2.15f, 0.56f, 0.33f, bridge = RectF(0.65f, 0.5f, 2.15f, 0.88f), bridgeR = 0.1f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF202124), texScale = 0.4f, plate = col(0xFF0A0A0B), visor = 0.2f)
    fun style(d: Dial) = d.apply {
        face = col(0xFF0C0C0E); print = white; lit = white; redCol = col(0xFFE8281A)
        bezel = Bez.CHROME; bezelW = 0.06f; tube = 0.06f
        needle(nd, len = 0.86f, tail = 0.18f, w0 = 0.05f, w1 = 0.014f, tailW = 0.06f); hub(0.12f)
    }
    dial(Q.RPM, 0.65f, 0.56f, 0.33f) {
        style(this); face = col(0xFFEAC51C); faceEdge = col(0xFFB89400); print = col(0xFF121212); lit = col(0xFF121212); faceLit = col(0xFFFFD84A)
        max = 8f; a0 = 135f; sweep = 270f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.86f, 0.97f)
        scale(1f, 4, lMaj = 0.14f, lMin = 0.07f, wMaj = 0.04f, wMin = 0.016f)
        numerals(1f, 0.66f, 0.2f, Fonts.dinCondBold)
        text("x1000 tr/min", 0f, 0.36f, 0.08f, Fonts.dinCond)
    }
    dial(Q.SPEED, 1.4f, 0.5f, 0.4f) {
        style(this); max = 280f; a0 = 135f; sweep = 270f
        scale(20f, 2, lMaj = 0.12f, lMin = 0.06f, wMaj = 0.03f, wMin = 0.014f)
        numerals(40f, 0.7f, 0.13f, Fonts.dinCond, from = 10f)
        numerals(40f, 0.72f, 0.1f, Fonts.dinCond, from = 30f)
        text("km/h", 0f, 0.36f, 0.07f, Fonts.dinCond)
    }
    dial(Q.NONE, 2.15f, 0.56f, 0.33f) { style(this); lens = 1f; needle = NeedleStyle(len = 0f, w0 = 0f, w1 = 0f, tailW = 0f, tail = 0f); hub = HubStyle(0f, HubKind.NONE) }
    screen(2.15f - 0.2f, 0.45f, 0.4f, 0.2f, ScreenKind.TFT, white, 0.02f) { _ ->
        if (rt.b > 0f) {
            val a = rt.b
            rr(rect(1.97f, 0.465f, 0.36f, 0.17f), 0.01f, withA(col(0xFF2A4A8A), a * 0.55f))
            text(km(s.odometer, 5) + " km", 2.15f, 0.52f, 0.045f, withA(white, a), Fonts.din)
            text(String.format("%.1f km", s.trip % 1000.0), 2.15f, 0.585f, 0.04f, withA(white, a), Fonts.din)
            // mode du bouton ESP (RS Dynamic Management)
            if (s.modeSummary.isNotEmpty() && (rt.modeAge < 3f || s.modeSummary != "ESP ON")) text(s.modeSummary, 2.15f, 0.625f, 0.03f, withA(if (s.modeSummary == "ESP ON") white else col(0xFFFFB020), a), Fonts.din)
        }
    }
    dynExtra = {
        if (s.ignition) for (k in 0 until 8) {
            val on = s.fuel * 8f > k
            rr(rect(2.0f + k * 0.022f, 0.71f, 0.016f, 0.03f), 0.003f, if (on) ink(white, white) else withA(white, 0.08f))
            rr(rect(2.17f + k * 0.022f, 0.71f, 0.016f, 0.03f), 0.003f, if ((s.coolant - 50f) / 75f * 8f > k) ink(white, white) else withA(white, 0.08f))
        }
    }
    lampRow(0.92f, 1.13f, 0.09f, 0.035f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL),
        Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.ESP, AMBER, L_ESP), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.3f, gaugeTau = 0.8f)
}

/**
 * Citroën 2 CV 6 (photo V6 img033) : compteur unique dans un cadre chromé rectangulaire à angles arrondis,
 * aiguille en arc, totaliseur à tambours, grille de vitesses imprimée, jauge d'essence en bas ; planche en tôle
 * peinte avec témoins ronds. Compteur entraîné par câble : il fonctionne contact coupé. Éclairage par ampoule.
 */
fun citroen2cv(spec: VehicleSpec): Design = Design(1.9f).apply {
    val faceC = col(0xFFA9AFA2); val blk = col(0xFF111111)
    val wx = 0.62f; val wy = 0.11f; val ww = 0.66f; val wh = 0.8f
    housing = Housing(
        outer = { a -> Sh.rr(0f, 0f, a, 1f, 0.03f) },
        opening = { a -> Sh.rr(0.03f, 0.03f, a - 0.06f, 0.94f, 0.02f) },
        kind = Materials.Kind.PIANO_BLACK, tint = col(0xFF141415), texScale = 0.5f, plate = col(0xFF121213), visor = 0.1f, lipW = 0.006f)
    plateExtra = {
        // planche en tôle peinte : léger orange-peel, reflet vertical
        p.shader = LinearGradient(0f, 0f, u(1.9f), 0f, intArrayOf(amb(col(0xFF101011)), amb(col(0xFF1E1E20)), amb(col(0xFF0E0E0F))), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, u(1.9f), u(1f), p); p.shader = null
        // cadre chromé du compteur
        val fr = rect(wx - 0.035f, wy - 0.035f, ww + 0.07f, wh + 0.07f)
        p.shader = LinearGradient(fr.left, fr.top, fr.right, fr.bottom, intArrayOf(amb(col(0xFFF0F0F2)), amb(col(0xFF6A6C70)), amb(col(0xFFD8D9DC)), amb(col(0xFF3A3B3F))),
            floatArrayOf(0f, 0.4f, 0.7f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(fr, u(0.12f), u(0.12f), p)
        val fc = rect(wx, wy, ww, wh)
        p.shader = LinearGradient(0f, fc.top, 0f, fc.bottom, amb(Ctx.lighten(faceC, 0.05f)), amb(Ctx.shade(faceC, 0.78f)), Shader.TileMode.CLAMP)
        c.drawRoundRect(fc, u(0.09f), u(0.09f), p); p.shader = null
        // grille de vitesses imprimée (« parapluie ») et repères
        val gx = wx + ww / 2; val gy = wy + wh * 0.73f
        p.style = Paint.Style.STROKE; p.strokeWidth = u(0.006f); p.color = ink(blk, null, Light.FLOOD)
        c.drawLine(u(gx - 0.07f), u(gy), u(gx + 0.07f), u(gy), p)
        for (dx in floatArrayOf(-0.07f, 0f, 0.07f)) c.drawLine(u(gx + dx), u(gy - 0.05f), u(gx + dx), u(gy + 0.05f), p)
        p.style = Paint.Style.FILL
        text("AR", gx - 0.07f, gy - 0.075f, 0.028f, ink(blk, null, Light.FLOOD), Fonts.archivo); text("2", gx, gy - 0.075f, 0.028f, ink(blk, null, Light.FLOOD), Fonts.archivo)
        text("4", gx + 0.07f, gy - 0.075f, 0.028f, ink(blk, null, Light.FLOOD), Fonts.archivo); text("1", gx - 0.035f, gy + 0.075f, 0.028f, ink(blk, null, Light.FLOOD), Fonts.archivo)
        text("3", gx + 0.035f, gy + 0.075f, 0.028f, ink(blk, null, Light.FLOOD), Fonts.archivo)
        // jauge d'essence en bas
        val by = wy + wh - 0.08f
        for ((i, t) in listOf("0", "½", "1").withIndex()) {
            val x = wx + 0.16f + i * 0.17f
            c.drawRect(u(x - 0.003f), u(by - 0.02f), u(x + 0.003f), u(by + 0.005f), p.apply { color = ink(blk, null, Light.FLOOD) })
            text(t, x, by + 0.035f, 0.03f, ink(blk, null, Light.FLOOD), Fonts.archivo)
        }
        text("km/h", wx + ww / 2, wy + 0.23f, 0.028f, ink(blk, null, Light.FLOOD), Fonts.archivo)
        // interrupteurs et voyants de planche
        for ((x, y) in listOf(0.25f to 0.55f, 1.62f to 0.55f)) {
            p.shader = LinearGradient(0f, u(y - 0.06f), 0f, u(y + 0.06f), amb(col(0xFF3A3B3E)), amb(col(0xFF0A0A0B)), Shader.TileMode.CLAMP)
            c.drawRoundRect(rect(x - 0.05f, y - 0.07f, 0.1f, 0.14f), u(0.015f), u(0.015f), p); p.shader = null
            p.color = amb(col(0xFF050505)); c.drawRect(rect(x - 0.025f, y - 0.04f, 0.05f, 0.08f), p)
        }
    }
    dial(Q.SPEED, wx + ww / 2, wy + 0.52f, 0.42f) {
        face = 0; print = blk; light = Light.FLOOD; inset = true; bezel = Bez.NONE; tube = 0f; lens = 0f; mechanical = true
        max = 130f; a0 = 222f; sweep = 96f
        ticks += Tick(10f, 0.86f, 0.98f, 0.014f); ticks += Tick(5f, 0.92f, 0.98f, 0.008f)
        numerals(10f, 0.77f, 0.085f, Fonts.archivo, from = 10f)
        needle(col(0xFFF4F2EC), len = 0.97f, tail = 0f, w0 = 0.02f, w1 = 0.01f, tailW = 0.02f, lit = false, height = 0.02f); hub(0.05f)
    }
    drums += Drum(wx + ww / 2 - 0.1f, wy + 0.29f, 0.2f, 0.055f, 5, false)
    dial(Q.FUEL, wx + 0.33f, wy + wh - 0.1f, 1f) {
        face = 0; print = blk; light = Light.FLOOD; inset = true; bezel = Bez.NONE; tube = 0f; lens = 0f
        min = 0f; max = 1f; a0 = 0f; sweep = 0f
        needle = NeedleStyle(len = 0f, w0 = 0f, w1 = 0f, tailW = 0f, tail = 0f); hub = HubStyle(0f, HubKind.NONE)
        dyn = { d -> if (s.ignition) {
            val x = wx + 0.16f + 0.34f * s.fuel
            p.color = ink(col(0xFFE8301E), null, Light.FLOOD); p.style = Paint.Style.FILL
            c.drawRect(rect(x - 0.004f, wy + wh - 0.115f, 0.008f, 0.04f), p)
        } }
    }
    lamp(Icons.K.TURN_L, 0.45f, 0.2f, 0.05f, GREENW, on = L_NONE)
    lamp(Icons.K.BATTERY, 1.45f, 0.2f, 0.05f, REDW, on = L_BATT)
    lamp(Icons.K.OIL, 1.45f, 0.34f, 0.05f, REDW, on = L_OIL)
    alwaysLit = false; glass = 0.8f
    startup = Startup(lampTest = 0f, lightFade = 0.1f, stepper = false, crankDim = 0.4f, gaugeTau = 2.5f)
}
