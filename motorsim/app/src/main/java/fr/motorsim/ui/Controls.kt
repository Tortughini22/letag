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
import fr.motorsim.model.TransType
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.Kit

/** Palette au volant (gauche « − », droite « + »). */
class PaddleView(ctx: Context, private val spec: VehicleSpec, val right: Boolean, private val onPress: (Boolean) -> Unit) : View(ctx) {
    var pressed = false
        private set
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressed = true; onPress(true); invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { pressed = false; onPress(false); invalidate() }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        val off = if (pressed) W * 0.06f else 0f
        val d = if (right) -1f else 1f
        // longues palettes fixes en aluminium (Lamborghini) — forme effilée
        val path = Path().apply {
            val x0 = W * 0.15f + off * d; val x1 = W * 0.85f + off * d
            if (right) { moveTo(x0, H * 0.12f); lineTo(x1, 0f); lineTo(x1, H); lineTo(x0, H * 0.88f) }
            else { moveTo(x0, 0f); lineTo(x1, H * 0.12f); lineTo(x1, H * 0.88f); lineTo(x0, H) }
            close()
        }
        p.style = Paint.Style.FILL
        val k = if (pressed) 0.75f else 1f
        p.shader = LinearGradient(0f, 0f, W, H, intArrayOf(sh(0xFFE6E7EA.toInt(), k), sh(0xFF8E9198.toInt(), k), sh(0xFFD0D2D6.toInt(), k), sh(0xFF5F6268.toInt(), k)),
            floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p); p.shader = null
        // brossage
        p.color = 0x22FFFFFF; p.strokeWidth = 1f
        var y = 0f; while (y < H) { c.drawLine(0f, y, W, y, p); y += H / 90f }
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.03f; p.color = 0xFF2A2B2F.toInt(); c.drawPath(path, p)
        tp.typeface = Kit.condensedBold; tp.textSize = W * 0.42f; tp.color = 0xFF1A1B1E.toInt()
        Kit.textCentered(c, if (right) "+" else "−", W * 0.5f + off * d, H * 0.18f, tp)
        tp.textSize = W * 0.16f; tp.typeface = Kit.condensed; tp.color = 0xFF3A3B40.toInt()
        c.save(); c.rotate(-90f, W * 0.5f + off * d, H * 0.6f)
        Kit.textCentered(c, if (right) "UP" else "DOWN", W * 0.5f + off * d, H * 0.6f, tp)
        c.restore()
    }

    private fun sh(c: Int, k: Float) = Kit.mix(0xFF000000.toInt(), c, k)
}

/**
 * Commandes de console pour les boîtes pilotées : interrupteurs Lamborghini (R, P, A/M, modes)
 * ou sélecteur P-R-N-D (boîte automatique).
 */
