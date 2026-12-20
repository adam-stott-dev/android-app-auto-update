# Events

Send what the updater does to your logs or analytics:

```kotlin
AppUpdater.eventListener = UpdateEventListener { event ->
    when (event) {
        is UpdateEvent.UpdateInstalled -> analytics.log("updated", event.fromVersion, event.toVersion)
        is UpdateEvent.DownloadFailed -> Log.w("Updates", event.message)
        else -> Log.i("Updates", event.toString())
    }
}
```

Set it right after `AppUpdater.init`. Events may arrive on a background thread.

| Event | When |
|---|---|
| `CheckStarted(manual)` | A check starts. `manual` when the user asked. |
| `CheckFinished(manual, available)` | A check worked. `available` is the newer release, or null. |
| `CheckFailed(manual, message)` | A check failed, for example with no internet. |
| `UpdateOffered(release, how)` | The user was told: `BANNER`, `SCREEN` or `OPENED_APP`. |
| `UpdateSkipped(release)` | The user chose **Skip this version**. |
| `DownloadStarted(release, background)` | A download starts. |
| `DownloadFinished(release, background, checksumVerified)` | Downloaded and checked. |
| `DownloadFailed(release, background, message)` | The download or a check failed. |
| `InstallStarted(release)` | The APK went to Android's installer. |
| `InstallCancelled(release)` | The user said no on Android's install screen. |
| `InstallFailed(release, message)` | Android didn't install it. |
| `UpdateInstalled(fromVersion, toVersion)` | Reported once, on the first start of a newer version. |
