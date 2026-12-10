package io.github.adamstottdev.updater

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Keeps an app up to date from its GitHub releases.
 *
 * Call [init] from `Application.onCreate`. After that the updater checks in the background
 * (daily by default), downloads a new version, and offers it on a remote-friendly screen.
 * Installing always goes through Android's own installer.
 */
object AppUpdater {
    private const val TAG = "AppUpdater"
    private const val WORK_NAME = "app-updater-check"
    /** Don't repeat the background message for the same version more often than this. */
    private const val ANNOUNCE_EVERY_MS = 20 * 60 * 60 * 1000L

    @Volatile
    private var configOrNull: UpdaterConfig? = null
    internal val config: UpdaterConfig
        get() = configOrNull ?: error("Call AppUpdater.init() in Application.onCreate first")

    /** Asked before anything is shown on screen. Set it to hold prompts back while something more important is showing. */
    @Volatile
    var promptGate: PromptGate = PromptGate { true }

    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "app-updater").apply { isDaemon = true } }
    private val downloadLock = Any()
    private val listeners = CopyOnWriteArrayList<(UpdateState) -> Unit>()
    @Volatile
    private var cancelDownload = false

    /** The current state of the update screen's work. */
    @Volatile
    var state: UpdateState = UpdateState.Idle
        private set

    // ---- Setup -----------------------------------------------------------------------------

    /** Sets up the updater and schedules (or cancels) the background check to match the user's setting. */
    fun init(context: Context, config: UpdaterConfig) {
        val app = context.applicationContext
        configOrNull = config
        schedule(app)
        // Once the new version is installed, its download isn't needed any more.
        val store = UpdateStore(app)
        val latest = store.latest
        if (latest == null || !Version.isNewer(latest.version, installedVersion(app))) store.cleanDownloads()
    }

    fun isAutoCheckEnabled(context: Context) = UpdateStore(context).autoCheck(config.autoCheckByDefault)

    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        UpdateStore(context).setAutoCheck(enabled)
        schedule(context.applicationContext)
    }

    /** When the last successful check finished, or 0 if never. */
    fun lastCheckTime(context: Context) = UpdateStore(context).lastCheckAt

    /** Why the last check failed, or null if it worked. */
    fun lastError(context: Context) = UpdateStore(context).lastError

    /** The newer release found by the last check, or null if the app is up to date. */
    fun availableUpdate(context: Context): Release? =
        UpdateStore(context).latest?.takeIf { Version.isNewer(it.version, installedVersion(context)) }

    /** Whether the user has allowed this app to install updates. */
    fun canInstall(context: Context) = ApkInstaller.canInstall(context)

    /**
     * Opens Android's screen where the user allows this app to install updates.
     * Returns false if the device has none (common on Android TV); use [adbGrantCommand] then.
     */
    fun openInstallPermissionScreen(context: Context) = ApkInstaller.openInstallPermissionScreen(context)

    /** The adb command that allows installs, for TVs without a settings screen for it. */
    fun adbGrantCommand(context: Context) = ApkInstaller.adbGrantCommand(context)

    fun installedVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
    } catch (e: Exception) {
        "0"
    }

    private fun schedule(app: Context) {
        val wm = WorkManager.getInstance(app)
        if (!isAutoCheckEnabled(app)) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val hours = config.checkIntervalHours
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(hours, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(15, TimeUnit.MINUTES) // not while the app is starting up
            .build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    // ---- Showing the update screen -----------------------------------------------------------

    /** Opens the update screen and checks straight away (for a "Check for updates" button). */
    fun checkNow(context: Context) {
        context.startActivity(UpdateActivity.intent(context, check = true))
    }

    /**
     * Shows the update screen if a newer version is known and the user hasn't skipped it.
     * Call from the main screen's onResume. Returns true if the screen was opened.
     */
    fun showIfAvailable(activity: Activity): Boolean {
        val release = availableUpdate(activity) ?: return false
        val store = UpdateStore(activity)
        if (store.skippedVersion == release.version) return false
        if (!promptGate.canPrompt()) return false
        if (state is UpdateState.Downloading || state is UpdateState.Installing) return false
        if (UpdateActivity.isVisible) return false
        // Once per app start is enough; "Later" means later.
        if (shownThisRun == release.version) return false
        shownThisRun = release.version
        activity.startActivity(UpdateActivity.intent(activity, check = false))
        return true
    }

    @Volatile
    private var shownThisRun: String? = null

    /** Removes the background message, for example when something more important comes on screen. */
    fun dismissPrompts() {
        main.post { UpdateBanner.hide() }
    }

    fun addListener(listener: (UpdateState) -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: (UpdateState) -> Unit) {
        listeners -= listener
    }

    private fun setState(s: UpdateState) {
        state = s
        main.post { listeners.forEach { it(s) } }
    }

    // ---- Checking ----------------------------------------------------------------------------

    /** Asks GitHub for the newest release. Blocking. Returns it, or null if there are no usable releases. */
    @Throws(IOException::class)
    internal fun fetchLatest(context: Context): Release? {
        val store = UpdateStore(context)
        val client = GitHubReleases(config, userAgent(context))
        // Re-use the saved answer only if we still have one to re-use.
        val etag = if (store.latest != null) store.etag else null
        return try {
            when (val r = client.fetch(etag)) {
                is GitHubReleases.Result.NotModified -> store.latest
                is GitHubReleases.Result.Found -> {
                    store.latest = r.release
                    store.etag = r.etag
                    r.release
                }
            }.also {
                store.lastCheckAt = System.currentTimeMillis()
                store.lastError = null
            }
        } catch (e: IOException) {
            store.lastError = e.message ?: "Couldn't reach GitHub"
            throw e
        }
    }

    /** Called by the update screen. */
    internal fun checkInteractive(context: Context) {
        val app = context.applicationContext
        if (state is UpdateState.Downloading || state is UpdateState.Installing) {
            setState(state) // tell the screen where things are
            return
        }
        setState(UpdateState.Checking)
        executor.execute {
            try {
                val release = fetchLatest(app)
                val installed = installedVersion(app)
                setState(
                    if (release != null && Version.isNewer(release.version, installed)) UpdateState.Available(release, installed)
                    else UpdateState.UpToDate(installed)
                )
            } catch (e: IOException) {
                setState(UpdateState.Failed(e.message ?: "Couldn't check for updates", null))
            }
        }
    }

    /** Shows the newest known release on the update screen without checking again. */
    internal fun showKnown(context: Context) {
        if (state is UpdateState.Downloading || state is UpdateState.Installing) {
            setState(state)
            return
        }
        val release = availableUpdate(context)
        if (release == null) checkInteractive(context)
        else setState(UpdateState.Available(release, installedVersion(context)))
    }

    /** The daily background check. Blocking; runs on WorkManager's thread. */
    internal fun backgroundCheck(context: Context) {
        val app = context.applicationContext
        if (!isAutoCheckEnabled(app)) return
        val release = try {
            fetchLatest(app)
        } catch (e: IOException) {
            Log.i(TAG, "Update check failed: ${e.message}")
            return
        } ?: return
        val store = UpdateStore(app)
        if (!Version.isNewer(release.version, installedVersion(app))) return
        if (store.skippedVersion == release.version) return
        Log.i(TAG, "Version ${release.version} is available")
        if (config.downloadInBackground && canInstall(app)) {
            try {
                downloadAndVerify(app, release, null)
            } catch (e: IOException) {
                Log.i(TAG, "Background download failed: ${e.message}")
            }
        }
        main.post { announce(app, release) }
    }

    private fun announce(app: Context, release: Release) {
        val store = UpdateStore(app)
        val now = System.currentTimeMillis()
        if (store.announcedVersion == release.version && now - store.announcedAt < ANNOUNCE_EVERY_MS) return
        if (!(app.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive) return
        if (!promptGate.canPrompt() || UpdateActivity.isVisible) return
        when (config.backgroundPrompt) {
            BackgroundPrompt.NONE -> return
            BackgroundPrompt.BANNER -> UpdateBanner.show(app, app.getString(R.string.updater_banner, appName(app), release.version))
            BackgroundPrompt.SCREEN -> try {
                app.startActivity(UpdateActivity.intent(app, check = false))
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't open the update screen", e)
                return
            }
        }
        store.announcedVersion = release.version
        store.announcedAt = now
    }

    // ---- Downloading and installing ----------------------------------------------------------

    /** Called by the update screen's "Update now". */
    internal fun startUpdate(context: Context, release: Release) {
        val app = context.applicationContext
        if (!canInstall(app)) {
            setState(UpdateState.NeedsPermission(release))
            return
        }
        cancelDownload = false
        setState(UpdateState.Downloading(release, 0, release.apkSize))
        executor.execute {
            try {
                val apk = downloadAndVerify(app, release) { done, total ->
                    setState(UpdateState.Downloading(release, done, total))
                }
                setState(UpdateState.Installing(release))
                ApkInstaller.install(app, apk)
            } catch (e: Exception) {
                if (cancelDownload) setState(UpdateState.Available(release, installedVersion(app)))
                else setState(UpdateState.Failed(e.message ?: "The update failed", release))
            }
        }
    }

    internal fun cancel() {
        cancelDownload = true
    }

    internal fun skip(context: Context, release: Release) {
        UpdateStore(context).skippedVersion = release.version
        setState(UpdateState.Idle)
    }

    internal fun later() {
        if (state !is UpdateState.Downloading && state !is UpdateState.Installing) setState(UpdateState.Idle)
    }


    @Throws(IOException::class)
    private fun downloadAndVerify(app: Context, release: Release, progress: ApkDownloader.Progress?): File =
        synchronized(downloadLock) {
            val store = UpdateStore(app)
            val target = store.apkFile(release)
            store.cleanDownloads(keep = target)
            val apk = ApkDownloader(userAgent(app)).download(release, target, progress) { cancelDownload }
            try {
                ApkVerifier.verify(app, apk)
            } catch (e: IOException) {
                apk.delete()
                throw e
            }
            apk
        }

    internal fun installWaitingForUser() {
        // Android's own screen is up; nothing to do until it answers.
    }

    internal fun installFinished(context: Context, success: Boolean, message: String?, cancelled: Boolean = false) {
        val release = (state as? UpdateState.Installing)?.release ?: availableUpdate(context)
        when {
            success -> setState(UpdateState.Idle)
            cancelled && release != null -> setState(UpdateState.Available(release, installedVersion(context)))
            else -> setState(UpdateState.Failed(message ?: context.getString(R.string.updater_install_failed), release))
        }
    }

    private fun appName(context: Context): String =
        context.applicationInfo.loadLabel(context.packageManager).toString()

    private fun userAgent(context: Context) =
        "${context.packageName}/${installedVersion(context)} (Android ${Build.VERSION.RELEASE}) android-app-auto-update"
}
