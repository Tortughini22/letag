package fr.motorsim.ui.cluster.photo

import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.Fonts
import fr.motorsim.ui.cluster.Icons
import fr.motorsim.ui.cluster.Kit
import fr.motorsim.ui.material.Materials

/**
 * Ferrari F40 (1987-1992), d'après la photo V6 (img027) : planche gainée de feutre gris, nacelle noire,
 * deux grands cadrans gris clair à chiffres noirs (vitesse 0-360 km/h avec totaliseur et journalier à
 * tambours ; compte-tours gradué ×100 avec zone rouge), température d'eau à gauche, pression de suralimentation
 * à droite (0-1,5 bar), témoins entre les cadrans, deux molettes en dessous.
 * Éclairage par ampoules (seulement feux allumés), aiguilles non éclairées : pas de séquence de démarrage.
 * Le cheval cabré imprimé sur le cadran n'est pas reproduit (marque déposée).
 */
fun ferrariF40(spec: VehicleSpec): Design = Design(2.9f).apply {
    val grey = col(0xFFB9BAB5); val inkc = col(0xFF121212); val nd = col(0xFFF6F5F0)
    val sx = 1.05f; val tx = 1.85f; val cy = 0.43f; val R = 0.355f
    housing = Housing(
        outer = { a -> Sh.rr(0f, 0f, a, 1f, 0.06f) },
        opening = { _ -> Sh.pods(0.05f, sx, cy, R, tx, cy, R, 0.42f, 0.63f, 0.2f, 2.48f, 0.63f, 0.2f, bridge = RectF(0.42f, 0.5f, 2.48f, 0.88f), bridgeR = 0.1f) },
        kind = Materials.Kind.ALCANTARA, tint = col(0xFF4A4B4F), texScale = 0.9f, plate = col(0xFF0C0C0D), visor = 0.12f, lipW = 0.035f)
    fun style(d: Dial) = d.apply {
        face = grey; faceEdge = col(0xFF8C8D88); print = inkc; light = Light.FLOOD; redCol = col(0xFFD22A1C)
        bezel = Bez.CHROME; bezelW = 0.04f; tube = 0.07f; tubeCol = col(0xFF1A1A1B)
        needle(nd, len = 0.88f, tail = 0.17f, w0 = 0.042f, w1 = 0.012f, tailW = 0.05f, lit = false, height = 0.04f)
        hub(0.085f)
        faceTex = Materials.Kind.PLASTIC_GRAIN; faceTexAlpha = 0.12f
    }
    dial(Q.SPEED, sx, cy, R) {
        style(this); min = 0f; max = 360f; a0 = 162f; sweep = 222f
        scale(20f, 2, lMaj = 0.12f, lMin = 0.06f, wMaj = 0.024f, wMin = 0.012f)
        numerals(40f, 0.72f, 0.15f, Fonts.dinCond)
        text("km/h", -0.02f, 0.47f, 0.065f, Fonts.dinCond)
    }
    drums += Drum(sx - 0.075f, cy - 0.105f, 0.15f, 0.038f, 6, false)
    drums += Drum(sx - 0.045f, cy + 0.085f, 0.09f, 0.032f, 4, true, trip = true)
    dial(Q.RPM, tx, cy, R) {
        style(this); min = 0f; max = 10f; a0 = 162f; sweep = 222f; red = 7.75f; redBand = floatArrayOf(0.87f, 0.96f)
        scale(1f, 4, lMaj = 0.13f, lMin = 0.065f, wMaj = 0.026f, wMin = 0.012f)
        numerals(1f, 0.71f, 0.15f, Fonts.dinCond, from = 1f, fmt = { v -> "${(v * 10).toInt()}" })
        numerals(1f, 0.71f, 0.15f, Fonts.dinCond, to = 0f)
        text("x 100", 0f, 0.3f, 0.06f, Fonts.dinCond)
        text("giri/min", 0f, 0.4f, 0.055f, Fonts.dinCond)
    }
    // ---- jauges latérales ----
    dial(Q.COOLANT, 0.42f, 0.63f, 0.2f) {
        style(this); min = 50f; max = 120f; a0 = 190f; sweep = 150f
        hub(0.12f); needle(nd, len = 0.82f, tail = 0.15f, w0 = 0.06f, w1 = 0.02f, tailW = 0.07f, lit = false, height = 0.05f)
        ticks += Tick(10f, 0.82f, 0.96f, 0.035f)
        numerals(40f, 0.62f, 0.22f, Fonts.dinCond, from = 50f, to = 50f)
        numerals(1f, 0.62f, 0.22f, Fonts.dinCond, from = 90f, to = 90f)
        numerals(1f, 0.62f, 0.22f, Fonts.dinCond, from = 120f, to = 120f)
        restAt = 50f
        extra = { d -> icon(Icons.K.COOLANT, d.cx, d.cy + d.R * 0.45f, d.R * 0.3f, ink(d.print, null, Light.FLOOD)) }
    }
    dial(Q.BOOST, 2.48f, 0.63f, 0.2f) {
        style(this); min = 0f; max = 1.5f; a0 = 190f; sweep = 150f
        value = { s, _ -> s.boost * 1.1f }
        hub(0.12f); needle(nd, len = 0.82f, tail = 0.15f, w0 = 0.06f, w1 = 0.02f, tailW = 0.07f, lit = false, height = 0.05f)
        ticks += Tick(0.1f, 0.84f, 0.96f, 0.025f); ticks += Tick(0.5f, 0.78f, 0.96f, 0.04f)
        numerals(0.8f, 0.6f, 0.2f, Fonts.dinCond, to = 0.8f, fmt = { v -> if (v == 0f) "0" else "0.8" })
        numerals(1f, 0.6f, 0.2f, Fonts.dinCond, from = 1.5f, to = 1.5f, fmt = { "1.5" })
        text("bar", 0f, 0.42f, 0.16f, Fonts.dinCond)
    }
    // ---- témoins : au centre et imprimés dans le bas des cadrans ----
    lamp(Icons.K.OIL, 1.45f, 0.2f, 0.055f, REDW, on = L_OIL)
    lamp(Icons.K.COOLANT, 1.45f, 0.6f, 0.05f, REDW, on = { s, _ -> s.coolant > 112f })
    lamp(Icons.K.TURN_L, sx - 0.12f, cy + 0.24f, 0.04f, GREENW, on = L_NONE)
    lamp(Icons.K.HIGHBEAM, sx, cy + 0.27f, 0.04f, BLUEW, on = L_NONE)
    lamp(Icons.K.TURN_R, sx + 0.12f, cy + 0.24f, 0.04f, GREENW, on = L_NONE)
    lamp(Icons.K.BATTERY, tx - 0.1f, cy + 0.25f, 0.04f, REDW, on = L_BATT)
    lamp(Icons.K.BRAKE, tx + 0.1f, cy + 0.25f, 0.04f, REDW, on = L_BRAKE)
    plateExtra = {
        // deux molettes de réglage sous les cadrans
        for (x in floatArrayOf(1.33f, 1.57f)) {
            val r = u(0.032f)
            p.shader = null; p.color = 0; p.setShadowLayer(r * 0.6f, 0f, r * 0.4f, Kit.withAlpha(0xFF000000.toInt(), 0.8f)); c.drawCircle(u(x), u(0.79f), r, p); p.clearShadowLayer()
            p.shader = RadialGradient(u(x) - r * 0.3f, u(0.79f) - r * 0.4f, r * 1.4f, amb(col(0xFF4E4F54)), amb(col(0xFF0E0E10)), Shader.TileMode.CLAMP)
            c.drawCircle(u(x), u(0.79f), r, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.12f; p.color = amb(col(0xFF2C2D31)); c.drawCircle(u(x), u(0.79f), r * 0.7f, p); p.style = Paint.Style.FILL
        }
    }
    alwaysLit = false
    startup = Startup(lampTest = 2f, lightFade = 0.12f, sweep = 0f, stepper = false, crankDim = 0.35f, gaugeTau = 1.6f)
}

/**
 * Ferrari Testarossa (1984-1991), d'après la photo V6 (img022) : cadrans noirs à chiffres orange imprimés
 * (éclairage par ampoules, seulement feux allumés), compteur à gauche avec totaliseur et journalier à tambours,
 * compte-tours à droite gradué ×100 avec mention « electronic », températures d'huile et d'eau au centre,
 * visière en cuir surpiqué. Version km/h (la photo montre une version en miles). Le cheval cabré n'est pas reproduit.
 */
fun ferrariTestarossa(spec: VehicleSpec): Design = Design(2.9f).apply {
    val orange = col(0xFFFF8A1E); val nd = col(0xFFFF6A1A)
    housing = Housing(
        outer = { a -> Sh.hood(0.03f, a - 0.03f, 0.995f, 0.12f, a - 0.12f, 0.02f, 0.05f) },
        opening = { a -> Sh.union(Sh.rr(0.12f, 0.08f, 0.98f, 0.86f, 0.1f), Sh.rr(1.14f, 0.12f, 0.62f, 0.8f, 0.06f), Sh.rr(1.8f, 0.08f, 0.98f, 0.86f, 0.1f)) },
        kind = Materials.Kind.LEATHER, tint = col(0xFF19140F), texScale = 0.6f, plate = col(0xFF0E0E0F), stitch = col(0xFF3A3028), visor = 0.2f, lipW = 0.02f)
    fun style(d: Dial) = d.apply {
        face = col(0xFF0E0E10); print = orange; light = Light.FLOOD; redCol = col(0xFFE0301E)
        bezel = Bez.BLACK; bezelW = 0.03f; tube = 0.03f
        needle(nd, len = 0.86f, tail = 0.2f, w0 = 0.06f, w1 = 0.016f, tailW = 0.07f, lit = false); hub(0.1f)
    }
    dial(Q.SPEED, 0.61f, 0.51f, 0.4f) {
        style(this); max = 320f; a0 = 130f; sweep = 280f
        scale(20f, 2, lMaj = 0.12f, lMin = 0.06f, wMaj = 0.03f, wMin = 0.014f)
        numerals(20f, 0.74f, 0.095f, Fonts.euro, scaleX = 0.72f, from = 20f)
        text("km/h", 0f, 0.62f, 0.07f, Fonts.euro)
        text("electronic", 0f, -0.2f, 0.06f, Fonts.din, italic = true)
    }
    drums += Drum(0.61f - 0.1f, 0.51f - 0.12f, 0.2f, 0.05f, 6, false)
    drums += Drum(0.61f - 0.06f, 0.51f + 0.1f, 0.12f, 0.042f, 4, true, trip = true)
    dial(Q.RPM, 2.29f, 0.51f, 0.4f) {
        style(this); max = 10f; a0 = 130f; sweep = 280f; red = spec.engine.redlineRpm / 1000f
        scale(1f, 5, lMaj = 0.13f, lMin = 0.06f, wMaj = 0.03f, wMin = 0.014f)
        numerals(1f, 0.71f, 0.14f, Fonts.euro, scaleX = 0.8f, fmt = { v -> "${(v * 10).toInt()}" })
        text("x 100", 0f, 0.28f, 0.07f, Fonts.euro)
        text("giri/min", 0f, 0.38f, 0.055f, Fonts.din)
        text("electronic", 0f, -0.2f, 0.06f, Fonts.din, italic = true)
    }
    dial(Q.OIL_T, 1.45f, 0.31f, 0.18f) {
        style(this); min = 40f; max = 160f; a0 = 200f; sweep = 140f; restAt = 40f; bezelW = 0.06f
        ticks += Tick(20f, 0.82f, 0.96f, 0.04f)
        numerals(1f, 0.6f, 0.22f, Fonts.euro, from = 85f, to = 85f, scaleX = 0.8f); numerals(1f, 0.6f, 0.22f, Fonts.euro, from = 160f, to = 160f, scaleX = 0.8f)
        needle(nd, len = 0.9f, tail = 0.15f, w0 = 0.09f, w1 = 0.03f, tailW = 0.09f, lit = false, height = 0.06f); hub(0.14f)
        extra = { d -> icon(Icons.K.OIL, d.cx, d.cy + d.R * 0.45f, d.R * 0.3f, ink(d.print, null, Light.FLOOD)) }
    }
    dial(Q.COOLANT, 1.45f, 0.71f, 0.18f) {
        style(this); min = 40f; max = 130f; a0 = 200f; sweep = 140f; restAt = 40f; bezelW = 0.06f
        ticks += Tick(10f, 0.84f, 0.96f, 0.03f)
        numerals(1f, 0.6f, 0.2f, Fonts.euro, from = 60f, to = 60f, scaleX = 0.8f); numerals(1f, 0.6f, 0.2f, Fonts.euro, from = 90f, to = 90f, scaleX = 0.8f)
        numerals(1f, 0.6f, 0.2f, Fonts.euro, from = 120f, to = 120f, scaleX = 0.8f)
        needle(nd, len = 0.9f, tail = 0.15f, w0 = 0.09f, w1 = 0.03f, tailW = 0.09f, lit = false, height = 0.06f); hub(0.14f)
        extra = { d -> icon(Icons.K.COOLANT, d.cx, d.cy + d.R * 0.45f, d.R * 0.3f, ink(d.print, null, Light.FLOOD)) }
    }
    lampRow(0.85f, 0.45f, 0.08f, 0.04f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.HIGHBEAM, BLUEW, L_NONE), Triple(Icons.K.BRAKE, REDW, L_BRAKE))
    lampRow(0.85f, 2.13f, 0.08f, 0.04f, Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    alwaysLit = false
    startup = Startup(lampTest = 2f, lightFade = 0.12f, stepper = false, crankDim = 0.35f, gaugeTau = 1.8f)
}

/**
 * Ferrari 458 Speciale et 812 Superfast — connaissance générale (pas de photo) : grand compte-tours central jaune
 * (sources : presse, « oversized rev counter flanked by two displays »), écrans latéraux ; sur la 458 Speciale
 * l'écran droit ne sert que de compteur numérique (documenté). Manettino affiché à gauche, rappel au changement.
 */
fun ferrariV12V8(spec: VehicleSpec, f812: Boolean): Design = Design(3.1f).apply {
    val yellow = col(0xFFF2C200); val blk = col(0xFF101010); val redc = col(0xFFE0201A); val white = col(0xFFF0F0F0)
    housing = Housing(
        outer = { a -> Sh.hood(0.02f, a - 0.02f, 0.995f, 0.14f, a - 0.14f, 0.01f, 0.06f) },
        opening = { a -> Sh.rr(0.1f, 0.06f, a - 0.2f, 0.9f, 0.14f) },
        kind = if (f812) Materials.Kind.LEATHER else Materials.Kind.ALCANTARA, tint = col(0xFF141416), texScale = 0.6f,
        plate = col(0xFF050506), stitch = if (f812) col(0xFFB0201A) else col(0xFF5A5B60), visor = 0.18f)
    dial(Q.RPM, 1.55f, 0.5f, 0.44f) {
        face = yellow; faceEdge = col(0xFFC89A00); print = blk; lit = blk; faceLit = col(0xFFFFD84A); redCol = redc
        bezel = Bez.GUN; bezelW = 0.07f; tube = 0.06f; tubeCol = col(0xFF1C1C1E)
        max = 10f; a0 = 135f; sweep = 270f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.9f, 0.98f)
        ticks += Tick(1f, 0.8f, 0.97f, 0.035f); ticks += Tick(0.5f, 0.86f, 0.97f, 0.02f); ticks += Tick(0.1f, 0.91f, 0.97f, 0.008f)
        numerals(1f, 0.66f, 0.19f, Fonts.dinCondBold)
        text("x1000 rpm", 0f, -0.3f, 0.065f, Fonts.dinCond)
        needle(redc, len = 0.92f, tail = 0.2f, w0 = 0.045f, w1 = 0.012f, tailW = 0.05f, height = 0.04f); hub(0.11f)
        top = { d -> if (rt.b > 0f) {
            rr(rect(d.cx - 0.055f, d.cy + d.R * 0.4f, 0.11f, 0.1f), 0.012f, col(0xFF0A0A0B))
            val g = if (s.selector == 'R' || s.selector == 'N') "${s.selector}" else s.gear
            text(g, d.cx, d.cy + d.R * 0.4f + 0.05f, 0.075f, withA(white, rt.b), Fonts.dinCondBold)
        } }
    }
    // écran gauche : manettino, températures, carburant
    screen(0.16f, 0.1f, 0.88f, 0.82f, ScreenKind.TFT, white, 0.06f, bezel = false) { _ ->
        if (rt.b > 0f) {
            val a = rt.b; val wc = withA(white, a)
            val modes = spec.trans.modes
            for ((i, m) in modes.withIndex()) {
                val on = i == s.mode
                val step = minOf(0.1f, 0.34f / maxOf(1, modes.size - 1))
                val y = 0.28f + i * step
                rr(rect(0.3f, y - step * 0.36f, 0.42f, step * 0.72f), 0.02f, withA(if (on) (if (f812) redc else yellow) else col(0xFF1E1F22), a * (if (on && rt.modeAge < 1.5f && blink(4f)) 0.6f else 1f)))
                text(m, 0.51f, y, minOf(0.038f, step * 0.42f), withA(if (on) (if (f812) white else blk) else col(0xFF9A9A9E), a), Fonts.dinCondBold)
            }
            icon(Icons.K.COOLANT, 0.3f, 0.7f, 0.04f, wc, false); text("${s.coolant.toInt()}°", 0.37f, 0.7f, 0.035f, wc, Fonts.dinCond, android.graphics.Paint.Align.LEFT)
            icon(Icons.K.OIL, 0.56f, 0.7f, 0.04f, wc, false); text("${(rt.vals["oilT"] ?: 20f).toInt()}°", 0.63f, 0.7f, 0.035f, wc, Fonts.dinCond, android.graphics.Paint.Align.LEFT)
            icon(Icons.K.FUEL, 0.3f, 0.8f, 0.04f, wc, false)
            rr(rect(0.36f, 0.79f, 0.4f, 0.02f), 0.004f, withA(col(0xFF2A2B2F), a)); rr(rect(0.36f, 0.79f, 0.4f * s.fuel, 0.02f), 0.004f, wc)
        }
    }
    // écran droit : compteur numérique (458 Speciale) / compteur + navigation (812)
    screen(2.06f, 0.1f, 0.88f, 0.82f, ScreenKind.TFT, white, 0.06f, bezel = false) { _ ->
        if (rt.b > 0f) {
            val a = rt.b
            text("${s.speed.toInt()}", 2.5f, 0.45f, 0.2f, withA(white, a), Fonts.dinCond)
            text("km/h", 2.5f, 0.6f, 0.04f, withA(col(0xFFA0A0A4), a), Fonts.din)
            if (f812) {
                text("${s.clock}", 2.5f, 0.78f, 0.035f, withA(col(0xFFC0C0C4), a), Fonts.din)
                rr(rect(2.2f, 0.2f, 0.6f, 0.006f), 0.003f, withA(redc, a))
            } else text(km(s.odometer) + " km", 2.5f, 0.8f, 0.032f, withA(col(0xFFC0C0C4), a), Fonts.din)
        }
    }
    lampRow(0.1f, 1.22f, 0.66f, 0.035f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    lampRow(0.92f, 1.37f, 0.09f, 0.035f, Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.ESP, AMBER, L_ESP))
    startup = Startup(lampTest = 2.5f, lightFade = 0.6f, gaugeTau = 0.5f, milAfterStart = if (f812) 0f else 25f)
}

