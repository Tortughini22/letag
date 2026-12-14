package fr.motorsim.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import fr.motorsim.model.TransType
import fr.motorsim.model.VehicleSpec
import fr.motorsim.ui.cluster.ClusterRenderer

/** Catalogue : tous les véhicules sont accessibles, sans progression ni monnaie virtuelle. */
class MenuActivity : Activity() {
    private val dp get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val list = VehicleRepository.all(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(0xFF070708.toInt()); isVerticalScrollBarEnabled = false }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((24 * dp).toInt(), (18 * dp).toInt(), 0, (24 * dp).toInt()) }
        scroll.addView(col)
        col.addView(TextView(this).apply {
            text = "MOTORSIM"; setTextColor(0xFFEDEDED.toInt()); textSize = 22f; letterSpacing = 0.3f
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        })
        col.addView(TextView(this).apply {
            text = "Simulateur de moteurs et de transmissions — choisissez un véhicule"
            setTextColor(0xFF7A7C82.toInt()); textSize = 12f; setPadding(0, 0, 0, (10 * dp).toInt())
        })
        val cats = linkedMapOf("atmo" to "Moteurs atmosphériques", "turbo" to "Moteurs suralimentés", "quotidien" to "Moteurs du quotidien et architectures particulières")
        for ((cat, title) in cats) {
            val items = list.filter { it.category == cat }
            if (items.isEmpty()) continue
            col.addView(TextView(this).apply {
                text = title.uppercase(); setTextColor(0xFFB0B2B8.toInt()); textSize = 12f; letterSpacing = 0.15f
                typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); setPadding(0, (14 * dp).toInt(), 0, (8 * dp).toInt())
            })
            val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            hs.addView(row)
            for (v in items) row.addView(card(v))
            col.addView(hs)
        }
        col.addView(TextView(this).apply {
            text = "Sons : synthèse physique en temps réel (aucun enregistrement authentique inclus). " +
                    "Compteurs « provisoires » : rendu générique paramétré, en attente d'une reproduction dédiée. " +
                    "Crédits photos et sources : fichier CREDITS.md du projet."
            setTextColor(0xFF55575C.toInt()); textSize = 10f; setPadding(0, (18 * dp).toInt(), (24 * dp).toInt(), 0)
        })
        setContentView(scroll)
        immersive()
    }

    private fun card(v: VehicleSpec): View {
        val w = (236 * dp).toInt()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { cornerRadius = 14 * dp; setColor(0xFF121215.toInt()); setStroke((1 * dp).toInt(), 0xFF232327.toInt()) }
            layoutParams = LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = (12 * dp).toInt() }
            clipToOutline = true
            isClickable = true; isFocusable = true
            setOnClickListener { startActivity(Intent(this@MenuActivity, SimActivity::class.java).putExtra("vehicle", v.id)) }
        }
        val img = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(w, (108 * dp).toInt()); setBackgroundColor(0xFF0C0C0E.toInt()) }
        val bmp = VehicleRepository.photo(this, v, w)
        if (bmp != null) img.addView(ImageView(this).apply { setImageBitmap(bmp); scaleType = ImageView.ScaleType.CENTER_CROP })
        else img.addView(TextView(this).apply {
            text = v.brand.uppercase(); setTextColor(0xFF2E2F34.toInt()); textSize = 26f; gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        })
        card.addView(img)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((12 * dp).toInt(), (8 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt()) }
        body.addView(TextView(this).apply {
            text = "${v.brand} ${v.model}"; setTextColor(Color.WHITE); textSize = 15f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        })
        body.addView(TextView(this).apply { text = "${v.years} · ${v.engine.name}"; setTextColor(0xFF9A9CA2.toInt()); textSize = 11f; maxLines = 2 })
        body.addView(TextView(this).apply {
            text = "${v.engine.powerHp} ch à ${v.engine.powerRpm} tr/min · ${v.engine.torqueNm} N·m à ${v.engine.torqueRpm} tr/min"
            setTextColor(0xFFD0D2D8.toInt()); textSize = 11f; setPadding(0, (6 * dp).toInt(), 0, 0)
        })
        body.addView(TextView(this).apply { text = v.trans.name; setTextColor(0xFFD0D2D8.toInt()); textSize = 11f; maxLines = 2 })
        val bespoke = ClusterRenderer.create(v).bespoke
        body.addView(TextView(this).apply {
            text = (if (v.ui.cluster == "none") "Sans instruments (comme l'original)" else if (bespoke) "Compteur dédié" else "Compteur provisoire") + " · son de synthèse" +
                    (if (v.trans.type == TransType.MANUAL) " · levier en H" else " · palettes / sélecteur")
            setTextColor(if (bespoke) 0xFF7FD48A.toInt() else 0xFF8A8C92.toInt()); textSize = 10f; setPadding(0, (6 * dp).toInt(), 0, 0)
        })
        if (v.photoCredit.isNotEmpty()) body.addView(TextView(this).apply {
            text = "Photo : ${v.photoCredit}"; setTextColor(0xFF4C4E54.toInt()); textSize = 8f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END
        })
        card.addView(body)
        return card
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) immersive() }

    @Suppress("DEPRECATION")
    private fun immersive() {
        if (Build.VERSION.SDK_INT >= 30) window.insetsController?.hide(WindowInsets.Type.systemBars())
        else window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
    }
}
