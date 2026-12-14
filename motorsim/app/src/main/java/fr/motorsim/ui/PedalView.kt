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
class PedalView(ctx: Context, private val spec: VehicleSpec, private val only: Set<Int>? = null, private val viewFrac: Float = 0.54f,
                private val onChange: (Int, Float) -> Unit) : View(ctx) {
    constructor(ctx: Context, spec: VehicleSpec, onChange: (Int, Float) -> Unit) : this(ctx, spec, null, 0.54f, onChange)

    enum class Mat { RUBBER, ALU, ALU_DRILLED }
    enum class Pattern { RIBS_H, RIBS_V, STUDS, HOLES, STRIPS, NONE }
    enum class Hinge { TOP, FLOOR }

    /** Description d'une pédale : x/w/h relatifs à la vue, y = position du haut du patin. */
    class Pedal(val role: Int, val x: Float, val y: Float, val w: Float, val h: Float, val mat: Mat, val pattern: Pattern,
                val hinge: Hinge, val taper: Float, val corner: Float, val label: String) { var value = 0f; var shown = 0f; var vel = 0f }

    companion object { const val CLUTCH = 0; const val BRAKE = 1; const val THROTTLE = 2 }

    private val cs = ControlStyles.of(spec)
    private val solex = cs.pedals == "solex"
    val pedals: List<Pedal> = buildPedals()
    private val pointerPedal = HashMap<Int, Pedal>()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun buildPedals(): List<Pedal> {
        val all = fullSet()
        if (only == null) return all
        // pédalier scindé (V14) : embrayage et frein en bas à gauche, accélérateur seul en bas à droite.
        // Les patins gardent leur taille à l'écran (le dessin d'origine occupait 54 % de la largeur) ;
        // ils sont répartis dans la vue, le frein seul légèrement vers l'accélérateur comme dans l'auto.
        val sub = all.filter { it.role in only }
        val k = 0.54f / viewFrac
        return sub.mapIndexed { i, pd ->
            val w = (pd.w * k).coerceAtMost(0.8f)
            val c = when {
                sub.size == 1 && pd.role == THROTTLE -> 0.5f
                sub.size == 1 -> 0.6f
                else -> (i + 0.5f) / sub.size + (if (i == sub.size - 1) 0.04f else 0f)
            }
            Pedal(pd.role, c - w / 2, pd.y, w, pd.h, pd.mat, pd.pattern, pd.hinge, pd.taper, pd.corner, pd.label)
        }
    }

    private fun fullSet(): List<Pedal> {
        val base = basePedals()
        if (!cs.floorThrottle) return base
        // accélérateur « orgue » articulé au plancher (Porsche, BMW, Mercedes)
        return base.map { pd -> if (pd.role != THROTTLE) pd else Pedal(THROTTLE, pd.x - 0.01f, 0.16f, pd.w * 1.25f, 0.74f, pd.mat,
            if (pd.mat == Mat.RUBBER) Pattern.RIBS_H else pd.pattern, Hinge.FLOOR, 0.04f, 0.12f, "") }
    }

    private fun basePedals(): List<Pedal> {
        val manual = spec.trans.type == TransType.MANUAL
        return when (cs.pedals) {
            "solex" -> listOf(
                // VéloSoleX : pas de pédales automobiles ; frein et manette des gaz au guidon
                Pedal(BRAKE, 0.08f, 0.25f, 0.3f, 0.55f, Mat.ALU, Pattern.NONE, Hinge.TOP, 0f, 0f, "Frein"),
                Pedal(THROTTLE, 0.62f, 0.25f, 0.3f, 0.55f, Mat.ALU, Pattern.NONE, Hinge.TOP, 0f, 0f, "Gaz"))
            "2cv" -> listOf(
                // 2CV : petits patins caoutchouc ronds articulés au plancher, accélérateur étroit
                Pedal(CLUTCH, 0.12f, 0.30f, 0.12f, 0.34f, Mat.RUBBER, Pattern.RIBS_H, Hinge.FLOOR, 0.0f, 0.45f, ""),
                Pedal(BRAKE, 0.40f, 0.30f, 0.12f, 0.34f, Mat.RUBBER, Pattern.RIBS_H, Hinge.FLOOR, 0.0f, 0.45f, ""),
                Pedal(THROTTLE, 0.70f, 0.30f, 0.07f, 0.44f, Mat.RUBBER, Pattern.RIBS_V, Hinge.FLOOR, 0.0f, 0.4f, ""))
            "500" -> listOf(
                // Fiat 500 : patins caoutchouc au plancher, petit accélérateur
                Pedal(CLUTCH, 0.10f, 0.32f, 0.13f, 0.32f, Mat.RUBBER, Pattern.RIBS_H, Hinge.FLOOR, 0.05f, 0.3f, ""),
                Pedal(BRAKE, 0.38f, 0.32f, 0.14f, 0.32f, Mat.RUBBER, Pattern.RIBS_H, Hinge.FLOOR, 0.05f, 0.3f, ""),
                Pedal(THROTTLE, 0.70f, 0.40f, 0.08f, 0.3f, Mat.RUBBER, Pattern.RIBS_V, Hinge.FLOOR, 0.0f, 0.5f, ""))
            "drilled" -> listOf(
                // F40 : aluminium percé
                Pedal(CLUTCH, 0.10f, 0.22f, 0.15f, 0.46f, Mat.ALU_DRILLED, Pattern.HOLES, Hinge.TOP, 0.04f, 0.12f, ""),
                Pedal(BRAKE, 0.40f, 0.22f, 0.17f, 0.46f, Mat.ALU_DRILLED, Pattern.HOLES, Hinge.TOP, 0.04f, 0.12f, ""),
                Pedal(THROTTLE, 0.72f, 0.12f, 0.11f, 0.74f, Mat.ALU_DRILLED, Pattern.HOLES, Hinge.TOP, 0f, 0.15f, ""))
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

    // ------------------------------------------------------------------ rendu 3D
    private val sc = fr.motorsim.ui.material.Scene3D()
    private var aspect = 1f
    private var bg: android.graphics.Bitmap? = null
    private var lastT = 0L

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (w <= 0 || h <= 0) return
        aspect = w / h.toFloat()
        // caméra : le conducteur regarde le pédalier de haut, légèrement de face
        sc.tiltDeg = 16f; sc.dist = 3.2f; sc.ox = aspect / 2; sc.oy = 0.5f
        sc.setup(); sc.scale = h.toFloat(); sc.cx = w / 2f; sc.cy = h / 2f
        bg = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { if (solex) drawBars(Canvas(it), w.toFloat(), h.toFloat()) else drawFloor(Canvas(it), w.toFloat(), h.toFloat()) }
    }

    /** Moquette (fibres) et repose-pied, éclairés par le haut. */
    private fun drawFloor(c: Canvas, W: Float, H: Float) {
        // la moquette est dessinée par l'habitacle (CabinView) : ici seulement l'occlusion du pédalier
        // (cloison, dessous de planche) qui assombrit le haut de la zone des pieds
        val pp = Paint(Paint.ANTI_ALIAS_FLAG)
        pp.shader = LinearGradient(0f, 0f, 0f, H * 0.55f, 0x90000000.toInt(), 0x00000000, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H * 0.55f, pp)
        pp.shader = android.graphics.RadialGradient(W * 0.5f, H * 0.62f, W * 0.55f, 0x00000000, 0x50000000, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, pp); pp.shader = null
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        bg?.let { c.drawBitmap(it, 0f, 0f, null) } ?: run { p.color = 0xFF050506.toInt(); c.drawRect(0f, 0f, W, H, p) }
        // position affichée : le pied enfonce presque sans retard ; relâchée, la pédale remonte sous son
        // ressort et vient frapper sa butée haute (petit rebond)
        val now = android.os.SystemClock.uptimeMillis()
        val first = lastT == 0L
        val dt = if (first) 0f else ((now - lastT) / 1000f).coerceIn(0f, 0.05f); lastT = now
        var moving = false
        for (pd in pedals) {
            if (first) { pd.shown = pd.value; pd.vel = 0f; continue }
            if (dt <= 0f) { moving = true; continue }
            val press = pd.value > pd.shown
            val k = if (press) 3000f else 1500f; val cd = 2f * kotlin.math.sqrt(k) * (if (press) 1f else 0.75f)
            val n = 4; val h = dt / n
            repeat(n) {
                pd.vel += ((pd.value - pd.shown) * k - pd.vel * cd) * h; pd.shown += pd.vel * h
                if (pd.shown < 0f) { pd.shown = 0f; pd.vel = -pd.vel * 0.18f }
            }
            if (kotlin.math.abs(pd.value - pd.shown) > 0.002f || kotlin.math.abs(pd.vel) > 0.02f) moving = true
        }
        if (moving) postInvalidateOnAnimation()
        if (solex) { for (pd in pedals) drawLever(c, pd, W, H); return }
        for (pd in pedals) drawPedal(c, pd, W, H)
    }

    private fun matOf(pd: Pedal) = when (pd.mat) {
        Mat.RUBBER -> fr.motorsim.ui.material.Mat(0.10f, 0.10f, 0.11f, f0 = 0.03f, rough = 0.6f)
        else -> fr.motorsim.ui.material.Mat(0.74f, 0.75f, 0.78f, f0 = 0.9f, metal = true, rough = 0.32f)
    }

    /** Contour du patin (repère local : x 0..w, y 0..h, unités monde). */
    private fun outline(w: Float, h: Float, taper: Float, corner: Float): List<Pair<Float, Float>> {
        val t = taper * w
        val pts = listOf(t to 0f, w - t to 0f, w to h, 0f to h)
        return fr.motorsim.ui.material.Scene3D.rounded(pts, corner * w, 5)
    }

    private fun drawPedal(c: Canvas, pd: Pedal, W: Float, H: Float) {
        val v = pd.shown
        val x0 = pd.x * aspect; val w = pd.w * aspect
        val y0 = pd.y; val h = pd.h
        val thick = 0.035f
        // articulation : bras suspendu (pivot au-dessus du patin) ou pédale au plancher (pivot au bas du patin)
        val top = pd.hinge == Hinge.TOP
        val hy = if (top) y0 - 0.55f else y0 + h; val hz = if (top) 0.10f else -0.02f
        val ang = Math.toRadians((if (top) -20.0 else 26.0) * v).toFloat()
        val ca = kotlin.math.cos(ang); val sa = kotlin.math.sin(ang)
        fun P(x: Float, y: Float, z: Float): FloatArray { val dy = y - hy; val dz = z - hz; return floatArrayOf(x, hy + dy * ca - dz * sa, hz + dy * sa + dz * ca) }
        val ol = outline(w, h, pd.taper, pd.corner)
        val front = ol.map { P(x0 + it.first, y0 + it.second, 0f) }
        val back = ol.map { P(x0 + it.first, y0 + it.second, -thick) }
        val m = matOf(pd)
        // ombre portée sur la moquette (plan arrière)
        sc.shadow(c, front, -0.45f, p, 0.75f, H * 0.02f)
        // bras / charnière
        val armM = fr.motorsim.ui.material.Mat(0.07f, 0.07f, 0.08f, f0 = 0.04f, rough = 0.35f)
        val cxp = x0 + w / 2
        if (top) {
            val aw = w * 0.11f
            val arm = listOf(P(cxp - aw, y0 - 0.55f, -0.02f), P(cxp + aw, y0 - 0.55f, -0.02f), P(cxp + aw, y0 + h * 0.25f, -thick - 0.01f), P(cxp - aw, y0 + h * 0.25f, -thick - 0.01f))
            sc.face(c, arm, armM, p, twoSided = true)
        } else {
            val bw = w * 0.35f
            val boss = listOf(P(cxp - bw, y0 + h - 0.02f, 0f), P(cxp + bw, y0 + h - 0.02f, 0f), P(cxp + bw, y0 + h + 0.05f, -0.06f), P(cxp - bw, y0 + h + 0.05f, -0.06f))
            sc.face(c, boss, armM, p, twoSided = true)
        }
        // chants (épaisseur), du plus loin au plus proche
        val sides = ArrayList<Pair<List<FloatArray>, Float>>()
        for (k in ol.indices) { val j = (k + 1) % ol.size; val q = listOf(back[k], back[j], front[j], front[k]); sides.add(q to sc.avgDepth(q)) }
        for ((q, _) in sides.sortedBy { it.second }) sc.face(c, q, m, p, twoSided = true)
        // face avant ombrée (reflets mobiles avec l'angle)
        sc.face(c, front, m, p, nOverride = floatArrayOf(0f, -sa, ca))
        // matière et motif antidérapant dans le plan de la face (perspective exacte)
        val o = P(x0, y0, 0f); val ux = P(x0 + 1f, y0, 0f); val vy = P(x0, y0 + 1f, 0f)
        val mtx = sc.planeMatrix(o, floatArrayOf(ux[0] - o[0], ux[1] - o[1], ux[2] - o[2]), floatArrayOf(vy[0] - o[0], vy[1] - o[1], vy[2] - o[2]))
        c.save(); c.concat(mtx)
        val path = Path(); ol.forEachIndexed { i, q -> if (i == 0) path.moveTo(q.first * 100, q.second * 100) else path.lineTo(q.first * 100, q.second * 100) }; path.close()
        c.clipPath(path)
        val kind = if (pd.mat == Mat.RUBBER) fr.motorsim.ui.material.Materials.Kind.RUBBER else fr.motorsim.ui.material.Materials.Kind.BRUSHED_ALU
        p.shader = fr.motorsim.ui.material.Materials.shader(kind, 0.25f, 0f)
        fr.motorsim.ui.cluster.Kit.multiply(p); p.alpha = if (pd.mat == Mat.RUBBER) 255 else 170
        c.drawPath(path, p); p.xfermode = null; p.alpha = 255; p.shader = null
        if (pd.mat == Mat.RUBBER) rubberLip(c, path, w * 100, h * 100)
        pattern(c, pd, w * 100, h * 100)
        if (pd.mat == Mat.RUBBER) {
            // lustre d'usure là où appuie la semelle (centre bas du patin)
            p.shader = android.graphics.RadialGradient(w * 50, h * 62, w * 42, 0x1EFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawPath(path, p); p.shader = null
        }
        c.restore()
        // arête avant : chanfrein usiné sur l'aluminium (fil de lumière net), arrondi mat sur le caoutchouc
        p.style = Paint.Style.STROKE
        val ep = Path(); sc.addPoly(front, ep)
        if (pd.mat == Mat.RUBBER) { p.strokeWidth = H * 0.004f; p.color = 0x22FFFFFF }
        else { p.strokeWidth = H * 0.0045f; p.color = 0x78FFFFFF }
        c.drawPath(ep, p); p.style = Paint.Style.FILL
    }

    /** Lèvre moulée du couvre-pédale caoutchouc : bourrelet sur le pourtour, ombre interne. */
    private fun rubberLip(c: Canvas, path: Path, pw: Float, ph: Float) {
        p.style = Paint.Style.STROKE; p.shader = null
        p.strokeWidth = pw * 0.09f; p.color = 0x60000000; c.drawPath(path, p)
        p.strokeWidth = pw * 0.05f; p.shader = LinearGradient(0f, 0f, 0f, ph, intArrayOf(0x34FFFFFF, 0x10FFFFFF, 0x00000000), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p); p.shader = null
        p.style = Paint.Style.FILL
    }

    /** Motif en relief dessiné en coordonnées locales du patin (lumière venant du haut). */
    private fun pattern(c: Canvas, pd: Pedal, pw: Float, ph: Float) {
        val dark = 0xFF060607.toInt(); val lite = 0x60FFFFFF
        when (pd.pattern) {
            Pattern.RIBS_H -> {
                // nervures moulées : chaque côte est un boudin arrondi (dessus éclairé, flanc bas dans l'ombre),
                // séparé de la suivante par une gorge ; les côtes s'arrêtent avant la lèvre du bord
                val n = (ph / (pw * 0.12f)).toInt().coerceIn(6, 30)
                val gap = ph / n
                for (i in 0 until n) {
                    val y0 = gap * i + gap * 0.18f; val y1 = gap * (i + 1) - gap * 0.12f
                    if (y0 < ph * 0.07f || y1 > ph * 0.95f) continue
                    val rr = RectF(pw * 0.1f, y0, pw * 0.9f, y1)
                    p.color = 0xB0000000.toInt(); c.drawRoundRect(RectF(rr.left, rr.top + gap * 0.08f, rr.right, rr.bottom + gap * 0.1f), gap * 0.3f, gap * 0.3f, p)
                    p.shader = LinearGradient(0f, rr.top, 0f, rr.bottom, intArrayOf(0xFF3A3B40.toInt(), 0xFF1E1F22.toInt(), 0xFF0C0C0E.toInt()), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
                    c.drawRoundRect(rr, gap * 0.3f, gap * 0.3f, p); p.shader = null
                    p.color = 0x28FFFFFF; c.drawRect(rr.left + gap * 0.3f, rr.top + gap * 0.04f, rr.right - gap * 0.3f, rr.top + gap * 0.1f, p)
                }
            }
            Pattern.RIBS_V -> for (i in 0 until 7) {
                val gap = pw / 7f
                val x0 = gap * i + gap * 0.2f; val x1 = gap * (i + 1) - gap * 0.2f
                if (x0 < pw * 0.08f || x1 > pw * 0.92f) continue
                val rr = RectF(x0, ph * 0.08f, x1, ph * 0.92f)
                p.color = 0xA0000000.toInt(); c.drawRoundRect(RectF(rr.left + gap * 0.06f, rr.top + gap * 0.1f, rr.right + gap * 0.08f, rr.bottom + gap * 0.1f), gap * 0.3f, gap * 0.3f, p)
                p.shader = LinearGradient(rr.left, 0f, rr.right, 0f, intArrayOf(0xFF34353A.toInt(), 0xFF1C1D20.toInt(), 0xFF0A0A0C.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(rr, gap * 0.3f, gap * 0.3f, p); p.shader = null
            }
            Pattern.STRIPS -> for (i in 0 until 5) {
                // bandes de caoutchouc rapportées sur l'aluminium
                val y = ph * (0.12f + 0.8f * i / 5)
                val rr = RectF(pw * 0.12f, y, pw * 0.88f, y + ph * 0.075f)
                p.shader = fr.motorsim.ui.material.Materials.shader(fr.motorsim.ui.material.Materials.Kind.RUBBER, 0.2f, 0f)
                c.drawRoundRect(rr, pw * 0.04f, pw * 0.04f, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = pw * 0.008f; p.color = 0x50000000
                c.drawRoundRect(rr, pw * 0.04f, pw * 0.04f, p)
                p.color = lite; c.drawLine(rr.left + pw * 0.03f, rr.bottom, rr.right - pw * 0.03f, rr.bottom, p); p.style = Paint.Style.FILL
            }
            Pattern.STUDS -> {
                val cols = 3; val rows = (ph / pw * 3.2f).toInt().coerceIn(3, 12)
                for (i in 0 until cols) for (j in 0 until rows) {
                    val cx = pw * (0.25f + 0.25f * i); val cy = ph * (0.1f + 0.8f * j / (rows - 1).coerceAtLeast(1))
                    p.color = 0x70000000; c.drawCircle(cx + pw * 0.01f, cy + pw * 0.015f, pw * 0.075f, p)
                    p.shader = android.graphics.RadialGradient(cx - pw * 0.02f, cy - pw * 0.025f, pw * 0.08f, 0xFF4A4A52.toInt(), 0xFF0E0E10.toInt(), Shader.TileMode.CLAMP)
                    c.drawCircle(cx, cy, pw * 0.07f, p); p.shader = null
                }
            }
            Pattern.HOLES -> {
                // perçages : trou sombre (on voit la moquette au travers) avec chanfrein éclairé en bas
                val cols = 3; val rows = (ph / pw * 3.0f).toInt().coerceIn(3, 12)
                for (i in 0 until cols) for (j in 0 until rows) {
                    val cx = pw * (0.24f + 0.26f * i); val cy = ph * (0.1f + 0.8f * j / (rows - 1).coerceAtLeast(1)); val rr = pw * 0.085f
                    p.color = 0x90FFFFFF.toInt(); c.drawCircle(cx, cy + rr * 0.12f, rr, p)
                    p.color = 0xFF050506.toInt(); c.drawCircle(cx, cy, rr * 0.92f, p)
                    p.color = 0xFF1A1A1E.toInt(); c.drawCircle(cx, cy + rr * 0.25f, rr * 0.55f, p)
                }
            }
            Pattern.NONE -> {}
        }
    }

    /** Solex : fond = extrémités du guidon et poignées caoutchouc. */
    private fun drawBars(c: Canvas, W: Float, H: Float) {
        val pp = Paint(Paint.ANTI_ALIAS_FLAG)
        pp.shader = LinearGradient(0f, 0f, 0f, H, 0xFF2A2B2E.toInt(), 0xFF0A0A0B.toInt(), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, pp); pp.shader = null
        for (pd in pedals) {
            val x0 = pd.x * W; val x1 = (pd.x + pd.w) * W; val y = pd.y * H
            // tube de guidon peint noir puis poignée caoutchouc côté extérieur
            pp.shader = LinearGradient(0f, y - H * 0.06f, 0f, y + H * 0.06f, intArrayOf(0xFF3A3A3E.toInt(), 0xFF0C0C0E.toInt(), 0xFF000000.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            val grip = if (pd.role == BRAKE) RectF(x0 - W * 0.06f, y - H * 0.06f, x1 - W * 0.02f, y + H * 0.06f) else RectF(x0 + W * 0.02f, y - H * 0.06f, x1 + W * 0.06f, y + H * 0.06f)
            pp.color = 0; pp.setShadowLayer(H * 0.03f, 0f, H * 0.03f, 0xC0000000.toInt()); c.drawRoundRect(grip, H * 0.06f, H * 0.06f, pp); pp.clearShadowLayer()
            pp.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(grip, H * 0.06f, H * 0.06f, pp); pp.shader = null
            pp.color = 0x70000000; for (k in 1 until 14) { val gx = grip.left + grip.width() * k / 14; c.drawRect(gx - W * 0.002f, grip.top + H * 0.01f, gx + W * 0.002f, grip.bottom - H * 0.01f, pp) }
            pp.color = 0x28FFFFFF; c.drawRect(grip.left + H * 0.04f, grip.top + H * 0.022f, grip.right - H * 0.04f, grip.top + H * 0.032f, pp)
        }
    }

    /** Solex : levier en alliage qui pivote vers la poignée quand on le tire. */
    private fun drawLever(c: Canvas, pd: Pedal, W: Float, H: Float) {
        val left = pd.role == BRAKE
        val px = if (left) (pd.x + pd.w) * W else pd.x * W; val py = pd.y * H + H * 0.07f
        val len = pd.w * W * 1.05f
        val a0 = if (left) 168f else 12f; val a = a0 + (if (left) -1f else 1f) * (-14f * pd.shown)
        val ex = Kit.px(px, len, a); val ey = Kit.py(py + H * 0.12f, len, a) + H * 0.12f * (1 - pd.shown) * 0.6f
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = H * 0.05f; p.color = 0x90000000.toInt(); c.drawLine(px, py + H * 0.04f, ex, ey + H * 0.04f, p)
        p.strokeWidth = H * 0.04f
        p.shader = LinearGradient(0f, ey - H * 0.03f, 0f, ey + H * 0.03f, intArrayOf(0xFFF0F1F3.toInt(), 0xFF9A9CA2.toInt(), 0xFF4A4C50.toInt()), null, Shader.TileMode.CLAMP)
        c.drawLine(px, py, ex, ey, p); p.shader = null; p.style = Paint.Style.FILL
        p.shader = android.graphics.RadialGradient(px - H * 0.01f, py - H * 0.01f, H * 0.06f, 0xFFCDD0D4.toInt(), 0xFF2A2C30.toInt(), Shader.TileMode.CLAMP); c.drawCircle(px, py, H * 0.045f, p); p.shader = null
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = H * 0.07f; typeface = fr.motorsim.ui.cluster.Fonts.dinCond; color = 0xFF8A8C92.toInt() }
        c.drawText(pd.label, (pd.x + pd.w / 2) * W, H * 0.93f, tp)
    }

    private fun shade(c: Int, k: Float) = Kit.mix(0xFF000000.toInt(), c, k)
}
