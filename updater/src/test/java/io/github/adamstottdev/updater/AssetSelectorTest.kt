package io.github.adamstottdev.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssetSelectorTest {
    private val armTv = DeviceInfo(listOf("arm64-v8a", "armeabi-v7a", "armeabi"), isTv = true)
    private val armPhone = DeviceInfo(listOf("arm64-v8a", "armeabi-v7a", "armeabi"), isTv = false)
    private val arm32 = DeviceInfo(listOf("armeabi-v7a", "armeabi"), isTv = true)
    private val x86 = DeviceInfo(listOf("x86_64", "x86"), isTv = false)

    private fun pick(device: DeviceInfo, vararg names: String) =
        AssetSelector.Default.select(ReleaseInfo("v1"), names.map { ReleaseAsset(it, "https://x/$it") }, device)?.name

    @Test fun prefersOwnCpuOverUniversal() {
        assertEquals("app-arm64-v8a.apk", pick(armTv, "app-universal.apk", "app-x86_64.apk", "app-arm64-v8a.apk"))
        assertEquals("app-armeabi-v7a.apk", pick(arm32, "app-arm64-v8a.apk", "app-armeabi-v7a.apk", "app-universal.apk"))
        assertEquals("app-x86_64.apk", pick(x86, "app-x86.apk", "app-x86_64.apk"))
        assertEquals("app-x86.apk", pick(DeviceInfo(listOf("x86"), false), "app-x86_64.apk", "app-x86.apk"))
    }

    @Test fun fallsBackToUniversal() {
        assertEquals("app-universal.apk", pick(arm32, "app-arm64-v8a.apk", "app-universal.apk"))
        assertEquals("app.apk", pick(armTv, "app.apk"))
    }

    @Test fun neverPicksAnotherCpu() {
        assertNull(pick(arm32, "app-arm64-v8a.apk", "app-x86_64.apk"))
    }

    @Test fun tvAndPhoneBuilds() {
        assertEquals("app-tv.apk", pick(armTv, "app-phone.apk", "app-tv.apk"))
        assertEquals("app-phone.apk", pick(armPhone, "app-tv.apk", "app-phone.apk"))
        assertEquals("app-tv-arm64.apk", pick(armTv, "app-mobile-arm64.apk", "app-tv-arm64.apk", "app-tv-armv7.apk"))
        assertEquals("app.apk", pick(armPhone, "app-androidtv.apk", "app.apk"))
    }

    @Test fun wordsInsideOtherWordsDontCount() {
        // "tv" inside "eufytv" and "x86" inside "x86box" aren't build markers.
        assertEquals("eufytv-1.0.apk", pick(armPhone, "eufytv-1.0.apk"))
        assertEquals(null, DefaultSelection.abiOf("myx86box.apk"))
    }
}
