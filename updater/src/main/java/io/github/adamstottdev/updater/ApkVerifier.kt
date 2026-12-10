package io.github.adamstottdev.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Checks a downloaded APK before it goes to the installer: it must be this app, a newer
 * build, and signed with the same key. Android would refuse the last two anyway, but this
 * gives a clear message and never shows the user an install screen that can't work.
 */
internal object ApkVerifier {
    @Throws(IOException::class)
    fun verify(context: Context, apk: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(apk.path, flags)
            ?: throw IOException("The download isn't a valid app")
        val installed = pm.getPackageInfo(context.packageName, flags)

        if (archive.packageName != context.packageName) {
            throw IOException("The download is a different app (${archive.packageName})")
        }
        if (versionCode(archive) <= versionCode(installed)) {
            throw IOException("The download isn't newer than the installed version")
        }
        val theirs = signers(archive)
        val ours = signers(installed)
        if (theirs.isEmpty() || theirs.intersect(ours).isEmpty()) {
            throw IOException("The download is signed with a different key, so Android won't install it over this app")
        }
    }

    @Suppress("DEPRECATION")
    private fun versionCode(p: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun signers(p: PackageInfo): Set<String> {
        val sigs: Array<Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            val info = p.signingInfo ?: return emptySet()
            if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
        } else p.signatures
        return sigs.orEmpty().map { sha256(it.toByteArray()) }.toSet()
    }

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
