package com.alladmin.hub.data.remote

import android.content.Context
import android.util.Base64
import com.alladmin.hub.domain.UrlNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

data class SiteMetadata(
    val title: String?,
    val faviconPath: String?
)

/**
 * Fetches website <title> and high-resolution Favicon / Apple Touch Icon (including SVG,
 * PNG, WebP, ICO, JPEG, and inline data: URIs), caching the icon locally under filesDir/favicons
 * so it displays instantaneously offline.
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

        // 2. Always include reliable direct & proxy fallbacks (SVG + PNG + ICO).
        iconCandidates.add("$origin/apple-touch-icon.png")
        iconCandidates.add("$origin/favicon.svg")
        iconCandidates.add("$origin/favicon.png")
        iconCandidates.add("$origin/favicon.ico")
        iconCandidates.add("https://www.google.com/s2/favicons?domain=$domain&sz=128")
        iconCandidates.add("https://icons.duckduckgo.com/ip3/$domain.ico")

        val savedPath = downloadFirstValidIcon(iconCandidates.distinct(), siteId)
        SiteMetadata(title = pageTitle, faviconPath = savedPath)
    }

    suspend fun fetchTitleOnly(siteUrl: String): String? = withContext(Dispatchers.IO) {
        val origin = UrlNormalizer.extractOrigin(siteUrl) ?: return@withContext null
        for (target in listOf(siteUrl, origin).distinct()) {
            val html = fetchText(target) ?: continue
            val title = extractTitle(html)
            if (!title.isNullOrBlank()) return@withContext title
        }
        null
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
                response.body?.string()?.take(250_000)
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
        val relRegex = Regex("rel\\s*=\\s*(?:[\"']([^\"']+)[\"']|([^\\s>]+))", RegexOption.IGNORE_CASE)
        val hrefRegex = Regex("href\\s*=\\s*(?:[\"']([^\"']+)[\"']|([^\\s>]+))", RegexOption.IGNORE_CASE)

        val prioritized = mutableListOf<Pair<Int, String>>()
        for (match in linkRegex.findAll(html)) {
            val tag = match.value
            val relMatch = relRegex.find(tag) ?: continue
            val rel = (relMatch.groupValues[1].ifEmpty { relMatch.groupValues[2] }).lowercase()
            val hrefMatch = hrefRegex.find(tag) ?: continue
            val href = hrefMatch.groupValues[1].ifEmpty { hrefMatch.groupValues[2] }.trim()

            val priority = when {
                rel.contains("apple-touch-icon") -> 0
                rel.contains("shortcut icon") -> 2
                rel.contains("icon") -> 1
                else -> continue
            }

            if (href.startsWith("data:", ignoreCase = true)) {
                prioritized.add(priority to href)
            } else {
                val resolved = resolveUrl(baseUrl, href) ?: continue
                prioritized.add(priority to resolved)
            }
        }
        return prioritized.sortedBy { it.first }.map { it.second }
    }

    private fun resolveUrl(baseUrl: String, href: String): String? {
        if (href.isEmpty()) return null
        return try {
            URI(baseUrl).resolve(href).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadFirstValidIcon(candidates: List<String>, siteId: Long): String? {
        val dir = File(context.filesDir, "favicons").apply { mkdirs() }

        for (candidate in candidates) {
            if (candidate.startsWith("data:", ignoreCase = true)) {
                val decoded = decodeDataUri(candidate)
                if (decoded != null) {
                    val (bytes, ext) = decoded
                    if (bytes.size >= 40) {
                        return writeIconFile(dir, siteId, ext, bytes)
                    }
                }
                continue
            }

            try {
                val request = Request.Builder()
                    .url(candidate)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AdminHub/1.0")
                    .header("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val bytes = response.body?.bytes() ?: return@use
                    if (bytes.size < 40) return@use
                    val contentType = response.header("Content-Type").orEmpty().lowercase()
                    if (contentType.contains("text/html") || contentType.contains("application/json")) {
                        return@use
                    }

                    val ext = detectExtension(bytes, contentType, candidate) ?: return@use
                    return writeIconFile(dir, siteId, ext, bytes)
                }
            } catch (_: Exception) {
                continue
            }
        }
        return null
    }

    private fun decodeDataUri(dataUri: String): Pair<ByteArray, String>? {
        return try {
            val commaIndex = dataUri.indexOf(',')
            if (commaIndex == -1) return null
            val header = dataUri.substring(5, commaIndex).lowercase()
            val payload = dataUri.substring(commaIndex + 1)
            val isBase64 = header.contains(";base64")
            val bytes = if (isBase64) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
            }
            val ext = detectExtension(bytes, header, "") ?: return null
            bytes to ext
        } catch (_: Exception) {
            null
        }
    }

    private fun detectExtension(bytes: ByteArray, contentType: String, url: String): String? {
        val headText = bytes.take(256).toByteArray().toString(Charsets.UTF_8).trimStart().lowercase()
        return when {
            contentType.contains("svg") || headText.startsWith("<svg") ||
                (headText.startsWith("<?xml") && headText.contains("<svg")) ||
                url.substringBefore("?").endsWith(".svg", ignoreCase = true) -> "svg"
            bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() -> "png"
            bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "jpg"
            bytes.size >= 12 && bytes[0] == 'R'.code.toByte() && bytes[8] == 'W'.code.toByte() -> "webp"
            bytes.size >= 4 && bytes[0] == 0x00.toByte() && bytes[1] == 0x00.toByte() &&
                bytes[2] == 0x01.toByte() && bytes[3] == 0x00.toByte() -> "ico"
            bytes.size >= 3 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() -> "gif"
            contentType.startsWith("image/") -> "img"
            else -> null
        }
    }

    private fun writeIconFile(dir: File, siteId: Long, ext: String, bytes: ByteArray): String {
        dir.listFiles { f -> f.name.startsWith("site_${siteId}_") && !f.name.contains("_custom_") }
            ?.forEach { it.delete() }
        val targetFile = File(dir, "site_${siteId}_${System.currentTimeMillis()}.$ext")
        targetFile.writeBytes(bytes)
        return targetFile.absolutePath
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
