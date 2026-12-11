package lu.fgfc.jobs.data.parser

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * URL helpers for the FGFC job board.
 *
 * FGFC does not host the offers itself: every card links to the employer's own page (Skeeled,
 * a commune website, a PDF …). Two forms are therefore kept:
 *  - [absolute]: the link exactly as published, only made absolute. Used to open the offer.
 *  - [canonicalize]: a normalised form used for identity (no fragment, no tracking or language
 *    parameters, lower-case host without "www.", sorted query).
 */
object UrlNormalizer {

    private val IGNORED_PARAMS = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
        "gclid", "fbclid", "msclkid", "yclid", "igshid", "mc_cid", "mc_eid",
        "mtm_source", "mtm_medium", "mtm_campaign", "mtm_keyword", "mtm_content",
        "_ga", "_gl", "chash", "cache", "cb", "ts",
        // Presentation-only parameters seen on Skeeled links.
        "language", "lang", "show_description"
    )

    private val MULTI_SLASH = Regex("/{2,}")

    /** Makes [href] absolute against [baseUrl] without changing anything else. */
    fun absolute(href: String?, baseUrl: String? = null): String? {
        val h = TextNorm.clean(href) ?: return null
        if (h.startsWith("javascript:", true) || h.startsWith("#") || h.startsWith("mailto:", true) ||
            h.startsWith("tel:", true)
        ) return null
        if (h.startsWith("//")) return "https:$h"
        if (h.startsWith("http://", true) || h.startsWith("https://", true)) return h
        // Bare host names such as "www.commune.lu/jobs" occasionally appear in CMS links.
        if (Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)+(/.*)?$", RegexOption.IGNORE_CASE).matches(h)) return "https://$h"
        val base = baseUrl?.let { if (it.startsWith("//")) "https:$it" else it } ?: FgfcSelectors.SITE_ORIGIN + "/"
        return try {
            URI(base).resolve(h.replace(" ", "%20")).toString()
        } catch (_: Exception) {
            null
        }
    }

    /** Identity form of a link, or null when [href] is empty or unusable. */
    fun canonicalize(href: String?, baseUrl: String? = null): String? {
        val abs = absolute(href, baseUrl) ?: return null
        return try {
            val uri = URI(abs.replace(" ", "%20"))
            var host = (uri.host ?: return null).lowercase()
            if (host.startsWith("www.")) host = host.removePrefix("www.")
            var path = MULTI_SLASH.replace(uri.rawPath ?: "", "/")
            if (path.endsWith("/")) path = path.dropLast(1)
            val query = canonicalQuery(uri.rawQuery)
            buildString {
                append("https://").append(host).append(path)
                if (query != null) append('?').append(query)
            }
        } catch (_: Exception) {
            abs.substringBefore('#')
        }
    }

    /**
     * True when the link points at something more specific than a bare homepage. Only specific
     * links are strong enough to identify an offer on their own.
     */
    fun isSpecific(canonical: String?): Boolean {
        if (canonical == null) return false
        val afterScheme = canonical.substringAfter("://")
        val hostEnd = afterScheme.indexOfFirst { it == '/' || it == '?' }
        if (hostEnd < 0) return false
        return afterScheme.substring(hostEnd).trim('/', '?').isNotEmpty()
    }

    /** Rough classification of a link target, used for the UI and for the detail loader. */
    fun kindOf(url: String?): LinkKind {
        if (url.isNullOrBlank()) return LinkKind.NONE
        val lower = url.lowercase()
        val path = lower.substringBefore('?').substringBefore('#').trimEnd('/')
        return when {
            path.endsWith(".pdf") || lower.contains(".pdf?") -> LinkKind.PDF
            lower.contains("skeeled.com") -> LinkKind.SKEELED
            else -> LinkKind.WEB
        }
    }

    private fun canonicalQuery(rawQuery: String?): String? {
        if (rawQuery.isNullOrBlank()) return null
        val kept = rawQuery.split('&')
            .mapNotNull { part ->
                if (part.isBlank()) return@mapNotNull null
                val idx = part.indexOf('=')
                val name = decode(if (idx >= 0) part.substring(0, idx) else part)
                val value = if (idx >= 0) decode(part.substring(idx + 1)) else ""
                if (name.lowercase() in IGNORED_PARAMS) null else name to value
            }
            .sortedWith(compareBy({ it.first }, { it.second }))
        if (kept.isEmpty()) return null
        return kept.joinToString("&") { (n, v) -> if (v.isEmpty()) encode(n) else encode(n) + "=" + encode(v) }
    }

    fun host(url: String?): String? = try {
        url?.let { URI(it.replace(" ", "%20")).host?.lowercase()?.removePrefix("www.") }
    } catch (_: Exception) {
        null
    }

    private fun decode(s: String): String = try {
        URLDecoder.decode(s, "UTF-8")
    } catch (_: Exception) {
        s
    }

    private fun encode(s: String): String = try {
        URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    } catch (_: Exception) {
        s
    }
}

enum class LinkKind(@androidx.annotation.StringRes val labelRes: Int) {
    SKEELED(lu.fgfc.jobs.R.string.link_skeeled),
    PDF(lu.fgfc.jobs.R.string.link_pdf),
    WEB(lu.fgfc.jobs.R.string.link_web),
    NONE(lu.fgfc.jobs.R.string.link_none)
}
