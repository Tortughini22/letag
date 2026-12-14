package fr.motorsim.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/**
 * Mode diagnostic (masqué par défaut, appui long sur « ◀ Marque ») : état interne de la boîte et mesures de
 * fonctionnement réelles de l'appareil — cadence d'affichage, images en retard, temps de calcul et sous-alimentations
 * de l'audio, mémoire. Ce panneau n'existe pas dans la vraie voiture : il n'est jamais affiché hors de ce mode.
 */
class DiagnosticView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL); color = 0xFFD8DCE2.toInt() }
    var lines: List<String> = emptyList()

    // ---------- cadence d'affichage (fenêtre glissante de 2 s) ----------
    private val frameMs = FloatArray(240); private var n = 0; private var head = 0
    var fps = 0f; private set
    var p95 = 0f; private set
    var worst = 0f; private set
    /** Images de plus de 25 ms (au moins une image sautée à 60 Hz) depuis l'ouverture. */
    var late = 0; private set
    var frames = 0L; private set

    fun frame(dtSec: Float) {
        val ms = dtSec * 1000f
        frameMs[head] = ms; head = (head + 1) % frameMs.size; if (n < frameMs.size) n++
        frames++
        if (frames > 30 && ms > 25f) late++
        if (frames % 30L == 0L && n > 10) {
            val a = frameMs.copyOf(n); a.sort()
            p95 = a[(n * 0.95f).toInt().coerceAtMost(n - 1)]; worst = a[n - 1]
            fps = 1000f / (a.average().toFloat().coerceAtLeast(1f))
        }
    }

    override fun onDraw(c: Canvas) {
        if (lines.isEmpty()) return
        val W = width.toFloat(); val H = height.toFloat()
        p.color = 0xC8050608.toInt(); c.drawRoundRect(RectF(0f, 0f, W, H), H * 0.08f, H * 0.08f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f; p.color = 0x6050FF90
        c.drawRoundRect(RectF(1f, 1f, W - 1f, H - 1f), H * 0.08f, H * 0.08f, p); p.style = Paint.Style.FILL
        val lh = H / (lines.size + 0.8f)
        // police condensée, taille ajustée pour que la ligne la plus longue tienne dans le panneau
        tp.textSize = lh * 0.72f
        var widest = 1f
        for (l in lines) widest = maxOf(widest, tp.measureText(l))
        if (widest > W * 0.96f) tp.textSize *= W * 0.96f / widest
        lines.forEachIndexed { i, l -> c.drawText(l, W * 0.02f, lh * (i + 1.05f), tp) }
    }
}