/**
 * Alfa Romeo 156 GTA (photo V6 img021) : deux « cannocchiali » (fûts très profonds) à rebord chromé, cadrans
 * noirs à graduations et chiffres rouge-orangé rétroéclairés en rouge, aiguilles rouges, afficheur central rouge.
 * Les jauges de carburant / température sont dans la console centrale (hors combiné) : elles sont reportées
 * dans l'afficheur central.
 */
fun alfa156Gta(spec: VehicleSpec): Design = Design(2.5f).apply {
    val print = col(0xFFF2E4DC); val litc = col(0xFFFF3A22); val nd = col(0xFFFF2A14)
    housing = Housing(
        outer = { a -> Sh.hood(0.04f, a - 0.04f, 0.995f, 0.16f, a - 0.16f, 0.02f, 0.12f) },
        opening = { a -> Sh.pods(0.02f, 0.72f, 0.5f, 0.38f, a - 0.72f, 0.5f, 0.38f, bridge = RectF(0.72f, 0.3f, a - 0.72f, 0.82f), bridgeR = 0.08f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF1B1B1D), texScale = 0.4f, plate = col(0xFF0A0A0B), visor = 0.22f)
    fun style(d: Dial) = d.apply {
        face = col(0xFF0B0B0C); this.print = print; lit = litc; redCol = col(0xFFFF1A10)
        bezel = Bez.CHROME; bezelW = 0.05f; tube = 0.2f; tubeCol = col(0xFF262629)
        needle(nd, len = 0.86f, tail = 0.18f, w0 = 0.045f, w1 = 0.012f, tailW = 0.05f); hub(0.12f)
    }
    dial(Q.SPEED, 0.72f, 0.46f, 0.34f) {
        style(this); max = 280f; a0 = 125f; sweep = 290f
        scale(20f, 2, lMaj = 0.13f, lMin = 0.07f, wMaj = 0.03f, wMin = 0.014f)
        numerals(20f, 0.7f, 0.13f, Fonts.titillium, from = 20f)
        text("km/h", 0f, -0.32f, 0.08f, Fonts.titillium)
    }
    dial(Q.RPM, 1.78f, 0.46f, 0.34f) {
        style(this); max = 8f; a0 = 125f; sweep = 290f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.88f, 0.96f)
        scale(1f, 5, lMaj = 0.14f, lMin = 0.07f, wMaj = 0.035f, wMin = 0.014f)
        numerals(1f, 0.68f, 0.18f, Fonts.titillium)
        text("x1000 giri/min", 0f, -0.32f, 0.07f, Fonts.titillium)
    }
    screen(1.08f, 0.38f, 0.34f, 0.3f, ScreenKind.LCD_NEG, litc, 0.015f) { _ ->
        if (rt.b > 0f) {
            val cc = withA(litc, rt.b); val g = glowOf(litc, 0.6f)
            text(s.clock, 1.25f, 0.42f, 0.04f, cc, Fonts.lcd, glow = g)
            // carburant et température en barres
            for (k in 0 until 8) {
                rr(rect(1.12f + k * 0.034f, 0.47f, 0.024f, 0.03f), 0.003f, withA(litc, rt.b * (if (s.fuel * 8 > k) 1f else 0.12f)))
                rr(rect(1.12f + k * 0.034f, 0.52f, 0.024f, 0.03f), 0.003f, withA(litc, rt.b * (if ((s.coolant - 40f) / 90f * 8 > k) 1f else 0.12f)))
            }
            text(km(s.odometer), 1.25f, 0.62f, 0.04f, cc, Fonts.lcd, glow = g)
        }
    }
    lampRow(0.24f, 1.11f, 0.09f, 0.04f, Triple(Icons.K.TURN_L, GREENW, L_NONE), Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL), Triple(Icons.K.TURN_R, GREENW, L_NONE))
    lampRow(0.76f, 1.11f, 0.09f, 0.04f, Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE), Triple(Icons.K.ABS, AMBER, L_NONE), Triple(Icons.K.AIRBAG, REDW, L_NONE))
    startup = Startup(lampTest = 3f, lightFade = 0.3f, gaugeTau = 0.8f)
}

