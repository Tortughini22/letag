package fr.motorsim

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.robolectric.RuntimeEnvironment
import fr.motorsim.ui.IgnitionView
import fr.motorsim.ui.LamboStartView
import fr.motorsim.ui.VehicleRepository
import fr.motorsim.ui.material.Materials
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Rendus isolés à haute résolution des éléments en relief (contrôle visuel face aux photos de référence). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land-xhdpi")
class VisualTest {
    private val out = File(System.getProperty("motorsim.shotdir") ?: "build/screenshots", "visual").apply { mkdirs() }
    private val ctx get() = RuntimeEnvironment.getApplication()

    private fun render(v: View, w: Int, h: Int, name: String) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        FileOutputStream(File(out, "$name.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("PNG -> ${File(out, "$name.png").absolutePath}")
    }

    private val stub = object : IgnitionView.Listener {
        override fun ignition(on: Boolean) {}
        override fun starter(on: Boolean) {}
        override fun startStop() {}
        override fun isOn() = false
        override fun isRunning() = false
    }

    @Test fun materials() {
        for (k in Materials.Kind.values()) {
            val t = Materials.tile(k, 256)
            val b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            for (i in 0..1) for (j in 0..1) c.drawBitmap(t, i * 256f, j * 256f, null)
            FileOutputStream(File(out, "mat_${k.name.lowercase()}.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Séquences du cache : fermé, relevé progressivement, ouvert, bouton enfoncé ; contact coupé ou mis. */
    @Test fun lamboFlaps() {
        val w = (System.getProperty("motorsim.vw") ?: "1100").toInt(); val h = (w * 0.56f).toInt()
        val frames = (System.getProperty("motorsim.flapframes") ?: "").isNotBlank()
        for (id in listOf("lambo_huracan_performante", "lambo_aventador_ultimae")) {
            val spec = VehicleRepository.byId(ctx, id)
            val v = LamboStartView(ctx, spec, stub)
            val short = id.substringAfter("lambo_").substringBefore("_")
            v.pose(0f, 0f, false, false, 0f); render(v, w, h, "${short}_a_closed_off")
            v.pose(0f, 0f, true, false, 0.85f); render(v, w, h, "${short}_b_closed_contact")
            v.pose(30f, 0f, true, false, 0.85f); render(v, w, h, "${short}_c_lift30")
            v.pose(60f, 0f, true, false, 0.85f); render(v, w, h, "${short}_d_lift60")
            v.pose(78f, 0f, true, false, 0.85f); render(v, w, h, "${short}_e_open")
            v.pose(78f, 1f, true, true, 1f, 2); render(v, w, h, "${short}_f_pressed_running")
            if (frames) for (i in 0..47) {
                val t = i / 47f
                val a = if (t < 0.5f) 78f * easeOut(t * 2) else 78f * (1 - easeOut((t - 0.5f) * 2))
                v.pose(a, 0f, true, false, 0.85f); render(v, w / 2, h / 2, "anim_${short}_%02d".format(i))
            }
        }
    }

    private fun easeOut(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)
}
