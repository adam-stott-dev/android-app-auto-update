package io.github.adamstottdev.updater

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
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
 * Keeps an app up to date from its releases.
 *
 * Call [init] from `Application.onCreate`. After that the updater checks in the background
 * (daily by default), downloads a new version, and offers it on a remote-friendly screen.
 * Installing always goes through Android's own installer.
 */
object AppUpdater {
    private const val TAG = "AppUpdater"
    private const val WORK_NAME = "app-updater-check"
    /** Checks don't run exactly on time, so a reminder may come this much early. */
    private const val REMINDER_SLACK = 0.8

    @Volatile
    private var configOrNull: UpdaterConfig? = null
    internal val config: UpdaterConfig
        get() = configOrNull ?: error("Call AppUpdater.init() in Application.onCreate first")

    /** Asked before anything is shown on screen. Set it to hold prompts back while something more important is showing. */
    @Volatile
    var promptGate: PromptGate = PromptGate { true }

    /** Receives [UpdateEvent]s for logging or analytics. May be called on a background thread. */
    @Volatile
    var eventListener: UpdateEventListener? = null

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
        val store = UpdateStore(app)
        if (store.sourceKey != config.source.key) {
            store.clearCache()
            store.sourceKey = config.source.key
        }
        schedule(app)
        val installed = installedVersion(app)
        // Once the new version is installed, its download isn't needed any more.
        val latest = store.latest
        if (latest == null || !Version.isNewer(latest.version, installed)) store.cleanDownloads()
        val previous = store.lastRunVersion
        store.lastRunVersion = installed
        if (previous != null && Version.isNewer(installed, previous)) {
            // Posted so a listener set right after init() still hears it.
            main.post { emit(UpdateEvent.UpdateInstalled(previous, installed)) }
        }
    }

    fun isAutoCheckEnabled(context: Context) = UpdateStore(context).autoCheck(config.autoCheckByDefault)

    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        UpdateStore(context).setAutoCheck(enabled)
        schedule(context.applicationContext)
    }

    /** Hours between background checks for this user. Starts as the config's checkIntervalHours. */
    fun checkIntervalHours(context: Context) = UpdateStore(context).checkHours(config.checkIntervalHours)

    /** Changes how often the background check runs (at most hourly). */
    fun setCheckIntervalHours(context: Context, hours: Long) {
        require(hours >= 1) { "hours must be at least 1" }
        UpdateStore(context).setCheckHours(hours)
        schedule(context.applicationContext)
    }

    /**
     * Least hours between background messages about the same version, for this user. 0 means
     * none: the update is only offered when the app is opened. Starts as the config's
     * reminderIntervalHours.
     */
    fun reminderIntervalHours(context: Context) = UpdateStore(context).reminderHours(config.reminderIntervalHours)

    fun setReminderIntervalHours(context: Context, hours: Long) {
        require(hours >= 0) { "hours can't be negative" }
        UpdateStore(context).setReminderHours(hours)
    }

    /** Whether the user gets pre-releases (a beta channel). Starts as the config's includePrereleases. */
    fun isBetaEnabled(context: Context) = UpdateStore(context).beta(config.includePrereleases)

    /** Turns pre-releases on or off for this user. Takes effect at the next check. */
    fun setBetaEnabled(context: Context, enabled: Boolean) {
        val store = UpdateStore(context)
        if (store.beta(config.includePrereleases) == enabled) return
        store.setBeta(enabled)
        store.clearCache()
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

    /** This device's CPU types and whether it's a TV, as used to choose an APK. */
    fun deviceInfo(context: Context): DeviceInfo {
        val ui = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val tv = ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        return DeviceInfo(Build.SUPPORTED_ABIS.toList(), tv)
    }

    private fun schedule(app: Context) {
        val wm = WorkManager.getInstance(app)
        if (!isAutoCheckEnabled(app)) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(checkIntervalHours(app), TimeUnit.HOURS)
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
        emit(UpdateEvent.UpdateOffered(release, OfferKind.OPENED_APP))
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

    private fun emit(event: UpdateEvent) {
        try {
            eventListener?.onEvent(event)
        } catch (e: Exception) {
            Log.w(TAG, "Event listener failed", e)
        }
    }

    // ---- Checking ----------------------------------------------------------------------------

    /** Asks the source for the newest release. Blocking. Returns it, or null if there are no usable releases. */
    @Throws(IOException::class)
    internal fun fetchLatest(context: Context): Release? {
        val store = UpdateStore(context)
        // Re-use the saved answer only if we still have one to re-use.
        val etag = if (store.latest != null) store.etag else null
        return try {
            when (val r = config.source.fetch(http(context), etag)) {
                is UpdateSource.Fetched.NotModified -> store.latest
                is UpdateSource.Fetched.Releases -> {
                    val release = Release.newest(
                        r.releases, config.assetPattern, config.assetSelector, deviceInfo(context), isBetaEnabled(context),
                    )
                    store.latest = release
                    store.etag = r.etag
                    release
                }
            }.also {
                store.lastCheckAt = System.currentTimeMillis()
                store.lastError = null
            }
        } catch (e: IOException) {
            store.lastError = e.message ?: "Couldn't reach the update server"
            throw e
        } catch (e: org.json.JSONException) {
            store.lastError = "The update server sent something unexpected"
            throw IOException(store.lastError, e)
        }
    }

    /** Fetches and reports events; returns the newer release or null. */
    @Throws(IOException::class)
    private fun check(app: Context, manual: Boolean): Release? {
        emit(UpdateEvent.CheckStarted(manual))
        try {
            val release = fetchLatest(app)?.takeIf { Version.isNewer(it.version, installedVersion(app)) }
            emit(UpdateEvent.CheckFinished(manual, release))
            return release
        } catch (e: IOException) {
            emit(UpdateEvent.CheckFailed(manual, e.message ?: "Check failed"))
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
                val release = check(app, manual = true)
                val installed = installedVersion(app)
                setState(if (release != null) UpdateState.Available(release, installed) else UpdateState.UpToDate(installed))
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

    /** The periodic background check. Blocking; runs on WorkManager's thread. */
    internal fun backgroundCheck(context: Context) {
        val app = context.applicationContext
        if (!isAutoCheckEnabled(app)) return
        val release = try {
            check(app, manual = false)
        } catch (e: IOException) {
            Log.i(TAG, "Update check failed: ${e.message}")
            return
        } ?: return
        val store = UpdateStore(app)
        if (store.skippedVersion == release.version) return
        Log.i(TAG, "Version ${release.version} is available")
        if (config.downloadInBackground && canInstall(app)) {
            try {
                downloadAndVerify(app, release, background = true, progress = null)
            } catch (e: IOException) {
                Log.i(TAG, "Background download failed: ${e.message}")
            }
        }
        main.post { announce(app, release) }
    }

    private fun announce(app: Context, release: Release) {
        val store = UpdateStore(app)
        val now = System.currentTimeMillis()
        val reminderHours = reminderIntervalHours(app)
        if (reminderHours == 0L) return
        val gapMs = (reminderHours * 3_600_000L * REMINDER_SLACK).toLong()
        if (store.announcedVersion == release.version && now - store.announcedAt < gapMs) return
        if (!(app.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive) return
        if (!promptGate.canPrompt() || UpdateActivity.isVisible) return
        when (config.backgroundPrompt) {
            BackgroundPrompt.NONE -> return
            BackgroundPrompt.BANNER -> {
                UpdateBanner.show(app, app.getString(R.string.updater_banner, appName(app), release.version))
                emit(UpdateEvent.UpdateOffered(release, OfferKind.BANNER))
            }
            BackgroundPrompt.SCREEN -> try {
                app.startActivity(UpdateActivity.intent(app, check = false))
                emit(UpdateEvent.UpdateOffered(release, OfferKind.SCREEN))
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
            val apk = try {
                downloadAndVerify(app, release, background = false) { done, total ->
                    setState(UpdateState.Downloading(release, done, total))
                }
            } catch (e: Exception) {
                if (cancelDownload) setState(UpdateState.Available(release, installedVersion(app)))
                else setState(UpdateState.Failed(e.message ?: "The download failed", release))
                return@execute
            }
            try {
                setState(UpdateState.Installing(release))
                emit(UpdateEvent.InstallStarted(release))
                ApkInstaller.install(app, apk)
            } catch (e: Exception) {
                val msg = e.message ?: "The update failed"
                emit(UpdateEvent.InstallFailed(release, msg))
                setState(UpdateState.Failed(msg, release))
            }
        }
    }

    internal fun cancel() {
        cancelDownload = true
    }

    internal fun skip(context: Context, release: Release) {
        UpdateStore(context).skippedVersion = release.version
        emit(UpdateEvent.UpdateSkipped(release))
        setState(UpdateState.Idle)
    }

    internal fun later() {
        if (state !is UpdateState.Downloading && state !is UpdateState.Installing) setState(UpdateState.Idle)
    }

    @Throws(IOException::class)
    private fun downloadAndVerify(
        app: Context,
        release: Release,
        background: Boolean,
        progress: ApkDownloader.Progress?,
    ): File = synchronized(downloadLock) {
        val store = UpdateStore(app)
        val target = store.apkFile(release)
        store.cleanDownloads(keep = target)
        emit(UpdateEvent.DownloadStarted(release, background))
        try {
            val apk = ApkDownloader(userAgent(app)).download(release, target, progress) { cancelDownload }
            val checked = try {
                val ok = Checksum.verify(http(app), release, apk, config.requireChecksum)
                ApkVerifier.verify(app, apk)
                ok
            } catch (e: IOException) {
                apk.delete()
                throw e
            }
            emit(UpdateEvent.DownloadFinished(release, background, checked))
            apk
        } catch (e: IOException) {
            emit(UpdateEvent.DownloadFailed(release, background, e.message ?: "Download failed"))
            throw e
        }
    }

    internal fun installWaitingForUser() {
        // Android's own screen is up; nothing to do until it answers.
    }

    internal fun installFinished(context: Context, success: Boolean, message: String?, cancelled: Boolean = false) {
        val release = (state as? UpdateState.Installing)?.release ?: availableUpdate(context)
        when {
            success -> setState(UpdateState.Idle)
            cancelled -> {
                emit(UpdateEvent.InstallCancelled(release))
                if (release != null) setState(UpdateState.Available(release, installedVersion(context)))
                else setState(UpdateState.Idle)
            }
            else -> {
                val msg = message ?: context.getString(R.string.updater_install_failed)
                emit(UpdateEvent.InstallFailed(release, msg))
                setState(UpdateState.Failed(msg, release))
            }
        }
    }

    private fun appName(context: Context): String =
        context.applicationInfo.loadLabel(context.packageManager).toString()

    private fun http(context: Context) = Http(userAgent(context))

    private fun userAgent(context: Context) =
        "${context.packageName}/${installedVersion(context)} (Android ${Build.VERSION.RELEASE}) android-app-auto-update"
}
