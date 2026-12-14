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
import fr.motorsim.ui.material.Materials.Kind as MK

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

    // ------------------------------------------------------------------ rendu 3D
    private val sc = fr.motorsim.ui.material.Scene3D()
    private var anim = 0f; private var animV = 0f
    private var last = 0L
    private val lambo = spec.ui.shifter.str("style") == "paddles_lambo"
    private val cs = ControlStyles.of(spec)
    private val long = lambo || cs.paddleLong

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        val asp = w / h.toFloat()
        sc.tiltDeg = 8f; sc.yawDeg = if (right) -14f else 14f; sc.dist = 3f; sc.ox = asp / 2; sc.oy = 0.5f
        sc.setup(); sc.scale = h * 0.95f; sc.cx = w / 2f; sc.cy = h / 2f
    }

    /**
     * Palette : lame d'aluminium avec chanfreins, pivot côté colonne (bord intérieur). Appuyer la tire
     * vers le conducteur (rotation autour de l'axe vertical du pivot) ; la lumière glisse sur la lame.
     */
    override fun onDraw(c: Canvas) {
        val now = android.os.SystemClock.uptimeMillis()
        val first = last == 0L
        val dt = if (first) 0f else ((now - last) / 1000f).coerceIn(0f, 0.05f); last = now
        // lame sur ressort de rappel : course rapide, choc sur la butée (petit rebond), retour élastique
        val target = if (pressed) 1f else 0f
        if (first) { anim = target; animV = 0f } else if (dt > 0f) {
            val n = 4; val h = dt / n
            repeat(n) {
                animV += ((target - anim) * 1100f - animV * 34f) * h; anim += animV * h
                if (anim > 1f) { anim = 1f; animV = -animV * 0.28f }
                if (anim < 0f) { anim = 0f; animV = -animV * 0.22f }
            }
        }
        if (kotlin.math.abs(target - anim) > 0.002f || kotlin.math.abs(animV) > 0.05f) postInvalidateOnAnimation()
        val W = width.toFloat(); val H = height.toFloat(); val asp = W / H
        val d = if (right) -1f else 1f        // direction vers la colonne
        val xin = if (right) asp * 0.12f else asp * 0.88f     // bord intérieur (pivot)
        val xout = if (right) asp * 0.92f else asp * 0.08f
        val ang = Math.toRadians((10.0 * anim)).toFloat() * d
        fun P(x: Float, y: Float, z: Float): FloatArray {
            val dx = x - xin; val ca = kotlin.math.cos(ang); val sa = kotlin.math.sin(ang)
            return floatArrayOf(xin + dx * ca - z * sa, y, dx * sa + z * ca)
        }
        // contour de la lame (repère : y 0 haut → 1 bas)
        val len = if (long) 0.92f else 0.62f
        val y0 = 0.5f - len / 2; val y1 = 0.5f + len / 2
        val outline = if (long) listOf(xin to y0 + 0.06f, xout to y0, xout to y1, xin to y1 - 0.06f)
                      else listOf(xin to y0 + 0.10f, xout to y0, xout + d * 0.02f to (y0 + y1) / 2, xout to y1, xin to y1 - 0.10f)
        val pts = fr.motorsim.ui.material.Scene3D.rounded(outline, 0.05f, 4)
        val th = 0.05f
        val front = pts.map { P(it.first, it.second, th) }
        val back = pts.map { P(it.first, it.second, 0f) }
        val pm = if (lambo) CtlStyle.PaddleMat.ALU else cs.paddle
        val m = when (pm) {
            CtlStyle.PaddleMat.CARBON -> fr.motorsim.ui.material.Mat(0.09f, 0.09f, 0.1f, f0 = 0.06f, rough = 0.12f)
            CtlStyle.PaddleMat.BLACK -> fr.motorsim.ui.material.Mat(0.06f, 0.06f, 0.065f, f0 = 0.04f, rough = 0.45f)
            CtlStyle.PaddleMat.MAGNESIUM -> fr.motorsim.ui.material.Mat(0.34f, 0.35f, 0.37f, f0 = 0.6f, metal = true, rough = 0.5f)
            else -> fr.motorsim.ui.material.Mat(0.78f, 0.79f, 0.82f, f0 = 0.9f, metal = true, rough = 0.28f)
        }
        p.style = Paint.Style.FILL; p.shader = null   // fond transparent : la planche de l'habitacle se voit derrière la palette
        sc.shadow(c, front, -0.25f, p, 0.7f, H * 0.015f)
        // moyeu de fixation sur la colonne
        val hub = listOf(P(xin - d * 0.02f, 0.40f, 0f), P(xin + d * 0.12f, 0.40f, 0f), P(xin + d * 0.12f, 0.60f, 0f), P(xin - d * 0.02f, 0.60f, 0f))
        sc.face(c, hub, fr.motorsim.ui.material.Mat(0.05f, 0.05f, 0.055f, rough = 0.3f), p, twoSided = true)
        val sides = ArrayList<List<FloatArray>>()
        for (k in pts.indices) { val j = (k + 1) % pts.size; sides.add(listOf(back[k], back[j], front[j], front[k])) }
        for (q in sides.sortedBy { sc.avgDepth(it) }) sc.face(c, q, fr.motorsim.ui.material.Mat(0.6f, 0.61f, 0.64f, f0 = 0.9f, metal = true, rough = 0.18f), p, twoSided = true)
        val nF = floatArrayOf(-kotlin.math.sin(ang), 0f, kotlin.math.cos(ang))
        sc.face(c, front, m, p, nOverride = nF)
        // brossage longitudinal dans le plan de la lame
        val o = P(0f, 0f, th); val u = P(1f, 0f, th); val v = P(0f, 1f, th)
        c.save(); c.concat(sc.planeMatrix(o, floatArrayOf(u[0] - o[0], u[1] - o[1], u[2] - o[2]), floatArrayOf(v[0] - o[0], v[1] - o[1], v[2] - o[2])))
        val path = Path(); pts.forEachIndexed { i, q -> if (i == 0) path.moveTo(q.first * 100, q.second * 100) else path.lineTo(q.first * 100, q.second * 100) }; path.close()
        c.clipPath(path)
        p.shader = fr.motorsim.ui.material.Materials.shader(fr.motorsim.ui.material.Materials.Kind.BRUSHED_ALU, 0.3f, 90f)
        fr.motorsim.ui.cluster.Kit.multiply(p); p.alpha = 170
        c.drawPath(path, p); p.xfermode = null; p.alpha = 255; p.shader = null
        // marquage gravé + / −
        tp.typeface = Kit.condensedBold; tp.textSize = 16f
        val gx = ((xin + xout) / 2) * 100; val gy = (y0 + 0.12f) * 100
        val darkMat = pm == CtlStyle.PaddleMat.CARBON || pm == CtlStyle.PaddleMat.BLACK
        tp.color = if (darkMat) 0x90000000.toInt() else 0x70FFFFFF; c.drawText(if (right) "+" else "−", gx + 0.6f, gy + 0.8f, tp)
        tp.color = if (darkMat) 0xFFD8DADE.toInt() else 0xFF2A2B2F.toInt(); c.drawText(if (right) "+" else "−", gx, gy, tp)
        c.restore()
        p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.004f; p.color = 0xA0FFFFFF.toInt()
        val ep = Path(); sc.addPoly(front, ep); c.drawPath(ep, p); p.style = Paint.Style.FILL
        if (kotlin.math.abs(anim - target) > 0.01f) postInvalidateOnAnimation()
    }

    private fun sh(c: Int, k: Float) = Kit.mix(0xFF000000.toInt(), c, k)
}

/**
 * Commandes de console pour les boîtes pilotées : interrupteurs Lamborghini (R, P, A/M, modes)
 * ou sélecteur P-R-N-D (boîte automatique).
 */
