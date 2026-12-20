package io.github.adamstottdev.updater

import android.content.Context
import org.json.JSONObject
import java.io.File

/** What the updater remembers between runs, in its own preferences file. */
internal class UpdateStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("app_updater", Context.MODE_PRIVATE)

    fun autoCheck(default: Boolean) = prefs.getBoolean(KEY_AUTO, default)
    fun setAutoCheck(on: Boolean) = prefs.edit().putBoolean(KEY_AUTO, on).apply()

    fun checkHours(default: Long) = prefs.getLong(KEY_CHECK_HOURS, default)
    fun setCheckHours(h: Long) = prefs.edit().putLong(KEY_CHECK_HOURS, h).apply()
    fun reminderHours(default: Long) = prefs.getLong(KEY_REMINDER_HOURS, default)
    fun setReminderHours(h: Long) = prefs.edit().putLong(KEY_REMINDER_HOURS, h).apply()

    fun beta(default: Boolean) = prefs.getBoolean(KEY_BETA, default)
    fun setBeta(on: Boolean) = prefs.edit().putBoolean(KEY_BETA, on).apply()

    /** The source the cached answer came from. */
    var sourceKey: String?
        get() = prefs.getString(KEY_SOURCE, null)
        set(v) = prefs.edit().putString(KEY_SOURCE, v).apply()

    /** The app version seen on the last start, to notice when an update was installed. */
    var lastRunVersion: String?
        get() = prefs.getString(KEY_RUN_VERSION, null)
        set(v) = prefs.edit().putString(KEY_RUN_VERSION, v).apply()

    /** Forget the cached answer so the next check starts fresh. */
    fun clearCache() = prefs.edit().remove(KEY_ETAG).remove(KEY_LATEST).apply()

    var lastCheckAt: Long
        get() = prefs.getLong(KEY_LAST_CHECK, 0L)
        set(v) = prefs.edit().putLong(KEY_LAST_CHECK, v).apply()

    var lastError: String?
        get() = prefs.getString(KEY_LAST_ERROR, null)
        set(v) = prefs.edit().putString(KEY_LAST_ERROR, v).apply()

    var etag: String?
        get() = prefs.getString(KEY_ETAG, null)
        set(v) = prefs.edit().putString(KEY_ETAG, v).apply()

    /** The newest release seen, even if the app is already on it (used with [etag]). */
    var latest: Release?
        get() = prefs.getString(KEY_LATEST, null)?.let { runCatching { Release.fromJson(JSONObject(it)) }.getOrNull() }
        set(v) = prefs.edit().putString(KEY_LATEST, v?.toJson()?.toString()).apply()

    var skippedVersion: String?
        get() = prefs.getString(KEY_SKIPPED, null)
        set(v) = prefs.edit().putString(KEY_SKIPPED, v).apply()

    /** Version whose background message was last shown, so it isn't repeated too often. */
    var announcedVersion: String?
        get() = prefs.getString(KEY_ANNOUNCED, null)
        set(v) = prefs.edit().putString(KEY_ANNOUNCED, v).apply()

    var announcedAt: Long
        get() = prefs.getLong(KEY_ANNOUNCED_AT, 0L)
        set(v) = prefs.edit().putLong(KEY_ANNOUNCED_AT, v).apply()

    /** Where downloads go. Inside the app's cache, so Android may clear it when space is short. */
    val downloadDir: File get() = File(app.cacheDir, "updates").apply { mkdirs() }

    fun apkFile(release: Release) = File(downloadDir, "${safe(release.version)}.apk")

    /** Deletes downloads other than [keep] (and its part-finished download). */
    fun cleanDownloads(keep: File? = null) {
        downloadDir.listFiles()?.forEach {
            if (keep == null || (it != keep && it.path != keep.path + ".part")) it.delete()
        }
    }

    private fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private companion object {
        const val KEY_AUTO = "auto_check"
        const val KEY_BETA = "beta"
        const val KEY_CHECK_HOURS = "check_hours"
        const val KEY_REMINDER_HOURS = "reminder_hours"
        const val KEY_SOURCE = "source"
        const val KEY_RUN_VERSION = "last_run_version"
        const val KEY_LAST_CHECK = "last_check_at"
        const val KEY_LAST_ERROR = "last_error"
        const val KEY_ETAG = "etag"
        const val KEY_LATEST = "latest"
        const val KEY_SKIPPED = "skipped_version"
        const val KEY_ANNOUNCED = "announced_version"
        const val KEY_ANNOUNCED_AT = "announced_at"
    }
}
