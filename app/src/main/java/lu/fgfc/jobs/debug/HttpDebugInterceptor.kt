package lu.fgfc.jobs.debug

import okhttp3.Interceptor
import okhttp3.Response

/** Writes every HTTP request with status, final URL, size and duration into the debug protocol. */
class HttpDebugInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val started = System.nanoTime()
        DebugLog.d("HTTP", "→ ${request.method} ${request.url}")
        return try {
            val response = chain.proceed(request)
            val ms = (System.nanoTime() - started) / 1_000_000
            val length = response.body?.contentLength()?.takeIf { it >= 0 }?.let { "$it B" } ?: "Länge unbekannt"
            val type = response.header("Content-Type") ?: "-"
            val redirected = if (response.request.url != request.url) " (umgeleitet nach ${response.request.url})" else ""
            DebugLog.i("HTTP", "← ${response.code} ${response.message} in ${ms} ms, $type, $length – ${request.url}$redirected")
            response
        } catch (e: Exception) {
            val ms = (System.nanoTime() - started) / 1_000_000
            DebugLog.w("HTTP", "✗ ${request.url} nach ${ms} ms: ${e.javaClass.simpleName}: ${e.message}")
            throw e
        }
    }
}
