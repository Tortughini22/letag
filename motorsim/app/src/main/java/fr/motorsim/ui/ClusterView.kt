package fr.motorsim.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import fr.motorsim.ui.cluster.ClusterRenderer
import fr.motorsim.ui.cluster.ClusterState

/** Affiche le combiné du véhicule en respectant ses proportions. */
class ClusterView(ctx: Context, val renderer: ClusterRenderer) : View(ctx) {
    val state = ClusterState()
    var dt = 1f / 60f
    private val rect = RectF()

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        val a = renderer.aspect
        val w: Float; val h: Float
        if (W / H > a) { h = H; w = H * a } else { w = W; h = W / a }
        rect.set((W - w) / 2, (H - h) / 2, (W + w) / 2, (H + h) / 2)
        renderer.draw(c, rect, state, dt)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) renderer.onTap(e.x, e.y, rect)
        return true
    }
}
