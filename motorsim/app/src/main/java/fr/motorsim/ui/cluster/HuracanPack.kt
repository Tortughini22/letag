package fr.motorsim.ui.cluster

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlin.math.sqrt

/**
 * Ressources du combiné Huracán extraites par l'utilisateur d'un mod BeamNG (maillage COLLADA `gauge.dae`,
 * atlas `INT_Display*.png`, masques d'opacité, chiffres de rapport, pictogrammes des témoins).
 *
 * AUCUN de ces fichiers n'est livré avec MotorSim ni versionné dans le dépôt : le README de l'archive indique
 * qu'aucune licence générale de réutilisation n'a été identifiée et que l'extraction est destinée à
 * l'inspection, pas à la redistribution. L'application les lit donc uniquement sur l'appareil, depuis :
 *  - le dossier privé de l'application où l'import (menu → Huracán → « Importer… ») les a extraits ;
 *  - `Android/data/fr.motorsim/files/huracan_beamng/` (fichiers déposés à la main, ZIP ou .txt Base64 compris).
 * Sans ces fichiers, le combiné CORSA dessiné par MotorSim reste utilisé.
 *
 * L'écran « éteint » du mod (`gauge_off.*`) n'est jamais lu : il porte le logo de la marque.
 */
object HuracanPack {
    const val DIR = "huracan_beamng"
    private const val TAG = "MotorSim"

    /** Fichiers utiles (noms de base). Tout le reste de l'archive est ignoré à l'import. */
    val NEEDED = setOf(
        "gauge.dae", "INT_Display.png", "INT_Display_new.png", "rpm_red.png",
        "gauge_opcaity_new2.png", "gauge_opcaity.png", "huracan_display.png", "huracan_display_opo.png",
        "decals_gauges_bat.png", "decals_gauges_ebrake.png", "decals_gauges_eng.png", "decals_gauges_esc.png",
        "decals_gauges_fbeam.png", "decals_gauges_tire.png", "decals_gauges_turn.png")
    private val REQUIRED = listOf("gauge.dae", "INT_Display.png", "INT_Display_new.png", "rpm_red.png",
        "gauge_opcaity_new2.png", "gauge_opcaity.png", "huracan_display.png", "huracan_display_opo.png")

    /** Triangles d'une pièce, en coordonnées du plan du cadran (m, X à droite, Y en haut, origine = axe de l'aiguille). */
    class Part(val xy: FloatArray, val uv: FloatArray) {
        val count get() = xy.size / 2
        fun bounds(): FloatArray {
            var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
            var i = 0
            while (i < xy.size) { x0 = minOf(x0, xy[i]); x1 = maxOf(x1, xy[i]); y0 = minOf(y0, xy[i + 1]); y1 = maxOf(y1, xy[i + 1]); i += 2 }
            return floatArrayOf(x0, y0, x1, y1)
        }
    }

    class Data(
        val parts: Map<String, Part>,
        /** Atlas principal (INT_Display) avec le masque gauge_opcaity_new2 en alpha. */
        val atlas: Bitmap,
        /** Variante INT_Display_new (aiguille « comète », bandeau bleu) avec le même masque. */
        val needle: Bitmap,
        /** Luminance de la comète → alpha : sert de masque de lumière sur les tuiles. */
        val light: Bitmap,
        /** rpm_red : bandeau rouge des voyants de régime. */
        val red: Bitmap,
        /** Atlas avec le masque gauge_opcaity (pictogrammes essence / feux). */
        val icons: Bitmap,
        /** Chiffres de rapport (huracan_display + huracan_display_opo). */
        val gears: Bitmap,
        val decals: Map<String, Bitmap>,
        val source: String,
    )

    @Volatile var data: Data? = null; private set
    /** État court affiché dans le menu : « absent », « chargement… », « chargé », « incomplet : … », « erreur : … ». */
    @Volatile var status: String = "absent"; private set
    @Volatile private var loading = false

    // ---- rapport de chargement (mode diagnostic, temporaire) ----
    /** Dossiers examinés : chemin, existence, nombre de fichiers utiles présents. */
    @Volatile var dirsSeen: List<String> = emptyList(); private set
    /** Fichiers indispensables absents du dossier retenu. */
    @Volatile var missing: List<String> = emptyList(); private set
    /** Résultat du dernier import de cette session (menu ou dépôt dans Android/data). */
    @Volatile var lastImport: String = "aucun pendant cette session"; private set
    /** Contenu de `import.txt`, écrit à l'import : prouve que les fichiers ont survécu à une mise à jour. */
    @Volatile var importRecord: String = "—"; private set
    /** Images décodées, pictogrammes, pièces et triangles du maillage, durée du chargement. */
    @Volatile var textures = 0; private set
    @Volatile var decalCount = 0; private set
    @Volatile var partCount = 0; private set
    @Volatile var triangles = 0; private set
    @Volatile var loadMs = 0L; private set
    @Volatile var error: String? = null; private set
    @Volatile var initCalls = 0; private set
    /** Version de l'application, renseignée par [init] (inscrite dans import.txt). */
    private var appVersion = "?"

