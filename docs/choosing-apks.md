# Choosing the APK

When a release has several files, the updater first keeps those matching `assetPattern` (any
`.apk` by default), leaves out checksum files, and then lets the `assetSelector` pick one.

The default selector reads the file names:

| Rule | Example |
|---|---|
| A file for another CPU type is never chosen | `app-x86_64.apk` is skipped on an ARM TV |
| A file for this device's CPU beats a universal one | `app-arm64-v8a.apk` over `app-universal.apk` |
| On a TV, phone builds are skipped and TV builds preferred | `app-tv.apk` over `app-phone.apk` |
| On a phone or tablet, TV builds are skipped | `app-androidtv.apk` is skipped |
| Otherwise, the first matching file wins | |

Recognised names (as whole words, so `eufytv` isn't a TV marker):

- CPU: `arm64-v8a`, `arm64`, `aarch64`; `armeabi-v7a`, `armv7`, `armeabi`; `x86_64`, `x64`; `x86`.
- TV: `tv`, `androidtv`, `android-tv`, `leanback`, `googletv`.
- Phone: `phone`, `mobile`, `handheld`.

A device that can run several CPU types (most 64-bit ARM devices also run 32-bit) prefers
its main type and falls back to the others.

## Narrowing by name

```kotlin
UpdaterConfig(owner = "you", repo = "app", assetPattern = Regex("""myapp-.*\.apk"""))
```

## Your own rules

```kotlin
UpdaterConfig(
    source = GitHubSource("you", "app"),
    assetSelector = AssetSelector { release, candidates, device ->
        candidates.firstOrNull { it.name.contains(if (device.isTv) "leanback" else "touch") }
    },
)
```

Return `null` if nothing fits; the release is then ignored on that device.
