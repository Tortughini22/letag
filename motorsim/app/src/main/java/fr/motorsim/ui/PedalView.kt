package fr.motorsim.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import fr.motorsim.model.TransType
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.Kit

/**
 * Pédalier interactif, progressif (0 à 100 %) et multitouch : chaque doigt pilote la pédale
 * qu'il a touchée ; la position verticale du doigt sur le patin donne l'enfoncement.
 * L'apparence (forme, matière, motif antidérapant, articulation, espacement) dépend du véhicule.
 */
class PedalView(ctx: Context, private val spec: VehicleSpec, private val onChange: (Int, Float) -> Unit) : View(ctx) {

    enum class Mat { RUBBER, ALU, ALU_DRILLED }
    enum class Pattern { RIBS_H, RIBS_V, STUDS, HOLES, STRIPS, NONE }
    enum class Hinge { TOP, FLOOR }

    /** Description d'une pédale : x/w/h relatifs à la vue, y = position du haut du patin. */
    class Pedal(val role: Int, val x: Float, val y: Float, val w: Float, val h: Float, val mat: Mat, val pattern: Pattern,
                val hinge: Hinge, val taper: Float, val corner: Float, val label: String) { var value = 0f }

    companion object { const val CLUTCH = 0; const val BRAKE = 1; const val THROTTLE = 2 }

    val pedals: List<Pedal> = buildPedals()
    private val pointerPedal = HashMap<Int, Pedal>()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun buildPedals(): List<Pedal> {
        val manual = spec.trans.type == TransType.MANUAL
        return when (spec.ui.pedals.str("style", "generic")) {
            "golf4" -> listOf(
                // Golf IV : pédales suspendues, patins caoutchouc à nervures horizontales, accélérateur suspendu étroit
                Pedal(CLUTCH, 0.10f, 0.20f, 0.14f, 0.50f, Mat.RUBBER, Pattern.RIBS_H, Hinge.TOP, 0.06f, 0.12f, ""),
                Pedal(BRAKE, 0.40f, 0.22f, 0.16f, 0.48f, Mat.RUBBER, Pattern.RIBS_H, Hinge.TOP, 0.06f, 0.12f, ""),
                Pedal(THROTTLE, 0.72f, 0.08f, 0.10f, 0.80f, Mat.RUBBER, Pattern.RIBS_H, Hinge.TOP, 0.0f, 0.25f, ""))
            "peugeot208" -> listOf(
                // 208 : patins caoutchouc à bords arrondis, nervures verticales, accélérateur suspendu
                Pedal(CLUTCH, 0.10f, 0.22f, 0.15f, 0.46f, Mat.RUBBER, Pattern.RIBS_V, Hinge.TOP, 0.1f, 0.3f, ""),
                Pedal(BRAKE, 0.40f, 0.22f, 0.17f, 0.46f, Mat.RUBBER, Pattern.RIBS_V, Hinge.TOP, 0.1f, 0.3f, ""),
                Pedal(THROTTLE, 0.72f, 0.10f, 0.10f, 0.78f, Mat.RUBBER, Pattern.RIBS_V, Hinge.TOP, 0.0f, 0.35f, ""))
            "lambo" -> listOf(
                // Huracán : aluminium brossé avec bandes caoutchouc, large frein
                Pedal(BRAKE, 0.22f, 0.20f, 0.24f, 0.52f, Mat.ALU, Pattern.STRIPS, Hinge.TOP, 0.08f, 0.1f, ""),
                Pedal(THROTTLE, 0.62f, 0.08f, 0.13f, 0.82f, Mat.ALU, Pattern.STRIPS, Hinge.TOP, 0.0f, 0.15f, ""))
            "aventador" -> listOf(
                // Aventador : pédales articulées au plancher, aluminium avec plots caoutchouc
                Pedal(BRAKE, 0.22f, 0.24f, 0.25f, 0.62f, Mat.ALU_DRILLED, Pattern.STUDS, Hinge.FLOOR, 0.12f, 0.08f, ""),
                Pedal(THROTTLE, 0.62f, 0.10f, 0.15f, 0.82f, Mat.ALU_DRILLED, Pattern.STUDS, Hinge.FLOOR, 0.05f, 0.08f, ""))
            "alu" -> if (manual) listOf(
                Pedal(CLUTCH, 0.10f, 0.22f, 0.15f, 0.48f, Mat.ALU, Pattern.STUDS, Hinge.TOP, 0.05f, 0.15f, ""),
                Pedal(BRAKE, 0.40f, 0.22f, 0.17f, 0.48f, Mat.ALU, Pattern.STUDS, Hinge.TOP, 0.05f, 0.15f, ""),
                Pedal(THROTTLE, 0.72f, 0.10f, 0.11f, 0.78f, Mat.ALU, Pattern.STUDS, Hinge.TOP, 0f, 0.2f, ""))
            else listOf(
                Pedal(BRAKE, 0.24f, 0.22f, 0.22f, 0.5f, Mat.ALU, Pattern.STUDS, Hinge.TOP, 0.05f, 0.15f, ""),
                Pedal(THROTTLE, 0.62f, 0.10f, 0.12f, 0.78f, Mat.ALU, Pattern.STUDS, Hinge.TOP, 0f, 0.2f, ""))
            else -> if (manual) listOf(
                Pedal(CLUTCH, 0.10f, 0.22f, 0.15f, 0.48f, Mat.RUBBER, Pattern.RIBS_H, Hinge.TOP, 0.05f, 0.15f, ""),
                Pedal(BRAKE, 0.40f, 0.22f, 0.17f, 0.48f, Mat.RUBBER, Pattern.RIBS_H, Hinge.TOP, 0.05f, 0.15f, ""),
                Pedal(THROTTLE, 0.72f, 0.10f, 0.11f, 0.78f, Mat.RUBBER, Pattern.RIBS_H, Hinge.TOP, 0f, 0.2f, ""))
            else listOf(
                Pedal(BRAKE, 0.24f, 0.22f, 0.24f, 0.5f, Mat.RUBBER, Pattern.RIBS_H, Hinge.TOP, 0.05f, 0.15f, ""),
                Pedal(THROTTLE, 0.62f, 0.10f, 0.12f, 0.78f, Mat.RUBBER, Pattern.RIBS_H, Hinge.TOP, 0f, 0.2f, ""))
        }
    }

