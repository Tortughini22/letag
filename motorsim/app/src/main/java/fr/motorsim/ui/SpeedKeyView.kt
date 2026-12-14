package fr.motorsim.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.MotionEvent
import android.view.View
import fr.motorsim.ui.cluster.Fonts
import fr.motorsim.ui.cluster.Kit
import fr.motorsim.ui.material.Materials

/**
 * Speed Key de la Bugatti Chiron. Dossier de presse Bugatti (Genève 2016) : seconde clé, nécessaire au mode
 * TOP SPEED (420 km/h) ; boîtier en aluminium fraisé poli miroir, inscription bleue ; rangée dans un logement
 * aimanté du bandeau de commandes à gauche du siège conducteur, où se trouve aussi sa serrure.
 *
 * Dessin : le bandeau (aluminium usiné, chanfreins polis) vu d'en haut, avec le logement de la clé et la serrure.
 * Toucher : la clé quitte son logement, glisse jusqu'à la serrure (0,45 s), s'y enfonce puis tourne d'un quart
 * de tour (0,3 s) ; second toucher : retour en sens inverse. Forme exacte de la clé, du logement et de la serrure,
 * et anneau lumineux autour de la serrure : hypothèses (aucune photo de détail exploitable trouvée).
 */
class SpeedKeyView(ctx: Context, private val onTurn: (Boolean) -> Unit) : View(ctx) {
    var turned = false
        private set
    private var target = 0f
    private var t = 0f
    private var last = 0L
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val m = Matrix()
    var night = false

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            target = if (target > 0.5f) 0f else 1f
            if (target < 0.5f && turned) { turned = false; onTurn(false) }
            invalidate(); return true
        }
        return true
    }

    private fun alu(x0: Float, x1: Float, glossy: Boolean): Shader {
        val sh = Materials.shader(Materials.Kind.BRUSHED_ALU, width / 260f, 90f, if (glossy) 0xFFE4E6EA.toInt() else 0xFFA6A9AF.toInt())
        return sh
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        val now = android.os.SystemClock.uptimeMillis(); val dt = if (last == 0L) 0.016f else ((now - last) / 1000f).coerceIn(0f, 0.05f); last = now
        // 0 → 0,6 : trajet logement → serrure ; 0,6 → 1 : quart de tour
        val speed = if (t < 0.6f) 0.6f / 0.45f else 0.4f / 0.3f
        t = if (t < target) (t + dt * speed).coerceAtMost(target) else (t - dt * speed).coerceAtLeast(target)
        if (t >= 1f && target >= 1f && !turned) { turned = true; onTurn(true) }

        // ---- bandeau : plaque en léger trapèze (perspective : il fuit vers l'avant de la voiture)
        val pl = Path().apply { moveTo(W * 0.16f, H * 0.03f); lineTo(W * 0.84f, H * 0.03f); lineTo(W * 0.95f, H * 0.97f); lineTo(W * 0.05f, H * 0.97f); close() }
        p.color = 0; p.setShadowLayer(H * 0.03f, 0f, H * 0.015f, 0xC0000000.toInt()); c.drawPath(pl, p); p.clearShadowLayer()
        p.color = 0xFFFFFFFF.toInt(); p.shader = alu(0f, W, false); c.drawPath(pl, p)
        // reflet anisotrope : bande claire verticale (brossage dans la longueur du bandeau)
        p.shader = LinearGradient(0f, 0f, W, 0f, intArrayOf(0x70000000, 0x10000000, 0x40FFFFFF, 0x10000000, 0x80000000.toInt()), floatArrayOf(0f, 0.3f, 0.45f, 0.62f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(pl, p)
        p.shader = LinearGradient(0f, 0f, 0f, H, 0x50000000, 0x00000000, Shader.TileMode.CLAMP); c.drawPath(pl, p); p.shader = null
        // chanfreins polis : lumière à gauche (côté fenêtre), ombre à droite
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.018f
        p.color = 0xB0FFFFFF.toInt(); c.drawLine(W * 0.165f, H * 0.035f, W * 0.058f, H * 0.965f, p)
        p.color = 0x90000000.toInt(); c.drawLine(W * 0.835f, H * 0.035f, W * 0.945f, H * 0.965f, p)
        p.strokeWidth = W * 0.006f; p.color = 0x60FFFFFF; c.drawLine(W * 0.16f, H * 0.032f, W * 0.84f, H * 0.032f, p)
        p.style = Paint.Style.FILL

        // ---- logement aimanté (haut) : poche fraisée à fond sombre
        val cx = W * 0.5f
        val kw = W * 0.30f; val kh = H * 0.21f
        val pocket = RectF(cx - kw * 0.62f, H * 0.10f, cx + kw * 0.62f, H * 0.10f + kh * 1.12f)
        pocketDraw(c, pocket, W)
        // ---- serrure (bas) : barillet chromé dans une collerette
        val ly = H * 0.74f; val lr = W * 0.19f
        p.color = 0; p.setShadowLayer(W * 0.03f, 0f, W * 0.015f, 0xA0000000.toInt()); c.drawCircle(cx, ly, lr, p); p.clearShadowLayer()
        p.shader = SweepGradient(cx, ly, intArrayOf(0xFFF2F3F5.toInt(), 0xFF6A6C72.toInt(), 0xFFD8DADF.toInt(), 0xFF55575C.toInt(), 0xFFF2F3F5.toInt()), null)
        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(cx, ly, lr, p)
        p.shader = RadialGradient(cx, ly - lr * 0.2f, lr * 0.8f, 0xFF2A2C30.toInt(), 0xFF07080A.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(cx, ly, lr * 0.78f, p); p.shader = null
        // anneau rétroéclairé bleu quand la clé est tournée (hyp.)
        val on = ((t - 0.85f) / 0.15f).coerceIn(0f, 1f)
        if (on > 0f) {
            p.style = Paint.Style.STROKE
            for (k in 1..3) { p.strokeWidth = lr * 0.06f * k; p.color = Kit.withAlpha(0xFF2F7BFF.toInt(), on * 0.22f); c.drawCircle(cx, ly, lr * 0.86f, p) }
            p.strokeWidth = lr * 0.05f; p.color = Kit.withAlpha(0xFF8FC0FF.toInt(), on); c.drawCircle(cx, ly, lr * 0.86f, p)
            p.style = Paint.Style.FILL
        }
        // fente du barillet (visible quand la clé n'y est pas)
        if (t < 0.55f) {
            p.color = 0xFF000000.toInt(); c.drawRoundRect(RectF(cx - lr * 0.08f, ly - lr * 0.45f, cx + lr * 0.08f, ly + lr * 0.45f), lr * 0.05f, lr * 0.05f, p)
        }
        // inscriptions gravées sur le bandeau
        tp.typeface = Fonts.dinCond; tp.textSize = H * 0.045f; tp.color = if (night) 0xFF4C8CFF.toInt() else 0xFF2A2C31.toInt()
        c.drawText("TOP SPEED", cx, ly - lr - H * 0.025f, tp)

        // ---- clé : trajet du logement à la serrure, s'enfonce (rétrécit un peu), puis quart de tour
        val mv = Kit.easeInOut((t / 0.6f).coerceIn(0f, 1f))
        val rot = Kit.easeInOut(((t - 0.6f) / 0.4f).coerceIn(0f, 1f))
        val ky0 = pocket.centerY(); val ky = ky0 + (ly - ky0) * mv
        val lift = kotlin.math.sin(mv * Math.PI.toFloat())          // soulevée pendant le trajet
        val sc = (1f + 0.12f * lift) * (1f - 0.08f * ((t - 0.5f) / 0.1f).coerceIn(0f, 1f))
        c.save()
        c.translate(cx, ky); c.rotate(90f * rot); c.scale(sc, sc)
        key(c, kw, kh, lift, W, H)
        c.restore()

        val label = when {
            t <= 0f -> "Speed Key"
            t < 0.6f -> "Clé vers la serrure…"
            t < 1f -> "Quart de tour…"
            else -> "Speed Key tournée"
        }
        tp.typeface = Fonts.dinCond; tp.textSize = H * 0.055f
        tp.color = if (t >= 1f) 0xFF7FB2FF.toInt() else 0xFF8A8C92.toInt()
        c.drawText(label, cx, H * 0.995f - H * 0.01f, tp)
        if (t != target) postInvalidateOnAnimation()
    }

    private fun pocketDraw(c: Canvas, r: RectF, W: Float) {
        val rr = r.width() * 0.22f
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, 0xFF060608.toInt(), 0xFF1A1B1E.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(r, rr, rr, p); p.shader = null
        // ombre interne en haut (la paroi de la poche cache la lumière), arête vive brillante en bas
        p.style = Paint.Style.STROKE
        p.strokeWidth = W * 0.02f; p.color = 0x90000000.toInt(); c.drawRoundRect(RectF(r.left + W * 0.01f, r.top + W * 0.01f, r.right - W * 0.01f, r.bottom), rr, rr, p)
        p.strokeWidth = W * 0.008f; p.color = 0x70FFFFFF
        c.drawArc(RectF(r.left, r.bottom - rr * 2, r.left + rr * 2, r.bottom), 90f, 90f, false, p)
        c.drawLine(r.left + rr, r.bottom, r.right - rr, r.bottom, p)
        c.drawArc(RectF(r.right - rr * 2, r.bottom - rr * 2, r.right, r.bottom), 0f, 90f, false, p)
        p.style = Paint.Style.FILL
    }

    /** Clé : bloc d'aluminium poli à grands chanfreins, lettres bleues (dessin hyp.), centrée en (0,0). */
    private fun key(c: Canvas, kw: Float, kh: Float, lift: Float, W: Float, H: Float) {
        val r = RectF(-kw / 2, -kh / 2, kw / 2, kh / 2)
        val rr = kw * 0.22f
        p.color = 0; p.setShadowLayer(W * (0.02f + 0.05f * lift), W * 0.01f * (1 + lift), W * (0.015f + 0.05f * lift), 0xB0000000.toInt())
        c.drawRoundRect(r, rr, rr, p); p.clearShadowLayer()
        // corps poli miroir : reflète le ciel (clair en haut) et l'habitacle (sombre en bas), ligne d'horizon nette
        p.color = 0xFFFFFFFF.toInt()
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0xFFF6F7F9.toInt(), 0xFFC9CCD2.toInt(), 0xFF5D6066.toInt(), 0xFF2A2C30.toInt(), 0xFF8A8D93.toInt()),
            floatArrayOf(0f, 0.42f, 0.5f, 0.82f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(r, rr, rr, p)
        // facette centrale (fraisage) légèrement plus sombre
        val f = RectF(r.left + kw * 0.12f, r.top + kh * 0.18f, r.right - kw * 0.12f, r.bottom - kh * 0.18f)
        p.shader = LinearGradient(f.left, 0f, f.right, 0f, intArrayOf(0xFF9A9DA3.toInt(), 0xFFE9EBEE.toInt(), 0xFFB0B3B9.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(f, rr * 0.6f, rr * 0.6f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = kw * 0.012f; p.color = 0x90FFFFFF.toInt(); c.drawRoundRect(f, rr * 0.6f, rr * 0.6f, p)
        p.color = 0x60000000; c.drawRoundRect(r, rr, rr, p); p.style = Paint.Style.FILL
        // inscription bleue gravée
        tp.typeface = Fonts.dinCondBold; tp.textSize = kh * 0.30f; tp.color = 0xFF1E5BD8.toInt()
        c.drawText("SPEED", 0f, kh * 0.03f, tp)
        tp.typeface = Fonts.dinCond; tp.textSize = kh * 0.17f
        c.drawText("KEY", 0f, kh * 0.25f, tp)
        // panneton (court) qui dépasse vers la serrure
        p.shader = LinearGradient(-kw * 0.05f, 0f, kw * 0.05f, 0f, intArrayOf(0xFF6A6C70.toInt(), 0xFFE8E9EC.toInt(), 0xFF55575B.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(-kw * 0.045f, r.bottom - kh * 0.02f, kw * 0.045f, r.bottom + kh * 0.08f, p); p.shader = null
    }
}
