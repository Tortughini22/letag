package fr.motorsim.ui.cluster.photo

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import fr.motorsim.ui.cluster.ClusterState
import fr.motorsim.ui.cluster.Fonts
import fr.motorsim.ui.cluster.Icons
import fr.motorsim.ui.cluster.Kit

/** Formes de boîtiers et d'ouvertures (unités : hauteur = 1). */
object Sh {
    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float) = Path().apply { addRoundRect(RectF(x, y, x + w, y + h), r, r, Path.Direction.CW) }
    fun circle(x: Float, y: Float, r: Float) = Path().apply { addCircle(x, y, r, Path.Direction.CW) }
    fun union(vararg ps: Path): Path { val out = Path(ps[0]); for (i in 1 until ps.size) out.op(ps[i], Path.Op.UNION); return out }
    fun minus(a: Path, b: Path): Path = Path(a).apply { op(b, Path.Op.DIFFERENCE) }

    /**
     * Visière classique : bord bas droit, flancs inclinés, sommet en arc. (x0..x1) en bas, (tx0..tx1) en haut.
     */
    fun hood(x0: Float, x1: Float, bottom: Float, tx0: Float, tx1: Float, top: Float, arch: Float, round: Float = 0.06f) = Path().apply {
        moveTo(x0 + round, bottom)
        lineTo(x1 - round, bottom)
        quadTo(x1, bottom, x1 - (x1 - tx1) * 0.08f, bottom - round)
        lineTo(tx1, top + arch * 0.5f)
        quadTo((tx0 + tx1) / 2f, top - arch, tx0, top + arch * 0.5f)
        lineTo(x0 + (tx0 - x0) * 0.08f, bottom - round)
        quadTo(x0, bottom, x0 + round, bottom)
        close()
    }

    /** Capsules reliant plusieurs fûts circulaires (x, y, r)… et une barre de liaison. */
    fun pods(margin: Float, vararg c: Float, bridge: RectF? = null, bridgeR: Float = 0.05f): Path {
        val parts = ArrayList<Path>()
        var i = 0
        while (i + 2 < c.size + 0) { parts += circle(c[i], c[i + 1], c[i + 2] + margin); i += 3 }
        bridge?.let { parts += rr(it.left, it.top, it.width(), it.height(), bridgeR) }
        return union(*parts.toTypedArray())
    }
}

// ---------------------------------------------------------------- graduations et chiffres
fun Dial.scale(major: Float, minors: Int, r: Float = 0.95f, lMaj: Float = 0.13f, lMin: Float = 0.065f,
               wMaj: Float = 0.026f, wMin: Float = 0.011f, mid: Boolean = false, color: Int? = null, from: Float = Float.NaN, to: Float = Float.NaN, round: Boolean = false) {
    ticks += Tick(major, r - lMaj, r, wMaj, color, from, to, round)
    if (mid) ticks += Tick(major / 2f, r - lMaj * 0.72f, r, (wMaj + wMin) / 2f, color, from, to, round)
    if (minors > 1) ticks += Tick(major / minors, r - lMin, r, wMin, color, from, to, round)
}

fun Dial.numerals(step: Float, r: Float, size: Float, font: Typeface = Fonts.din, color: Int? = null,
                  from: Float = Float.NaN, to: Float = Float.NaN, radial: Boolean = false, italic: Boolean = false, scaleX: Float = 1f,
                  skip: Set<Int> = emptySet(), fmt: (Float) -> String = { v -> if (v == v.toInt().toFloat()) v.toInt().toString() else "%.1f".format(v) }) {
    nums += Num(step, r, size, font, color, fmt, from, to, radial, italic, scaleX, skip)
}

fun Dial.text(t: String, dx: Float, dy: Float, size: Float, font: Typeface = Fonts.din, color: Int? = null, lit: Boolean = true,
              italic: Boolean = false, spacing: Float = 0f, align: Paint.Align = Paint.Align.CENTER) {
    labels += Label(t, dx, dy, size, font, color, lit, align, italic, spacing)
}

fun Dial.needle(color: Int, len: Float = 0.86f, tail: Float = 0.2f, w0: Float = 0.05f, w1: Float = 0.014f, tailW: Float = 0.06f,
                lit: Boolean = true, height: Float = 0.035f, tip: Int? = null, tipFrom: Float = 0.6f, weight: Float = 0f, round: Boolean = false, stiffness: Float = 150f) {
    needle = NeedleStyle(len, tail, w0, w1, tailW, color, tip, tipFrom, lit, height, weight, round, stiffness)
}

fun Dial.hub(r: Float, kind: HubKind = HubKind.DOME_BLACK, color: Int = 0xFF141416.toInt(), ring: Int? = null) { hub = HubStyle(r, kind, color, ring) }

