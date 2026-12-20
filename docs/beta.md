# Beta channel

Releases marked as pre-releases (or, on GitLab and in JSON files, with a version such as
`2.0.0-beta.1`) are only offered to users who opt in.

```kotlin
// A "Get beta versions" switch
switch.isChecked = AppUpdater.isBetaEnabled(context)
switch.setOnCheckedChangeListener { _, on -> AppUpdater.setBetaEnabled(context, on) }
```

The setting starts as `UpdaterConfig.includePrereleases` and takes effect at the next check.

Versions compare as you'd expect: `2.0.0-beta.2` is newer than `2.0.0-beta.1`, and `2.0.0`
is newer than both. A user who turns the beta off stays on their beta until a newer stable
version comes out. Android can't install an older version over a newer one.
