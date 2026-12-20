package io.github.adamstottdev.updater

/**
 * Where updates come from and how the updater behaves.
 *
 * @param source Where releases are listed: [GitHubSource], [GitLabSource], [GiteaSource],
 *   [JsonFeedSource] or your own [UpdateSource].
 * @param assetPattern Which of a release's files are APKs to consider.
 * @param assetSelector Picks one APK for this device among those that match [assetPattern].
 * @param includePrereleases Offer pre-releases until the user changes the beta setting.
 * @param checkIntervalHours How often the background check runs, until the user changes it.
 * @param reminderIntervalHours The least time between background messages about the same
 *   version, until the user changes it. 0 means no background messages: the update is only
 *   offered when the app is opened.
 * @param autoCheckByDefault Whether automatic checks are on before the user changes the setting.
 * @param downloadInBackground Download a new version as soon as it is found, so installing is instant.
 * @param backgroundPrompt How to tell the user about an update found while the app isn't open.
 * @param requireChecksum Refuse releases that don't publish a SHA-256 of the APK. Off by
 *   default; the signing key is always checked.
 */
class UpdaterConfig @JvmOverloads constructor(
    val source: UpdateSource,
    val assetPattern: Regex = Regex("""(?i).*\.apk$"""),
    val assetSelector: AssetSelector = AssetSelector.Default,
    val includePrereleases: Boolean = false,
    val checkIntervalHours: Long = 24,
    val reminderIntervalHours: Long = 24,
    val autoCheckByDefault: Boolean = true,
    val downloadInBackground: Boolean = true,
    val backgroundPrompt: BackgroundPrompt = BackgroundPrompt.BANNER,
    val requireChecksum: Boolean = false,
) {
    /** Releases of a GitHub repository. [githubToken] is only for private repositories; never ship one in a public app. */
    @JvmOverloads constructor(
        owner: String,
        repo: String,
        assetPattern: Regex = Regex("""(?i).*\.apk$"""),
        includePrereleases: Boolean = false,
        checkIntervalHours: Long = 24,
        reminderIntervalHours: Long = 24,
        autoCheckByDefault: Boolean = true,
        downloadInBackground: Boolean = true,
        backgroundPrompt: BackgroundPrompt = BackgroundPrompt.BANNER,
        githubToken: String? = null,
        assetSelector: AssetSelector = AssetSelector.Default,
        requireChecksum: Boolean = false,
    ) : this(
        source = GitHubSource(owner, repo, githubToken),
        assetPattern = assetPattern,
        assetSelector = assetSelector,
        includePrereleases = includePrereleases,
        checkIntervalHours = checkIntervalHours,
        reminderIntervalHours = reminderIntervalHours,
        autoCheckByDefault = autoCheckByDefault,
        downloadInBackground = downloadInBackground,
        backgroundPrompt = backgroundPrompt,
        requireChecksum = requireChecksum,
    )

    init {
        require(checkIntervalHours >= 1) { "checkIntervalHours must be at least 1" }
        require(reminderIntervalHours >= 0) { "reminderIntervalHours can't be negative" }
    }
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