    fun dirs(ctx: Context): List<File> = listOfNotNull(File(ctx.filesDir, DIR), ctx.getExternalFilesDir(DIR))

    /** Chargement en arrière-plan (une seule fois) ; le combiné procédural sert en attendant. */
    fun init(ctx: Context) {
        initCalls++
        if (data != null || loading) return
        loading = true; status = "chargement…"; error = null
        val app = ctx.applicationContext
        appVersion = try { app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?" } catch (e: Exception) { "?" }
        Thread({
            val t0 = System.nanoTime()
            try {
                importDropped(app)
                val all = dirs(app)
                dirsSeen = all.map { d -> val n = NEEDED.count { find(d, it) != null }; "${d.path} : " + if (!d.exists()) "inexistant" else "$n/${NEEDED.size} fichiers utiles" }
                importRecord = File(app.filesDir, "$DIR/$RECORD").takeIf { it.isFile }?.readText()?.trim()?.replace('\n', ' ') ?: "—"
                val root = all.firstOrNull { find(it, "gauge.dae") != null }
                if (root == null) {
                    missing = REQUIRED; status = "absent"
                    Log.i(TAG, "Huracán : aucune ressource BeamNG (dossiers ${dirsSeen.joinToString(" ; ")})")
                } else {
                    val d = load(root)
                    data = d
                    status = if (d != null) "chargé" else "incomplet : ${missing.size} fichier(s) manquant(s)"
                    if (d == null) Log.w(TAG, "Huracán : fichiers manquants ${missing.joinToString()} dans $root")
                }
            } catch (e: Throwable) {
                error = e.toString(); status = "erreur : ${e.message ?: e.javaClass.simpleName}"; Log.w(TAG, "ressources Huracán ignorées", e)
            } finally { loadMs = (System.nanoTime() - t0) / 1_000_000; loading = false }
        }, "huracan-pack").start()
    }

    val isLoading get() = loading

    /** Lignes du mode diagnostic (temporaire) : tout ce qui explique pourquoi le combiné BeamNG est ou n'est pas utilisé. */
    fun report(): List<String> = listOf(
        "ressources BeamNG : $status  ·  ${textures} images, ${decalCount} pictogrammes, ${partCount} pièces / ${triangles} triangles  ·  chargement ${loadMs} ms  ·  init ×$initCalls",
        "dossiers : " + dirsSeen.joinToString("  |  ").ifEmpty { "—" },
        "import : $lastImport  ·  trace d'import : $importRecord" + if (missing.isNotEmpty() && status != "chargé") "  ·  manquants : ${missing.joinToString()}" else "",
    ) + listOfNotNull(error?.let { "erreur : $it" })

    /** Données déjà chargées (rendus de contrôle, tests) ; null pour revenir au combiné dessiné. */
    fun install(d: Data?) { data = d; status = if (d != null) "chargé" else "absent" }

    /** Force un rechargement (après un import). */
    fun reload(ctx: Context) { data = null; init(ctx) }

    /** Archive déposée dans le dossier externe : ZIP, ou texte Base64 d'un ZIP (« Huracan_transfert_Claude.txt »). */
    private fun importDropped(ctx: Context) {
        val ext = ctx.getExternalFilesDir(DIR) ?: return
        if (find(File(ctx.filesDir, DIR), "gauge.dae") != null || find(ext, "gauge.dae") != null) return
        ext.listFiles()?.filter { it.isFile && (it.name.endsWith(".zip", true) || it.name.endsWith(".txt", true)) }?.forEach { f ->
            try { f.inputStream().use { importArchive(ctx, it, "dépôt ${f.name}") } } catch (e: Exception) { lastImport = "échec ${f.name} : $e"; Log.w(TAG, "import ${f.name}", e) }
        }
    }

    /**
     * Importe une archive (ZIP brut ou Base64 d'un ZIP) : seuls les fichiers de [NEEDED] sont extraits, à plat,
     * dans le dossier privé de l'application. Renvoie le nombre de fichiers écrits.
     */
    fun importArchive(ctx: Context, input: InputStream, origin: String = "menu"): Int {
        val raw = input.readBytes()
        val zipBytes = if (raw.size > 2 && raw[0] == 'P'.code.toByte() && raw[1] == 'K'.code.toByte()) raw else {
            val txt = String(raw, Charsets.US_ASCII).filter { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' }
            Base64.decode(txt, Base64.DEFAULT)
        }
        val out = File(ctx.filesDir, DIR).apply { mkdirs() }
        var n = 0
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val name = e.name.substringAfterLast('/')
                if (e.isDirectory || name !in NEEDED) continue
                val bytes = z.readBytes()
                if (bytes.size > 16 shl 20) continue
                File(out, name).writeBytes(bytes); n++
            }
        }
        val req = REQUIRED.count { File(out, it).isFile }
        lastImport = "$origin : ${raw.size} octets lus, $n fichiers écrits ($req/${REQUIRED.size} indispensables)"
        if (n > 0) File(out, RECORD).writeText("importé le ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(java.util.Date())} par la version $appVersion ($origin, $n fichiers)\n")
        Log.i(TAG, "Huracán : $lastImport")
        return n
    }
    private const val RECORD = "import.txt"