/** Copie le style d'un cadran principal vers un cadran secondaire. */
fun Dial.styleFrom(o: Dial) { face = o.face; print = o.print; lit = o.lit; light = o.light; redCol = o.redCol; faceTex = o.faceTex; faceLit = o.faceLit; tubeCol = o.tubeCol }

/** Petite jauge (carburant, température…) imprimée dans le bas d'un grand cadran. */
fun Design.insetGauge(parent: Dial, q: Q, dx: Float, dy: Float, r: Float, a0: Float, sweep: Float, min: Float, max: Float,
                      marks: List<Pair<Float, String>>, needleCol: Int, icon: Icons.K? = null, red: Float = Float.NaN, minor: Float = 0f, textSize: Float = 0.24f,
                      labelR: Float = 0.62f, font: Typeface = Fonts.din): Dial =
    dial(q, parent.cx + dx * parent.R, parent.cy + dy * parent.R, r * parent.R) {
        styleFrom(parent); inset = true; bezel = Bez.NONE; tube = 0f; lens = 0f
        this.min = min; this.max = max; this.a0 = a0; this.sweep = sweep; this.red = red
        if (minor > 0f) ticks += Tick(minor, 0.84f, 1f, 0.035f)
        for ((v, _) in marks) ticks += Tick(1e9f, 0.74f, 1f, 0.06f, from = v, to = v)
        for ((v, s) in marks) if (s.isNotEmpty()) nums += Num(1e9f, labelR, textSize, font, from = v, to = v, fmt = { s })
        needle(needleCol, len = 1.02f, tail = 0.0f, w0 = 0.09f, w1 = 0.04f, tailW = 0.09f, height = 0.06f)
        hub = HubStyle(0f, HubKind.NONE)
        icon?.let { k -> extra = { d -> icon(k, d.cx, d.cy + d.R * 0.3f, d.R * 0.3f, ink(d.print, d.lit)) } }
        restAt = min
    }

fun Design.lampRow(y: Float, x0: Float, dx: Float, size: Float, vararg items: Triple<Icons.K, Int, (ClusterState, Rt) -> Boolean>) {
    var x = x0
    for ((k, col, f) in items) { lamp(k, x, y, size, col, on = f); x += dx }
}

const val AMBER = 0xFFFFA316.toInt()
const val REDW = 0xFFFF2A16.toInt()
const val GREENW = 0xFF22D84A.toInt()
const val BLUEW = 0xFF2E7BFF.toInt()

val L_BRAKE: (ClusterState, Rt) -> Boolean = { s, _ -> s.handbrake }
/** Pression d'huile : le voyant s'éteint une fraction de seconde après le démarrage (montée en pression). */
val L_OIL: (ClusterState, Rt) -> Boolean = { s, _ -> s.oilWarn || !s.running || s.runTime < 0.45f }
/** Charge : s'éteint dès que l'alternateur est excité (≈ 0,2 s). */
val L_BATT: (ClusterState, Rt) -> Boolean = { s, _ -> s.battWarn || !s.running || s.runTime < 0.2f }
val L_ENGINE: (ClusterState, Rt) -> Boolean = { s, r -> !s.running && r.ignT < 6f }
val L_GLOW: (ClusterState, Rt) -> Boolean = { s, _ -> s.glow }
val L_NONE: (ClusterState, Rt) -> Boolean = { _, _ -> false }
/** Témoin ESP/ASR : clignote pendant une intervention de l'antipatinage, fixe quand il est désactivé. */
val L_ESP: (ClusterState, Rt) -> Boolean = { s, r -> s.running && (s.escOff || (s.tcActive && (r.t * 4f) % 1f < 0.5f)) || !s.running && r.ignT < 3f }
val L_PARK: (ClusterState, Rt) -> Boolean = { s, _ -> s.parkLock }
val L_REV: (ClusterState, Rt) -> Boolean = { s, _ -> s.limiter || s.upHint }

fun kmh(v: Float) = v.toInt().toString()
fun Ctx.gearText(): String = when {
    s.gear == "N" || s.gear == "R" || s.gear == "P" -> s.gear
    s.selector == 'D' && !s.manual -> "D" + s.gear
    else -> s.gear
}
fun Ctx.blink(hz: Float = 2f) = ((rt.t * hz * 2f).toInt() % 2) == 0
fun Ctx.km(v: Double, digits: Int = 6) = String.format("%0${digits}d", (v.toLong() % Math.pow(10.0, digits.toDouble()).toLong()))
fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t.coerceIn(0f, 1f)
fun col(hex: Long) = hex.toInt()
fun Ctx.withA(c: Int, a: Float) = Kit.withAlpha(c, a)