class ConsoleView(ctx: Context, private val spec: VehicleSpec, private val onCmd: (String) -> Unit) : View(ctx) {
    private val ccs = ControlStyles.of(spec)
    /**
     * Touche en relief : logement sombre, capuchon en plastique grainé avec arête supérieure éclairée,
     * ombre portée ; enfoncée, elle descend et son ombre disparaît.
     */
    private fun keyCap(c: Canvas, r: RectF, pressed: Boolean, W: Float) {
        val rr = r.height() * 0.18f
        val d = if (pressed) r.height() * 0.05f else 0f
        p.style = Paint.Style.FILL; p.shader = null
        p.color = 0xFF050506.toInt(); c.drawRoundRect(RectF(r.left - W * 0.01f, r.top - W * 0.01f, r.right + W * 0.01f, r.bottom + W * 0.012f), rr * 1.1f, rr * 1.1f, p)
        if (!pressed) { p.color = 0x90000000.toInt(); c.drawRoundRect(RectF(r.left, r.top + r.height() * 0.08f, r.right, r.bottom + r.height() * 0.06f), rr, rr, p) }
        val cap = RectF(r.left, r.top + d, r.right, r.bottom + d - r.height() * 0.04f)
        p.shader = fr.motorsim.ui.material.Materials.shader(fr.motorsim.ui.material.Materials.Kind.PLASTIC_GRAIN, W / 1100f, 0f, if (pressed) 0xFF1C1C20.toInt() else 0xFF2A2B30.toInt())
        c.drawRoundRect(cap, rr, rr, p)
        p.shader = LinearGradient(0f, cap.top, 0f, cap.bottom, intArrayOf(if (pressed) 0x10FFFFFF else 0x38FFFFFF, 0x00000000, 0x60000000), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(cap, rr, rr, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.008f
        p.shader = LinearGradient(0f, cap.top, 0f, cap.bottom, if (pressed) 0x40FFFFFF else 0x90FFFFFF.toInt(), 0x10FFFFFF, Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(cap.left + W * 0.004f, cap.top + W * 0.004f, cap.right - W * 0.004f, cap.bottom - W * 0.004f), rr, rr, p)
        p.shader = null; p.style = Paint.Style.FILL
    }

    class Btn(val id: String, val label: String, val r: RectF, val kind: Int)
    private val btns = ArrayList<Btn>()
    private var down: Btn? = null
    var selector = 'N'; var manual = false; var mode = 0; var modeLabel = ""
    /** Contact mis : rétroéclairage des commandes (bandeau de modes Aventador). */
    var ignition = true
    /** Porsche Sport Response : secondes restantes, pour l'anneau de la touche centrale. */
    var sportResponse = 0f
    /** État du launch control (0 rien, 1 armé, 2 départ) : témoin de la touche LAUNCH. */
    var launch = 0
    val modeCount get() = spec.trans.modes.size.coerceAtLeast(1)

    // ---- console propre au véhicule (levier, commande rotative, interrupteurs) ----
    private var parts: List<SelPart>? = null
    /** Pièces de la console (lecture pour les tests). */
    val selectorParts: List<SelPart> get() = parts ?: emptyList()
    private val touchPart = HashMap<Int, SelPart>()
    private var lastStep = 0L

    /** Commande issue d'une pièce ; « MODE=i » = sélection directe (touches de mode Aventador). */
    fun command(id: String) {
        if (id.startsWith("MODE=")) {
            val t = id.substring(5).toInt(); val d = t - mode
            repeat(kotlin.math.abs(d)) { onCmd(if (d > 0) "MODE+" else "MODE-") }
        } else onCmd(id)
    }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        btns.clear()
        val W = w.toFloat(); val H = h.toFloat()
        parts = SelectorLayouts.build(spec, W, H)?.onEach { it.host = this; (it as? LeverPart)?.let { l -> l.sync(selector, manual); l.init() } }
        touchPart.clear()
        if (parts != null) return
        val ids = ArrayList<Pair<String, String>>()
        if (spec.trans.type == TransType.AUTO) {
            ids += "P" to "P"; ids += "R" to "R"; ids += "N" to "N"; ids += "D" to "D"
            // AMG : pas de touche M séparée, le manuel est la position M du sélecteur de programme C/S/M
            if (!spec.ui.shifter.bool("noManualButton", false)) ids += "AM" to "M"
        }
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
        parts?.let { ps ->
            // plusieurs doigts : chacun manipule sa propre pièce (levier et commande rotative en même temps)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    val i = e.actionIndex; val x = e.getX(i); val y = e.getY(i)
                    ps.lastOrNull { it.hit(x, y) && touchPart.values.none { o -> o === it } }?.let { touchPart[e.getPointerId(i)] = it; it.down(x, y) }
                }
                MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) touchPart[e.getPointerId(i)]?.move(e.getX(i), e.getY(i))
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                    val i = e.actionIndex
                    touchPart.remove(e.getPointerId(i))?.let { it.move(e.getX(i), e.getY(i)); it.up(e.getX(i), e.getY(i), it.r.contains(e.getX(i), e.getY(i))) }
                }
                MotionEvent.ACTION_CANCEL -> { touchPart.values.forEach { it.cancel() }; touchPart.clear() }
            }
            invalidate()
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { down = btns.firstOrNull { it.r.contains(e.x, e.y) }; invalidate() }
            MotionEvent.ACTION_UP -> { down?.let { if (it.r.contains(e.x, e.y)) onCmd(it.id) }; down = null; invalidate() }
            MotionEvent.ACTION_CANCEL -> { down = null; invalidate() }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat()
        // platine : plastique grainé satiné, éclairée par le haut, lèvre biseautée
        val pr = RectF(0f, 0f, W, height.toFloat())
        p.style = Paint.Style.FILL
        // platine dans la matière de la console du véhicule (cuir, carbone, aluminium, plastique…)
        p.shader = fr.motorsim.ui.material.Materials.shader(ccs.console, W / 900f, if (ccs.console == fr.motorsim.ui.material.Materials.Kind.WOVEN_CARBON) 45f else 0f, ccs.consoleTint)
        c.drawRoundRect(pr, W * 0.12f, W * 0.12f, p)
        if (ccs.lux && ccs.dashStitch != 0 && (ccs.console == fr.motorsim.ui.material.Materials.Kind.LEATHER || ccs.console == fr.motorsim.ui.material.Materials.Kind.ALCANTARA)) {
            p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.008f; p.color = ccs.dashStitch
            p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(W * 0.025f, W * 0.016f), 0f)
            c.drawRoundRect(RectF(W * 0.04f, W * 0.04f, W * 0.96f, pr.bottom - W * 0.04f), W * 0.09f, W * 0.09f, p)
            p.pathEffect = null; p.style = Paint.Style.FILL
        }
        p.shader = LinearGradient(0f, 0f, 0f, pr.bottom, intArrayOf(0x30FFFFFF, 0x00000000, 0x70000000), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(pr, W * 0.12f, W * 0.12f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.012f
        p.shader = LinearGradient(0f, 0f, 0f, pr.bottom, 0xFF4A4B50.toInt(), 0xFF050506.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(W * 0.006f, W * 0.006f, W * 0.994f, pr.bottom - W * 0.006f), W * 0.12f, W * 0.12f, p); p.shader = null; p.style = Paint.Style.FILL
        parts?.let { ps ->
            val now = android.os.SystemClock.uptimeMillis()
            val dt = if (lastStep == 0L) 0f else ((now - lastStep) / 1000f).coerceIn(0f, 0.05f); lastStep = now
            var anim = false
            for (pt in ps) {
                (pt as? LeverPart)?.sync(selector, manual)
                pt.step(dt)
                pt.draw(c, p, tp)
                p.shader = null; p.style = Paint.Style.FILL; p.alpha = 255; tp.clearShadowLayer()
                if (pt.animating) anim = true
            }
            if (anim) postInvalidateOnAnimation() else lastStep = 0L
            return
        }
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
                keyCap(c, r, pressed, W)
            }
            tp.typeface = Kit.condensedBold; tp.textSize = minOf(r.height() * 0.42f, r.width() * (if (b.id == "MODE") 0.16f else 0.3f))
            tp.color = if (active) (if (b.id == "R") 0xFFFF6040.toInt() else 0xFFFFB000.toInt()) else 0xFFC9CBD1.toInt()
            val label = if (b.id == "MODE") modeLabel.ifEmpty { spec.trans.modes[mode.coerceIn(0, spec.trans.modes.size - 1)] } else b.label
            if (b.kind == 1) Kit.textCentered(c, label, r.left + r.width() * 0.18f, r.centerY(), tp)
            else {
                val dy = if (pressed) r.height() * 0.05f else 0f
                if (active) { // rétroéclairage du marquage
                    val col = tp.color; tp.style = Paint.Style.STROKE; tp.strokeWidth = tp.textSize * 0.12f; tp.color = Kit.withAlpha(col, 0.35f)
                    Kit.textCentered(c, label, r.centerX(), r.centerY() + dy, tp); tp.style = Paint.Style.FILL; tp.color = col
                }
                Kit.textCentered(c, label, r.centerX(), r.centerY() + dy, tp)
            }
            if (active && b.kind == 0) { p.color = 0xFFFFB000.toInt(); c.drawCircle(r.right - r.height() * 0.2f, r.top + r.height() * 0.2f, r.height() * 0.06f, p) }
        }
    }
}

/**
 * Contact : clé dans le Neiman (colonne ou planche), bouton de démarrage propre au véhicule, commande rotative (992),
 * bouton rouge au volant (Ferrari), démarrage au pédalage (Solex).
 * Clé : appui = contact ; appui maintenu contact mis = démarreur ; appui moteur tournant = coupure.
 * Bouton : appui avec frein (et P/N) = démarrage automatique ; sans frein = contact seul.
 */
