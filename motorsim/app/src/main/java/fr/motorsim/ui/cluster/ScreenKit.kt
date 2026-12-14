package fr.motorsim.ui.cluster

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import fr.motorsim.ui.material.Materials
import kotlin.math.cos
import kotlin.math.sin

/**
 * Alimentation d'un écran TFT : allumage progressif à la mise du contact, extinction en fondu
 * (rétroéclairage qui décroît) à la coupure. Mémorise aussi la durée d'extinction.
 */
class ScreenPower(private val onTime: Float = 0.25f, private val offTime: Float = 0.7f) {
    var level = 0f; private set
    var offFor = 99f; private set
    fun update(on: Boolean, dt: Float): Float {
        if (on) { level = (level + dt / onTime).coerceAtMost(1f); offFor = 0f }
        else { level = (level - dt / offTime).coerceAtLeast(0f); offFor += dt }
        return level
    }
}

/** Fondu enchaîné entre deux pages/modes (0..1). */
class Crossfade(private val dur: Float = 0.45f) {
    var from = -1; var to = -1; var t = 1f
    fun update(target: Int, dt: Float) {
        if (to == -1) { to = target; from = target; t = 1f }
        if (target != to) { from = to; to = target; t = 0f }
        t = (t + dt / dur).coerceAtMost(1f)
    }
    val k get() = Kit.easeInOut(t)
}

object Scr {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    /** Polygone en coordonnées relatives (u, v) dans r. */
    fun poly(r: RectF, vararg uv: Float): Path = Path().apply {
        var i = 0
        while (i < uv.size) { val x = r.left + r.width() * uv[i]; val y = r.top + r.height() * uv[i + 1]; if (i == 0) moveTo(x, y) else lineTo(x, y); i += 2 }
        close()
    }

    /**
     * Grand chiffre/lettre de rapport, italique, contour lumineux et intérieur sombre (style des écrans
     * Lamborghini). [fill] = 0 pour un intérieur transparent.
     */
    fun gear(c: Canvas, s: String, cx: Float, cy: Float, h: Float, line: Int, fill: Int, glow: Float, alpha: Float = 1f, stroke: Float = 0.07f,
             tf: android.graphics.Typeface? = null, scaleX: Float = 1f) {
        tp.typeface = tf ?: Kit.condensedBold; tp.textSkewX = -0.22f; tp.textSize = h * 1.32f; tp.textAlign = Paint.Align.CENTER; tp.textScaleX = scaleX
        val fm = tp.fontMetrics; val y = cy - (fm.ascent + fm.descent) / 2
        if (glow > 0f) {
            tp.style = Paint.Style.STROKE
            for (k in 3 downTo 1) { tp.strokeWidth = h * stroke * (1 + k * 1.4f); tp.color = Kit.withAlpha(line, alpha * glow * 0.10f); c.drawText(s, cx, y, tp) }
        }
        if (fill != 0) { tp.style = Paint.Style.FILL; tp.color = Kit.withAlpha(fill, alpha); c.drawText(s, cx, y, tp) }
        tp.style = Paint.Style.STROKE; tp.strokeWidth = h * stroke; tp.strokeJoin = Paint.Join.MITER; tp.color = Kit.withAlpha(line, alpha)
        c.drawText(s, cx, y, tp)
        tp.style = Paint.Style.FILL; tp.textSkewX = 0f; tp.textScaleX = 1f
    }

