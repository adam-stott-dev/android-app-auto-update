package io.github.adamstottdev.updater

/** One release as an [UpdateSource] reports it, before an APK is chosen. */
data class ReleaseInfo(
    /** The tag or version string, such as "v1.4.2". */
    val tag: String,
    val title: String = tag,
    /** Release notes, usually Markdown. */
    val notes: String = "",
    /** A web page about the release, if there is one. */
    val pageUrl: String = "",
    val publishedAt: String = "",
    val prerelease: Boolean = false,
    val assets: List<ReleaseAsset> = emptyList(),
) {
    /** The version this release installs, taken from the tag. */
    val version: String get() = Version.clean(tag)
}

/** A downloadable file of a release. */
data class ReleaseAsset(
    val name: String,
    val url: String,
    /** Size in bytes, or -1 if the source doesn't say. */
    val size: Long = -1,
    /** Lower-case hex SHA-256 of the file, if the source publishes one. */
    val sha256: String? = null,
)

/** What the device can install, used to choose between APKs. */
data class DeviceInfo(
    /** The device's CPU types, preferred first, as in `Build.SUPPORTED_ABIS`. */
    val supportedAbis: List<String>,
    /** True on Android TV and Google TV. */
    val isTv: Boolean,
)
