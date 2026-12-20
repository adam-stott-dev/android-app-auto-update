# android-app-auto-update

Keep a sideloaded Android app up to date from its GitHub releases. Made for Android TV
(everything works with a remote), and works the same on phones and tablets.

- Checks the repository's releases in the background (daily by default, can be turned off).
- Downloads the new APK in the background, resuming if it's interrupted.
- Checks the download is this app, newer, and signed with the same key before installing.
- Hands it to Android's own installer. On Android 11 and earlier the user confirms each
  update; on Android 12 and later updates can install without asking.
- Shows a remote-friendly "Update available" screen with the release notes, plus an
  optional message over whatever is playing that never takes focus.
- Lets the app hold prompts back while something more important is on screen.
- No account, server or API key needed. Uses GitHub's public API (60 requests an hour per
  network, far more than a daily check needs) and remembers the last answer so unchanged
  checks don't count.

Small: Kotlin, plain Android views, and WorkManager for the daily check.

## Add it to an app

It's on Maven Central, so there's nothing to add to your repositories. In `app/build.gradle.kts`:

```kotlin
dependencies {
    implementation("io.github.adam-stott-dev:android-app-auto-update:1.0.1")
}
```

The newest version is on the [releases page](https://github.com/adam-stott-dev/android-app-auto-update/releases).
It's also on [JitPack](https://jitpack.io/#adam-stott-dev/android-app-auto-update) as
`com.github.adam-stott-dev:android-app-auto-update:v1.0.1`.

The library adds the `INTERNET` and `REQUEST_INSTALL_PACKAGES` permissions to your app.

## Use it

In your `Application`:

```kotlin
class MyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppUpdater.init(this, UpdaterConfig(owner = "you", repo = "your-app"))
        // Optional: don't show anything while something more important is on screen.
        AppUpdater.promptGate = PromptGate { !Player.isShowingSomethingImportant }
    }
}
```

On your main screen:

```kotlin
override fun onResume() {
    super.onResume()
    AppUpdater.showIfAvailable(this) // shows the update screen if there's a new version
}
```

For your settings screen:

```kotlin
AppUpdater.checkNow(context)                       // "Check for updates" button
AppUpdater.setAutoCheckEnabled(context, on)        // "Check automatically" switch
AppUpdater.isAutoCheckEnabled(context)
AppUpdater.lastCheckTime(context)                  // 0 if never
AppUpdater.availableUpdate(context)                // the newer Release, or null
AppUpdater.canInstall(context)                     // has the user allowed installs?
```

Call `AppUpdater.dismissPrompts()` when something more important comes on screen to remove
the background message straight away.

### Options

| `UpdaterConfig` | Default | |
|---|---|---|
| `owner`, `repo` | | Where the releases are. |
| `assetPattern` | any `.apk` | Picks the APK among a release's files. |
| `includePrereleases` | `false` | Also offer pre-releases. |
| `checkIntervalHours` | `24` | How often the background check runs. |
| `autoCheckByDefault` | `true` | Whether automatic checks start on. |
| `downloadInBackground` | `true` | Download as soon as a new version is found. |
| `backgroundPrompt` | `BANNER` | `NONE`, `BANNER` (a short message that doesn't take focus) or `SCREEN` (open the update screen). |
| `githubToken` | none | Only for private repositories. Never put a token in a public app. |

## Releases

Your releases need:

- A tag that is the version, such as `v1.4.2` or `1.4.2`, compared with your app's
  `versionName`. Numbers compare as numbers, so `1.0.10` is newer than `1.0.9`.
- The APK attached as a release file.
- A higher `versionCode` than the installed app.
- The same signing key every time. Android refuses an update signed with a different key,
  and the user would have to uninstall (and lose their settings) to change it.

## Android TV notes

Android TV often has no settings screen for "install unknown apps". If the update screen
can't open one, grant it once from a computer:

```
adb shell appops set <your.package> REQUEST_INSTALL_PACKAGES allow
```

`BANNER` and `SCREEN` show over other apps only if the app has "display over other apps";
without it the banner falls back to a toast and `SCREEN` waits until the app is opened.

## Versions

Every merge to `main` publishes the next version to Maven Central and as a
[GitHub release](https://github.com/adam-stott-dev/android-app-auto-update/releases), which
JitPack builds the first time an app asks for it. The version is `MAJOR.MINOR` from
`version.txt` plus the next patch number. Edit `version.txt` to start a new minor or major
version.

## Licence

MIT