    /** Texte simple (alignement, police, italique éventuel). */
    fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align = Paint.Align.CENTER,
             bold: Boolean = false, italic: Boolean = false, spacing: Float = 0f, tf: android.graphics.Typeface? = null, weight: Float = 0f) {
        tp.typeface = tf ?: if (bold) Kit.condensedBold else Kit.condensed
        tp.textSize = size; tp.color = color; tp.textAlign = align; tp.textSkewX = if (italic) -0.18f else 0f; tp.letterSpacing = spacing
        // [weight] > 0 : graisse ajoutée par un contour (polices libres à graisse unique, ex. Michroma)
        if (weight > 0f) { tp.style = Paint.Style.FILL_AND_STROKE; tp.strokeWidth = size * weight; tp.strokeJoin = Paint.Join.MITER }
        val fm = tp.fontMetrics
        c.drawText(s, x, y - (fm.ascent + fm.descent) / 2, tp)
        tp.style = Paint.Style.FILL
        tp.textSkewX = 0f; tp.letterSpacing = 0f; tp.textAlign = Paint.Align.CENTER
    }

    fun textWidth(s: String, size: Float, bold: Boolean = false, italic: Boolean = false): Float {
        tp.typeface = if (bold) Kit.condensedBold else Kit.condensed; tp.textSize = size; tp.textSkewX = if (italic) -0.18f else 0f
        return tp.measureText(s).also { tp.textSkewX = 0f }
    }

    /**
     * Verre de protection : léger voile, reflet diagonal doux et assombrissement du bord supérieur
     * (ombre de la visière). Dessiné par-dessus l'écran, découpé à sa forme.
     */
    fun glass(c: Canvas, clip: Path, r: RectF, strength: Float = 1f) {
        c.save(); c.clipPath(clip)
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(r.left, r.top, r.left + r.width() * 0.55f, r.bottom,
            intArrayOf(0x00FFFFFF, Kit.withAlpha(0x22FFFFFF, strength), 0x00FFFFFF, 0x00FFFFFF, Kit.withAlpha(0x10FFFFFF, strength), 0x00FFFFFF),
            floatArrayOf(0f, 0.18f, 0.32f, 0.70f, 0.80f, 0.9f), Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        p.shader = LinearGradient(0f, r.top, 0f, r.top + r.height() * 0.22f, Kit.withAlpha(0xFF000000.toInt(), 0.45f * strength), 0, Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        p.shader = null
        c.restore()
    }

    /** Visière / habillage autour de l'écran : Alcantara (Huracán) ou plastique grainé, éclairage par le haut. */
    fun hood(c: Canvas, outer: Path, r: RectF, kind: Materials.Kind, tint: Int, texScale: Float) {
        p.style = Paint.Style.FILL; p.shader = Materials.shader(kind, texScale, 0f, tint); c.drawPath(outer, p)
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0x30FFFFFF, 0x00000000, 0x80000000.toInt()), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(outer, p); p.shader = null
    }

    /** Lèvre (biseau) autour de l'écran : arête claire en haut, sombre en bas. */
    fun lip(c: Canvas, path: Path, r: RectF, w: Float) {
        p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeJoin = Paint.Join.ROUND
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, 0xFF3A3B40.toInt(), 0xFF0A0A0B.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        p.strokeWidth = w * 0.25f; p.shader = LinearGradient(0f, r.top, 0f, r.bottom, 0x60FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        p.shader = null; p.style = Paint.Style.FILL
    }

    /** Vis à tête bombée (cadres Aventador). */
    fun screw(c: Canvas, x: Float, y: Float, r: Float) {
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(x - r * 0.3f, y - r * 0.3f, r * 1.3f, 0xFF4A4B50.toInt(), 0xFF0C0C0D.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p); p.shader = null
        p.color = 0xFF050505.toInt(); p.strokeWidth = r * 0.25f; p.style = Paint.Style.STROKE
        c.drawLine(x - r * 0.5f, y, x + r * 0.5f, y, p); p.style = Paint.Style.FILL
    }

    /**
     * « Tunnel » de lignes en perspective (fond des écrans Aventador) : lignes de fuite vers un point,
     * cadres concentriques qui défilent vers l'avant (phase), éclat bleu au point de fuite.
     */
    fun tunnel(c: Canvas, r: RectF, vx: Float, vy: Float, color: Int, a: Float, phase: Float) {
        p.style = Paint.Style.STROKE; p.shader = null
        val W = r.width(); val H = r.height()
        // lignes de fuite
        p.strokeWidth = H * 0.004f
        val n = 28
        for (i in 0 until n) {
            val t = i / n.toFloat()
            val (ex, ey) = when {
                t < 0.25f -> Pair(r.left + W * t * 4, r.top)
                t < 0.5f -> Pair(r.right, r.top + H * (t - 0.25f) * 4)
                t < 0.75f -> Pair(r.right - W * (t - 0.5f) * 4, r.bottom)
                else -> Pair(r.left, r.bottom - H * (t - 0.75f) * 4)
            }
            p.shader = LinearGradient(vx, vy, ex, ey, Kit.withAlpha(color, 0f), Kit.withAlpha(color, a * 0.55f), Shader.TileMode.CLAMP)
            c.drawLine(vx, vy, ex, ey, p)
        }
        p.shader = null
        // cadres concentriques (profondeur), défilement continu
        for (k in 0 until 9) {
            var z = ((k + phase) % 9f) / 9f   // 0 = au loin, 1 = devant
            z = z * z
            val hw = W * 0.02f + W * 0.62f * z; val hh = H * 0.02f + H * 0.62f * z
            p.strokeWidth = H * (0.002f + 0.004f * z)
            p.color = Kit.withAlpha(color, a * (0.15f + 0.5f * z) * (1f - z * 0.6f))
            c.drawRect(vx - hw, vy - hh, vx + hw, vy + hh, p)
        }
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(vx, vy, H * 0.35f, intArrayOf(Kit.withAlpha(0xFFBFE4FF.toInt(), a * 0.7f), Kit.withAlpha(color, a * 0.25f), 0), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(vx, vy, H * 0.35f, p)
        // éclat en « X » au point de fuite (img010)
        for (k in 0..1) {
            c.save(); c.rotate(if (k == 0) 14f else -14f, vx, vy); c.scale(1f, 0.10f, vx, vy)
            p.shader = RadialGradient(vx, vy, H * 0.45f, intArrayOf(Kit.withAlpha(0xFFDDF0FF.toInt(), a * 0.8f), Kit.withAlpha(color, a * 0.3f), 0), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(vx, vy, H * 0.45f, p)
            c.restore()
        }
        p.shader = null
    }

    /** Anneau crénelé (créneaux réguliers) — couronne des compte-tours Aventador. */
    fun serrated(c: Canvas, cx: Float, cy: Float, R: Float, teeth: Int, depth: Float, a0: Float, sweep: Float, color: Int, w: Float) {
        val path = Path()
        val steps = teeth * 2
        for (i in 0..steps) {
            val a = Kit.rad(a0 + sweep * i / steps)
            val a2 = Kit.rad(a0 + sweep * (i + 1) / steps)
            val rr = if (i % 2 == 0) R else R - depth
            if (i == 0) path.moveTo(cx + rr * cos(a), cy + rr * sin(a)) else path.lineTo(cx + rr * cos(a), cy + rr * sin(a))
            if (i < steps) path.lineTo(cx + rr * cos(a2 - (a2 - a) * 0.15f), cy + rr * sin(a2 - (a2 - a) * 0.15f))
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = w; p.color = color; p.shader = null; p.strokeJoin = Paint.Join.MITER
        c.drawPath(path, p); p.style = Paint.Style.FILL
    }

    /** Barre de jauge horizontale à graduations et aiguille rouge (écrans Huracán CORSA). */
    fun hBarGauge(c: Canvas, x: Float, y: Float, w: Float, h: Float, v: Float, labels: List<String>, title: String, rightToLeft: Boolean, lit: Float) {
        p.style = Paint.Style.FILL; p.shader = null
        val n = 20
        for (i in 0 until n) {
            val t = i / n.toFloat()
            val xx = x + w * t
            val hot = (if (rightToLeft) 1 - t else t) > 0.75f
            p.color = Kit.withAlpha(if (hot) 0xFFE5482C.toInt() else 0xFFD8DADF.toInt(), lit * (0.55f + 0.45f * ((i % 2))))
            c.drawRect(xx, y, xx + w / n * 0.6f, y + h, p)
        }
        val vv = v.coerceIn(0f, 1f); val nx = if (rightToLeft) x + w * (1 - vv) else x + w * vv
        p.color = Kit.withAlpha(0xFFFF2A1A.toInt(), lit); p.strokeWidth = h * 0.35f; p.style = Paint.Style.STROKE
        c.drawLine(nx - h * 0.6f, y + h * 1.6f, nx + h * 0.6f, y - h * 0.6f, p); p.style = Paint.Style.FILL
        for ((i, s) in labels.withIndex()) {
            val t = i / (labels.size - 1f)
            text(c, s, x + w * t, y - h * 1.3f, h * 1.25f, Kit.withAlpha(if (i == labels.size - 1 && !rightToLeft || i == 0 && rightToLeft) 0xFFFF5A3A.toInt() else 0xFFE8E8EA.toInt(), lit), italic = true)
        }
        text(c, title, if (rightToLeft) x + w + h * 0.5f else x - h * 0.5f, y + h * 0.5f, h * 1.1f, Kit.withAlpha(0xFFBFC2C8.toInt(), lit), if (rightToLeft) Paint.Align.LEFT else Paint.Align.RIGHT)
    }

    /** Couleur avec transparence multipliée. */
    fun a(c: Int, k: Float) = Kit.withAlpha(c, k)
    fun rgb(r: Int, g: Int, b: Int) = Color.rgb(r, g, b)
}
