package fr.motorsim.ui.cluster.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.ClusterRenderer
import fr.motorsim.ui.cluster.ClusterState
import fr.motorsim.ui.cluster.Fonts
import fr.motorsim.ui.cluster.Icons
import fr.motorsim.ui.cluster.Kit
import fr.motorsim.ui.cluster.Needle
import fr.motorsim.ui.material.Materials
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Contexte de dessin transmis aux fonctions des designs. Les longueurs passées aux aides sont en unités
 * de hauteur (H = 1) ; le canevas est déjà translaté sur le coin du combiné.
 */
class Ctx(val design: Design) {
    lateinit var c: Canvas
    var H = 1f
    lateinit var s: ClusterState
    lateinit var rt: Rt
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val tp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    fun u(v: Float) = v * H

    /** Couleur assombrie par la lumière ambiante. */
    fun amb(col: Int, k: Float = rt.amb): Int = shade(col, k)

    /**
     * Couleur affichée d'un élément imprimé et rétroéclairé : en plein jour, l'impression domine ;
     * la nuit, seule la lumière transmise reste visible.
     */
    fun ink(print: Int, lit: Int?, light: Light = Light.TRANS, flood: Float = 1f): Int {
        val b = rt.b
        return when (light) {
            Light.TRANS -> {
                val base = shade(print, rt.amb)
                val l = lit ?: print
                Kit.mix(base, l, b * (if (rt.night) 1f else 0.16f))
            }
            Light.FLOOD -> shade(print, (rt.amb + b * flood * (if (rt.night) 0.9f else 0.25f)).coerceAtMost(1.1f))
            Light.EMISSIVE -> Kit.withAlpha(lit ?: print, b)
        }
    }

    fun glowOf(lit: Int, strength: Float = 1f): Int = Kit.withAlpha(lit, (rt.b * strength * (if (rt.night) 0.9f else 0.28f)).coerceIn(0f, 1f))

    /** Texte en unités ; (x, y) = point de base sauf si center = true (centré verticalement). */
    fun text(str: String, x: Float, y: Float, size: Float, color: Int, font: Typeface = Fonts.din,
             align: Paint.Align = Paint.Align.CENTER, center: Boolean = true, glow: Int = 0, italic: Boolean = false,
             scaleX: Float = 1f, spacing: Float = 0f) {
        tp.shader = null; tp.style = Paint.Style.FILL
        tp.typeface = font; tp.textSize = u(size); tp.color = color; tp.textAlign = align
        tp.textSkewX = if (italic) -0.2f else 0f; tp.textScaleX = scaleX; tp.letterSpacing = spacing
        if (Color.alpha(glow) > 4) tp.setShadowLayer(u(size) * 0.22f, 0f, 0f, glow) else tp.clearShadowLayer()
        val yy = if (center) { val fm = tp.fontMetrics; u(y) - (fm.ascent + fm.descent) / 2f } else u(y)
        c.drawText(str, u(x), yy, tp)
        tp.clearShadowLayer(); tp.textSkewX = 0f; tp.textScaleX = 1f; tp.letterSpacing = 0f
    }

    fun textW(str: String, size: Float, font: Typeface, spacing: Float = 0f): Float {
        tp.typeface = font; tp.textSize = u(size); tp.letterSpacing = spacing
        return tp.measureText(str).also { tp.letterSpacing = 0f } / H
    }

    fun icon(k: Icons.K, x: Float, y: Float, size: Float, color: Int, glow: Boolean = true) {
        if (glow && Color.alpha(color) > 200 && rt.b > 0f) {
            // halo : on redessine l'icône en plus large et translucide
            Icons.draw(c, k, u(x), u(y), u(size) * 1.04f, Kit.withAlpha(color, if (rt.night) 0.35f else 0.15f))
        }
        Icons.draw(c, k, u(x), u(y), u(size), color)
    }

    fun seg7(str: String, x: Float, y: Float, h: Float, on: Int, off: Int, alignRight: Boolean = false) {
        val w = Kit.sevenSegWidth(str, u(h)) / H
        val x0 = if (alignRight) x - w else x
        Kit.sevenSeg(c, str, u(x0), u(y), u(h), on, off)
    }

    fun rect(x: Float, y: Float, w: Float, h: Float) = RectF(u(x), u(y), u(x + w), u(y + h))

    /** Rayon d'angle arrondi en unités. */
    fun rr(r: RectF, rad: Float, col: Int) { p.shader = null; p.style = Paint.Style.FILL; p.color = col; c.drawRoundRect(r, u(rad), u(rad), p) }

    companion object {
        fun shade(col: Int, k: Float): Int {
            val kk = k.coerceIn(0f, 2f)
            return Color.argb(Color.alpha(col), (Color.red(col) * kk).toInt().coerceIn(0, 255),
                (Color.green(col) * kk).toInt().coerceIn(0, 255), (Color.blue(col) * kk).toInt().coerceIn(0, 255))
        }
        fun lighten(col: Int, k: Float): Int = Kit.mix(col, 0xFFFFFFFF.toInt(), k)
    }
}

/**
 * Moteur de rendu des combinés à aiguilles « photographiques » : platine, fûts en perspective, cadrans
 * imprimés, rétroéclairage transmissif ou lampes d'inondation, aiguilles en relief avec ombre portée,
 * moyeux bombés, lunettes chromées, boîtier en matière (cuir surpiqué, plastique grainé…), visière et verre.
 * Les couches statiques sont mises en cache dans deux bitmaps (sous et au-dessus des aiguilles).
 */
class PhotoCluster(spec: VehicleSpec, private val d: Design) : ClusterRenderer(spec) {
    override val aspect = d.aspect
    private val ctx = Ctx(d)
    private val rt = Rt()
    private val needles = d.dials.map { Needle(it.needle.stiffness) }
    private val smooth = FloatArray(d.dials.size) { Float.NaN }
    private var under: Bitmap? = null
    private var over: Bitmap? = null
    private var cacheKey = ""
    private var oilT = 20f
    private var lastGear = ""
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    override fun onTap(x: Float, y: Float, r: RectF): Boolean {
        val f = d.onTap ?: return false
        return f((x - r.left) / r.height(), (y - r.top) / r.height(), rt)
    }