    /** Zone tactile élargie (ergonomie smartphone), plus large que le patin dessiné. */
    private fun hitRect(pd: Pedal): RectF {
        val W = width.toFloat(); val H = height.toFloat()
        val cx = (pd.x + pd.w / 2) * W
        val hw = maxOf(pd.w * W * 0.75f, W * 0.1f)
        return RectF(cx - hw, 0f, cx + hw, H)
    }

    private fun valueAt(pd: Pedal, y: Float): Float {
        val H = height.toFloat()
        val top = pd.y * H; val bot = (pd.y + pd.h) * H
        return ((y - top - (bot - top) * 0.08f) / ((bot - top) * 0.8f)).coerceIn(0f, 1f)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val x = e.getX(i); val y = e.getY(i)
                val pd = pedals.filter { hitRect(it).contains(x, y) && pointerPedal.values.none { o -> o === it } }
                    .minByOrNull { kotlin.math.abs((it.x + it.w / 2) * width - x) }
                if (pd != null) { pointerPedal[e.getPointerId(i)] = pd; set(pd, valueAt(pd, y)) }
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val pd = pointerPedal[e.getPointerId(i)] ?: continue
                set(pd, valueAt(pd, e.getY(i)))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                pointerPedal.remove(e.getPointerId(e.actionIndex))?.let { set(it, 0f) }
            }
            MotionEvent.ACTION_CANCEL -> { for (pd in pointerPedal.values) set(pd, 0f); pointerPedal.clear() }
        }
        return true
    }

    private fun set(pd: Pedal, v: Float) {
        if (pd.value == v) return
        pd.value = v
        onChange(pd.role, v)
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        // plancher / moquette
        p.shader = LinearGradient(0f, 0f, 0f, H, 0xFF0D0D0F.toInt(), 0xFF040405.toInt(), Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL
        c.drawRect(0f, 0f, W, H, p); p.shader = null
        for (pd in pedals) drawPedal(c, pd, W, H)
    }

    private fun drawPedal(c: Canvas, pd: Pedal, W: Float, H: Float) {
        val v = pd.value
        val x0 = pd.x * W; val w = pd.w * W
        val y0 = pd.y * H; val h = pd.h * H
        // course : le patin s'éloigne (descend, rétrécit, s'assombrit)
        val travel = v * H * 0.06f
        val squash = 1f - 0.16f * v
        val shrink = w * 0.05f * v
        val top = y0 + travel + if (pd.hinge == Hinge.FLOOR) h * (1 - squash) else 0f
        val bot = if (pd.hinge == Hinge.FLOOR) y0 + h else y0 + travel + h * squash
        val l = x0 + shrink; val r = x0 + w - shrink
        // bras de pédale
        p.style = Paint.Style.FILL
        if (pd.hinge == Hinge.TOP) {
            p.shader = LinearGradient(0f, 0f, 0f, top, 0xFF050506.toInt(), 0xFF2A2A2E.toInt(), Shader.TileMode.CLAMP)
            c.drawRect((l + r) / 2 - w * 0.06f, 0f, (l + r) / 2 + w * 0.06f, top + h * 0.1f, p)
        } else {
            p.shader = null; p.color = 0xFF1A1A1D.toInt()
            c.drawRoundRect(RectF(l + w * 0.2f, bot - h * 0.04f, r - w * 0.2f, bot + h * 0.04f), w * 0.05f, w * 0.05f, p)
        }
        // ombre portée
        p.shader = null; p.color = 0x66000000
        c.drawRoundRect(RectF(l + w * 0.04f, top + h * 0.03f, r + w * 0.04f, bot + h * 0.03f), w * pd.corner, w * pd.corner, p)
        // patin
        val t = pd.taper * w
        val path = Path()
        val cr = w * pd.corner
        path.addRoundRect(RectF(l, top, r, bot), cr, cr, Path.Direction.CW)
        if (t > 0f) {
            // patin trapézoïdal : plus large en bas
            path.reset()
            path.moveTo(l + t + cr * 0.3f, top); path.lineTo(r - t - cr * 0.3f, top)
            path.quadTo(r - t, top, r - t * 0.9f, top + cr)
            path.lineTo(r, bot - cr); path.quadTo(r, bot, r - cr, bot)
            path.lineTo(l + cr, bot); path.quadTo(l, bot, l, bot - cr)
            path.lineTo(l + t * 0.9f, top + cr); path.quadTo(l + t, top, l + t + cr * 0.3f, top); path.close()
        }
        val dark = 1f - 0.25f * v
        p.shader = when (pd.mat) {
            Mat.RUBBER -> LinearGradient(l, top, r, bot, intArrayOf(shade(0xFF45454B.toInt(), dark), shade(0xFF2A2A2F.toInt(), dark), shade(0xFF151518.toInt(), dark)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            Mat.ALU, Mat.ALU_DRILLED -> LinearGradient(l, top, r, bot,
                intArrayOf(shade(0xFFD9DBDF.toInt(), dark), shade(0xFF8C8F96.toInt(), dark), shade(0xFFC9CBD0.toInt(), dark), shade(0xFF6E7178.toInt(), dark)),
                floatArrayOf(0f, 0.4f, 0.7f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawPath(path, p); p.shader = null
        // motif antidérapant
        c.save(); c.clipPath(path)
        val pw = r - l; val ph = bot - top
        when (pd.pattern) {
            Pattern.RIBS_H -> {
                val n = (ph / (pw * 0.12f)).toInt().coerceIn(6, 30)
                for (i in 1 until n) {
                    val y = top + ph * i / n
                    p.color = shade(0xFF060607.toInt(), 1f); c.drawRect(l + pw * 0.1f, y - ph * 0.008f, r - pw * 0.1f, y + ph * 0.006f, p)
                    p.color = shade(0xFF505058.toInt(), dark); c.drawRect(l + pw * 0.1f, y + ph * 0.006f, r - pw * 0.1f, y + ph * 0.011f, p)
                }
            }
            Pattern.RIBS_V -> {
                val n = 7
                for (i in 1 until n) {
                    val x = l + pw * i / n
                    p.color = 0xFF060607.toInt(); c.drawRect(x - pw * 0.015f, top + ph * 0.08f, x + pw * 0.012f, bot - ph * 0.08f, p)
                    p.color = shade(0xFF3A3A40.toInt(), dark); c.drawRect(x + pw * 0.012f, top + ph * 0.08f, x + pw * 0.025f, bot - ph * 0.08f, p)
                }
            }
            Pattern.STRIPS -> {
                val n = 5
                for (i in 0 until n) {
                    val y = top + ph * (0.12f + 0.8f * i / n)
                    p.color = shade(0xFF141416.toInt(), dark)
                    c.drawRoundRect(RectF(l + pw * 0.12f, y, r - pw * 0.12f, y + ph * 0.07f), pw * 0.04f, pw * 0.04f, p)
                }
            }
            Pattern.STUDS -> {
                val cols = 3; val rows = (ph / pw * 3.2f).toInt().coerceIn(3, 12)
                for (i in 0 until cols) for (j in 0 until rows) {
                    val cx = l + pw * (0.25f + 0.25f * i); val cy = top + ph * (0.1f + 0.8f * j / (rows - 1).coerceAtLeast(1))
                    p.color = shade(0xFF111113.toInt(), dark); c.drawCircle(cx, cy, pw * 0.07f, p)
                    p.color = shade(0xFF34343A.toInt(), dark); c.drawCircle(cx - pw * 0.015f, cy - pw * 0.015f, pw * 0.03f, p)
                }
            }
            Pattern.HOLES -> {}
            Pattern.NONE -> {}
        }
        c.restore()
        // liseré / reflet
        p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.02f
        p.color = if (pd.mat == Mat.RUBBER) 0xFF5E5E66.toInt() else 0xFFF0F0F4.toInt()
        c.drawPath(path, p); p.style = Paint.Style.FILL
        // indicateur d'enfoncement (fonctionnel, discret)
        val gx = r + w * 0.1f
        p.color = 0xFF1C1C20.toInt(); c.drawRoundRect(RectF(gx, y0, gx + w * 0.04f, y0 + h), w * 0.02f, w * 0.02f, p)
        p.color = when (pd.role) { THROTTLE -> 0xFF39D353.toInt(); BRAKE -> 0xFFFF453A.toInt(); else -> 0xFF64A8FF.toInt() }
        c.drawRoundRect(RectF(gx, y0 + h * (1 - v), gx + w * 0.04f, y0 + h), w * 0.02f, w * 0.02f, p)
    }

    private fun shade(c: Int, k: Float) = Kit.mix(0xFF000000.toInt(), c, k)
}
