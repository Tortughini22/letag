package fr.motorsim

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.robolectric.RuntimeEnvironment
import fr.motorsim.ui.IgnitionView
import fr.motorsim.ui.LamboStartView
import fr.motorsim.ui.VehicleRepository
import fr.motorsim.ui.material.Materials
import fr.motorsim.ui.cluster.ClusterRenderer
import fr.motorsim.ui.cluster.ClusterState
import android.graphics.RectF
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

    /**
     * Séquence d'états d'un combiné : éteint, accueil, contact établi, ralenti dans chaque mode,
     * montée en régime, extinction. Le temps avance par pas de 1/60 s comme à l'écran.
     */
    private fun clusterSeq(id: String, w: Int) {
        val spec = VehicleRepository.byId(ctx, id)
        val rnd = ClusterRenderer.create(spec)
        val h = (w / rnd.aspect).toInt()
        val st = ClusterState().apply { odometer = 12480.0; trip = 36.0; fuel = 0.72f; coolant = 24f; clock = "12:56"; outsideTemp = 22; selector = 'P'; gear = "P" }
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val short = id.substringAfter("_").substringBefore("_")
        val rec = (System.getProperty("motorsim.flapframes") ?: "").isNotBlank()
        var fi = 0; var frameNo = 0
        fun run(sec: Float, f: (Float) -> Unit = {}) { var t = 0f; while (t < sec) { f(t); if (st.ignition) st.ignitionTime += 1f / 60f; if (st.running) st.runTime += 1f / 60f; val cv = Canvas(b); cv.drawColor(0xFF000000.toInt()); rnd.draw(cv, rect, st, 1f / 60f); t += 1f / 60f
            if (rec && frameNo++ % 3 == 0) { val sm = Bitmap.createScaledBitmap(b, w / 2, h / 2, true); FileOutputStream(File(out, "anim_cl_${short}_%03d.png".format(fi++))).use { sm.compress(Bitmap.CompressFormat.PNG, 100, it) } } } }
        fun shot(n: String) { FileOutputStream(File(out, "cl_${short}_$n.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        run(0.1f); shot("0_off")
        st.ignition = true; st.ignitionTime = 0f
        run(0.6f); shot("1_intro06")
        run(0.9f); shot("2_intro15")
        run(2.5f); shot("3_contact")
        // démarrage : le régime monte du lancement au ralenti
        st.cranking = true; st.rpm = 250f; run(0.5f); st.cranking = false
        st.running = true; run(0.8f) { t -> st.rpm = 1050f + 1400f * kotlin.math.exp(-((t - 0.25f) * (t - 0.25f)) / 0.03f) }
        st.running = true; st.rpm = 1050f; st.coolant = 85f; st.selector = 'N'; st.gear = "N"
        for (m in spec.trans.modes.indices) { st.mode = m; st.modeName = spec.trans.modes[m]; st.manual = m == 2 && spec.ui.cluster != "lfa"; run(1.2f); shot("4_idle_m$m") }
        st.mode = 1; st.gear = "3"; st.selector = 'D'; st.manual = true; st.rpm = 6400f; st.speed = 128f; st.throttle = 0.9f; st.handbrake = false
        run(0.7f); shot("5_revs_m1")
        st.mode = 0; run(0.25f); shot("6_modefade")
        st.running = false; st.ignition = false; st.rpm = 0f; st.speed = 0f
        run(0.3f); shot("7_shutdown03")
    }

    /**
     * Vue CORSA de la Huracán avec les ressources du mod BeamNG (dossier donné par -Dmotorsim.huracanDir ; ces
     * fichiers ne sont pas dans le dépôt, le test ne fait rien sans eux). Images clés + séquence à 20 i/s.
     */
    @Test fun huracanBeam() {
        val dir = System.getProperty("motorsim.huracanDir") ?: return
        fr.motorsim.ui.cluster.Fonts.init(ctx.assets)
        val pack = fr.motorsim.ui.cluster.HuracanPack.load(File(dir)) ?: error("ressources incomplètes dans $dir")
        fr.motorsim.ui.cluster.HuracanPack.install(pack)
        println("chiffres : " + (fr.motorsim.ui.cluster.HuracanDigits.from(pack)?.let { "ok, inclinaison ${it.slant}" } ?: fr.motorsim.ui.cluster.HuracanDigits.why))
        try {
            val spec = VehicleRepository.byId(ctx, "lambo_huracan_performante")
            val rnd = ClusterRenderer.create(spec)
            val w = (System.getProperty("motorsim.vw") ?: "1400").toInt() / 2 * 2; val h = (w / rnd.aspect).toInt() / 2 * 2
            val st = ClusterState().apply { odometer = 12480.4; fuel = 0.64f; coolant = 22f; clock = "21:47"; outsideTemp = 9; selector = 'N'; gear = "N"; mode = 0 }
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
            val rec = (System.getProperty("motorsim.flapframes") ?: "").isNotBlank()
            var fi = 0; var frameNo = 0
            fun run(sec: Float, f: (Float) -> Unit = {}) { var t = 0f; while (t < sec) { f(t); if (st.ignition) st.ignitionTime += 1f / 60f; if (st.running) st.runTime += 1f / 60f
                val cv = Canvas(b); cv.drawColor(0xFF050506.toInt()); rnd.draw(cv, rect, st, 1f / 60f); t += 1f / 60f
                // images pleine définition, une sur deux (vidéo à 30 i/s)
                if (rec && frameNo++ % 2 == 0) FileOutputStream(File(out, "anim_hb_%03d.jpg".format(fi++))).use { b.compress(Bitmap.CompressFormat.JPEG, 96, it) } } }
            fun shot(n: String) { FileOutputStream(File(out, "hb_$n.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            st.mode = 2; run(0.2f)
            st.ignition = true; run(3.2f); shot("1_contact")
            st.cranking = true; st.rpm = 250f; run(0.5f); st.cranking = false; st.running = true
            run(1.2f) { t -> st.rpm = 1000f + 1400f * kotlin.math.exp(-((t - 0.35f) * (t - 0.35f)) / 0.05f) }
            st.rpm = 1000f; st.coolant = 88f; run(1.5f); shot("2_ralenti")
            st.selector = 'D'; st.gear = "1"; st.manual = true; run(0.5f)
            run(2.2f) { t -> st.rpm = 1000f + 7600f * (t / 2.2f); st.speed = 60f * t / 2.2f }
            shot("3_8600")
            st.gear = "2"; st.rpm = 6300f; st.speed = 68f; run(0.12f); shot("4_passage"); run(1.0f) { t -> st.rpm = 6300f + 1800f * t; st.speed = 68f + 30f * t }
            st.night = true; st.rpm = 4200f; st.speed = 96f; run(1.0f); shot("5_4200")
            st.mode = 1; run(0.2f); shot("6a_vers_sport"); run(0.3f); shot("6b_vers_sport"); run(1.0f); shot("6c_sport")
            st.mode = 2; run(0.3f); shot("7a_vers_corsa"); run(0.3f); shot("7b_vers_corsa"); run(1.2f); shot("7c_corsa")
            st.mode = 0; run(1.6f); shot("8_strada")
            st.mode = 2; run(1.6f)
        } finally { fr.motorsim.ui.cluster.HuracanPack.install(null) }
    }

    @Test fun clusters() {
        val w = (System.getProperty("motorsim.vw") ?: "1400").toInt()
        val only = System.getProperty("motorsim.shots")
        for (id in listOf("lambo_huracan_performante", "lambo_aventador_ultimae", "lexus_lfa")) if (only.isNullOrBlank() || only.contains(id)) clusterSeq(id, w)
    }

    /**
     * Planche de contrôle d'un combiné photographique : coupé, contact (test des témoins), ralenti,
     * régime élevé de jour, puis les mêmes de nuit. Optionnellement les images de la séquence de démarrage.
     */
    private fun photoSheet(id: String, w: Int) {
        fr.motorsim.ui.cluster.Fonts.init(ctx.assets)
        val spec = VehicleRepository.byId(ctx, id)
        val rnd = ClusterRenderer.create(spec)
        val h = (w / rnd.aspect).toInt()
        val st = ClusterState().apply { odometer = 48213.6; trip = 137.6; fuel = 0.64f; coolant = 22f; clock = "21:47"; outsideTemp = 9; selector = 'N'; gear = "N" }
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val rec = (System.getProperty("motorsim.flapframes") ?: "").isNotBlank()
        var fi = 0; var frameNo = 0
        fun run(sec: Float, f: (Float) -> Unit = {}) { var t = 0f; while (t < sec) { f(t); if (st.ignition) st.ignitionTime += 1f / 60f; if (st.running) st.runTime += 1f / 60f
            val cv = Canvas(b); cv.drawColor(0xFF050506.toInt()); rnd.draw(cv, rect, st, 1f / 60f); t += 1f / 60f
            if (rec && frameNo++ % 2 == 0) { val sm = Bitmap.createScaledBitmap(b, w / 2 * 2 / 2, h / 2, true); FileOutputStream(File(out, "anim_ph_${id}_%03d.png".format(fi++))).use { sm.compress(Bitmap.CompressFormat.PNG, 100, it) } } } }
        val shots = ArrayList<Bitmap>()
        fun shot() { shots += b.copy(Bitmap.Config.ARGB_8888, false) }
        run(0.1f); shot()
        st.ignition = true; run(1.0f); shot()
        run(1.8f)   // on laisse l'autotest se terminer avant de lancer le démarreur, comme au volant
        st.cranking = true; st.rpm = 220f; run(0.6f); st.cranking = false; st.running = true
        run(1.0f) { t -> st.rpm = spec.engine.idleRpm + 900f * kotlin.math.exp(-((t - 0.3f) * (t - 0.3f)) / 0.04f) }
        st.rpm = spec.engine.idleRpm.toFloat(); st.coolant = 88f; run(3f); shot()
        st.gear = "3"; st.selector = 'D'; st.manual = true; st.mode = 1.coerceAtMost(spec.trans.modes.size - 1).coerceAtLeast(0); st.modeName = spec.trans.modes.getOrElse(st.mode) { "" }
        st.rpm = spec.engine.redlineRpm * 0.82f; st.speed = 142f; st.throttle = 0.8f; st.boost = 0.85f; run(1.2f); shot()
        st.night = true; run(0.4f); shot()
        st.rpm = spec.engine.idleRpm.toFloat(); st.speed = 0f; st.gear = "N"; st.throttle = 0f; st.boost = 0f; run(1.5f); shot()
        val sheet = Bitmap.createBitmap(w * 2, h * 3, Bitmap.Config.ARGB_8888)
        val sc = Canvas(sheet)
        val order = intArrayOf(0, 1, 2, 3, 5, 4)
        for ((k, i) in order.withIndex()) sc.drawBitmap(shots[i], (k % 2) * w.toFloat(), (k / 2) * h.toFloat(), null)
        FileOutputStream(File(out, "ph_$id.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileOutputStream(File(out, "ph_${id}_day.png")).use { shots[3].compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileOutputStream(File(out, "ph_${id}_night.png")).use { shots[4].compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun photoClusters() {
        val w = (System.getProperty("motorsim.vw") ?: "1200").toInt()
        val only = System.getProperty("motorsim.shots")
        for (id in fr.motorsim.ui.cluster.photo.Designs.ids.sorted() + "velosolex_3800") if (only.isNullOrBlank() || only.split(",").contains(id)) photoSheet(id, w)
    }

    /**
     * Planche des commandes d'un véhicule : levier (au point mort puis engagé) ou console, pédalier (pédales enfoncées),
     * contact (coupé puis mis), frein de stationnement, palettes. Rendu composé dans une seule image.
     */
    private fun controlSheet(spec: fr.motorsim.model.VehicleSpec) {
        val id = spec.id
        val W = 1600; val H = 900
        val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF000000.toInt())
        fun place(v: View, l: Float, t: Float, r: Float, bt: Float) {
            val w = ((r - l) * W).toInt(); val h = ((bt - t) * H).toInt()
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h)
            c.save(); c.translate(l * W, t * H); v.draw(c); c.restore()
        }
        val on = object : IgnitionView.Listener {
            override fun ignition(on: Boolean) {}; override fun starter(on: Boolean) {}; override fun startStop() {}
            override fun isOn() = true; override fun isRunning() = false
        }
        val manual = spec.trans.type == fr.motorsim.model.TransType.MANUAL
        val pedals = fr.motorsim.ui.PedalView(ctx, spec) { _, _ -> }
        pedals.pedals.forEachIndexed { i, pd -> pd.value = if (i == 0) 0.85f else if (pd.role == fr.motorsim.ui.PedalView.THROTTLE) 0.35f else 0f }
        place(pedals, 0.0f, 0.5f, 0.5f, 1f)
        val ig0 = IgnitionView(ctx, spec, stub); place(ig0, 0.5f, 0.52f, 0.66f, 0.98f)
        val ig1 = IgnitionView(ctx, spec, on); repeat(30) { ig1.refresh(true, false) }; place(ig1, 0.66f, 0.52f, 0.82f, 0.98f)
        val hb = fr.motorsim.ui.HandbrakeView(ctx, spec) {}; place(hb, 0.82f, 0.55f, 1f, 0.95f)
        if (manual) {
            val s0 = fr.motorsim.ui.ShifterView(ctx, spec) { true }; place(s0, 0.0f, 0.0f, 0.28f, 0.5f)
            val s1 = fr.motorsim.ui.ShifterView(ctx, spec) { true }
            s1.measure(View.MeasureSpec.makeMeasureSpec((0.28f * W).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((0.5f * H).toInt(), View.MeasureSpec.EXACTLY)); s1.layout(0, 0, (0.28f * W).toInt(), (0.5f * H).toInt())
            // engage 2e (ou 1re) en simulant un glisser
            val g = spec.trans.gates.firstOrNull { it.gear == 2 } ?: spec.trans.gates.first { it.gear > 0 }
            val m = fr.motorsim.ui.ShifterView::class.java.getDeclaredMethod("move", Float::class.java, Float::class.java).apply { isAccessible = true }
            for (k in 0..20) { val t = k / 20f; m.invoke(s1, g.x.toFloat(), 0f) }
            for (k in 0..20) { val t = k / 20f; m.invoke(s1, g.x.toFloat(), g.y * t) }
            s1.night = true
            place(s1, 0.29f, 0.0f, 0.57f, 0.5f)
        } else {
            val cv = fr.motorsim.ui.ConsoleView(ctx, spec) {}; place(cv, 0.0f, 0.0f, 0.14f, 0.5f)
            if (spec.ui.shifter.str("style").startsWith("paddles")) {
                val pl = fr.motorsim.ui.PaddleView(ctx, spec, false) {}; place(pl, 0.16f, 0.02f, 0.3f, 0.48f)
                val pr = fr.motorsim.ui.PaddleView(ctx, spec, true) {}; place(pr, 0.32f, 0.02f, 0.46f, 0.48f)
            }
        }
        val tp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB0B2B8.toInt(); textSize = 26f }
        c.drawText("${spec.brand} ${spec.model}", W * 0.6f, 50f, tp)
        tp.textSize = 18f; tp.color = 0xFF7A7C82.toInt()
        val notes = fr.motorsim.ui.ControlStyles.of(spec).notes
        notes.chunked(70).forEachIndexed { i, l -> c.drawText(l, W * 0.6f, 90f + i * 26f, tp) }
        FileOutputStream(File(out, "ctl_$id.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun controlSheets() {
        fr.motorsim.ui.cluster.Fonts.init(ctx.assets)
        val only = System.getProperty("motorsim.shots")
        for (v in VehicleRepository.all(ctx)) if (only.isNullOrBlank() || only.split(",").contains(v.id)) controlSheet(v)
    }

    /**
     * Pellicule des animations de commandes : chaque ligne = une commande, chaque colonne = un instant
     * (pas de 50 ms). Levier relâché au point mort, clé relâchée en DÉMARRAGE, palette, frein, pédale.
     */
    @Test fun controlAnims() {
        val ids = (System.getProperty("motorsim.shots") ?: "citroen_2cv6,ferrari_458_speciale,vw_golf4_r32").split(",")
        for (id in ids) {
            val spec = VehicleRepository.byId(ctx, id)
            val cw = 300; val ch = 300; val cols = 10; val stepMs = 50L
            val rows = ArrayList<List<Bitmap>>()
            fun lay(v: View) { v.measure(View.MeasureSpec.makeMeasureSpec(cw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ch, View.MeasureSpec.EXACTLY)); v.layout(0, 0, cw, ch) }
            fun grab(v: View): Bitmap { val b = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF000000.toInt()); v.draw(c); return b }
            fun adv(ms: Long) = org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(ms))
            fun film(v: View, before: () -> Unit, sub: Int = 3, tick: () -> Unit = {}) {
                lay(v); grab(v); before()
                val fr = ArrayList<Bitmap>()
                for (k in 0 until cols) { fr += grab(v); repeat(sub) { adv(stepMs / sub); tick(); v.draw(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))) } }
                rows += fr
            }
            val manual = spec.trans.type == fr.motorsim.model.TransType.MANUAL
            if (manual) {
                val sv = fr.motorsim.ui.ShifterView(ctx, spec) { true }; lay(sv)
                val g = spec.trans.gates.firstOrNull { it.gear == 2 } ?: spec.trans.gates.first { it.gear > 0 }
                val m = fr.motorsim.ui.ShifterView::class.java.getDeclaredMethod("move", Float::class.java, Float::class.java).apply { isAccessible = true }
                val dr = fr.motorsim.ui.ShifterView::class.java.getDeclaredField("dragging").apply { isAccessible = true }
                dr.set(sv, true); m.invoke(sv, g.x.toFloat(), 0f); m.invoke(sv, g.x.toFloat(), g.y.toFloat()); grab(sv); adv(400); grab(sv)
                film(sv, { m.invoke(sv, g.x.toFloat(), 0f); sv.dispatchTouchEvent(android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_UP, 0f, 0f, 0)) })
            } else {
                val pv = fr.motorsim.ui.PaddleView(ctx, spec, true) {}
                val pr = fr.motorsim.ui.PaddleView::class.java.getDeclaredField("pressed").apply { isAccessible = true }
                film(pv, { pr.set(pv, true) }, tick = { if (org.robolectric.shadows.ShadowSystemClock.currentTimeMillis() % 1000L > 200L) pr.set(pv, false) })
            }
            val ig = IgnitionView(ctx, spec, object : IgnitionView.Listener {
                override fun ignition(on: Boolean) {}; override fun starter(on: Boolean) {}; override fun startStop() {}
                override fun isOn() = true; override fun isRunning() = false })
            repeat(40) { ig.refresh(true, true) }
            var fno = 0
            film(ig, { }, sub = 3, tick = { ig.refresh(true, fno++ < 3) })
            val hb = fr.motorsim.ui.HandbrakeView(ctx, spec) {}
            hb.engaged = false; lay(hb); grab(hb); adv(1000); grab(hb)
            film(hb, { hb.engaged = true }, sub = 3)
            val pd = fr.motorsim.ui.PedalView(ctx, spec) { _, _ -> }
            lay(pd); pd.pedals.last().value = 0.9f; grab(pd); adv(500); grab(pd)
            film(pd, { pd.pedals.last().value = 0f }, sub = 3)
            val sheet = Bitmap.createBitmap(cw * cols, ch * rows.size, Bitmap.Config.ARGB_8888)
            val sc = Canvas(sheet)
            for ((r, fr) in rows.withIndex()) for ((k, b) in fr.withIndex()) sc.drawBitmap(b, (k * cw).toFloat(), (r * ch).toFloat(), null)
            FileOutputStream(File(out, "ctlanim_$id.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
