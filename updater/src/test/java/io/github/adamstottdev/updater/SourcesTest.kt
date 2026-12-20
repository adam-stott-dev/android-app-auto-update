package io.github.adamstottdev.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcesTest {
    @Test fun gitlabReleasesUseAssetLinks() {
        val json = """
            [{"tag_name":"v2.0.0-beta.1","name":"Beta","description":"Notes","released_at":"2026-12-01T00:00:00Z",
              "_links":{"self":"https://gitlab.com/g/app/-/releases/v2.0.0-beta.1"},
              "assets":{"links":[{"name":"app.apk","url":"https://gitlab.com/x","direct_asset_url":"https://gitlab.com/g/app/-/releases/v2.0.0-beta.1/downloads/app.apk"}]}},
             {"tag_name":"v1.0.0","name":"","description":"","upcoming_release":false,"assets":{"links":[]}},
             {"tag_name":"v3.0.0","upcoming_release":true,"assets":{"links":[]}}]
        """.trimIndent()
        val list = GitLabSource.parse(json)
        assertEquals(listOf("v2.0.0-beta.1", "v1.0.0"), list.map { it.tag })
        assertTrue(list[0].prerelease)
        assertFalse(list[1].prerelease)
        assertEquals("https://gitlab.com/g/app/-/releases/v2.0.0-beta.1/downloads/app.apk", list[0].assets[0].url)
        assertEquals("https://gitlab.com/g/app/-/releases/v2.0.0-beta.1", list[0].pageUrl)
    }

    @Test fun giteaReleases() {
        val json = """
            [{"tag_name":"v1.1","name":"One one","body":"b","draft":false,"prerelease":true,"html_url":"https://codeberg.org/o/r/releases/tag/v1.1",
              "published_at":"2026-12-01T00:00:00Z","assets":[{"name":"app.apk","size":10,"browser_download_url":"https://codeberg.org/o/r/releases/download/v1.1/app.apk"}]},
             {"tag_name":"v1.2","draft":true,"assets":[]}]
        """.trimIndent()
        val list = GiteaSource.parse(json)
        assertEquals(1, list.size)
        assertTrue(list[0].prerelease)
        assertEquals(10L, list[0].assets[0].size)
    }

    @Test fun jsonFeedWithList() {
        val json = """
            {"releases":[
              {"version":"1.4.2","notes":"New","url":"apk/app-1.4.2.apk","sha256":"ABC${"0".repeat(61)}","size":5},
              {"version":"1.5.0-rc.1","assets":[{"name":"app-arm64.apk","url":"https://cdn.example.com/a.apk"}]}
            ]}
        """.trimIndent()
        val list = JsonFeedSource.parse(json, "https://example.com/updates/feed.json")
        assertEquals("https://example.com/updates/apk/app-1.4.2.apk", list[0].assets[0].url)
        assertEquals("app-1.4.2.apk", list[0].assets[0].name)
        assertEquals("abc" + "0".repeat(61), list[0].assets[0].sha256)
        assertFalse(list[0].prerelease)
        assertTrue(list[1].prerelease)
        assertEquals("app-arm64.apk", list[1].assets[0].name)
    }

    @Test fun jsonFeedSingleRelease() {
        val list = JsonFeedSource.parse("""{"version":"2.0","url":"https://example.com/app.apk"}""", "https://example.com/feed.json")
        assertEquals(1, list.size)
        assertEquals("2.0", list[0].version)
    }

    @Test fun githubUrlIsBuiltFromApiBase() {
        assertEquals("github:https://api.github.com/o/r", GitHubSource("o", "r").key)
    }
}
