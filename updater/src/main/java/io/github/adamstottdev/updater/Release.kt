package io.github.adamstottdev.updater

import org.json.JSONObject

/** A release, with the APK chosen for this device. */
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
    /** SHA-256 of the APK published with the release, if any. */
    val sha256: String? = null,
    /** A checksum file published alongside the APK, used when [sha256] isn't known. */
    val checksumUrl: String? = null,
) {
    internal fun toJson(): JSONObject = JSONObject()
        .put("tag", tag).put("version", version).put("title", title).put("notes", notes)
        .put("pageUrl", pageUrl).put("apkName", apkName).put("apkUrl", apkUrl)
        .put("apkSize", apkSize).put("publishedAt", publishedAt).put("prerelease", prerelease)
        .put("sha256", sha256).put("checksumUrl", checksumUrl)

    internal companion object {
        private val checksumNames = listOf("sha256sums", "sha256sums.txt", "checksums.txt", "checksums.sha256", "sha256.txt")
        private val checksumSuffixes = listOf(".sha256", ".sha256sum", ".sha256.txt")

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
            sha256 = o.optString("sha256").takeIf { it.isNotBlank() && it != "null" },
            checksumUrl = o.optString("checksumUrl").takeIf { it.isNotBlank() && it != "null" },
        )

        /**
         * The newest release that has an APK for this device: pre-releases only if
         * [includePrereleases], files matching [assetPattern], chosen by [selector].
         */
        fun newest(
            releases: List<ReleaseInfo>,
            assetPattern: Regex,
            selector: AssetSelector,
            device: DeviceInfo,
            includePrereleases: Boolean,
        ): Release? {
            var best: Release? = null
            for (info in releases) {
                if (info.prerelease && !includePrereleases) continue
                val r = from(info, assetPattern, selector, device) ?: continue
                if (best == null || Version.isNewer(r.version, best.version)) best = r
            }
            return best
        }

        fun from(info: ReleaseInfo, assetPattern: Regex, selector: AssetSelector, device: DeviceInfo): Release? {
            val candidates = info.assets.filter { assetPattern.matches(it.name) && !isChecksumFile(it.name) }
            val apk = selector.select(info, candidates, device) ?: return null
            val checksumFile = if (apk.sha256 != null) null else info.assets.firstOrNull { a ->
                val n = a.name.lowercase()
                checksumSuffixes.any { n == apk.name.lowercase() + it }
            } ?: info.assets.firstOrNull { it.name.lowercase() in checksumNames }
            return Release(
                tag = info.tag,
                version = info.version,
                title = info.title.ifBlank { info.tag },
                notes = plainNotes(info.notes),
                pageUrl = info.pageUrl,
                apkName = apk.name,
                apkUrl = apk.url,
                apkSize = apk.size,
                publishedAt = info.publishedAt,
                prerelease = info.prerelease,
                sha256 = apk.sha256,
                checksumUrl = checksumFile?.url,
            )
        }

        private fun isChecksumFile(name: String): Boolean {
            val n = name.lowercase()
            return n in checksumNames || checksumSuffixes.any { n.endsWith(it) }
        }

        /**
         * Turns release notes (Markdown) into short plain text: no heading marks, bold, links,
         * "by @someone in <url>" credits or "Full Changelog" lines.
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
