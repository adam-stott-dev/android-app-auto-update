package io.github.adamstottdev.updater

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A small HTTP client for [UpdateSource]s. Follows https redirects only. */
class Http internal constructor(private val userAgent: String) {
    class Response(val code: Int, val body: String, private val headers: Map<String, List<String>>) {
        fun header(name: String): String? =
            headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()
    }

    /** GETs [url] and returns the response, whatever its status code. */
    @Throws(IOException::class)
    fun get(url: String, headers: Map<String, String> = emptyMap()): Response {
        var target = URL(url)
        var redirects = 0
        while (true) {
            val conn = target.openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 15_000
                conn.readTimeout = 20_000
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("User-Agent", userAgent)
                headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
                val code = conn.responseCode
                if (code in 300..399 && code != HttpURLConnection.HTTP_NOT_MODIFIED) {
                    val next = conn.getHeaderField("Location") ?: throw IOException("Redirect without a location")
                    if (++redirects > 5) throw IOException("Too many redirects")
                    target = URL(target, next)
                    if (target.protocol != "https") throw IOException("Refusing a redirect that isn't https")
                    continue
                }
                val stream = if (code >= 400) conn.errorStream else if (code == 304) null else conn.inputStream
                val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
                return Response(code, body, conn.headerFields.filterKeys { it != null })
            } finally {
                conn.disconnect()
            }
        }
    }

    /** GETs [url] and returns its body, throwing for anything but 200. */
    @Throws(IOException::class)
    fun getText(url: String, headers: Map<String, String> = emptyMap()): String {
        val r = get(url, headers)
        if (r.code != 200) throw IOException("$url answered ${r.code}")
        return r.body
    }
}