    private fun find(root: File?, name: String): File? =
        root?.takeIf { it.exists() }?.walkTopDown()?.maxDepth(8)?.firstOrNull { it.isFile && it.name == name }

    /** Chargement synchrone depuis un dossier (contenu de l'archive, à plat ou arborescent). */
    fun load(root: File): Data? {
        val files = REQUIRED.associateWith { find(root, it) }
        missing = files.filterValues { it == null }.keys.toList()
        if (missing.isNotEmpty()) return null
        fun f(n: String) = files[n]!!
        val parts = parseDae(f("gauge.dae").readText())
        partCount = parts.size; triangles = parts.values.sumOf { it.count } / 3
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        var nTex = 0
        fun dec(file: File): Bitmap = (BitmapFactory.decodeFile(file.path, opts) ?: error("image illisible : ${file.name}")).also { nTex++ }
        val mask2 = dec(f("gauge_opcaity_new2.png"))
        val atlas = withMask(dec(f("INT_Display.png")), mask2)
        val needle = withMask(dec(f("INT_Display_new.png")), mask2)
        val red = withMask(dec(f("rpm_red.png")), mask2)
        val icons = withMask(dec(f("INT_Display.png")), dec(f("gauge_opcaity.png")))
        val gears = withMask(dec(f("huracan_display.png")), dec(f("huracan_display_opo.png")))
        val light = lightMap(needle)
        val decals = HashMap<String, Bitmap>()
        for (k in listOf("bat", "ebrake", "eng", "esc", "fbeam", "tire", "turn")) find(root, "decals_gauges_$k.png")?.let { file -> BitmapFactory.decodeFile(file.path, opts)?.let { decals[k] = it } }
        textures = nTex; decalCount = decals.size
        return Data(parts, atlas, needle, light, red, icons, gears, decals, root.path)
    }

