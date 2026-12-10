package io.github.adamstottdev.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseTest {
    private val apk = Regex("""(?i).*\.apk$""")

    private fun release(tag: String, asset: String = "app-$tag.apk", draft: Boolean = false, pre: Boolean = false) = """
        {"tag_name":"$tag","name":"$tag","draft":$draft,"prerelease":$pre,
         "html_url":"https://github.com/o/r/releases/tag/$tag","published_at":"2026-12-01T00:00:00Z",
         "body":"## What's Changed\n* Fix the thing by @someone in https://github.com/o/r/pull/9\n\n**Full Changelog**: https://github.com/o/r/compare/a...b",
         "assets":[{"name":"notes.txt","browser_download_url":"https://x/notes.txt","size":1},
                   {"name":"$asset","browser_download_url":"https://x/$asset","size":1234}]}
    """.trimIndent()

    @Test fun picksNewestUsableRelease() {
        val json = "[${release("v0.1.9")},${release("v0.1.11")},${release("v0.1.10")}]"
        val r = Release.newestFrom(json, apk, includePrereleases = false)!!
        assertEquals("0.1.11", r.version)
        assertEquals("app-v0.1.11.apk", r.apkName)
        assertEquals("https://x/app-v0.1.11.apk", r.apkUrl)
        assertEquals(1234L, r.apkSize)
    }

    @Test fun skipsDraftsPreReleasesAndReleasesWithoutApk() {
        val json = "[${release("v3", draft = true)},${release("v2", pre = true)},${release("v1.5", asset = "x.zip")},${release("v1")}]"
        assertEquals("1", Release.newestFrom(json, apk, includePrereleases = false)!!.version)
        assertEquals("2", Release.newestFrom(json, apk, includePrereleases = true)!!.version)
    }

    @Test fun noReleases() {
        assertNull(Release.newestFrom("[]", apk, includePrereleases = false))
    }

    @Test fun notesBecomePlainText() {
        val r = Release.newestFrom("[${release("v1")}]", apk, false)!!
        assertEquals("What's Changed\n• Fix the thing", r.notes)
    }

    @Test fun linksKeepTheirText() {
        assertEquals("See the guide for more", Release.plainNotes("See [the guide](https://x) for **more**"))
    }

    @Test fun survivesSaving() {
        val r = Release.newestFrom("[${release("v1")}]", apk, false)!!
        assertEquals(r, Release.fromJson(org.json.JSONObject(r.toJson().toString())))
    }
}
