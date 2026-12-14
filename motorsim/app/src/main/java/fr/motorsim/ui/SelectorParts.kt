package fr.motorsim.ui

import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.Kit
import fr.motorsim.ui.material.Materials
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Pièces de console propres à chaque boîte pilotée : levier dans sa grille (crans à ressort, positions
 * monostables qui reviennent au centre), commande rotative à crans, interrupteur à tirer, touches.
 *
 * Toutes les pièces envoient les mêmes commandes qu'auparavant ("P", "R", "N", "D", "AM", "UP", "DOWN", "MODE",
 * plus "MODE+", "MODE-" et "LAUNCH") : la simulation n'est pas modifiée, seule la commande physique change.
 */
abstract class SelPart(val r: RectF) {
    lateinit var host: ConsoleView
    /** Vrai tant qu'une animation est en cours : la vue redemande une image. */
    open val animating: Boolean get() = false
    open fun hit(x: Float, y: Float) = r.contains(x, y)
    open fun down(x: Float, y: Float) {}
    open fun move(x: Float, y: Float) {}
    open fun up(x: Float, y: Float, inside: Boolean) {}
    open fun cancel() {}
    /** Pas d'intégration des ressorts (secondes). */
    open fun step(dt: Float) {}
    abstract fun draw(c: Canvas, p: Paint, tp: Paint)

    protected fun cmd(id: String) = host.command(id)
}

/** Petit oscillateur amorti : position qui rejoint sa cible avec un rebond contre le cran. */
class Spring(var k: Float = 900f, var zeta: Float = 0.42f) {
    var x = 0f; var v = 0f
    fun step(target: Float, dt: Float) {
        val n = 4; val h = dt / n
        val cd = 2f * sqrt(k) * zeta
        repeat(n) { v += ((target - x) * k - v * cd) * h; x += v * h }
    }
    fun settled(target: Float) = abs(target - x) < 0.002f && abs(v) < 0.01f
    fun snap(t: Float) { x = t; v = 0f }
}

private const val AMBER = 0xFFFFB000.toInt()
private const val WHITE_LIT = 0xFFF4F6FA.toInt()
private const val DIM = 0xFF6E7076.toInt()

// =====================================================================================================
//  Levier dans sa grille
// =====================================================================================================

/**
 * Nœud de grille : position stable (cran, [stable] = vrai) ou impulsion monostable qui revient sur [home].
 * [cmd] est envoyée à l'arrivée ; "M+" / "M-" basculent en manuel / automatique selon l'état courant.
 */
class GateNode(val id: String, val x: Float, val y: Float, val label: String, val cmd: String?, val stable: Boolean = true, val home: String? = null)

enum class KnobStyle { AMG, AUDI, PORSCHE_GT, PORSCHE_TOGGLE, BMW_SMG, SMART, CHIRON }