    /** Alpha ← luminance du masque (les masques BeamNG sont en niveaux de gris). */
    private fun withMask(img: Bitmap, mask: Bitmap): Bitmap {
        val w = img.width; val h = img.height
        val px = IntArray(w * h); img.getPixels(px, 0, w, 0, 0, w, h)
        val m = if (mask.width == w && mask.height == h) mask else Bitmap.createScaledBitmap(mask, w, h, true)
        val mp = IntArray(w * h); m.getPixels(mp, 0, w, 0, 0, w, h)
        for (i in px.indices) px[i] = (px[i] and 0x00FFFFFF) or ((mp[i] shr 16 and 0xFF) shl 24)
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun lightMap(src: Bitmap): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            val l = ((c shr 16 and 0xFF) * 54 + (c shr 8 and 0xFF) * 183 + (c and 0xFF) * 19) shr 8
            // dégradé radial de la comète (blanc au bord extérieur, noir à l'intérieur) relevé ×2,2 : la tuile
            // entière s'éclaire comme sur l'écran réel, seul son pied reste dans l'ombre
            val a = minOf(255, (c ushr 24) * l / 255 * 22 / 10)
            px[i] = (a shl 24) or 0xFFFFFF
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    // ------------------------------------------------------------------ COLLADA

    private class Src(val data: FloatArray, val stride: Int)
    private class Tri(val material: String, val inputs: List<Triple<String, String, Int>>, val set: Map<Int, String?>, val p: IntArray)
    private class Geo(val sources: Map<String, Src>, val vertices: Map<String, String>, val tris: List<Tri>)

    /**
     * Lecture minimale de gauge.dae : géométries (positions + jeu d'UV 0), nœuds de la scène avec leur matrice.
     * Les pièces sont ensuite projetées dans le plan incliné du cadran (≈ 23°) et rangées par rôle.
     */
    fun parseDae(xml: String): Map<String, Part> {
        val pp = Xml.newPullParser(); pp.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        pp.setInput(xml.reader())
        val geos = HashMap<String, Geo>()
        val nodes = ArrayList<Triple<String, FloatArray, String>>()   // nom, matrice, url de géométrie
        var geoId: String? = null
        var sources = HashMap<String, Src>(); var verts = HashMap<String, String>(); var tris = ArrayList<Tri>()
        var srcId: String? = null; var floats: FloatArray? = null; var stride = 1
        var vertId: String? = null
        var triMat: String? = null; var triInputs = ArrayList<Triple<String, String, Int>>(); var triSets = HashMap<Int, String?>()
        val nodeStack = ArrayList<String>(); var nodeMatrix: FloatArray? = null
        var text = StringBuilder(); var inScene = false
        while (true) {
            val ev = pp.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            when (ev) {
                XmlPullParser.START_TAG -> {
                    text = StringBuilder()
                    when (pp.name) {
                        "geometry" -> { geoId = pp.getAttributeValue(null, "id"); sources = HashMap(); verts = HashMap(); tris = ArrayList() }
                        "source" -> if (geoId != null && !inScene) { srcId = pp.getAttributeValue(null, "id"); floats = null; stride = 1 }
                        "accessor" -> stride = pp.getAttributeValue(null, "stride")?.toInt() ?: 1
                        "vertices" -> vertId = pp.getAttributeValue(null, "id")
                        "input" -> {
                            val sem = pp.getAttributeValue(null, "semantic"); val s = pp.getAttributeValue(null, "source")
                            val off = pp.getAttributeValue(null, "offset")
                            if (triMat != null && off != null) {
                                val o = off.toInt(); triInputs.add(Triple(sem, s, o))
                                if (sem == "TEXCOORD") triSets[triInputs.size - 1] = pp.getAttributeValue(null, "set")
                            } else if (vertId != null && sem == "POSITION") verts["#$vertId"] = s
                        }
                        "triangles", "polylist" -> { triMat = pp.getAttributeValue(null, "material") ?: ""; triInputs = ArrayList(); triSets = HashMap() }
                        "visual_scene" -> inScene = true
                        "node" -> if (inScene) { nodeStack.add(pp.getAttributeValue(null, "name") ?: ""); nodeMatrix = null }
                        "instance_geometry" -> if (inScene) {
                            val url = pp.getAttributeValue(null, "url")
                            nodes.add(Triple(nodeStack.lastOrNull() ?: "", nodeMatrix ?: floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f), url))
                        }
                    }
                }
                XmlPullParser.TEXT -> text.append(pp.text)
                XmlPullParser.END_TAG -> when (pp.name) {
                    "float_array" -> floats = nums(text)
                    "source" -> if (srcId != null && floats != null) { sources["#$srcId"] = Src(floats!!, stride); srcId = null }
                    "vertices" -> vertId = null
                    "p" -> if (triMat != null) tris.add(Tri(triMat!!, triInputs, triSets, ints(text)))
                    "triangles", "polylist" -> triMat = null
                    "geometry" -> { geoId?.let { geos["#$it"] = Geo(sources, verts, tris) }; geoId = null }
                    "matrix" -> if (inScene) nodeMatrix = nums(text)
                    "node" -> if (inScene && nodeStack.isNotEmpty()) nodeStack.removeAt(nodeStack.size - 1)
                    "visual_scene" -> inScene = false
                }
            }
        }

        // ---- triangles en coordonnées monde, puis plan du cadran
        class W(val node: String, val mat: String, val pos: FloatArray, val uv: FloatArray)
        val world = ArrayList<W>()
        for ((name, m, url) in nodes) {
            val g = geos[url] ?: continue
            for (t in g.tris) {
                val nin = (t.inputs.maxOfOrNull { it.third } ?: 0) + 1
                val vIn = t.inputs.firstOrNull { it.first == "VERTEX" } ?: continue
                val uvIdx = t.inputs.indices.firstOrNull { t.inputs[it].first == "TEXCOORD" && (t.set[it] == null || t.set[it] == "0") }
                val pos = g.sources[g.vertices[vIn.second]] ?: continue
                val uvs = uvIdx?.let { g.sources[t.inputs[it].second] }
                val n = t.p.size / nin
                val P = FloatArray(n * 3); val U = FloatArray(n * 2)
                for (k in 0 until n) {
                    val vi = t.p[k * nin + vIn.third]
                    val x = pos.data[vi * pos.stride]; val y = pos.data[vi * pos.stride + 1]; val z = pos.data[vi * pos.stride + 2]
                    P[k * 3] = m[0] * x + m[1] * y + m[2] * z + m[3]
                    P[k * 3 + 1] = m[4] * x + m[5] * y + m[6] * z + m[7]
                    P[k * 3 + 2] = m[8] * x + m[9] * y + m[10] * z + m[11]
                    if (uvs != null) {
                        val ui = t.p[k * nin + t.inputs[uvIdx].third]
                        U[k * 2] = uvs.data[ui * uvs.stride]
                        val v = uvs.data[ui * uvs.stride + 1]
                        U[k * 2 + 1] = 1f - (v - kotlin.math.floor(v))      // rangée image (0 en haut)
                    }
                }
                world.add(W(name, t.material.removeSuffix("-material"), P, U))
            }
        }
        // axe de l'aiguille = origine du nœud huracan_needle_rpm
        val nm = nodes.firstOrNull { it.first == "huracan_needle_rpm" }?.second ?: error("aiguille absente du maillage")
        val px = nm[3]; val pz = nm[11]
        // pente du plan du cadran (y = a·z + b) estimée sur la façade : facteur de « dépliage » des hauteurs
        val face = world.filter { it.node == "huracan_gauge" && it.mat == "huracan_frix_gauge" }
        var sz = 0.0; var sy = 0.0; var szz = 0.0; var szy = 0.0; var nn = 0
        for (w in face) { var i = 0; while (i < w.pos.size) { val z = w.pos[i + 2].toDouble(); val y = w.pos[i + 1].toDouble(); sz += z; sy += y; szz += z * z; szy += z * y; nn++; i += 3 } }
        val a = if (nn > 2) ((nn * szy - sz * sy) / (nn * szz - sz * sz)).toFloat() else -0.43f
        val unfold = sqrt(1f + a * a)

        val out = HashMap<String, Pair<ArrayList<Float>, ArrayList<Float>>>()
        fun add(key: String, w: W, from: Int, upright: Boolean) {
            val e = out.getOrPut(key) { Pair(ArrayList(), ArrayList()) }
            for (k in from until from + 3) {
                e.first.add(-(w.pos[k * 3] - px))                                   // vu du conducteur : X inversé
                e.first.add((w.pos[k * 3 + 2] - pz) * if (upright) 1f else unfold)
                e.second.add(w.uv[k * 2]); e.second.add(w.uv[k * 2 + 1])
            }
        }
        for (w in world) {
            if (w.node == "huracan_gauge_MPH" || w.node == "huracan_gauge_off" || w.node == "huracan_dis") continue
            val tcount = w.pos.size / 9
            for (t in 0 until tcount) {
                val i = t * 3
                val key: String? = when {
                    w.node.startsWith("huracan_display") && w.mat == "huracan_display" -> "gear_" + w.node.removePrefix("huracan_display")
                    w.node == "huracan_needle_rpm" -> if ((w.uv[i * 2] + w.uv[i * 2 + 2] + w.uv[i * 2 + 4]) / 3f < 0.1f) "tip" else "comet"
                    w.mat == "huracan_frix_gauge" -> {
                        val row = (w.uv[i * 2 + 1] + w.uv[i * 2 + 3] + w.uv[i * 2 + 5]) / 3f
                        val cx = -((w.pos[i * 3] + w.pos[i * 3 + 3] + w.pos[i * 3 + 6]) / 3f - px)
                        // le bandeau « CORSA » est posé hors de l'écran (X > 0,2 m) dans le mod
                        when { cx > 0.2f -> "badge"; row < 0.31f -> "face"; row < 0.42f -> "badge"; row < 0.69f -> "tiles"; else -> "lattice" }
                    }
                    w.mat.startsWith("huracan_rpm_") -> "rpm" + w.mat.removePrefix("huracan_rpm_")
                    w.mat == "huracan_fuel_gauge" -> "fuel"
                    w.mat == "huracan_headlight_gauge" -> "headlight"
                    w.node.startsWith("huracan_decals") -> "lamp_" + w.mat
                    else -> null
                }
                if (key != null) add(key, w, i, w.node == "huracan_needle_rpm")
            }
        }
        return out.mapValues { (_, v) -> Part(v.first.toFloatArray(), v.second.toFloatArray()) }
    }

    private fun nums(sb: CharSequence): FloatArray {
        val t = sb.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return FloatArray(t.size) { t[it].toFloat() }
    }
    private fun ints(sb: CharSequence): IntArray {
        val t = sb.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return IntArray(t.size) { t[it].toInt() }
    }
}
