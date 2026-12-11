package lu.fgfc.jobs.data

/**
 * Minimal, dependency-free JSON codec for the flat String -> String maps the app persists
 * (unknown FGFC fields, scan warnings). Deliberately small and fully unit-testable on the JVM.
 */
object MapJson {

    fun encode(map: Map<String, String>): String {
        if (map.isEmpty()) return "{}"
        return buildString {
            append('{')
            var first = true
            for ((k, v) in map) {
                if (!first) append(',')
                first = false
                appendQuoted(k); append(':'); appendQuoted(v)
            }
            append('}')
        }
    }

    fun encodeList(list: List<String>): String {
        if (list.isEmpty()) return "[]"
        return buildString {
            append('[')
            list.forEachIndexed { i, s ->
                if (i > 0) append(',')
                appendQuoted(s)
            }
            append(']')
        }
    }

    fun decode(json: String?): Map<String, String> {
        val s = json?.trim().orEmpty()
        if (s.length < 2 || s.first() != '{') return emptyMap()
        val out = LinkedHashMap<String, String>()
        var i = 1
        while (i < s.length) {
            i = skipWs(s, i)
            if (i >= s.length || s[i] == '}') break
            if (s[i] != '"') { i++; continue }
            val (key, afterKey) = readString(s, i) ?: break
            i = skipWs(s, afterKey)
            if (i >= s.length || s[i] != ':') break
            i = skipWs(s, i + 1)
            if (i >= s.length || s[i] != '"') break
            val (value, afterValue) = readString(s, i) ?: break
            out[key] = value
            i = skipWs(s, afterValue)
            if (i < s.length && s[i] == ',') i++
        }
        return out
    }

    fun decodeList(json: String?): List<String> {
        val s = json?.trim().orEmpty()
        if (s.length < 2 || s.first() != '[') return emptyList()
        val out = ArrayList<String>()
        var i = 1
        while (i < s.length) {
            i = skipWs(s, i)
            if (i >= s.length || s[i] == ']') break
            if (s[i] != '"') { i++; continue }
            val (value, after) = readString(s, i) ?: break
            out += value
            i = skipWs(s, after)
            if (i < s.length && s[i] == ',') i++
        }
        return out
    }

    private fun skipWs(s: String, from: Int): Int {
        var i = from
        while (i < s.length && s[i].isWhitespace()) i++
        return i
    }

    /** Reads a quoted string starting at [start] (which must be '"'). Returns value and next index. */
    private fun readString(s: String, start: Int): Pair<String, Int>? {
        val sb = StringBuilder()
        var i = start + 1
        while (i < s.length) {
            val c = s[i]
            when {
                c == '\\' -> {
                    if (i + 1 >= s.length) return null
                    when (val e = s[i + 1]) {
                        '"' -> { sb.append('"'); i += 2 }
                        '\\' -> { sb.append('\\'); i += 2 }
                        '/' -> { sb.append('/'); i += 2 }
                        'n' -> { sb.append('\n'); i += 2 }
                        'r' -> { sb.append('\r'); i += 2 }
                        't' -> { sb.append('\t'); i += 2 }
                        'b' -> { sb.append('\b'); i += 2 }
                        'f' -> { sb.append('\u000C'); i += 2 }
                        'u' -> {
                            if (i + 5 >= s.length) return null
                            val hex = s.substring(i + 2, i + 6)
                            val code = hex.toIntOrNull(16) ?: return null
                            sb.append(code.toChar()); i += 6
                        }
                        else -> { sb.append(e); i += 2 }
                    }
                }
                c == '"' -> return sb.toString() to (i + 1)
                else -> { sb.append(c); i++ }
            }
        }
        return null
    }

    private fun StringBuilder.appendQuoted(value: String) {
        append('"')
        for (c in value) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }
}
