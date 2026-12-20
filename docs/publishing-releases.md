# Publishing releases

Each release needs:

- **A version as its tag**, such as `v1.4.2` or `1.4.2`. It's compared with your app's
  `versionName`, and numbers compare as numbers, so `1.0.10` is newer than `1.0.9`.
- **The APK attached** to the release.
- **A higher `versionCode`** than the installed app.
- **The same signing key every time.** Android refuses an update signed with a different
  key, and users would have to uninstall (and lose their data) to switch.

## With GitHub Actions

A workflow that builds a signed APK and publishes it on every merge to `main`:

```yaml
on:
  push:
    branches: [main]
permissions:
  contents: write
jobs:
  release:
    runs-on: ubuntu-latest
    env:
      BUILD_NUMBER: ${{ github.run_number }}
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: 17 }
      - name: Build
        run: ./gradlew assembleRelease   # sign with a key from your repository secrets
      - name: Release
        env:
          GH_TOKEN: ${{ github.token }}
        run: |
          cp app/build/outputs/apk/release/app-release.apk "myapp-1.0.${BUILD_NUMBER}.apk"
          gh release create "v1.0.${BUILD_NUMBER}" myapp-*.apk --generate-notes
```

Set `versionCode = BUILD_NUMBER` and `versionName = "1.0.$BUILD_NUMBER"` in Gradle so the
two always agree.

## Release notes

The update screen shows the notes as plain text. Markdown headings, bold and links are
tidied up, and GitHub's "by @someone in …" credits and "Full Changelog" lines are dropped.
Keep them short: they're read from across the room.

## Pre-releases

Mark a release as a pre-release on GitHub or Codeberg, or give it a version suffix such as
`-beta.1`. Only users with the [beta channel](beta.md) on will get it.
