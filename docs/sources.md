# Where updates come from

Pass a source to `UpdaterConfig`. `UpdaterConfig(owner, repo)` is short for a `GitHubSource`.

## GitHub

```kotlin
UpdaterConfig(source = GitHubSource("owner", "repo"))
```

Uses GitHub's public API: no account needed, 60 requests an hour per network, far more than
a daily check needs. Unchanged answers don't count towards that. For GitHub Enterprise, pass
`apiBase = "https://github.example.com/api/v3"`.

GitHub records a SHA-256 for every uploaded file, and the library checks it automatically.

## GitLab

```kotlin
UpdaterConfig(source = GitLabSource("group/app"))                       // gitlab.com
UpdaterConfig(source = GitLabSource("group/app", host = "https://git.example.com"))
```

Attach the APK to the release as a link: an uploaded file, a generic package, or any URL.
GitLab has no pre-release flag, so a tag with a suffix such as `v2.0.0-beta.1` counts as a
pre-release.

## Codeberg, Gitea and Forgejo

```kotlin
UpdaterConfig(source = GiteaSource("owner", "repo"))                    // codeberg.org
UpdaterConfig(source = GiteaSource("owner", "repo", host = "https://git.example.com"))
```

## A JSON file on any website

For apps released outside a Git host. Host the file over https:

```kotlin
UpdaterConfig(source = JsonFeedSource("https://example.com/app/updates.json"))
```

```json
{
  "releases": [
    {
      "version": "1.4.2",
      "notes": "What's new, in Markdown",
      "url": "https://example.com/app/app-1.4.2.apk",
      "sha256": "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
      "size": 5242880,
      "prerelease": false,
      "publishedAt": "2026-12-20T10:00:00Z",
      "pageUrl": "https://example.com/app/changelog"
    }
  ]
}
```

Only `version` and `url` are required. Relative URLs are resolved from the file's address.
For several APKs per release, use `"assets": [{"name", "url", "sha256", "size"}]` instead of
`url` (see [Choosing the APK](choosing-apks.md)). A single release object without the
`releases` list also works.

## Your own source

Implement `UpdateSource`:

```kotlin
class MySource : UpdateSource {
    override val key = "my-server"
    override fun fetch(http: Http, etag: String?): UpdateSource.Fetched {
        val body = http.getText("https://example.com/api/versions")
        return UpdateSource.Fetched.Releases(parseMyFormat(body))
    }
}
```

Return a list of `ReleaseInfo`, each with its files as `ReleaseAsset`s.

## Private repositories

`GitHubSource`, `GitLabSource` and `GiteaSource` accept a `token`. Anyone can pull a token out
of an APK, so only use one in apps you don't publish.
