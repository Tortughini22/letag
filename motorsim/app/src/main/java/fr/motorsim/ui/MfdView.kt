package fr.motorsim.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import fr.motorsim.ui.cluster.ClusterState
import fr.motorsim.ui.cluster.Fonts
import fr.motorsim.ui.cluster.Kit
import kotlin.math.cos
import kotlin.math.sin

/**
 * Écran multifonction (MFD) de la Skyline GT-R R34, en haut de la console centrale sur la voiture.
 * Lectures documentées (Jalopnik, HotCars, GTR USA) : pression de suralimentation, température d'huile,
 * température d'eau, température d'admission, ouverture des gaz, accélération (G) ; tension sur certaines
 * versions, température d'échappement sur la V-Spec. Pages et graphisme : composition d'après ces listes ;
 * couleurs, typographie, ordre des pages et boutons sous l'écran sont des hypothèses (pas de photo exploitable).
 * Les valeurs non calculées par la simulation (admission, échappement, tension, G latéral) sont des estimations
 * dérivées du régime, de la charge et de la vitesse, signalées « estim. » à l'écran.
 */
class MfdView(ctx: Context, private val s: ClusterState) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var page = 0
    private var pageT = 1f
    private var last = 0L
    private var lastSpeed = 0f
    private var gLong = 0f
    private var oil = 20f
    private var exh = 20f
    private var bootT = 0f
    private var press = -1
    private val pages = listOf("BOOST · OIL · WATER", "TEMP · VOLT · THROTTLE", "G-FORCE")

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { press = if (e.x < width / 2f) 0 else 1; invalidate() }
            MotionEvent.ACTION_UP -> {
                if (s.ignition) { page = (page + (if (press == 0) pages.size - 1 else 1)) % pages.size; pageT = 0f }
                press = -1; invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { press = -1; invalidate() }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        val now = android.os.SystemClock.uptimeMillis(); val dt = if (last == 0L) 0.016f else ((now - last) / 1000f).coerceIn(0.001f, 0.05f); last = now
        // grandeurs dérivées (lissées comme le ferait l'affichage)
        val acc = ((s.speed - lastSpeed) / 3.6f / dt / 9.81f).coerceIn(-1.5f, 1.5f); lastSpeed = s.speed
        gLong += (acc - gLong) * (dt * 4f).coerceAtMost(1f)
        oil += ((s.coolant - 6f + s.throttle * 18f) - oil) * dt * 0.05f
        if (oil < 15f) oil = s.coolant
        val exhT = if (s.running) 250f + 600f * (s.rpm / 8000f) * (0.4f + 0.6f * s.throttle) else s.coolant
        exh += (exhT - exh) * dt * 0.6f
        bootT = if (s.ignition) bootT + dt else 0f
        pageT = (pageT + dt / 0.35f).coerceAtMost(1f)

        // ---- boîtier : plastique noir grainé, chanfrein éclairé en haut, vis aux coins, visière
        val box = RectF(W * 0.02f, H * 0.02f, W * 0.98f, H * 0.98f)
        p.color = 0; p.setShadowLayer(H * 0.05f, 0f, H * 0.03f, 0xC0000000.toInt()); c.drawRoundRect(box, H * 0.08f, H * 0.08f, p); p.clearShadowLayer()
        p.color = 0xFFFFFFFF.toInt()
        p.shader = fr.motorsim.ui.material.Materials.shader(fr.motorsim.ui.material.Materials.Kind.PLASTIC_GRAIN, W / 700f, 0f, 0xFF1C1C1F.toInt())
        c.drawRoundRect(box, H * 0.08f, H * 0.08f, p)
        p.shader = LinearGradient(0f, box.top, 0f, box.bottom, intArrayOf(0x30FFFFFF, 0x00000000, 0x60000000), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(box, H * 0.08f, H * 0.08f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.008f; p.color = 0x40FFFFFF
        c.drawLine(box.left + H * 0.08f, box.top + H * 0.006f, box.right - H * 0.08f, box.top + H * 0.006f, p); p.style = Paint.Style.FILL
        // écran
        val scr = RectF(box.left + W * 0.05f, box.top + H * 0.08f, box.right - W * 0.05f, box.bottom - H * 0.24f)
        p.color = 0xFF000000.toInt(); c.drawRoundRect(RectF(scr.left - H * 0.012f, scr.top - H * 0.012f, scr.right + H * 0.012f, scr.bottom + H * 0.012f), H * 0.03f, H * 0.03f, p)
        p.shader = LinearGradient(0f, scr.top, 0f, scr.bottom, 0xFF060A12.toInt(), 0xFF02040A.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(scr, p); p.shader = null
        // touches sous l'écran : ◀ et ▶ (hyp.)
        for (i in 0..1) {
            val bx = if (i == 0) W * 0.3f else W * 0.7f; val by = box.bottom - H * 0.115f
            val d = if (press == i) H * 0.01f else 0f
            val br = RectF(bx - W * 0.09f, by - H * 0.065f + d, bx + W * 0.09f, by + H * 0.065f + d)
            p.color = 0xFF050506.toInt(); c.drawRoundRect(RectF(br.left - H * 0.01f, br.top - H * 0.01f - d, br.right + H * 0.01f, br.bottom + H * 0.01f), H * 0.03f, H * 0.03f, p)
            p.shader = LinearGradient(0f, br.top, 0f, br.bottom, 0xFF38393E.toInt(), 0xFF141417.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(br, H * 0.025f, H * 0.025f, p); p.shader = null
            tp.typeface = Fonts.dinCondBold; tp.textSize = H * 0.08f; tp.color = if (s.ignition) 0xFFE0A040.toInt() else 0xFF6A6C72.toInt()
            Kit.textCentered(c, if (i == 0) "◀" else "▶", bx, br.centerY(), tp)
        }

        if (s.ignition) {
            c.save(); c.clipRect(scr)
            val a = (bootT / 0.4f).coerceIn(0f, 1f)
            if (bootT < 1.6f) boot(c, scr, a)
            else {
                val k = Kit.easeInOut(pageT)
                // changement de page : la nouvelle glisse depuis la droite (durée 0,35 s, hyp.)
                c.save(); c.translate((1f - k) * scr.width() * 0.25f, 0f)
                when (page) { 0 -> page0(c, scr, k); 1 -> page1(c, scr, k); else -> page2(c, scr, k) }
                c.restore()
                tp.typeface = Fonts.dinCond; tp.textSize = scr.height() * 0.07f; tp.color = 0xFF7A8CA8.toInt()
                c.drawText(pages[page], scr.centerX(), scr.top + scr.height() * 0.09f, tp)
                for (i in pages.indices) { p.color = if (i == page) 0xFFE0A040.toInt() else 0xFF2A3040.toInt(); c.drawCircle(scr.centerX() + (i - 1) * scr.height() * 0.06f, scr.bottom - scr.height() * 0.05f, scr.height() * 0.015f, p) }
            }
            c.restore()
        }
        // verre : reflet oblique et vignettage
        p.shader = LinearGradient(scr.left, scr.top, scr.left + scr.width() * 0.6f, scr.bottom, intArrayOf(0x22FFFFFF, 0x06FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(scr, p); p.shader = null
        if (s.ignition) postInvalidateOnAnimation()
    }

    private fun boot(c: Canvas, r: RectF, a: Float) {
        tp.typeface = Fonts.dinCondBold; tp.textSize = r.height() * 0.13f; tp.color = Kit.withAlpha(0xFFE8ECF4.toInt(), a)
        c.drawText("MULTI FUNCTION DISPLAY", r.centerX(), r.centerY(), tp)
        p.color = Kit.withAlpha(0xFFE0A040.toInt(), a); val w = r.width() * 0.5f * ((bootT - 0.2f) / 1.2f).coerceIn(0f, 1f)
        c.drawRect(r.centerX() - w, r.centerY() + r.height() * 0.08f, r.centerX() + w, r.centerY() + r.height() * 0.1f, p)
    }

    /** Cadran rond : graduations blanches, zone rouge, aiguille orange, valeur numérique en dessous. */
    private fun gauge(c: Canvas, cx: Float, cy: Float, R: Float, v: Float, lo: Float, hi: Float, red: Float, label: String, unit: String, fmt: String, a: Float, marks: List<String>) {
        fun ang(x: Float) = 135f + 270f * ((x - lo) / (hi - lo)).coerceIn(0f, 1f)
        p.shader = RadialGradient(cx, cy, R, 0xFF101828.toInt(), 0xFF04060C.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, R, p); p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = R * 0.03f; p.color = Kit.withAlpha(0xFF5A6A88.toInt(), a); c.drawCircle(cx, cy, R, p)
        p.strokeWidth = R * 0.08f; p.color = Kit.withAlpha(0xFFD02A20.toInt(), a)
        c.drawArc(RectF(cx - R * 0.86f, cy - R * 0.86f, cx + R * 0.86f, cy + R * 0.86f), ang(red), ang(hi) - ang(red), false, p)
        for (i in 0..20) {
            val x = lo + (hi - lo) * i / 20f; val major = i % 5 == 0; val aa = Kit.rad(ang(x))
            p.strokeWidth = R * (if (major) 0.04f else 0.02f); p.color = Kit.withAlpha(0xFFE8ECF4.toInt(), a)
            val r0 = R * (if (major) 0.72f else 0.8f)
            c.drawLine(cx + r0 * cos(aa), cy + r0 * sin(aa), cx + R * 0.9f * cos(aa), cy + R * 0.9f * sin(aa), p)
        }
        p.style = Paint.Style.FILL
        tp.typeface = Fonts.dinCond; tp.textSize = R * 0.19f; tp.color = Kit.withAlpha(0xFFB8C4D8.toInt(), a)
        for ((i, m) in marks.withIndex()) {
            val aa = 135f + 270f * i / (marks.size - 1f)
            Kit.textCentered(c, m, Kit.px(cx, R * 0.52f, aa), Kit.py(cy, R * 0.52f, aa), tp)
        }
        // aiguille orange avec ombre
        val aa = Kit.rad(ang(v))
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = R * 0.07f; p.color = Kit.withAlpha(0x90000000.toInt(), a)
        c.drawLine(cx + R * 0.03f, cy + R * 0.04f, cx + R * 0.86f * cos(aa) + R * 0.03f, cy + R * 0.86f * sin(aa) + R * 0.04f, p)
        p.strokeWidth = R * 0.05f; p.color = Kit.withAlpha(0xFFFF8A1C.toInt(), a)
        c.drawLine(cx - R * 0.12f * cos(aa), cy - R * 0.12f * sin(aa), cx + R * 0.86f * cos(aa), cy + R * 0.86f * sin(aa), p)
        p.strokeCap = Paint.Cap.BUTT; p.style = Paint.Style.FILL
        p.color = Kit.withAlpha(0xFF2A2E36.toInt(), a); c.drawCircle(cx, cy, R * 0.1f, p)
        tp.typeface = Fonts.dinCondBold; tp.textSize = R * 0.24f; tp.color = Kit.withAlpha(0xFFFFFFFF.toInt(), a)
        c.drawText(fmt.format(v), cx, cy + R * 0.58f, tp)
        tp.typeface = Fonts.dinCond; tp.textSize = R * 0.17f; tp.color = Kit.withAlpha(0xFFE0A040.toInt(), a)
        c.drawText(label, cx, cy + R * 1.22f, tp)
        tp.textSize = R * 0.14f; tp.color = Kit.withAlpha(0xFF8A96AA.toInt(), a); c.drawText(unit, cx, cy + R * 0.78f, tp)
    }

    private fun page0(c: Canvas, r: RectF, a: Float) {
        val R = minOf(r.width() * 0.13f, r.height() * 0.3f); val cy = r.top + r.height() * 0.45f
        // s.boost = fraction de la pression de suralimentation maximale ; ≈ 1,0 ×100 kPa en charge (hyp.),
        // dépression d'environ −0,6 papillon fermé
        val boost = if (s.running) (-0.6f * (1f - s.throttle) + s.boost * 1.0f).coerceIn(-1f, 1.5f) else 0f
        gauge(c, r.left + r.width() * 0.18f, cy, R, boost, -1f, 1.5f, 1.2f, "BOOST", "×100 kPa", "%+.2f", a, listOf("-1", "0", "1", "1.5"))
        gauge(c, r.centerX(), cy, R, oil, 40f, 160f, 130f, "OIL TEMP", "°C", "%.0f", a, listOf("40", "100", "160"))
        gauge(c, r.right - r.width() * 0.18f, cy, R, s.coolant, 40f, 130f, 110f, "WATER TEMP", "°C", "%.0f", a, listOf("40", "85", "130"))
    }

    private fun bar(c: Canvas, x: Float, y: Float, w: Float, h: Float, v: Float, label: String, value: String, a: Float, estim: Boolean) {
        tp.textAlign = Paint.Align.LEFT; tp.typeface = Fonts.dinCond; tp.textSize = h * 1.3f; tp.color = Kit.withAlpha(0xFFE0A040.toInt(), a)
        c.drawText(label, x, y - h * 0.4f, tp)
        tp.textAlign = Paint.Align.RIGHT; tp.typeface = Fonts.dinCondBold; tp.color = Kit.withAlpha(0xFFFFFFFF.toInt(), a)
        c.drawText(value + if (estim) "  estim." else "", x + w, y - h * 0.4f, tp)
        tp.textAlign = Paint.Align.CENTER
        val n = 24; val gap = w * 0.008f; val sw = (w - gap * (n - 1)) / n
        for (i in 0 until n) {
            val on = v * n > i
            p.color = Kit.withAlpha(if (!on) 0xFF1A2232.toInt() else if (i > n * 0.85f) 0xFFE0302A.toInt() else 0xFFE8ECF4.toInt(), a)
            c.drawRect(x + i * (sw + gap), y, x + i * (sw + gap) + sw, y + h, p)
        }
    }

    private fun page1(c: Canvas, r: RectF, a: Float) {
        val x = r.left + r.width() * 0.08f; val w = r.width() * 0.84f; val h = r.height() * 0.06f
        val intake = s.outsideTemp + (if (s.running) 6f + 22f * s.boost else 0f)
        val volt = if (s.running) 14.1f else if (s.ignition) 12.4f else 0f
        bar(c, x, r.top + r.height() * 0.25f, w, h, (intake + 20f) / 100f, "INTAKE TEMP", "%.0f °C".format(intake), a, true)
        bar(c, x, r.top + r.height() * 0.44f, w, h, exh / 1000f, "EXH TEMP", "%.0f °C".format(exh), a, true)
        bar(c, x, r.top + r.height() * 0.63f, w, h, (volt - 8f) / 8f, "VOLTAGE", "%.1f V".format(volt), a, true)
        bar(c, x, r.top + r.height() * 0.82f, w, h, s.throttle, "THROTTLE", "%.0f %%".format(s.throttle * 100f), a, false)
    }

    private fun page2(c: Canvas, r: RectF, a: Float) {
        val cx = r.left + r.width() * 0.35f; val cy = r.top + r.height() * 0.55f; val R = r.height() * 0.36f
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.015f
        for (k in 1..3) { p.color = Kit.withAlpha(0xFF3A4A66.toInt(), a); c.drawCircle(cx, cy, R * k / 3f, p) }
        c.drawLine(cx - R, cy, cx + R, cy, p); c.drawLine(cx, cy - R, cx, cy + R, p)
        p.style = Paint.Style.FILL
        // point : accélération longitudinale (freinage vers le haut), latérale nulle (pas de virage simulé)
        val gy = cy - (gLong / 1.5f).coerceIn(-1f, 1f) * R
        p.color = Kit.withAlpha(0x60FF8A1C, a); c.drawCircle(cx, gy, R * 0.12f, p)
        p.color = Kit.withAlpha(0xFFFF8A1C.toInt(), a); c.drawCircle(cx, gy, R * 0.06f, p)
        tp.typeface = Fonts.dinCond; tp.textSize = R * 0.14f; tp.color = Kit.withAlpha(0xFF8A96AA.toInt(), a)
        c.drawText("0.5", cx + R * 0.4f, cy - R * 0.36f, tp); c.drawText("1.0", cx + R * 0.72f, cy - R * 0.69f, tp)
        tp.textAlign = Paint.Align.LEFT
        tp.typeface = Fonts.dinCondBold; tp.textSize = r.height() * 0.13f; tp.color = Kit.withAlpha(0xFFFFFFFF.toInt(), a)
        c.drawText("%+.2f G".format(-gLong), r.left + r.width() * 0.66f, cy - r.height() * 0.05f, tp)
        tp.typeface = Fonts.dinCond; tp.textSize = r.height() * 0.07f; tp.color = Kit.withAlpha(0xFFE0A040.toInt(), a)
        c.drawText("LONG.", r.left + r.width() * 0.66f, cy - r.height() * 0.2f, tp)
        c.drawText("LAT.  0.00 G", r.left + r.width() * 0.66f, cy + r.height() * 0.12f, tp)
        tp.textAlign = Paint.Align.CENTER
    }
}