class ConsoleView(ctx: Context, private val spec: VehicleSpec, private val onCmd: (String) -> Unit) : View(ctx) {
    class Btn(val id: String, val label: String, val r: RectF, val kind: Int)
    private val btns = ArrayList<Btn>()
    private var down: Btn? = null
    var selector = 'N'; var manual = false; var mode = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        btns.clear()
        val W = w.toFloat(); val H = h.toFloat()
        val ids = ArrayList<Pair<String, String>>()
        if (spec.trans.type == TransType.AUTO) { ids += "P" to "P"; ids += "R" to "R"; ids += "N" to "N"; ids += "D" to "D"; ids += "AM" to "M" }
        else { ids += "R" to "R"; ids += "P" to "P"; ids += "N" to "N"; ids += "AM" to "A/M" }
        if (spec.trans.modes.size > 1) ids += "MODE" to spec.trans.modes.joinToString("/") { it.take(1) }
        if (!spec.ui.shifter.str("style").startsWith("paddles")) { ids += "UP" to "+"; ids += "DOWN" to "−" }
        val n = ids.size
        val bh = H / (n + 0.3f)
        ids.forEachIndexed { i, (id, label) ->
            val top = H * 0.03f + i * bh * 1.02f
            btns += Btn(id, label, RectF(W * 0.12f, top, W * 0.88f, top + bh * 0.86f), if (id == "R" && spec.ui.shifter.str("style").startsWith("paddles")) 1 else 0)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { down = btns.firstOrNull { it.r.contains(e.x, e.y) }; invalidate() }
            MotionEvent.ACTION_UP -> { down?.let { if (it.r.contains(e.x, e.y)) onCmd(it.id) }; down = null; invalidate() }
            MotionEvent.ACTION_CANCEL -> { down = null; invalidate() }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat()
        p.style = Paint.Style.FILL; p.shader = LinearGradient(0f, 0f, W, 0f, 0xFF0E0E10.toInt(), 0xFF18181B.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(0f, 0f, W, height.toFloat()), W * 0.12f, W * 0.12f, p); p.shader = null
        for (b in btns) {
            val active = when (b.id) {
                "P", "R", "N", "D" -> selector == b.id[0]
                "AM" -> manual
                else -> false
            }
            val pressed = down === b
            val r = b.r
            if (b.kind == 1) {
                // interrupteur à bascule type aviation (marche arrière Lamborghini)
                p.color = 0xFF1A1B1E.toInt(); c.drawRoundRect(r, r.height() * 0.15f, r.height() * 0.15f, p)
                val bx = r.right - r.width() * 0.3f
                p.color = 0xFF2E2F34.toInt(); c.drawRoundRect(RectF(bx - r.height() * 0.22f, r.top + r.height() * 0.12f, bx + r.height() * 0.22f, r.bottom - r.height() * 0.12f), r.height() * 0.08f, r.height() * 0.08f, p)
                val up = pressed || active
                p.shader = LinearGradient(bx - r.height() * 0.1f, 0f, bx + r.height() * 0.1f, 0f, 0xFFE5E6EA.toInt(), 0xFF6A6C72.toInt(), Shader.TileMode.CLAMP)
                val ly0 = if (up) r.top + r.height() * 0.1f else r.centerY() - r.height() * 0.05f
                val ly1 = if (up) r.centerY() + r.height() * 0.05f else r.bottom - r.height() * 0.1f
                c.drawRoundRect(RectF(bx - r.height() * 0.09f, ly0, bx + r.height() * 0.09f, ly1), r.height() * 0.09f, r.height() * 0.09f, p)
                p.shader = null
            } else {
                p.shader = LinearGradient(r.left, r.top, r.left, r.bottom, if (pressed) 0xFF1A1A1D.toInt() else 0xFF2E2F34.toInt(), 0xFF111113.toInt(), Shader.TileMode.CLAMP)
                c.drawRoundRect(r, r.height() * 0.18f, r.height() * 0.18f, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.015f; p.color = 0xFF3C3D43.toInt()
                c.drawRoundRect(r, r.height() * 0.18f, r.height() * 0.18f, p); p.style = Paint.Style.FILL
            }
            tp.typeface = Kit.condensedBold; tp.textSize = minOf(r.height() * 0.42f, r.width() * (if (b.id == "MODE") 0.16f else 0.3f))
            tp.color = if (active) (if (b.id == "R") 0xFFFF6040.toInt() else 0xFFFFB000.toInt()) else 0xFFC9CBD1.toInt()
            val label = if (b.id == "MODE") spec.trans.modes[mode.coerceIn(0, spec.trans.modes.size - 1)] else b.label
            if (b.kind == 1) Kit.textCentered(c, label, r.left + r.width() * 0.18f, r.centerY(), tp)
            else Kit.textCentered(c, label, r.centerX(), r.centerY(), tp)
            if (active && b.kind == 0) { p.color = 0xFFFFB000.toInt(); c.drawCircle(r.right - r.height() * 0.2f, r.top + r.height() * 0.2f, r.height() * 0.06f, p) }
        }
    }
}

/**
 * Contact : clé (barillet) ou bouton START/STOP, éventuellement sous un cache rouge basculant (Lamborghini).
 * Clé : appui = contact ; appui maintenu contact mis = démarreur ; appui moteur tournant = coupure.
 * Bouton : appui avec frein (et P/N) = démarrage automatique ; sans frein = contact seul.
 */
class IgnitionView(ctx: Context, private val spec: VehicleSpec, private val listener: Listener) : View(ctx), IgnitionControl {
    interface Listener { fun ignition(on: Boolean); fun starter(on: Boolean); fun startStop() ; fun isOn(): Boolean; fun isRunning(): Boolean }
    private val kind = spec.ui.ignition
    private var flapOpen = kind != "flap"
    private var pressing = false
    private var keyAngle = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressing = true
                when (kind) {
                    "key" -> {
                        if (!listener.isOn()) listener.ignition(true)
                        else if (listener.isRunning()) { listener.ignition(false) }
                        else listener.starter(true)
                    }
                    "flap" -> if (!flapOpen) { flapOpen = true; pressing = false } else listener.startStop()
                    else -> listener.startStop()
                }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (kind == "key") listener.starter(false)
                pressing = false; invalidate()
            }
        }
        return true
    }

    override fun refresh(on: Boolean, cranking: Boolean) {
        val target = if (!on) 0f else if (cranking && kind == "key") 95f else 60f
        if (target != keyAngle) { keyAngle += (target - keyAngle) * 0.35f; if (kotlin.math.abs(target - keyAngle) < 0.5f) keyAngle = target; invalidate() }
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        val cx = W / 2; val cy = H / 2; val r = minOf(W, H) * 0.36f
        when (kind) {
            "key" -> {
                // barillet chromé + clé
                p.style = Paint.Style.FILL; p.color = 0xFF0C0C0E.toInt(); c.drawCircle(cx, cy, r * 1.15f, p)
                Kit.metalRing(c, cx, cy, r, r * 0.16f)
                tp.textSize = r * 0.2f; tp.typeface = Kit.condensedBold; tp.color = 0xFF8A8C92.toInt()
                for ((lbl, a) in listOf("0" to -90f, "I" to -30f, "II" to 5f)) Kit.textCentered(c, lbl, Kit.px(cx, r * 1.38f, a - 0f), Kit.py(cy, r * 1.38f, a), tp)
                c.save(); c.rotate(keyAngle, cx, cy)
                p.shader = LinearGradient(cx - r, cy, cx + r, cy, 0xFFC8CACF.toInt(), 0xFF6C6F75.toInt(), Shader.TileMode.CLAMP)
                c.drawRoundRect(RectF(cx - r * 0.12f, cy - r * 0.75f, cx + r * 0.12f, cy + r * 0.2f), r * 0.05f, r * 0.05f, p); p.shader = null
                p.color = 0xFF151517.toInt()
                c.drawRoundRect(RectF(cx - r * 0.5f, cy - r * 1.35f, cx + r * 0.5f, cy - r * 0.6f), r * 0.25f, r * 0.25f, p)
                tp.textSize = r * 0.22f; tp.color = 0xFF5A5C62.toInt(); tp.typeface = Kit.condensedBold
                val logo = spec.ui.shifter.str("keyLogo", spec.brand.take(2).uppercase())
                tp.textSize = r * (if (logo.length > 3) 0.13f else 0.22f)
                Kit.textCentered(c, logo, cx, cy - r * 0.98f, tp)
                c.restore()
            }
            else -> {
                // bouton START/STOP (sous un cache rouge pour Lamborghini)
                p.style = Paint.Style.FILL; p.color = 0xFF0B0B0D.toInt(); c.drawRoundRect(RectF(cx - r * 1.25f, cy - r * 1.25f, cx + r * 1.25f, cy + r * 1.25f), r * 0.3f, r * 0.3f, p)
                val running = listener.isRunning()
                p.shader = RadialGradient(cx, cy - r * 0.3f, r * 1.2f, if (pressing) 0xFF2A2A2E.toInt() else 0xFF3A3B40.toInt(), 0xFF0E0E10.toInt(), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, r * 0.82f, p); p.shader = null
                Kit.metalRing(c, cx, cy, r * 0.85f, r * 0.08f)
                tp.typeface = Kit.condensedBold; tp.textSize = r * 0.3f; tp.color = if (running) 0xFFFF5040.toInt() else if (listener.isOn()) 0xFFFFB000.toInt() else 0xFFE6E6E6.toInt()
                Kit.textCentered(c, "START", cx, cy - r * 0.12f, tp)
                tp.textSize = r * 0.18f; Kit.textCentered(c, "ENGINE", cx, cy + r * 0.2f, tp)
                if (kind == "flap") {
                    // cache rouge relevé ou fermé
                    p.shader = LinearGradient(cx, cy - r, cx, cy + r, 0xFFE8251C.toInt(), 0xFF8C0E08.toInt(), Shader.TileMode.CLAMP)
                    if (!flapOpen) c.drawRoundRect(RectF(cx - r * 1.05f, cy - r * 1.05f, cx + r * 1.05f, cy + r * 1.05f), r * 0.2f, r * 0.2f, p)
                    else c.drawRoundRect(RectF(cx - r * 1.05f, cy - r * 1.32f, cx + r * 1.05f, cy - r * 1.02f), r * 0.1f, r * 0.1f, p)
                    p.shader = null
                    if (!flapOpen) { tp.textSize = r * 0.22f; tp.color = 0xFFFFE0DA.toInt(); Kit.textCentered(c, "▲", cx, cy, tp) }
                }
            }
        }
    }
}

