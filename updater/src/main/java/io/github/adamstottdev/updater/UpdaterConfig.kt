package io.github.adamstottdev.updater

import java.util.concurrent.TimeUnit

/**
 * Where updates come from and how the updater behaves.
 *
 * @param owner GitHub user or organisation that owns the repository.
 * @param repo Repository whose releases hold the APK.
 * @param assetPattern Picks the APK among a release's files. The first match wins.
 * @param includePrereleases Also offer releases marked as pre-release.
 * @param checkIntervalHours How often the background check runs while automatic checks are on.
 * @param autoCheckByDefault Whether automatic checks are on before the user changes the setting.
 * @param downloadInBackground Download a new version as soon as it is found, so installing is instant.
 * @param backgroundPrompt How to tell the user about an update found while the app isn't open.
 * @param githubToken Optional token, only for private repositories or heavy use. Never ship a
 *   token in a public app.
 */
data class UpdaterConfig(
    val owner: String,
    val repo: String,
    val assetPattern: Regex = Regex("""(?i).*\.apk$"""),
    val includePrereleases: Boolean = false,
    val checkIntervalHours: Long = 24,
    val autoCheckByDefault: Boolean = true,
    val downloadInBackground: Boolean = true,
    val backgroundPrompt: BackgroundPrompt = BackgroundPrompt.BANNER,
    val githubToken: String? = null,
) {
    init {
        require(owner.isNotBlank() && repo.isNotBlank()) { "owner and repo are required" }
        require(checkIntervalHours >= 1) { "checkIntervalHours must be at least 1" }
    }

    internal val checkIntervalMs get() = TimeUnit.HOURS.toMillis(checkIntervalHours)
}

/** How an update found in the background is announced. Opening the app always shows it. */
enum class BackgroundPrompt {
    /** Say nothing until the app is opened. */
    NONE,

    /**
     * A short message at the top of the screen that doesn't take focus from what's playing.
     * Needs "display over other apps"; falls back to a toast without it.
     */
    BANNER,

    /** Open the update screen straight away. Needs "display over other apps" on Android 10 and later. */
    SCREEN,
}

/**
 * Asked before the updater shows anything on screen. Return false while the app is showing
 * something more important; the update is offered again later.
 */
fun interface PromptGate {
    fun canPrompt(): Boolean
}
