# Getting started

## 1. Add the library

It's on Maven Central, so there's nothing to add to your repositories.

```kotlin
// app/build.gradle.kts
dependencies {
    implementation("io.github.adam-stott-dev:android-app-auto-update:1.1.0")
}
```

The newest version is on the [releases page](https://github.com/adam-stott-dev/android-app-auto-update/releases).
It needs Android 7.0 (API 24) or later and adds the `INTERNET` and `REQUEST_INSTALL_PACKAGES`
permissions to your app.

## 2. Set it up

In your `Application` class (add one, and name it in the manifest, if you don't have one):

```kotlin
class MyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppUpdater.init(this, UpdaterConfig(owner = "you", repo = "your-app"))
    }
}
```

If your app runs code in more than one process, call `init` in the main process only.

## 3. Offer updates when the app opens

```kotlin
override fun onResume() {
    super.onResume()
    AppUpdater.showIfAvailable(this) // opens the update screen if there's a new version
}
```

## 4. Add a few settings

```kotlin
AppUpdater.checkNow(context)                   // "Check for updates" button
AppUpdater.setAutoCheckEnabled(context, on)    // "Check automatically" switch
AppUpdater.setBetaEnabled(context, on)         // "Get beta versions" switch
AppUpdater.setCheckIntervalHours(context, 168) // "Check weekly"
AppUpdater.setReminderIntervalHours(context, 0) // "Only remind me when I open the app"
AppUpdater.canInstall(context)                 // has the user allowed installs?
AppUpdater.openInstallPermissionScreen(context)
AppUpdater.lastCheckTime(context)              // 0 if never
AppUpdater.availableUpdate(context)            // the newer Release, or null
```

## 5. Keep prompts out of the way (optional)

```kotlin
AppUpdater.promptGate = PromptGate { !player.isShowingSomethingImportant }
```

Call `AppUpdater.dismissPrompts()` when something important comes on screen to remove the
background message straight away.

## What the user sees

1. After a background check finds a new version, a short message appears at the bottom of
   the screen for 12 seconds. It never takes focus, and repeats at most once a day by default
   (`reminderIntervalHours`).
2. Next time they open your app, **Update available** shows the release notes with
   **Update now**, **Later** and **Skip this version**.
3. **Update now** downloads (if it hasn't already) and hands the APK to Android, which asks
   the user to confirm. Their data and settings are kept.
