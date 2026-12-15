package fr.motorsim.ui

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import fr.motorsim.model.TransType
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.ClusterRenderer
import fr.motorsim.ui.cluster.Fonts

/**
 * Catalogue façon configurateur : grande photo du véhicule (fondu enchaîné et lent travelling), fiche technique
 * typographiée, aperçu animé du combiné dédié (mise du contact), bandeau de vignettes par famille de moteurs.
 * Tous les véhicules sont accessibles : ni progression, ni monnaie virtuelle.
 */
class MenuActivity : Activity() {
    private val dp get() = resources.displayMetrics.density
    private lateinit var list: List<VehicleSpec>
    private lateinit var hero: HeroView
    private lateinit var panel: LinearLayout
    private lateinit var preview: FrameLayout
    private lateinit var credit: TextView
    private val thumbs = HashMap<String, View>()
    private var current: VehicleSpec? = null
    private val prefs by lazy { getSharedPreferences("motorsim", Context.MODE_PRIVATE) }

    private companion object { const val REQ_HURACAN = 41; const val STRIP = 86; const val THUMB_W = 92; const val THUMB_H = 52 }
    private val catNames = linkedMapOf("atmo" to "Atmosphériques", "turbo" to "Suralimentés", "quotidien" to "Quotidien & architectures particulières")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Fonts.init(assets)
        fr.motorsim.ui.cluster.HuracanPack.init(this)
        list = VehicleRepository.all(this)
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF050506.toInt()) }

        hero = HeroView(this).apply { setOnClickListener { current?.let { drive(it) } } }
        root.addView(hero, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // marque de l'application
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((26 * dp).toInt(), (18 * dp).toInt(), 0, 0) }
        brand.addView(text("MOTORSIM", 14f, 0xFFEDEDED.toInt(), Fonts.dinCondBold, spacing = 0.42f).apply { setShadowLayer(6 * dp, 0f, 0f, 0xC0000000.toInt()) })
        brand.addView(text("${list.size} véhicules · tout est accessible, sans monnaie", 9.5f, 0xFFB4B6BC.toInt(), Fonts.dinCond, spacing = 0.06f).apply { setShadowLayer(5 * dp, 0f, 0f, 0xE0000000.toInt()) })
        root.addView(brand, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // fiche à droite
        panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.START; setPadding(0, (16 * dp).toInt(), (24 * dp).toInt(), 0) }
        root.addView(panel, FrameLayout.LayoutParams((318 * dp).toInt(), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END).apply { bottomMargin = (STRIP * dp).toInt() })

        // crédit photo
        credit = text("", 8f, 0xFF8A8C92.toInt(), Fonts.dinCond).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding((26 * dp).toInt(), 0, 0, 0); setShadowLayer(4 * dp, 0f, 0f, 0xE0000000.toInt()) }
        root.addView(credit, FrameLayout.LayoutParams((440 * dp).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply { bottomMargin = ((STRIP + 2) * dp).toInt() })

        // bandeau de vignettes
        val strip = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding((22 * dp).toInt(), 0, (22 * dp).toInt(), 0); gravity = Gravity.BOTTOM }
        strip.addView(row)
        for ((cat, title) in catNames) {
            val items = list.filter { it.category == cat }
            if (items.isEmpty()) continue
            row.addView(SectionMark(this, mapOf("atmo" to "ATMO", "turbo" to "TURBO", "quotidien" to "QUOTIDIEN")[cat] ?: ""), LinearLayout.LayoutParams((20 * dp).toInt(), (THUMB_H * dp).toInt()).apply { rightMargin = (6 * dp).toInt(); leftMargin = (6 * dp).toInt() })
            for (v in items) row.addView(thumb(v))
        }
        val stripBg = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00050506, 0xE6050506.toInt(), 0xFF050506.toInt()))
            setPadding(0, (8 * dp).toInt(), 0, (6 * dp).toInt())
        }
        stripBg.addView(strip)
        root.addView(stripBg, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (STRIP * dp).toInt(), Gravity.BOTTOM))

        setContentView(root)
        immersive()
        val last = prefs.getString("lastVehicle", null)
        select(list.firstOrNull { it.id == last } ?: list.first(), animate = false)
        strip.post { thumbs[current?.id]?.let { strip.scrollTo((it.left - strip.width / 3).coerceAtLeast(0), 0) } }
    }

    // ------------------------------------------------------------------ sélection
    private fun select(v: VehicleSpec, animate: Boolean = true) {
        if (current?.id == v.id) return
        current = v
        prefs.edit().putString("lastVehicle", v.id).apply()
        hero.show(VehicleRepository.photo(this, v, 1280), animate)
        credit.text = if (v.photoCredit.isNotEmpty()) "Photo : ${v.photoCredit}" else ""
        for ((id, t) in thumbs) {
            val on = id == v.id
            t.animate().alpha(if (on) 1f else 0.5f).scaleX(if (on) 1.04f else 1f).scaleY(if (on) 1.04f else 1f).setDuration(260).start()
            (t.tag as? GradientDrawable)?.setStroke((if (on) 1.5f * dp else 1f * dp).toInt(), if (on) 0xFFECECEC.toInt() else 0xFF2A2B30.toInt())
        }
        if (animate) {
            panel.animate().alpha(0f).translationX(18 * dp).setDuration(140).withEndAction {
                fillPanel(v); panel.translationX = -14 * dp
                panel.animate().alpha(1f).translationX(0f).setDuration(380).setInterpolator(DecelerateInterpolator(2f)).start()
            }.start()
        } else fillPanel(v)
    }

    private fun fillPanel(v: VehicleSpec) {
        panel.removeAllViews()
        val e = v.engine
        panel.addView(text((catNames[v.category] ?: "").uppercase(), 9f, 0xFFB8925A.toInt(), Fonts.dinCondBold, spacing = 0.28f))
        panel.addView(text(v.brand.uppercase(), 13f, 0xFFB4B6BC.toInt(), Fonts.dinLight, spacing = 0.3f).apply { setPadding(0, (6 * dp).toInt(), 0, (1 * dp).toInt()) })
        panel.addView(text(v.model, if (v.model.length > 16) 22f else 30f, 0xFFF4F4F4.toInt(), Fonts.dinCondBold, spacing = 0.01f).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        panel.addView(text("${v.years} · ${v.version}", 9.5f, 0xFF8A8C92.toInt(), Fonts.dinCond).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(0, (3 * dp).toInt(), 0, (7 * dp).toInt()) })
        panel.addView(View(this).apply { setBackgroundColor(0xFF2A2B30.toInt()) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, (0.8f * dp).toInt())))

        // chiffres clés
        val grid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, (7 * dp).toInt(), 0, (5 * dp).toInt()) }
        val gears = if (v.trans.type == TransType.MANUAL || v.trans.ratios.size > 1) "${v.trans.ratios.size}" else "1"
        for ((num, unit, cap) in listOf(Triple("${e.powerHp}", "ch", "à ${e.powerRpm} tr/min"), Triple("${e.torqueNm}", "N·m", "à ${e.torqueRpm} tr/min"),
                                        Triple(String.format("%.1f", e.redlineRpm / 1000f).replace('.', ','), "k", "zone rouge"), Triple(gears, "", rapportLabel(v)))) {
            val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val n = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
            n.addView(text(num, 22f, 0xFFF0F0F0.toInt(), Fonts.dinLight))
            if (unit.isNotEmpty()) n.addView(text(" $unit", 10f, 0xFF9A9CA2.toInt(), Fonts.dinCond).apply { setPadding(0, 0, 0, (4 * dp).toInt()) })
            cell.addView(n); cell.addView(text(cap.uppercase(), 7.5f, 0xFF6E7076.toInt(), Fonts.dinCondBold, spacing = 0.12f))
            grid.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        panel.addView(grid)
        panel.addView(text(v.trans.name, 9.5f, 0xFFC8CACF.toInt(), Fonts.dinCond).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })

        // aperçu du combiné : on « met le contact » à chaque sélection
        preview = FrameLayout(this).apply {
            background = GradientDrawable().apply { cornerRadius = 10 * dp; setColor(0xFF0A0A0C.toInt()); setStroke(maxOf(1, (0.8f * dp).toInt()), 0xFF1E1F23.toInt()) }
            setPadding((6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt())
        }
        preview.addView(ClusterPreview(this, v))
        panel.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = (8 * dp).toInt() })

        // bouton principal
        val go = text("PRENDRE LE VOLANT", 12f, 0xFF0A0A0B.toInt(), Fonts.dinCondBold, spacing = 0.22f).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { cornerRadius = 24 * dp; setColor(0xFFEDEDED.toInt()) }
            setOnClickListener { drive(v) }
        }
        panel.addView(go, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (32 * dp).toInt()).apply { topMargin = (8 * dp).toInt(); bottomMargin = (4 * dp).toInt() })
        if (v.id == "lambo_huracan_performante") panel.addView(huracanImport())
    }

    /**
     * Huracán : import des ressources du combiné extraites par l'utilisateur d'un mod BeamNG (ZIP ou .txt Base64).
     * Elles restent sur l'appareil (dossier privé), elles ne sont ni livrées ni versionnées avec MotorSim.
     */
    private fun huracanImport(): TextView {
        val st = fr.motorsim.ui.cluster.HuracanPack.status
        // sans ressources, le lien est mis en évidence : sinon le combiné CORSA de secours passe inaperçu
        val ok = st == "chargé"
        return text("Combiné CORSA du mod BeamNG : $st · importer…", if (ok) 8.5f else 10f, if (ok) 0xFF9A9CA2.toInt() else 0xFFFFB21A.toInt(), Fonts.dinCond).apply {
            gravity = Gravity.CENTER; setPadding(0, (2 * dp).toInt(), 0, (2 * dp).toInt())
            // chargement en arrière-plan : le lien se met à jour seul une fois l'état connu
            fun refresh(): Unit = run {
                val now = fr.motorsim.ui.cluster.HuracanPack.status
                if (now == "chargement…") { postDelayed({ refresh() }, 500); return@run }
                val loaded = now == "chargé"
                text = "Combiné CORSA du mod BeamNG : $now · importer…"
                textSize = if (loaded) 8.5f else 10f; setTextColor(if (loaded) 0xFF9A9CA2.toInt() else 0xFFFFB21A.toInt())
            }
            if (st == "chargement…") postDelayed({ refresh() }, 500)
            setOnClickListener {
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                try { @Suppress("DEPRECATION") startActivityForResult(i, REQ_HURACAN) } catch (e: Exception) { android.util.Log.w("MotorSim", "sélecteur indisponible", e) }
            }
        }
    }

    @Deprecated("API Activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != REQ_HURACAN || resultCode != RESULT_OK || uri == null) return
        Thread {
            var err: String? = null
            val n = try { contentResolver.openInputStream(uri)?.use { fr.motorsim.ui.cluster.HuracanPack.importArchive(this, it) } ?: 0 } catch (e: Exception) { err = e.toString(); android.util.Log.w("MotorSim", "import Huracán", e); 0 }
            runOnUiThread {
                val detail = err ?: fr.motorsim.ui.cluster.HuracanPack.lastImport
                android.widget.Toast.makeText(this, (if (n > 0) "$n fichiers du combiné importés" else "Aucun fichier du combiné trouvé dans l'archive") + "\n" + detail, android.widget.Toast.LENGTH_LONG).show()
                fr.motorsim.ui.cluster.HuracanPack.reload(this)
                panel.postDelayed({ current?.let { if (it.id == "lambo_huracan_performante") fillPanel(it) } }, 1500)
            }
        }.start()
    }

    private fun rapportLabel(v: VehicleSpec) = when {
        v.id == "velosolex_3800" -> "galet, rapport fixe"
        v.trans.type == TransType.MANUAL -> "rapports manuels"
        v.trans.type == TransType.AUTO || v.trans.type == TransType.MCT -> "rapports auto."
        else -> "rapports robotisés"
    }

    private fun drive(v: VehicleSpec) {
        startActivity(Intent(this, SimActivity::class.java).putExtra("vehicle", v.id))
        @Suppress("DEPRECATION") overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    // ------------------------------------------------------------------ vignettes
    private fun thumb(v: VehicleSpec): View {
        val w = (THUMB_W * dp).toInt(); val h = (THUMB_H * dp).toInt()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; alpha = 0.5f; pivotY = h.toFloat() }
        val frameBg = GradientDrawable().apply { cornerRadius = 8 * dp; setColor(0xFF101012.toInt()); setStroke((1 * dp).toInt(), 0xFF2A2B30.toInt()) }
        val img = object : View(this) {
            val bmp = VehicleRepository.photo(this@MenuActivity, v, w)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            override fun onDraw(c: Canvas) {
                val b = bmp ?: return
                val s = maxOf(width / b.width.toFloat(), height / b.height.toFloat())
                val m = Matrix().apply { setScale(s, s); postTranslate((width - b.width * s) / 2, (height - b.height * s) / 2) }
                p.shader = android.graphics.BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
                c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 8 * dp, 8 * dp, p)
                p.shader = LinearGradient(0f, height * 0.55f, 0f, height.toFloat(), 0x00000000, 0x90000000.toInt(), Shader.TileMode.CLAMP)
                c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 8 * dp, 8 * dp, p); p.shader = null
            }
        }
        val frame = FrameLayout(this).apply { background = frameBg; setPadding((1.5f * dp).toInt(), (1.5f * dp).toInt(), (1.5f * dp).toInt(), (1.5f * dp).toInt()) }
        frame.addView(img)
        box.addView(frame, LinearLayout.LayoutParams(w, h))
        box.addView(text("${v.brand} ${v.model}", 8f, 0xFFD0D2D8.toInt(), Fonts.dinCond).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding((2 * dp).toInt(), (3 * dp).toInt(), 0, 0) },
            LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT))
        box.layoutParams = LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = (10 * dp).toInt() }
        box.tag = frameBg
        box.setOnClickListener { if (current?.id == v.id) drive(v) else select(v) }
        thumbs[v.id] = box
        return box
    }

    private fun text(s: String, size: Float, color: Int, tf: android.graphics.Typeface?, spacing: Float = 0f) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); typeface = tf; letterSpacing = spacing; includeFontPadding = false
    }

    override fun onResume() { super.onResume(); hero.resume() }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) immersive() }

    @Suppress("DEPRECATION")
    private fun immersive() {
        if (Build.VERSION.SDK_INT >= 30) window.insetsController?.hide(WindowInsets.Type.systemBars())
        else window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
    }
}