/** Frein à main : levier mécanique (cliquet) ou frein de parking électrique. */
class HandbrakeView(ctx: Context, private val spec: VehicleSpec, private val onToggle: (Boolean) -> Unit) : View(ctx) {
    var engaged = true
        set(v) { field = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) { engaged = !engaged; onToggle(engaged) }
        return true
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        if (spec.ui.handbrake == "epb") {
            val r = RectF(W * 0.2f, H * 0.2f, W * 0.8f, H * 0.8f)
            p.style = Paint.Style.FILL; p.shader = LinearGradient(0f, r.top, 0f, r.bottom, 0xFF2C2D32.toInt(), 0xFF101012.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(r, H * 0.1f, H * 0.1f, p); p.shader = null
            fr.motorsim.ui.cluster.Icons.draw(c, fr.motorsim.ui.cluster.Icons.K.PARK, r.centerX(), r.centerY() - H * 0.04f, minOf(r.width(), r.height()) * 0.55f,
                if (engaged) 0xFFFF3B2A.toInt() else 0xFFB8BAC0.toInt())
            return
        }
        // levier vu de côté (articulé à droite) : relevé = serré
        val pivotX = W * 0.82f; val pivotY = H * 0.72f
        p.style = Paint.Style.FILL; p.color = 0xFF141416.toInt()
        c.drawRoundRect(RectF(W * 0.08f, H * 0.78f, W * 0.95f, H * 0.95f), H * 0.05f, H * 0.05f, p)
        c.save()
        c.rotate(if (engaged) -22f else -4f, pivotX, pivotY)
        p.shader = LinearGradient(0f, pivotY - H * 0.09f, 0f, pivotY + H * 0.09f, 0xFF34343A.toInt(), 0xFF0A0A0B.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(W * 0.12f, pivotY - H * 0.08f, pivotX + W * 0.06f, pivotY + H * 0.08f), H * 0.08f, H * 0.08f, p)
        p.shader = null; p.color = 0xFF6A6C72.toInt()
        c.drawCircle(W * 0.17f, pivotY, H * 0.045f, p)
        c.restore()
        tp.textSize = H * 0.12f; tp.typeface = Kit.condensed; tp.color = if (engaged) 0xFFFF5A4A.toInt() else 0xFF66686E.toInt()
        Kit.textCentered(c, if (engaged) "SERRÉ" else "DESSERRÉ", W * 0.5f, H * 0.18f, tp)
    }
}