    override fun draw(c: Canvas, r: RectF, s: ClusterState, dt: Float) {
        val H = r.height()
        // ---------- état ----------
        rt.t += dt
        if (s.ignition) { rt.ignT += dt; rt.offT = 0f } else { rt.ignT = 0f; rt.offT += dt }
        rt.night = s.night
        rt.amb = if (s.night) 0.11f else 1f
        val wantLight = s.ignition && (d.alwaysLit || s.night)
        val fade = if (wantLight) dt / d.startup.lightFade.coerceAtLeast(0.02f) else -dt / 0.45f
        rt.bRaw = (rt.bRaw + fade).coerceIn(0f, 1f)
        // chute de tension au démarreur : l'éclairage baisse puis remonte quand l'alternateur charge
        val dimT = if (s.cranking) 1f - d.startup.crankDim else 1f
        rt.dim += (dimT - rt.dim) * min(1f, dt / (if (s.cranking) 0.07f else 0.25f))
        rt.b = rt.bRaw * rt.dim
        rt.lampTest = s.ignition && rt.ignT < d.startup.lampTest
        val mk = s.mode * 7919 + s.modeSummary.hashCode() and 0x7FFFFFFF
        if (mk != rt.mode) { if (rt.mode >= 0) rt.modeAge = 0f; rt.mode = mk } else rt.modeAge += dt
        if (s.gear != lastGear) { lastGear = s.gear; rt.gearAge = 0f } else rt.gearAge += dt
        rt.limiterBlink = s.limiter && ((rt.t * 8f).toInt() % 2 == 0)
        oilT += ((if (s.running) s.coolant * 1.03f + s.throttle * 6f else s.coolant) - oilT) * min(1f, dt / 25f)
        rt.vals["oilT"] = oilT

        ctx.c = c; ctx.H = H; ctx.s = s; ctx.rt = rt
        // ---------- caches ----------
        val bq = (rt.b * 12f).roundToInt()
        val key = "${r.width().toInt()}x${H.toInt()}|${s.night}|$bq"
        if (key != cacheKey || under == null) {
            cacheKey = key
            val w = r.width().toInt().coerceAtLeast(1); val h = H.toInt().coerceAtLeast(1)
            if (under?.width != w || under?.height != h) {
                under = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                over = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            }
            under!!.eraseColor(0); over!!.eraseColor(0)
            ctx.c = Canvas(under!!); drawUnder()
            ctx.c = Canvas(over!!); drawOver()
            ctx.c = c
        }
        c.save(); c.translate(r.left, r.top)
        c.drawBitmap(under!!, 0f, 0f, p)
        // ---------- couches dynamiques ----------
        d.dynExtra?.invoke(ctx)
        for (sc in d.screens) { val rr = ctx.rect(sc.x, sc.y, sc.w, sc.h); c.save(); c.clipRect(rr); sc.draw(ctx, rr); c.restore() }
        for (dr in d.drums) drum(dr, s)
        for (l in d.lamps) {
            val on = (l.test && lampTesting(l, s)) || (s.ignition && l.on(s, rt))
            ctx.icon(l.k, l.x, l.y, l.size, if (on) l.color else Kit.withAlpha(Ctx.shade(0xFF26272B.toInt(), rt.amb), 0.22f), on)
        }
        for ((i, dl) in d.dials.withIndex()) dialDyn(dl, i, s, dt)
        c.drawBitmap(over!!, 0f, 0f, p)
        c.restore()
    }

