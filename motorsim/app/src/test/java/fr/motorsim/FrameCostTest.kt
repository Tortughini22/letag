package fr.motorsim

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import fr.motorsim.sim.Cmd
import fr.motorsim.ui.SimActivity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * Coût d'une image : octets alloués et temps de dessin par vue, moteur tournant, sur la JVM (rendu Skia natif de
 * Robolectric). Le temps n'est pas celui d'un téléphone ; les allocations, elles, sont celles du code de l'application
 * (chaque objet créé par image finit en travail pour le ramasse-miettes, cause classique de saccades sur Android).
 * Vérifie aussi qu'aucune vue de commande ne chevauche une autre.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land-xhdpi")
class FrameCostTest {
    private val mx = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
    private val getAlloc = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
    private fun allocated() = getAlloc.invoke(mx, Thread.currentThread().id) as Long

    private fun measure(id: String, sb: StringBuilder): Long {
        org.robolectric.shadows.ShadowChoreographer.setPaused(true)
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val ctl = Robolectric.buildActivity(SimActivity::class.java, Intent().putExtra("vehicle", id)).setup()
        val a = ctl.get()
        val sim = SimActivity::class.java.getDeclaredField("sim").apply { isAccessible = true }.get(a) as fr.motorsim.sim.SimCore
        sim.inputs.brake = 1f; sim.inputs.clutch = 1f; sim.send(Cmd.Ignition(true))
        repeat(150) { sim.advance(0.02f) }
        sim.inputs.starter = true; repeat(200) { sim.advance(0.01f) }; sim.inputs.starter = false
        repeat(100) { sim.advance(0.01f) }
        sim.inputs.throttle = 0.5f
        repeat(300) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); sim.advance(0.016f) }
        val root = a.window.decorView as ViewGroup
        val content = (root.findViewById<ViewGroup>(android.R.id.content)).getChildAt(0) as ViewGroup
        val views = (0 until content.childCount).map { content.getChildAt(it) }.filter { it.visibility == View.VISIBLE && it.width > 0 }
        val bmps = views.associateWith { Bitmap.createBitmap(it.width, it.height, Bitmap.Config.ARGB_8888) }
        // chauffe (caches, textures)
        repeat(60) { for (v in views) v.draw(Canvas(bmps[v]!!)) }
        val n = 120
        val bytes = HashMap<View, Long>(); val nanos = HashMap<View, Long>(); val redraws = HashMap<View, Int>()
        var frameBytes = 0L
        repeat(n) {
            val f0 = allocated()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); sim.advance(0.016f)
            frameBytes += allocated() - f0
            for (v in views) {
                // comme sur l'appareil : seule une vue invalidée est redessinée
                if (!v.isDirty) continue
                redraws[v] = (redraws[v] ?: 0) + 1
                val c = Canvas(bmps[v]!!)
                val b0 = allocated(); val t0 = System.nanoTime()
                v.draw(c)
                nanos[v] = (nanos[v] ?: 0L) + System.nanoTime() - t0
                bytes[v] = (bytes[v] ?: 0L) + allocated() - b0
            }
        }
        var total = frameBytes / n
        sb.append("$id : boucle d'image ${frameBytes / n / 1024} Ko/image\n")
        for (v in views.sortedByDescending { bytes[it] ?: 0L }) {
            val kb = (bytes[v] ?: 0L) / n
            total += kb
            sb.append("   ${v.javaClass.simpleName.padEnd(18)} ${(kb / 1024).toString().padStart(5)} Ko/image  ${"%.1f".format((nanos[v] ?: 0L) / n / 1e6)} ms  redessinée ${redraws[v] ?: 0}/$n\n")
        }
        for (v in views) v.draw(Canvas(bmps[v]!!))
        val overlaps = overlaps(views, bmps)
        sb.append("   chevauchements visibles : ${if (overlaps.isEmpty()) "aucun" else overlaps.joinToString()}\n")
        overlapCount += overlaps.size
        ctl.pause().stop().destroy()
        return total
    }

    private var overlapCount = 0
    private fun label(v: View) = v.javaClass.simpleName + ((v as? android.widget.TextView)?.text?.let { " « $it »" } ?: "")
    private fun visible(px: Int) = (px ushr 24) > 40 && maxOf(px shr 16 and 255, px shr 8 and 255, px and 255) > 28

    /** Chevauchement réellement visible : pixels dessinés (non noirs, non transparents) par deux vues au même endroit. */
    private fun overlaps(views: List<View>, bmps: Map<View, Bitmap>): List<String> {
        val out = ArrayList<String>()
        for (i in views.indices) for (j in i + 1 until views.size) {
            val a = views[i]; val b = views[j]
            if (a.tag == "overlay" || b.tag == "overlay") continue   // message passager, panneau de diagnostic
            if (a.tag == "backdrop" || b.tag == "backdrop") continue  // habitacle dessiné sous toutes les commandes
            val r = android.graphics.Rect(a.left, a.top, a.right, a.bottom)
            if (!r.intersect(b.left, b.top, b.right, b.bottom)) continue
            var both = 0
            for (y in r.top until r.bottom step 2) for (x in r.left until r.right step 2) {
                if (visible(bmps[a]!!.getPixel(x - a.left, y - a.top)) && visible(bmps[b]!!.getPixel(x - b.left, y - b.top))) both++
            }
            if (both > 6) out += "${label(a)} / ${label(b)} ($both px)"
        }
        return out
    }

    @Test fun frameCost() {
        val ids = (System.getProperty("motorsim.shots") ?: "mercedes_c63_amg_w204,porsche_911_turbo_s_992,lambo_huracan_performante,vw_golf4_tdi130,ferrari_458_speciale")
            .split(',').filter { it.isNotBlank() }.map { it.substringBefore(':') }
        val sb = StringBuilder()
        val worst = ids.maxOf { measure(it, sb) }
        File("build/sim-wav").mkdirs(); File("build/sim-wav/frame_cost.txt").writeText(sb.toString())
        println(sb)
        assertTrue("aucun chevauchement visible entre commandes ($overlapCount)", overlapCount == 0)
        assertTrue("allocations par image raisonnables (${worst / 1024} Ko)", worst < 400 * 1024)
    }
}
