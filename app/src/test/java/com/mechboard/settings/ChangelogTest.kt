package com.mechboard.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogTest {

    @Test
    fun releasesGoFromFirstBuildToNow() {
        val releases = Changelog.releases
        assertTrue(releases.size >= 10)
        assertEquals("1.5.0", releases.first().version)
        assertEquals("0.1.0", releases.last().version)
        val versions = releases.map { it.version }
        assertEquals(versions.size, versions.toSet().size)
        for (i in 0 until releases.size - 1) {
            assertTrue(compareVersions(releases[i].version, releases[i + 1].version) > 0)
        }
        for (release in releases) {
            assertTrue(release.date.isNotBlank())
            assertFalse(release.changes.isEmpty())
            assertTrue(release.changes.all { it.isNotBlank() })
        }
    }

    private fun compareVersions(a: String, b: String): Int {
        val left = a.split(".").map { it.toInt() }
        val right = b.split(".").map { it.toInt() }
        for (i in 0 until maxOf(left.size, right.size)) {
            val l = left.getOrElse(i) { 0 }
            val r = right.getOrElse(i) { 0 }
            if (l != r) return l.compareTo(r)
        }
        return 0
    }
}
