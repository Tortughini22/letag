package fr.motorsim.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.Kit
import fr.motorsim.ui.material.Materials

/**
 * Habitacle derrière les commandes : planche de bord (dessus éclairé, arête, face verticale), jonc décoratif,
 * console centrale autour de la commande de boîte, tunnel et moquette des pieds. Les matières viennent de
 * [CtlStyle] (cuir, Alcantara, plastique grainé, tôle peinte…). Les commandes sont posées par-dessus : rien
 * ici ne se dessine au-dessus d'elles.
 *
 * Le dessin est statique (mis en cache) et ne change qu'avec la taille, le mode nuit et l'éclairage du combiné.
 * Proportions et teintes sont des choix d'après les intérieurs de série : ce ne sont pas des relevés.
 */
class CabinView(
    ctx: Context, private val spec: VehicleSpec,
    /** Fractions de l'écran utilisées par la disposition (SimActivity). */
    private val top: Float, private val row: Float, private val low: Float,
    private val leftW: Float, private val colR: Float, private val bar: Float,
) : View(ctx) {
    private val cs = ControlStyles.of(spec)
    private val solex = spec.id == "velosolex_3800"
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var cache: Bitmap? = null
    private var key = ""

    var night = false
        set(v) { if (field != v) { field = v; invalidate() } }
    /** Rétroéclairage du combiné (0..1) : la nuit, il éclaire faiblement la planche autour de lui. */
    var glow = 0f
        set(v) { val q = (v * 4f).toInt() / 4f; if (field != q) { field = q; invalidate() } }

    override fun onDraw(c: Canvas) {
        val w = width; val h = height
        if (w <= 0 || h <= 0) return
        val k = "$w×$h|$night|$glow"
        if (k != key || cache == null) {
            key = k
            if (cache?.width != w || cache?.height != h) cache = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            cache!!.eraseColor(0xFF000000.toInt())
            if (!solex) render(Canvas(cache!!), w.toFloat(), h.toFloat())
        }
        c.drawBitmap(cache!!, 0f, 0f, null)
    }

    private fun tex(kind: Materials.Kind, scale: Float, tint: Int, rot: Float = 0f) =
        Materials.shader(kind, scale, rot, tint)

    private fun render(c: Canvas, W: Float, H: Float) {
        val s = H / 1080f                     // unité d'échelle des textures
        val yCrest = (top + 0.045f) * H        // arête de la planche
        val yLow = (row + 0.052f) * H          // lèvre basse de la planche
        val painted = cs.dashKind == Materials.Kind.PAINT
        // ---------- pied de pare-brise : sombre, reflet du ciel très atténué
        p.shader = LinearGradient(0f, 0f, 0f, yCrest, intArrayOf(0xFF07080A.toInt(), 0xFF0B0C0F.toInt(), 0xFF101114.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, yCrest, p)
        // ---------- planche : matière
        // les plastiques de planche, très sombres en teinte, prennent un peu de lumière du jour
        val dTint = if (cs.dashKind == Materials.Kind.PLASTIC_GRAIN) Kit.mix(cs.dashTint, 0xFF55565C.toInt(), 0.28f) else cs.dashTint
        p.shader = tex(cs.dashKind, s * (if (painted) 2f else 1.2f), dTint)
        c.drawRect(0f, bar * H * 0.6f, W, yLow, p)
        // dessus de planche (face au ciel) : plus clair, assombri vers le pare-brise
        p.shader = LinearGradient(0f, bar * H * 0.6f, 0f, yCrest,
            intArrayOf(0xA0000000.toInt(), 0x10000000, if (painted) 0x30FFFFFF else 0x22FFFFFF), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, bar * H * 0.6f, W, yCrest, p)
        // arête arrondie : fil de lumière puis ombre propre sous l'arête
        p.shader = LinearGradient(0f, yCrest - H * 0.012f, 0f, yCrest + H * 0.03f,
            intArrayOf(0x00FFFFFF, if (painted) 0x70FFFFFF else (if (cs.lux) 0x30FFFFFF else 0x40FFFFFF), 0x00FFFFFF, 0x50000000, 0x00000000),
            floatArrayOf(0f, 0.25f, 0.42f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, yCrest - H * 0.012f, W, yCrest + H * 0.03f, p)
        // face verticale : s'assombrit vers le bas (elle regarde les genoux, loin de la lumière)
        p.shader = LinearGradient(0f, yCrest, 0f, yLow, intArrayOf(0x00000000, 0x28000000, if (painted) 0x50000000 else 0x70000000),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, yCrest, W, yLow, p)
        // reflet diffus de la fenêtre latérale (gauche) sur la planche
        p.shader = RadialGradient(0f, yCrest, W * 0.35f, if (painted) 0x30FFFFFF else 0x14FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawRect(0f, bar * H * 0.6f, W * 0.4f, yLow, p)
        p.shader = null
        // ---------- couture le long de l'arête (planches gainées)
        if (cs.dashStitch != 0) seam(c, 0f, W, yCrest - H * 0.018f, H)
        // ---------- vis apparentes : tôle peinte de la 2 CV (planche rivetée / vissée)
        if (spec.id == "citroen_2cv6") for (x in floatArrayOf(0.03f, 0.205f, 0.795f, 0.97f)) screw(c, x * W, (row + 0.03f) * H, H * 0.009f)
        // ---------- occlusion autour de la visière du combiné (le boîtier sort de la planche)
        val cl = RectF(0.20f * W, top * H, 0.80f * W, row * H)
        p.shader = RadialGradient(cl.centerX(), cl.centerY() + cl.height() * 0.1f, cl.width() * 0.62f,
            intArrayOf(0xA0000000.toInt(), 0x60000000, 0x00000000), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        c.save(); c.scale(1f, cl.height() / cl.width() * 1.9f, cl.centerX(), cl.centerY()); c.drawCircle(cl.centerX(), cl.centerY(), cl.width() * 0.62f, p); c.restore()
        p.shader = null
        // ---------- jonc décoratif sous le combiné
        cs.inlayKind?.let { k -> inlay(c, k, W, H) }
        // ---------- console centrale haute (autour de la commande de boîte), séparée par un joint
        console(c, W, H, yLow)
        // ---------- lèvre basse de la planche, puis l'ombre dans les pieds
        p.shader = LinearGradient(0f, yLow - H * 0.01f, 0f, yLow + H * 0.004f, intArrayOf(0x00FFFFFF, if (painted) 0x50FFFFFF else 0x22FFFFFF, 0x00000000), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, yLow - H * 0.01f, W, yLow + H * 0.004f, p)
        footwell(c, W, H, yLow, s)
        tunnel(c, W, H, yLow, s)
        p.shader = null
        // ---------- nuit : habitacle presque noir, lueur du combiné sur la planche
        if (night) {
            p.color = 0xE6000000.toInt(); c.drawRect(0f, 0f, W, H, p)
            if (glow > 0f) {
                p.shader = RadialGradient(W / 2, (top + row) / 2 * H, W * 0.42f, Kit.withAlpha(0xFFB8C8FF.toInt(), 0.10f * glow), 0x00000000, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, W, yLow, p); p.shader = null
            }
        }
    }

    /** Couture double : rainure, fils en relief (ombre décalée), trous aux extrémités. */
    private fun seam(c: Canvas, x0: Float, x1: Float, y: Float, H: Float) {
        p.shader = null; p.style = Paint.Style.STROKE
        p.strokeWidth = H * 0.003f; p.color = 0x90000000.toInt(); c.drawLine(x0, y, x1, y, p)
        p.strokeWidth = H * 0.0015f; p.color = 0x1AFFFFFF; c.drawLine(x0, y + H * 0.0025f, x1, y + H * 0.0025f, p)
        for (dy in floatArrayOf(-0.007f, 0.007f)) {
            val yy = y + dy * H
            p.strokeCap = Paint.Cap.ROUND
            p.pathEffect = DashPathEffect(floatArrayOf(H * 0.009f, H * 0.006f), 0f)
            p.strokeWidth = H * 0.0032f; p.color = 0x80000000.toInt(); c.drawLine(x0, yy + H * 0.0015f, x1, yy + H * 0.0015f, p)
            p.strokeWidth = H * 0.0026f; p.color = cs.dashStitch; c.drawLine(x0, yy, x1, yy, p)
            p.strokeWidth = H * 0.0009f; p.color = 0x40FFFFFF; c.drawLine(x0, yy - H * 0.0008f, x1, yy - H * 0.0008f, p)
            p.pathEffect = null; p.strokeCap = Paint.Cap.BUTT
        }
        p.style = Paint.Style.FILL
    }

    /** Vis à tête bombée cruciforme, avec ombre de contact. */
    private fun screw(c: Canvas, x: Float, y: Float, r: Float) {
        p.shader = RadialGradient(x, y + r * 0.4f, r * 1.6f, 0x90000000.toInt(), 0x00000000, Shader.TileMode.CLAMP); c.drawCircle(x, y + r * 0.4f, r * 1.6f, p)
        p.shader = RadialGradient(x - r * 0.35f, y - r * 0.4f, r * 1.4f, intArrayOf(0xFFE8E9EC.toInt(), 0xFF8A8C92.toInt(), 0xFF3A3B40.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.28f; p.color = 0xC0202124.toInt()
        c.drawLine(x - r * 0.6f, y - r * 0.6f, x + r * 0.6f, y + r * 0.6f, p); c.drawLine(x - r * 0.6f, y + r * 0.6f, x + r * 0.6f, y - r * 0.6f, p)
        p.style = Paint.Style.FILL
    }

    /** Jonc décoratif horizontal sous le combiné : chanfrein clair en haut, joint sombre en bas. */
    private fun inlay(c: Canvas, k: Materials.Kind, W: Float, H: Float) {
        val y0 = (row + 0.010f) * H; val y1 = (row + 0.036f) * H
        val x0 = 0f; val x1 = colR * W - H * 0.012f
        val r = RectF(x0, y0, x1, y1)
        // joint (rainure d'assemblage) autour du jonc
        p.shader = null; p.color = 0xD0000000.toInt(); c.drawRect(r.left, r.top - H * 0.003f, r.right + H * 0.003f, r.bottom + H * 0.003f, p)
        p.shader = when (k) {
            Materials.Kind.BRUSHED_ALU -> tex(k, H / 1400f, cs.inlayTint)
            else -> tex(k, H / 1500f, cs.inlayTint, if (k == Materials.Kind.WOVEN_CARBON) 45f else 0f)
        }
        c.drawRect(r, p)
        // relief : vernis du carbone ou reflet anisotrope de l'aluminium (bandeau qui suit la lumière de gauche)
        p.shader = when (k) {
            Materials.Kind.BRUSHED_ALU -> LinearGradient(r.left, 0f, r.right, 0f, intArrayOf(0x40000000, 0x50FFFFFF, 0x10000000, 0x30FFFFFF, 0x60000000), floatArrayOf(0f, 0.18f, 0.45f, 0.7f, 1f), Shader.TileMode.CLAMP)
            Materials.Kind.PIANO_BLACK -> LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0x50FFFFFF, 0x08FFFFFF, 0x00000000), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
            else -> LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0x38FFFFFF, 0x00FFFFFF, 0x30000000), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(r, p)
        p.shader = null
        p.color = 0x50FFFFFF; c.drawRect(r.left, r.top, r.right, r.top + H * 0.0018f, p)
        p.color = 0x90000000.toInt(); c.drawRect(r.left, r.bottom - H * 0.002f, r.right, r.bottom, p)
    }

    /** Console centrale haute : panneau dans la matière de la console, joint d'assemblage tout autour. */
    private fun console(c: Canvas, W: Float, H: Float, yLow: Float) {
        val r = RectF(colR * W - H * 0.006f, top * H - H * 0.006f, W + H * 0.02f, yLow - H * 0.004f)
        val rr = H * 0.03f
        // joint : rainure sombre, arête claire du panneau
        p.shader = null; p.color = 0xF0000000.toInt(); c.drawRoundRect(RectF(r.left - H * 0.005f, r.top - H * 0.005f, r.right, r.bottom + H * 0.005f), rr, rr, p)
        val painted = cs.dashKind == Materials.Kind.PAINT
        p.shader = if (painted) tex(cs.dashKind, H / 540f, cs.dashTint) else tex(cs.console, H / 900f, cs.consoleTint)
        c.drawRoundRect(r, rr, rr, p)
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0x24FFFFFF, 0x00000000, 0x80000000.toInt()), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(r, rr, rr, p)
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.0025f
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, 0x40FFFFFF, 0x08FFFFFF, Shader.TileMode.CLAMP); c.drawRoundRect(r, rr, rr, p)
        p.shader = null; p.style = Paint.Style.FILL
    }

    /** Pieds : moquette (ou tapis caoutchouc, ou composite nu) dans l'ombre de la planche. */
    private fun footwell(c: Canvas, W: Float, H: Float, yLow: Float, s: Float) {
        val fk = cs.floorKind
        p.shader = tex(fk, s * (if (fk == Materials.Kind.CARPET) 1.1f else 1.4f), cs.floorTint, if (fk == Materials.Kind.WOVEN_CARBON) 45f else 0f)
        c.drawRect(0f, yLow, W, H, p)
        // ombre portée de la planche, plus claire vers le siège
        p.shader = LinearGradient(0f, yLow, 0f, H, intArrayOf(0xF0000000.toInt(), 0x98000000.toInt(), 0x48000000), floatArrayOf(0f, 0.25f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, yLow, W, H, p)
        // tapis de sol du conducteur (bord surpiqué) sous le pédalier gauche, et talonnette sous l'accélérateur
        if (fk == Materials.Kind.CARPET) {
            // tapis en perspective (plus étroit vers la planche), coins arrondis par CornerPathEffect
            val mt = (low + 0.10f) * H; val ml = W * 0.02f; val mr = leftW * W - H * 0.02f
            val mat = Path().apply { moveTo(ml + H * 0.05f, mt); lineTo(mr - H * 0.05f, mt); lineTo(mr, H + H * 0.05f); lineTo(ml, H + H * 0.05f); close() }
            p.pathEffect = CornerPathEffect(H * 0.035f)
            p.shader = tex(Materials.Kind.CARPET, s * 0.9f, Kit.mix(cs.floorTint, 0xFF000000.toInt(), 0.25f))
            c.drawPath(mat, p)
            p.shader = LinearGradient(0f, mt, 0f, H, intArrayOf(0xD0000000.toInt(), 0x60000000, 0x38000000), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP); c.drawPath(mat, p)
            // ganse du tapis : bordure cousue, sombre, à peine éclairée sur son bombé
            p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.010f; p.color = 0xC0050506.toInt()
            c.drawPath(mat, p)
            p.strokeWidth = H * 0.002f; p.color = 0x10FFFFFF
            c.save(); c.translate(0f, -H * 0.004f); c.drawPath(mat, p); c.restore()
            p.pathEffect = null; p.style = Paint.Style.FILL
            // talonnette caoutchouc (usure du talon droit)
            val hp = RectF(0.845f * W, 0.955f * H, 0.955f * W, H + H * 0.02f)
            p.shader = tex(Materials.Kind.RUBBER, s, 0); c.drawRoundRect(hp, H * 0.015f, H * 0.015f, p)
            p.shader = null; p.color = 0x60000000; c.drawRoundRect(hp, H * 0.015f, H * 0.015f, p)
            p.color = 0x14FFFFFF; var x = hp.left + H * 0.012f
            while (x < hp.right - H * 0.01f) { c.drawRect(x, hp.top + H * 0.008f, x + H * 0.004f, hp.bottom - H * 0.01f, p); x += H * 0.014f }
        }
        p.shader = null
    }

    /** Tunnel central : flancs en perspective, dessus dans la matière de la console, joint avec la moquette. */
    private fun tunnel(c: Canvas, W: Float, H: Float, yLow: Float, s: Float) {
        val l0 = (leftW + 0.055f) * W; val r0 = 0.80f * W    // largeur du dessus, en haut
        val l1 = (leftW + 0.008f) * W; val r1 = 0.81f * W                  // en bas (plus proche)
        val yTop = yLow + H * 0.008f
        val topFace = Path().apply { moveTo(l0, yTop); lineTo(r0, yTop); lineTo(r1, H); lineTo(l1, H); close() }
        // ombre du tunnel sur la moquette
        p.shader = null; p.color = 0x90000000.toInt()
        c.drawPath(Path().apply { moveTo(l0 - H * 0.03f, yTop); lineTo(r0 + H * 0.03f, yTop); lineTo(r1 + H * 0.04f, H); lineTo(l1 - H * 0.04f, H); close() }, p)
        val painted = cs.dashKind == Materials.Kind.PAINT
        val k = if (cs.floorKind == Materials.Kind.RUBBER) Materials.Kind.RUBBER else cs.console
        p.shader = if (painted && k != Materials.Kind.RUBBER) tex(cs.dashKind, s * 2f, cs.dashTint) else tex(k, s * 1.1f, cs.consoleTint)
        c.drawPath(topFace, p)
        // galbe : dessus plus clair au centre, bords qui plongent vers la moquette
        p.shader = LinearGradient(l1, 0f, r1, 0f, intArrayOf(0xB0000000.toInt(), 0x20000000, 0x10FFFFFF, 0x20000000, 0xB0000000.toInt()),
            floatArrayOf(0f, 0.12f, 0.5f, 0.88f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(topFace, p)
        p.shader = LinearGradient(0f, yTop, 0f, H, 0xC0000000.toInt(), 0x30000000, Shader.TileMode.CLAMP); c.drawPath(topFace, p)
        // arêtes du tunnel : liseré de lumière côté conducteur
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = H * 0.003f
        p.color = 0x30FFFFFF; c.drawLine(l0, yTop, l1, H, p); c.drawLine(r0, yTop, r1, H, p)
        if (cs.lux && cs.dashStitch != 0 && k != Materials.Kind.RUBBER) {
            p.pathEffect = DashPathEffect(floatArrayOf(H * 0.009f, H * 0.006f), 0f); p.strokeWidth = H * 0.0026f; p.color = cs.dashStitch
            val d = H * 0.02f
            c.drawLine(l0 + d, yTop + d, l1 + d * 1.3f, H, p); c.drawLine(r0 - d, yTop + d, r1 - d * 1.3f, H, p)
            p.pathEffect = null
        }
        p.style = Paint.Style.FILL
    }
}
