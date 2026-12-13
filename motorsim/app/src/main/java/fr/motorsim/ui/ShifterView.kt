package fr.motorsim.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import fr.motorsim.model.GatePos
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.Kit
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sign

/**
 * Levier de vitesses manuel déplaçable au doigt, contraint à la grille en H du véhicule
 * (rapports, point mort, marche arrière, dogleg, verrouillage de marche arrière).
 * Le rapport ne s'engage que si la mécanique l'accepte (embrayage, synchros) : sinon ça craque
 * et le levier est repoussé.
 */
class ShifterView(ctx: Context, private val spec: VehicleSpec, private val tryGear: (Int) -> Boolean) : View(ctx) {
    private val gates: List<GatePos> = spec.trans.gates
    private val minCol = gates.minOf { it.x }
    private val maxCol = gates.maxOf { it.x }
    private val restCol: Int = gates.firstOrNull { it.gear == 3 }?.x ?: ((minCol + maxCol) / 2)
    private val style = spec.ui.shifter.str("style", "generic")

    private var gx = restCol.toFloat()
    private var gy = 0f
    var engaged = 0
        private set
    private var dragging = false
    private var blocked = false
    private var pointer = -1
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    private val cols get() = (maxCol - minCol).coerceAtLeast(1)
    private fun colX(col: Float) = width * 0.5f + (col - (minCol + maxCol) / 2f) * colSpacing()
    private fun colSpacing() = minOf(width * 0.78f / cols, height * 0.32f)
    private fun rowY(y: Float) = height * 0.5f + y * height * 0.3f
    private fun toCol(x: Float) = (x - width * 0.5f) / colSpacing() + (minCol + maxCol) / 2f
    private fun toRow(y: Float) = (y - height * 0.5f) / (height * 0.3f)

    private fun gateAt(col: Int, dir: Int): GatePos? = gates.firstOrNull { it.x == col && it.y == dir }

