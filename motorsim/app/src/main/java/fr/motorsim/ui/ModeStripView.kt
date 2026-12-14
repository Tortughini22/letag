package fr.motorsim.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import fr.motorsim.sim.ModeState
import fr.motorsim.ui.cluster.Kit

/**
 * Commandes de mode secondaires (bouton POWER, DSC/ESP/PSM, sélecteur de vitesse de passage, EGO…),
 * groupées dans le bandeau supérieur. Appui court = position suivante ; appui maintenu ≈0,9 s = appui long
 * (DSC OFF, ESP OFF…), avec une jauge de maintien comme retour visuel.
 */
class ModeStripView(ctx: Context, private val modes: ModeState, private val includeMain: Boolean,
                    private val speed: () -> Float, private val onPress: (axis: Int, long: Boolean) -> Unit) : View(ctx) {
    private class B(val axis: Int, val r: RectF)
    private val btns = ArrayList<B>()
    private var down: B? = null
    private var downAt = 0L
    private var longFired = false
    private var version = -1
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Kit.condensedBold }
    private val longMs = 900L

    /** Axes affichés : visibles, et hors axe principal quand celui-ci a sa propre commande (console, clapet). */
    // les axes « key » (Speed Key Bugatti) et « own » (Sport Response) ont leur propre commande, hors de la bande
    private fun inStrip(i: Int) = if (i == modes.mainAxis) includeMain else modes.axes[i].control == "button"
    private fun axes() = modes.axes.indices.filter { inStrip(it) && modes.visible(it) }
    val isEmpty: Boolean get() = modes.axes.indices.none { inStrip(it) }

    private fun layout() {
        btns.clear()
        val list = axes()
        if (list.isEmpty() || width == 0) return
        val gap = height * 0.18f
        val w = ((width - gap * (list.size + 1)) / list.size).coerceAtMost(height * 4.2f)
        var x = gap
        for (a in list) { btns += B(a, RectF(x, height * 0.12f, x + w, height * 0.9f)); x += w + gap }
    }

    fun refresh() {
        if (modes.version != version) { version = modes.version; layout(); invalidate() }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { layout() }

    private val longCheck = Runnable {
        val b = down ?: return@Runnable
        if (!longFired && modes.axes[b.axis].list(modes.manual).any { it.longPress }) { longFired = true; onPress(b.axis, true); invalidate() }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                down = btns.firstOrNull { it.r.contains(e.x, e.y) } ?: return false
                downAt = System.currentTimeMillis(); longFired = false
                postDelayed(longCheck, longMs); postInvalidateOnAnimation()
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longCheck)
                down?.let { if (!longFired && it.r.contains(e.x, e.y)) onPress(it.axis, false) }
                down = null; invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(longCheck); down = null; invalidate() }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        if (btns.isEmpty()) layout()
        val now = System.currentTimeMillis()
        for (b in btns) {
            val r = b.r
            val ax = modes.axes[b.axis]
            val cur = modes.cur(b.axis)
            val def = if (modes.manual && ax.manualOptions != null) ax.defaultManualIdx else ax.defaultIdx
            val opt = modes.option(b.axis)
            val pressed = down === b
            val rr = r.height() * 0.28f
            // touche gainée : dégradé satiné, liseré clair en haut
            p.style = Paint.Style.FILL
            p.shader = LinearGradient(0f, r.top, 0f, r.bottom, if (pressed) 0xFF1A1B1F.toInt() else 0xFF2C2D33.toInt(), 0xFF111215.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(r, rr, rr, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = r.height() * 0.04f
            p.color = if (pressed) 0x30FFFFFF else 0x55FFFFFF; c.drawRoundRect(r, rr, rr, p); p.style = Paint.Style.FILL
            // voyant de la touche : ambre hors position par défaut, rouge pour une désactivation (OFF)
            val led = when { opt.longPress -> 0xFFFF4030.toInt(); cur != def -> 0xFFFFB000.toInt(); else -> 0xFF3A3B40.toInt() }
            p.color = led; c.drawCircle(r.left + r.height() * 0.34f, r.centerY(), r.height() * 0.11f, p)
            if (led != 0xFF3A3B40.toInt()) { p.color = Kit.withAlpha(led, 0.25f); c.drawCircle(r.left + r.height() * 0.34f, r.centerY(), r.height() * 0.22f, p) }
            val text = modes.titled(b.axis, speed())
            tp.textSize = r.height() * 0.42f
            val avail = r.width() - r.height() * 0.75f
            while (tp.measureText(text) > avail && tp.textSize > r.height() * 0.24f) tp.textSize *= 0.92f
            tp.color = if (cur != def || opt.longPress) 0xFFFFE2A8.toInt() else 0xFFC9CBD1.toInt()
            Kit.textCentered(c, text, r.left + r.height() * 0.55f + avail / 2f, r.centerY(), tp)
            // jauge d'appui long
            if (pressed && !longFired && ax.list(modes.manual).any { it.longPress }) {
                val k = ((now - downAt) / longMs.toFloat()).coerceIn(0f, 1f)
                p.color = 0xC0FF4030.toInt()
                c.drawRect(r.left + rr * 0.6f, r.bottom - r.height() * 0.1f, r.left + rr * 0.6f + (r.width() - rr * 1.2f) * k, r.bottom - r.height() * 0.04f, p)
                postInvalidateOnAnimation()
            }
        }
    }
}
