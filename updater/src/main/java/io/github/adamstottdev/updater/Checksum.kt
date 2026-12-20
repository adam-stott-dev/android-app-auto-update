package io.github.adamstottdev.updater

import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** SHA-256 checks of downloaded files. */
internal object Checksum {
    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Finds the hash for [fileName] in a checksum file: either just the hash, or lines in the
     * `sha256sum` format ("<hash>  <name>" or "<hash> *<name>").
     */
    fun parse(text: String, fileName: String): String? {
        val hex = Regex("^[0-9a-fA-F]{64}$")
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        for (line in lines) {
            val parts = line.split(Regex("\\s+"), limit = 2)
            if (parts.size == 2 && hex.matches(parts[0]) && parts[1].trimStart('*').substringAfterLast('/') == fileName) {
                return parts[0].lowercase()
            }
            // BSD style: SHA256 (name) = hash
            Regex("""^SHA256 \((.+)\) = ([0-9a-fA-F]{64})$""").find(line)?.let { m ->
                if (m.groupValues[1].substringAfterLast('/') == fileName) return m.groupValues[2].lowercase()
            }
        }
        // A file holding just the hash (and nothing naming another file).
        return lines.singleOrNull()?.takeIf { hex.matches(it) }?.lowercase()
    }

    /**
     * Checks [apk] against the hash published for [release]. Returns true if it matched,
     * false if no hash was published. Throws if it doesn't match, or none was published and
     * [required].
     */
    @Throws(IOException::class)
    fun verify(http: Http, release: Release, apk: File, required: Boolean): Boolean {
        val expected = release.sha256 ?: release.checksumUrl?.let { parse(http.getText(it), release.apkName) }
        if (expected == null) {
            if (required) throw IOException("This release has no SHA-256 checksum, so it can't be checked")
            return false
        }
        if (sha256(apk) != expected.lowercase()) {
            throw IOException("The download doesn't match its published checksum")
        }
        return true
    }
}
