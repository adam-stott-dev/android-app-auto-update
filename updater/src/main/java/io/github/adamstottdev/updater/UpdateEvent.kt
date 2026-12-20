package io.github.adamstottdev.updater

/**
 * Something the updater did, for logging or analytics. Set [AppUpdater.eventListener] to
 * receive them. Events may arrive on a background thread.
 */
sealed class UpdateEvent {
    /** A check started; [manual] when the user asked for it. */
    data class CheckStarted(val manual: Boolean) : UpdateEvent()

    /** A check finished; [available] is the newer release, or null if the app is up to date. */
    data class CheckFinished(val manual: Boolean, val available: Release?) : UpdateEvent()

    data class CheckFailed(val manual: Boolean, val message: String) : UpdateEvent()

    /** The user was told about [release]. */
    data class UpdateOffered(val release: Release, val how: OfferKind) : UpdateEvent()

    data class UpdateSkipped(val release: Release) : UpdateEvent()
    data class DownloadStarted(val release: Release, val background: Boolean) : UpdateEvent()
    data class DownloadFinished(val release: Release, val background: Boolean, val checksumVerified: Boolean) : UpdateEvent()
    data class DownloadFailed(val release: Release, val background: Boolean, val message: String) : UpdateEvent()

    /** The APK went to Android's installer. */
    data class InstallStarted(val release: Release) : UpdateEvent()

    /** The user said no on Android's install screen. */
    data class InstallCancelled(val release: Release?) : UpdateEvent()

    data class InstallFailed(val release: Release?, val message: String) : UpdateEvent()

    /** The app is running a newer version than last time, reported once after [AppUpdater.init]. */
    data class UpdateInstalled(val fromVersion: String, val toVersion: String) : UpdateEvent()
}

/** How an update was offered. */
enum class OfferKind { BANNER, SCREEN, OPENED_APP }

/** Receives [UpdateEvent]s. */
fun interface UpdateEventListener {
    fun onEvent(event: UpdateEvent)
}
