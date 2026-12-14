package fr.motorsim.ui.cluster.photo

import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import fr.motorsim.ui.cluster.ClusterState
import fr.motorsim.ui.cluster.Fonts
import fr.motorsim.ui.cluster.Icons
import fr.motorsim.ui.material.Materials

/*
 * Modèle déclaratif d'un combiné « photographique ». Toutes les coordonnées sont exprimées en unités de
 * hauteur du combiné (H = 1) : x ∈ [0, aspect], y ∈ [0, 1]. Le moteur (PhotoCluster) les convertit en pixels.
 */

/** Grandeur affichée par un cadran. */
enum class Q { RPM, SPEED, COOLANT, FUEL, OIL_T, OIL_P, BOOST, VOLT, NONE }

/** Lunette autour d'un cadran. */
enum class Bez { NONE, CHROME, SATIN, BLACK, GUN, PAINT }

/** Mode d'éclairage des graduations : rétroéclairage (transmissif), lampes latérales (inondation) ou aucun. */
/** EMISSIVE : graduation virtuelle dessinée par un écran TFT (invisible écran éteint). */
enum class Light { TRANS, FLOOD, EMISSIVE }

/** Type de fond d'afficheur. */
enum class ScreenKind { LCD_NEG, LCD_POS, DOT, TFT, VFD, NONE }

class Tick(
    val step: Float, val r0: Float, val r1: Float, val w: Float,
    val color: Int? = null, val from: Float = Float.NaN, val to: Float = Float.NaN, val round: Boolean = false,
)

class Num(
    val step: Float, val r: Float, val size: Float,
    val font: Typeface = Fonts.din, val color: Int? = null,
    val fmt: (Float) -> String = { v -> if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString() },
    val from: Float = Float.NaN, val to: Float = Float.NaN,
    val radial: Boolean = false, val italic: Boolean = false, val scaleX: Float = 1f,
    val skip: Set<Int> = emptySet(),
)

/** Texte imprimé sur un cadran ou sur la platine. (dx, dy) en fraction du rayon pour un cadran. */
class Label(
    val text: String, val dx: Float, val dy: Float, val size: Float,
    val font: Typeface = Fonts.din, val color: Int? = null, val lit: Boolean = true,
    val align: android.graphics.Paint.Align = android.graphics.Paint.Align.CENTER, val italic: Boolean = false,
    val spacing: Float = 0f,
)

class NeedleStyle(
    var len: Float = 0.86f, var tail: Float = 0.2f,
    var w0: Float = 0.05f, var w1: Float = 0.014f, var tailW: Float = 0.06f,
    var color: Int = 0xFFE8361E.toInt(), var tipColor: Int? = null, var tipFrom: Float = 0.6f,
    var lit: Boolean = true, var height: Float = 0.035f, var weight: Float = 0f,
    var round: Boolean = false, var stiffness: Float = 150f,
)

enum class HubKind { DOME_BLACK, CHROME, PAINT, FLAT, NONE }
class HubStyle(var r: Float = 0.1f, var kind: HubKind = HubKind.DOME_BLACK, var color: Int = 0xFF111113.toInt(), var ring: Int? = null)

/** Un cadran à aiguille. */
class Dial(val q: Q, val cx: Float, val cy: Float, val R: Float) {
    var min = 0f; var max = 8f; var a0 = 135f; var sweep = 270f
    /** Échelle non linéaire éventuelle : valeur → fraction 0..1. */
    var map: ((Float) -> Float)? = null
    var ticks = mutableListOf<Tick>()
    var nums = mutableListOf<Num>()
    var labels = mutableListOf<Label>()
    var red: Float = Float.NaN
    var redBand: FloatArray? = null       // r0, r1 (fraction de R)
    var redCol = 0xFFE0281A.toInt()
    var face = 0xFF0C0C0E.toInt()
    var faceEdge: Int? = null
    var faceTex: Materials.Kind? = null; var faceTexAlpha = 0.25f; var faceTexScale = 0.35f
    var print = 0xFFF0F0F0.toInt()
    var lit: Int? = null                   // couleur de rétroéclairage (null = print)
    var faceLit: Int? = null               // cadran translucide qui s'illumine (fonds blancs)
    var light = Light.TRANS
    var needle = NeedleStyle()
    var hub = HubStyle()
    var bezel = Bez.CHROME; var bezelW = 0.07f; var bezelCol = 0xFF1A1A1C.toInt()
    var tube = 0.05f                       // profondeur visible du fût (fraction de R)
    var tubeCol = 0xFF141416.toInt()
    var inset = false                      // cadran secondaire imprimé dans un plus grand (pas de lunette ni fût)
    var sweeps = true                      // participe au balayage de démarrage (si le véhicule en fait un)
    var mechanical = false                 // entraîné par câble : fonctionne contact coupé (2 CV)
    var lens = 1f                          // intensité du reflet propre au verre du cadran
    var restAt = Float.NaN                 // position de repos contact coupé (sinon min)
    var value: ((ClusterState, Rt) -> Float)? = null
    /** Dessin statique supplémentaire sur le cadran (au-dessus de l'impression). */
    var extra: (Ctx.(Dial) -> Unit)? = null
    /** Dessin dynamique sur le cadran (sous l'aiguille). */
    var dyn: (Ctx.(Dial) -> Unit)? = null
    /** Dessin dynamique au-dessus de l'aiguille et du moyeu. */
    var top: (Ctx.(Dial) -> Unit)? = null

