# android-app-auto-update

Keep a sideloaded Android app up to date from its releases. Made for Android TV, where
everything works with a remote, and works the same on phones and tablets.

**[Documentation](https://adam-stott-dev.github.io/android-app-auto-update/)** ·
**[API reference](https://adam-stott-dev.github.io/android-app-auto-update/api/)** ·
**[Changelog](docs/changelog.md)**

- Checks in the background (daily by default) and downloads new versions ahead of time.
- Releases from GitHub, GitLab, Codeberg/Gitea/Forgejo, or a JSON file on any website.
- Picks the right APK for the device's CPU type and for TV or phone.
- Checks every download: same app, newer, same signing key, and its published SHA-256.
- Installs through Android's own installer, with an update screen made for TV remotes.
- Beta channel, prompt control, and events for your logs or analytics.

## Quick start

```kotlin
// app/build.gradle.kts (Maven Central)
implementation("io.github.adam-stott-dev:android-app-auto-update:1.1.0")
```

```kotlin
// Application.onCreate
AppUpdater.init(this, UpdaterConfig(owner = "you", repo = "your-app"))

// Your main screen's onResume
AppUpdater.showIfAvailable(this)
```

See [Getting started](https://adam-stott-dev.github.io/android-app-auto-update/getting-started/)
for settings, other sources and Android TV notes. The library is also on
[JitPack](https://jitpack.io/#adam-stott-dev/android-app-auto-update).

## Versions

Every merge to `main` publishes the next version to Maven Central and as a
[GitHub release](https://github.com/adam-stott-dev/android-app-auto-update/releases), and
updates the documentation. The version is `MAJOR.MINOR` from `version.txt` plus the next
patch number. Edit `version.txt` to start a new minor or major version, and add a section to
[docs/changelog.md](docs/changelog.md).

## Licence

MIT
