package io.github.adamstottdev.updater

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Downloads a release's APK into the updater's folder, resuming a part-finished download. */
internal class ApkDownloader(private val userAgent: String) {
    /** Called with bytes so far and the total (-1 if unknown). */
    fun interface Progress {
        fun onProgress(done: Long, total: Long)
    }

    @Throws(IOException::class)
    fun download(release: Release, target: File, progress: Progress? = null, cancelled: () -> Boolean = { false }): File {
        if (target.exists() && (release.apkSize <= 0 || target.length() == release.apkSize)) return target
        val part = File(target.path + ".part")
        var url = URL(release.apkUrl)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "application/octet-stream")
            if (part.exists() && part.length() > 0) conn.setRequestProperty("Range", "bytes=${part.length()}-")
            val code = conn.responseCode
            if (code in 300..399) {
                val next = conn.getHeaderField("Location") ?: throw IOException("Redirect without a location")
                conn.disconnect()
                if (++redirects > 5) throw IOException("Too many redirects")
                url = URL(url, next)
                if (url.protocol != "https") throw IOException("Refusing a download that isn't https")
                continue
            }
            break
        }
        try {
            val code = conn.responseCode
            val append = code == HttpURLConnection.HTTP_PARTIAL
            if (code != HttpURLConnection.HTTP_OK && !append) throw IOException("Download failed ($code)")
            if (!append) part.delete()
            val already = if (append) part.length() else 0L
            val length = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
            val total = if (release.apkSize > 0) release.apkSize else if (length >= 0) already + length else -1L
            var done = already
            var lastReport = 0L
            conn.inputStream.use { input ->
                java.io.FileOutputStream(part, append).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (cancelled()) throw IOException("Download cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 200) {
                            lastReport = now
                            progress?.onProgress(done, total)
                        }
                    }
                }
            }
            progress?.onProgress(done, total)
            if (release.apkSize > 0 && part.length() != release.apkSize) {
                part.delete()
                throw IOException("Download was incomplete, please try again")
            }
            target.delete()
            if (!part.renameTo(target)) throw IOException("Couldn't save the download")
            return target
        } finally {
            conn.disconnect()
        }
    }
}
