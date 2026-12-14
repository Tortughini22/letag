package fr.motorsim.ui.cluster

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Aiguille entraînée par moteur pas-à-pas : ressort-amortisseur (réponse fluide et un peu d'inertie). */
class Needle(private val stiffness: Float = 140f, private val damping: Float = 2f * kotlin.math.sqrt(140f) * 0.95f) {
    var pos = 0f
    private var vel = 0f
    fun update(target: Float, dt: Float): Float {
        val steps = 4
        val h = dt / steps
        repeat(steps) {
            val a = stiffness * (target - pos) - damping * vel
            vel += a * h; pos += vel * h
        }
        return pos
    }
    fun snap(v: Float) { pos = v; vel = 0f }
}

/** État affiché par un combiné. */
class ClusterState {
    var rpm = 0f
    var speed = 0f
    var gear = "N"
    var selector = 'N'
    var manual = false
    var mode = 0
    var modeName = ""
    /** Positions des autres commandes de mode (« P500 · MDM »). */
    var modeSummary = ""
    /** Porsche Sport Response : secondes restantes (0 = inactif). */
    var sportResponse = 0f
    var tcActive = false
    var escOff = false
    /** 0 = rien, 1 = launch control armé, 2 = départ. */
    var launch = 0
    var running = false
    var ignition = false
    var cranking = false
    var coolant = 20f
    var fuel = 0.6f
    var boost = 0f
    var odometer = 0.0
    var trip = 0.0
    var glow = false
    var oilWarn = false
    var battWarn = false
    var handbrake = false
    var parkLock = false
    var upHint = false
    var downHint = false
    var limiter = false
    var shifting = false
    var throttle = 0f
    var ignitionTime = 0f     // s depuis la mise du contact
    var runTime = 0f          // s depuis le démarrage
    var clock = "12:00"
    var outsideTemp = 14
    var interiorView = false
    /** Feux allumés / conduite de nuit : rétroéclairage dominant, matières dans l'ombre. */
    var night = false
}

/** Outils de dessin communs aux combinés. */
object Kit {
    val condensed: Typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
    val condensedBold: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    val light: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val mono: Typeface = Typeface.MONOSPACE

    fun rad(deg: Float) = deg * PI.toFloat() / 180f
    fun px(cx: Float, r: Float, deg: Float) = cx + r * cos(rad(deg))
    fun py(cy: Float, r: Float, deg: Float) = cy + r * sin(rad(deg))

    /**
     * Fusion « produit » qui conserve l'alpha de la destination (BlendMode.MULTIPLY). Le PorterDuff.MULTIPLY historique
     * multiplie aussi l'alpha (Sa·Da) : dans un bitmap en cache, la couche devenait semi-transparente et s'assombrissait.
     */
    fun multiply(p: android.graphics.Paint) {
        if (android.os.Build.VERSION.SDK_INT >= 29) p.blendMode = android.graphics.BlendMode.MULTIPLY
        else p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DARKEN)
    }

    fun withAlpha(c: Int, a: Float): Int = Color.argb((Color.alpha(c) * a.coerceIn(0f, 1f)).toInt(), Color.red(c), Color.green(c), Color.blue(c))
    fun luma(c: Int): Float = (0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)) / 255f
    fun mix(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        return Color.argb(
            (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * u).toInt(),
            (Color.red(a) + (Color.red(b) - Color.red(a)) * u).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * u).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * u).toInt())
    }

    /** Graduations sur un arc. */
    fun ticks(c: Canvas, cx: Float, cy: Float, r: Float, a0: Float, sweep: Float, count: Int, len: Float, p: Paint, skipEvery: Int = 0) {
        for (i in 0..count) {
            if (skipEvery > 0 && i % skipEvery == 0) continue
            val a = a0 + sweep * i / count
            c.drawLine(px(cx, r, a), py(cy, r, a), px(cx, r - len, a), py(cy, r - len, a), p)
        }
    }

    fun textCentered(c: Canvas, s: String, x: Float, y: Float, p: Paint) {
        val fm = p.fontMetrics
        c.drawText(s, x, y - (fm.ascent + fm.descent) / 2f, p)
    }

    /** Aiguille effilée avec contrepoids. */
    fun needle(c: Canvas, cx: Float, cy: Float, len: Float, tail: Float, w: Float, deg: Float, color: Int, glow: Boolean) {
        c.save()
        c.rotate(deg, cx, cy)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val path = Path().apply {
            moveTo(cx - tail, cy - w * 0.9f)
            lineTo(cx + len, cy - w * 0.18f)
            lineTo(cx + len, cy + w * 0.18f)
            lineTo(cx - tail, cy + w * 0.9f)
            close()
        }
        if (glow) {
            p.color = withAlpha(color, 0.22f); p.style = Paint.Style.STROKE; p.strokeWidth = w * 2.2f; p.strokeJoin = Paint.Join.ROUND
            c.drawPath(path, p)
            p.color = withAlpha(color, 0.35f); p.strokeWidth = w * 1.1f
            c.drawPath(path, p)
        }
        p.style = Paint.Style.FILL; p.color = color
        c.drawPath(path, p)
        c.restore()
    }

    /** Afficheur LCD à 7 segments (compteurs kilométriques des années 1990-2000). */
    private val SEG = intArrayOf(0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F)
    fun sevenSeg(c: Canvas, text: String, x: Float, y: Float, h: Float, on: Int, off: Int) {
        val w = h * 0.52f; val t = h * 0.11f; val gap = h * 0.17f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var cx = x
        for (ch in text) {
            if (ch == '.' || ch == ':') {
                p.color = on
                if (ch == '.') c.drawCircle(cx - gap * 0.4f, y + h - t * 0.5f, t * 0.6f, p)
                else { c.drawCircle(cx + t, y + h * 0.3f, t * 0.55f, p); c.drawCircle(cx + t, y + h * 0.7f, t * 0.55f, p); cx += t * 3f }
                continue
            }
            val m = if (ch.isDigit()) SEG[ch - '0'] else if (ch == '-') 0x40 else 0
            val segs = arrayOf(
                floatArrayOf(t, 0f, w - t, t), floatArrayOf(w - t, t, w, h / 2 - t / 2), floatArrayOf(w - t, h / 2 + t / 2, w, h - t),
                floatArrayOf(t, h - t, w - t, h), floatArrayOf(0f, h / 2 + t / 2, t, h - t), floatArrayOf(0f, t, t, h / 2 - t / 2),
                floatArrayOf(t, h / 2 - t / 2, w - t, h / 2 + t / 2))
            for (k in 0 until 7) {
                p.color = if ((m shr k) and 1 == 1) on else off
                if (ch == ' ' && p.color == on) continue
                val s = segs[k]
                c.drawRoundRect(RectF(cx + s[0] + 0.6f, y + s[1] + 0.6f, cx + s[2] - 0.6f, y + s[3] - 0.6f), t * 0.4f, t * 0.4f, p)
            }
            cx += w + gap
        }
    }
    fun sevenSegWidth(text: String, h: Float): Float {
        var wsum = 0f
        for (ch in text) wsum += when (ch) { '.' -> 0f; ':' -> h * 0.33f; else -> h * 0.69f }
        return wsum
    }

    fun metalRing(c: Canvas, cx: Float, cy: Float, r: Float, w: Float, bright: Float = 1f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.STROKE; p.strokeWidth = w
        p.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r,
            intArrayOf(mix(0xFF2A2A2E.toInt(), 0xFFE8E8EC.toInt(), bright), 0xFF55565C.toInt(), mix(0xFF1A1A1C.toInt(), 0xFFB8B8C0.toInt(), bright), 0xFF3A3A40.toInt()),
            floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, p)
    }

    fun faceGradient(cx: Float, cy: Float, r: Float, inner: Int, outer: Int) =
        RadialGradient(cx, cy - r * 0.3f, r * 1.3f, inner, outer, Shader.TileMode.CLAMP)

    /** Pré-calcul d'un balayage d'aiguilles au démarrage (0 → max → 0). */
    fun sweep(t: Float, dur: Float = 1.6f): Float {
        if (t < 0f || t > dur) return 0f
        val x = t / dur
        return if (x < 0.5f) easeInOut(x * 2f) else easeInOut((1f - x) * 2f)
    }
    fun easeInOut(x: Float) = (1f - cos(x * PI.toFloat())) / 2f
    fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    fun decay(t: Float, k: Float) = exp(-t * k)
}
