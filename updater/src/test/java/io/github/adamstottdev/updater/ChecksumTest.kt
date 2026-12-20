package io.github.adamstottdev.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ChecksumTest {
    private val a = "a".repeat(64)
    private val b = "B".repeat(64)

    @Test fun loneHash() {
        assertEquals(a, Checksum.parse("$a\n", "app.apk"))
        assertNull(Checksum.parse("$a  app.apk", "other.apk"))
    }

    @Test fun sha256sumFormat() {
        val text = "$a  app-arm64.apk\n$b *dist/app-tv.apk\n"
        assertEquals(a, Checksum.parse(text, "app-arm64.apk"))
        assertEquals(b.lowercase(), Checksum.parse(text, "app-tv.apk"))
        assertNull(Checksum.parse(text, "missing.apk"))
    }

    @Test fun bsdFormat() {
        assertEquals(a, Checksum.parse("SHA256 (app.apk) = $a\nSHA256 (x.apk) = $b", "app.apk"))
    }

    @Test fun hashesFiles() {
        val f = File.createTempFile("sum", ".txt").apply { writeText("abc"); deleteOnExit() }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Checksum.sha256(f))
    }
}
