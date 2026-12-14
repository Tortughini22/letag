package fr.motorsim.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import fr.motorsim.ui.cluster.Fonts
import fr.motorsim.ui.cluster.Kit
import fr.motorsim.ui.material.Materials
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Commandes de transmission du tunnel central des deux Lamborghini, dessinées comme UNE pièce (et non comme
 * des touches indépendantes posées sur une platine) : même éclairage, même perspective, même matière.
 *
 * Huracán Performante — relevé sur la photo de référence img001 (habitacle Performante Spyder, carbone forgé) :
 *  - derrière le clapet START, une palette « R » facettée sort d'un cadre noir laqué bordé de deux rails chromés
 *    qui convergent vers le pare-brise ; on la TIRE vers soi (elle pivote autour de sa base puis revient seule) ;
 *  - derrière elle, deux touches anguleuses P et M en quinconce (P en haut à gauche, M en bas à droite) ;
 *  - l'ANIMA est le basculeur rouge du bas du volant (img001) : reproduit ici isolé, sur un morceau de branche
 *    inférieure en Alcantara. Les noms de mode gravés à côté sont une aide d'interface (pas sur la voiture).
 *
 * Aventador LP 780-4 Ultimae — relevé sur img007 (console, carbone tissé) :
 *  - bandeau noir laqué en hexagone allongé, incliné, avec STRADA (bas gauche), SPORT (haut), EGO (bas milieu),
 *    CORSA (haut droite) ; le mode actif est rétroéclairé en rouge, les autres en blanc lilas ; une touche
 *    anguleuse à chaque extrémité (gauche = mode précédent, droite = suivant) ;
 *  - marche arrière et passage automatique/manuel par deux touches de la console (essais Parkers, Carsales) :
 *    leur forme et leur position exactes ne sont pas visibles sur les photos reçues (hyp.) ; la touche P est
 *    conservée pour la simulation (hyp. : non confirmée sur l'Aventador).
 *
 * Proportions estimées à l'œil sur les photos : aucune cote constructeur.
 */
class LamboTunnelPart(r: RectF, private val huracan: Boolean, private val modes: List<String>) : SelPart(r) {

    // ------------------------------------------------------------------ éléments actifs
    private inner class Key(val id: String, val label: String, val lit: (ConsoleView) -> Boolean) {
        val shape = Path(); val box = RectF()
        val depth = Spring(2600f, 0.55f)
        var held = false
    }

    private val W get() = r.width()
    private val H get() = r.height()
    private fun X(f: Float) = r.left + W * f
    private fun Y(f: Float) = r.top + H * f

    private val keys = ArrayList<Key>()
    private val rLever = Spring(900f, 0.38f)      // 0 repos, 1 tirée
    private var rHeld = false
    private val rBox = RectF()
    private val anima = Spring(1500f, 0.42f)      // −1 bas, +1 haut
    private var animaDir = 0
    private val animaBox = RectF()
    private var active: Any? = null
    private var stripFlash = 0f; private var lastMode = -1

    init {
        if (huracan) {
            keys += Key("P", "P") { it.selector == 'P' }
            keys += Key("AM", "M") { it.manual }
        } else {
            keys += Key("MODE-", "") { false }
            keys += Key("MODE+", "") { false }
            keys += Key("R", "R") { it.selector == 'R' }
            keys += Key("AM", "A/M") { it.manual }
            keys += Key("P", "P") { it.selector == 'P' }
        }
    }

    /** Centre d'une commande en coordonnées de la vue (tests) : "R", "ANIMA+", "ANIMA-" ou l'id d'une touche. */
    fun centerOf(id: String): PointF? {
        if (id == "R" && huracan) return PointF(rBox.centerX(), rBox.centerY())
        if (id == "ANIMA+") return PointF(animaBox.centerX(), Y(0.77f))
        if (id == "ANIMA-") return PointF(animaBox.centerX(), Y(0.86f))
        val k = keys.firstOrNull { it.id == id } ?: return null
        if (!huracan && (k.id == "MODE-" || k.id == "MODE+")) {
            val a = Math.toRadians(-10.0); val cx = X(0.5f); val cy = Y(0.20f)
            val dx = k.box.centerX() - cx; val dy = k.box.centerY() - cy
            return PointF(cx + dx * kotlin.math.cos(a).toFloat() - dy * kotlin.math.sin(a).toFloat(), cy + dx * kotlin.math.sin(a).toFloat() + dy * kotlin.math.cos(a).toFloat())
        }
        return PointF(k.box.centerX(), k.box.centerY())
    }

    override val animating: Boolean get() =
        keys.any { !it.depth.settled(if (it.held) 1f else 0f) } || !rLever.settled(if (rHeld) 1f else 0f) ||
            !anima.settled(animaDir.toFloat()) || stripFlash > 0.001f

    // ------------------------------------------------------------------ gestes
    override fun down(x: Float, y: Float) {
        if (huracan && rBox.contains(x, y)) { active = "R"; rHeld = true; host.invalidate(); return }
        if (huracan && animaBox.contains(x, y)) { active = "ANIMA"; animaDir = if (y < animaBox.centerY()) 1 else -1; host.invalidate(); return }
        // les touches du bandeau Aventador sont dessinées tournées de −14° : on ramène le doigt dans leur repère
        fun local(k: Key): PointF = if (!huracan && (k.id == "MODE-" || k.id == "MODE+")) {
            val a = Math.toRadians(10.0); val cx = X(0.5f); val cy = Y(0.20f)
            val dx = x - cx; val dy = y - cy
            PointF(cx + dx * kotlin.math.cos(a).toFloat() - dy * kotlin.math.sin(a).toFloat(), cy + dx * kotlin.math.sin(a).toFloat() + dy * kotlin.math.cos(a).toFloat())
        } else PointF(x, y)
        val k = keys.firstOrNull { val q = local(it); it.box.contains(q.x, q.y) }
            ?: keys.minByOrNull { val q = local(it); hypot(it.box.centerX() - q.x, it.box.centerY() - q.y) }
        if (k != null) { val q = local(k); if (hypot(k.box.centerX() - q.x, k.box.centerY() - q.y) < W * 0.32f) { active = k; k.held = true } }
        host.invalidate()
    }
    override fun move(x: Float, y: Float) {
        // palette R : on peut aussi la tirer en glissant vers le bas (vers soi)
        if (active == "R") host.invalidate()
    }
    override fun up(x: Float, y: Float, inside: Boolean) {
        when (val a = active) {
            "R" -> { rHeld = false; if (inside) cmd("R") }
            "ANIMA" -> { if (inside) cmd(if (animaDir > 0) "MODE+" else "MODE-"); animaDir = 0 }
            is Key -> { a.held = false; if (inside) cmd(a.id) }
        }
        active = null; host.invalidate()
    }
    override fun cancel() { rHeld = false; animaDir = 0; keys.forEach { it.held = false }; active = null }
    override fun step(dt: Float) {
        keys.forEach { it.depth.step(if (it.held) 1f else 0f, dt) }
        rLever.step(if (rHeld) 1f else 0f, dt)
        anima.step(animaDir.toFloat(), dt)
        stripFlash = (stripFlash - dt * 2.2f).coerceAtLeast(0f)
    }

    // ------------------------------------------------------------------ outils de dessin
    private fun poly(vararg pts: Float): Path = Path().apply {
        moveTo(pts[0], pts[1]); var i = 2
        while (i < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }
        close()
    }
    private fun pts(vararg f: Float): List<PointF> = (f.indices step 2).map { PointF(X(f[it]), Y(f[it + 1])) }
    private fun path(p: List<PointF>, round: Float = 0f): Path = Path().apply {
        moveTo(p[0].x, p[0].y); for (i in 1 until p.size) lineTo(p[i].x, p[i].y); close()
    }
    private fun inset(p: List<PointF>, k: Float): List<PointF> {
        val cx = p.sumOf { it.x.toDouble() }.toFloat() / p.size; val cy = p.sumOf { it.y.toDouble() }.toFloat() / p.size
        return p.map { PointF(cx + (it.x - cx) * k, cy + (it.y - cy) * k) }
    }
    private fun offset(p: List<PointF>, dx: Float, dy: Float) = p.map { PointF(it.x + dx, it.y + dy) }

    /** Arête chromée : bande sombre, puis reflet fin, avec gradient le long du segment. */
    private fun chromeEdge(c: Canvas, p: Paint, a: PointF, b: PointF, w: Float) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = w * 1.8f; p.shader = null; p.color = 0xFF050506.toInt(); c.drawLine(a.x, a.y + w * 0.6f, b.x, b.y + w * 0.6f, p)
        p.strokeWidth = w
        p.shader = LinearGradient(a.x, a.y, b.x, b.y, intArrayOf(0xFF5A5C62.toInt(), 0xFFF4F6FA.toInt(), 0xFF8C8F96.toInt(), 0xFFFFFFFF.toInt(), 0xFF484A50.toInt()),
            floatArrayOf(0f, 0.22f, 0.5f, 0.78f, 1f), Shader.TileMode.CLAMP)
        c.drawLine(a.x, a.y, b.x, b.y, p)
        p.shader = null; p.strokeWidth = w * 0.3f; p.color = 0xD0FFFFFF.toInt()
        c.drawLine(a.x - w * 0.15f, a.y - w * 0.25f, b.x - w * 0.15f, b.y - w * 0.25f, p)
        p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
    }

    /** Surface noire laquée : fond très sombre + reflet de fenêtre (bande claire diagonale) + Fresnel en bas. */
    private fun piano(c: Canvas, p: Paint, sh: Path, b: RectF, strength: Float = 1f) {
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(b.left, b.top, b.left, b.bottom, intArrayOf(0xFF17181C.toInt(), 0xFF050506.toInt(), 0xFF0C0C0F.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(sh, p)
        c.save(); c.clipPath(sh)
        p.shader = LinearGradient(b.left, b.top, b.right, b.bottom,
            intArrayOf(0x00FFFFFF, 0x00FFFFFF, Kit.withAlpha(0x38FFFFFF, strength), 0x00FFFFFF, Kit.withAlpha(0x14FFFFFF, strength), 0x00FFFFFF),
            floatArrayOf(0f, 0.30f, 0.38f, 0.47f, 0.70f, 0.76f), Shader.TileMode.CLAMP)
        c.drawPath(sh, p); c.restore(); p.shader = null
    }

    /** Lettrage rétroéclairé (halo + cœur) ou gravé éteint. */
    private fun backlit(c: Canvas, tp: Paint, s: String, x: Float, y: Float, size: Float, color: Int, on: Float, skew: Float = 0f, rot: Float = 0f,
                        tf: android.graphics.Typeface = Fonts.euro, spacing: Float = 0.04f) {
        tp.typeface = tf; tp.textSize = size; tp.textAlign = Paint.Align.CENTER; tp.textSkewX = skew
        tp.letterSpacing = spacing
        c.save(); if (rot != 0f) c.rotate(rot, x, y)
        val fm = tp.fontMetrics; val by = y - (fm.ascent + fm.descent) / 2
        // gravure : ombre portée sombre d'un pixel
        tp.color = 0xC0000000.toInt(); c.drawText(s, x, by + size * 0.05f, tp)
        if (on > 0.01f) {
            tp.setShadowLayer(size * 0.45f, 0f, 0f, Kit.withAlpha(color, 0.85f * on)); tp.color = Kit.withAlpha(color, 0.9f * on); c.drawText(s, x, by, tp)
            tp.clearShadowLayer()
            tp.color = Kit.mix(Kit.withAlpha(color, on), 0xFFFFFFFF.toInt(), 0.35f * on); c.drawText(s, x, by, tp)
        }
        tp.color = Kit.withAlpha(0xFFB9B4C8.toInt(), 0.55f * (1f - on)); c.drawText(s, x, by, tp)
        c.restore(); tp.textSkewX = 0f; tp.letterSpacing = 0f
    }

    /**
     * Capuchon de touche anguleux : flanc biseauté (le capuchon s'enfonce de [d]), face supérieure en plastique
     * noir mat légèrement bombé, arête haute éclairée, ombre de contact qui se resserre quand la touche descend.
     */
    private fun keycap(c: Canvas, p: Paint, outline: List<PointF>, d: Float, k: Key) {
        val dd = d.coerceIn(-0.2f, 1.2f)
        val drop = W * 0.012f * dd
        val sink = offset(outline, 0f, W * 0.022f)
        // logement : creux noir avec liseré
        p.style = Paint.Style.FILL; p.shader = null
        p.color = 0xFF020203.toInt(); c.drawPath(path(inset(outline, 1.10f).let { offset(it, 0f, W * 0.01f) }), p)
        // ombre de contact
        p.color = Kit.withAlpha(0xFF000000.toInt(), 0.8f - 0.5f * dd)
        c.drawPath(path(offset(inset(outline, 1.03f), W * 0.006f, W * 0.022f - drop * 0.5f)), p)
        // flanc (visible côté conducteur)
        val top = offset(outline, 0f, drop)
        val flank = Path(); flank.addPath(path(sink)); flank.addPath(path(top))
        p.shader = LinearGradient(0f, top.minOf { it.y }, 0f, sink.maxOf { it.y }, 0xFF2A2B30.toInt(), 0xFF0A0A0C.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path(offset(outline, 0f, (W * 0.022f + drop) / 2f)), p)
        c.drawPath(path(sink), p); p.shader = null
        // face supérieure
        val b = RectF(top.minOf { it.x }, top.minOf { it.y }, top.maxOf { it.x }, top.maxOf { it.y })
        k.box.set(b.left, b.top - W * 0.02f, b.right, b.bottom + W * 0.03f)
        val face = path(top); k.shape.set(face)
        p.shader = LinearGradient(b.left, b.top, b.left, b.bottom, intArrayOf(Kit.mix(0xFF3A3B41.toInt(), 0xFF26272C.toInt(), dd), 0xFF16171A.toInt(), 0xFF0E0E11.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(face, p)
        // grain plastique
        p.shader = Materials.shader(Materials.Kind.PLASTIC_GRAIN, W / 900f, 0f, 0); p.alpha = 60; c.drawPath(face, p); p.alpha = 255
        // biseau : arête haute claire, arête basse sombre
        val inner = inset(top, 0.86f)
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.008f; p.strokeJoin = Paint.Join.ROUND
        p.color = Kit.withAlpha(0xFFFFFFFF.toInt(), 0.22f - 0.12f * dd); c.drawPath(face, p)
        p.color = 0x40000000; c.drawPath(path(inner), p)
        p.style = Paint.Style.FILL
        // reflet spéculaire de fenêtre (glisse vers le bas quand la touche s'enfonce)
        c.save(); c.clipPath(face)
        p.shader = LinearGradient(b.left, b.top + drop, b.right, b.bottom + drop, intArrayOf(0x00FFFFFF, 0x26FFFFFF, 0x00FFFFFF), floatArrayOf(0.25f, 0.36f, 0.5f), Shader.TileMode.CLAMP)
        c.drawPath(face, p); c.restore(); p.shader = null
    }

    // ------------------------------------------------------------------ fond de tunnel
    private fun base(c: Canvas, p: Paint) {
        val clip = Path().apply { addRoundRect(r, W * 0.12f, W * 0.12f, Path.Direction.CW) }
        c.save(); c.clipPath(clip)
        p.style = Paint.Style.FILL
        p.shader = Materials.shader(if (huracan) Materials.Kind.FORGED_CARBON else Materials.Kind.WOVEN_CARBON,
            W / (if (huracan) 520f else 760f), if (huracan) 12f else 45f, 0)
        c.drawRect(r, p)
        // vernis : dégradé de profondeur + reflet de pare-brise en haut
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0x40FFFFFF, 0x00000000, 0x30000000, 0x90000000.toInt()), floatArrayOf(0f, 0.18f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        p.shader = LinearGradient(r.left, r.top, r.right, r.top + H * 0.5f, intArrayOf(0x00FFFFFF, 0x22FFFFFF, 0x00FFFFFF), floatArrayOf(0.35f, 0.5f, 0.62f), Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
        c.restore()
    }

    // ------------------------------------------------------------------ Huracán
    private fun huracanTunnel(c: Canvas, p: Paint, tp: Paint) {
        // cadre noir laqué en trapèze (plus étroit vers le pare-brise), rails chromés de chaque côté
        val fr = pts(0.26f, 0.03f, 0.74f, 0.03f, 0.92f, 0.60f, 0.08f, 0.60f)
        val frPath = path(fr)
        p.color = 0xA0000000.toInt(); c.drawPath(path(offset(inset(fr, 1.04f), 0f, W * 0.025f)), p)
        piano(c, p, frPath, RectF(X(0.08f), Y(0.03f), X(0.92f), Y(0.60f)))
        // rails chromés qui convergent (photo : deux joncs brillants de part et d'autre de la palette et des touches)
        chromeEdge(c, p, PointF(X(0.30f), Y(0.05f)), PointF(X(0.13f), Y(0.585f)), W * 0.022f)
        chromeEdge(c, p, PointF(X(0.70f), Y(0.05f)), PointF(X(0.87f), Y(0.585f)), W * 0.022f)
        // fente de la palette
        val slot = pts(0.40f, 0.07f, 0.60f, 0.07f, 0.63f, 0.30f, 0.37f, 0.30f)
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.014f; p.strokeJoin = Paint.Join.ROUND
        p.shader = LinearGradient(X(0.37f), Y(0.07f), X(0.63f), Y(0.30f), intArrayOf(0xFF4A4C52.toInt(), 0xFFF0F2F6.toInt(), 0xFF5A5C62.toInt(), 0xFFC8CAD0.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPath(path(inset(slot, 1.06f)), p); p.shader = null; p.style = Paint.Style.FILL
        p.color = 0xFF000000.toInt(); c.drawPath(path(slot), p)
        p.shader = LinearGradient(0f, Y(0.07f), 0f, Y(0.30f), 0x30FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.006f; c.drawPath(path(slot), p); p.style = Paint.Style.FILL; p.shader = null

        // palette R : pivote autour de sa base (y = 0.29). Repos : penchée vers le pare-brise, on voit surtout
        // la face avant. Tirée : elle bascule vers le conducteur, la face supérieure (lettre R) se présente.
        val t = rLever.x.coerceIn(-0.15f, 1.15f)
        val pivotY = Y(0.29f)
        val len = H * (0.205f - 0.07f * t)              // longueur apparente (raccourci)
        val topY = pivotY - len
        val capH = H * (0.055f + 0.05f * t)            // face supérieure plus visible quand tirée
        val wB = W * 0.12f; val wT = W * (0.105f + 0.012f * t)
        val cx = X(0.5f)
        // ombre portée de la palette sur le cadre (s'allonge vers le bas quand on la tire)
        p.color = 0x90000000.toInt()
        c.drawPath(poly(cx - wB, pivotY + W * 0.01f, cx + wB + W * 0.03f, pivotY + W * 0.01f, cx + wT + W * 0.05f, pivotY + H * (0.03f + 0.06f * t), cx - wT + W * 0.02f, pivotY + H * (0.03f + 0.06f * t)), p)
        // flanc gauche (sombre) et droit (reflet chromé)
        val fl = W * 0.034f
        val bodyL = poly(cx - wB, pivotY, cx - wT, topY + capH, cx - wT - fl, topY + capH + H * 0.012f, cx - wB - fl, pivotY)
        p.shader = LinearGradient(cx - wB - fl, 0f, cx - wB, 0f, intArrayOf(0xFF3A3C42.toInt(), 0xFFE6E8EC.toInt(), 0xFF6A6C72.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP); c.drawPath(bodyL, p)
        val bodyR = poly(cx + wB, pivotY, cx + wT, topY + capH, cx + wT + fl, topY + capH + H * 0.012f, cx + wB + fl, pivotY)
        p.shader = LinearGradient(cx + wB, 0f, cx + wB + fl, 0f, intArrayOf(0xFFF4F6FA.toInt(), 0xFF9A9CA2.toInt(), 0xFF2A2B30.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP); c.drawPath(bodyR, p)
        // face avant : deux pans laqués de part et d'autre d'une arête verticale (la palette est pliée comme une pale)
        val front = poly(cx - wB, pivotY, cx - wT, topY + capH, cx + wT, topY + capH, cx + wB, pivotY)
        piano(c, p, front, RectF(cx - wB, topY, cx + wB, pivotY), 1.4f)
        val half = poly(cx, topY + capH, cx + wT, topY + capH, cx + wB, pivotY, cx, pivotY)
        p.color = 0x50000000; c.drawPath(half, p)
        p.shader = LinearGradient(0f, topY + capH, 0f, pivotY, intArrayOf(0x40FFFFFF, 0x08FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(poly(cx - wT, topY + capH, cx, topY + capH, cx, pivotY, cx - wB, pivotY), p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.005f; p.color = 0x70FFFFFF
        c.drawLine(cx, topY + capH, cx, pivotY, p)
        p.style = Paint.Style.FILL
        // face supérieure inclinée, plastique mat, lettre R
        val cap = poly(cx - wT, topY + capH, cx - wT * 0.86f, topY, cx + wT * 0.86f, topY, cx + wT, topY + capH)
        p.shader = LinearGradient(0f, topY, 0f, topY + capH, Kit.mix(0xFF2C2D32.toInt(), 0xFF45464C.toInt(), t), 0xFF141417.toInt(), Shader.TileMode.CLAMP); c.drawPath(cap, p)
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.008f; p.strokeJoin = Paint.Join.ROUND
        p.shader = LinearGradient(cx - wT, topY, cx + wT, topY + capH, intArrayOf(0xFF8A8C92.toInt(), 0xFFFFFFFF.toInt(), 0xFF6A6C72.toInt(), 0xFFD8DAE0.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPath(cap, p); p.shader = null; p.style = Paint.Style.FILL
        val rOn = if (host.selector == 'R') 1f else 0f
        backlit(c, tp, "R", cx, topY + capH * 0.52f, capH * 0.62f + H * 0.012f, 0xFFFF5030.toInt(), rOn)
        if (rOn == 0f) { tp.typeface = Fonts.euro; tp.textSize = capH * 0.62f + H * 0.012f; tp.color = 0xFFE8E9EE.toInt(); tp.textAlign = Paint.Align.CENTER
            val fm = tp.fontMetrics; c.drawText("R", cx, topY + capH * 0.52f - (fm.ascent + fm.descent) / 2, tp) }
        rBox.set(cx - wB * 1.6f, topY - H * 0.04f, cx + wB * 1.6f, pivotY + H * 0.03f)

        // touches P et M en quinconce (P en haut à gauche, M en bas à droite), capuchons anguleux
        val kP = keys[0]; val kM = keys[1]
        keycap(c, p, pts(0.24f, 0.345f, 0.50f, 0.345f, 0.53f, 0.375f, 0.50f, 0.44f, 0.24f, 0.44f, 0.21f, 0.40f), kP.depth.x, kP)
        keycap(c, p, pts(0.50f, 0.465f, 0.76f, 0.465f, 0.79f, 0.505f, 0.76f, 0.56f, 0.50f, 0.56f, 0.47f, 0.53f), kM.depth.x, kM)
        for (k in listOf(kP, kM)) {
            val on = if (k.lit(host)) 1f else 0f
            val dy = W * 0.012f * k.depth.x.coerceIn(0f, 1f)
            backlit(c, tp, k.label, k.box.centerX(), k.box.centerY() - W * 0.005f + dy, H * 0.05f, 0xFFFFB238.toInt(), on)
            if (on == 0f) { tp.typeface = Fonts.euro; tp.textSize = H * 0.05f; tp.color = 0xFFE4E5EA.toInt(); tp.textAlign = Paint.Align.CENTER
                val fm = tp.fontMetrics; c.drawText(k.label, k.box.centerX(), k.box.centerY() - W * 0.005f + dy - (fm.ascent + fm.descent) / 2, tp) }
            // témoin LED dans l'angle de la touche
            p.color = if (on > 0f) 0xFFFFB238.toInt() else 0xFF2A1A08.toInt()
            if (on > 0f) p.setShadowLayer(W * 0.02f, 0f, 0f, 0xC0FFB238.toInt())
            c.drawCircle(k.box.right - W * 0.05f, k.box.top + W * 0.05f + dy, W * 0.011f, p); p.clearShadowLayer()
        }
        animaSwitch(c, p, tp)
    }

    /** ANIMA : basculeur rouge laqué dans son boîtier noir, sur la branche basse du volant (Alcantara + carbone). */
    private fun animaSwitch(c: Canvas, p: Paint, tp: Paint) {
        // bas du volant (img001) : jante en Alcantara à surpiqûres jaunes, branche inférieure en carbone forgé
        val rimR = W * 0.95f; val rcx = X(0.5f); val rcy = Y(0.965f) - rimR
        val rimRect = RectF(rcx - rimR, rcy - rimR, rcx + rimR, rcy + rimR)
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT
        p.strokeWidth = H * 0.085f; p.color = 0xA0000000.toInt()
        c.drawArc(RectF(rimRect.left, rimRect.top + W * 0.02f, rimRect.right, rimRect.bottom + W * 0.02f), 40f, 100f, false, p)
        p.shader = Materials.shader(Materials.Kind.ALCANTARA, W / 900f, 0f, 0xFF2E2F33.toInt()); c.drawArc(rimRect, 40f, 100f, false, p)
        p.shader = RadialGradient(rcx, rcy, rimR + H * 0.045f, intArrayOf(0x70000000, 0x00000000, 0x18FFFFFF, 0x80000000.toInt()), floatArrayOf((rimR - H * 0.045f) / (rimR + H * 0.045f), 0.97f, 0.985f, 1f), Shader.TileMode.CLAMP)
        c.drawArc(rimRect, 40f, 100f, false, p); p.shader = null
        p.strokeWidth = W * 0.0065f; p.color = 0xFFE9C21A.toInt()
        p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(W * 0.02f, W * 0.013f), 0f)
        for (dr in floatArrayOf(-H * 0.03f, H * 0.03f)) c.drawArc(RectF(rcx - rimR - dr, rcy - rimR - dr, rcx + rimR + dr, rcy + rimR + dr), 40f, 100f, false, p)
        p.pathEffect = null; p.style = Paint.Style.FILL
        val spoke = pts(0.14f, 0.655f, 0.86f, 0.655f, 0.76f, 0.93f, 0.24f, 0.93f)
        p.color = 0xA0000000.toInt(); c.drawPath(path(offset(spoke, 0f, W * 0.025f)), p)
        p.shader = Materials.shader(Materials.Kind.FORGED_CARBON, W / 520f, 30f, 0); c.drawPath(path(spoke), p)
        piano(c, p, path(spoke), RectF(X(0.14f), Y(0.655f), X(0.86f), Y(0.93f)), 0.6f)
        p.shader = null; p.color = 0x30000000; c.drawPath(path(spoke), p)
        // boîtier noir laqué (carbone forgé autour)
        val hous = pts(0.33f, 0.69f, 0.67f, 0.69f, 0.71f, 0.74f, 0.71f, 0.92f, 0.67f, 0.95f, 0.33f, 0.95f, 0.29f, 0.92f, 0.29f, 0.74f)
        p.color = 0xFF000000.toInt(); c.drawPath(path(offset(hous, 0f, W * 0.015f)), p)
        piano(c, p, path(hous), RectF(X(0.29f), Y(0.69f), X(0.71f), Y(0.95f)), 1.2f)
        chromeEdge(c, p, PointF(X(0.335f), Y(0.69f)), PointF(X(0.665f), Y(0.69f)), W * 0.012f)
        // basculeur : bascule autour de son axe horizontal ; la moitié enfoncée s'assombrit, l'autre se relève
        val a = anima.x.coerceIn(-1.2f, 1.2f)
        val cx = X(0.5f); val cy = Y(0.815f); val hw = W * 0.12f; val hh = H * 0.082f
        p.color = 0xFF000000.toInt(); c.drawRoundRect(RectF(cx - hw * 1.08f, cy - hh * 1.08f, cx + hw * 1.08f, cy + hh * 1.08f), W * 0.02f, W * 0.02f, p)
        val upper = RectF(cx - hw, cy - hh + a * hh * 0.08f, cx + hw, cy)
        val lower = RectF(cx - hw, cy, cx + hw, cy + hh + a * hh * 0.08f)
        fun redFace(rr: RectF, light: Float) {
            p.shader = LinearGradient(0f, rr.top, 0f, rr.bottom, intArrayOf(Kit.mix(0xFF5A0408.toInt(), 0xFFFF3A3A.toInt(), light), Kit.mix(0xFF3A0205.toInt(), 0xFFC8101A.toInt(), light), Kit.mix(0xFF200103.toInt(), 0xFF7A060C.toInt(), light)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(rr, W * 0.018f, W * 0.018f, p); p.shader = null
        }
        redFace(upper, (0.75f - 0.45f * a).coerceIn(0.1f, 1f))
        redFace(lower, (0.55f + 0.45f * a).coerceIn(0.1f, 1f))
        // arête de pivot et reflet laqué
        p.color = 0x90000000.toInt(); c.drawRect(cx - hw, cy - W * 0.004f, cx + hw, cy + W * 0.004f, p)
        p.color = 0x70FFFFFF; c.drawRoundRect(RectF(cx - hw * 0.8f, upper.top + hh * 0.08f, cx + hw * 0.8f, upper.top + hh * 0.18f), W * 0.01f, W * 0.01f, p)
        // chevrons gravés
        p.color = 0x90FFFFFF.toInt()
        c.drawPath(poly(cx, upper.top + hh * 0.35f, cx + hw * 0.22f, upper.top + hh * 0.62f, cx - hw * 0.22f, upper.top + hh * 0.62f), p)
        c.drawPath(poly(cx, lower.bottom - hh * 0.35f, cx + hw * 0.22f, lower.bottom - hh * 0.62f, cx - hw * 0.22f, lower.bottom - hh * 0.62f), p)
        animaBox.set(X(0.2f), Y(0.66f), X(0.8f), Y(0.98f))
        // aide d'interface : mode courant, gravé à droite du boîtier (absent de la voiture)
        tp.typeface = Fonts.euro; tp.textAlign = Paint.Align.CENTER; tp.textSize = H * 0.026f; tp.color = 0xA0C8CAD0.toInt()
        c.drawText("ANIMA", cx, Y(0.722f) + tp.textSize * 0.35f, tp)
        val name = modes.getOrNull(host.mode) ?: ""
        tp.textSize = H * 0.03f; tp.color = 0xFFFFC23A.toInt(); tp.setShadowLayer(H * 0.01f, 0f, 0f, 0x80FFB238.toInt())
        c.drawText(name, cx, Y(0.935f) + tp.textSize * 0.35f, tp); tp.clearShadowLayer()
    }

    // ------------------------------------------------------------------ Aventador Ultimae
    private fun aventadorTunnel(c: Canvas, p: Paint, tp: Paint) {
        if (lastMode != host.mode) { if (lastMode >= 0) stripFlash = 1f; lastMode = host.mode }
        // bandeau de modes, incliné (monte vers la droite comme sur img007) : rotation de −14° autour de son centre
        val scx = X(0.5f); val scy = Y(0.20f)
        c.save(); c.rotate(-10f, scx, scy)
        // socle : hexagone allongé noir mat, plus large que le bandeau
        val sock = pts(0.02f, 0.12f, 0.98f, 0.10f, 1.04f, 0.20f, 0.98f, 0.30f, 0.02f, 0.30f, -0.04f, 0.21f)
        p.color = 0xB0000000.toInt(); c.drawPath(path(offset(sock, 0f, W * 0.03f)), p)
        p.shader = LinearGradient(0f, Y(0.10f), 0f, Y(0.30f), 0xFF26272B.toInt(), 0xFF0B0B0D.toInt(), Shader.TileMode.CLAMP); c.drawPath(path(sock), p); p.shader = null
        // touches d'extrémité anguleuses (gauche : mode précédent ; droite : suivant)
        val kL = keys[0]; val kR = keys[1]
        keycap(c, p, pts(-0.02f, 0.205f, 0.04f, 0.135f, 0.17f, 0.135f, 0.17f, 0.285f, 0.04f, 0.285f), kL.depth.x, kL)
        keycap(c, p, pts(0.83f, 0.125f, 0.96f, 0.125f, 1.02f, 0.195f, 0.96f, 0.275f, 0.83f, 0.275f), kR.depth.x, kR)
        // flèches gravées
        p.color = 0xC8D8D8E0.toInt()
        val ly = kL.box.centerY() - W * 0.01f + W * 0.012f * kL.depth.x.coerceIn(0f, 1f); val lx = X(0.085f)
        c.drawPath(poly(lx - W * 0.03f, ly, lx + W * 0.02f, ly - W * 0.03f, lx + W * 0.02f, ly + W * 0.03f), p)
        val ry = kR.box.centerY() - W * 0.01f + W * 0.012f * kR.depth.x.coerceIn(0f, 1f); val rx = X(0.915f)
        c.drawPath(poly(rx + W * 0.03f, ry, rx - W * 0.02f, ry - W * 0.03f, rx - W * 0.02f, ry + W * 0.03f), p)
        // bandeau laqué
        val strip = pts(0.18f, 0.115f, 0.82f, 0.105f, 0.82f, 0.29f, 0.18f, 0.295f)
        piano(c, p, path(strip), RectF(X(0.18f), Y(0.105f), X(0.82f), Y(0.295f)), 1.3f)
        p.style = Paint.Style.STROKE; p.strokeWidth = W * 0.005f; p.color = 0x50FFFFFF; c.drawLine(X(0.18f), Y(0.115f), X(0.82f), Y(0.105f), p); p.style = Paint.Style.FILL
        // inscriptions : positions relevées sur img007
        val pos = mapOf("STRADA" to PointF(0.31f, 0.252f), "SPORT" to PointF(0.455f, 0.158f), "EGO" to PointF(0.535f, 0.245f), "CORSA" to PointF(0.70f, 0.150f))
        modes.forEachIndexed { i, m ->
            val q = pos[m] ?: return@forEachIndexed
            val on = if (i == host.mode) 1f else 0f
            val col = if (on > 0f) 0xFFFF2A55.toInt() else 0xFFE8E2F2.toInt()
            // éteint : blanc lilas atténué ; actif : rouge avec halo, qui « s'allume » brièvement plus fort au changement
            backlit(c, tp, m, X(q.x), Y(q.y), H * 0.036f, col, if (on > 0f) 1f else 0f, tf = Fonts.din, spacing = 0.06f)
            if (on == 0f) { tp.typeface = Fonts.din; tp.textSize = H * 0.036f; tp.letterSpacing = 0.06f; tp.color = if (host.ignition) 0xD8E6DEF4.toInt() else 0x60E6DEF4
                val fm = tp.fontMetrics; c.drawText(m, X(q.x), Y(q.y) - (fm.ascent + fm.descent) / 2, tp); tp.letterSpacing = 0f }
            else if (stripFlash > 0f) {
                tp.typeface = Fonts.din; tp.textSize = H * 0.036f; tp.letterSpacing = 0.06f
                tp.setShadowLayer(H * 0.05f * stripFlash, 0f, 0f, Kit.withAlpha(0xFFFF2A55.toInt(), stripFlash)); tp.color = Kit.withAlpha(0xFFFFFFFF.toInt(), 0.6f * stripFlash)
                val fm = tp.fontMetrics; c.drawText(m, X(q.x), Y(q.y) - (fm.ascent + fm.descent) / 2, tp); tp.clearShadowLayer()
            }
        }
        c.restore()
        // les boîtes de hit des touches tournées : approximations axiales suffisantes (rotation faible)

        // touches R, A/M et P : rangée sous le bandeau, capuchons en losange aplati (forme hyp.)
        val kRv = keys[2]; val kAM = keys[3]; val kP = keys[4]
        p.color = 0xFF030304.toInt()
        val well = pts(0.06f, 0.47f, 0.94f, 0.47f, 0.98f, 0.55f, 0.94f, 0.79f, 0.06f, 0.79f, 0.02f, 0.55f)
        p.color = 0xA0000000.toInt(); c.drawPath(path(offset(well, 0f, W * 0.025f)), p)
        piano(c, p, path(well), RectF(X(0.02f), Y(0.47f), X(0.98f), Y(0.79f)))
        chromeEdge(c, p, PointF(X(0.08f), Y(0.47f)), PointF(X(0.92f), Y(0.47f)), W * 0.014f)
        keycap(c, p, pts(0.10f, 0.52f, 0.44f, 0.52f, 0.47f, 0.58f, 0.44f, 0.64f, 0.10f, 0.64f, 0.07f, 0.58f), kRv.depth.x, kRv)
        keycap(c, p, pts(0.56f, 0.52f, 0.90f, 0.52f, 0.93f, 0.58f, 0.90f, 0.64f, 0.56f, 0.64f, 0.53f, 0.58f), kAM.depth.x, kAM)
        keycap(c, p, pts(0.36f, 0.675f, 0.64f, 0.675f, 0.67f, 0.715f, 0.64f, 0.755f, 0.36f, 0.755f, 0.33f, 0.715f), kP.depth.x, kP)
        for (k in listOf(kRv, kAM, kP)) {
            val on = if (k.lit(host)) 1f else 0f
            val dy = W * 0.012f * k.depth.x.coerceIn(0f, 1f)
            val sz = if (k === kP) H * 0.038f else H * 0.045f
            backlit(c, tp, k.label, k.box.centerX(), k.box.centerY() - W * 0.006f + dy, sz, 0xFFFF3A50.toInt(), on)
            if (on == 0f) { tp.typeface = Fonts.euro; tp.textSize = sz; tp.color = 0xFFE4E5EA.toInt(); tp.textAlign = Paint.Align.CENTER
                val fm = tp.fontMetrics; c.drawText(k.label, k.box.centerX(), k.box.centerY() - W * 0.006f + dy - (fm.ascent + fm.descent) / 2, tp) }
        }
        // vis à six pans creux du carénage (img007 : vis noire entre bandeau et commandes de droite)
        for (sx in floatArrayOf(0.12f, 0.88f)) {
            val x = X(sx); val y = Y(0.88f); val rr = W * 0.032f
            p.shader = RadialGradient(x - rr * 0.3f, y - rr * 0.3f, rr * 1.2f, 0xFF4A4B50.toInt(), 0xFF0A0A0C.toInt(), Shader.TileMode.CLAMP); c.drawCircle(x, y, rr, p); p.shader = null
            p.color = 0xFF000000.toInt(); c.drawPath(Path().apply { for (k in 0 until 6) { val a = Math.toRadians(30.0 + 60.0 * k); val px = x + rr * 0.45f * kotlin.math.cos(a).toFloat(); val py = y + rr * 0.45f * kotlin.math.sin(a).toFloat(); if (k == 0) moveTo(px, py) else lineTo(px, py) }; close() }, p)
        }
    }

    override fun draw(c: Canvas, p: Paint, tp: Paint) {
        base(c, p)
        if (huracan) huracanTunnel(c, p, tp) else aventadorTunnel(c, p, tp)
        p.shader = null; p.style = Paint.Style.FILL; tp.clearShadowLayer(); tp.textSkewX = 0f; tp.textAlign = Paint.Align.CENTER
    }
}
