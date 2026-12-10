package io.github.adamstottdev.updater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log

/** Receives the installer's answer: show its confirmation screen, or report the outcome. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                if (confirm == null) {
                    AppUpdater.installFinished(context, false, null)
                    return
                }
                try {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    AppUpdater.installWaitingForUser()
                } catch (e: Exception) {
                    Log.w(TAG, "Couldn't open the install screen", e)
                    AppUpdater.installFinished(context, false, e.message)
                }
            }
            // On success the app is replaced and this process ends; this is rarely seen.
            PackageInstaller.STATUS_SUCCESS -> AppUpdater.installFinished(context, true, null)
            PackageInstaller.STATUS_FAILURE_ABORTED -> AppUpdater.installFinished(context, false, null, cancelled = true)
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                Log.w(TAG, "Install failed: $status $msg")
                AppUpdater.installFinished(context, false, msg)
            }
        }
    }

    private companion object {
        const val TAG = "AppUpdater"
    }
}