/**
 * Lancia Delta HF Integrale Evoluzione II (photos V6 img028-029, vues d'ensemble) : grand compteur à gauche,
 * compte-tours à droite, quatre petits cadrans entre eux (suralimentation, pression d'huile, température d'eau,
 * carburant), fonds jaune pâle et chiffres noirs, aiguilles orange, éclairage par ampoules. Les photos sont
 * prises de loin : teintes et graduations exactes à confirmer.
 */
fun lanciaDelta(spec: VehicleSpec): Design = Design(2.9f).apply {
    val face = col(0xFFD7C77E); val blk = col(0xFF141414); val nd = col(0xFFFF6A14)
    housing = Housing(
        outer = { a -> Sh.rr(0.02f, 0.02f, a - 0.04f, 0.96f, 0.08f) },
        opening = { a -> Sh.rr(0.08f, 0.07f, a - 0.16f, 0.86f, 0.05f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF1C1C1E), texScale = 0.4f, plate = col(0xFF0B0B0C), visor = 0.18f, lipW = 0.02f)
    fun style(d: Dial) = d.apply {
        this.face = face; faceEdge = col(0xFFA8984E); print = blk; light = Light.FLOOD; redCol = col(0xFFD22A1A)
        bezel = Bez.BLACK; bezelW = 0.04f; tube = 0.04f
        needle(nd, len = 0.86f, tail = 0.18f, w0 = 0.05f, w1 = 0.014f, tailW = 0.06f, lit = false); hub(0.1f)
        faceTex = Materials.Kind.PLASTIC_GRAIN; faceTexAlpha = 0.1f
    }
    dial(Q.SPEED, 0.55f, 0.5f, 0.38f) {
        style(this); max = 260f; a0 = 130f; sweep = 280f
        scale(20f, 2, lMaj = 0.12f, lMin = 0.06f, wMaj = 0.03f, wMin = 0.014f)
        numerals(20f, 0.72f, 0.13f, Fonts.dinCond)
        text("km/h", 0f, -0.3f, 0.08f, Fonts.dinCond)
    }
    drums += Drum(0.55f - 0.09f, 0.5f + 0.1f, 0.18f, 0.045f, 6, false)
    dial(Q.RPM, 2.35f, 0.5f, 0.38f) {
        style(this); max = 8f; a0 = 130f; sweep = 280f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.87f, 0.96f)
        scale(1f, 5, lMaj = 0.13f, lMin = 0.06f, wMaj = 0.03f, wMin = 0.014f)
        numerals(1f, 0.7f, 0.17f, Fonts.dinCond)
        text("giri/min x 1000", 0f, -0.3f, 0.07f, Fonts.dinCond)
    }
    val small = listOf(
        Triple(Q.BOOST, 1.21f to 0.3f, Triple(0f, 1.4f, "bar")), Triple(Q.OIL_P, 1.69f to 0.3f, Triple(0f, 6f, "kg/cm²")),
        Triple(Q.COOLANT, 1.21f to 0.72f, Triple(40f, 120f, "°C")), Triple(Q.FUEL, 1.69f to 0.72f, Triple(0f, 1f, "")))
    for ((q, pos, rng) in small) dial(q, pos.first, pos.second, 0.19f) {
        style(this); min = rng.first; max = rng.second; a0 = 140f; sweep = 260f; restAt = rng.first; bezelW = 0.07f
        if (q == Q.BOOST) value = { s, _ -> s.boost * 1.0f }
        ticks += Tick((max - min) / 4f, 0.78f, 0.96f, 0.05f); ticks += Tick((max - min) / 8f, 0.86f, 0.96f, 0.025f)
        numerals((max - min) / 2f, 0.56f, 0.22f, Fonts.dinCond, fmt = { v -> if (q == Q.FUEL) (if (v == 0f) "0" else if (v == 1f) "1/1" else "½") else if (v == v.toInt().toFloat()) "${v.toInt()}" else "%.1f".format(v) })
        text(rng.third, 0f, 0.5f, 0.16f, Fonts.dinCond)
        needle(nd, len = 0.9f, tail = 0.15f, w0 = 0.08f, w1 = 0.025f, tailW = 0.08f, lit = false, height = 0.05f); hub(0.14f)
    }
    lampRow(0.5f, 1.31f, 0.09f, 0.04f, Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL), Triple(Icons.K.BRAKE, REDW, L_BRAKE))
    lamp(Icons.K.TURN_L, 0.55f - 0.12f, 0.5f + 0.25f, 0.04f, GREENW, on = L_NONE); lamp(Icons.K.TURN_R, 0.55f + 0.12f, 0.5f + 0.25f, 0.04f, GREENW, on = L_NONE)
    alwaysLit = false
    startup = Startup(lampTest = 2.5f, lightFade = 0.12f, stepper = false, crankDim = 0.35f, gaugeTau = 1.6f)
}

