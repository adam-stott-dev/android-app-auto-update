package io.github.adamstottdev.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {
    @Test fun numbersCompareAsNumbers() {
        assertTrue(Version.isNewer("0.1.10", "0.1.9"))
        assertTrue(Version.isNewer("v0.1.42", "0.1.41"))
        assertFalse(Version.isNewer("v0.1.42", "0.1.42"))
        assertTrue(Version.isNewer("1.0", "0.9.9"))
    }

    @Test fun missingPartsCountAsZero() {
        assertEquals(0, Version.compare("1.2", "1.2.0"))
        assertTrue(Version.isNewer("1.2.1", "1.2"))
    }

    @Test fun preReleasesComeFirst() {
        assertTrue(Version.isNewer("2.0.0", "2.0.0-beta.2"))
        assertTrue(Version.isNewer("2.0.0-beta.10", "2.0.0-beta.2"))
        assertTrue(Version.isNewer("2.0.0-rc.1", "2.0.0-beta.5"))
        assertTrue(Version.isNewer("2.0.0-beta", "1.9.9"))
    }

    @Test fun buildMetadataIsIgnored() {
        assertEquals(0, Version.compare("1.0.0+abc", "1.0.0"))
    }

    @Test fun tagPrefixesAreRemoved() {
        assertEquals("1.2.3", Version.clean("v1.2.3"))
        assertEquals("1.2.3", Version.clean("release-1.2.3"))
    }
}
