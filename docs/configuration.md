# Options

| `UpdaterConfig` | Default | |
|---|---|---|
| `source` | | Where releases are listed. See [sources](sources.md). |
| `assetPattern` | any `.apk` | Which files are APKs to consider. |
| `assetSelector` | `AssetSelector.Default` | Picks one APK for the device. See [Choosing the APK](choosing-apks.md). |
| `includePrereleases` | `false` | Whether users get pre-releases until they change the [beta setting](beta.md). |
| `checkIntervalHours` | `24` | How often the background check runs, until the user changes it. |
| `reminderIntervalHours` | `24` | Least time between background messages about the same version, until the user changes it. `0`: only offer the update when the app is opened. |
| `autoCheckByDefault` | `true` | Whether automatic checks start on. |
| `downloadInBackground` | `true` | Download as soon as a new version is found, so installing is instant. |
| `backgroundPrompt` | `BANNER` | `NONE`, `BANNER` (short message, no focus) or `SCREEN` (open the update screen). |
| `requireChecksum` | `false` | Refuse releases without a published SHA-256. See [checksums](checksums.md). |

`UpdaterConfig(owner, repo, ...)` takes the same options plus `githubToken`.

## On the `AppUpdater` object

| | |
|---|---|
| `promptGate` | Asked before anything is shown. Return false to hold prompts back. |
| `eventListener` | Receives [events](events.md). |
| `state` / `addListener` | The update screen's current state, if you want your own screen. |
