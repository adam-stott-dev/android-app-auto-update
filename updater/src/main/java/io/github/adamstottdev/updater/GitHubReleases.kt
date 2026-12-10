package io.github.adamstottdev.updater

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Reads a repository's releases from the GitHub API, without needing an account. */
internal class GitHubReleases(private val config: UpdaterConfig, private val userAgent: String) {
    sealed class Result {
        data class Found(val release: Release?, val etag: String?) : Result()
        /** Nothing changed since the last check (the API answered 304, which doesn't count toward its limit). */
        object NotModified : Result()
    }

    @Throws(IOException::class)
    fun fetch(etag: String?): Result {
        val url = URL("https://api.github.com/repos/${config.owner}/${config.repo}/releases?per_page=20")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            conn.setRequestProperty("User-Agent", userAgent)
            config.githubToken?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
            etag?.let { conn.setRequestProperty("If-None-Match", it) }
            when (val code = conn.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val release = Release.newestFrom(body, config.assetPattern, config.includePrereleases)
                    return Result.Found(release, conn.getHeaderField("ETag"))
                }
                HttpURLConnection.HTTP_NOT_MODIFIED -> return Result.NotModified
                HttpURLConnection.HTTP_NOT_FOUND -> throw IOException("Repository ${config.owner}/${config.repo} not found")
                403, 429 -> throw IOException("GitHub is limiting requests, will try again later")
                else -> throw IOException("GitHub answered $code")
            }
        } finally {
            conn.disconnect()
        }
    }
}
