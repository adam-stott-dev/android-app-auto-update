# Changelog

## 1.1.1

- **Adjustable timing:** users can change how often updates are checked
  (`setCheckIntervalHours`) and how often the message repeats (`setReminderIntervalHours`,
  or 0 for only when the app is opened). `reminderIntervalHours` sets the default.

## 1.1.0

- **More places to get updates from:** GitLab (`GitLabSource`), Codeberg, Gitea and Forgejo
  (`GiteaSource`), and a JSON file on any website (`JsonFeedSource`). Write your own with
  `UpdateSource`. `UpdaterConfig(owner, repo)` still works for GitHub.
- **Smarter APK choice:** releases with several APKs get the one for the device's CPU type,
  and TV or phone builds go to the right devices. Replace the rules with `assetSelector`.
- **Beta channel:** `AppUpdater.setBetaEnabled` lets users opt in to pre-releases.
- **Checksums:** downloads are checked against the SHA-256 GitHub records for each file, a
  checksum file in the release, or the JSON file's `sha256`. `requireChecksum` refuses
  releases without one.
- **Events:** `AppUpdater.eventListener` reports checks, offers, downloads and installs, and
  `UpdateInstalled` on the first start of a new version.
- **Docs site** with a guide and API reference.

## 1.0.1

- Published to Maven Central as `io.github.adam-stott-dev:android-app-auto-update`.

## 1.0.0

- First release: daily check of GitHub releases, background download, signing-key check,
  install through Android's installer, and an update screen made for TV remotes.