class IgnitionView(ctx: Context, private val spec: VehicleSpec, private val listener: Listener) : View(ctx), IgnitionControl {
    interface Listener { fun ignition(on: Boolean); fun starter(on: Boolean); fun startStop() ; fun isOn(): Boolean; fun isRunning(): Boolean }
    private val kind = spec.ui.ignition
    private val cs = ControlStyles.of(spec)
    private val pedalStart = cs.start == CtlStyle.Start.PEDAL
    private var flapOpen = kind != "flap"
    private var pressing = false
    private var keyAngle = -90f
    private var press = 0f
    private var swing = 0f; private var swingV = 0f; private var lastAngle = 0f
    private var crankPhase = 0f
    private var on = false; private var cranking = false
    private var keyV = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val M = fr.motorsim.ui.material.Materials

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressing = true
                when {
                    pedalStart -> if (listener.isRunning()) listener.ignition(false) else { listener.ignition(true); listener.starter(true) }
                    kind == "key" -> {
                        if (!listener.isOn()) listener.ignition(true)
                        else if (listener.isRunning()) { listener.ignition(false) }
                        else listener.starter(true)
                    }
                    kind == "flap" -> if (!flapOpen) { flapOpen = true; pressing = false } else listener.startStop()
                    else -> listener.startStop()
                }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (kind == "key" || pedalStart) listener.starter(false)
                pressing = false; invalidate()
            }
        }
        return true
    }

    private fun posAngles(): FloatArray {
        val n = cs.keyLabels.size
        return FloatArray(n) { -90f + it * (if (n >= 4) 30f else 40f) }
    }

    override fun refresh(on: Boolean, cranking: Boolean) {
        this.on = on; this.cranking = cranking
        val a = posAngles(); val n = a.size
        val target = if (!on) a[0] else if (cranking && kind == "key") a[n - 1] + 6f else a[if (n >= 4) n - 2 else 1]
        val prev = keyAngle
        // main qui tourne la clé : mouvement amorti ; relâchée en DÉMARRAGE, le ressort la renvoie sur
        // MARCHE d'un coup sec avec un petit rebond contre le cran
        val springBack = target < keyAngle - 2f && on
        val k = if (springBack) 0.34f else 0.16f; val damp = if (springBack) 0.46f else 0.62f
        keyV += (target - keyAngle) * k - keyV * damp
        keyAngle += keyV
        if (kotlin.math.abs(target - keyAngle) < 0.15f && kotlin.math.abs(keyV) < 0.15f) { keyAngle = target; keyV = 0f }
        // porte-clés : pendule entraîné par la rotation de la clé et les vibrations du moteur
        val run = listener.isRunning()
        swingV += -(swing) * 0.05f - swingV * 0.06f + (keyAngle - prev) * 0.25f + (if (run) (Math.random().toFloat() - 0.5f) * 0.9f else 0f) + (if (cranking) (Math.random().toFloat() - 0.5f) * 3f else 0f)
        swing += swingV
        press += ((if (pressing) 1f else 0f) - press) * 0.45f
        if (pedalStart && pressing && !run) crankPhase += 0.25f
        // redessin seulement si quelque chose bouge (clé, porte-clés, bouton) ou si l'état a changé
        val sig = (if (on) 1 else 0) + (if (cranking) 2 else 0) + (if (run) 4 else 0) + (if (pressing) 8 else 0) + (if (flapOpen) 16 else 0)
        if (sig != lastSig || kotlin.math.abs(keyV) > 0.01f || (kind == "key" && kotlin.math.abs(swingV) > 0.02f) || kotlin.math.abs(keyAngle - drawnKey) > 0.05f ||
            (kind == "key" && kotlin.math.abs(swing - drawnSwing) > 0.05f) || kotlin.math.abs(press - drawnPress) > 0.003f || (pedalStart && pressing)) {
            lastSig = sig; drawnKey = keyAngle; drawnSwing = swing; drawnPress = press
            invalidate()
        }
    }
    private var lastSig = -1; private var drawnKey = 0f; private var drawnSwing = 0f; private var drawnPress = 0f

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        val cx = W / 2; val cy = H / 2; val r = minOf(W, H) * 0.36f
        when {
            pedalStart -> drawPedalStart(c, W, H)
            kind == "key" -> { panel(c, W, H); drawLock(c, cx, cy, r); drawKey(c, cx, cy, r) }
            kind == "flap" -> drawFlap(c, cx, cy, r)
            else -> when (cs.start) {
                CtlStyle.Start.TWIST -> { panel(c, W, H); drawTwist(c, cx, cy, r) }
                CtlStyle.Start.WHEEL_RED -> drawWheelButton(c, W, H, cx, cy, r)
                else -> { panel(c, W, H); drawButton(c, cx, cy + r * 0.12f, r) }
            }
        }
    }

    // ---------- habillage : coquille de colonne (Neiman) ou planche de bord
    private fun panel(c: Canvas, W: Float, H: Float) {
        val box = RectF(W * 0.04f, H * 0.04f, W * 0.96f, H * 0.96f)
        p.style = Paint.Style.FILL
        if (cs.column) {
            // coquille de colonne en deux demi-coques (joint horizontal), volume cylindrique ; elle sort de la
            // planche, d'où l'ombre portée vers le bas
            val rr = W * 0.22f
            p.color = 0; p.setShadowLayer(W * 0.05f, 0f, W * 0.04f, 0xD0000000.toInt()); c.drawRoundRect(box, rr, rr, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
            p.shader = M.shader(MK.PLASTIC_GRAIN, W / 700f, 0f, 0xFF161619.toInt()); c.drawRoundRect(box, rr, rr, p)
            p.shader = LinearGradient(box.left, 0f, box.right, 0f, intArrayOf(0xC0000000.toInt(), 0x10000000, 0x20FFFFFF, 0x00000000, 0xC0000000.toInt()), floatArrayOf(0f, 0.22f, 0.42f, 0.68f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(box, rr, rr, p)
            p.shader = LinearGradient(0f, box.top, 0f, box.bottom, intArrayOf(0x28FFFFFF, 0x00000000, 0x60000000), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(box, rr, rr, p); p.shader = null
            // joint des demi-coques
            val jy = box.top + box.height() * 0.62f
            p.color = 0xD0000000.toInt(); c.drawRect(box.left + W * 0.03f, jy, box.right - W * 0.03f, jy + W * 0.008f, p)
            p.color = 0x20FFFFFF; c.drawRect(box.left + W * 0.04f, jy + W * 0.008f, box.right - W * 0.04f, jy + W * 0.012f, p)
        } else {
            // contact dans la planche : enjoliveur encastré (le creux est sombre en haut, éclairé en bas)
            val rr = W * 0.1f
            val painted = cs.dashKind == fr.motorsim.ui.material.Materials.Kind.PAINT
            p.shader = if (painted) M.shader(MK.PAINT, W / 300f, 0f, cs.dashTint) else M.shader(cs.dashKind, W / 700f, 0f, cs.dashTint)
            c.drawRoundRect(box, rr, rr, p)
            p.shader = LinearGradient(0f, box.top, 0f, box.bottom, intArrayOf(0xA0000000.toInt(), 0x30000000, 0x00000000, 0x18FFFFFF), floatArrayOf(0f, 0.18f, 0.6f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(box, rr, rr, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.012f
            p.shader = LinearGradient(0f, box.top, 0f, box.bottom, 0xE0000000.toInt(), if (painted) 0x60FFFFFF else 0x30FFFFFF, Shader.TileMode.CLAMP)
            c.drawRoundRect(box, rr, rr, p); p.shader = null; p.style = Paint.Style.FILL
        }
        if (cs.column && kind == "key") { tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCond; tp.textSize = W * 0.05f; tp.color = 0xFF55575D.toInt(); c.drawText("Neiman (colonne)", W / 2, H * 0.92f, tp) }
    }

    // ---------- barillet
    private fun drawLock(c: Canvas, cx: Float, cy: Float, r: Float) {
        p.color = 0; p.setShadowLayer(r * 0.12f, 0f, r * 0.08f, 0xB0000000.toInt()); c.drawCircle(cx, cy, r * 0.92f, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        if (cs.paintedDash != 0) {
            p.shader = RadialGradient(cx - r * 0.3f, cy - r * 0.3f, r, 0xFF4A4C50.toInt(), 0xFF101012.toInt(), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, r * 0.9f, p); p.shader = null
        } else Kit.metalRing(c, cx, cy, r * 0.82f, r * 0.17f)
        // face du barillet et éclairage annulaire (contact mis)
        p.shader = RadialGradient(cx, cy - r * 0.2f, r * 0.7f, 0xFF2A2B2F.toInt(), 0xFF07070A.toInt(), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, r * 0.66f, p); p.shader = null
        if (on && cs.paintedDash == 0) { p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.04f; p.color = 0xA0FF9A30.toInt(); p.setShadowLayer(r * 0.08f, 0f, 0f, 0xC0FF8A20.toInt()); c.drawCircle(cx, cy, r * 0.7f, p); p.clearShadowLayer(); p.style = Paint.Style.FILL }
        // positions imprimées
        val a = posAngles()
        tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCondBold; tp.textSize = r * (if (cs.keyLabels.any { it.length > 2 }) 0.17f else 0.22f)
        cs.keyLabels.forEachIndexed { i, l ->
            val x = Kit.px(cx, r * 1.22f, a[i]); val y = Kit.py(cy, r * 1.22f, a[i]) + tp.textSize * 0.35f
            tp.color = 0x70000000; c.drawText(l, x, y + r * 0.02f, tp)
            tp.color = 0xFFB4B6BC.toInt(); c.drawText(l, x, y, tp)
            p.color = 0xFFB4B6BC.toInt(); c.drawCircle(Kit.px(cx, r * 0.97f, a[i]), Kit.py(cy, r * 0.97f, a[i]), r * 0.025f, p)
        }
    }

    // ---------- clé : tête propre au véhicule, lame dans le barillet, porte-clés pendulaire
    private fun drawKey(c: Canvas, cx: Float, cy: Float, r: Float) {
        c.save(); c.rotate(keyAngle + 90f, cx, cy)
        // insert de lame (vue de face : le canon et la base de la lame)
        p.shader = LinearGradient(cx - r * 0.15f, 0f, cx + r * 0.15f, 0f, intArrayOf(0xFF5A5C60.toInt(), 0xFFE8E9EC.toInt(), 0xFF6A6C70.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(cx - r * 0.1f, cy - r * 0.62f, cx + r * 0.1f, cy + r * 0.12f), r * 0.04f, r * 0.04f, p); p.shader = null
        val head = when (cs.key) {
            CtlStyle.Key.METAL -> RectF(cx - r * 0.34f, cy - r * 1.18f, cx + r * 0.34f, cy - r * 0.6f)
            CtlStyle.Key.FLIP -> RectF(cx - r * 0.42f, cy - r * 1.55f, cx + r * 0.42f, cy - r * 0.55f)
            CtlStyle.Key.FOB -> RectF(cx - r * 0.5f, cy - r * 1.5f, cx + r * 0.5f, cy - r * 0.45f)
            CtlStyle.Key.RECT_HEAD -> RectF(cx - r * 0.46f, cy - r * 1.32f, cx + r * 0.46f, cy - r * 0.58f)
            else -> RectF(cx - r * 0.48f, cy - r * 1.3f, cx + r * 0.48f, cy - r * 0.58f)
        }
        p.color = 0; p.setShadowLayer(r * 0.12f, r * 0.05f, r * 0.1f, 0xB0000000.toInt())
        when (cs.key) { CtlStyle.Key.RUBBER_HEAD -> c.drawOval(head, p); else -> c.drawRoundRect(head, r * 0.18f, r * 0.18f, p) }
        p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        when (cs.key) {
            CtlStyle.Key.METAL -> {
                // clé ancienne : tête en maillechort estampée, trou d'anneau
                p.shader = LinearGradient(head.left, head.top, head.right, head.bottom, intArrayOf(0xFFE4E5E8.toInt(), 0xFF8A8C90.toInt(), 0xFFC8CACE.toInt(), 0xFF5A5C60.toInt()), floatArrayOf(0f, 0.4f, 0.65f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(head, r * 0.3f, r * 0.3f, p); p.shader = null
                p.color = 0xFF0A0A0B.toInt(); c.drawCircle(head.centerX(), head.top + r * 0.16f, r * 0.08f, p)
            }
            CtlStyle.Key.FLIP -> {
                // boîtier de clé repliable : coque grainée, trois boutons caoutchouc, liseré chromé
                p.shader = M.shader(MK.PLASTIC_GRAIN, r / 350f, 0f, 0xFF1A1A1C.toInt()); c.drawRoundRect(head, r * 0.22f, r * 0.22f, p)
                p.shader = RadialGradient(head.centerX() - r * 0.2f, head.top + r * 0.2f, r * 0.9f, 0x30FFFFFF, 0x50000000, Shader.TileMode.CLAMP); c.drawRoundRect(head, r * 0.22f, r * 0.22f, p); p.shader = null
                for (k in 0 until 3) { val by = head.top + r * (0.2f + 0.24f * k)
                    p.shader = RadialGradient(head.centerX() - r * 0.03f, by - r * 0.03f, r * 0.12f, 0xFF3A3A3E.toInt(), 0xFF0A0A0B.toInt(), Shader.TileMode.CLAMP)
                    c.drawRoundRect(RectF(head.centerX() - r * 0.16f, by - r * 0.08f, head.centerX() + r * 0.16f, by + r * 0.08f), r * 0.07f, r * 0.07f, p); p.shader = null }
                p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.025f; p.color = 0x90C8CACE.toInt(); c.drawRoundRect(head, r * 0.22f, r * 0.22f, p); p.style = Paint.Style.FILL
            }
            CtlStyle.Key.FOB -> {
                // clé-télécommande à liseré chromé insérée dans le tableau
                p.shader = LinearGradient(head.left, 0f, head.right, 0f, intArrayOf(0xFF2A2A2E.toInt(), 0xFF101012.toInt(), 0xFF2A2A2E.toInt()), null, Shader.TileMode.CLAMP); c.drawRoundRect(head, r * 0.24f, r * 0.24f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.05f
                p.shader = LinearGradient(head.left, head.top, head.right, head.bottom, intArrayOf(0xFFF0F1F3.toInt(), 0xFF6A6C70.toInt(), 0xFFD8DADE.toInt()), null, Shader.TileMode.CLAMP)
                c.drawRoundRect(head, r * 0.24f, r * 0.24f, p); p.shader = null; p.style = Paint.Style.FILL
                for (k in 0 until 3) { p.color = 0xFF2E2E32.toInt(); c.drawCircle(head.centerX(), head.top + r * (0.25f + 0.24f * k), r * 0.07f, p) }
            }
            else -> {
                // tête caoutchouc moulée
                val pth = Path().apply { if (cs.key == CtlStyle.Key.RUBBER_HEAD) addOval(head, Path.Direction.CW) else addRoundRect(head, r * 0.2f, r * 0.2f, Path.Direction.CW) }
                p.shader = M.shader(MK.RUBBER, r / 400f, 0f, cs.keyCol); c.drawPath(pth, p)
                p.shader = RadialGradient(head.centerX() - r * 0.15f, head.top + r * 0.15f, r * 0.8f, intArrayOf(0x38FFFFFF, 0x00000000, 0x80000000.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP); c.drawPath(pth, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.02f; p.color = 0x30FFFFFF; c.drawPath(pth, p); p.style = Paint.Style.FILL
                p.color = 0xFF050506.toInt(); c.drawCircle(head.centerX(), head.top + r * 0.14f, r * 0.07f, p)
            }
        }
        val ringX = head.centerX(); val ringY = head.top + (if (cs.key == CtlStyle.Key.FLIP || cs.key == CtlStyle.Key.FOB) r * 0.02f else r * 0.14f)
        c.restore()
        // anneau + seconde clé qui pend (gravité vers le bas de l'écran)
        val ang = Math.toRadians((keyAngle + 90f).toDouble())
        val dx = ringX - cx; val dy = ringY - cy
        val rx = cx + (dx * kotlin.math.cos(ang) - dy * kotlin.math.sin(ang)).toFloat(); val ry = cy + (dx * kotlin.math.sin(ang) + dy * kotlin.math.cos(ang)).toFloat()
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.04f
        p.shader = LinearGradient(rx - r * 0.2f, ry - r * 0.2f, rx + r * 0.2f, ry + r * 0.2f, 0xFFE8E8EA.toInt(), 0xFF5A5C60.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(rx, ry + r * 0.16f, r * 0.16f, p); p.shader = null; p.style = Paint.Style.FILL
        c.save(); c.rotate(swing.coerceIn(-35f, 35f), rx, ry + r * 0.3f)
        p.color = 0; p.setShadowLayer(r * 0.08f, r * 0.04f, r * 0.06f, 0x90000000.toInt())
        val k2 = RectF(rx - r * 0.07f, ry + r * 0.3f, rx + r * 0.07f, ry + r * 1.05f); c.drawRoundRect(k2, r * 0.04f, r * 0.04f, p); p.clearShadowLayer()
        p.shader = LinearGradient(k2.left, 0f, k2.right, 0f, intArrayOf(0xFF8A8C90.toInt(), 0xFFE0E1E4.toInt(), 0xFF6A6C70.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(rx - r * 0.13f, ry + r * 0.3f, rx + r * 0.13f, ry + r * 0.55f), r * 0.08f, r * 0.08f, p)
        c.drawRect(RectF(rx - r * 0.045f, ry + r * 0.55f, rx + r * 0.045f, ry + r * 1.0f), p); p.shader = null
        c.restore()
    }

    // ---------- bouton de démarrage
    private fun drawButton(c: Canvas, cx: Float, cy: Float, r: Float) {
        val running = listener.isRunning()
        val red = cs.start == CtlStyle.Start.ROUND_RED
        val alu = cs.start == CtlStyle.Start.ALU_CONSOLE
        val d = press * r * 0.05f
        // accessoires réels : clé à côté du bouton (S2000, F40), carte (Renault Sport), télécommande en fente (M5)
        when {
            cs.key == CtlStyle.Key.CARD -> {
                val slot = RectF(cx - r * 0.7f, cy - r * 1.42f, cx + r * 0.7f, cy - r * 1.12f)
                p.color = 0xFF050506.toInt(); c.drawRoundRect(slot, r * 0.05f, r * 0.05f, p)
                p.shader = LinearGradient(0f, slot.top - r * 0.2f, 0f, slot.top + r * 0.1f, 0xFF3A3B40.toInt(), 0xFF141416.toInt(), Shader.TileMode.CLAMP)
                c.drawRoundRect(RectF(slot.left + r * 0.08f, slot.top - r * 0.18f, slot.right - r * 0.08f, slot.top + r * 0.12f), r * 0.06f, r * 0.06f, p); p.shader = null
            }
            cs.key == CtlStyle.Key.FOB -> {
                val f = RectF(cx - r * 0.3f, cy - r * 1.5f, cx + r * 0.3f, cy - r * 1.08f)
                p.shader = LinearGradient(f.left, 0f, f.right, 0f, intArrayOf(0xFF2E2E32.toInt(), 0xFF0E0E10.toInt(), 0xFF2E2E32.toInt()), null, Shader.TileMode.CLAMP); c.drawRoundRect(f, r * 0.1f, r * 0.1f, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.025f; p.color = 0xFFB8BBC0.toInt(); c.drawRoundRect(f, r * 0.1f, r * 0.1f, p); p.style = Paint.Style.FILL
            }
        }
        // cuvette, anneau, capuchon
        p.color = 0; p.setShadowLayer(r * 0.1f, 0f, r * 0.08f, 0xC0000000.toInt()); c.drawCircle(cx, cy, r * 0.96f, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        if (alu) {
            p.shader = android.graphics.SweepGradient(cx, cy, intArrayOf(0xFFB8BBC0.toInt(), 0xFFF4F5F7.toInt(), 0xFF8A8D92.toInt(), 0xFFDCDEE2.toInt(), 0xFF7A7D82.toInt(), 0xFFE8E9EC.toInt(), 0xFFB8BBC0.toInt()), null)
            c.drawCircle(cx, cy, r * 0.96f, p); p.shader = null
            p.color = 0xFF0A0A0C.toInt(); c.drawCircle(cx, cy, r * 0.8f, p)
        } else Kit.metalRing(c, cx, cy, r * 0.9f, r * 0.1f)
        val capC = when { red -> if (press > 0.5f) 0xFF9A1410.toInt() else 0xFFC81E18.toInt(); alu -> 0xFFD8DADE.toInt(); else -> 0xFF26272B.toInt() }
        p.shader = RadialGradient(cx - r * 0.2f, cy - r * 0.35f + d, r * 1.1f, intArrayOf(fr.motorsim.ui.cluster.photo.Ctx.lighten(capC, 0.22f), capC, fr.motorsim.ui.cluster.photo.Ctx.shade(capC, 0.35f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy + d, r * 0.76f, p); p.shader = null
        if (alu) { p.shader = M.shader(MK.BRUSHED_ALU, r / 300f, 0f, 0); p.alpha = 80
            fr.motorsim.ui.cluster.Kit.multiply(p); c.drawCircle(cx, cy + d, r * 0.76f, p); p.xfermode = null; p.alpha = 255; p.shader = null }
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.03f; p.color = 0x40FFFFFF
        c.drawArc(RectF(cx - r * 0.7f, cy - r * 0.7f + d, cx + r * 0.7f, cy + r * 0.7f + d), 200f, 140f, false, p); p.style = Paint.Style.FILL
        // marquage : blanc imprimé, rétroéclairé ambre contact mis, témoin vert/rouge moteur tournant
        val lit = when { alu -> 0xFF15171A.toInt(); running -> 0xFFFFFFFF.toInt(); on -> 0xFFFFC060.toInt(); else -> if (red) 0xFFFFE8E4.toInt() else 0xFFD8D8DA.toInt() }
        if (alu && on) { p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.04f; p.color = if (running) 0xFFFF4030.toInt() else 0xFFFFB040.toInt()
            p.setShadowLayer(r * 0.1f, 0f, 0f, p.color); c.drawCircle(cx, cy, r * 0.86f, p); p.clearShadowLayer(); p.style = Paint.Style.FILL }
        tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCondBold; tp.color = lit
        if (on && !alu && !red) tp.setShadowLayer(r * 0.08f, 0f, 0f, 0xA0FFA020.toInt())
        val lines = cs.startLabel; val lh = r * (if (lines.size >= 3) 0.22f else 0.28f)
        lines.forEachIndexed { i, l -> tp.textSize = lh * (if (lines.size == 3 && i == 1) 1.15f else 0.9f); c.drawText(l, cx, cy + d + (i - (lines.size - 1) / 2f) * lh * 1.1f + tp.textSize * 0.35f, tp) }
        tp.clearShadowLayer()
        if (running) { p.color = 0xFF39D353.toInt(); p.setShadowLayer(r * 0.06f, 0f, 0f, 0xFF39D353.toInt()); c.drawCircle(cx, cy + d + r * 0.6f, r * 0.04f, p); p.clearShadowLayer() }
    }

    // ---------- Porsche 992 : commande rotative à gauche du volant
    private fun drawTwist(c: Canvas, cx: Float, cy: Float, r: Float) {
        Kit.metalRing(c, cx, cy, r * 0.95f, r * 0.08f)
        p.color = 0xFF08080A.toInt(); c.drawCircle(cx, cy, r * 0.88f, p)
        c.save(); c.rotate(-10f + press * 40f + (if (on) 10f else 0f), cx, cy)
        p.color = 0; p.setShadowLayer(r * 0.1f, r * 0.03f, r * 0.08f, 0xC0000000.toInt()); c.drawCircle(cx, cy, r * 0.72f, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        p.shader = RadialGradient(cx - r * 0.2f, cy - r * 0.3f, r, 0xFF3A3B40.toInt(), 0xFF0C0C0E.toInt(), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, r * 0.72f, p)
        // ailette de préhension
        p.shader = LinearGradient(cx - r * 0.2f, 0f, cx + r * 0.2f, 0f, intArrayOf(0xFF2A2B30.toInt(), 0xFF5A5C62.toInt(), 0xFF151518.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(cx - r * 0.16f, cy - r * 0.68f, cx + r * 0.16f, cy + r * 0.68f), r * 0.14f, r * 0.14f, p); p.shader = null
        p.color = if (on) 0xFFFFFFFF.toInt() else 0xFFB0B2B8.toInt(); c.drawRect(cx - r * 0.02f, cy - r * 0.62f, cx + r * 0.02f, cy - r * 0.4f, p)
        c.restore()
        tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCondBold; tp.textSize = r * 0.16f; tp.color = 0xFF8A8C92.toInt()
        c.drawText("OFF", Kit.px(cx, r * 1.12f, -110f), Kit.py(cy, r * 1.12f, -110f), tp)
        c.drawText("ON", Kit.px(cx, r * 1.12f, -80f), Kit.py(cy, r * 1.12f, -80f), tp)
        c.drawText("START", Kit.px(cx, r * 1.18f, -45f), Kit.py(cy, r * 1.18f, -45f), tp)
    }

    // ---------- Ferrari : bouton ENGINE START rouge sur la branche du volant
    private fun drawWheelButton(c: Canvas, W: Float, H: Float, cx: Float, cy: Float, r: Float) {
        val spoke = RectF(W * 0.02f, H * 0.12f, W * 0.98f, H * 0.88f)
        p.color = 0; p.setShadowLayer(W * 0.03f, 0f, W * 0.02f, 0xC0000000.toInt()); c.drawRoundRect(spoke, H * 0.3f, H * 0.3f, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
        p.shader = M.shader(MK.WOVEN_CARBON, W / 500f, 30f, 0); c.drawRoundRect(spoke, H * 0.3f, H * 0.3f, p)
        p.shader = LinearGradient(0f, spoke.top, 0f, spoke.bottom, intArrayOf(0x50FFFFFF, 0x00000000, 0x90000000.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP); c.drawRoundRect(spoke, H * 0.3f, H * 0.3f, p); p.shader = null
        val d = press * r * 0.05f
        p.color = 0xFF050506.toInt(); c.drawCircle(cx, cy, r * 0.82f, p)
        p.shader = RadialGradient(cx - r * 0.15f, cy - r * 0.3f + d, r * 0.9f, intArrayOf(0xFFFF4A3A.toInt(), 0xFFD01810.toInt(), 0xFF6A0806.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy + d, r * 0.72f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.03f; p.color = 0x50FFFFFF; c.drawArc(RectF(cx - r * 0.66f, cy - r * 0.66f + d, cx + r * 0.66f, cy + r * 0.66f + d), 200f, 140f, false, p); p.style = Paint.Style.FILL
        tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCondBold; tp.color = 0xFFFFF4F0.toInt()
        tp.textSize = r * 0.2f; c.drawText("ENGINE", cx, cy - r * 0.08f + d, tp)
        tp.textSize = r * 0.26f; c.drawText("START", cx, cy + r * 0.22f + d, tp)
    }

    // ---------- Lamborghini : cache rouge (repli si la vue 3D dédiée n'est pas utilisée)
    private fun drawFlap(c: Canvas, cx: Float, cy: Float, r: Float) {
        drawButton(c, cx, cy, r)
        p.shader = LinearGradient(cx, cy - r, cx, cy + r, 0xFFE8251C.toInt(), 0xFF8C0E08.toInt(), Shader.TileMode.CLAMP)
        if (!flapOpen) c.drawRoundRect(RectF(cx - r * 1.05f, cy - r * 1.05f, cx + r * 1.05f, cy + r * 1.05f), r * 0.2f, r * 0.2f, p)
        else c.drawRoundRect(RectF(cx - r * 1.05f, cy - r * 1.32f, cx + r * 1.05f, cy - r * 1.02f), r * 0.1f, r * 0.1f, p)
        p.shader = null
    }

    // ---------- VéloSoleX : pédalier de bicyclette (on démarre en pédalant, galet abaissé)
    private fun drawPedalStart(c: Canvas, W: Float, H: Float) {
        val cx = W / 2; val cy = H * 0.5f; val R = minOf(W, H) * 0.3f
        p.style = Paint.Style.FILL; p.shader = LinearGradient(0f, 0f, 0f, H, 0xFF1C1D20.toInt(), 0xFF08080A.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(W * 0.04f, H * 0.04f, W * 0.96f, H * 0.96f), W * 0.1f, W * 0.1f, p); p.shader = null
        // plateau denté
        p.style = Paint.Style.STROKE; p.strokeWidth = R * 0.12f; p.color = 0xFF8A8C92.toInt(); c.drawCircle(cx, cy, R * 0.55f, p)
        p.strokeWidth = R * 0.05f; p.color = 0xFF3A3C40.toInt(); c.drawCircle(cx, cy, R * 0.66f, p)
        p.style = Paint.Style.FILL
        val a = crankPhase
        for (sd in listOf(0f, Math.PI.toFloat())) {
            val ex = cx + kotlin.math.cos(a + sd) * R; val ey = cy + kotlin.math.sin(a + sd) * R
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = R * 0.14f
            p.shader = LinearGradient(cx, cy, ex, ey, 0xFFD8DADE.toInt(), 0xFF5A5C60.toInt(), Shader.TileMode.CLAMP); c.drawLine(cx, cy, ex, ey, p); p.shader = null
            p.style = Paint.Style.FILL; p.color = 0xFF111113.toInt(); c.drawRoundRect(RectF(ex - R * 0.32f, ey - R * 0.12f, ex + R * 0.32f, ey + R * 0.12f), R * 0.05f, R * 0.05f, p)
            p.color = 0xFF3A3A3E.toInt(); for (k in -2..2) c.drawRect(ex + k * R * 0.12f - R * 0.02f, ey - R * 0.1f, ex + k * R * 0.12f + R * 0.02f, ey + R * 0.1f, p)
        }
        p.shader = RadialGradient(cx - R * 0.05f, cy - R * 0.05f, R * 0.2f, 0xFFE0E2E6.toInt(), 0xFF303236.toInt(), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, R * 0.14f, p); p.shader = null
        tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCond; tp.textSize = W * 0.068f
        val running = listener.isRunning()
        tp.color = if (running) 0xFFE8E8E8.toInt() else 0xFF9A9CA2.toInt()
        c.drawText(if (running) "Appui : décompresseur" else "Maintenir pour pédaler", cx, H * 0.93f, tp)
    }
}

/**
 * Frein de stationnement propre au véhicule : levier à cliquet (poignée cuir surpiquée, bouton chromé), tirette sous la
 * planche de bord (2CV), pédale au pied avec poignée de desserrage (W204), frein électrique, ou béquille (Solex).
 */
class HandbrakeView(ctx: Context, private val spec: VehicleSpec, private val onToggle: (Boolean) -> Unit) : View(ctx) {
    var engaged = true
        set(v) { field = v; invalidate() }
    private val cs = ControlStyles.of(spec)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var anim = 1f; private var raw = 1f; private var last = 0L

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) { engaged = !engaged; onToggle(engaged) }
        return true
    }

    private fun bg(c: Canvas, W: Float, H: Float) {
        val box = RectF(W * 0.03f, H * 0.04f, W * 0.97f, H * 0.96f)
        p.style = Paint.Style.FILL
        p.shader = if (cs.paintedDash != 0 && cs.brake == CtlStyle.Brake.PULL_T) fr.motorsim.ui.material.Materials.shader(MK.PAINT, W / 300f, 0f, cs.paintedDash) else fr.motorsim.ui.material.Materials.shader(MK.PLASTIC_GRAIN, W / 700f, 0f, 0xFF141416.toInt())
        c.drawRoundRect(box, H * 0.14f, H * 0.14f, p)
        p.shader = LinearGradient(0f, box.top, 0f, box.bottom, intArrayOf(0x30FFFFFF, 0x00000000, 0x80000000.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(box, H * 0.14f, H * 0.14f, p); p.shader = null
    }

    private fun label(c: Canvas, W: Float, H: Float, t: String) {
        val light = cs.paintedDash != 0 && !cs.column   // planche peinte claire : encre sombre
        tp.textSize = H * 0.1f; tp.typeface = fr.motorsim.ui.cluster.Fonts.dinCond
        tp.color = if (light) (if (engaged) 0xFF9A1C12.toInt() else 0xFF3A3C40.toInt()) else if (engaged) 0xFFFF6A5A.toInt() else 0xFF6A6C72.toInt()
        c.drawText(t, W * 0.5f, H * 0.12f, tp)
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        val now = android.os.SystemClock.uptimeMillis(); val dt = if (last == 0L) 1f else ((now - last) / 1000f).coerceIn(0f, 0.05f); last = now
        val tgt = if (engaged) 1f else 0f
        // levier / tirette : on tire cran par cran (crémaillère) ; au desserrage le bouton libère le cliquet
        // et le levier redescend d'un trait. Frein électrique : le moteur serre en ≈ 1 s.
        val rate = when (cs.brake) { CtlStyle.Brake.EPB -> 1.1f; CtlStyle.Brake.STAND -> 3f; else -> if (engaged) 2.1f else 3.6f }
        raw = if (raw < tgt) (raw + dt * rate).coerceAtMost(tgt) else (raw - dt * rate).coerceAtLeast(tgt)
        anim = if (engaged && (cs.brake == CtlStyle.Brake.LEVER || cs.brake == CtlStyle.Brake.PULL_T)) {
            val teeth = 7f; val q = raw * teeth; val base = kotlin.math.floor(q); val fr = q - base
            ((base + Kit.smooth(((fr - 0.45f) / 0.55f).coerceIn(0f, 1f))) / teeth).coerceIn(0f, 1f)
        } else if (!engaged) Kit.smooth(raw) else raw
        if (raw != tgt) postInvalidateOnAnimation()
        if (cs.brake == CtlStyle.Brake.STAND) bg(c, W, H)
        when (cs.brake) {
            CtlStyle.Brake.EPB -> {
                // interrupteur de frein électrique encastré dans la console : enjoliveur, cuvette, palette
                // basculante (on la tire vers le haut pour serrer) et symbole P rétroéclairé
                val moving = raw != tgt
                val blinkOn = ((now / 250L) % 2L) == 0L
                val bez = RectF(W * 0.5f - H * 0.3f, H * 0.3f, W * 0.5f + H * 0.3f, H * 0.9f)
                val rb = H * 0.07f
                // enjoliveur satiné (chanfrein éclairé en haut) posé sur la console
                p.color = 0; p.setShadowLayer(H * 0.03f, 0f, H * 0.02f, 0xB0000000.toInt()); c.drawRoundRect(bez, rb, rb, p); p.clearShadowLayer()
                p.shader = LinearGradient(0f, bez.top, 0f, bez.bottom, intArrayOf(0xFFB4B6BC.toInt(), 0xFF5C5E64.toInt(), 0xFF2A2B2F.toInt(), 0xFF6E7076.toInt()), floatArrayOf(0f, 0.1f, 0.85f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(bez, rb, rb, p)
                val cup = RectF(bez.left + H * 0.025f, bez.top + H * 0.025f, bez.right - H * 0.025f, bez.bottom - H * 0.025f)
                // cuvette : bord haut dans l'ombre, bord bas éclairé (on regarde dans un creux)
                p.shader = LinearGradient(0f, cup.top, 0f, cup.bottom, intArrayOf(0xFF030304.toInt(), 0xFF0E0E10.toInt(), 0xFF26272B.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(cup, rb * 0.7f, rb * 0.7f, p)
                // palette : levée de l'arrière quand on la tire
                val lift = if (engaged) anim else anim
                val sw = RectF(cup.left + H * 0.03f, cup.top + H * 0.04f - lift * H * 0.035f, cup.right - H * 0.03f, cup.bottom - H * 0.03f)
                p.shader = null; p.color = Kit.withAlpha(0xFF000000.toInt(), 0.35f + 0.35f * lift)
                c.drawRoundRect(RectF(sw.left, sw.top + H * 0.03f + lift * H * 0.03f, sw.right, sw.bottom + H * 0.01f), rb * 0.6f, rb * 0.6f, p)
                p.shader = LinearGradient(0f, sw.top, 0f, sw.bottom, intArrayOf(Kit.mix(0xFF2C2D31.toInt(), 0xFF4A4B50.toInt(), lift), 0xFF17171A.toInt(), 0xFF0B0B0C.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(sw, rb * 0.6f, rb * 0.6f, p)
                p.shader = fr.motorsim.ui.material.Materials.shader(MK.PLASTIC_GRAIN, H / 900f, 0f, 0xFF808080.toInt()); p.alpha = 50
                Kit.multiply(p); c.drawRoundRect(sw, rb * 0.6f, rb * 0.6f, p); p.xfermode = null; p.alpha = 255; p.shader = null
                // lèvre de préhension (on y glisse le doigt pour tirer) : arête claire en haut
                p.color = Kit.withAlpha(0xFFFFFFFF.toInt(), 0.18f + 0.2f * lift); c.drawRect(sw.left + rb * 0.4f, sw.top + H * 0.006f, sw.right - rb * 0.4f, sw.top + H * 0.012f, p)
                p.color = 0xFF050506.toInt(); c.drawRect(sw.left + rb * 0.5f, sw.top + H * 0.03f, sw.right - rb * 0.5f, sw.top + H * 0.036f, p)
                // symbole rétroéclairé : rouge serré, blanc atténué desserré, clignotant pendant le travail du moteur
                val red = if (moving) (if (blinkOn) 0xFFFF3B2A.toInt() else 0xFF5A1A14.toInt()) else if (engaged) 0xFFFF3B2A.toInt() else 0xFF8A8C92.toInt()
                val icx = sw.centerX(); val icy = sw.centerY() + H * 0.02f; val isz = sw.width() * 0.44f
                if (engaged || moving) { p.color = 0; p.setShadowLayer(isz * 0.25f, 0f, 0f, Kit.withAlpha(red, 0.8f)); c.drawCircle(icx, icy, isz * 0.3f, p); p.clearShadowLayer() }
                fr.motorsim.ui.cluster.Icons.draw(c, fr.motorsim.ui.cluster.Icons.K.PARK, icx, icy, isz, red)
                label(c, W, H, if (moving) (if (engaged) "Serrage…" else "Desserrage…") else if (engaged) "Frein de parking serré" else "Desserré")
            }
            CtlStyle.Brake.PULL_T -> {
                // Tirette sous la planche (2CV) : pas de cadre. En haut, la sous-face de la tôle peinte à bord
                // roulé ; la tige chromée sort d'un passe-câble en caoutchouc ; la poignée en T (bakélite noire)
                // descend vers le conducteur quand on tire, en grossissant légèrement (elle se rapproche).
                val cx = W * 0.5f; val lipB = H * 0.34f
                val lip = Path().apply { moveTo(0f, 0f); lineTo(W, 0f); lineTo(W, lipB - H * 0.05f); quadTo(cx, lipB + H * 0.06f, 0f, lipB - H * 0.05f); close() }
                // la tôle se fond dans la planche de part et d'autre (pas de bord vertical visible)
                val layer = c.saveLayer(0f, 0f, W, H * 0.5f, null)
                p.shader = if (cs.paintedDash != 0) fr.motorsim.ui.material.Materials.shader(MK.PAINT, W / 300f, 0f, cs.paintedDash) else fr.motorsim.ui.material.Materials.shader(MK.PLASTIC_GRAIN, W / 700f, 0f, 0xFF141416.toInt())
                c.drawPath(lip, p)
                p.shader = LinearGradient(0f, 0f, 0f, lipB + H * 0.06f, intArrayOf(0x18FFFFFF, 0x00000000, 0x90000000.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                c.drawPath(lip, p); p.shader = null
                // bord roulé : reflet le long de la courbe, puis l'ombre que la tôle projette dessous
                val edge = Path().apply { moveTo(0f, lipB - H * 0.05f); quadTo(cx, lipB + H * 0.06f, W, lipB - H * 0.05f) }
                p.style = Paint.Style.STROKE
                p.color = 0x70000000; p.strokeWidth = H * 0.05f; c.save(); c.translate(0f, H * 0.03f); c.drawPath(edge, p); c.restore()
                p.color = 0x38FFFFFF; p.strokeWidth = H * 0.012f; c.save(); c.translate(0f, -H * 0.012f); c.drawPath(edge, p); c.restore()
                p.style = Paint.Style.FILL
                p.shader = LinearGradient(0f, 0f, W, 0f, intArrayOf(0x00000000, 0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000), floatArrayOf(0f, 0.2f, 0.8f, 1f), Shader.TileMode.CLAMP)
                p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
                c.drawRect(0f, 0f, W, H * 0.5f, p); p.xfermode = null; p.shader = null
                c.restoreToCount(layer)
                val y0 = lipB + H * 0.005f
                // passe-câble
                p.color = 0xFF0A0A0B.toInt(); c.drawOval(RectF(cx - W * 0.045f, y0 - H * 0.03f, cx + W * 0.045f, y0 + H * 0.022f), p)
                p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.008f; p.color = 0x30FFFFFF
                c.drawArc(RectF(cx - W * 0.045f, y0 - H * 0.03f, cx + W * 0.045f, y0 + H * 0.022f), 200f, 140f, false, p); p.style = Paint.Style.FILL
                val pull = anim * H * 0.30f; val near = 1f + 0.22f * anim
                val hy = y0 + H * 0.12f + pull
                // tige chromée (reflète la tôle grise au-dessus et le noir du plancher en dessous)
                val rw = W * 0.012f
                p.shader = LinearGradient(cx - rw, 0f, cx + rw, 0f, intArrayOf(0xFF4A4C50.toInt(), 0xFFF2F3F5.toInt(), 0xFF8A8C90.toInt(), 0xFF2A2B2E.toInt()), floatArrayOf(0f, 0.35f, 0.6f, 1f), Shader.TileMode.CLAMP)
                c.drawRect(cx - rw, y0, cx + rw * near, hy, p); p.shader = null
                // poignée en T : extrémités arrondies, léger creux au centre pour les doigts
                val hw = W * 0.19f * near; val hh = H * 0.085f * near
                val t = Path().apply {
                    moveTo(cx - hw, hy + hh * 0.5f)
                    cubicTo(cx - hw, hy - hh * 0.05f, cx - hw * 0.9f, hy, cx - hw * 0.6f, hy + hh * 0.05f)
                    quadTo(cx, hy + hh * 0.18f, cx + hw * 0.6f, hy + hh * 0.05f)
                    cubicTo(cx + hw * 0.9f, hy, cx + hw, hy - hh * 0.05f, cx + hw, hy + hh * 0.5f)
                    cubicTo(cx + hw, hy + hh * 1.05f, cx + hw * 0.9f, hy + hh, cx + hw * 0.6f, hy + hh * 0.95f)
                    quadTo(cx, hy + hh * 0.85f, cx - hw * 0.6f, hy + hh * 0.95f)
                    cubicTo(cx - hw * 0.9f, hy + hh, cx - hw, hy + hh * 1.05f, cx - hw, hy + hh * 0.5f); close()
                }
                p.color = 0; p.setShadowLayer(H * 0.05f, 0f, H * 0.04f, 0xD0000000.toInt()); c.drawPath(t, p); p.clearShadowLayer()
                p.shader = LinearGradient(0f, hy, 0f, hy + hh, intArrayOf(0xFF5A5A60.toInt(), 0xFF2A2A2E.toInt(), 0xFF0C0C0E.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
                c.drawPath(t, p); p.shader = null
                // contour de la bakélite éclairé par la lumière qui passe sous la planche
                p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.005f; p.color = 0x40FFFFFF; c.drawPath(t, p); p.style = Paint.Style.FILL
                // stries de préhension moulées et reflet de la bakélite
                p.color = 0x50000000; for (k in -4..4) c.drawRect(cx + k * hw * 0.1f - hw * 0.012f, hy + hh * 0.3f, cx + k * hw * 0.1f + hw * 0.012f, hy + hh * 0.75f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.006f; p.color = 0x48FFFFFF
                c.drawPath(Path().apply { moveTo(cx - hw * 0.85f, hy + hh * 0.12f); quadTo(cx - hw * 0.7f, hy + hh * 0.06f, cx - hw * 0.45f, hy + hh * 0.12f) }, p)
                c.drawPath(Path().apply { moveTo(cx + hw * 0.45f, hy + hh * 0.12f); quadTo(cx + hw * 0.7f, hy + hh * 0.06f, cx + hw * 0.85f, hy + hh * 0.12f) }, p)
                p.style = Paint.Style.FILL
                label(c, W, H, if (engaged) "Tirette de frein tirée" else "Tirette repoussée")
            }
            CtlStyle.Brake.FOOT -> {
                // pédale de stationnement au pied (gauche) + poignée de desserrage sous la planche
                val cx = W * 0.4f; val cy = H * 0.55f + anim * H * 0.12f
                p.color = 0; p.setShadowLayer(H * 0.04f, 0f, H * 0.03f, 0xC0000000.toInt()); c.drawRoundRect(RectF(cx - W * 0.14f, cy - H * 0.16f, cx + W * 0.14f, cy + H * 0.16f), H * 0.05f, H * 0.05f, p); p.clearShadowLayer(); p.color = 0xFFFFFFFF.toInt()
                p.shader = fr.motorsim.ui.material.Materials.shader(MK.RUBBER, W / 600f, 0f, 0); c.drawRoundRect(RectF(cx - W * 0.14f, cy - H * 0.16f, cx + W * 0.14f, cy + H * 0.16f), H * 0.05f, H * 0.05f, p); p.shader = null
                p.color = 0xFF050506.toInt(); for (k in -3..3) c.drawRect(cx - W * 0.11f, cy + k * H * 0.04f - H * 0.006f, cx + W * 0.11f, cy + k * H * 0.04f + H * 0.006f, p)
                val hx = W * 0.78f; val hy = H * 0.42f
                p.shader = LinearGradient(0f, hy - H * 0.06f, 0f, hy + H * 0.06f, 0xFF3A3B40.toInt(), 0xFF0C0C0E.toInt(), Shader.TileMode.CLAMP)
                c.drawRoundRect(RectF(hx - W * 0.1f, hy - H * 0.06f, hx + W * 0.1f, hy + H * 0.06f), H * 0.03f, H * 0.03f, p); p.shader = null
                fr.motorsim.ui.cluster.Icons.draw(c, fr.motorsim.ui.cluster.Icons.K.PARK, hx, hy, H * 0.08f, 0xFFB8BAC0.toInt())
                label(c, W, H, if (engaged) "Frein au pied serré" else "Desserré (poignée)")
            }
            CtlStyle.Brake.STAND -> {
                // béquille : relevée ou dépliée au sol
                val px = W * 0.35f; val py = H * 0.32f
                p.color = 0xFF1A1A1C.toInt(); c.drawRect(W * 0.08f, H * 0.86f, W * 0.92f, H * 0.9f, p)
                val ang = -30f + anim * 95f
                val ex = Kit.px(px, H * 0.55f, ang); val ey = Kit.py(py, H * 0.55f, ang)
                p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = H * 0.06f
                p.shader = LinearGradient(px, py, ex, ey, 0xFF3A3A3E.toInt(), 0xFF101012.toInt(), Shader.TileMode.CLAMP); c.drawLine(px, py, ex, ey, p); p.shader = null
                p.style = Paint.Style.FILL; p.color = 0xFF8A8C92.toInt(); c.drawCircle(px, py, H * 0.04f, p)
                label(c, W, H, if (engaged) "Béquille dépliée" else "Béquille relevée")
            }
            else -> {
                // levier à cliquet vu depuis le siège : il part du soufflet (en haut) vers le conducteur.
                // Tiré, il pivote vers le haut : sa poignée remonte à l'écran, se raccourcit (perspective)
                // et grossit en se rapprochant de l'œil ; le soufflet s'étire, ses plis s'ouvrent.
                val px = W * 0.5f; val py = H * 0.41f
                val a = Math.toRadians((5.0 + 20.0 * anim)).toFloat()
                val Lr = H * 0.62f
                val ex = px; val ey = py + Lr * kotlin.math.cos(a) * 0.95f - Lr * kotlin.math.sin(a) * 0.45f
                val near = 1f + 0.45f * kotlin.math.sin(a)                  // grossissement de l'extrémité
                val w0 = H * 0.085f; val w1 = H * 0.105f * near
                // cadre et soufflet
                val frame = RectF(px - H * 0.34f, py - H * 0.22f, px + H * 0.34f, py + H * 0.26f)
                p.color = 0; p.setShadowLayer(H * 0.03f, 0f, H * 0.015f, 0xC0000000.toInt()); c.drawRoundRect(frame, H * 0.08f, H * 0.08f, p); p.clearShadowLayer()
                val trim = if (cs.lux) 0xFF9A9CA2.toInt() else 0xFF3A3B40.toInt()
                p.shader = LinearGradient(0f, frame.top, 0f, frame.bottom, intArrayOf(Kit.mix(trim, 0xFFFFFFFF.toInt(), 0.3f), trim, Kit.mix(trim, 0xFF000000.toInt(), 0.55f)), floatArrayOf(0f, 0.25f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(frame, H * 0.08f, H * 0.08f, p)
                val gait = RectF(frame.left + H * 0.025f, frame.top + H * 0.025f, frame.right - H * 0.025f, frame.bottom - H * 0.025f)
                p.shader = fr.motorsim.ui.material.Materials.shader(if (cs.boot == CtlStyle.Boot.RUBBER) MK.RUBBER else MK.LEATHER, W / 900f, 0f, Kit.mix(cs.bootCol, 0xFF77777E.toInt(), 0.5f))
                c.drawRoundRect(gait, H * 0.06f, H * 0.06f, p)
                // bombé du soufflet tiré par le levier : clair au sommet (côté levier), plis concentriques
                p.shader = RadialGradient(px, py + H * 0.03f, gait.width() * 0.6f, intArrayOf(Kit.withAlpha(0xFFFFFFFF.toInt(), 0.16f + 0.14f * anim), 0x00000000, 0x60000000), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(gait, H * 0.06f, H * 0.06f, p); p.shader = null
                p.style = Paint.Style.STROKE
                // plis du soufflet : rayonnent du cadre vers le pied du levier ; ils se tendent quand il monte
                for (k in 0 until 12) {
                    val t = Math.toRadians(k * 30.0 + 15.0).toFloat()
                    val ox = px + kotlin.math.cos(t) * gait.width() * 0.48f; val oy = py + H * 0.02f + kotlin.math.sin(t) * gait.height() * 0.46f
                    val ix = px + kotlin.math.cos(t) * w0 * 1.1f; val iy = py + kotlin.math.sin(t) * w0 * 0.9f
                    val bend = (1f - anim) * H * 0.04f
                    val mx = (ox + ix) / 2 + kotlin.math.sin(t) * bend; val my = (oy + iy) / 2 - kotlin.math.cos(t) * bend
                    val fold = Path().apply { moveTo(ox, oy); quadTo(mx, my, ix, iy) }
                    p.strokeWidth = H * 0.012f; p.color = 0x70000000; c.drawPath(fold, p)
                    c.save(); c.translate(-H * 0.004f, -H * 0.005f)
                    p.strokeWidth = H * 0.005f; p.color = 0x30FFFFFF; c.drawPath(fold, p); c.restore()
                }
                if (cs.boot != CtlStyle.Boot.RUBBER) {
                    p.strokeWidth = H * 0.006f; p.color = cs.stitch
                    p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(H * 0.018f, H * 0.012f), 0f)
                    c.drawRoundRect(RectF(gait.left + H * 0.012f, gait.top + H * 0.012f, gait.right - H * 0.012f, gait.bottom - H * 0.012f), H * 0.05f, H * 0.05f, p)
                    p.pathEffect = null
                }
                p.style = Paint.Style.FILL
                // ombre portée du levier sur le tunnel : s'éloigne quand il monte
                p.color = Kit.withAlpha(0xFF000000.toInt(), 0.55f - 0.2f * anim)
                val so = H * (0.02f + 0.12f * anim)
                c.drawPath(Path().apply { moveTo(px - w0, py); lineTo(px + w0, py); lineTo(ex + w1 + so * 0.3f, ey + so + Lr * 0.12f * anim); lineTo(ex - w1 + so * 0.3f, ey + so + Lr * 0.12f * anim); close() }, p)
                // tige (partie basse, métal peint) puis poignée gainée
                val gx = px + (ex - px) * 0.35f; val gy = py + (ey - py) * 0.35f; val gw = w0 + (w1 - w0) * 0.35f
                val rod = Path().apply { moveTo(px - w0 * 0.7f, py); lineTo(px + w0 * 0.7f, py); lineTo(gx + gw * 0.7f, gy); lineTo(gx - gw * 0.7f, gy); close() }
                p.shader = LinearGradient(px - w0, 0f, px + w0, 0f, intArrayOf(0xFF111113.toInt(), 0xFF3A3B40.toInt(), 0xFF0A0A0B.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
                c.drawPath(rod, p)
                val grip = Path().apply { moveTo(gx - gw, gy); lineTo(gx + gw, gy); lineTo(ex + w1, ey); quadTo(ex, ey + w1 * 0.9f, ex - w1, ey); close() }
                p.shader = fr.motorsim.ui.material.Materials.shader(cs.brakeGrip, W / 700f, 0f, 0xFF3A3A3E.toInt()); c.drawPath(grip, p)
                // volume cylindrique : reflet de la lumière zénithale le long de l'arête gauche
                p.shader = LinearGradient(ex - w1, 0f, ex + w1, 0f, intArrayOf(0x90000000.toInt(), 0x70FFFFFF, 0x18FFFFFF, 0x30000000, 0xC0000000.toInt()), floatArrayOf(0f, 0.28f, 0.42f, 0.7f, 1f), Shader.TileMode.CLAMP)
                c.drawPath(grip, p); p.shader = null
                // coutures latérales de la poignée
                p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.006f; p.color = cs.stitch
                p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(H * 0.02f, H * 0.012f), 0f)
                for (sd in floatArrayOf(-0.62f, 0.62f)) c.drawLine(gx + gw * sd, gy + H * 0.02f, ex + w1 * sd, ey - H * 0.02f, p)
                p.pathEffect = null; p.style = Paint.Style.FILL
                // bouton de cliquet chromé au bout, face au conducteur (ellipse en perspective)
                val br = w1 * 0.55f
                p.color = 0xFF070708.toInt(); c.drawOval(RectF(ex - br * 1.25f, ey - br * 0.95f, ex + br * 1.25f, ey + br * 0.55f), p)
                p.shader = RadialGradient(ex - br * 0.3f, ey - br * 0.5f, br * 1.3f, intArrayOf(0xFFFFFFFF.toInt(), 0xFFB8BAC0.toInt(), 0xFF3A3B40.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
                c.drawOval(RectF(ex - br, ey - br * 0.75f, ex + br, ey + br * 0.4f), p); p.shader = null
                label(c, W, H, if (engaged) "Frein à main serré" else "Desserré")
            }
        }
    }
}
