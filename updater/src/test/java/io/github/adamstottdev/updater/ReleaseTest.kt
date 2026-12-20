package io.github.adamstottdev.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseTest {
    private val apk = Regex("""(?i).*\.apk$""")
    private val arm64Tv = DeviceInfo(listOf("arm64-v8a", "armeabi-v7a", "armeabi"), isTv = true)

    private fun github(tag: String, asset: String = "app-$tag.apk", draft: Boolean = false, pre: Boolean = false, digest: String? = null) = """
        {"tag_name":"$tag","name":"$tag","draft":$draft,"prerelease":$pre,
         "html_url":"https://github.com/o/r/releases/tag/$tag","published_at":"2026-12-01T00:00:00Z",
         "body":"## What's Changed\n* Fix the thing by @someone in https://github.com/o/r/pull/9\n\n**Full Changelog**: https://github.com/o/r/compare/a...b",
         "assets":[{"name":"notes.txt","browser_download_url":"https://x/notes.txt","size":1},
                   {"name":"$asset","browser_download_url":"https://x/$asset","size":1234${if (digest != null) ",\"digest\":\"sha256:$digest\"" else ""}}]}
    """.trimIndent()

    private fun newest(json: String, pre: Boolean = false) =
        Release.newest(GitHubSource.parse(json), apk, AssetSelector.Default, arm64Tv, pre)

    @Test fun picksNewestUsableRelease() {
        val r = newest("[${github("v0.1.9")},${github("v0.1.11")},${github("v0.1.10")}]")!!
        assertEquals("0.1.11", r.version)
        assertEquals("app-v0.1.11.apk", r.apkName)
        assertEquals("https://x/app-v0.1.11.apk", r.apkUrl)
        assertEquals(1234L, r.apkSize)
    }

    @Test fun skipsDraftsPreReleasesAndReleasesWithoutApk() {
        val json = "[${github("v3", draft = true)},${github("v2", pre = true)},${github("v1.5", asset = "x.zip")},${github("v1")}]"
        assertEquals("1", newest(json)!!.version)
        assertEquals("2", newest(json, pre = true)!!.version)
    }

    @Test fun noReleases() {
        assertNull(newest("[]"))
    }

    @Test fun notesBecomePlainText() {
        assertEquals("What's Changed\n• Fix the thing", newest("[${github("v1")}]")!!.notes)
    }

    @Test fun linksKeepTheirText() {
        assertEquals("See the guide for more", Release.plainNotes("See [the guide](https://x) for **more**"))
    }

    @Test fun githubDigestBecomesChecksum() {
        val hash = "a".repeat(64)
        assertEquals(hash, newest("[${github("v1", digest = hash)}]")!!.sha256)
    }

    @Test fun checksumFileIsFoundAndNeverChosenAsTheApk() {
        val info = ReleaseInfo(
            tag = "v1",
            assets = listOf(
                ReleaseAsset("app.apk.sha256", "https://x/app.apk.sha256"),
                ReleaseAsset("app.apk", "https://x/app.apk"),
            ),
        )
        val r = Release.newest(listOf(info), Regex(".*"), AssetSelector.Default, arm64Tv, false)!!
        assertEquals("app.apk", r.apkName)
        assertEquals("https://x/app.apk.sha256", r.checksumUrl)
    }

    @Test fun survivesSaving() {
        val r = newest("[${github("v1", digest = "b".repeat(64))}]")!!
        assertEquals(r, Release.fromJson(org.json.JSONObject(r.toJson().toString())))
        val noHash = newest("[${github("v1")}]")!!
        assertEquals(noHash, Release.fromJson(org.json.JSONObject(noHash.toJson().toString())))
    }
}