/**
 * Fiat 500 (2007) 1.2 (photo V6 img031) : combiné concentrique unique — couronne extérieure ivoire du compteur
 * (chiffres radiaux), anneau intérieur sombre du compte-tours, afficheur central rond (rapport conseillé « UP »,
 * totaliseur, carburant, température) qui masque les axes des deux aiguilles. Lunette chromée.
 */
fun fiat500(spec: VehicleSpec): Design = Design(1.3f).apply {
    val ivory = col(0xFFE8E2D2); val blk = col(0xFF161616); val nd = col(0xFFFF5A1E); val white = col(0xFFF0F0F0)
    val cx = 0.65f; val cy = 0.5f
    housing = Housing(
        outer = { _ -> Sh.circle(cx, cy, 0.5f) },
        opening = { _ -> Sh.circle(cx, cy, 0.44f) },
        kind = Materials.Kind.PLASTIC_GRAIN, tint = col(0xFF19191B), texScale = 0.35f, plate = col(0xFF0A0A0B), visor = 0.14f, lipW = 0.015f)
    val sp = dial(Q.SPEED, cx, cy, 0.4f) {
        face = ivory; faceEdge = col(0xFFC8C0AC); print = blk; lit = white; redCol = col(0xFFD8201A); faceLit = col(0xFFF4E8CC)
        bezel = Bez.CHROME; bezelW = 0.05f; tube = 0.03f
        max = 220f; a0 = 160f; sweep = 220f
        ticks += Tick(10f, 0.9f, 0.98f, 0.012f); ticks += Tick(20f, 0.86f, 0.98f, 0.02f)
        numerals(20f, 0.77f, 0.1f, Fonts.futura, radial = true)
        needle(nd, len = 0.98f, tail = -0.62f, w0 = 0.03f, w1 = 0.015f, tailW = 0.04f, height = 0.02f); hub(0f, HubKind.NONE)
        extra = { d ->
            // anneau intérieur sombre du compte-tours
            p.shader = null; p.style = android.graphics.Paint.Style.FILL; p.color = amb(col(0xFF2A2724)); c.drawCircle(u(d.cx), u(d.cy), u(d.R * 0.66f), p)
            p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = u(d.R * 0.012f); p.color = amb(col(0xFF9A9488)); c.drawCircle(u(d.cx), u(d.cy), u(d.R * 0.66f), p)
            p.style = android.graphics.Paint.Style.FILL
        }
    }
    dial(Q.RPM, cx, cy, 0.4f * 0.64f) {
        styleFrom(sp); face = col(0xFF2A2724); print = col(0xFFE8E2D2); inset = true; bezel = Bez.NONE; tube = 0f; lens = 0f
        max = 8f; a0 = 160f; sweep = 220f; red = spec.engine.redlineRpm / 1000f; redBand = floatArrayOf(0.9f, 1.0f)
        ticks += Tick(1f, 0.86f, 1f, 0.025f); ticks += Tick(0.5f, 0.92f, 1f, 0.015f)
        numerals(1f, 0.74f, 0.13f, Fonts.futura)
        needle(nd, len = 1.0f, tail = -0.66f, w0 = 0.04f, w1 = 0.02f, tailW = 0.05f, height = 0.02f); hub(0f, HubKind.NONE)
        top = { d ->
            // afficheur central rond : masque les axes
            val r = u(d.R * 0.62f)
            p.shader = null; p.color = 0; p.style = android.graphics.Paint.Style.FILL
            p.setShadowLayer(r * 0.08f, 0f, r * 0.04f, withA(col(0xFF000000), 0.8f)); c.drawCircle(u(d.cx), u(d.cy), r, p); p.clearShadowLayer()
            p.color = amb(col(0xFF0B0C0E), maxOf(rt.amb, 0.5f)); c.drawCircle(u(d.cx), u(d.cy), r, p)
            p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = r * 0.05f; p.color = amb(col(0xFF8E8A82)); c.drawCircle(u(d.cx), u(d.cy), r, p); p.style = android.graphics.Paint.Style.FILL
            if (rt.b > 0f) {
                val a = rt.b; val wc = withA(white, a)
                if (s.upHint) text("UP", d.cx, d.cy - 0.06f, 0.04f, withA(col(0xFFFFB020), a), Fonts.futura)
                text(if (s.gear == "N" || s.gear == "R") s.gear else s.gear, d.cx, d.cy - 0.005f, 0.06f, wc, Fonts.futura)
                text(km(s.odometer), d.cx, d.cy + 0.06f, 0.025f, wc, Fonts.lcd)
                for (k in 0 until 6) rr(rect(d.cx - 0.07f + k * 0.024f, d.cy + 0.09f, 0.018f, 0.012f), 0.002f, withA(white, a * (if (s.fuel * 6 > k) 1f else 0.15f)))
            }
        }
    }
    lamp(Icons.K.TURN_L, cx - 0.12f, cy + 0.33f, 0.035f, GREENW, on = L_NONE); lamp(Icons.K.TURN_R, cx + 0.12f, cy + 0.33f, 0.035f, GREENW, on = L_NONE)
    lampRow(0.92f, cx - 0.12f, 0.08f, 0.03f, Triple(Icons.K.BATTERY, REDW, L_BATT), Triple(Icons.K.OIL, REDW, L_OIL), Triple(Icons.K.ENGINE, AMBER, L_ENGINE), Triple(Icons.K.BRAKE, REDW, L_BRAKE))
    startup = Startup(lampTest = 3f, lightFade = 0.4f, stepper = false, crankDim = 0.4f, gaugeTau = 0.8f)
}
