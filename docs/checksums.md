# Checksums and safety

Before an APK goes to Android's installer, the updater checks that:

1. **It's this app.** The package name matches.
2. **It's newer.** Its `versionCode` is higher than the installed one.
3. **It's signed with the same key.** Android would refuse it anyway, but this gives a clear
   message instead of an install screen that can't work.
4. **It matches its published SHA-256**, if the release publishes one.

## Where the SHA-256 comes from

In this order:

- **GitHub** records a SHA-256 for every uploaded file. Nothing to do.
- **JSON files**: the `sha256` field.
- **A checksum file in the release**: `<apk name>.sha256`, or `SHA256SUMS`,
  `sha256sums.txt`, `checksums.txt` or `checksums.sha256` in the `sha256sum` format:

    ```
    9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08  app-1.4.2.apk
    ```

    BSD format (`SHA256 (app-1.4.2.apk) = 9f86…`) works too.

A download that doesn't match is deleted and the update fails with a message.

## Requiring one

```kotlin
UpdaterConfig(source = GitLabSource("group/app"), requireChecksum = true)
```

Releases with no SHA-256 then fail instead of installing.

## Also

- Downloads must be https, including every redirect.
- Downloads go in your app's cache folder, which no other app can read.