class LeverPart(r: RectF, private val spec: VehicleSpec, val style: KnobStyle, val nodes: List<GateNode>, val edges: List<Pair<String, String>>,
                private val trimChrome: Boolean = true, private val releaseButton: Boolean = false) : SelPart(r) {
    private val byId = nodes.associateBy { it.id }
    private val sx = Spring(1100f, 0.38f); private val sy = Spring(1100f, 0.38f)
    private var dragging = false
    private var dragX = 0f; private var dragY = 0f
    private var grabDx = 0f; private var grabDy = 0f
    /** Nœud de repos : suit l'état de la boîte (P, R, N, D, M…). */
    private var restId = nodes.first { it.stable }.id
    private var tipHold = 0f
    private var tipId: String? = null
    private var release = Spring(1400f, 0.6f)
    private val u get() = minOf(r.width(), r.height()) * 0.2f
    private val boot get() = style != KnobStyle.CHIRON && style != KnobStyle.PORSCHE_TOGGLE
    /** Bandeau de repères à droite du soufflet (sauf SMG : repères sur le pommeau). */
    private val strip get() = boot && style != KnobStyle.BMW_SMG
    private val ox get() = r.centerX() - (nodes.minOf { it.x } + nodes.maxOf { it.x }) / 2f * u - (if (strip) u * 0.35f else 0f)
    private val oy get() = r.top + r.height() * 0.52f - (nodes.maxOf { it.y } + nodes.minOf { it.y }) / 2f * u

    override val animating get() = dragging || tipHold > 0f || !sx.settled(target().x) || !sy.settled(target().y) || !release.settled(if (dragging && releaseButton) 1f else 0f)

    private fun target(): GateNode = if (tipId != null) byId[tipId!!]!! else byId[restId]!!

    /** Position de repos tirée de l'état de la boîte. */
    fun sync(selector: Char, manual: Boolean) {
        val want = when {
            nodes.any { it.id == "HOME" } -> "HOME"
            manual && selector == 'D' && byId.containsKey("M") -> "M"
            else -> selector.toString().takeIf { byId.containsKey(it) } ?: restId
        }
        if (want != restId) { restId = want; host.invalidate() }
    }

    fun init() { val n = byId[restId]!!; sx.snap(n.x); sy.snap(n.y) }

    fun knobPx(): Pair<Float, Float> = (ox + sx.x * u) to (oy + sy.x * u)
    /** Position à l'écran d'un cran de la grille (tests d'interaction). */
    fun nodePx(id: String): Pair<Float, Float> = byId[id]!!.let { (ox + it.x * u) to (oy + it.y * u) }

    override fun hit(x: Float, y: Float) = r.contains(x, y)

    override fun down(x: Float, y: Float) {
        val (kx, ky) = knobPx()
        if (hypot(x - kx, y - ky) < u * 1.3f) {
            dragging = true; grabDx = kx - x; grabDy = ky - y; dragX = sx.x; dragY = sy.x
        } else {
            // appui sur un repère imprimé de la grille : le levier y va (si le chemin existe)
            val n = nodes.minByOrNull { hypot(ox + it.x * u - x, oy + it.y * u - y) } ?: return
            if (hypot(ox + n.x * u - x, oy + n.y * u - y) < u * 0.9f) arrive(n)
        }
    }

    override fun move(x: Float, y: Float) {
        if (!dragging) return
        val gx = (x + grabDx - ox) / u; val gy = (y + grabDy - oy) / u
        // contrainte : la tige reste dans les fentes de la grille (projection sur le segment le plus proche)
        var best = Float.MAX_VALUE; var bx = dragX; var by = dragY
        for ((a, b) in edges) {
            val na = byId[a]!!; val nb = byId[b]!!
            val dx = nb.x - na.x; val dy = nb.y - na.y
            val l2 = dx * dx + dy * dy
            val t = if (l2 <= 0f) 0f else (((gx - na.x) * dx + (gy - na.y) * dy) / l2).coerceIn(0f, 1f)
            val px = na.x + dx * t; val py = na.y + dy * t
            val d = hypot(gx - px, gy - py)
            if (d < best) { best = d; bx = px; by = py }
        }
        dragX = bx; dragY = by
        host.invalidate()
    }

    override fun up(x: Float, y: Float, inside: Boolean) {
        if (!dragging) return
        dragging = false
        val n = nodes.minByOrNull { hypot(it.x - dragX, it.y - dragY) }!!
        // on lâche à mi-course : le ressort ramène au cran de départ
        if (hypot(n.x - dragX, n.y - dragY) > 0.3f) { sx.snap(dragX); sy.snap(dragY); host.invalidate(); return }
        sx.snap(dragX); sy.snap(dragY)
        arrive(n)
    }

    override fun cancel() { dragging = false; host.invalidate() }

    private fun arrive(n: GateNode) {
        if (n.stable) {
            val before = restId
            restId = n.id
            when (n.cmd) {
                null -> {}
                "M+" -> if (!host.manual) cmd("AM")
                "M-" -> { if (host.manual) cmd("AM"); if (host.selector != 'D') cmd("D") }
                else -> if (n.cmd.length == 1 && n.cmd[0] == host.selector && before == n.id) {} else {
                    if (n.cmd == "D" && host.manual && byId.containsKey("M")) cmd("AM")
                    cmd(n.cmd)
                }
            }
        } else {
            // impulsion : le levier reste une fraction de seconde en butée, puis le ressort le ramène
            tipId = n.id; tipHold = 0.16f
            if (n.cmd == "D" && host.selector == 'D' && byId.containsKey("HOME")) cmd("AM")   // D tiré une 2e fois : manuel (hyp.)
            else n.cmd?.let { cmd(it) }
        }
        host.invalidate()
    }

    override fun step(dt: Float) {
        if (tipHold > 0f) { tipHold -= dt; if (tipHold <= 0f) { tipHold = 0f; tipId = null } }
        if (dragging) { sx.snap(dragX); sy.snap(dragY) } else { val t = target(); sx.step(t.x, dt); sy.step(t.y, dt) }
        release.step(if (dragging && releaseButton) 1f else 0f, dt)
    }

    // ------------------------------------------------------------------ rendu
    private val slot = Path()
    private var leather: BitmapShader? = null
    private var alu: BitmapShader? = null

    override fun draw(c: Canvas, p: Paint, tp: Paint) {
        val U = u
        if (leather == null) {
            leather = Materials.shader(Materials.Kind.LEATHER, U / 170f, 0f, 0xFF1B1B1D.toInt())
            alu = Materials.shader(Materials.Kind.BRUSHED_ALU, U / 140f, 0f)
        }
        val minX = nodes.minOf { it.x }; val maxX = nodes.maxOf { it.x }; val minY = nodes.minOf { it.y }; val maxY = nodes.maxOf { it.y }
        val plate = RectF(ox + (minX - 1.0f) * U, oy + (minY - 0.95f) * U, ox + (maxX + 1.0f) * U + (if (strip) U * 0.75f else if (!boot) U * 0.4f else 0f), oy + (maxY + 0.95f) * U)
        if (style == KnobStyle.PORSCHE_TOGGLE) { drawToggleSelector(c, p, tp, plate, U); return }
        // enjoliveur (chrome ou satiné) et platine noir laqué
        p.style = Paint.Style.FILL; p.shader = LinearGradient(0f, plate.top, 0f, plate.bottom,
            if (trimChrome) intArrayOf(0xFFE8EAEE.toInt(), 0xFF6A6C72.toInt(), 0xFFC9CBD0.toInt(), 0xFF3A3B3F.toInt()) else intArrayOf(0xFF6A6B70.toInt(), 0xFF2A2B2E.toInt(), 0xFF4A4B50.toInt(), 0xFF1A1B1D.toInt()),
            floatArrayOf(0f, 0.35f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(plate, U * 0.5f, U * 0.5f, p)
        val inner = RectF(plate.left + U * 0.09f, plate.top + U * 0.09f, plate.right - U * 0.09f, plate.bottom - U * 0.09f)
        p.shader = LinearGradient(0f, inner.top, 0f, inner.bottom, intArrayOf(0xFF2A2B30.toInt(), 0xFF0B0B0D.toInt(), 0xFF050506.toInt()), floatArrayOf(0f, 0.25f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(inner, U * 0.42f, U * 0.42f, p); p.shader = null
        // reflet de la laque
        p.shader = LinearGradient(inner.left, inner.top, inner.left + inner.width() * 0.6f, inner.top + inner.height() * 0.35f, 0x22FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawRoundRect(inner, U * 0.42f, U * 0.42f, p); p.shader = null
        if (!boot) {
            // grille visible (pas de soufflet) : fentes et repères au bord de chaque cran
            slot.reset()
            for ((a, b) in edges) { val na = byId[a]!!; val nb = byId[b]!!; slot.moveTo(ox + na.x * U, oy + na.y * U); slot.lineTo(ox + nb.x * U, oy + nb.y * U) }
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
            p.strokeWidth = U * 0.34f; p.color = 0xFF000000.toInt(); c.drawPath(slot, p)
            p.strokeWidth = U * 0.06f; p.color = 0x30FFFFFF; c.save(); c.translate(0f, U * 0.15f); c.drawPath(slot, p); c.restore()
            p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
            tp.typeface = Kit.condensedBold
            for (n in nodes) {
                if (n.label.isEmpty()) continue
                val on = isActive(n)
                tp.textSize = U * (if (n.label.length > 2) 0.38f else 0.5f)
                val side = if (n.x < -0.01f) -1f else 1f
                tp.color = if (on) WHITE_LIT else DIM
                if (on) tp.setShadowLayer(U * 0.18f, 0f, 0f, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.7f))
                Kit.textCentered(c, n.label, ox + n.x * U + side * U * (if (n.stable && n.x == 0f) 0.9f else 0.62f), oy + n.y * U, tp); tp.clearShadowLayer()
            }
        }
        if (strip) {
            // bandeau rétroéclairé : positions stables de haut en bas, position engagée en blanc vif
            val sxp = plate.right - U * 0.52f
            val st = nodes.filter { it.stable && it.label.isNotEmpty() }.sortedWith(compareBy({ it.y }, { it.x }))
            val y0 = plate.top + U * 0.55f; val y1 = plate.bottom - U * 0.55f
            p.color = 0xFF020203.toInt(); c.drawRoundRect(RectF(sxp - U * 0.3f, y0 - U * 0.35f, sxp + U * 0.3f, y1 + U * 0.35f), U * 0.12f, U * 0.12f, p)
            tp.typeface = Kit.condensedBold
            st.forEachIndexed { i, n ->
                val on = isActive(n)
                tp.textSize = U * (if (n.label.length > 2) 0.26f else 0.36f)
                tp.color = if (on) WHITE_LIT else 0xFF55575D.toInt()
                if (on) tp.setShadowLayer(U * 0.16f, 0f, 0f, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.8f))
                Kit.textCentered(c, n.label, sxp, y0 + (y1 - y0) * i / (st.size - 1).coerceAtLeast(1), tp); tp.clearShadowLayer()
            }
            // impulsions + / − : petits repères de part et d'autre de la position M (ou D)
            val tips = nodes.filter { !it.stable && (it.label == "+" || it.label == "−") }
            if (tips.isNotEmpty()) {
                val anchor = st.indexOfFirst { it.id == (tips[0].home ?: "D") }.coerceAtLeast(0)
                val ay = y0 + (y1 - y0) * anchor / (st.size - 1).coerceAtLeast(1)
                tp.textSize = U * 0.3f; tp.color = if (host.manual) AMBER else 0xFF8A8C92.toInt()
                for (t in tips) Kit.textCentered(c, t.label, sxp - U * 0.55f, ay + (if (t.y < (byId[t.home ?: "D"]?.y ?: 0f)) -U * 0.36f else if (t.y > (byId[t.home ?: "D"]?.y ?: 0f)) U * 0.36f else (if (t.x < 0) -U * 0.36f else U * 0.36f)), tp)
            }
        }
        // soufflet en cuir : centre décalé vers le pommeau, plis en arcs
        val (kx, ky0) = knobPx()
        val bx = ox + (sx.x * 0.55f) * U; val by = oy + (sy.x * 0.55f) * U
        val bootR = U * 1.15f
        val gcx = ox + (minX + maxX) / 2 * U; val gcy = oy + (minY + maxY) / 2 * U
        val bootC = RectF(gcx - ((maxX - minX) / 2 + 0.75f) * U, gcy - ((maxY - minY) / 2 + 0.7f) * U, gcx + ((maxX - minX) / 2 + 0.75f) * U, gcy + ((maxY - minY) / 2 + 0.7f) * U)
        if (boot) {
            p.shader = leather; c.drawOval(bootC, p)
            p.shader = RadialGradient(bx, by, bootR * 1.6f, intArrayOf(0x00000000, 0x66000000, 0xCC000000.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
            c.drawOval(bootC, p); p.shader = null
            // plis : ellipses resserrées autour de la tige, plus serrées du côté où le levier penche
            p.style = Paint.Style.STROKE
            for (i in 1..4) {
                val t = i / 5f
                val cx = bootC.centerX() + (bx - bootC.centerX()) * t; val cy = bootC.centerY() + (by - bootC.centerY()) * t
                val rw = bootC.width() / 2 * (1 - t * 0.78f); val rh = bootC.height() / 2 * (1 - t * 0.78f)
                p.strokeWidth = U * 0.07f; p.color = 0x70000000; c.drawOval(cx - rw, cy - rh, cx + rw, cy + rh, p)
                p.strokeWidth = U * 0.03f; p.color = 0x22FFFFFF; c.drawOval(cx - rw, cy - rh - U * 0.05f, cx + rw, cy + rh - U * 0.05f, p)
            }
            p.style = Paint.Style.FILL
            // surpiqûre de l'embase
            p.style = Paint.Style.STROKE; p.strokeWidth = U * 0.03f; p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(U * 0.12f, U * 0.08f), 0f)
            p.color = 0x60A0A2A8; c.drawOval(bootC.left + U * 0.06f, bootC.top + U * 0.06f, bootC.right - U * 0.06f, bootC.bottom - U * 0.06f, p)
            p.pathEffect = null; p.style = Paint.Style.FILL
        }
        // ombre portée du pommeau sur la platine (lumière plafonnier, en haut à gauche)
        val ky = ky0 - U * 0.08f        // le pommeau est au-dessus de la platine : vu de haut et de l'arrière, il remonte un peu
        p.shader = RadialGradient(kx + U * 0.35f, ky + U * 0.75f, U * 1.0f, 0x90000000.toInt(), 0x00000000, Shader.TileMode.CLAMP)
        c.drawCircle(kx + U * 0.35f, ky + U * 0.75f, U * 1.0f, p); p.shader = null
        // tige entre soufflet et pommeau
        p.color = 0xFF0C0C0E.toInt(); p.strokeWidth = U * 0.34f; p.strokeCap = Paint.Cap.ROUND; p.style = Paint.Style.STROKE
        c.drawLine(bx, by, kx, ky + U * 0.2f, p); p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        drawKnob(c, p, tp, kx, ky, U)
    }

    private fun isActive(n: GateNode): Boolean = when (n.id) {
        "M" -> host.manual && host.selector == 'D'
        "D" -> host.selector == 'D' && !(host.manual && byId.containsKey("M"))
        "P", "R", "N" -> host.selector == n.id[0]
        else -> tipId == n.id
    }

    private fun drawKnob(c: Canvas, p: Paint, tp: Paint, kx: Float, ky: Float, U: Float) {
        val press = release.x.coerceIn(0f, 1f)
        when (style) {
            KnobStyle.AMG, KnobStyle.AUDI -> {
                // pommeau cuir : galbe vu de dessus, calotte chromée (AMG) ou aluminium à repères (S tronic)
                val k = RectF(kx - U * 0.78f, ky - U * 0.98f, kx + U * 0.78f, ky + U * 0.98f)
                p.shader = leather; c.drawRoundRect(k, U * 0.68f, U * 0.75f, p)
                p.shader = RadialGradient(kx - U * 0.25f, ky - U * 0.45f, U * 1.2f, intArrayOf(0x40FFFFFF, 0x00000000, 0xB0000000.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(k, U * 0.68f, U * 0.75f, p); p.shader = null
                val cap = RectF(kx - U * 0.5f, ky - U * 0.84f, kx + U * 0.5f, ky - U * 0.06f)
                p.shader = LinearGradient(cap.left, cap.top, cap.right, cap.bottom, intArrayOf(0xFFF2F3F5.toInt(), 0xFF8A8C92.toInt(), 0xFFD6D8DC.toInt(), 0xFF4A4B50.toInt()), floatArrayOf(0f, 0.4f, 0.65f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(cap, U * 0.36f, U * 0.3f, p); p.shader = null
                if (style == KnobStyle.AUDI) {
                    // repères P R N D S + − gravés et rétroéclairés sur la calotte
                    tp.textSize = U * 0.2f; tp.typeface = Kit.condensedBold
                    val sel = host.selector
                    "PRND".forEachIndexed { i, ch ->
                        tp.color = if (sel == ch && !(ch == 'D' && host.manual)) 0xFFFF3B30.toInt() else 0xFF2A2B2E.toInt()
                        Kit.textCentered(c, ch.toString(), kx - U * 0.14f, cap.top + U * (0.14f + 0.165f * i), tp)
                    }
                    tp.color = if (host.manual) 0xFFFF3B30.toInt() else 0xFF2A2B2E.toInt()
                    Kit.textCentered(c, "+", kx + U * 0.2f, cap.top + U * 0.22f, tp); Kit.textCentered(c, "−", kx + U * 0.2f, cap.top + U * 0.58f, tp)
                } else {
                    // AMG : lisière de cuir surpiquée, bouton de déverrouillage sur l'avant du pommeau
                    p.style = Paint.Style.STROKE; p.strokeWidth = U * 0.025f; p.color = 0xA08A8C92.toInt()
                    p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(U * 0.08f, U * 0.06f), 0f)
                    c.drawRoundRect(RectF(k.left + U * 0.08f, k.top + U * 0.08f, k.right - U * 0.08f, k.bottom - U * 0.08f), U * 0.5f, U * 0.55f, p)
                    p.pathEffect = null; p.style = Paint.Style.FILL
                }
                if (releaseButton) {
                    // bouton de déverrouillage : s'enfonce quand on sort de P (course visible)
                    val bw = U * 0.3f; val bt = k.top - U * 0.05f + press * U * 0.08f
                    p.color = 0xFF0A0A0B.toInt(); c.drawRoundRect(RectF(kx - bw, k.top - U * 0.12f, kx + bw, k.top + U * 0.08f), U * 0.06f, U * 0.06f, p)
                    p.shader = LinearGradient(0f, bt, 0f, bt + U * 0.14f, 0xFFD8DADE.toInt(), 0xFF5A5C60.toInt(), Shader.TileMode.CLAMP)
                    c.drawRoundRect(RectF(kx - bw * 0.85f, bt - U * 0.04f, kx + bw * 0.85f, bt + U * 0.1f), U * 0.05f, U * 0.05f, p); p.shader = null
                }
            }
            KnobStyle.PORSCHE_GT -> {
                // levier « de course » : pommeau étroit gainé, repères + / − sur la face, M rétroéclairé
                val k = RectF(kx - U * 0.5f, ky - U * 1.1f, kx + U * 0.5f, ky + U * 0.8f)
                p.shader = Materials.shader(Materials.Kind.ALCANTARA, U / 200f, 0f, 0xFF1A1A1D.toInt()); c.drawRoundRect(k, U * 0.42f, U * 0.42f, p)
                p.shader = LinearGradient(k.left, 0f, k.right, 0f, intArrayOf(0x50FFFFFF, 0x00000000, 0x90000000.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(k, U * 0.42f, U * 0.42f, p); p.shader = null
                p.color = 0xFF0A0A0B.toInt(); c.drawRoundRect(RectF(kx - U * 0.3f, ky - U * 0.85f, kx + U * 0.3f, ky - U * 0.25f), U * 0.2f, U * 0.2f, p)
                tp.textSize = U * 0.22f; tp.typeface = Kit.condensedBold
                tp.color = WHITE_LIT; Kit.textCentered(c, "−", kx, ky - U * 0.72f, tp)
                tp.color = if (host.manual) AMBER else 0xFF9A9CA2.toInt(); Kit.textCentered(c, "M", kx, ky - U * 0.55f, tp)
                tp.color = WHITE_LIT; Kit.textCentered(c, "+", kx, ky - U * 0.38f, tp)
            }
            KnobStyle.BMW_SMG -> {
                // pommeau court gainé de cuir ; grille imprimée sur le dessus, rapport engagé éclairé (SMG)
                val k = RectF(kx - U * 0.7f, ky - U * 0.7f, kx + U * 0.7f, ky + U * 0.7f)
                p.shader = leather; c.drawOval(k, p)
                p.shader = RadialGradient(kx - U * 0.25f, ky - U * 0.3f, U * 1.0f, intArrayOf(0x44FFFFFF, 0x00000000, 0xB0000000.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                c.drawOval(k, p); p.shader = null
                val top = RectF(kx - U * 0.48f, ky - U * 0.48f, kx + U * 0.48f, ky + U * 0.48f)
                p.color = 0xFF0B0B0C.toInt(); c.drawOval(top, p)
                tp.typeface = Kit.condensedBold; tp.textSize = U * 0.18f
                val s = host.selector
                fun lbl(t: String, x: Float, y: Float, on: Boolean) { tp.color = if (on) 0xFFFF8A2A.toInt() else 0xFF5A5C62.toInt(); Kit.textCentered(c, t, kx + x * U, ky + y * U, tp) }
                lbl("R", -0.26f, -0.26f, s == 'R'); lbl("N", -0.26f, 0.02f, s == 'N')
                lbl(if (host.manual) "S" else "D", 0.26f, 0.02f, s == 'D')
                lbl("−", 0f, -0.3f, false); lbl("+", 0f, 0.3f, false)
                p.style = Paint.Style.STROKE; p.strokeWidth = U * 0.02f; p.color = 0xFF3A3B40.toInt()
                c.drawLine(kx - U * 0.26f, ky - U * 0.14f, kx - U * 0.26f, ky - U * 0.1f, p); c.drawLine(kx - U * 0.14f, ky + U * 0.02f, kx + U * 0.14f, ky + U * 0.02f, p)
                p.style = Paint.Style.FILL
            }
            KnobStyle.SMART -> {
                val k = RectF(kx - U * 0.75f, ky - U * 0.75f, kx + U * 0.75f, ky + U * 0.75f)
                p.shader = RadialGradient(kx - U * 0.2f, ky - U * 0.25f, U * 0.9f, intArrayOf(0xFF4A4B50.toInt(), 0xFF1A1B1D.toInt(), 0xFF050506.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
                c.drawOval(k, p); p.shader = null
                p.color = 0xFF8E9096.toInt(); c.drawOval(RectF(kx - U * 0.34f, ky - U * 0.34f, kx + U * 0.34f, ky + U * 0.34f), p)
                tp.textSize = U * 0.2f; tp.typeface = Kit.condensedBold; tp.color = 0xFF1A1A1C.toInt()
                Kit.textCentered(c, if (host.selector == 'D') (if (host.manual) "M" else "A") else host.selector.toString(), kx, ky, tp)
            }
            KnobStyle.CHIRON -> {
                // pommeau aluminium taillé dans la masse, facettes polies (forme hyp.)
                val k = RectF(kx - U * 0.5f, ky - U * 0.75f, kx + U * 0.5f, ky + U * 0.75f)
                p.shader = alu; c.drawRoundRect(k, U * 0.18f, U * 0.18f, p)
                p.shader = LinearGradient(k.left, 0f, k.right, 0f, intArrayOf(0x60FFFFFF, 0x00000000, 0x30FFFFFF, 0x90000000.toInt()), floatArrayOf(0f, 0.35f, 0.55f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(k, U * 0.18f, U * 0.18f, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = U * 0.03f; p.color = 0x80FFFFFF.toInt(); c.drawRoundRect(k, U * 0.18f, U * 0.18f, p); p.style = Paint.Style.FILL
            }
            KnobStyle.PORSCHE_TOGGLE -> {}
        }
        // éclat spéculaire commun
        p.shader = RadialGradient(kx - U * 0.22f, ky - U * 0.4f, U * 0.35f, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawCircle(kx - U * 0.22f, ky - U * 0.4f, U * 0.35f, p); p.shader = null
    }

    /**
     * 992 : petit sélecteur à impulsions (« shift-by-wire ») qui coulisse vers l'avant (R, N) ou vers l'arrière (D)
     * et revient au centre ; touche P à l'arrière ; P R N D éclairés sur le côté.
     */
    private fun drawToggleSelector(c: Canvas, p: Paint, tp: Paint, plate: RectF, U: Float) {
        val cx = r.centerX()
        val base = RectF(cx - U * 0.95f, plate.top, cx + U * 0.95f, plate.bottom)
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, base.top, 0f, base.bottom, intArrayOf(0xFF3A3B40.toInt(), 0xFF121214.toInt(), 0xFF26272B.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(base, U * 0.4f, U * 0.4f, p); p.shader = null
        p.color = 0xFF050506.toInt(); c.drawRoundRect(RectF(base.left + U * 0.12f, base.top + U * 0.12f, base.right - U * 0.12f, base.bottom - U * 0.12f), U * 0.32f, U * 0.32f, p)
        // repères latéraux
        tp.typeface = Kit.condensedBold; tp.textSize = U * 0.34f
        val sel = host.selector
        val letters = listOf('P' to 0.12f, 'R' to 0.37f, 'N' to 0.62f, 'D' to 0.87f)
        for ((ch, f) in letters) {
            val on = sel == ch
            tp.color = if (on) WHITE_LIT else DIM
            if (on) tp.setShadowLayer(U * 0.15f, 0f, 0f, 0xB0FFFFFF.toInt())
            Kit.textCentered(c, if (ch == 'D' && host.manual) "M" else ch.toString(), base.right + U * 0.4f, plate.top + plate.height() * f, tp)
            tp.clearShadowLayer()
        }
        // le curseur coulisse (sy en unités de grille)
        val ty = oy + sy.x * U
        val t = RectF(cx - U * 0.55f, ty - U * 0.85f, cx + U * 0.55f, ty + U * 0.85f)
        p.shader = RadialGradient(cx + U * 0.2f, ty + U * 0.5f, U * 1.1f, 0x90000000.toInt(), 0x00000000, Shader.TileMode.CLAMP); c.drawCircle(cx + U * 0.2f, ty + U * 0.5f, U * 1.1f, p)
        p.shader = leather; c.drawRoundRect(t, U * 0.3f, U * 0.3f, p)
        p.shader = LinearGradient(t.left, 0f, t.right, 0f, intArrayOf(0x40FFFFFF, 0x00000000, 0x80000000.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(t, U * 0.3f, U * 0.3f, p); p.shader = null
        // stries de préhension
        p.color = 0x50000000
        for (i in 0 until 5) { val y = t.top + U * (0.4f + 0.2f * i); c.drawRect(t.left + U * 0.15f, y, t.right - U * 0.15f, y + U * 0.05f, p) }
        // flèches gravées
        tp.textSize = U * 0.26f; tp.color = 0xFFB8BAC0.toInt()
        Kit.textCentered(c, "▲", cx, t.top + U * 0.2f, tp); Kit.textCentered(c, "▼", cx, t.bottom - U * 0.2f, tp)
    }
}

// =====================================================================================================
//  Commande rotative à crans (programme de boîte, manettino, sélecteur de mode)
// =====================================================================================================

enum class RotaryStyle { AMG, MANETTINO, PORSCHE, LFA, CHIRON }

class RotaryPart(r: RectF, private val labels: List<String>, val style: RotaryStyle, private val caption: String = "",
                 /** Touche Sport Response au centre (911 Turbo S 992, dossier de presse Porsche). */
                 private val sportResponse: Boolean = false) : SelPart(r) {
    private val ang = Spring(700f, 0.35f)
    private var dragging = false; private var dragA0 = 0f; private var dragBase = 0f; private var dragDelta = 0f
    private var lastMode = -1
    private val n = labels.size.coerceAtLeast(1)
    private val sweep = if (n <= 3) 90f else 140f
    private fun angleOf(i: Int) = if (n <= 1) -90f else -90f - sweep / 2 + sweep * i / (n - 1)
    private val cx get() = r.centerX()
    private val cy get() = r.top + r.height() * 0.62f
    private val R get() = minOf(r.width() * 0.24f, r.height() * 0.3f)

    override val animating get() = dragging || centre || !push.settled(0f) || host.sportResponse > 0f || !ang.settled(angleOf(host.mode.coerceIn(0, n - 1)))

    private var centre = false
    private val push = Spring(2600f, 0.5f)
    override fun down(x: Float, y: Float) {
        // Porsche : le bouton central du commutateur de mode est la touche Sport Response
        if (sportResponse && kotlin.math.hypot(x - cx, y - cy) < R * 0.36f) { centre = true; host.invalidate(); return }
        dragging = true; dragA0 = Math.toDegrees(atan2((y - cy).toDouble(), (x - cx).toDouble())).toFloat(); dragBase = ang.x; dragDelta = 0f
    }
    override fun move(x: Float, y: Float) {
        if (!dragging) return
        var a = Math.toDegrees(atan2((y - cy).toDouble(), (x - cx).toDouble())).toFloat() - dragA0
        while (a > 180f) a -= 360f; while (a < -180f) a += 360f
        dragDelta = a; host.invalidate()
    }
    override fun up(x: Float, y: Float, inside: Boolean) {
        if (centre) { centre = false; if (inside) cmd("SRESP"); host.invalidate(); return }
        if (!dragging) return
        dragging = false
        val step = sweep / (n - 1).coerceAtLeast(1)
        var k = Math.round(dragDelta / step)
        // simple appui (pas de rotation) : le côté touché donne le sens, un cran
        if (k == 0 && abs(dragDelta) < 4f) k = if (x < cx) -1 else 1
        val cur = host.mode.coerceIn(0, n - 1)
        // butées physiques : la commande ne fait pas le tour
        val tgt = (cur + k).coerceIn(0, n - 1)
        repeat(abs(tgt - cur)) { cmd(if (tgt > cur) "MODE+" else "MODE-") }
        if (tgt == cur && k != 0) ang.v += if (k > 0) 160f else -160f   // choc contre la butée
        host.invalidate()
    }
    override fun cancel() { dragging = false; centre = false }
    override fun step(dt: Float) {
        push.step(if (centre) 1f else 0f, dt)
        val t = angleOf(host.mode.coerceIn(0, n - 1))
        if (lastMode < 0) { ang.snap(t); lastMode = host.mode }
        if (dragging) ang.snap(dragBase + dragDelta) else ang.step(t, dt)
    }

    override fun draw(c: Canvas, p: Paint, tp: Paint) {
        val R = R; val cx = cx; val cy = cy
        val sel = host.mode.coerceIn(0, n - 1)
        // repères autour de la commande
        tp.typeface = Kit.condensedBold
        for (i in 0 until n) {
            val a = angleOf(i); val on = i == sel
            val rr = R * (if (style == RotaryStyle.MANETTINO) 1.78f else 1.5f)
            tp.textSize = R * (if (labels[i].length > 5) 0.22f else if (labels[i].length > 2) 0.28f else 0.36f)
            tp.color = if (on) (if (style == RotaryStyle.MANETTINO) WHITE_LIT else if (style == RotaryStyle.AMG) 0xFFFF3B30.toInt() else WHITE_LIT) else DIM
            if (on) tp.setShadowLayer(R * 0.12f, 0f, 0f, Kit.withAlpha(tp.color, 0.8f))
            val lx = Kit.px(cx, rr, a); val ly = Kit.py(cy, rr, a)
            Kit.textCentered(c, labels[i], lx, ly, tp); tp.clearShadowLayer()
            // trait de cran
            p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.04f; p.color = if (on) 0xFFE0E2E6.toInt() else 0xFF3A3B40.toInt()
            c.drawLine(Kit.px(cx, R * 1.12f, a), Kit.py(cy, R * 1.12f, a), Kit.px(cx, R * 1.25f, a), Kit.py(cy, R * 1.25f, a), p); p.style = Paint.Style.FILL
        }
        if (caption.isNotEmpty()) { tp.textSize = R * 0.2f; tp.color = 0xFF5A5C62.toInt(); Kit.textCentered(c, caption, cx, cy + R * 1.45f, tp) }
        // logement
        p.shader = RadialGradient(cx, cy + R * 0.1f, R * 1.2f, intArrayOf(0xFF000000.toInt(), 0xFF050506.toInt(), 0x00000000), floatArrayOf(0f, 0.85f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy + R * 0.1f, R * 1.2f, p); p.shader = null
        val a = ang.x
        c.save(); c.rotate(a + 90f, cx, cy)
        when (style) {
            RotaryStyle.MANETTINO -> {
                // manettino : corps rouge à méplat, ergot saillant qui sert de pointeur
                p.shader = RadialGradient(cx - R * 0.3f, cy - R * 0.3f, R * 1.3f, intArrayOf(0xFFE8392A.toInt(), 0xFFB01A10.toInt(), 0xFF5A0A06.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, R * 0.8f, p)
                val tab = Path().apply { moveTo(cx - R * 0.28f, cy - R * 0.55f); lineTo(cx - R * 0.16f, cy - R * 1.15f); lineTo(cx + R * 0.16f, cy - R * 1.15f); lineTo(cx + R * 0.28f, cy - R * 0.55f); close() }
                c.drawPath(tab, p); p.shader = null
                p.color = 0xFFF4F4F4.toInt(); c.drawRect(cx - R * 0.04f, cy - R * 1.08f, cx + R * 0.04f, cy - R * 0.7f, p)
            }
            else -> {
                // bouton moleté : couronne aluminium striée, chapeau noir, index éclairé
                val col = if (style == RotaryStyle.PORSCHE || style == RotaryStyle.LFA) 0xFF2A2B2F.toInt() else 0xFFB8BABF.toInt()
                p.shader = SweepGradient(cx, cy, intArrayOf(Kit.mix(col, 0xFFFFFFFF.toInt(), 0.5f), Kit.mix(col, 0xFF000000.toInt(), 0.5f), Kit.mix(col, 0xFFFFFFFF.toInt(), 0.35f), Kit.mix(col, 0xFF000000.toInt(), 0.6f), Kit.mix(col, 0xFFFFFFFF.toInt(), 0.5f)), null)
                c.drawCircle(cx, cy, R, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.025f; p.color = 0x70000000
                for (i in 0 until 48) { val aa = i * 7.5f; c.drawLine(Kit.px(cx, R * 0.86f, aa), Kit.py(cy, R * 0.86f, aa), Kit.px(cx, R, aa), Kit.py(cy, R, aa), p) }
                p.style = Paint.Style.FILL
                p.shader = RadialGradient(cx - R * 0.25f, cy - R * 0.3f, R, intArrayOf(0xFF3A3B40.toInt(), 0xFF141416.toInt(), 0xFF050506.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, R * 0.8f, p); p.shader = null
                p.color = if (style == RotaryStyle.AMG) 0xFFFF3B30.toInt() else WHITE_LIT
                c.drawRoundRect(RectF(cx - R * 0.05f, cy - R * 0.76f, cx + R * 0.05f, cy - R * 0.42f), R * 0.04f, R * 0.04f, p)

            }
        }
        c.restore()
        if (sportResponse) {
            // touche Sport Response au centre (fixe, ne tourne pas avec la molette) : s'enfonce, anneau qui
            // s'allume puis se vide pendant les 20 s (aspect et anneau lumineux : hyp.)
            val d = push.x.coerceIn(0f, 1.2f); val br = R * 0.34f * (1f - 0.04f * d)
            p.color = 0xFF020203.toInt(); c.drawCircle(cx, cy, R * 0.37f, p)
            p.shader = RadialGradient(cx - br * 0.3f, cy - br * 0.4f + d * R * 0.02f, br * 1.3f, intArrayOf(0xFF3C3D42.toInt(), 0xFF161719.toInt(), 0xFF08080A.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy + d * R * 0.02f, br, p); p.shader = null
            val left = host.sportResponse
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
            p.strokeWidth = R * 0.035f; p.color = 0xFF3A3B40.toInt(); c.drawCircle(cx, cy + d * R * 0.02f, br * 0.78f, p)
            if (left > 0f) {
                val o = RectF(cx - br * 0.78f, cy - br * 0.78f, cx + br * 0.78f, cy + br * 0.78f)
                p.strokeWidth = R * 0.07f; p.color = 0x50FF3B30; c.drawArc(o, -90f, 360f * left / 20f, false, p)
                p.strokeWidth = R * 0.035f; p.color = 0xFFFF5A48.toInt(); c.drawArc(o, -90f, 360f * left / 20f, false, p)
            }
            p.strokeCap = Paint.Cap.BUTT; p.style = Paint.Style.FILL
            tp.typeface = Kit.condensedBold; tp.textSize = R * 0.13f; tp.color = if (left > 0f) 0xFFFF6A58.toInt() else 0xFFB8BAC0.toInt()
            Kit.textCentered(c, "SPORT", cx, cy - R * 0.06f + d * R * 0.02f, tp)
            Kit.textCentered(c, "RESPONSE", cx, cy + R * 0.09f + d * R * 0.02f, tp)
        }
        p.shader = RadialGradient(cx - R * 0.35f, cy - R * 0.45f, R * 0.5f, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawCircle(cx - R * 0.35f, cy - R * 0.45f, R * 0.5f, p); p.shader = null
    }
}

// =====================================================================================================
//  Touches et interrupteurs
// =====================================================================================================

enum class ButtonStyle { FERRARI, LAMBO, KEYCAP, DRIVELOGIC, ROUND }

class ButtonPart(r: RectF, val id: String, val label: String, val style: ButtonStyle, private val litWhen: (ConsoleView) -> Boolean = { false }) : SelPart(r) {
    private val depth = Spring(2600f, 0.5f)
    private var pressed = false
    override val animating get() = !depth.settled(if (pressed) 1f else 0f)
    override fun down(x: Float, y: Float) { pressed = true; host.invalidate() }
    override fun up(x: Float, y: Float, inside: Boolean) { pressed = false; if (inside) cmd(id); host.invalidate() }
    override fun cancel() { pressed = false }
    override fun step(dt: Float) { depth.step(if (pressed) 1f else 0f, dt) }

    override fun draw(c: Canvas, p: Paint, tp: Paint) {
        val d = depth.x.coerceIn(-0.2f, 1.2f)
        val on = litWhen(host)
        val h = r.height(); val w = r.width()
        p.style = Paint.Style.FILL; p.shader = null
        when (style) {
            ButtonStyle.FERRARI -> {
                // touche du pont : capuchon noir mat bombé dans un logement, légende blanche, course courte
                p.color = 0xFF020203.toInt(); c.drawRoundRect(r, h * 0.22f, h * 0.22f, p)
                val cap = RectF(r.left + w * 0.06f, r.top + h * 0.08f + d * h * 0.05f, r.right - w * 0.06f, r.bottom - h * 0.1f + d * h * 0.05f)
                p.shader = LinearGradient(0f, cap.top, 0f, cap.bottom, intArrayOf(0xFF34353A.toInt(), 0xFF16171A.toInt(), 0xFF0A0A0C.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(cap, h * 0.18f, h * 0.18f, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = h * 0.03f; p.color = Kit.withAlpha(0xFFFFFFFF.toInt(), 0.25f - d * 0.15f)
                c.drawLine(cap.left + h * 0.15f, cap.top + h * 0.04f, cap.right - h * 0.15f, cap.top + h * 0.04f, p); p.style = Paint.Style.FILL
                tp.typeface = Kit.condensedBold; tp.textSize = minOf(h * 0.32f, w * 0.8f / label.length.coerceAtLeast(2))
                tp.color = if (on) 0xFF36D46A.toInt() else 0xFFE8E8EA.toInt()
                Kit.textCentered(c, label, cap.centerX(), cap.centerY(), tp)
                if (on) { p.color = 0xFF36D46A.toInt(); c.drawRoundRect(RectF(cap.centerX() - w * 0.12f, cap.bottom - h * 0.16f, cap.centerX() + w * 0.12f, cap.bottom - h * 0.1f), h * 0.03f, h * 0.03f, p) }
            }
            ButtonStyle.LAMBO, ButtonStyle.KEYCAP, ButtonStyle.ROUND, ButtonStyle.DRIVELOGIC -> {
                val rr = if (style == ButtonStyle.ROUND) h * 0.5f else h * 0.16f
                p.color = 0xFF040405.toInt(); c.drawRoundRect(RectF(r.left - h * 0.03f, r.top - h * 0.03f, r.right + h * 0.03f, r.bottom + h * 0.04f), rr, rr, p)
                val cap = RectF(r.left, r.top + d * h * 0.06f, r.right, r.bottom - h * 0.05f + d * h * 0.06f)
                if (d < 0.5f) { p.color = 0x80000000.toInt(); c.drawRoundRect(RectF(cap.left, cap.top + h * 0.08f, cap.right, cap.bottom + h * 0.06f), rr, rr, p) }
                p.shader = Materials.shader(Materials.Kind.PLASTIC_GRAIN, w / 900f, 0f, if (style == ButtonStyle.LAMBO) 0xFF202126.toInt() else 0xFF2A2B30.toInt())
                c.drawRoundRect(cap, rr, rr, p)
                p.shader = LinearGradient(0f, cap.top, 0f, cap.bottom, intArrayOf(0x38FFFFFF, 0x00000000, 0x60000000), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(cap, rr, rr, p); p.shader = null
                if (style == ButtonStyle.LAMBO) {   // chanfreins en losange
                    p.style = Paint.Style.STROKE; p.strokeWidth = h * 0.025f; p.color = 0x50FFFFFF
                    c.drawLine(cap.left + h * 0.2f, cap.top + h * 0.05f, cap.left + h * 0.05f, cap.centerY(), p)
                    c.drawLine(cap.right - h * 0.2f, cap.top + h * 0.05f, cap.right - h * 0.05f, cap.centerY(), p); p.style = Paint.Style.FILL
                }
                tp.typeface = Kit.condensedBold
                tp.textSize = minOf(h * 0.36f, w * 0.9f / label.length.coerceAtLeast(2))
                tp.color = if (on) AMBER else 0xFFC9CBD1.toInt()
                if (style == ButtonStyle.DRIVELOGIC) {
                    // touche Drivelogic : rangée de barres qui s'allument selon le programme (1 à n)
                    Kit.textCentered(c, label, cap.centerX(), cap.top + cap.height() * 0.34f, tp)
                    val n = host.modeCount; val sel = host.mode
                    val bw = cap.width() * 0.7f / n
                    for (i in 0 until n) {
                        val bx = cap.left + cap.width() * 0.15f + i * bw
                        p.color = if (i <= sel) 0xFFFF8A2A.toInt() else 0xFF3A3B40.toInt()
                        val bh = cap.height() * (0.1f + 0.2f * i / (n - 1).coerceAtLeast(1))
                        c.drawRect(bx + bw * 0.15f, cap.top + cap.height() * 0.82f - bh, bx + bw * 0.85f, cap.top + cap.height() * 0.82f, p)
                    }
                } else Kit.textCentered(c, label, cap.centerX(), cap.centerY(), tp)
                if (on && style != ButtonStyle.DRIVELOGIC) { p.color = AMBER; c.drawCircle(cap.right - h * 0.18f, cap.top + h * 0.2f, h * 0.06f, p) }
            }
        }
    }
}

/** Pont en carbone Ferrari : arche qui porte les touches (dessiné sous elles). */
class BridgePart(r: RectF) : SelPart(r) {
    private var carbon: BitmapShader? = null
    override fun hit(x: Float, y: Float) = false
    override fun draw(c: Canvas, p: Paint, tp: Paint) {
        if (carbon == null) carbon = Materials.shader(Materials.Kind.WOVEN_CARBON, r.width() / 1400f, 45f)
        val path = Path().apply {
            moveTo(r.left, r.bottom); lineTo(r.left + r.width() * 0.04f, r.top + r.height() * 0.2f)
            quadTo(r.centerX(), r.top - r.height() * 0.12f, r.right - r.width() * 0.04f, r.top + r.height() * 0.2f)
            lineTo(r.right, r.bottom); close()
        }
        p.style = Paint.Style.FILL; p.shader = carbon; c.drawPath(path, p)
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0x50FFFFFF, 0x00000000, 0x90000000.toInt()), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = r.width() * 0.01f; p.color = 0x60FFFFFF; c.drawPath(path, p); p.style = Paint.Style.FILL
    }
}

/**
 * Interrupteur à tirer vers le haut (marche arrière des Lamborghini, sélecteur R du LFA) : levier métallique dans
 * un étrier, monostable, il bascule quand on le tire puis revient sous son ressort.
 */
class PullTogglePart(r: RectF, val id: String, val label: String, private val litWhen: (ConsoleView) -> Boolean, private val guard: Boolean = true) : SelPart(r) {
    private val a = Spring(1500f, 0.35f)
    private var pulled = false
    override val animating get() = !a.settled(if (pulled) 1f else 0f)
    override fun down(x: Float, y: Float) { pulled = true; host.invalidate() }
    override fun up(x: Float, y: Float, inside: Boolean) { pulled = false; if (inside) cmd(id); host.invalidate() }
    override fun cancel() { pulled = false }
    override fun step(dt: Float) { a.step(if (pulled) 1f else 0f, dt) }
    override fun draw(c: Canvas, p: Paint, tp: Paint) {
        val h = r.height(); val w = r.width(); val cx = r.centerX(); val cy = r.centerY()
        p.style = Paint.Style.FILL
        p.color = 0xFF0C0C0E.toInt(); c.drawRoundRect(r, h * 0.12f, h * 0.12f, p)
        if (guard) {   // flasques de protection
            p.shader = LinearGradient(0f, r.top, 0f, r.bottom, 0xFF4A4B50.toInt(), 0xFF141416.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(cx - w * 0.3f, r.top + h * 0.1f, cx - w * 0.22f, r.bottom - h * 0.1f), w * 0.02f, w * 0.02f, p)
            c.drawRoundRect(RectF(cx + w * 0.22f, r.top + h * 0.1f, cx + w * 0.3f, r.bottom - h * 0.1f), w * 0.02f, w * 0.02f, p); p.shader = null
        }
        // levier « bat » chromé : il pivote autour de son axe horizontal ; vu de face, sa longueur apparente suit
        // cos(angle) — repos incliné vers le bas, tiré il passe vers le haut puis retombe sous son ressort
        val t = a.x.coerceIn(-0.15f, 1.15f)
        val ang = Math.toRadians((-35.0 + 205.0 * t)).toFloat()     // −35° (repos, vers le bas) → 170° (tiré)
        val L = h * 0.36f
        val tipY = cy + L * kotlin.math.cos(ang)
        val near = kotlin.math.sin(ang)        // > 0 : extrémité vers le conducteur (plus large, plus claire)
        val tw = w * (0.075f + 0.02f * near)
        // ombre du levier sur la platine
        p.color = 0x70000000; c.drawRoundRect(RectF(cx - tw + w * 0.02f, minOf(cy, tipY) + h * 0.04f, cx + tw + w * 0.02f, maxOf(cy, tipY) + h * 0.06f), tw, tw, p)
        // bague de pivot
        p.shader = RadialGradient(cx - w * 0.03f, cy - h * 0.03f, w * 0.13f, intArrayOf(0xFFF0F1F4.toInt(), 0xFF6A6C72.toInt(), 0xFF1A1B1E.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, w * 0.11f, p); p.shader = null
        p.color = 0xFF050506.toInt(); c.drawCircle(cx, cy, w * 0.06f, p)
        // tige et palette
        val lit = 0.55f + 0.45f * near.coerceIn(-1f, 1f)
        p.shader = LinearGradient(cx - tw, 0f, cx + tw, 0f, intArrayOf(Kit.mix(0xFF2A2B2F.toInt(), 0xFF8A8C92.toInt(), lit), Kit.mix(0xFF6A6C72.toInt(), 0xFFF6F7FA.toInt(), lit), Kit.mix(0xFF3A3B40.toInt(), 0xFFB0B2B8.toInt(), lit), 0xFF1A1B1E.toInt()), floatArrayOf(0f, 0.35f, 0.62f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(cx - tw * 0.55f, minOf(cy, tipY), cx + tw * 0.55f, maxOf(cy, tipY)), tw * 0.5f, tw * 0.5f, p)
        val bat = h * (0.06f + 0.03f * kotlin.math.abs(near))
        c.drawRoundRect(RectF(cx - tw * 1.25f, tipY - bat, cx + tw * 1.25f, tipY + bat), tw, tw, p); p.shader = null
        p.color = Kit.withAlpha(0xFFFFFFFF.toInt(), 0.5f * lit); c.drawRect(cx - tw * 0.9f, tipY - bat * 0.7f, cx - tw * 0.4f, tipY - bat * 0.5f, p)
        tp.typeface = Kit.condensedBold; tp.textSize = h * 0.24f
        val on = litWhen(host)
        tp.color = if (on) 0xFFFF6040.toInt() else 0xFFC9CBD1.toInt()
        if (on) tp.setShadowLayer(h * 0.08f, 0f, 0f, 0xA0FF6040.toInt())
        Kit.textCentered(c, label, r.left + w * 0.12f, cy, tp); tp.clearShadowLayer()
    }
}

/** ANIMA (Huracán) : basculeur rouge monostable, vers le haut = mode suivant, vers le bas = mode précédent. */
class RockerPart(r: RectF, private val labels: List<String>) : SelPart(r) {
    private val a = Spring(1300f, 0.4f)
    private var dir = 0
    override val animating get() = !a.settled(dir.toFloat())
    override fun down(x: Float, y: Float) { dir = if (y < r.centerY()) 1 else -1; host.invalidate() }
    override fun up(x: Float, y: Float, inside: Boolean) { if (inside && dir != 0) cmd(if (dir > 0) "MODE+" else "MODE-"); dir = 0; host.invalidate() }
    override fun cancel() { dir = 0 }
    override fun step(dt: Float) { a.step(dir.toFloat(), dt) }
    override fun draw(c: Canvas, p: Paint, tp: Paint) {
        val h = r.height(); val w = r.width(); val cx = r.left + w * 0.3f; val cy = r.centerY()
        p.style = Paint.Style.FILL
        p.color = 0xFF050506.toInt(); c.drawRoundRect(RectF(cx - w * 0.14f, r.top + h * 0.05f, cx + w * 0.14f, r.bottom - h * 0.05f), w * 0.06f, w * 0.06f, p)
        val off = a.x * h * 0.16f
        val body = RectF(cx - w * 0.1f, cy - h * 0.28f - off, cx + w * 0.1f, cy + h * 0.28f - off)
        p.shader = LinearGradient(body.left, 0f, body.right, 0f, intArrayOf(0xFF7A0E08.toInt(), 0xFFE8392A.toInt(), 0xFFB01A10.toInt(), 0xFF4A0604.toInt()), floatArrayOf(0f, 0.35f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(body, w * 0.08f, w * 0.08f, p); p.shader = null
        p.color = 0x50FFFFFF; c.drawRect(body.left + w * 0.04f, body.top + h * 0.03f, body.right - w * 0.04f, body.top + h * 0.05f, p)
        tp.typeface = Kit.condensedBold
        val n = labels.size
        for (i in 0 until n) {
            val on = host.mode == i
            tp.textSize = h * 0.11f; tp.color = if (on) 0xFFFFB21A.toInt() else DIM
            if (on) tp.setShadowLayer(h * 0.04f, 0f, 0f, 0xA0FFB21A.toInt())
            val ly = r.bottom - h * 0.18f - (h * 0.64f) * i / (n - 1).coerceAtLeast(1)
            tp.textAlign = Paint.Align.LEFT; Kit.textCentered(c, labels[i], r.left + w * 0.5f, ly, tp); tp.clearShadowLayer(); tp.textAlign = Paint.Align.CENTER
        }
    }
}

// =====================================================================================================
//  Dispositions par véhicule
// =====================================================================================================

object SelectorLayouts {
    private fun frac(W: Float, H: Float, l: Float, t: Float, r: Float, b: Float) = RectF(W * l, H * t, W * r, H * b)

    /** Pièces de la console de [spec], ou null pour garder les touches génériques (aucun véhicule actuel). */
    fun build(spec: VehicleSpec, W: Float, H: Float): List<SelPart>? {
        val modes = spec.trans.modes
        val manualOn: (ConsoleView) -> Boolean = { it.manual }
        fun lever(t: Float, b: Float, style: KnobStyle, nodes: List<GateNode>, edges: List<Pair<String, String>>, chrome: Boolean = true, release: Boolean = false) =
            LeverPart(frac(W, H, 0.02f, t, 0.98f, b), spec, style, nodes, edges, chrome, release)
        fun prnd(lane: Float?, upFwd: Boolean, labels: String = "PRND", dLabel: String = "D"): Pair<List<GateNode>, List<Pair<String, String>>> {
            val ids = labels.map { it.toString() }
            val nodes = ArrayList<GateNode>(); val edges = ArrayList<Pair<String, String>>()
            ids.forEachIndexed { i, id -> nodes += GateNode(id, 0f, -1.1f + i * 0.75f * (4f / ids.size).coerceAtMost(1.35f), if (id == "D") dLabel else id, id) }
            for (i in 1 until ids.size) edges += ids[i - 1] to ids[i]
            if (lane != null) {
                val d = nodes.last()
                nodes += GateNode("M", lane, d.y, "M", "M+")
                nodes += GateNode("UP", lane, d.y + (if (upFwd) -0.55f else 0.55f), "+", "UP", stable = false, home = "M")
                nodes += GateNode("DOWN", lane, d.y + (if (upFwd) 0.55f else -0.55f), "−", "DOWN", stable = false, home = "M")
                edges += "D" to "M"; edges += "M" to "UP"; edges += "M" to "DOWN"
            }
            return nodes to edges
        }
        return when (spec.id) {
            "mercedes_c63_amg_w204" -> {
                // levier de console P-R-N-D (restylée 2012-2014) ; impulsions −/+ à gauche/droite de D (hyp. pour la MCT) ;
                // commande rotative C / S / S+ / M / RS documentée par le constructeur
                val (n, e) = prnd(null, true)
                val d = n.last()
                val nodes = n + listOf(GateNode("DOWN", -0.6f, d.y, "−", "DOWN", false, "D"), GateNode("UP", 0.6f, d.y, "+", "UP", false, "D"))
                listOf(lever(0.0f, 0.64f, KnobStyle.AMG, nodes, e + listOf("D" to "DOWN", "D" to "UP"), release = true),
                    RotaryPart(frac(W, H, 0.02f, 0.62f, 0.98f, 1f), modes, RotaryStyle.AMG))
            }
            "audi_rs3_8v" -> {
                // S tronic : P R N D/S, couloir tiptronic à droite (+ vers l'avant, hyp.), bouton de déverrouillage
                val (n, e) = prnd(0.62f, true, dLabel = "D/S")
                listOf(lever(0.0f, 0.74f, KnobStyle.AUDI, n, e, chrome = false, release = true),
                    ButtonPart(frac(W, H, 0.18f, 0.80f, 0.82f, 0.94f), "MODE+", "drive select", ButtonStyle.KEYCAP))
            }
            "porsche_911_gt3rs_992" -> {
                // levier PDK de la GT3 : couloir manuel, on tire vers soi pour monter, on pousse pour descendre
                val (n, e) = prnd(-0.62f, false)
                listOf(lever(0.0f, 0.66f, KnobStyle.PORSCHE_GT, n, e, chrome = false, release = false),
                    RotaryPart(frac(W, H, 0.02f, 0.64f, 0.98f, 1f), modes, RotaryStyle.PORSCHE))
            }
            "porsche_911_turbo_s_992" -> {
                // sélecteur à impulsions de la 992 : R et N vers l'avant, D vers l'arrière, retour au centre ; touche P
                val nodes = listOf(GateNode("HOME", 0f, 0f, "", null), GateNode("N", 0f, -0.5f, "", "N", false, "HOME"),
                    GateNode("R", 0f, -1.0f, "", "R", false, "HOME"), GateNode("D", 0f, 0.75f, "", "D", false, "HOME"))
                listOf(lever(0.0f, 0.52f, KnobStyle.PORSCHE_TOGGLE, nodes, listOf("HOME" to "N", "N" to "R", "HOME" to "D"), chrome = false),
                    ButtonPart(frac(W, H, 0.30f, 0.54f, 0.70f, 0.64f), "P", "P", ButtonStyle.ROUND) { it.selector == 'P' },
                    // commutateur de mode (au volant sur la voiture) : NORMAL, SPORT, SPORT+, WET ; Sport Response au centre
                    RotaryPart(frac(W, H, 0.02f, 0.66f, 0.98f, 1f), modes, RotaryStyle.PORSCHE, sportResponse = true))
            }
            "bmw_m5_e60" -> {
                // SMG III : levier monostable ; R et N à gauche, D/S à droite, − vers l'avant, + vers l'arrière (grille hyp.)
                val nodes = listOf(GateNode("HOME", 0f, 0f, "", null), GateNode("N", -0.6f, 0f, "N", "N", false, "HOME"),
                    GateNode("R", -0.6f, -0.7f, "R", "R", false, "HOME"), GateNode("D", 0.6f, 0f, "D/S", "D", false, "HOME"),
                    GateNode("DOWN", 0f, -0.7f, "−", "DOWN", false, "HOME"), GateNode("UP", 0f, 0.7f, "+", "UP", false, "HOME"))
                listOf(lever(0.0f, 0.66f, KnobStyle.BMW_SMG, nodes, listOf("HOME" to "N", "N" to "R", "HOME" to "D", "HOME" to "DOWN", "HOME" to "UP"), chrome = false),
                    ButtonPart(frac(W, H, 0.14f, 0.72f, 0.86f, 0.92f), "MODE+", "DRIVELOGIC", ButtonStyle.DRIVELOGIC))
            }
            "smart_fortwo_451" -> {
                // softouch : R - N - A/M, couloir + / − (hyp.)
                val (n, e) = prnd(0.6f, true, labels = "RND", dLabel = "A/M")
                listOf(lever(0.04f, 0.92f, KnobStyle.SMART, n, e, chrome = false))
            }
            "bugatti_chiron" -> {
                val (n, e) = prnd(-0.6f, true, labels = "RND")
                listOf(lever(0.0f, 0.64f, KnobStyle.CHIRON, n, e, chrome = true),
                    RotaryPart(frac(W, H, 0.02f, 0.62f, 0.98f, 1f), modes, RotaryStyle.CHIRON, "mode (hyp.)"))
            }
            "ferrari_458_speciale", "ferrari_812_superfast" -> listOf(
                // pont : LAUNCH, R, AUTO (documenté pour la 458) ; N = deux palettes tirées ; manettino au volant
                BridgePart(frac(W, H, 0.02f, 0.04f, 0.98f, 0.50f)),
                ButtonPart(frac(W, H, 0.10f, 0.16f, 0.90f, 0.25f), "LAUNCH", "LAUNCH", ButtonStyle.FERRARI) { it.launch > 0 },
                ButtonPart(frac(W, H, 0.10f, 0.26f, 0.90f, 0.35f), "R", "R", ButtonStyle.FERRARI) { it.selector == 'R' },
                ButtonPart(frac(W, H, 0.10f, 0.36f, 0.90f, 0.45f), "AM", "AUTO", ButtonStyle.FERRARI) { !it.manual && it.selector == 'D' },
                RotaryPart(frac(W, H, 0.02f, 0.54f, 0.98f, 1f), modes, RotaryStyle.MANETTINO))
            "lambo_huracan_performante" -> listOf(
                PullTogglePart(frac(W, H, 0.06f, 0.03f, 0.94f, 0.20f), "R", "R", { it.selector == 'R' }),
                ButtonPart(frac(W, H, 0.10f, 0.23f, 0.48f, 0.35f), "P", "P", ButtonStyle.LAMBO) { it.selector == 'P' },
                ButtonPart(frac(W, H, 0.52f, 0.23f, 0.90f, 0.35f), "AM", "M", ButtonStyle.LAMBO, manualOn),
                RockerPart(frac(W, H, 0.04f, 0.42f, 0.96f, 0.98f), modes))
            "lambo_aventador_ultimae" -> {
                val parts = arrayListOf<SelPart>(
                    PullTogglePart(frac(W, H, 0.06f, 0.03f, 0.94f, 0.20f), "R", "R", { it.selector == 'R' }),
                    ButtonPart(frac(W, H, 0.10f, 0.23f, 0.48f, 0.35f), "P", "P", ButtonStyle.LAMBO) { it.selector == 'P' },
                    ButtonPart(frac(W, H, 0.52f, 0.23f, 0.90f, 0.35f), "AM", "A/M", ButtonStyle.LAMBO, manualOn))
                // touches de mode STRADA / SPORT / CORSA / EGO, sélection directe
                modes.forEachIndexed { i, m ->
                    val col = i % 2; val row = i / 2
                    parts += ButtonPart(frac(W, H, 0.08f + col * 0.44f, 0.46f + row * 0.18f, 0.48f + col * 0.44f, 0.60f + row * 0.18f), "MODE=$i", m, ButtonStyle.LAMBO) { it.mode == i }
                }
                parts
            }
            "lexus_lfa" -> listOf(
                // sélecteur de marche arrière à tirer (N : deux palettes) ; sélecteur de mode rotatif (forme hyp.)
                PullTogglePart(frac(W, H, 0.06f, 0.02f, 0.94f, 0.19f), "R", "R", { it.selector == 'R' }, guard = false),
                ButtonPart(frac(W, H, 0.22f, 0.22f, 0.78f, 0.33f), "AM", "AUTO", ButtonStyle.ROUND) { !it.manual },
                // pavé de commande du volant, isolé : il commute l'affichage du combiné ; menu affiché, la bague
                // se déplace vers la droite (notice LFA, § combiné). Forme du pavé : hyp.
                ControlPadPart(frac(W, H, 0.16f, 0.36f, 0.84f, 0.60f), "MENU"),
                RotaryPart(frac(W, H, 0.06f, 0.62f, 0.94f, 1f), modes, RotaryStyle.LFA))
            else -> null
        }
    }
}


/**
 * Pavé de commande au volant (LFA), isolé du volant : quatre flèches en croix autour d'une touche centrale, dans
 * un entourage satiné. Chaque appui enfonce le secteur touché (course courte, retour par ressort) ; l'appui
 * transmet la commande d'affichage [id]. La forme exacte du pavé n'est pas vérifiée sur photo (hyp.).
 */
class ControlPadPart(r: RectF, val id: String) : SelPart(r) {
    private val depth = Spring(2600f, 0.5f)
    private var pressed = false; private var sector = 0   // 0 centre, 1 haut, 2 droite, 3 bas, 4 gauche
    override val animating get() = !depth.settled(if (pressed) 1f else 0f)
    private fun sectorAt(x: Float, y: Float): Int {
        val dx = x - r.centerX(); val dy = y - r.centerY(); val rad = minOf(r.width(), r.height()) / 2
        if (kotlin.math.hypot(dx, dy) < rad * 0.38f) return 0
        return if (abs(dx) > abs(dy)) (if (dx > 0) 2 else 4) else (if (dy > 0) 3 else 1)
    }
    override fun down(x: Float, y: Float) { pressed = true; sector = sectorAt(x, y); host.invalidate() }
    override fun up(x: Float, y: Float, inside: Boolean) { pressed = false; if (inside) cmd(id); host.invalidate() }
    override fun cancel() { pressed = false }
    override fun step(dt: Float) { depth.step(if (pressed) 1f else 0f, dt) }
    override fun draw(c: Canvas, p: Paint, tp: Paint) {
        val cx = r.centerX(); val cy = r.centerY(); val R = minOf(r.width(), r.height()) * 0.46f
        val d = depth.x.coerceIn(-0.2f, 1.2f)
        p.style = Paint.Style.FILL; p.shader = null
        // logement et entourage satiné
        p.color = 0xFF030304.toInt(); c.drawCircle(cx, cy + R * 0.04f, R * 1.04f, p)
        p.shader = android.graphics.SweepGradient(cx, cy, intArrayOf(0xFF8A8C92.toInt(), 0xFF3A3B40.toInt(), 0xFFB4B6BB.toInt(), 0xFF3A3B40.toInt(), 0xFF8A8C92.toInt()), null)
        c.drawCircle(cx, cy, R, p); p.shader = null
        // coussin noir
        p.shader = android.graphics.RadialGradient(cx - R * 0.2f, cy - R * 0.3f, R * 1.1f, 0xFF2A2B30.toInt(), 0xFF0A0A0C.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, R * 0.88f, p); p.shader = null
        // secteur enfoncé : ombre interne
        if (d > 0.02f) {
            p.color = Kit.withAlpha(0xFF000000.toInt(), 0.55f * d.coerceIn(0f, 1f))
            if (sector == 0) c.drawCircle(cx, cy, R * 0.34f, p)
            else { val a0 = when (sector) { 1 -> 225f; 2 -> 315f; 3 -> 45f; else -> 135f }
                c.drawArc(RectF(cx - R * 0.88f, cy - R * 0.88f, cx + R * 0.88f, cy + R * 0.88f), a0, 90f, true, p) }
        }
        // flèches gravées et touche centrale
        p.color = 0xFFB8BAC0.toInt()
        for (k in 0 until 4) {
            val a = Math.toRadians(-90.0 + 90.0 * k); val ax = cx + R * 0.62f * kotlin.math.cos(a).toFloat(); val ay = cy + R * 0.62f * kotlin.math.sin(a).toFloat()
            val path = android.graphics.Path(); val s1 = R * 0.12f
            val ca = kotlin.math.cos(a).toFloat(); val sa = kotlin.math.sin(a).toFloat()
            path.moveTo(ax + ca * s1, ay + sa * s1); path.lineTo(ax - sa * s1 - ca * s1 * 0.6f, ay + ca * s1 - sa * s1 * 0.6f); path.lineTo(ax + sa * s1 - ca * s1 * 0.6f, ay - ca * s1 - sa * s1 * 0.6f); path.close()
            c.drawPath(path, p)
        }
        p.shader = android.graphics.RadialGradient(cx - R * 0.1f, cy - R * 0.12f, R * 0.4f, 0xFF3C3D42.toInt(), 0xFF121214.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy + (if (sector == 0) d * R * 0.03f else 0f), R * 0.3f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.03f; p.color = 0x40FFFFFF
        c.drawArc(RectF(cx - R * 0.3f, cy - R * 0.3f, cx + R * 0.3f, cy + R * 0.3f), 200f, 140f, false, p); p.style = Paint.Style.FILL
    }
}
