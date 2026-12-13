package fr.motorsim.ui.cluster

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Témoins lumineux normalisés (pictogrammes ISO 2575 simplifiés). */
object Icons {
    enum class K { BATTERY, OIL, GLOW, ENGINE, BRAKE, ABS, AIRBAG, SEATBELT, HIGHBEAM, TURN_L, TURN_R, ESP, COOLANT, FUEL, PARK, EPC }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(c: Canvas, k: K, cx: Float, cy: Float, s: Float, color: Int) {
        p.color = color; p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.09f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        val h = s / 2f
        when (k) {
            K.BATTERY -> {
                c.drawRect(cx - h * 0.9f, cy - h * 0.45f, cx + h * 0.9f, cy + h * 0.6f, p)
                c.drawLine(cx - h * 0.6f, cy - h * 0.45f, cx - h * 0.6f, cy - h * 0.65f, p)
                c.drawLine(cx + h * 0.6f, cy - h * 0.45f, cx + h * 0.6f, cy - h * 0.65f, p)
                c.drawLine(cx - h * 0.7f, cy, cx - h * 0.3f, cy, p)
                c.drawLine(cx + h * 0.3f, cy, cx + h * 0.7f, cy, p); c.drawLine(cx + h * 0.5f, cy - h * 0.2f, cx + h * 0.5f, cy + h * 0.2f, p)
            }
            K.OIL -> {
                val path = Path().apply {
                    moveTo(cx - h * 0.9f, cy - h * 0.1f); lineTo(cx - h * 0.4f, cy - h * 0.1f); lineTo(cx - h * 0.2f, cy - h * 0.35f)
                    lineTo(cx + h * 0.3f, cy - h * 0.35f); lineTo(cx + h * 0.95f, cy - h * 0.6f); lineTo(cx + h * 0.4f, cy + h * 0.35f)
                    lineTo(cx - h * 0.55f, cy + h * 0.35f); close()
                }
                c.drawPath(path, p)
                c.drawLine(cx - h * 0.1f, cy - h * 0.35f, cx - h * 0.1f, cy - h * 0.6f, p)
                c.drawLine(cx - h * 0.3f, cy - h * 0.6f, cx + h * 0.1f, cy - h * 0.6f, p)
                p.style = Paint.Style.FILL; c.drawCircle(cx + h * 0.95f, cy - h * 0.1f, s * 0.05f, p)
            }
            K.GLOW -> {
                val path = Path().apply {
                    moveTo(cx - h * 0.9f, cy - h * 0.2f)
                    for (i in 0..4) { val x = cx - h * 0.6f + i * h * 0.3f; quadTo(x - h * 0.15f, cy - h * 0.8f, x, cy - h * 0.2f) }
                    lineTo(cx + h * 0.9f, cy - h * 0.2f)
                }
                c.drawPath(path, p)
                c.drawLine(cx - h * 0.9f, cy + h * 0.3f, cx + h * 0.9f, cy + h * 0.3f, p)
            }
            K.ENGINE, K.EPC -> {
                val path = Path().apply {
                    moveTo(cx - h * 0.75f, cy - h * 0.2f); lineTo(cx - h * 0.45f, cy - h * 0.2f); lineTo(cx - h * 0.45f, cy - h * 0.45f)
                    lineTo(cx + h * 0.35f, cy - h * 0.45f); lineTo(cx + h * 0.5f, cy - h * 0.25f); lineTo(cx + h * 0.85f, cy - h * 0.25f)
                    lineTo(cx + h * 0.85f, cy + h * 0.5f); lineTo(cx - h * 0.35f, cy + h * 0.5f); lineTo(cx - h * 0.55f, cy + h * 0.25f)
                    lineTo(cx - h * 0.75f, cy + h * 0.25f); close()
                }
                c.drawPath(path, p)
                if (k == K.EPC) { p.style = Paint.Style.FILL; p.textSize = s * 0.32f; p.textAlign = Paint.Align.CENTER; Kit.textCentered(c, "EPC", cx + h * 0.15f, cy + h * 0.05f, p) }
            }
            K.BRAKE, K.PARK -> {
                c.drawCircle(cx, cy, h * 0.6f, p)
                c.drawArc(RectF(cx - h * 0.95f, cy - h * 0.85f, cx + h * 0.95f, cy + h * 0.85f), 140f, 80f, false, p)
                c.drawArc(RectF(cx - h * 0.95f, cy - h * 0.85f, cx + h * 0.95f, cy + h * 0.85f), -40f, 80f, false, p)
                p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.textSize = s * 0.55f; p.typeface = Kit.condensedBold
                Kit.textCentered(c, if (k == K.BRAKE) "!" else "P", cx, cy, p)
            }
            K.ABS -> {
                c.drawCircle(cx, cy, h * 0.6f, p)
                c.drawArc(RectF(cx - h * 0.95f, cy - h * 0.85f, cx + h * 0.95f, cy + h * 0.85f), 140f, 80f, false, p)
                c.drawArc(RectF(cx - h * 0.95f, cy - h * 0.85f, cx + h * 0.95f, cy + h * 0.85f), -40f, 80f, false, p)
                p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.textSize = s * 0.3f; p.typeface = Kit.condensedBold
                Kit.textCentered(c, "ABS", cx, cy, p)
            }
            K.AIRBAG -> {
                c.drawCircle(cx - h * 0.35f, cy - h * 0.55f, h * 0.15f, p)
                c.drawLine(cx - h * 0.4f, cy - h * 0.3f, cx - h * 0.2f, cy + h * 0.3f, p)
                c.drawLine(cx - h * 0.2f, cy + h * 0.3f, cx + h * 0.2f, cy + h * 0.3f, p)
                c.drawCircle(cx + h * 0.45f, cy - h * 0.1f, h * 0.35f, p)
            }
            K.SEATBELT -> {
                c.drawCircle(cx, cy - h * 0.6f, h * 0.18f, p)
                c.drawLine(cx - h * 0.4f, cy + h * 0.7f, cx - h * 0.25f, cy - h * 0.3f, p)
                c.drawLine(cx + h * 0.4f, cy + h * 0.7f, cx + h * 0.25f, cy - h * 0.3f, p)
                c.drawLine(cx - h * 0.25f, cy - h * 0.3f, cx + h * 0.25f, cy - h * 0.3f, p)
                c.drawLine(cx + h * 0.3f, cy - h * 0.3f, cx - h * 0.3f, cy + h * 0.5f, p)
            }
            K.HIGHBEAM -> {
                c.drawArc(RectF(cx - h * 0.2f, cy - h * 0.5f, cx + h * 0.6f, cy + h * 0.5f), -90f, 180f, false, p)
                c.drawLine(cx + h * 0.2f, cy - h * 0.5f, cx + h * 0.2f, cy + h * 0.5f, p)
                for (i in 0..3) { val y = cy - h * 0.45f + i * h * 0.3f; c.drawLine(cx - h * 0.9f, y, cx - h * 0.35f, y, p) }
            }
            K.TURN_L, K.TURN_R -> {
                val d = if (k == K.TURN_L) -1f else 1f
                p.style = Paint.Style.FILL
                val path = Path().apply {
                    moveTo(cx + d * h * 0.9f, cy); lineTo(cx + d * h * 0.1f, cy - h * 0.6f); lineTo(cx + d * h * 0.1f, cy - h * 0.25f)
                    lineTo(cx - d * h * 0.8f, cy - h * 0.25f); lineTo(cx - d * h * 0.8f, cy + h * 0.25f); lineTo(cx + d * h * 0.1f, cy + h * 0.25f)
                    lineTo(cx + d * h * 0.1f, cy + h * 0.6f); close()
                }
                c.drawPath(path, p)
            }
            K.ESP -> {
                val path = Path().apply {
                    moveTo(cx - h * 0.6f, cy + h * 0.1f); lineTo(cx - h * 0.45f, cy - h * 0.35f); lineTo(cx + h * 0.45f, cy - h * 0.35f)
                    lineTo(cx + h * 0.6f, cy + h * 0.1f); close()
                }
                c.drawPath(path, p)
                c.drawArc(RectF(cx - h * 0.9f, cy + h * 0.25f, cx - h * 0.1f, cy + h * 0.9f), 200f, 140f, false, p)
                c.drawArc(RectF(cx + h * 0.1f, cy + h * 0.25f, cx + h * 0.9f, cy + h * 0.9f), 200f, 140f, false, p)
            }
            K.COOLANT -> {
                c.drawLine(cx, cy - h * 0.8f, cx, cy + h * 0.2f, p)
                for (i in 0..2) c.drawLine(cx, cy - h * (0.6f - i * 0.25f), cx + h * 0.35f, cy - h * (0.6f - i * 0.25f), p)
                c.drawCircle(cx, cy + h * 0.35f, h * 0.15f, p)
                val path = Path().apply { moveTo(cx - h * 0.9f, cy + h * 0.7f); quadTo(cx - h * 0.45f, cy + h * 0.45f, cx, cy + h * 0.7f); quadTo(cx + h * 0.45f, cy + h * 0.95f, cx + h * 0.9f, cy + h * 0.7f) }
                c.drawPath(path, p)
            }
            K.FUEL -> {
                c.drawRoundRect(RectF(cx - h * 0.6f, cy - h * 0.75f, cx + h * 0.15f, cy + h * 0.8f), h * 0.08f, h * 0.08f, p)
                c.drawLine(cx - h * 0.45f, cy - h * 0.3f, cx, cy - h * 0.3f, p)
                c.drawLine(cx + h * 0.15f, cy - h * 0.1f, cx + h * 0.45f, cy - h * 0.1f, p)
                c.drawLine(cx + h * 0.45f, cy - h * 0.1f, cx + h * 0.45f, cy + h * 0.45f, p)
                c.drawLine(cx + h * 0.45f, cy - h * 0.4f, cx + h * 0.65f, cy - h * 0.6f, p)
            }
        }
        p.style = Paint.Style.STROKE
    }
}