/**
 * Photo principale : fondu enchaîné entre deux images, très lent travelling avant (effet « photo animée »),
 * fondu vers le noir côté fiche et vers le bas, vignettage.
 */
class HeroView(ctx: Context) : View(ctx) {
    private var cur: Bitmap? = null
    private var prev: Bitmap? = null
    private var fade = 1f
    private var t0 = SystemClock.uptimeMillis()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val m = Matrix()
    private var anim: ValueAnimator? = null

    fun show(b: Bitmap?, animate: Boolean) {
        prev = cur; cur = b
        anim?.cancel()
        if (!animate || prev == null) { fade = 1f; t0 = SystemClock.uptimeMillis(); invalidate(); return }
        fade = 0f
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 650; interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { fade = it.animatedValue as Float; invalidate() }
            start()
        }
        t0 = SystemClock.uptimeMillis()
    }

    fun resume() { invalidate() }

    private fun drawPhoto(c: Canvas, b: Bitmap, alpha: Float, zoom: Float) {
        val W = width * 0.7f; val H = height.toFloat()
        val s = maxOf(W / b.width, H / b.height) * zoom
        m.setScale(s, s); m.postTranslate((W - b.width * s) / 2, (H - b.height * s) / 2 - H * 0.04f)
        p.alpha = (255 * alpha).toInt()
        c.drawBitmap(b, m, p)
    }

    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        c.drawColor(0xFF050506.toInt())
        val age = (SystemClock.uptimeMillis() - t0) / 1000f
        val zoom = 1.02f + 0.05f * (1f - kotlin.math.exp(-age / 14f))
        prev?.let { if (fade < 1f) drawPhoto(c, it, 1f - fade, 1.07f) }
        cur?.let { drawPhoto(c, it, fade, zoom) }
        p.alpha = 255
        // fondu vers la fiche (droite), vers le bandeau (bas), vers la marque (haut) et vignettage
        p.shader = LinearGradient(W * 0.38f, 0f, W * 0.7f, 0f, intArrayOf(0x00050506, 0xC0050506.toInt(), 0xFF050506.toInt()), floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, p)
        p.shader = LinearGradient(0f, H * 0.55f, 0f, H, 0x00050506, 0xF0050506.toInt(), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, p)
        p.shader = LinearGradient(0f, 0f, 0f, H * 0.22f, 0xB0050506.toInt(), 0x00050506, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, p)
        p.shader = RadialGradient(W * 0.33f, H * 0.45f, W * 0.55f, 0x00000000, 0x70000000, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, p)
        p.shader = null
        if (age < 40f) postInvalidateOnAnimation()
    }
}

