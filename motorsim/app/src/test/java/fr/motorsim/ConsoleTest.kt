package fr.motorsim

import android.os.SystemClock
import android.view.MotionEvent
import org.robolectric.RuntimeEnvironment
import fr.motorsim.model.VehicleLoader
import fr.motorsim.ui.ButtonPart
import fr.motorsim.ui.ConsoleView
import fr.motorsim.ui.LeverPart
import fr.motorsim.ui.LamboTunnelPart
import fr.motorsim.ui.RotaryPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Consoles de sélection propres à chaque véhicule, manipulées par de vrais événements tactiles : levier glissé dans
 * sa grille, impulsions monostables, commande rotative, touches, et deux doigts à la fois.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConsoleTest {
    private val assets = File("src/main/assets/vehicles")
    private val cmds = ArrayList<String>()

    private fun console(id: String, sel: Char = 'P'): ConsoleView {
        val spec = VehicleLoader.parse(id, File(assets, "$id/vehicle.json").readText())
        val v = ConsoleView(RuntimeEnvironment.getApplication(), spec) { cmds += it }
        v.selector = sel
        v.measure(0, 0); v.layout(0, 0, 420, 700)
        return v
    }

    private var t0 = 0L
    private fun ev(v: ConsoleView, action: Int, pts: List<Pair<Float, Float>>, idx: Int = 0) {
        val now = SystemClock.uptimeMillis()
        val props = Array(pts.size) { MotionEvent.PointerProperties().apply { id = it; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(pts.size) { MotionEvent.PointerCoords().apply { x = pts[it].first; y = pts[it].second; pressure = 1f; size = 1f } }
        val a = if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP) action or (idx shl MotionEvent.ACTION_POINTER_INDEX_SHIFT) else action
        val e = MotionEvent.obtain(t0, now, a, pts.size, props, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
        v.dispatchTouchEvent(e); e.recycle()
    }

    /** Laisse les ressorts agir ~0,5 s (images dessinées comme sur l'appareil). */
    private fun settle(v: ConsoleView) {
        val c = android.graphics.Canvas(android.graphics.Bitmap.createBitmap(420, 700, android.graphics.Bitmap.Config.ARGB_8888))
        repeat(30) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16)); v.draw(c) }
    }

    /** Glisse un doigt de a à b en 12 étapes. */
    private fun drag(v: ConsoleView, a: Pair<Float, Float>, b: Pair<Float, Float>) {
        settle(v)
        t0 = SystemClock.uptimeMillis()
        ev(v, MotionEvent.ACTION_DOWN, listOf(a))
        for (i in 1..12) { val t = i / 12f; ev(v, MotionEvent.ACTION_MOVE, listOf((a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t))) }
        ev(v, MotionEvent.ACTION_UP, listOf(b))
    }
    private fun tap(v: ConsoleView, p: Pair<Float, Float>) = drag(v, p, p)
    private fun center(r: android.graphics.RectF) = r.centerX() to r.centerY()

    @Test fun c63LeverAndDriveUnit() {
        val v = console("mercedes_c63_amg_w204")
        val lever = v.selectorParts.filterIsInstance<LeverPart>().single()
        // levier tiré de P à D en suivant la grille : une seule commande, celle du cran d'arrivée
        drag(v, lever.knobPx(), lever.nodePx("D"))
        assertEquals(listOf("D"), cmds); cmds.clear()
        v.selector = 'D'
        // impulsion vers la droite de D : « + », le levier revient au centre (monostable)
        drag(v, lever.nodePx("D").let { it.first to it.second }, lever.nodePx("UP"))
        assertEquals(listOf("UP"), cmds); cmds.clear()
        // lâché à mi-chemin entre deux crans : aucune commande
        val d = lever.nodePx("D"); val n = lever.nodePx("N")
        drag(v, d, d.first to (d.second + n.second) / 2)
        assertTrue("mi-course sans effet : $cmds", cmds.isEmpty())
        // commande rotative C / S / S+ / M / RS : appui à droite = un cran
        val dial = v.selectorParts.filterIsInstance<RotaryPart>().single()
        tap(v, dial.r.right - 10f to dial.r.centerY())
        assertEquals(listOf("MODE+"), cmds); cmds.clear()
        // deux doigts : l'un pousse le levier en impulsion « − », l'autre tourne la commande, en même temps
        settle(v); t0 = SystemClock.uptimeMillis()
        val k = lever.nodePx("D"); val m = lever.nodePx("DOWN"); val r = dial.r.right - 10f to dial.r.centerY()
        ev(v, MotionEvent.ACTION_DOWN, listOf(k))
        ev(v, MotionEvent.ACTION_POINTER_DOWN, listOf(k, r), 1)
        for (i in 1..10) { val t = i / 10f; ev(v, MotionEvent.ACTION_MOVE, listOf((k.first + (m.first - k.first) * t) to k.second, r)) }
        ev(v, MotionEvent.ACTION_POINTER_UP, listOf(m, r), 1)
        ev(v, MotionEvent.ACTION_UP, listOf(m))
        assertEquals(setOf("DOWN", "MODE+"), cmds.toSet()); cmds.clear()
    }

    @Test fun rs3TiptronicLane() {
        val v = console("audi_rs3_8v", 'D')
        val lever = v.selectorParts.filterIsInstance<LeverPart>().single()
        drag(v, lever.nodePx("D"), lever.nodePx("M"))
        assertEquals(listOf("AM"), cmds); cmds.clear()
        v.manual = true
        drag(v, lever.nodePx("M"), lever.nodePx("UP"))
        assertEquals(listOf("UP"), cmds); cmds.clear()
        drag(v, lever.nodePx("M"), lever.nodePx("D"))
        assertTrue("retour en D = automatique : $cmds", cmds.contains("AM"))
    }

    @Test fun turboSToggleIsMonostable() {
        val v = console("porsche_911_turbo_s_992", 'P')
        val lever = v.selectorParts.filterIsInstance<LeverPart>().single()
        drag(v, lever.nodePx("HOME"), lever.nodePx("R"))
        assertEquals(listOf("R"), cmds); cmds.clear()
        drag(v, lever.nodePx("HOME"), lever.nodePx("D"))
        assertEquals(listOf("D"), cmds); cmds.clear()
        v.selector = 'D'
        drag(v, lever.nodePx("HOME"), lever.nodePx("D"))   // D tiré une deuxième fois : manuel
        assertEquals(listOf("AM"), cmds); cmds.clear()
        tap(v, center(v.selectorParts.filterIsInstance<ButtonPart>().first { it.id == "P" }.r))
        assertEquals(listOf("P"), cmds)
    }

    @Test fun ferrariBridgeAndManettino() {
        val v = console("ferrari_458_speciale", 'N')
        val b = v.selectorParts.filterIsInstance<ButtonPart>()
        tap(v, center(b.first { it.id == "R" }.r)); tap(v, center(b.first { it.id == "AM" }.r)); tap(v, center(b.first { it.id == "LAUNCH" }.r))
        assertEquals(listOf("R", "AM", "LAUNCH"), cmds); cmds.clear()
        val dial = v.selectorParts.filterIsInstance<RotaryPart>().single()
        tap(v, dial.r.left + 10f to dial.r.centerY())    // à gauche en première position : butée, rien
        assertTrue(cmds.isEmpty())
    }

    @Test fun aventadorTunnelStripAndKeys() {
        val v = console("lambo_aventador_ultimae", 'P')
        val t = v.selectorParts.filterIsInstance<LamboTunnelPart>().single()
        settle(v)   // les zones de contact sont posées au premier dessin, comme sur l'appareil
        fun at(id: String) = t.centerOf(id)!!.let { it.x to it.y }
        tap(v, at("MODE+")); tap(v, at("MODE+")); tap(v, at("MODE-"))
        tap(v, at("R")); tap(v, at("AM")); tap(v, at("P"))
        assertEquals(listOf("MODE+", "MODE+", "MODE-", "R", "AM", "P"), cmds)
    }

    @Test fun huracanTunnelLeverKeysAndAnima() {
        val v = console("lambo_huracan_performante", 'P')
        val t = v.selectorParts.filterIsInstance<LamboTunnelPart>().single()
        settle(v)   // les zones de contact sont posées au premier dessin, comme sur l'appareil
        fun at(id: String) = t.centerOf(id)!!.let { it.x to it.y }
        tap(v, at("R")); tap(v, at("P")); tap(v, at("AM")); tap(v, at("ANIMA+")); tap(v, at("ANIMA-"))
        assertEquals(listOf("R", "P", "AM", "MODE+", "MODE-"), cmds)
    }

    @Test fun everyAutomatedGearboxHasItsOwnConsole() {
        val ids = assets.listFiles()!!.map { it.name }.filter {
            val t = File(assets, "$it/vehicle.json").readText(); !t.contains("\"type\": \"manual\"")
        }
        for (id in ids) assertTrue("$id : console dédiée", console(id).selectorParts.isNotEmpty())
    }
}