    /** Synchronise la position du levier si la mécanique change de rapport d'elle-même. */
    fun syncGear(g: Int) {
        if (dragging || g == engaged) return
        if (g == 0) { engaged = 0; gy = 0f; invalidate() }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val kx = colX(gx); val ky = rowY(gy)
                if (hypot(e.x - kx, e.y - ky) < width * 0.3f) { dragging = true; pointer = e.getPointerId(0); parent?.requestDisallowInterceptTouchEvent(true) }
            }
            MotionEvent.ACTION_MOVE -> if (dragging) {
                val i = e.findPointerIndex(pointer); if (i >= 0) move(toCol(e.getX(i)), toRow(e.getY(i)))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false; blocked = false
                if (engaged == 0) { gy = 0f; gx = restCol.toFloat() }
                invalidate()
            }
        }
        return true
    }

    private fun move(fx: Float, fy: Float) {
        val onRail = abs(gy) < 0.12f
        if (onRail) {
            gx = fx.coerceIn(minCol.toFloat(), maxCol.toFloat())
            val near = Math.round(gx)
            val dir = sign(fy).toInt()
            if (abs(gx - near) < 0.22f && abs(fy) > 0.12f && gateAt(near, dir) != null) {
                gx = near.toFloat(); gy = fy.coerceIn(-1f, 1f)
            } else gy = 0f
        } else {
            val col = Math.round(gx); val dir = sign(gy).toInt()
            gx = col.toFloat()
            gy = if (dir < 0) fy.coerceIn(-1f, 0f) else fy.coerceIn(0f, 1f)
            if (blocked) gy = if (dir < 0) gy.coerceAtLeast(-0.55f) else gy.coerceAtMost(0.55f)
            if (abs(gy) < 0.45f) blocked = false
            val gate = gateAt(col, dir)
            if (engaged == 0 && abs(gy) > 0.82f && gate != null && !blocked) {
                if (tryGear(gate.gear)) { engaged = gate.gear; gy = dir.toFloat() }
                else { blocked = true; gy = dir * 0.5f }
            } else if (engaged != 0 && abs(gy) < 0.7f) {
                engaged = 0; tryGear(0)
            }
            if (engaged != 0) gy = if (abs(gy) > 0.85f) dir.toFloat() else gy
        }
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        // console centrale
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, 0f, H, 0xFF141416.toInt(), 0xFF070708.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(W * 0.04f, H * 0.03f, W * 0.96f, H * 0.97f), W * 0.08f, W * 0.08f, p); p.shader = null

        val gated = style == "gated"
        // grille : gravée (soufflet) ou plaque ajourée chromée (boîte à grille)
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        val slotW = if (gated) W * 0.09f else W * 0.018f
        if (gated) {
            p.strokeWidth = slotW * 1.5f; p.color = 0xFFB9BCC2.toInt()
            drawGrid(c); p.strokeWidth = slotW; p.color = 0xFF050506.toInt(); drawGrid(c)
        } else {
            p.strokeWidth = slotW; p.color = 0xFF2A2B30.toInt(); drawGrid(c)
        }
        // repères des rapports
        tp.typeface = Kit.condensedBold; tp.textSize = colSpacing() * 0.32f
        for (g in gates) {
            val x = colX(g.x.toFloat()); val y = rowY(g.y * 1.28f)
            tp.color = if (g.gear == engaged && engaged != 0) 0xFFFFFFFF.toInt() else 0xFF6C6E75.toInt()
            Kit.textCentered(c, if (g.gear < 0) "R" else "${g.gear}", x, y, tp)
        }
        if (spec.trans.reverseLockout != "none") {
            tp.textSize = colSpacing() * 0.14f; tp.typeface = Kit.condensed; tp.color = 0xFF55575C.toInt()
            Kit.textCentered(c, if (spec.trans.reverseLockout == "lift") "R : bague à soulever" else "R : levier à enfoncer", W / 2, H * 0.94f, tp)
        }

        // soufflet en cuir (sauf grille ouverte)
        val kx = colX(gx); val ky = rowY(gy)
        if (!gated) {
            // soufflet en cuir : cône sombre entre l'ouverture de console et le pommeau, plis rayonnants
            val bx = W / 2; val by = H / 2; val br = minOf(W, H) * 0.36f
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(kx, ky, br * 1.3f, intArrayOf(0xFF26262A.toInt(), 0xFF141416.toInt(), 0xFF09090A.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(bx, by, br, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.008f
            for (k in 0 until 16) {
                val a = Kit.rad(k * 22.5f + 11f)
                val ex = bx + br * 0.97f * kotlin.math.cos(a); val ey = by + br * 0.97f * kotlin.math.sin(a)
                p.color = if (k % 2 == 0) 0xFF050506.toInt() else 0xFF2C2C30.toInt()
                c.drawLine(kx + (ex - kx) * 0.35f, ky + (ey - ky) * 0.35f, ex, ey, p)
            }
            p.strokeWidth = W * 0.012f; p.color = 0xFF1E1E22.toInt(); c.drawCircle(bx, by, br, p)
        }
        drawKnob(c, kx, ky, W)
    }

    private fun drawGrid(c: Canvas) {
        c.drawLine(colX(minCol.toFloat()), rowY(0f), colX(maxCol.toFloat()), rowY(0f), p)
        for (g in gates) c.drawLine(colX(g.x.toFloat()), rowY(0f), colX(g.x.toFloat()), rowY(g.y.toFloat()), p)
    }

    private fun drawKnob(c: Canvas, x: Float, y: Float, W: Float) {
        val r = W * 0.15f
        p.style = Paint.Style.FILL; p.shader = null
        p.color = 0x88000000.toInt(); c.drawCircle(x + r * 0.15f, y + r * 0.2f, r * 1.05f, p)
        when (style) {
            "peugeot208" -> {
                // pommeau noir avec jonc chromé
                p.shader = RadialGradient(x - r * 0.3f, y - r * 0.3f, r * 1.4f, 0xFF3A3A3E.toInt(), 0xFF0A0A0B.toInt(), Shader.TileMode.CLAMP)
                c.drawCircle(x, y, r, p); p.shader = null
                Kit.metalRing(c, x, y, r * 0.98f, r * 0.12f)
                drawPattern(c, x, y, r * 0.55f, 0xFFDADDE2.toInt())
            }
            "wood" -> {
                // pommeau bois (Porsche Carrera GT : boule en balsa/frêne)
                p.shader = RadialGradient(x - r * 0.3f, y - r * 0.3f, r * 1.3f, intArrayOf(0xFFE2C08A.toInt(), 0xFFB98A50.toInt(), 0xFF6E4A22.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(x, y, r, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.03f; p.color = 0x55402A10
                for (k in 1..4) c.drawArc(RectF(x - r * k / 4.5f, y - r * k / 3.5f, x + r * k / 4.5f, y + r * k / 3.5f), 0f, 360f, false, p)
                p.style = Paint.Style.FILL
            }
            "gated", "alu_ball" -> {
                // pommeau sphérique aluminium sur tige chromée
                p.shader = RadialGradient(x - r * 0.35f, y - r * 0.35f, r * 1.3f, intArrayOf(0xFFF6F6F8.toInt(), 0xFF9A9DA4.toInt(), 0xFF3A3C40.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(x, y, r * 0.9f, p); p.shader = null
                drawPattern(c, x, y, r * 0.5f, 0xFF202226.toInt())
            }
            else -> {
                // VW Golf IV : pommeau noir, schéma de grille gravé sur le dessus
                p.shader = RadialGradient(x - r * 0.3f, y - r * 0.35f, r * 1.4f, 0xFF333338.toInt(), 0xFF09090A.toInt(), Shader.TileMode.CLAMP)
                c.drawCircle(x, y, r, p); p.shader = null
                drawPattern(c, x, y, r * 0.55f, 0xFFBFC2C8.toInt())
            }
        }
    }

    /** Schéma de grille sur le pommeau. */
    private fun drawPattern(c: Canvas, x: Float, y: Float, s: Float, col: Int) {
        val sp = s * 2f / (cols + 0.5f)
        fun gxp(cx: Int) = x + (cx - (minCol + maxCol) / 2f) * sp
        p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.06f; p.color = col
        c.drawLine(gxp(minCol), y, gxp(maxCol), y, p)
        for (g in gates) c.drawLine(gxp(g.x), y, gxp(g.x), y + g.y * s * 0.55f, p)
        tp.textSize = s * 0.32f; tp.color = col; tp.typeface = Kit.condensedBold
        for (g in gates) Kit.textCentered(c, if (g.gear < 0) "R" else "${g.gear}", gxp(g.x), y + g.y * s * 0.8f, tp)
        p.style = Paint.Style.FILL
    }
}
