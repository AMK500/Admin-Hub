package com.alladmin.hub.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class UrlNormalizerTest {

    @Test
    fun appendsAdminToBareDomain() {
        assertEquals("https://example.com/admin", UrlNormalizer.normalize("example.com"))
    }

    @Test
    fun appendsAdminToDomainWithTrailingSlash() {
        assertEquals("https://example.com/admin", UrlNormalizer.normalize("https://example.com/"))
    }

    @Test
    fun doesNotDuplicateAdminPath() {
        assertEquals("https://example.com/admin", UrlNormalizer.normalize("https://example.com/admin"))
        assertEquals("https://example.com/admin/login", UrlNormalizer.normalize("https://example.com/admin/login"))
    }

    @Test
    fun respectsDisabledAutoAppend() {
        assertEquals(
            "https://example.com/wp-admin",
            UrlNormalizer.normalize("example.com/wp-admin", autoAppendAdmin = false)
        )
    }

    @Test
    fun extractsCleanDomainAndDefaultName() {
        assertEquals("example.com", UrlNormalizer.extractDomain("https://www.example.com/admin"))
        assertEquals("Example", UrlNormalizer.defaultNameFromUrl("https://www.example.com/admin"))
    }
}
