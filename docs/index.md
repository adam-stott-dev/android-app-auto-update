# android-app-auto-update

Keep a sideloaded Android app up to date from its releases. Made for Android TV, where
everything has to work with a remote, and works the same on phones and tablets.

- **Checks in the background**, daily by default, and the user can turn that off.
- **Finds releases on** GitHub, GitLab, Codeberg/Gitea/Forgejo, or a JSON file on any website.
- **Picks the right APK** for the device's CPU type and for TV or phone.
- **Downloads in the background**, resuming if the download is interrupted.
- **Checks the download** before installing: same app, newer build, same signing key, and
  the published SHA-256 when there is one.
- **Installs through Android's own installer.** On Android 11 and earlier the user confirms
  each update; on Android 12 and later updates can install without asking.
- **Shows an update screen made for the remote**, with the release notes, and optionally a short
  message over whatever is playing that never takes focus.
- **Holds prompts back** while your app shows something more important.
- **Offers a beta channel** that users can opt in to.
- **Reports events** you can send to your logging or analytics.

No server, account or API key needed for public repositories.

```kotlin
AppUpdater.init(this, UpdaterConfig(owner = "you", repo = "your-app"))
```

[Get started](getting-started.md){ .md-button .md-button--primary }
[API reference](api/index.html){ .md-button }
