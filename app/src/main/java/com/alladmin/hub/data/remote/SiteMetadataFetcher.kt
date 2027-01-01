package com.alladmin.hub.data.remote

import android.content.Context
import com.alladmin.hub.domain.UrlNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit

data class SiteMetadata(
    val title: String?,
    val faviconPath: String?
)

/**
 * Fetches website <title> and high-resolution Favicon / Apple Touch Icon,
 * caching the icon locally under filesDir/favicons so it displays instantaneously offline.
 */
class SiteMetadataFetcher(
    private val context: Context,
    private val client: OkHttpClient = defaultClient()
) {

    suspend fun fetch(siteUrl: String, siteId: Long): SiteMetadata = withContext(Dispatchers.IO) {
        val origin = UrlNormalizer.extractOrigin(siteUrl) ?: return@withContext SiteMetadata(null, null)
        val domain = UrlNormalizer.extractDomain(siteUrl)

        var pageTitle: String? = null
        val iconCandidates = mutableListOf<String>()

        // 1. Try reading HTML from the target URL first, then origin as fallback.
        for (target in listOf(siteUrl, origin).distinct()) {
            val html = fetchText(target) ?: continue
            if (pageTitle.isNullOrBlank()) {
                pageTitle = extractTitle(html)
            }
            iconCandidates.addAll(extractIconLinks(html, target))
            if (!pageTitle.isNullOrBlank() && iconCandidates.isNotEmpty()) break
        }

        // 2. Always include reliable fallbacks.
        iconCandidates.add("$origin/apple-touch-icon.png")
        iconCandidates.add("$origin/favicon.png")
        iconCandidates.add("$origin/favicon.ico")
        iconCandidates.add("https://www.google.com/s2/favicons?domain=$domain&sz=128")

        val savedPath = downloadFirstValidIcon(iconCandidates.distinct(), siteId)
        SiteMetadata(title = pageTitle, faviconPath = savedPath)
    }

    private fun fetchText(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AdminHub/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.isNotEmpty() && !contentType.contains("html", ignoreCase = true)) {
                    return null
                }
                response.body?.string()?.take(200_000)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractTitle(html: String): String? {
        val regex = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val raw = regex.find(html)?.groupValues?.getOrNull(1) ?: return null
        val cleaned = raw
            .replace(Regex("\\s+"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
        return cleaned.takeIf { it.isNotBlank() && it.length <= 60 }
    }

    private fun extractIconLinks(html: String, baseUrl: String): List<String> {
        val linkRegex = Regex("<link[^>]+>", RegexOption.IGNORE_CASE)
        val relRegex = Regex("rel\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        val hrefRegex = Regex("href\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

        val prioritized = mutableListOf<Pair<Int, String>>()
        for (match in linkRegex.findAll(html)) {
            val tag = match.value
            val rel = relRegex.find(tag)?.groupValues?.getOrNull(1)?.lowercase() ?: continue
            val href = hrefRegex.find(tag)?.groupValues?.getOrNull(1) ?: continue

            val priority = when {
                rel.contains("apple-touch-icon") -> 0
                rel.contains("shortcut icon") -> 2
                rel.contains("icon") -> 1
                else -> continue
            }
            val resolved = resolveUrl(baseUrl, href) ?: continue
            prioritized.add(priority to resolved)
        }
        return prioritized.sortedBy { it.first }.map { it.second }
    }

    private fun resolveUrl(baseUrl: String, href: String): String? {
        val trimmed = href.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("data:", ignoreCase = true)) return null
        return try {
            URI(baseUrl).resolve(trimmed).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadFirstValidIcon(candidates: List<String>, siteId: Long): String? {
        val dir = File(context.filesDir, "favicons").apply { mkdirs() }
        val targetFile = File(dir, "site_${siteId}_${System.currentTimeMillis()}.img")

        for (candidate in candidates) {
            try {
                val request = Request.Builder()
                    .url(candidate)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AdminHub/1.0")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val bytes = response.body?.bytes() ?: return@use
                    if (bytes.size < 100) return@use // skip empty/1px placeholders
                    val contentType = response.header("Content-Type").orEmpty()
                    if (contentType.contains("html", ignoreCase = true)) return@use

                    // Clean up previous icon files for this siteId
                    dir.listFiles { f -> f.name.startsWith("site_${siteId}_") }?.forEach { it.delete() }
                    targetFile.writeBytes(bytes)
                    return targetFile.absolutePath
                }
            } catch (_: Exception) {
                continue
            }
        }
        return null
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
