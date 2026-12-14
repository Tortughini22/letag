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
import fr.motorsim.ui.material.Materials.Kind as MK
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
    private val cs = ControlStyles.of(spec)
    private val solex = spec.id == "velosolex_3800"
    /** Éclairage de nuit (grille rétroéclairée des pommeaux BMW). */
    var night = false
        set(v) { if (field != v) { field = v; invalidate() } }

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

    // ------------------------------------------------------------------ rendu
    private val M = fr.motorsim.ui.material.Materials
    private var bg: android.graphics.Bitmap? = null
    private var sx = 0f; private var sy = 0f; private var vx = 0f; private var vy = 0f; private var lastT = 0L

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        bg = if (w > 0 && h > 0) android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { drawStatic(Canvas(it), w.toFloat(), h.toFloat()) } else null
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        bg?.let { c.drawBitmap(it, 0f, 0f, null) }
        if (solex) { drawSolex(c, W, H); return }
        // levier affiché : suit la main avec l'inertie du pommeau ; relâché au point mort, le ressort de
        // rappel le recentre dans le plan 3-4 avec un léger dépassement ; l'enclenchement « claque » au cran
        val now = android.os.SystemClock.uptimeMillis()
        val first = lastT == 0L
        val dt = if (first) 0f else ((now - lastT) / 1000f).coerceIn(0f, 0.05f); lastT = now
        if (first) { sx = gx; sy = gy; vx = 0f; vy = 0f } else if (dt > 0f) {
            // en main : suivi ferme ; relâché : ressort de rappel latéral (léger dépassement), axe avant/arrière amorti
            val k = if (dragging) 2600f else 520f
            val cx = 2f * kotlin.math.sqrt(k) * (if (dragging) 0.9f else 0.55f); val cy = 2f * kotlin.math.sqrt(k) * 0.9f
            val n = 4; val h = dt / n
            repeat(n) {
                vx += ((gx - sx) * k - vx * cx) * h; sx += vx * h
                vy += ((gy - sy) * k - vy * cy) * h; sy += vy * h
                if (sy > 1f) { sy = 1f; vy = -vy * 0.25f }; if (sy < -1f) { sy = -1f; vy = -vy * 0.25f }
            }
        }
        if (abs(gx - sx) + abs(gy - sy) > 0.002f || abs(vx) + abs(vy) > 0.02f) postInvalidateOnAnimation()
        val kx = colX(sx); val ky = rowY(sy)
        // levier « parapluie » (2CV) : la tige sort de la planche de bord vers le conducteur ; tiré, le pommeau
        // se rapproche (plus gros, plus bas à l'écran) ; poussé, il s'éloigne vers la planche (plus petit)
        val r = W * 0.15f * cs.knobSize * (if (umbrella) 1f + 0.2f * sy else 1f)
        when {
            cs.gate -> drawGateStem(c, kx, ky, r)
            cs.boot == CtlStyle.Boot.BELLOWS -> drawBellows(c, kx, ky, r, W, H)
            cs.boot != CtlStyle.Boot.NONE -> drawBoot(c, kx, ky, r, W, H)
        }
        drawKnob(c, kx, ky, r)
        // repères discrets des rapports (aide de jeu, gravés dans la console)
        tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCondBold; tp.textSize = colSpacing() * 0.26f
        // 2CV : pas de repères sur la planche ; le schéma AR/1/2/3/4 est imprimé sur le compteur Jaeger
        if (!umbrella) for (g in gates) {
            val x = colX(g.x.toFloat()); val y = rowY(g.y * 1.36f) + tp.textSize * 0.35f
            val on = g.gear == engaged && engaged != 0
            tp.color = 0x50FFFFFF; c.drawText(if (g.gear < 0) "R" else "${g.gear}", x, y + 1.5f, tp)
            tp.color = if (on) 0xFFF2F2F2.toInt() else 0xFF050506.toInt(); c.drawText(if (g.gear < 0) "R" else "${g.gear}", x, y, tp)
        }
        if (spec.trans.reverseLockout != "none") {
            tp.textSize = colSpacing() * 0.13f; tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCond; tp.color = 0xFF6A6C72.toInt()
            c.drawText(if (spec.trans.reverseLockout == "lift") "R : bague à soulever" else "R : levier à enfoncer", W / 2, H * 0.955f, tp)
        }
    }

    // ---------- fond : console, garniture, grille (mis en cache)
    private fun drawStatic(c: Canvas, W: Float, H: Float) {
        val box = RectF(W * 0.03f, H * 0.02f, W * 0.97f, H * 0.98f); val rr = W * 0.07f
        p.style = Paint.Style.FILL; p.shader = null
        if (solex) { drawSolexBg(c, W, H); return }
        if (cs.paintedDash != 0) {
            p.shader = LinearGradient(0f, box.top, 0f, box.bottom, fr.motorsim.ui.cluster.photo.Ctx.lighten(cs.paintedDash, 0.12f), fr.motorsim.ui.cluster.photo.Ctx.shade(cs.paintedDash, 0.55f), Shader.TileMode.CLAMP)
            c.drawRoundRect(box, rr, rr, p)
            p.shader = M.shader(MK.PLASTIC_GRAIN, W / 1400f, 0f, 0xFF808080.toInt()); p.alpha = 60
            fr.motorsim.ui.cluster.Kit.multiply(p); c.drawRoundRect(box, rr, rr, p); p.xfermode = null; p.alpha = 255
            // arête supérieure de la planche de bord (le levier sort de la face verticale)
            p.shader = LinearGradient(0f, box.top, 0f, box.top + H * 0.12f, intArrayOf(0x60FFFFFF, 0x10FFFFFF, 0x30000000), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(box.left, box.top, box.right, box.top + H * 0.12f, p)
        } else {
            p.shader = M.shader(cs.console, W / 520f, 0f, cs.consoleTint); c.drawRoundRect(box, rr, rr, p)
        }
        // lumière d'habitacle : zénith clair, bas sombre, vignettage
        p.shader = LinearGradient(0f, box.top, 0f, box.bottom, intArrayOf(0x30FFFFFF, 0x00000000, if (cs.paintedDash != 0) 0x50000000 else 0x90000000.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(box, rr, rr, p)
        p.shader = RadialGradient(W / 2, H * 0.45f, maxOf(W, H) * 0.75f, 0x00000000, if (cs.paintedDash != 0) 0x60000000 else 0xA0000000.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(box, rr, rr, p); p.shader = null
        if (cs.console == MK.LEATHER || cs.console == MK.ALCANTARA) stitchRect(c, RectF(box.left + W * 0.035f, box.top + W * 0.035f, box.right - W * 0.035f, box.bottom - W * 0.035f), rr * 0.8f, W)
        // lèvre de la console
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.01f
        p.shader = LinearGradient(0f, box.top, 0f, box.bottom, 0x50FFFFFF, 0x30000000, Shader.TileMode.CLAMP); c.drawRoundRect(box, rr, rr, p)
        p.shader = null; p.style = Paint.Style.FILL
        val bx = W / 2; val by = if (umbrella) holeY() else H / 2; val br = bootR() * (if (umbrella) 0.3f else if (cs.boot == CtlStyle.Boot.BELLOWS) 0.74f else 1f)
        if (cs.gate) { drawGatePlate(c, W, H); return }
        // ombre de contact du soufflet et garniture de l'ouverture
        p.color = 0; p.setShadowLayer(W * 0.03f, 0f, W * 0.015f, 0xC0000000.toInt()); c.drawCircle(bx, by, br * 1.02f, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        when (cs.trim) {
            0 -> Kit.metalRing(c, bx, by, br * 1.04f, br * 0.07f)
            1 -> { p.style = Paint.Style.STROKE; p.strokeWidth = br * 0.08f
                p.shader = android.graphics.SweepGradient(bx, by, intArrayOf(0xFF8C8E94.toInt(), 0xFF4A4C50.toInt(), 0xFFB4B6BC.toInt(), 0xFF505256.toInt(), 0xFF8C8E94.toInt()), null)
                c.drawCircle(bx, by, br * 1.04f, p); p.shader = null; p.style = Paint.Style.FILL }
            2 -> { p.style = Paint.Style.STROKE; p.strokeWidth = br * 0.08f; p.shader = LinearGradient(0f, by - br, 0f, by + br, 0xFF3A3A3E.toInt(), 0xFF050506.toInt(), Shader.TileMode.CLAMP)
                c.drawCircle(bx, by, br * 1.04f, p); p.shader = null; p.style = Paint.Style.FILL }
        }
        p.color = 0xFF050506.toInt(); c.drawCircle(bx, by, br, p)
    }

    private fun bootR() = minOf(width, height) * 0.37f
    private val umbrella get() = cs.boot == CtlStyle.Boot.BELLOWS && cs.paintedDash != 0
    /** sortie de la tige dans la planche de bord (2CV) */
    private fun holeY() = height * 0.12f

    private fun stitchRect(c: Canvas, r: RectF, rr: Float, W: Float) {
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.006f
        p.color = 0x70000000; p.pathEffect = null; c.drawRoundRect(RectF(r.left, r.top + W * 0.004f, r.right, r.bottom + W * 0.004f), rr, rr, p)
        p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(W * 0.022f, W * 0.012f), 0f); p.strokeWidth = W * 0.0065f; p.color = cs.stitch
        c.drawRoundRect(r, rr, rr, p); p.pathEffect = null; p.style = Paint.Style.FILL
    }

    // ---------- grille ouverte (Ferrari) : plaque chromée ajourée
    private fun drawGatePlate(c: Canvas, W: Float, H: Float) {
        val pad = colSpacing() * 0.55f
        val plate = RectF(colX(minCol.toFloat()) - pad, rowY(-1f) - pad, colX(maxCol.toFloat()) + pad, rowY(1f) + pad)
        val rr = pad * 0.6f
        p.color = 0; p.setShadowLayer(W * 0.025f, 0f, W * 0.02f, 0xD0000000.toInt()); c.drawRoundRect(plate, rr, rr, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        p.shader = LinearGradient(plate.left, plate.top, plate.right * 0.6f, plate.bottom, intArrayOf(0xFFF4F5F7.toInt(), 0xFF8E9096.toInt(), 0xFFD8DADE.toInt(), 0xFF5C5E64.toInt(), 0xFFC4C6CB.toInt()), floatArrayOf(0f, 0.3f, 0.5f, 0.75f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(plate, rr, rr, p)
        p.shader = M.shader(MK.BRUSHED_ALU, W / 700f, 0f, 0); p.alpha = 70
        fr.motorsim.ui.cluster.Kit.multiply(p); c.drawRoundRect(plate, rr, rr, p); p.xfermode = null; p.alpha = 255; p.shader = null
        // vis de fixation
        for ((x, y) in listOf(plate.left + rr * 0.6f to plate.top + rr * 0.6f, plate.right - rr * 0.6f to plate.top + rr * 0.6f, plate.left + rr * 0.6f to plate.bottom - rr * 0.6f, plate.right - rr * 0.6f to plate.bottom - rr * 0.6f)) {
            p.shader = RadialGradient(x - rr * 0.05f, y - rr * 0.05f, rr * 0.2f, 0xFFE8E8EA.toInt(), 0xFF404246.toInt(), Shader.TileMode.CLAMP); c.drawCircle(x, y, rr * 0.16f, p); p.shader = null
            p.color = 0xFF202226.toInt(); p.strokeWidth = rr * 0.04f; c.drawLine(x - rr * 0.1f, y, x + rr * 0.1f, y, p)
        }
        // couloirs : arête biseautée claire en bas, ombre profonde en haut
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        val sw = colSpacing() * 0.2f
        p.strokeWidth = sw * 1.35f; p.color = 0xFF5A5C60.toInt(); drawGrid(c)
        c.save(); c.translate(0f, sw * 0.12f); p.strokeWidth = sw * 1.15f; p.color = 0xFFF0F1F3.toInt(); drawGrid(c); c.restore()
        p.strokeWidth = sw; p.color = 0xFF030304.toInt(); drawGrid(c)
        p.strokeWidth = sw * 0.5f; p.color = 0xFF0E0E10.toInt(); c.save(); c.translate(0f, sw * 0.2f); drawGrid(c); c.restore()
        p.style = Paint.Style.FILL
    }

    private fun drawGateStem(c: Canvas, kx: Float, ky: Float, r: Float) {
        // tige chromée : sort du couloir (plus proche de l'œil, donc plus bas à l'écran) et monte vers le pommeau
        val sx = kx; val sy = ky + r * 1.25f
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = r * 0.34f; p.color = 0x90000000.toInt(); c.drawLine(sx + r * 0.08f, sy, kx + r * 0.25f, ky + r * 0.3f, p)
        p.strokeWidth = r * 0.26f
        p.shader = LinearGradient(kx - r * 0.13f, 0f, kx + r * 0.13f, 0f, intArrayOf(0xFF6A6C70.toInt(), 0xFFF8F8FA.toInt(), 0xFF9A9CA0.toInt(), 0xFF2A2C30.toInt()), floatArrayOf(0f, 0.35f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawLine(sx, sy, kx, ky, p); p.shader = null; p.style = Paint.Style.FILL
    }

    // ---------- soufflet cuir / caoutchouc : cône plissé déformé par la position du levier
    private fun drawBoot(c: Canvas, kx: Float, ky: Float, r: Float, W: Float, H: Float) {
        val bx = W / 2; val by = H / 2; val br = bootR()
        val rubber = cs.boot == CtlStyle.Boot.RUBBER
        val ox = kx - bx; val oy = ky - by; val off = kotlin.math.hypot(ox, oy).coerceAtLeast(1e-3f)
        val clip = Path().apply { addCircle(bx, by, br, Path.Direction.CW) }
        c.save(); c.clipPath(clip)
        p.style = Paint.Style.FILL
        p.shader = M.shader(if (rubber) MK.RUBBER else MK.LEATHER, W / 900f, 0f, cs.bootCol); c.drawCircle(bx, by, br, p)
        // volume du cône : lumière venant du haut-gauche, cœur sombre autour de la tige
        p.shader = RadialGradient(kx, ky, br * 1.25f, intArrayOf(0xC0000000.toInt(), 0x30000000, 0x00000000, 0x80000000.toInt()), floatArrayOf(0f, 0.25f, 0.7f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(bx, by, br, p)
        p.shader = LinearGradient(bx - br, by - br, bx + br, by + br, 0x38FFFFFF, 0x40000000, Shader.TileMode.CLAMP); c.drawCircle(bx, by, br, p)
        // lobe de lumière sur le flanc haut-gauche du cône (volume du soufflet)
        val lx = (kx + bx - br * 0.7f) / 2; val ly = (ky + by - br * 0.75f) / 2
        p.shader = RadialGradient(lx, ly, br * 0.7f, intArrayOf(if (rubber) 0x26FFFFFF else 0x3CFFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP); c.drawCircle(bx, by, br, p)
        // le cuir plonge sous la garniture : bord assombri
        p.shader = RadialGradient(bx, by, br, intArrayOf(0x00000000, 0x00000000, 0xC0000000.toInt()), floatArrayOf(0f, 0.78f, 1f), Shader.TileMode.CLAMP); c.drawCircle(bx, by, br, p); p.shader = null
        // plis : quelques grands plis souples et irréguliers (ombre floue + reflet flou + pli marqué) ;
        // côté vers lequel penche le levier = cuir tassé (plis profonds), côté opposé = cuir tendu (plis effacés)
        val n = if (rubber) 8 else 11
        val rc = r * 0.62f
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        val blurA = android.graphics.BlurMaskFilter(W * 0.014f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        val blurB = android.graphics.BlurMaskFilter(W * 0.006f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        for (k in 0 until n) {
            val jit = ((k * 73 + 17) % 29) / 29f
            val a = (k + 0.2f + 0.6f * jit) / n * 2 * Math.PI.toFloat()
            val ca = kotlin.math.cos(a); val sa = kotlin.math.sin(a)
            val press = ((ca * ox + sa * oy) / (br * 0.8f)).coerceIn(-1f, 1f)
            val strength = (0.5f + 0.5f * press).coerceIn(0.08f, 1f) * (0.7f + 0.3f * jit)
            val reach = 0.72f + 0.25f * (((k * 41 + 5) % 17) / 17f)
            val ex = bx + br * reach * ca; val ey = by + br * reach * sa
            val sx = kx + rc * ca; val sy = ky + rc * sa
            val bend = (if (k % 2 == 0) 1f else -1f) * br * (0.05f + 0.08f * jit) * (0.5f + strength)
            val mx = (ex + sx) / 2 - sa * bend; val my = (ey + sy) / 2 + ca * bend
            val path = Path().apply { moveTo(sx, sy); quadTo(mx, my, ex, ey) }
            val lit = (-0.6f * ca - 0.8f * sa).coerceIn(-1f, 1f)
            val nx = -sa; val ny = ca  // normale au pli
            p.maskFilter = blurA; p.strokeWidth = W * 0.03f * (0.6f + strength)
            c.save(); c.translate(nx * W * 0.012f, ny * W * 0.012f); p.color = Kit.withAlpha(0xFF000000.toInt(), 0.8f * strength); c.drawPath(path, p); c.restore()
            p.maskFilter = blurB; p.strokeWidth = W * 0.016f * (0.6f + strength)
            c.save(); c.translate(-nx * W * 0.01f, -ny * W * 0.01f); p.color = Kit.withAlpha(0xFFFFFFFF.toInt(), (if (rubber) 0.1f else 0.22f) * strength * (0.55f + 0.45f * lit)); c.drawPath(path, p); c.restore()
            p.maskFilter = null; p.strokeWidth = W * 0.0035f; p.color = Kit.withAlpha(0xFF000000.toInt(), 0.5f * strength); c.drawPath(path, p)
        }
        // bourrelets de compression autour du col, côté où le cuir est tassé
        if (off > br * 0.15f) {
            val dir = Math.toDegrees(kotlin.math.atan2(oy, ox).toDouble()).toFloat()
            for (k in 1..3) {
                val rr = rc + W * 0.03f * k
                p.maskFilter = blurA; p.strokeWidth = W * 0.02f; p.color = Kit.withAlpha(0xFF000000.toInt(), 0.35f)
                c.drawArc(RectF(kx - rr, ky - rr + W * 0.008f, kx + rr, ky + rr + W * 0.008f), dir - 50f, 100f, false, p)
                p.maskFilter = blurB; p.strokeWidth = W * 0.008f; p.color = 0x22FFFFFF
                c.drawArc(RectF(kx - rr, ky - rr, kx + rr, ky + rr), dir - 45f, 90f, false, p)
            }
            p.maskFilter = null
        }
        // coutures des quatre panneaux (cuir)
        if (!rubber) for (k in 0 until 4) {
            val a = (k * 90f + 45f) * Math.PI.toFloat() / 180f
            val ca = kotlin.math.cos(a); val sa = kotlin.math.sin(a)
            val path = Path().apply { moveTo(kx + rc * ca, ky + rc * sa); quadTo((kx + bx) / 2 + br * 0.5f * ca, (ky + by) / 2 + br * 0.5f * sa, bx + br * ca, by + br * sa) }
            p.strokeWidth = W * 0.012f; p.color = 0x90000000.toInt(); c.drawPath(path, p)
            p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(W * 0.016f, W * 0.01f), 0f)
            for (sd in listOf(-1f, 1f)) { c.save(); c.translate(-sa * W * 0.012f * sd, ca * W * 0.012f * sd); p.strokeWidth = W * 0.0055f; p.color = cs.stitch; c.drawPath(path, p); c.restore() }
            p.pathEffect = null
        }
        c.restore()
        // col serré sous le pommeau
        p.style = Paint.Style.FILL; p.shader = RadialGradient(kx - rc * 0.3f, ky - rc * 0.3f, rc * 1.2f, 0xFF2A2A2E.toInt(), 0xFF050506.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(kx, ky + r * 0.12f, rc, p); p.shader = null
    }

    // ---------- soufflet en accordéon (2CV) : anneaux de caoutchouc
    private fun drawBellows(c: Canvas, kx: Float, ky: Float, r: Float, W: Float, H: Float) {
        if (umbrella) { drawUmbrella(c, kx, ky, r, W, H); return }
        val bx = W / 2; val by = H / 2; val br = bootR() * 0.7f
        val n = 7
        for (i in 0 until n) {
            val t = i / (n - 1f)
            val cx = bx + (kx - bx) * t; val cy = by + (ky - by) * t; val rr = br + (r * 0.5f - br) * t
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(cx - rr * 0.3f, cy - rr * 0.4f, rr * 1.2f, intArrayOf(0xFF3A3A3C.toInt(), 0xFF161617.toInt(), 0xFF050505.toInt()), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, rr, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.005f; p.color = 0x38FFFFFF
            c.drawArc(RectF(cx - rr * 0.94f, cy - rr * 0.94f, cx + rr * 0.94f, cy + rr * 0.94f), 200f, 120f, false, p)
        }
        p.style = Paint.Style.FILL
        // tige chromée entre soufflet et pommeau
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.18f; p.strokeCap = Paint.Cap.ROUND
        p.shader = LinearGradient(kx - r * 0.1f, 0f, kx + r * 0.1f, 0f, 0xFFE8E8EA.toInt(), 0xFF505256.toInt(), Shader.TileMode.CLAMP)
        c.drawLine(kx, ky + r * 0.6f, kx, ky, p); p.shader = null; p.style = Paint.Style.FILL
    }

    /** 2CV : soufflet accordéon court à la sortie de la planche, puis tige chromée qui vient vers l'œil
     *  (épaisseur croissante = perspective) ; latéralement la tige pivote autour de son axe dans la planche. */
    private fun drawUmbrella(c: Canvas, kx: Float, ky: Float, r: Float, W: Float, H: Float) {
        val bx = W / 2; val by = holeY(); val br = bootR() * 0.3f
        val n = 5
        for (i in 0 until n) {
            val t = i / (n - 1f) * 0.22f
            val cx = bx + (kx - bx) * t; val cy = by + (ky - by) * t; val rr = br * (1f - 0.5f * t / 0.22f)
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(cx - rr * 0.3f, cy - rr * 0.4f, rr * 1.2f, intArrayOf(0xFF3A3A3C.toInt(), 0xFF161617.toInt(), 0xFF050505.toInt()), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, rr, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.004f; p.color = 0x38FFFFFF
            c.drawArc(RectF(cx - rr * 0.94f, cy - rr * 0.94f, cx + rr * 0.94f, cy + rr * 0.94f), 200f, 120f, false, p)
        }
        val sx = bx + (kx - bx) * 0.22f; val sy = by + (ky - by) * 0.22f
        // ombre de la tige sur la planche peinte
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = r * 0.2f; p.color = 0x50000000; c.drawLine(sx + r * 0.1f, sy + r * 0.12f, kx + r * 0.3f, ky + r * 0.45f, p)
        // tige à section croissante (trois tronçons)
        for (k in 0 until 3) {
            val t0 = k / 3f; val t1 = (k + 1) / 3f
            val x0 = sx + (kx - sx) * t0; val y0 = sy + (ky - sy) * t0; val x1 = sx + (kx - sx) * t1; val y1 = sy + (ky - sy) * t1
            val w = r * (0.10f + 0.06f * t1)
            p.strokeWidth = w
            p.shader = LinearGradient(x0 - w, 0f, x0 + w, 0f, intArrayOf(0xFF5A5C60.toInt(), 0xFFF2F3F5.toInt(), 0xFF8A8C90.toInt(), 0xFF2A2C30.toInt()), floatArrayOf(0f, 0.35f, 0.6f, 1f), Shader.TileMode.CLAMP)
            c.drawLine(x0, y0, x1, y1, p)
        }
        p.shader = null; p.style = Paint.Style.FILL
    }

    // ---------- pommeaux
    private fun drawKnob(c: Canvas, x: Float, y: Float, r0: Float) {
        p.style = Paint.Style.FILL; p.shader = null
        val r = when (cs.knob) { CtlStyle.Knob.SMALL_BALL -> r0 * 0.62f; CtlStyle.Knob.TALL -> r0 * 0.92f; else -> r0 }
        val oval = when (cs.knob) { CtlStyle.Knob.OVOID -> RectF(x - r * 0.9f, y - r * 1.05f, x + r * 0.9f, y + r * 1.05f)
            CtlStyle.Knob.TEARDROP -> RectF(x - r * 0.86f, y - r * 0.95f, x + r * 0.86f, y + r * 1.2f)
            else -> RectF(x - r, y - r, x + r, y + r) }
        if (cs.knob == CtlStyle.Knob.SMALL_BALL || cs.knob == CtlStyle.Knob.TALL) {
            // tige visible sous le pommeau
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = r * 0.32f
            p.shader = LinearGradient(x - r * 0.15f, 0f, x + r * 0.15f, 0f, intArrayOf(0xFF303034.toInt(), 0xFFB0B2B6.toInt(), 0xFF101012.toInt()), null, Shader.TileMode.CLAMP)
            c.drawLine(x, y + r * 1.6f, x, y, p); p.shader = null; p.style = Paint.Style.FILL
        }
        if (cs.collar) {
            // bague de verrouillage de marche arrière sous le pommeau
            val cy = y + r * 0.85f
            p.color = 0; p.setShadowLayer(r * 0.15f, 0f, r * 0.1f, 0xA0000000.toInt()); c.drawOval(RectF(x - r * 0.62f, cy - r * 0.2f, x + r * 0.62f, cy + r * 0.25f), p); p.clearShadowLayer()
            p.color = 0xFFFFFFFF.toInt(); p.shader = LinearGradient(x - r * 0.6f, 0f, x + r * 0.6f, 0f, intArrayOf(0xFF505256.toInt(), 0xFFE6E7EA.toInt(), 0xFF8A8C90.toInt(), 0xFF2A2C30.toInt()), floatArrayOf(0f, 0.35f, 0.6f, 1f), Shader.TileMode.CLAMP)
            c.drawOval(RectF(x - r * 0.62f, cy - r * 0.2f, x + r * 0.62f, cy + r * 0.25f), p); p.shader = null
        }
        // ombre portée (le pommeau est haut au-dessus de la console)
        p.color = 0; p.setShadowLayer(r * 0.35f, r * 0.22f, r * 0.45f, 0xC8000000.toInt()); c.drawOval(oval, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        val path = Path().apply { addOval(oval, Path.Direction.CW) }
        when (cs.knob) {
            CtlStyle.Knob.GOLF4 -> { sphere(c, oval, 0xFF2E2E32.toInt(), 0xFF070708.toInt(), 0.55f); leatherOver(c, path, oval, 0xFF1A1A1C.toInt(), 0.5f); pattern(c, x, y, r * 0.52f, 0xFFC4C6CC.toInt()) }
            CtlStyle.Knob.PEUGEOT -> { sphere(c, oval, 0xFF38383C.toInt(), 0xFF0A0A0B.toInt(), 0.5f); Kit.metalRing(c, x, y, r * 0.97f, r * 0.12f); pattern(c, x, y, r * 0.52f, 0xFFDADDE2.toInt()) }
            else -> when (cs.knobMat) {
                CtlStyle.KnobMat.ALU, CtlStyle.KnobMat.CHROME -> {
                    // aluminium tourné : reflets anisotropes concentriques + point spéculaire
                    p.shader = android.graphics.SweepGradient(x, y, intArrayOf(0xFFB8BBC0.toInt(), 0xFFF4F5F7.toInt(), 0xFF8A8D92.toInt(), 0xFFDCDEE2.toInt(), 0xFF7A7D82.toInt(), 0xFFE8E9EC.toInt(), 0xFFB8BBC0.toInt()), null)
                    c.drawOval(oval, p)
                    p.shader = RadialGradient(x - r * 0.35f, y - r * 0.4f, r * 1.5f, intArrayOf(0x50FFFFFF, 0x00000000, 0x70000000), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP); c.drawOval(oval, p)
                    p.shader = M.shader(MK.BRUSHED_ALU, r / 260f, 0f, 0); p.alpha = 60
                    fr.motorsim.ui.cluster.Kit.multiply(p); c.drawOval(oval, p); p.xfermode = null; p.alpha = 255
                    p.shader = RadialGradient(x - r * 0.38f, y - r * 0.45f, r * 0.35f, 0xD0FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP); c.drawOval(oval, p); p.shader = null
                    pattern(c, x, y, r * 0.5f, 0xFF1A1C20.toInt())
                }
                CtlStyle.KnobMat.LEATHER -> { leatherOver(c, path, oval, cs.knobCol, 1f); seam(c, oval, r); pattern(c, x, y, r * 0.46f, litPattern()) }
                CtlStyle.KnobMat.LEATHER_ALU -> {
                    leatherOver(c, path, oval, cs.knobCol, 1f); seam(c, oval, r)
                    val cap = RectF(x - r * 0.62f, y - r * 0.66f, x + r * 0.62f, y + r * 0.58f)
                    p.shader = android.graphics.SweepGradient(x, y, intArrayOf(0xFFB0B3B8.toInt(), 0xFFF2F3F5.toInt(), 0xFF7E8186.toInt(), 0xFFE2E3E6.toInt(), 0xFFB0B3B8.toInt()), null); c.drawOval(cap, p)
                    p.shader = RadialGradient(x - r * 0.25f, y - r * 0.3f, r * 0.3f, 0xB0FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP); c.drawOval(cap, p); p.shader = null
                    p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.03f; p.color = 0x90000000.toInt(); c.drawOval(cap, p); p.style = Paint.Style.FILL
                    pattern(c, x, y - r * 0.04f, r * 0.36f, 0xFF15171A.toInt())
                }
                CtlStyle.KnobMat.BLACK -> {
                    sphere(c, oval, 0xFF3A3A3E.toInt(), 0xFF050506.toInt(), 0.45f)
                    p.shader = RadialGradient(x - r * 0.4f, y - r * 0.48f, r * 0.28f, 0xE0FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP); c.drawOval(oval, p); p.shader = null
                    if (cs.knob != CtlStyle.Knob.MUSHROOM) pattern(c, x, y + r * 0.05f, r * 0.48f, 0xFFE8E8E8.toInt())
                    else { p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.05f; p.color = 0x50FFFFFF; c.drawCircle(x, y, r * 0.7f, p); p.style = Paint.Style.FILL }
                }
                CtlStyle.KnobMat.WOOD -> {
                    // Bois lamellé-collé (Carrera GT, consigne V14) : vu d'en haut, les strates horizontales d'un dôme
                    // apparaissent comme des anneaux de hauteur alternativement clairs et foncés, séparés par de fins
                    // joints de colle ; le sommet est décalé vers l'arrière (on voit le pommeau un peu de face).
                    // Fil du bois orienté dans une seule direction, vernis satiné. Essence et nombre de plis : hyp.
                    c.save(); c.clipPath(path)
                    val n = 11
                    var acc = 0f; val th = FloatArray(n) { 0.6f + 0.8f * (((it * 53 + 11) % 17) / 17f) }; val tot = th.sum()
                    for (k in 0 until n) {
                        val t = acc / tot; acc += th[k]; val rr = r * (1.02f - t * 0.98f)
                        val cy = y - r * 0.48f * t * t
                        val tone = if (k % 2 == 0) 0xFFD4AA74.toInt() else (if (k % 4 == 1) 0xFFB07E48.toInt() else 0xFFA87240.toInt())
                        val ring = RectF(x - rr, cy - rr * (oval.height() / oval.width()), x + rr, cy + rr * (oval.height() / oval.width()))
                        p.color = tone; c.drawOval(ring, p)
                        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.008f; p.color = 0x70381E0A; c.drawOval(ring, p); p.style = Paint.Style.FILL
                    }
                    // fil du bois : stries fines orientées (même direction dans tous les plis)
                    p.style = Paint.Style.STROKE
                    for (k in 0 until 26) {
                        val yy = y - r + r * 2f * ((k * 37) % 26) / 26f
                        p.strokeWidth = r * (0.006f + 0.006f * ((k * 7) % 3)); p.color = Kit.withAlpha(0xFF3A2008.toInt(), 0.10f + 0.06f * ((k * 5) % 3))
                        c.drawLine(x - r, yy, x + r, yy + r * 0.06f * (((k * 3) % 5) - 2), p)
                    }
                    p.style = Paint.Style.FILL
                    // volume : bords assombris, vernis satiné
                    p.shader = RadialGradient(x - r * 0.2f, y - r * 0.3f, r * 1.25f, intArrayOf(0x00000000, 0x00000000, 0xA0180C02.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP); c.drawOval(oval, p)
                    p.shader = null; c.restore()
                    p.shader = RadialGradient(x - r * 0.36f, y - r * 0.46f, r * 0.42f, 0x90FFF4E0.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP); c.drawOval(oval, p); p.shader = null
                }
            }
        }
        // arête du pommeau
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.025f; p.color = 0x60000000; c.drawOval(oval, p); p.style = Paint.Style.FILL
    }

    private fun litPattern() = if (cs.patternLit && night) 0xFFFF8A3A.toInt() else cs.patternCol

    private fun sphere(c: Canvas, o: RectF, hi: Int, lo: Int, k: Float) {
        p.shader = RadialGradient(o.centerX() - o.width() * 0.18f, o.centerY() - o.height() * 0.22f, o.width() * 0.75f, intArrayOf(hi, Kit.mix(hi, lo, k), lo), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawOval(o, p); p.shader = null
    }

    private fun leatherOver(c: Canvas, path: Path, o: RectF, tint: Int, a: Float) {
        c.save(); c.clipPath(path)
        p.shader = M.shader(MK.LEATHER, o.width() / 380f, 0f, tint); p.alpha = (255 * a).toInt(); c.drawOval(o, p); p.alpha = 255
        p.shader = RadialGradient(o.centerX() - o.width() * 0.2f, o.centerY() - o.height() * 0.25f, o.width() * 0.8f, intArrayOf(0x40FFFFFF, 0x00000000, 0xB0000000.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawOval(o, p); p.shader = null; c.restore()
    }

    private fun seam(c: Canvas, o: RectF, r: Float) {
        // couture équatoriale du pommeau cuir
        val s = RectF(o.left + r * 0.12f, o.top + r * 0.12f, o.right - r * 0.12f, o.bottom - r * 0.12f)
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.045f; p.color = 0x80000000.toInt(); c.drawArc(s, 20f, 140f, false, p)
        p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(r * 0.08f, r * 0.05f), 0f); p.strokeWidth = r * 0.022f; p.color = cs.stitch
        c.drawArc(RectF(s.left + r * 0.04f, s.top + r * 0.04f, s.right - r * 0.04f, s.bottom - r * 0.04f), 20f, 140f, false, p)
        p.pathEffect = null; p.style = Paint.Style.FILL
    }

    private fun drawGrid(c: Canvas) {
        c.drawLine(colX(minCol.toFloat()), rowY(0f), colX(maxCol.toFloat()), rowY(0f), p)
        for (g in gates) c.drawLine(colX(g.x.toFloat()), rowY(0f), colX(g.x.toFloat()), rowY(g.y.toFloat()), p)
    }

    /** Schéma de grille gravé ou imprimé sur le dessus du pommeau. */
    private fun pattern(c: Canvas, x: Float, y: Float, s: Float, col: Int) {
        val sp = s * 2f / (cols + 0.5f)
        fun gxp(cx: Int) = x + (cx - (minCol + maxCol) / 2f) * sp
        val lit = col == 0xFFFF8A3A.toInt()
        p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.06f; p.strokeCap = Paint.Cap.ROUND; p.color = col
        if (lit) p.setShadowLayer(s * 0.12f, 0f, 0f, 0xC0FF6A10.toInt())
        c.drawLine(gxp(minCol), y, gxp(maxCol), y, p)
        for (g in gates) c.drawLine(gxp(g.x), y, gxp(g.x), y + g.y * s * 0.5f, p)
        tp.textSize = s * 0.3f; tp.color = col; tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCondBold
        for (g in gates) c.drawText(if (g.gear < 0) "R" else "${g.gear}", gxp(g.x), y + g.y * s * 0.78f + tp.textSize * 0.35f, tp)
        p.clearShadowLayer(); p.style = Paint.Style.FILL
    }

    // ---------- VéloSoleX : levier de galet sur le bloc moteur (relevé / abaissé sur le pneu)
    private fun drawSolexBg(c: Canvas, W: Float, H: Float) {
        p.shader = LinearGradient(0f, 0f, 0f, H, 0xFF1C1D20.toInt(), 0xFF08080A.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(W * 0.03f, H * 0.02f, W * 0.97f, H * 0.98f), W * 0.07f, W * 0.07f, p); p.shader = null
        // pneu avant (arc) et garde-boue
        val tx = W * 0.5f; val ty = H * 1.25f; val tr = H * 0.62f
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.09f
        p.shader = M.shader(MK.RUBBER, W / 600f, 0f, 0); c.drawCircle(tx, ty, tr, p); p.shader = null
        p.strokeWidth = H * 0.012f; p.color = 0x30FFFFFF; c.drawCircle(tx, ty, tr - H * 0.04f, p)
        p.style = Paint.Style.FILL
        // bloc moteur noir au-dessus de la roue
        val blk = RectF(W * 0.18f, H * 0.12f, W * 0.82f, H * 0.5f)
        p.color = 0; p.setShadowLayer(W * 0.04f, 0f, W * 0.03f, 0xD0000000.toInt()); c.drawRoundRect(blk, W * 0.1f, W * 0.1f, p); p.clearShadowLayer()
        p.shader = LinearGradient(0f, blk.top, 0f, blk.bottom, intArrayOf(0xFF3A3B3F.toInt(), 0xFF141416.toInt(), 0xFF050506.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(blk, W * 0.1f, W * 0.1f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.006f; p.color = 0x40FFFFFF
        c.drawRoundRect(RectF(blk.left + W * 0.01f, blk.top + W * 0.01f, blk.right - W * 0.01f, blk.bottom - W * 0.01f), W * 0.09f, W * 0.09f, p)
        p.style = Paint.Style.FILL
        tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCond; tp.textSize = W * 0.055f; tp.color = 0xFF8A8C92.toInt()
        c.drawText("Levier de galet", W / 2, H * 0.08f, tp)
    }

    private fun drawSolex(c: Canvas, W: Float, H: Float) {
        val down = (-gy).coerceIn(0f, 1f)          // 1 = galet abaissé sur le pneu
        // galet : cylindre strié qui descend au contact du pneu
        val gxp = W * 0.5f; val gyp = H * (0.52f + 0.08f * down); val gr = H * 0.07f
        p.shader = LinearGradient(gxp - gr, 0f, gxp + gr, 0f, intArrayOf(0xFF3A3C40.toInt(), 0xFFB8BBC0.toInt(), 0xFF2A2C30.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(gxp - gr * 1.6f, gyp - gr, gxp + gr * 1.6f, gyp + gr), gr * 0.3f, gr * 0.3f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.004f; p.color = 0x60000000
        for (k in -6..6) c.drawLine(gxp + k * gr * 0.24f, gyp - gr, gxp + k * gr * 0.24f, gyp + gr, p)
        p.style = Paint.Style.FILL
        // levier : pivot sur le flanc du bloc, poignée noire
        val px = W * 0.76f; val py = H * 0.34f
        val ang = Math.toRadians((-55.0 + 95.0 * (1 - down))).toFloat()
        val lx = px + kotlin.math.cos(ang) * W * 0.32f; val ly = py + kotlin.math.sin(ang) * W * 0.32f
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = W * 0.035f; p.color = 0x90000000.toInt()
        c.drawLine(px + W * 0.01f, py + W * 0.015f, lx + W * 0.01f, ly + W * 0.015f, p)
        p.strokeWidth = W * 0.028f; p.shader = LinearGradient(px, py - W * 0.02f, px, py + W * 0.02f, 0xFFD0D2D6.toInt(), 0xFF46484C.toInt(), Shader.TileMode.CLAMP)
        c.drawLine(px, py, lx, ly, p); p.shader = null
        p.strokeWidth = W * 0.06f; p.color = 0xFF0C0C0E.toInt(); c.drawLine(lx - (lx - px) * 0.18f, ly - (ly - py) * 0.18f, lx, ly, p)
        p.style = Paint.Style.FILL; p.shader = RadialGradient(px - W * 0.01f, py - W * 0.01f, W * 0.04f, 0xFFE0E2E6.toInt(), 0xFF303236.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(px, py, W * 0.03f, p); p.shader = null
        tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCondBold; tp.textSize = W * 0.06f
        tp.color = if (engaged != 0) 0xFFE8E8E8.toInt() else 0xFF7A7C82.toInt()
        c.drawText(if (engaged != 0) "Galet abaissé : entraînement" else "Galet relevé : roue libre", W / 2, H * 0.93f, tp)
        tp.textSize = W * 0.045f; tp.color = 0xFF5A5C62.toInt(); c.drawText("Faites glisser vers le haut pour abaisser", W / 2, H * 0.985f - W * 0.01f, tp)
    }
}
