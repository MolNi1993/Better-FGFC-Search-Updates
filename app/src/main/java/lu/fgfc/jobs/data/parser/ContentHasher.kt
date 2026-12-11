package lu.fgfc.jobs.data.parser

import java.security.MessageDigest

/**
 * SHA-256 over the content-relevant fields of a list entry.
 *
 * Deliberately excludes firstSeenAt / lastSeenAt and anything else that changes on every scan, so
 * that a differing hash really means "FGFC changed this offer".
 */
object ContentHasher {

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            if (v < 0x10) sb.append('0')
            sb.append(Integer.toHexString(v))
        }
        return sb.toString()
    }

    fun hashOf(fields: Map<String, String?>): String {
        val canonical = fields.entries
            .asSequence()
            .map { it.key to (it.value ?: "") }
            .sortedBy { it.first }
            .joinToString("\u001F") { "${it.first}\u001E${it.second}" }
        return sha256Hex(canonical)
    }
}
