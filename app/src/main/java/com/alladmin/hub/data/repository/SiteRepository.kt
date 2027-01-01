package com.alladmin.hub.data.repository

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.alladmin.hub.data.local.SiteDao
import com.alladmin.hub.data.local.SiteEntity
import com.alladmin.hub.data.remote.SiteMetadataFetcher
import com.alladmin.hub.domain.UrlNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class SiteRepository(
    private val context: Context,
    private val siteDao: SiteDao,
    private val metadataFetcher: SiteMetadataFetcher
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun observeSites(): Flow<List<SiteEntity>> = siteDao.observeAllSites()

    suspend fun getSiteById(id: Long): SiteEntity? = siteDao.getSiteById(id)

    suspend fun saveSite(
        id: Long? = null,
        rawUrl: String,
        customName: String,
        category: String,
        autoAppendAdmin: Boolean,
        openExternally: Boolean?,
        savedUsername: String = "",
        savedPassword: String = "",
        customIconUri: Uri? = null,
        removeCustomIcon: Boolean = false,
        entryType: String = SiteEntity.TYPE_ADMIN
    ): SiteEntity {
        val effectiveAutoAdmin = if (entryType == SiteEntity.TYPE_ADMIN) autoAppendAdmin else false
        val normalizedUrl = UrlNormalizer.normalize(rawUrl, effectiveAutoAdmin)
        val trimmedName = customName.trim()
        val isCustom = trimmedName.isNotEmpty()
        val initialName = if (isCustom) trimmedName else UrlNormalizer.defaultNameFromUrl(normalizedUrl)

        val existing = id?.let { siteDao.getSiteById(it) }
        val keepCustomIcon = when {
            customIconUri != null -> true
            removeCustomIcon -> false
            else -> existing?.isCustomIcon ?: false
        }
        val baseEntity = if (existing != null) {
            existing.copy(
                name = initialName,
                isCustomName = isCustom,
                url = normalizedUrl,
                autoAppendAdmin = effectiveAutoAdmin,
                category = category.trim(),
                openExternally = openExternally,
                savedUsername = savedUsername.trim(),
                savedPassword = savedPassword,
                isCustomIcon = keepCustomIcon,
                entryType = entryType,
                faviconPath = if (removeCustomIcon) null else existing.faviconPath
            )
        } else {
            SiteEntity(
                name = initialName,
                isCustomName = isCustom,
                url = normalizedUrl,
                autoAppendAdmin = effectiveAutoAdmin,
                category = category.trim(),
                openExternally = openExternally,
                savedUsername = savedUsername.trim(),
                savedPassword = savedPassword,
                isCustomIcon = keepCustomIcon,
                entryType = entryType
            )
        }

        val finalId = if (existing != null) {
            siteDao.updateSite(baseEntity)
            baseEntity.id
        } else {
            siteDao.insertSite(baseEntity)
        }

        var resultEntity = baseEntity.copy(id = finalId)

        if (removeCustomIcon) {
            existing?.faviconPath?.let { path -> runCatching { File(path).delete() } }
            siteDao.updateFavicon(finalId, null, isCustomIcon = false)
            resultEntity = resultEntity.copy(faviconPath = null, isCustomIcon = false)
        }

        if (customIconUri != null) {
            val savedPath = copyIconFromUri(finalId, customIconUri)
            if (savedPath != null) {
                siteDao.updateFavicon(finalId, savedPath, isCustomIcon = true)
                resultEntity = resultEntity.copy(faviconPath = savedPath, isCustomIcon = true)
            }
        }

        return resultEntity
    }

    private suspend fun copyIconFromUri(siteId: Long, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "favicons").apply { mkdirs() }
            val mimeType = context.contentResolver.getType(uri).orEmpty()
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
                ?.takeIf { it.isNotBlank() }
                ?: "png"
            dir.listFiles { f -> f.name.startsWith("site_${siteId}_") }?.forEach { it.delete() }
            val target = File(dir, "site_${siteId}_custom_${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return@runCatching null
            target.takeIf { it.exists() && it.length() > 0 }?.absolutePath
        }.getOrNull()
    }

    suspend fun refreshMetadata(site: SiteEntity, forceIconRefresh: Boolean = false) {
        if (site.isCustomIcon && !forceIconRefresh) {
            if (!site.isCustomName) {
                val title = metadataFetcher.fetchTitleOnly(site.url)
                if (!title.isNullOrBlank()) {
                    siteDao.updateAutoName(site.id, title)
                }
            }
            return
        }

        val metadata = metadataFetcher.fetch(site.url, site.id)
        if (!metadata.faviconPath.isNullOrBlank()) {
            siteDao.updateFavicon(site.id, metadata.faviconPath, isCustomIcon = false)
        }
        if (!site.isCustomName && !metadata.title.isNullOrBlank()) {
            siteDao.updateAutoName(site.id, metadata.title)
        }
    }

    suspend fun toggleFavorite(site: SiteEntity) {
        siteDao.setFavorite(site.id, !site.isFavorite)
    }

    suspend fun markOpened(siteId: Long) {
        siteDao.updateLastOpened(siteId, System.currentTimeMillis())
    }

    suspend fun saveCredentials(siteId: Long, username: String, password: String) {
        siteDao.updateCredentials(siteId, username.trim(), password)
    }

    suspend fun deleteSite(site: SiteEntity) {
        site.faviconPath?.let { path ->
            runCatching { File(path).delete() }
        }
        siteDao.deleteSite(site)
    }

    suspend fun exportToJson(): String {
        val sites = siteDao.getAllSitesOnce().map { it.copy(faviconPath = null) }
        return json.encodeToString(sites)
    }

    suspend fun importFromJson(rawJson: String): Int {
        val imported = json.decodeFromString<List<SiteEntity>>(rawJson)
        val normalized = imported.map {
            it.copy(
                id = 0L,
                url = UrlNormalizer.normalize(it.url, it.autoAppendAdmin),
                faviconPath = null
            )
        }
        siteDao.insertAll(normalized)
        // Trigger background metadata refresh could be initiated by caller
        return normalized.size
    }
}