    // =====================================================================================
    //  Couche inférieure (statique)
    // =====================================================================================
    private fun drawUnder() {
        val c = ctx.c; val H = ctx.H; val hs = d.housing
        val scale = Matrix().apply { setScale(H, H) }
        val outer = Path(hs.outer(d.aspect)).apply { transform(scale) }
        val open = Path(hs.opening(d.aspect)).apply { transform(scale) }
        val ob = RectF(); outer.computeBounds(ob, true)
        val pb = RectF(); open.computeBounds(pb, true)
        val p = ctx.p
        // ombre portée du boîtier sur la planche
        p.style = Paint.Style.FILL; p.shader = null; p.color = 0
        p.setShadowLayer(H * 0.04f, 0f, H * 0.02f, Kit.withAlpha(0xFF000000.toInt(), 0.8f)); c.drawPath(outer, p); p.clearShadowLayer()
        // matière du boîtier
        p.shader = Materials.shader(hs.kind, hs.texScale * H / 260f, 0f, hs.tint)
        p.color = 0xFFFFFFFF.toInt(); c.drawPath(outer, p)
        // éclairage : lumière zénithale, assombrissement vers le bas
        p.shader = LinearGradient(0f, ob.top, 0f, ob.bottom, intArrayOf(0x38FFFFFF, 0x00FFFFFF, 0x00000000, 0x9A000000.toInt()),
            floatArrayOf(0f, 0.25f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(outer, p)
        if (rt.amb < 1f) { p.shader = null; p.color = Kit.withAlpha(0xFF000000.toInt(), (1f - rt.amb) * 0.93f); c.drawPath(outer, p) }
        // surpiqûres
        hs.stitch?.let { stitchAlong(outer, it, H * 0.028f) }
        // arête du contour extérieur
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.006f
        p.shader = LinearGradient(0f, ob.top, 0f, ob.bottom, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.22f * rt.amb), 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawPath(outer, p); p.style = Paint.Style.FILL; p.shader = null

        // ---------- platine ----------
        c.save(); c.clipPath(open)
        p.color = ctx.amb(hs.plate)
        c.drawRect(pb, p)
        hs.plateKind?.let { k ->
            p.shader = Materials.shader(k, 0.3f * H / 260f, 0f, hs.plateTint); p.alpha = (255 * 0.5f * max(rt.amb, 0.15f)).toInt(); c.drawRect(pb, p); p.alpha = 255; p.shader = null
        }
        p.shader = LinearGradient(0f, pb.top, 0f, pb.bottom, intArrayOf(0x14FFFFFF, 0x00000000, 0x40000000), null, Shader.TileMode.CLAMP)
        c.drawRect(pb, p); p.shader = null
        d.plateExtra?.invoke(ctx)
        for ((l, xy) in d.plateLabels) {
            val col = if (l.lit) ctx.ink(l.color ?: 0xFFDADADA.toInt(), null) else ctx.amb(l.color ?: 0xFFDADADA.toInt())
            ctx.text(l.text, xy[0], xy[1], l.size, col, l.font, l.align, glow = if (l.lit) ctx.glowOf(col, 0.6f) else 0, italic = l.italic, spacing = l.spacing)
        }
        for (sc in d.screens) if (sc.behind) screenBg(sc)
        for (dl in d.dials) dialStatic(dl)
        for (sc in d.screens) if (!sc.behind) screenBg(sc)
        d.overlayExtra?.invoke(ctx)
        c.restore()
        // lèvre de l'ouverture
        p.style = Paint.Style.STROKE; p.strokeWidth = H * hs.lipW
        p.shader = LinearGradient(0f, pb.top, 0f, pb.bottom, intArrayOf(ctx.amb(0xFF46474C.toInt()), ctx.amb(0xFF101012.toInt()), ctx.amb(0xFF2A2B2F.toInt())),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(open, p)
        p.strokeWidth = H * hs.lipW * 0.3f
        p.shader = LinearGradient(0f, pb.top, 0f, pb.bottom, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.35f * rt.amb), 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawPath(open, p)
        p.shader = null; p.style = Paint.Style.FILL
    }

    /** Surpiqûres le long d'un contour, à distance « inset » vers l'intérieur. */
    private fun stitchAlong(path: Path, col: Int, inset: Float) {
        val c = ctx.c; val p = ctx.p
        val b = RectF(); path.computeBounds(b, true)
        val reg = Region(); reg.setPath(path, Region(b.left.toInt() - 2, b.top.toInt() - 2, b.right.toInt() + 2, b.bottom.toInt() + 2))
        val pm = PathMeasure(path, true)
        val pos = FloatArray(2); val tan = FloatArray(2)
        val step = ctx.H * 0.03f; val len = step * 0.62f
        val seam = Path(); var first = true
        do {
            var dd = 0f
            val L = pm.length
            while (dd < L) {
                pm.getPosTan(dd, pos, tan)
                var nx = -tan[1]; var ny = tan[0]
                if (!reg.contains((pos[0] + nx * inset).toInt(), (pos[1] + ny * inset).toInt())) { nx = -nx; ny = -ny }
                val x = pos[0] + nx * inset; val y = pos[1] + ny * inset
                // rainure de couture
                val sx = pos[0] + nx * inset * 0.45f; val sy = pos[1] + ny * inset * 0.45f
                if (first) { seam.moveTo(sx, sy); first = false } else seam.lineTo(sx, sy)
                // point de couture : fil légèrement en relief, trous aux extrémités
                p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.shader = null
                p.strokeWidth = ctx.H * 0.0075f
                p.color = Kit.withAlpha(0xFF000000.toInt(), 0.55f)
                c.drawLine(x - tan[0] * len / 2 + ctx.H * 0.002f, y - tan[1] * len / 2 + ctx.H * 0.003f, x + tan[0] * len / 2 + ctx.H * 0.002f, y + tan[1] * len / 2 + ctx.H * 0.003f, p)
                p.strokeWidth = ctx.H * 0.0055f; p.color = ctx.amb(col, max(rt.amb, 0.12f) * (0.85f + 0.15f * ny.coerceIn(-1f, 1f)))
                c.drawLine(x - tan[0] * len / 2, y - tan[1] * len / 2, x + tan[0] * len / 2, y + tan[1] * len / 2, p)
                p.strokeWidth = ctx.H * 0.0018f; p.color = Kit.withAlpha(0xFFFFFFFF.toInt(), 0.35f * rt.amb)
                c.drawLine(x - tan[0] * len * 0.3f, y - tan[1] * len * 0.3f - ctx.H * 0.001f, x + tan[0] * len * 0.2f, y + tan[1] * len * 0.2f - ctx.H * 0.001f, p)
                dd += step
            }
            first = true
        } while (pm.nextContour())
        p.style = Paint.Style.STROKE; p.strokeWidth = ctx.H * 0.004f; p.color = Kit.withAlpha(0xFF000000.toInt(), 0.5f)
        c.drawPath(seam, p)
        p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
    }

    // ---------- cadran (statique) ----------
    private fun dialStatic(dl: Dial) {
        val c = ctx.c; val H = ctx.H; val p = ctx.p
        val cx = dl.cx * H; val cy = dl.cy * H; val R = dl.R * H
        p.color = 0xFFFFFFFF.toInt()
        if (!dl.inset) {
            val off = dl.tube * R
            val bcy = cy + off; val rb = R + off
            // lunette
            if (dl.bezel != Bez.NONE) bezel(cx, bcy, rb, rb + dl.bezelW * R, dl.bezel, dl.bezelCol)
            // paroi du fût, vue plongeante : la paroi basse est visible et éclairée
            c.save(); val cl = Path().apply { addCircle(cx, bcy, rb, Path.Direction.CW) }; c.clipPath(cl)
            p.style = Paint.Style.FILL
            p.shader = LinearGradient(0f, bcy - rb, 0f, bcy + rb,
                intArrayOf(ctx.amb(Ctx.shade(dl.tubeCol, 0.35f)), ctx.amb(dl.tubeCol), ctx.amb(Ctx.lighten(dl.tubeCol, 0.22f))),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, bcy, rb, p)
            // stries du moulage de la paroi
            p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.006f
            for (k in 1..3) { p.color = Kit.withAlpha(0xFFFFFFFF.toInt(), 0.035f * rt.amb); c.drawCircle(cx, cy + off * (k / 4f), R + off * (k / 4f), p) }
            if (dl.light == Light.TRANS && rt.b > 0f) {   // fuite de lumière du cadran sur la paroi
                p.strokeWidth = off * 1.2f; p.color = Kit.withAlpha(dl.lit ?: dl.print, 0.05f * rt.b * (if (rt.night) 1f else 0.3f))
                c.drawCircle(cx, cy + off * 0.5f, R + off * 0.6f, p)
            }
            p.style = Paint.Style.FILL
            c.restore()
        }
        // ---------- cadran ----------
        c.save()
        val face = Path().apply { addCircle(cx, cy, R, Path.Direction.CW) }
        c.clipPath(face)
        p.style = Paint.Style.FILL; p.color = 0xFFFFFFFF.toInt()
        val fEdge = dl.faceEdge ?: Ctx.shade(dl.face, 0.72f)
        val faceLit = if (rt.b > 0f && dl.light == Light.FLOOD && rt.night) 0.25f * rt.b else 0f
        p.shader = RadialGradient(cx - R * 0.12f, cy - R * 0.28f, R * 1.35f,
            intArrayOf(ctx.amb(Ctx.lighten(dl.face, 0.06f), rt.amb + faceLit), ctx.amb(dl.face, rt.amb + faceLit), ctx.amb(fEdge, rt.amb + faceLit * 0.5f)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        if (!dl.inset) c.drawCircle(cx, cy, R, p)
        dl.faceLit?.let { fl -> if (rt.b > 0f) {
            p.shader = RadialGradient(cx, cy - R * 0.1f, R * 1.1f, Kit.withAlpha(fl, rt.b * (if (rt.night) 0.95f else 0.18f)), Kit.withAlpha(Ctx.shade(fl, 0.7f), rt.b * (if (rt.night) 0.8f else 0.1f)), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, R, p) } }
        dl.faceTex?.let { k ->
            p.shader = Materials.shader(k, dl.faceTexScale * H / 260f, 0f, 0)
            p.alpha = (255 * dl.faceTexAlpha * max(rt.amb, 0.2f)).toInt(); if (!dl.inset) c.drawCircle(cx, cy, R, p); p.alpha = 255
        }
        if (dl.light == Light.FLOOD && rt.b > 0f && rt.night) {
            // ampoules d'inondation : deux points chauds en haut du cadran, éclairage inégal
            for (sx in floatArrayOf(-0.55f, 0.55f)) {
                p.shader = RadialGradient(cx + sx * R, cy - R * 0.9f, R * 1.1f, Kit.withAlpha(0xFFFFD9A0.toInt(), 0.16f * rt.b), 0x00FFD9A0, Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, R, p)
            }
        }
        p.shader = null
        // zone rouge en bande
        if (!dl.red.isNaN()) dl.redBand?.let { rb ->
            val rm = R * (rb[0] + rb[1]) / 2f; val w = R * (rb[1] - rb[0])
            p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeCap = Paint.Cap.BUTT
            val col = ctx.ink(dl.redCol, dl.redCol, dl.light)
            p.color = col
            if (dl.light == Light.TRANS) p.setShadowLayer(w * 0.6f, 0f, 0f, ctx.glowOf(dl.redCol, 0.8f))
            val a1 = dl.ang(dl.red); val a2 = dl.ang(dl.max)
            c.drawArc(RectF(cx - rm, cy - rm, cx + rm, cy + rm), min(a1, a2), abs(a2 - a1), false, p)
            p.clearShadowLayer(); p.style = Paint.Style.FILL
        }
        // graduations
        val drawn = ArrayList<Float>()
        for (t in dl.ticks) {
            val from = if (t.from.isNaN()) dl.min else t.from
            val to = if (t.to.isNaN()) dl.max else t.to
            var v = from
            var guard = 0
            while (v <= to + 1e-3f && guard++ < 1000) {
                if (drawn.none { abs(it - v) < min(t.step * 0.01f, abs(dl.max - dl.min) * 0.002f) }) {
                    drawn += v
                    val a = dl.ang(v)
                    val base = t.color ?: if (!dl.red.isNaN() && v >= dl.red - 1e-3f) dl.redCol else dl.print
                    val litc = if (base == dl.redCol) dl.redCol else (dl.lit ?: base)
                    val fl = 0.55f + 0.45f * (-sin(Kit.rad(a))).coerceIn(-1f, 1f)
                    p.color = ctx.ink(base, litc, dl.light, fl)
                    p.style = Paint.Style.STROKE; p.strokeWidth = t.w * R; p.strokeCap = if (t.round) Paint.Cap.ROUND else Paint.Cap.BUTT
                    if (dl.light == Light.TRANS) p.setShadowLayer(R * 0.018f, 0f, 0f, ctx.glowOf(litc, 0.7f)) else p.clearShadowLayer()
                    c.drawLine(Kit.px(cx, t.r0 * R, a), Kit.py(cy, t.r0 * R, a), Kit.px(cx, t.r1 * R, a), Kit.py(cy, t.r1 * R, a), p)
                }
                v += t.step
            }
        }
        p.clearShadowLayer(); p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        // chiffres
        for (n in dl.nums) {
            val from = if (n.from.isNaN()) dl.min else n.from
            val to = if (n.to.isNaN()) dl.max else n.to
            var v = from; var i = 0
            while (v <= to + 1e-3f && i < 200) {
                if (i !in n.skip) {
                    val a = dl.ang(v)
                    val base = n.color ?: if (!dl.red.isNaN() && v >= dl.red - 1e-3f) dl.redCol else dl.print
                    val litc = if (base == dl.redCol) dl.redCol else (dl.lit ?: base)
                    val fl = 0.55f + 0.45f * (-sin(Kit.rad(a))).coerceIn(-1f, 1f)
                    val col = ctx.ink(base, litc, dl.light, fl)
                    val x = Kit.px(dl.cx, n.r * dl.R, a); val y = Kit.py(dl.cy, n.r * dl.R, a)
                    if (n.radial) {
                        c.save(); c.rotate(a + 90f, x * H, y * H)
                        ctx.text(n.fmt(v), x, y, n.size * dl.R, col, n.font, glow = if (dl.light == Light.TRANS) ctx.glowOf(litc, 0.55f) else 0, italic = n.italic, scaleX = n.scaleX)
                        c.restore()
                    } else ctx.text(n.fmt(v), x, y, n.size * dl.R, col, n.font, glow = if (dl.light == Light.TRANS) ctx.glowOf(litc, 0.55f) else 0, italic = n.italic, scaleX = n.scaleX)
                }
                v += n.step; i++
            }
        }
        for (l in dl.labels) {
            val base = l.color ?: dl.print
            val col = if (l.lit) ctx.ink(base, if (base == dl.redCol) dl.redCol else (dl.lit ?: base), dl.light) else ctx.amb(base)
            ctx.text(l.text, dl.cx + l.dx * dl.R, dl.cy + l.dy * dl.R, l.size * dl.R, col, l.font, l.align,
                glow = if (l.lit && dl.light == Light.TRANS) ctx.glowOf(col, 0.5f) else 0, italic = l.italic, spacing = l.spacing)
        }
        dl.extra?.invoke(ctx, dl)
        // ombre interne projetée par le bord du fût (lumière zénithale)
        if (!dl.inset) {
            p.color = 0xFFFFFFFF.toInt()
            p.shader = RadialGradient(cx, cy + R * 0.16f, R * 1.16f, intArrayOf(0x00000000, 0x00000000, Kit.withAlpha(0xFF000000.toInt(), 0.62f)),
                floatArrayOf(0f, 0.78f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, R, p); p.shader = null
        }
        c.restore()
    }

    /** Lunette métallique ou plastique (anneau torique). */
    private fun bezel(cx: Float, cy: Float, r0: Float, r1: Float, kind: Bez, col: Int) {
        val c = ctx.c; val p = ctx.p
        val rm = (r0 + r1) / 2f; val w = r1 - r0
        p.style = Paint.Style.STROKE; p.strokeWidth = w
        // ombre de contact sur la platine
        p.color = 0; p.setShadowLayer(w * 0.8f, 0f, w * 0.5f, Kit.withAlpha(0xFF000000.toInt(), 0.7f))
        c.drawCircle(cx, cy, rm, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        val a = rt.amb
        val cols: IntArray = when (kind) {
            Bez.CHROME -> intArrayOf(0xFF6E7075.toInt(), 0xFFF4F5F7.toInt(), 0xFF9A9CA2.toInt(), 0xFF2A2B2E.toInt(), 0xFFB9BBC0.toInt(), 0xFFFFFFFF.toInt(),
                0xFF55575C.toInt(), 0xFF1E1F22.toInt(), 0xFFA5A7AC.toInt(), 0xFF6E7075.toInt())
            Bez.SATIN -> intArrayOf(0xFF8E9095.toInt(), 0xFFD6D8DC.toInt(), 0xFFA4A6AB.toInt(), 0xFF6A6C70.toInt(), 0xFFC2C4C8.toInt(), 0xFFDCDEE2.toInt(),
                0xFF7C7E83.toInt(), 0xFF5E6064.toInt(), 0xFFB0B2B6.toInt(), 0xFF8E9095.toInt())
            Bez.GUN -> intArrayOf(0xFF3A3B3F.toInt(), 0xFF8A8C92.toInt(), 0xFF4A4B50.toInt(), 0xFF1A1B1E.toInt(), 0xFF6A6C70.toInt(), 0xFF9A9CA2.toInt(),
                0xFF2A2B2E.toInt(), 0xFF141517.toInt(), 0xFF5A5B60.toInt(), 0xFF3A3B3F.toInt())
            Bez.PAINT -> intArrayOf(Ctx.shade(col, 0.8f), Ctx.lighten(col, 0.35f), col, Ctx.shade(col, 0.6f), Ctx.lighten(col, 0.2f), Ctx.lighten(col, 0.4f),
                Ctx.shade(col, 0.7f), Ctx.shade(col, 0.5f), col, Ctx.shade(col, 0.8f))
            else -> intArrayOf(0xFF1A1A1D.toInt(), 0xFF3C3D42.toInt(), 0xFF202124.toInt(), 0xFF0C0C0D.toInt(), 0xFF2C2D31.toInt(), 0xFF46474C.toInt(),
                0xFF16171A.toInt(), 0xFF0A0A0B.toInt(), 0xFF27282C.toInt(), 0xFF1A1A1D.toInt())
        }
        val sh = SweepGradient(cx, cy, IntArray(cols.size) { Ctx.shade(cols[it], a) }, null)
        sh.setLocalMatrix(Matrix().apply { setRotate(-118f, cx, cy) })
        p.shader = sh; c.drawCircle(cx, cy, rm, p)
        // profil torique : arêtes sombres, crête claire
        p.shader = RadialGradient(cx, cy, r1, intArrayOf(0x00000000, Kit.withAlpha(0xFF000000.toInt(), 0.55f), 0x00000000, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.22f * a),
            0x00000000, Kit.withAlpha(0xFF000000.toInt(), 0.6f)),
            floatArrayOf(0f, r0 / r1, (r0 + w * 0.3f) / r1, (r0 + w * 0.42f) / r1, (r0 + w * 0.7f) / r1, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rm, p)
        p.shader = null
        // fil de lumière sur l'arête intérieure haute
        p.strokeWidth = w * 0.12f; p.color = Kit.withAlpha(0xFFFFFFFF.toInt(), (if (kind == Bez.CHROME) 0.7f else 0.3f) * a)
        p.strokeCap = Paint.Cap.ROUND
        c.drawArc(RectF(cx - r0 - w * 0.12f, cy - r0 - w * 0.12f, cx + r0 + w * 0.12f, cy + r0 + w * 0.12f), 205f, 70f, false, p)
        p.strokeCap = Paint.Cap.BUTT; p.style = Paint.Style.FILL
    }

    private fun screenBg(sc: Screen) {
        val c = ctx.c; val p = ctx.p
        val r = ctx.rect(sc.x, sc.y, sc.w, sc.h)
        val rad = ctx.u(sc.corner)
        if (sc.bezel) {
            p.style = Paint.Style.FILL; p.shader = null; p.color = ctx.amb(0xFF050506.toInt())
            val o = ctx.u(0.008f)
            c.drawRoundRect(RectF(r.left - o, r.top - o, r.right + o, r.bottom + o), rad + o, rad + o, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = ctx.u(0.003f)
            p.shader = LinearGradient(0f, r.top - o, 0f, r.bottom + o, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.18f * rt.amb), Kit.withAlpha(0xFFFFFFFF.toInt(), 0.04f * rt.amb), Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(r.left - o, r.top - o, r.right + o, r.bottom + o), rad + o, rad + o, p)
            p.style = Paint.Style.FILL; p.shader = null
        }
        val b = rt.b
        when (sc.kind) {
            ScreenKind.LCD_POS -> {
                // cristaux liquides positifs : fond gris-vert réfléchissant le jour, rétroéclairé la nuit
                val day = Ctx.shade(0xFF8F9686.toInt(), rt.amb)
                p.color = Kit.mix(day, Ctx.shade(sc.tint, 0.55f), b * (if (rt.night) 0.9f else 0.25f))
                c.drawRoundRect(r, rad, rad, p)
                p.shader = LinearGradient(0f, r.top, 0f, r.bottom, 0x30FFFFFF, 0x20000000, Shader.TileMode.CLAMP); c.drawRoundRect(r, rad, rad, p); p.shader = null
            }
            ScreenKind.LCD_NEG, ScreenKind.DOT, ScreenKind.VFD -> {
                p.color = Kit.mix(0xFF060505.toInt(), Ctx.shade(sc.tint, 0.08f), b)
                c.drawRoundRect(r, rad, rad, p)
                if (sc.kind == ScreenKind.DOT && b > 0f) {
                    p.color = Kit.withAlpha(sc.tint, 0.05f * b)
                    val st = ctx.u(0.0075f)
                    var y = r.top + st; while (y < r.bottom) { var x = r.left + st; while (x < r.right) { c.drawCircle(x, y, st * 0.28f, p); x += st }; y += st }
                }
            }
            ScreenKind.TFT -> {
                p.shader = LinearGradient(0f, r.top, 0f, r.bottom, 0xFF07080A.toInt(), 0xFF020203.toInt(), Shader.TileMode.CLAMP)
                c.drawRoundRect(r, rad, rad, p); p.shader = null
            }
            ScreenKind.NONE -> {}
        }
    }

    // =====================================================================================
    //  Couche supérieure (statique) : reflets des verres, ombre de visière
    // =====================================================================================
    private fun drawOver() {
        val c = ctx.c; val H = ctx.H; val p = ctx.p; val hs = d.housing
        val open = Path(hs.opening(d.aspect)).apply { transform(Matrix().apply { setScale(H, H) }) }
        val pb = RectF(); open.computeBounds(pb, true)
        c.save(); c.clipPath(open); p.color = 0xFFFFFFFF.toInt()
        // ombre de visière (contact) sur la partie haute
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, pb.top, 0f, pb.top + H * hs.visor, intArrayOf(Kit.withAlpha(0xFF000000.toInt(), 0.72f), Kit.withAlpha(0xFF000000.toInt(), 0.25f), 0x00000000),
            floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(pb, p)
        // reflets propres à chaque verre de cadran (lentille légèrement bombée)
        val g = d.glass
        for (dl in d.dials) if (!dl.inset && dl.lens > 0f) {
            val cx = dl.cx * H; val cy = dl.cy * H; val R = dl.R * H
            val k = g * dl.lens * (if (rt.night) 0.12f else 1f)
            val cres = Path().apply { addCircle(cx, cy, R * 0.97f, Path.Direction.CW) }
            val cut = Path().apply { addCircle(cx + R * 0.16f, cy + R * 0.22f, R * 0.98f, Path.Direction.CW) }
            cres.op(cut, Path.Op.DIFFERENCE)
            p.shader = LinearGradient(cx - R, cy - R, cx, cy, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.30f * k), 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawPath(cres, p)
            // reflet de fenêtre (pare-brise) : tache allongée en haut à droite
            c.save(); c.rotate(-28f, cx + R * 0.42f, cy - R * 0.52f)
            p.shader = RadialGradient(cx + R * 0.42f, cy - R * 0.52f, R * 0.42f, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.16f * k), 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.scale(1f, 0.32f, cx + R * 0.42f, cy - R * 0.52f)
            c.drawCircle(cx + R * 0.42f, cy - R * 0.52f, R * 0.42f, p)
            c.restore()
        }
        // arête de chaque verre : la tranche du verre accroche la lumière en haut à gauche et en bas à droite,
        // elle assombrit le reste du pourtour (épaisseur vue en biais)
        for (dl in d.dials) if (!dl.inset && dl.lens > 0f && dl.bezel != Bez.NONE) {
            val cx = dl.cx * H; val cy = dl.cy * H; val R = dl.R * H * (1f + dl.tube) + dl.bezelW * dl.R * H * 0.1f
            val k = g * dl.lens * (if (rt.night) 0.15f else 1f)
            p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.022f
            val sw = SweepGradient(cx, cy + dl.tube * dl.R * H,
                intArrayOf(Kit.withAlpha(0xFF000000.toInt(), 0.35f), Kit.withAlpha(0xFFFFFFFF.toInt(), 0.10f * k), Kit.withAlpha(0xFF000000.toInt(), 0.3f),
                    Kit.withAlpha(0xFFFFFFFF.toInt(), 0.55f * k), Kit.withAlpha(0xFFFFFFFF.toInt(), 0.12f * k), Kit.withAlpha(0xFF000000.toInt(), 0.35f)),
                floatArrayOf(0f, 0.12f, 0.45f, 0.62f, 0.72f, 1f))
            p.shader = sw; c.drawCircle(cx, cy + dl.tube * dl.R * H, R, p)
            p.style = Paint.Style.FILL; p.shader = null
        }
        // reflet du pare-brise : bandeau doux en haut du verre, coupé net par le cadre du pare-brise
        run {
            val k = g * (if (rt.night) 0.1f else 1f)
            c.save(); c.skew(-0.35f, 0f)
            val y0 = pb.top + pb.height() * 0.04f; val y1 = pb.top + pb.height() * 0.22f
            p.shader = LinearGradient(0f, y0, 0f, y1, intArrayOf(Kit.withAlpha(0xFFDDE6F0.toInt(), 0.075f * k), Kit.withAlpha(0xFFDDE6F0.toInt(), 0.03f * k), 0x00FFFFFF),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            val sx = pb.left + pb.width() * 0.55f + (y0 * 0.35f)
            c.drawRect(sx, y0, sx + pb.width() * 0.32f, y1, p)
            p.shader = null; c.restore()
        }
        // grand verre du combiné : voile diagonal, frange de Fresnel en bas
        val k = g * (if (rt.night) 0.15f else 1f)
        p.shader = LinearGradient(pb.left, pb.top, pb.left + pb.width() * 0.6f, pb.bottom,
            intArrayOf(0x00FFFFFF, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.07f * k), 0x00FFFFFF, 0x00FFFFFF, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.045f * k), 0x00FFFFFF),
            floatArrayOf(0f, 0.2f, 0.34f, 0.68f, 0.78f, 0.88f), Shader.TileMode.CLAMP)
        c.drawRect(pb, p)
        p.shader = LinearGradient(0f, pb.bottom - H * 0.12f, 0f, pb.bottom, 0x00FFFFFF, Kit.withAlpha(0xFFB8C4D0.toInt(), 0.07f * k), Shader.TileMode.CLAMP)
        c.drawRect(pb, p)
        p.shader = null
        c.restore()
    }

    // =====================================================================================
    //  Aiguilles (dynamique)
    // =====================================================================================
    private fun valueOf(dl: Dial, s: ClusterState): Float = dl.value?.invoke(s, rt) ?: when (dl.q) {
        Q.RPM -> s.rpm / 1000f
        Q.SPEED -> s.speed
        Q.COOLANT -> s.coolant
        Q.FUEL -> s.fuel
        Q.OIL_T -> oilT
        Q.OIL_P -> if (s.running) (1.0f + s.rpm / 1000f * 0.85f - (oilT - 60f) / 90f).coerceIn(0.8f, 6.2f) else 0f
        Q.BOOST -> s.boost
        Q.VOLT -> if (s.cranking) 10.6f else if (s.running) 14.1f else 12.4f
        Q.NONE -> dl.min
    }

    /**
     * Autotest des voyants, échelonné comme sur les voitures : la plupart s'éteignent à la fin du test,
     * l'airbag un peu plus tard, le voyant moteur (et EPC) reste allumé tant que le moteur ne tourne pas
     * (contrôle d'ampoule OBD), éventuellement quelques secondes après le démarrage.
     */
    private fun lampTesting(l: Lamp, s: ClusterState): Boolean {
        if (!s.ignition) return false
        val st = d.startup
        return when (l.k) {
            Icons.K.AIRBAG -> rt.ignT < st.lampTest + st.airbagExtra
            Icons.K.ENGINE, Icons.K.EPC -> rt.ignT < st.lampTest || !s.running || s.runTime < st.milAfterStart
            else -> rt.lampTest
        }
    }

    private val drive = FloatArray(d.dials.size) { Float.NaN }
    private val driveV = FloatArray(d.dials.size)

    /** Moteur pas-à-pas : profil trapézoïdal (accélération puis freinage bornés), arrêt net sans rebond. */
    private fun stepTo(i: Int, target: Float, dt: Float): Float {
        val st = d.startup
        var pos = drive[i]; var v = driveV[i]
        val n = 4; val h = dt / n
        repeat(n) {
            val e = target - pos
            val vWant = kotlin.math.sign(e) * min(st.slew, kotlin.math.sqrt(2f * st.accel * kotlin.math.abs(e) * 0.9f))
            val dv = (vWant - v).coerceIn(-st.accel * h, st.accel * h)
            v += dv; pos += v * h
            if (kotlin.math.abs(target - pos) < 0.04f && kotlin.math.abs(v) < 8f) { pos = target; v = 0f }
        }
        drive[i] = pos; driveV[i] = v
        return pos
    }

    /** Galvanomètre à noyau d'air / câble : ressort amorti (sous-amorti) avec petite inertie. */
    private fun airTo(i: Int, target: Float, dt: Float, k: Float): Float {
        val c = 2f * kotlin.math.sqrt(k) * d.startup.airDamping
        var pos = drive[i]; var v = driveV[i]
        val n = 6; val h = dt / n
        repeat(n) { val a = k * (target - pos) - c * v; v += a * h; pos += v * h }
        drive[i] = pos; driveV[i] = v
        return pos
    }

    private fun dialDyn(dl: Dial, i: Int, s: ClusterState, dt: Float) {
        val st = d.startup
        val powered = s.ignition || dl.mechanical
        val rest = if (dl.restAt.isNaN()) dl.min else dl.restAt
        var target = if (powered) valueOf(dl, s) else rest
        target = target.coerceIn(min(dl.min, dl.max) - (dl.max - dl.min) * 0.02f, max(dl.min, dl.max) * 1.02f)
        val slow = dl.q == Q.COOLANT || dl.q == Q.FUEL || dl.q == Q.OIL_T
        if (slow && st.gaugeTau > 0f) {
            if (smooth[i].isNaN()) smooth[i] = rest
            smooth[i] += (target - smooth[i]) * (1f - exp(-dt / st.gaugeTau)); target = smooth[i]
        }
        var ang = dl.ang(target)
        val a0 = dl.ang(dl.min); val dir = if (dl.sweep >= 0f) 1f else -1f
        // balayage d'autotest : montée en butée haute, court maintien, retour (pas-à-pas)
        if (st.sweep > 0f && dl.sweeps && s.ignition) {
            val tt = rt.ignT - st.sweepDelay
            val up = st.sweep * 0.5f
            if (tt in 0f..(up + st.sweepHold)) ang = dl.ang(dl.max)
            else if (tt in 0f..(st.sweep + st.sweepHold)) ang = a0
        }
        // recalage des pas-à-pas : passage sous le zéro contre la butée à la mise du contact et à la coupure
        if (st.home > 0f && st.stepper && !dl.mechanical && !dl.inset) {
            if ((s.ignition && rt.ignT < 0.32f) || (!s.ignition && rt.offT in 0.9f..1.25f)) ang = a0 - dir * st.home
        }
        if (drive[i].isNaN()) { drive[i] = dl.ang(rest); driveV[i] = 0f }
        val deg = when {
            dl.mechanical && !st.stepper -> {   // câble : flottement de l'aimant entraîné
                val wob = if (target > dl.min + 1f) (sin(rt.t * 9.3f) * 0.5f + sin(rt.t * 23.7f) * 0.35f) * 0.9f else 0f
                airTo(i, ang + wob, dt, dl.needle.stiffness)
            }
            st.stepper -> stepTo(i, ang, dt)
            else -> airTo(i, ang, dt, dl.needle.stiffness)
        }
        dl.dyn?.invoke(ctx, dl)
        drawNeedle(dl, deg)
        drawHub(dl)
        dl.top?.invoke(ctx, dl)
    }

    private val nm = Matrix()
    private fun drawNeedle(dl: Dial, deg: Float) {
        val c = ctx.c; val H = ctx.H; val p = ctx.p; val n = dl.needle
        val cx = dl.cx * H; val cy = dl.cy * H; val R = dl.R * H
        val L = n.len * R; val T = n.tail * R
        val body = nBody.apply {
            reset()
            moveTo(-T, -n.tailW * R / 2)
            lineTo(0f, -n.w0 * R / 2)
            lineTo(L, -n.w1 * R / 2)
            if (n.round) quadTo(L + n.w1 * R, 0f, L, n.w1 * R / 2) else lineTo(L, n.w1 * R / 2)
            lineTo(0f, n.w0 * R / 2)
            lineTo(-T, n.tailW * R / 2)
            close()
            if (n.weight > 0f) addCircle(-T * 0.85f, 0f, n.weight * R, Path.Direction.CW)
        }
        nm.reset(); nm.setRotate(deg); nm.postTranslate(cx, cy)
        val path = nPath.apply { set(body); transform(nm) }
        if (dl.light == Light.EMISSIVE) {   // aiguille virtuelle : pixels de l'écran, sans relief ni ombre
            if (rt.b <= 0f) return
            p.shader = null; p.style = Paint.Style.FILL; p.color = 0
            p.setShadowLayer(R * 0.04f, 0f, 0f, Kit.withAlpha(n.color, rt.b * 0.7f)); c.drawPath(path, p); p.clearShadowLayer()
            p.color = Kit.withAlpha(n.color, rt.b); c.drawPath(path, p)
            return
        }
        // ombre portée sur le cadran : décalée vers le bas (lumière zénithale), floue selon la hauteur de l'aiguille
        p.style = Paint.Style.FILL; p.shader = null; p.color = 0x00000000
        val hh = n.height * R
        p.setShadowLayer(hh * 0.9f + 1f, hh * 0.35f, hh, Kit.withAlpha(0xFF000000.toInt(), 0.62f * (0.35f + 0.65f * rt.amb)))
        c.drawPath(path, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        val lit = n.lit && rt.b > 0f
        val base = if (lit) Kit.mix(Ctx.shade(n.color, rt.amb), Ctx.lighten(n.color, 0.15f), rt.b * (if (rt.night) 1f else 0.4f))
                   else Ctx.shade(n.color, max(rt.amb, if (dl.light == Light.FLOOD) rt.b * 0.5f else 0f))
        if (lit) { p.color = 0; p.setShadowLayer(R * 0.05f, 0f, 0f, Kit.withAlpha(n.color, rt.b * (if (rt.night) 0.85f else 0.3f))); c.drawPath(path, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt() }
        // corps : arête centrale claire (aiguille en V), flancs plus sombres
        // dégradé recréé seulement quand la teinte ou la taille changent (allumage, nuit), sinon simplement réorienté
        val nc = needleCache.getOrPut(dl) { NeedleShade() }
        if (nc.g == null || nc.base != base || nc.r != R) {
            nc.base = base; nc.r = R
            nc.g = LinearGradient(0f, -n.w0 * R / 2, 0f, n.w0 * R / 2,
                intArrayOf(Ctx.shade(base, 0.62f), Ctx.lighten(base, 0.28f), base, Ctx.shade(base, 0.5f)), floatArrayOf(0f, 0.42f, 0.58f, 1f), Shader.TileMode.CLAMP)
        }
        val g = nc.g!!
        g.setLocalMatrix(nm); p.shader = g
        c.drawPath(path, p); p.shader = null
        n.tipColor?.let { tc ->
            val tb = if (lit) Kit.mix(Ctx.shade(tc, rt.amb), tc, rt.b) else Ctx.shade(tc, rt.amb)
            val wa = n.w0 + (n.w1 - n.w0) * n.tipFrom
            val tip = nTip.apply { reset(); moveTo(L * n.tipFrom, -wa * R / 2); lineTo(L, -n.w1 * R / 2); lineTo(L, n.w1 * R / 2); lineTo(L * n.tipFrom, wa * R / 2); close(); transform(nm) }
            p.color = tb; c.drawPath(tip, p)
        }
        if (lit) {   // conduit de lumière : filet lumineux au centre
            p.style = Paint.Style.STROKE; p.strokeWidth = n.w1 * R * 0.6f; p.strokeCap = Paint.Cap.ROUND
            p.color = Kit.withAlpha(Ctx.lighten(n.color, 0.6f), rt.b * (if (rt.night) 0.9f else 0.45f))
            val x0 = L * 0.2f; val x1 = L * 0.97f
            val pts = nPts; pts[0] = x0; pts[1] = 0f; pts[2] = x1; pts[3] = 0f; nm.mapPoints(pts)
            c.drawLine(pts[0], pts[1], pts[2], pts[3], p)
            p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        }
    }

    private class NeedleShade { var base = 0; var r = 0f; var g: LinearGradient? = null }
    private class HubSprite { var key = -1; var bmp: Bitmap? = null; var half = 0f }
    private val needleCache = java.util.IdentityHashMap<Dial, NeedleShade>()
    private val hubCache = java.util.IdentityHashMap<Dial, HubSprite>()
    private val nBody = Path(); private val nPath = Path(); private val nTip = Path(); private val nPts = FloatArray(4)

    /** Moyeu : statique sauf l'éclairage ; rendu une fois dans une petite image puis recopié à chaque image. */
    private fun drawHub(dl: Dial) {
        val h = dl.hub
        if (h.kind == HubKind.NONE) return
        val H = ctx.H
        val cx = dl.cx * H; val cy = dl.cy * H; val r = h.r * dl.R * H
        val key = (max(rt.amb, 0.18f) * 200f).roundToInt() * 100000 + H.roundToInt()
        val sp = hubCache.getOrPut(dl) { HubSprite() }
        if (sp.key != key || sp.bmp == null) {
            sp.key = key; sp.half = ceil(r * 1.9f)
            val sz = (sp.half * 2).toInt().coerceAtLeast(2)
            val b = sp.bmp?.takeIf { it.width == sz } ?: Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
            b.eraseColor(0); sp.bmp = b
            val keep = ctx.c
            ctx.c = Canvas(b).apply { translate(sp.half - cx, sp.half - cy) }
            drawHubRaw(dl)
            ctx.c = keep
        }
        ctx.p.shader = null; ctx.p.color = 0xFFFFFFFF.toInt()
        ctx.c.drawBitmap(sp.bmp!!, cx - sp.half, cy - sp.half, ctx.p)
    }

    private fun drawHubRaw(dl: Dial) {
        val h = dl.hub
        val c = ctx.c; val H = ctx.H; val p = ctx.p
        val cx = dl.cx * H; val cy = dl.cy * H; val r = h.r * dl.R * H
        p.style = Paint.Style.FILL; p.color = 0
        p.setShadowLayer(r * 0.35f, r * 0.12f, r * 0.3f, Kit.withAlpha(0xFF000000.toInt(), 0.7f)); c.drawCircle(cx, cy, r, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        val a = max(rt.amb, 0.18f)
        when (h.kind) {
            HubKind.CHROME -> {
                val sh = SweepGradient(cx, cy, intArrayOf(0xFF8A8C90.toInt(), 0xFFF6F6F8.toInt(), 0xFF5A5C60.toInt(), 0xFFD0D2D6.toInt(), 0xFF3A3B3F.toInt(), 0xFF8A8C90.toInt()).map { Ctx.shade(it, a) }.toIntArray(), null)
                p.shader = sh; c.drawCircle(cx, cy, r, p)
                p.shader = RadialGradient(cx - r * 0.3f, cy - r * 0.35f, r * 0.9f, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.6f * a), 0x00FFFFFF, Shader.TileMode.CLAMP); c.drawCircle(cx, cy, r, p)
            }
            else -> {
                val col = if (h.kind == HubKind.PAINT) h.color else h.color
                p.shader = RadialGradient(cx - r * 0.32f, cy - r * 0.4f, r * 1.5f,
                    intArrayOf(Ctx.shade(Ctx.lighten(col, if (h.kind == HubKind.FLAT) 0.08f else 0.3f), a), Ctx.shade(col, a), Ctx.shade(col, a * 0.45f)),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, r, p)
                if (h.kind != HubKind.FLAT) {   // reflet spéculaire du dôme
                    p.shader = RadialGradient(cx - r * 0.35f, cy - r * 0.45f, r * 0.38f, Kit.withAlpha(0xFFFFFFFF.toInt(), 0.55f * a), 0x00FFFFFF, Shader.TileMode.CLAMP)
                    c.drawCircle(cx - r * 0.35f, cy - r * 0.45f, r * 0.38f, p)
                }
            }
        }
        p.shader = null
        h.ring?.let { rc -> p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.14f; p.color = Ctx.shade(rc, a); c.drawCircle(cx, cy, r * 0.93f, p) }
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.06f; p.color = Kit.withAlpha(0xFF000000.toInt(), 0.6f); c.drawCircle(cx, cy, r, p)
        p.style = Paint.Style.FILL
    }

    // ---------- tambours de totalisateur ----------
    private fun drum(dr: Drum, s: ClusterState) {
        val c = ctx.c; val p = ctx.p
        val value = if (dr.trip) s.trip else s.odometer
        val n = dr.digits
        val cw = dr.w / n
        val total = if (dr.tenths) value * 10.0 else value
        val r = ctx.rect(dr.x, dr.y, dr.w, dr.h)
        p.style = Paint.Style.FILL; p.shader = null; p.color = ctx.amb(0xFF020202.toInt()); p.clearShadowLayer()
        c.drawRect(RectF(r.left - ctx.u(0.004f), r.top - ctx.u(0.004f), r.right + ctx.u(0.004f), r.bottom + ctx.u(0.004f)), p)
        var carry = (total - floor(total)).toFloat()
        var rest = floor(total).toLong()
        for (k in n - 1 downTo 0) {
            val digit = (rest % 10).toInt(); rest /= 10
            val frac = if (k == n - 1) carry else (if (carry > 0f && (total.toLong() % pow10(n - 1 - k)) == pow10(n - 1 - k) - 1) carry else 0f)
            val cell = ctx.rect(dr.x + k * cw + 0.002f, dr.y, cw - 0.004f, dr.h)
            val last = dr.tenths && k == n - 1
            val bg = if (last) dr.ink else dr.bg; val ink = if (last) dr.bg else dr.ink
            c.save(); c.clipRect(cell); p.color = 0xFFFFFFFF.toInt()
            p.shader = LinearGradient(0f, cell.top, 0f, cell.bottom, intArrayOf(Ctx.shade(bg, 0.25f * rt.amb), ctx.amb(bg), Ctx.shade(bg, 0.25f * rt.amb)),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(cell, p); p.shader = null
            val inkc = ctx.ink(ink, null, Light.FLOOD)
            val yc = dr.y + dr.h / 2 - frac * dr.h
            ctx.text("$digit", dr.x + (k + 0.5f) * cw, yc, dr.h * 0.78f, inkc, Fonts.dinCond)
            ctx.text("${(digit + 1) % 10}", dr.x + (k + 0.5f) * cw, yc + dr.h, dr.h * 0.78f, inkc, Fonts.dinCond)
            // ombre de courbure du tambour
            p.shader = LinearGradient(0f, cell.top, 0f, cell.bottom, intArrayOf(0x90000000.toInt(), 0x00000000, 0x00000000, 0x90000000.toInt()), floatArrayOf(0f, 0.3f, 0.7f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(cell, p); p.shader = null
            c.restore()
        }
        carry = 0f
    }

    private fun pow10(k: Int): Long { var r = 1L; repeat(k) { r *= 10 }; return r }
}
