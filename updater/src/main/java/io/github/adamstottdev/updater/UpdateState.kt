package io.github.adamstottdev.updater

/** Where an update is up to, as shown on the update screen. */
sealed class UpdateState {
    object Idle : UpdateState()
    object Checking : UpdateState()
    data class UpToDate(val installedVersion: String) : UpdateState()
    data class Available(val release: Release, val installedVersion: String) : UpdateState()
    data class Downloading(val release: Release, val done: Long, val total: Long) : UpdateState()
    data class NeedsPermission(val release: Release) : UpdateState()
    data class Installing(val release: Release) : UpdateState()
    data class Failed(val message: String, val release: Release?) : UpdateState()
}