    fun frac(v: Float): Float = map?.invoke(v) ?: ((v - min) / (max - min))
    fun ang(v: Float): Float = a0 + sweep * frac(v)
}

class Screen(
    val x: Float, val y: Float, val w: Float, val h: Float,
    val kind: ScreenKind, val tint: Int, val corner: Float = 0.01f,
    val bezel: Boolean = true,
    val behind: Boolean = false,          // fond dessiné avant les cadrans (dalle TFT sous des graduations virtuelles)
    val draw: Ctx.(RectF) -> Unit,
)

/** Compteur kilométrique mécanique à tambours. */
class Drum(val x: Float, val y: Float, val w: Float, val h: Float, val digits: Int, val tenths: Boolean, val trip: Boolean = false,
           val ink: Int = 0xFFEDEDED.toInt(), val bg: Int = 0xFF101010.toInt())

class Lamp(val k: Icons.K, val x: Float, val y: Float, val size: Float, val color: Int, val test: Boolean = true,
           val on: (ClusterState, Rt) -> Boolean)

class Startup(
    var lampTest: Float = 3f,
    var lightFade: Float = 0.35f,
    var sweep: Float = 0f,
    var sweepDelay: Float = 0.25f,
    var gaugeTau: Float = 0.9f,
    /** Entraînement des aiguilles : moteurs pas-à-pas (vitesse et accélération bornées, sans dépassement)
     *  ou galvanomètre à noyau d'air / câble (ressort amorti, léger dépassement). */
    var stepper: Boolean = true,
    var slew: Float = 460f,          // °/s max (pas-à-pas)
    var accel: Float = 3200f,        // °/s² max (pas-à-pas)
    var airDamping: Float = 0.62f,   // taux d'amortissement (noyau d'air)
    /** Recalage des pas-à-pas : l'aiguille passe sous le zéro contre la butée puis revient (degrés). */
    var home: Float = 0f,
    var sweepHold: Float = 0.12f,
    /** Baisse d'éclairage quand le démarreur tire sur la batterie (ampoules ≈ 0,35, LED régulées ≈ 0,08). */
    var crankDim: Float = 0.1f,
    /** Voyant moteur maintenu après le démarrage (s). */
    var milAfterStart: Float = 0f,
    /** Durée supplémentaire du voyant d'airbag au-delà du test général (s). */
    var airbagExtra: Float = 2.5f,
)

class Housing(
    val outer: (Float) -> Path,           // contour extérieur (aspect → path en unités)
    val opening: (Float) -> Path,         // ouverture vitrée
    val kind: Materials.Kind = Materials.Kind.PLASTIC_GRAIN, val tint: Int = 0xFF1A1A1C.toInt(), val texScale: Float = 0.5f,
    val plate: Int = 0xFF09090A.toInt(),  // platine derrière les cadrans
    val plateKind: Materials.Kind? = null, val plateTint: Int = 0,
    val stitch: Int? = null,              // couleur des surpiqûres (cuir)
    val visor: Float = 0.2f,              // profondeur de l'ombre de visière
    val lipW: Float = 0.012f,
)

class Design(val aspect: Float) {
    lateinit var housing: Housing
    val dials = mutableListOf<Dial>()
    val screens = mutableListOf<Screen>()
    val drums = mutableListOf<Drum>()
    val lamps = mutableListOf<Lamp>()
    val plateLabels = mutableListOf<Pair<Label, FloatArray>>()  // label + (x, y) absolus
    var startup = Startup()
    var alwaysLit = true                   // rétroéclairage dès le contact (sinon seulement feux allumés = mode nuit)
    var glass = 1f
    var plateExtra: (Ctx.() -> Unit)? = null    // dessin statique sur la platine (avant cadrans)
    var overlayExtra: (Ctx.() -> Unit)? = null  // dessin statique par-dessus tout (avant le verre)
    var dynExtra: (Ctx.() -> Unit)? = null      // dessin dynamique sur la platine
    var onTap: ((Float, Float, Rt) -> Boolean)? = null
    var notes = ""

    fun dial(q: Q, cx: Float, cy: Float, R: Float, b: Dial.() -> Unit): Dial = Dial(q, cx, cy, R).apply(b).also { dials += it }
    fun screen(x: Float, y: Float, w: Float, h: Float, kind: ScreenKind, tint: Int, corner: Float = 0.01f, bezel: Boolean = true, behind: Boolean = false, d: Ctx.(RectF) -> Unit) =
        Screen(x, y, w, h, kind, tint, corner, bezel, behind, d).also { screens += it }
    fun lamp(k: Icons.K, x: Float, y: Float, size: Float, color: Int, test: Boolean = true, on: (ClusterState, Rt) -> Boolean) =
        Lamp(k, x, y, size, color, test, on).also { lamps += it }
    fun label(x: Float, y: Float, l: Label) { plateLabels += l to floatArrayOf(x, y) }
}

/** État d'exécution partagé avec les fonctions de dessin des designs. */
class Rt {
    var t = 0f                 // temps total
    var ignT = 0f              // s depuis le contact
    var offT = 99f             // s depuis la coupure
    var b = 0f                 // rétroéclairage 0..1 (tension comprise)
    var bRaw = 0f
    var dim = 1f               // facteur de tension (démarreur)
    var night = false
    var amb = 1f               // lumière ambiante (1 jour, ~0.1 nuit)
    var lampTest = false
    var mode = -1; var modeAge = 99f
    var gear = ""; var gearAge = 99f
    var page = 0
    var limiterBlink = false
    val vals = HashMap<String, Float>()  // mémoire libre pour les designs
}
