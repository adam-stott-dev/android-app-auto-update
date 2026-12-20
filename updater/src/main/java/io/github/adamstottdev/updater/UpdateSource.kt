package io.github.adamstottdev.updater

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URLEncoder

/**
 * Where releases come from. Use [GitHubSource], [GitLabSource], [GiteaSource] (Codeberg,
 * Gitea, Forgejo) or [JsonFeedSource], or implement this for anything else.
 */
interface UpdateSource {
    /** Identifies the source (for example its URL). Cached answers are dropped when it changes. */
    val key: String

    /**
     * Lists recent releases, newest first or in any order. Drafts should be left out.
     * [etag] is the value returned by the last successful fetch; answer [Fetched.NotModified]
     * if the server says nothing changed.
     */
    @Throws(IOException::class)
    fun fetch(http: Http, etag: String?): Fetched

    sealed class Fetched {
        data class Releases(val releases: List<ReleaseInfo>, val etag: String? = null) : Fetched()
        object NotModified : Fetched()
    }
}

/** Shared handling of the HTTP status for the built-in sources. */
internal fun Http.Response.orThrow(what: String): Http.Response = when (code) {
    HttpURLConnection.HTTP_OK, HttpURLConnection.HTTP_NOT_MODIFIED -> this
    HttpURLConnection.HTTP_NOT_FOUND -> throw IOException("$what not found")
    HttpURLConnection.HTTP_UNAUTHORIZED -> throw IOException("$what needs a valid token")
    403, 429 -> throw IOException("$what is limiting requests, will try again later")
    else -> throw IOException("$what answered $code")
}

private fun conditional(etag: String?, base: Map<String, String>) =
    if (etag != null) base + ("If-None-Match" to etag) else base

/** Pre-release if the source says so, or if the version has a suffix such as "-beta". */
internal fun looksPrerelease(tag: String) = Version.clean(tag).substringBefore('+').contains('-')

private fun String?.sha256Digest(): String? =
    this?.takeIf { it.startsWith("sha256:", ignoreCase = true) }?.substring(7)?.lowercase()

// ---- GitHub ------------------------------------------------------------------------------------

/**
 * Releases of a GitHub repository. No account needed for public repositories (GitHub allows
 * 60 requests an hour per network). [apiBase] can point at GitHub Enterprise.
 * Never put a [token] in an app you publish.
 */
class GitHubSource @JvmOverloads constructor(
    val owner: String,
    val repo: String,
    private val token: String? = null,
    val apiBase: String = "https://api.github.com",
) : UpdateSource {
    override val key get() = "github:$apiBase/$owner/$repo"

    override fun fetch(http: Http, etag: String?): UpdateSource.Fetched {
        val headers = mutableMapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28")
        token?.let { headers["Authorization"] = "Bearer $it" }
        val r = http.get("${apiBase.trimEnd('/')}/repos/$owner/$repo/releases?per_page=20", conditional(etag, headers))
            .orThrow("GitHub repository $owner/$repo")
        if (r.code == HttpURLConnection.HTTP_NOT_MODIFIED) return UpdateSource.Fetched.NotModified
        return UpdateSource.Fetched.Releases(parse(r.body), r.header("ETag"))
    }

    internal companion object {
        fun parse(json: String): List<ReleaseInfo> {
            val list = JSONArray(json)
            return (0 until list.length()).map { list.getJSONObject(it) }
                .filterNot { it.optBoolean("draft") }
                .map { o ->
                    val tag = o.getString("tag_name")
                    ReleaseInfo(
                        tag = tag,
                        title = o.optString("name").ifBlank { tag },
                        notes = o.optString("body"),
                        pageUrl = o.optString("html_url"),
                        publishedAt = o.optString("published_at"),
                        prerelease = o.optBoolean("prerelease"),
                        assets = o.optJSONArray("assets").objects().map { a ->
                            ReleaseAsset(
                                name = a.optString("name"),
                                url = a.optString("browser_download_url"),
                                size = a.optLong("size", -1),
                                sha256 = a.optString("digest").takeIf { it.isNotBlank() }.sha256Digest(),
                            )
                        },
                    )
                }
        }
    }
}

// ---- GitLab ------------------------------------------------------------------------------------

/**
 * Releases of a GitLab project, on gitlab.com or your own [host]. [project] is the path, such as
 * "group/app", or the numeric project id. Attach the APK to the release as a link (a package or
 * an uploaded file). GitLab has no pre-release flag, so tags such as "v2.0.0-beta.1" count as one.
 */
class GitLabSource @JvmOverloads constructor(
    val project: String,
    val host: String = "https://gitlab.com",
    private val token: String? = null,
) : UpdateSource {
    override val key get() = "gitlab:$host/$project"

    override fun fetch(http: Http, etag: String?): UpdateSource.Fetched {
        val id = URLEncoder.encode(project, "UTF-8")
        val headers = mutableMapOf<String, String>()
        token?.let { headers["PRIVATE-TOKEN"] = it }
        val r = http.get("${host.trimEnd('/')}/api/v4/projects/$id/releases?per_page=20", conditional(etag, headers))
            .orThrow("GitLab project $project")
        if (r.code == HttpURLConnection.HTTP_NOT_MODIFIED) return UpdateSource.Fetched.NotModified
        return UpdateSource.Fetched.Releases(parse(r.body), r.header("ETag"))
    }

    internal companion object {
        fun parse(json: String): List<ReleaseInfo> {
            val list = JSONArray(json)
            return (0 until list.length()).map { list.getJSONObject(it) }
                .filterNot { it.optBoolean("upcoming_release") }
                .map { o ->
                    val tag = o.getString("tag_name")
                    val links = o.optJSONObject("assets")?.optJSONArray("links").objects()
                    ReleaseInfo(
                        tag = tag,
                        title = o.optString("name").ifBlank { tag },
                        notes = o.optString("description"),
                        pageUrl = o.optJSONObject("_links")?.optString("self").orEmpty(),
                        publishedAt = o.optString("released_at"),
                        prerelease = looksPrerelease(tag),
                        assets = links.map { l ->
                            ReleaseAsset(
                                name = l.optString("name"),
                                url = l.optString("direct_asset_url").ifBlank { l.optString("url") },
                            )
                        },
                    )
                }
        }
    }
}