/** Aperçu du combiné dédié : contact mis à l'affichage (test des voyants, montée de l'éclairage), moteur arrêté. */
class ClusterPreview(ctx: Context, spec: VehicleSpec) : View(ctx) {
    private val renderer = ClusterRenderer.create(spec)
    private val st = fr.motorsim.ui.cluster.ClusterState().apply { fuel = 0.7f; coolant = 20f; odometer = 48213.0; trip = 137.6 }
    private val rect = RectF()
    private var last = 0L
    private var t = -0.35f

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis(); val dt = if (last == 0L) 1f / 60f else ((now - last) / 1000f).coerceIn(0f, 0.05f); last = now
        t += dt
        st.ignition = t > 0f; if (st.ignition) st.ignitionTime += dt
        val W = width.toFloat(); val H = height.toFloat(); val a = renderer.aspect
        val w: Float; val h: Float
        if (W / H > a) { h = H; w = H * a } else { w = W; h = W / a }
        rect.set((W - w) / 2, (H - h) / 2, (W + w) / 2, (H + h) / 2)
        renderer.draw(c, rect, st, dt)
        if (t < 6f) postInvalidateOnAnimation()
    }

    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) { t = -0.2f; st.ignition = false; st.ignitionTime = 0f; invalidate() }
        return true
    }
}

/** Repère de famille dans le bandeau : filet vertical et libellé écrit de bas en haut. */
class SectionMark(ctx: Context, private val label: String) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Fonts.dinCondBold; letterSpacing = 0.18f; color = 0xFFB8925A.toInt() }
    override fun onDraw(c: Canvas) {
        val W = width.toFloat(); val H = height.toFloat()
        p.textSize = W * 0.42f
        var t = label
        while (p.measureText(t) > H * 0.98f && t.length > 3) t = t.dropLast(2) + "…"
        c.save(); c.rotate(-90f, W / 2, H / 2); c.drawText(t, W / 2, H / 2 + p.textSize * 0.35f, p); c.restore()
        p.strokeWidth = W * 0.04f; c.drawLine(W * 0.95f, H * 0.05f, W * 0.95f, H * 0.95f, p.apply { color = 0xFF3A3B40.toInt() }); p.color = 0xFFB8925A.toInt()
    }
}
