package io.github.adamstottdev.updater

import org.json.JSONArray
import org.json.JSONObject

/** A release that has an APK the app can update to. */
data class Release(
    val tag: String,
    /** The version this release installs, taken from the tag. */
    val version: String,
    val title: String,
    /** Release notes as plain text, ready to show on a TV. */
    val notes: String,
    val pageUrl: String,
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
    val publishedAt: String,
    val prerelease: Boolean,
) {
    internal fun toJson(): JSONObject = JSONObject()
        .put("tag", tag).put("version", version).put("title", title).put("notes", notes)
        .put("pageUrl", pageUrl).put("apkName", apkName).put("apkUrl", apkUrl)
        .put("apkSize", apkSize).put("publishedAt", publishedAt).put("prerelease", prerelease)

    internal companion object {
        fun fromJson(o: JSONObject) = Release(
            tag = o.getString("tag"),
            version = o.getString("version"),
            title = o.optString("title"),
            notes = o.optString("notes"),
            pageUrl = o.optString("pageUrl"),
            apkName = o.getString("apkName"),
            apkUrl = o.getString("apkUrl"),
            apkSize = o.optLong("apkSize", -1),
            publishedAt = o.optString("publishedAt"),
            prerelease = o.optBoolean("prerelease"),
        )

        /**
         * The newest usable release in a GitHub "list releases" response: not a draft,
         * pre-releases only if [includePrereleases], and with an asset matching [assetPattern].
         */
        fun newestFrom(json: String, assetPattern: Regex, includePrereleases: Boolean): Release? {
            val list = JSONArray(json)
            var best: Release? = null
            for (i in 0 until list.length()) {
                val r = fromGitHub(list.getJSONObject(i), assetPattern) ?: continue
                if (r.prerelease && !includePrereleases) continue
                if (best == null || Version.isNewer(r.version, best.version)) best = r
            }
            return best
        }

        /** One release object from the GitHub API, or null if it's a draft or has no matching APK. */
        fun fromGitHub(o: JSONObject, assetPattern: Regex): Release? {
            if (o.optBoolean("draft")) return null
            val assets = o.optJSONArray("assets") ?: return null
            var asset: JSONObject? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (assetPattern.matches(a.optString("name"))) { asset = a; break }
            }
            asset ?: return null
            val tag = o.getString("tag_name")
            return Release(
                tag = tag,
                version = Version.clean(tag),
                title = o.optString("name").ifBlank { tag },
                notes = plainNotes(o.optString("body")),
                pageUrl = o.optString("html_url"),
                apkName = asset.getString("name"),
                apkUrl = asset.getString("browser_download_url"),
                apkSize = asset.optLong("size", -1),
                publishedAt = o.optString("published_at"),
                prerelease = o.optBoolean("prerelease"),
            )
        }

        /**
         * Turns GitHub release notes (Markdown) into short plain text: no headings marks,
         * bold, links, "by @someone in <url>" credits or "Full Changelog" lines.
         */
        fun plainNotes(markdown: String): String = markdown
            .replace("\r\n", "\n")
            .lines()
            .filterNot { it.contains("Full Changelog", ignoreCase = true) }
            .filterNot { it.trim().startsWith("<!--") }
            .map { line ->
                line
                    .replace(Regex("""^\s*#{1,6}\s*"""), "")
                    .replace(Regex("""^(\s*)[*-]\s+"""), "$1• ")
                    .replace(Regex("""\s+by @[\w-]+ in https?://\S+"""), "")
                    .replace(Regex("""\s+in https?://github\.com/\S+/pull/\d+"""), "")
                    .replace(Regex("""!?\[([^\]]*)]\([^)]*\)"""), "$1")
                    .replace("**", "")
                    .replace("__", "")
                    .replace("`", "")
                    .trimEnd()
            }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }
}
