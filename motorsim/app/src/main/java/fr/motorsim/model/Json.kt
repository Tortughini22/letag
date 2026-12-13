package fr.motorsim.model

/**
 * Mini-parseur JSON sans dépendance (utilisable sur Android et sur la JVM pour les tests).
 * Objets -> Map<String, Any?>, tableaux -> List<Any?>, nombres -> Double.
 */
class Json private constructor(private val s: String) {
    private var i = 0

    companion object {
        fun parse(text: String): Any? {
            val p = Json(text)
            p.ws()
            val v = p.value()
            p.ws()
            require(p.i == p.s.length) { "JSON: contenu inattendu à la position ${p.i}" }
            return v
        }
    }

    private fun ws() {
        while (i < s.length) {
            val c = s[i]
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') i++
            else if (c == '/' && i + 1 < s.length && s[i + 1] == '/') { // commentaires // tolérés
                while (i < s.length && s[i] != '\n') i++
            } else break
        }
    }

    private fun value(): Any? {
        ws()
        require(i < s.length) { "JSON: fin inattendue" }
        return when (val c = s[i]) {
            '{' -> obj()
            '[' -> arr()
            '"' -> str()
            't' -> { expect("true"); true }
            'f' -> { expect("false"); false }
            'n' -> { expect("null"); null }
            else -> if (c == '-' || c.isDigit()) num() else error("JSON: caractère '$c' inattendu à $i")
        }
    }

    private fun expect(w: String) {
        require(s.startsWith(w, i)) { "JSON: '$w' attendu à $i" }
        i += w.length
    }

    private fun obj(): Map<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        i++; ws()
        if (s[i] == '}') { i++; return m }
        while (true) {
            ws()
            val k = str()
            ws(); require(s[i] == ':') { "JSON: ':' attendu à $i" }; i++
            m[k] = value()
            ws()
            when (s[i]) {
                ',' -> { i++; ws(); if (s[i] == '}') { i++; return m } }
                '}' -> { i++; return m }
                else -> error("JSON: ',' ou '}' attendu à $i")
            }
        }
    }

    private fun arr(): List<Any?> {
        val l = ArrayList<Any?>()
        i++; ws()
        if (s[i] == ']') { i++; return l }
        while (true) {
            l.add(value())
            ws()
            when (s[i]) {
                ',' -> { i++; ws(); if (s[i] == ']') { i++; return l } }
                ']' -> { i++; return l }
                else -> error("JSON: ',' ou ']' attendu à $i")
            }
        }
    }

    private fun str(): String {
        require(s[i] == '"') { "JSON: chaîne attendue à $i" }
        i++
        val sb = StringBuilder()
        while (true) {
            val c = s[i++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    when (val e = s[i++]) {
                        'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                        'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                        'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                        else -> sb.append(e)
                    }
                }
                else -> sb.append(c)
            }
        }
    }

    private fun num(): Double {
        val st = i
        if (s[i] == '-') i++
        while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) i++
        return s.substring(st, i).toDouble()
    }
}

/** Accès typé et tolérant (valeurs par défaut) à un objet JSON. */
class JObj(val map: Map<String, Any?>) {
    fun has(k: String) = map.containsKey(k) && map[k] != null
    fun str(k: String, d: String = ""): String = (map[k] as? String) ?: d
    fun num(k: String, d: Double = 0.0): Double = (map[k] as? Number)?.toDouble() ?: d
    fun f(k: String, d: Float = 0f): Float = (map[k] as? Number)?.toFloat() ?: d
    fun int(k: String, d: Int = 0): Int = (map[k] as? Number)?.toInt() ?: d
    fun bool(k: String, d: Boolean = false): Boolean = (map[k] as? Boolean) ?: d
    @Suppress("UNCHECKED_CAST")
    fun obj(k: String): JObj = JObj((map[k] as? Map<String, Any?>) ?: emptyMap())
    @Suppress("UNCHECKED_CAST")
    fun list(k: String): List<Any?> = (map[k] as? List<Any?>) ?: emptyList()
    fun floats(k: String): FloatArray = list(k).map { (it as Number).toFloat() }.toFloatArray()
    fun strings(k: String): List<String> = list(k).map { it.toString() }
    @Suppress("UNCHECKED_CAST")
    fun objs(k: String): List<JObj> = list(k).map { JObj(it as Map<String, Any?>) }
    @Suppress("UNCHECKED_CAST")
    fun floatPairs(k: String): List<FloatArray> = list(k).map { (it as List<Any?>).map { n -> (n as Number).toFloat() }.toFloatArray() }

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun parse(text: String) = JObj(Json.parse(text) as Map<String, Any?>)
    }
}
