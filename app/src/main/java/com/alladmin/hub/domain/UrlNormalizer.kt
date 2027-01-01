package com.alladmin.hub.domain

import java.net.URI

/**
 * Smart URL normalizer that ensures website links cleanly point to their /admin
 * path when [autoAppendAdmin] is enabled, without duplicating existing /admin segments.
 */
object UrlNormalizer {

    fun normalize(rawInput: String, autoAppendAdmin: Boolean = true): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""

        val withScheme = when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> "https://$trimmed"
        }

        val uri = try {
            URI(withScheme)
        } catch (_: Exception) {
            return withScheme
        }

        val scheme = uri.scheme?.lowercase() ?: "https"
        val host = uri.host ?: return withScheme
        val port = if (uri.port != -1) ":${uri.port}" else ""
        val rawPath = uri.rawPath.orEmpty()
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        val fragment = uri.rawFragment?.let { "#$it" }.orEmpty()

        val normalizedPath = if (autoAppendAdmin) {
            appendAdminIfMissing(rawPath)
        } else {
            if (rawPath.isEmpty()) "/" else rawPath
        }

        return "$scheme://$host$port$normalizedPath$query$fragment"
    }

    private fun appendAdminIfMissing(rawPath: String): String {
        val cleaned = rawPath.trimEnd('/')
        if (cleaned.isEmpty()) {
            return "/admin"
        }

        val segments = cleaned.split('/').filter { it.isNotEmpty() }
        val alreadyHasAdmin = segments.any { it.equals("admin", ignoreCase = true) }
        return if (alreadyHasAdmin) {
            cleaned
        } else {
            "$cleaned/admin"
        }
    }

    /**
     * Returns the base origin, e.g. "https://example.com".
     */
    fun extractOrigin(url: String): String? {
        return try {
            val uri = URI(url)
            val scheme = uri.scheme ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port != -1) ":${uri.port}" else ""
            "$scheme://$host$port"
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns a clean display domain, e.g. "example.com".
     */
    fun extractDomain(url: String): String {
        return try {
            val withScheme = if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                url
            } else {
                "https://$url"
            }
            val host = URI(withScheme).host ?: url
            host.removePrefix("www.")
        } catch (_: Exception) {
            url.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore("/")
        }
    }

    /**
     * Generates a clean default site name from the domain when the user leaves it blank.
     */
    fun defaultNameFromUrl(url: String): String {
        val domain = extractDomain(url)
        val mainPart = domain.substringBefore(".")
        return if (mainPart.isNotBlank()) {
            mainPart.replaceFirstChar { it.uppercaseChar() }
        } else {
            domain
        }
    }
}