// ---- Gitea / Forgejo / Codeberg ------------------------------------------------------------

/** Releases of a repository on Codeberg (the default [host]) or any Gitea or Forgejo server. */
class GiteaSource @JvmOverloads constructor(
    val owner: String,
    val repo: String,
    val host: String = "https://codeberg.org",
    private val token: String? = null,
) : UpdateSource {
    override val key get() = "gitea:$host/$owner/$repo"

    override fun fetch(http: Http, etag: String?): UpdateSource.Fetched {
        val headers = mutableMapOf("Accept" to "application/json")
        token?.let { headers["Authorization"] = "token $it" }
        val r = http.get("${host.trimEnd('/')}/api/v1/repos/$owner/$repo/releases?limit=20", conditional(etag, headers))
            .orThrow("Repository $owner/$repo on $host")
        if (r.code == HttpURLConnection.HTTP_NOT_MODIFIED) return UpdateSource.Fetched.NotModified
        return UpdateSource.Fetched.Releases(parse(r.body), r.header("ETag"))
    }

    internal companion object {
        fun parse(json: String): List<ReleaseInfo> {
            val list = JSONArray(json)
            return (0 until list.length()).map { list.getJSONObject(it) }
                .filterNot { it.optBoolean("draft") }
                .map { o ->
                    val tag = o.getString("tag_name")
                    ReleaseInfo(
                        tag = tag,
                        title = o.optString("name").ifBlank { tag },
                        notes = o.optString("body"),
                        pageUrl = o.optString("html_url"),
                        publishedAt = o.optString("published_at"),
                        prerelease = o.optBoolean("prerelease"),
                        assets = o.optJSONArray("assets").objects().map { a ->
                            ReleaseAsset(a.optString("name"), a.optString("browser_download_url"), a.optLong("size", -1))
                        },
                    )
                }
        }
    }
}

// ---- JSON file ---------------------------------------------------------------------------------

/**
 * A JSON file on any https website, for apps released outside a Git host. Format:
 *
 * ```json
 * {
 *   "releases": [
 *     {
 *       "version": "1.4.2",
 *       "notes": "What's new, in Markdown",
 *       "url": "https://example.com/app-1.4.2.apk",
 *       "sha256": "9f86d0…",
 *       "size": 5242880,
 *       "prerelease": false,
 *       "publishedAt": "2026-12-20T10:00:00Z",
 *       "pageUrl": "https://example.com/changelog"
 *     }
 *   ]
 * }
 * ```
 *
 * Only "version" and either "url" or "assets" (a list of {"name", "url", "sha256", "size"}) are
 * required. A single release object without the "releases" list also works. Relative URLs are
 * resolved against the file's own address.
 */
class JsonFeedSource(val url: String) : UpdateSource {
    init {
        require(url.startsWith("https://")) { "The feed must be https" }
    }

    override val key get() = "json:$url"

    override fun fetch(http: Http, etag: String?): UpdateSource.Fetched {
        val r = http.get(url, conditional(etag, mapOf("Accept" to "application/json"))).orThrow("Update feed $url")
        if (r.code == HttpURLConnection.HTTP_NOT_MODIFIED) return UpdateSource.Fetched.NotModified
        return UpdateSource.Fetched.Releases(parse(r.body, url), r.header("ETag"))
    }

    internal companion object {
        fun parse(json: String, base: String): List<ReleaseInfo> {
            val root = JSONObject(json)
            val items = root.optJSONArray("releases")?.objects() ?: listOf(root)
            return items.map { o ->
                val version = o.getString("version")
                val assets = o.optJSONArray("assets")?.objects()?.map { a ->
                    val u = resolve(base, a.getString("url"))
                    ReleaseAsset(
                        name = a.optString("name").ifBlank { u.substringAfterLast('/').substringBefore('?') },
                        url = u,
                        size = a.optLong("size", -1),
                        sha256 = a.optString("sha256").takeIf { it.isNotBlank() }?.lowercase(),
                    )
                } ?: listOf(resolve(base, o.getString("url")).let { u ->
                    ReleaseAsset(
                        name = o.optString("fileName").ifBlank { u.substringAfterLast('/').substringBefore('?') },
                        url = u,
                        size = o.optLong("size", -1),
                        sha256 = o.optString("sha256").takeIf { it.isNotBlank() }?.lowercase(),
                    )
                })
                ReleaseInfo(
                    tag = version,
                    title = o.optString("title").ifBlank { version },
                    notes = o.optString("notes"),
                    pageUrl = o.optString("pageUrl"),
                    publishedAt = o.optString("publishedAt"),
                    prerelease = if (o.has("prerelease")) o.optBoolean("prerelease") else looksPrerelease(version),
                    assets = assets,
                )
            }
        }

        private fun resolve(base: String, url: String) = java.net.URL(java.net.URL(base), url).toString()
    }
}

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
