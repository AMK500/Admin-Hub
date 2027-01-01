package com.alladmin.hub.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun detectsNewerMajorMinorPatch() {
        assertTrue(VersionComparator.isNewer("v1.0.1", "1.0.0"))
        assertTrue(VersionComparator.isNewer("v1.2.0", "1.1.9"))
        assertTrue(VersionComparator.isNewer("2.0", "1.9.9"))
    }

    @Test
    fun returnsFalseForSameOrOlderVersion() {
        assertFalse(VersionComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewer("1.0.0", "1.1.0"))
        assertFalse(VersionComparator.isNewer("v0.9.5", "1.0.0"))
    }
}
