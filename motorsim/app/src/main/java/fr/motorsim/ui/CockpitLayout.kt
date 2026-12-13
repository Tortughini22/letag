package fr.motorsim.ui

import android.content.Context
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup

/** Disposition proportionnelle : chaque enfant occupe un rectangle exprimé en fractions de l'écran. */
class CockpitLayout(ctx: Context) : ViewGroup(ctx) {
    private val rects = HashMap<View, RectF>()

    fun add(v: View, l: Float, t: Float, r: Float, b: Float) { rects[v] = RectF(l, t, r, b); addView(v) }

    override fun onMeasure(wms: Int, hms: Int) {
        val w = MeasureSpec.getSize(wms); val h = MeasureSpec.getSize(hms)
        for (i in 0 until childCount) {
            val c = getChildAt(i); val f = rects[c] ?: continue
            c.measure(MeasureSpec.makeMeasureSpec(((f.right - f.left) * w).toInt(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(((f.bottom - f.top) * h).toInt(), MeasureSpec.EXACTLY))
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l; val h = b - t
        for (i in 0 until childCount) {
            val c = getChildAt(i); val f = rects[c] ?: continue
            c.layout((f.left * w).toInt(), (f.top * h).toInt(), (f.right * w).toInt(), (f.bottom * h).toInt())
        }
    }
}
