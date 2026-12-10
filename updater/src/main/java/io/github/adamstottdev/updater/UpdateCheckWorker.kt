package io.github.adamstottdev.updater

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

/** The periodic background check, scheduled by [AppUpdater.init]. */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        // The app's Application.onCreate has run AppUpdater.init() by now.
        AppUpdater.backgroundCheck(applicationContext)
        return Result.success()
    }
}
