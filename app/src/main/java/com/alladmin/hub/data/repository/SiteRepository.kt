package com.alladmin.hub.data.repository

import android.content.Context
import com.alladmin.hub.data.local.SiteDao
import com.alladmin.hub.data.local.SiteEntity
import com.alladmin.hub.data.remote.SiteMetadataFetcher
import com.alladmin.hub.domain.UrlNormalizer
import kotlinx.coroutines.flow.Flow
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
        savedPassword: String = ""
    ): SiteEntity {
        val normalizedUrl = UrlNormalizer.normalize(rawUrl, autoAppendAdmin)
        val trimmedName = customName.trim()
        val isCustom = trimmedName.isNotEmpty()
        val initialName = if (isCustom) trimmedName else UrlNormalizer.defaultNameFromUrl(normalizedUrl)

        val existing = id?.let { siteDao.getSiteById(it) }
        val entity = if (existing != null) {
            existing.copy(
                name = initialName,
                isCustomName = isCustom,
                url = normalizedUrl,
                autoAppendAdmin = autoAppendAdmin,
                category = category.trim(),
                openExternally = openExternally,
                savedUsername = savedUsername.trim(),
                savedPassword = savedPassword
            )
        } else {
            SiteEntity(
                name = initialName,
                isCustomName = isCustom,
                url = normalizedUrl,
                autoAppendAdmin = autoAppendAdmin,
                category = category.trim(),
                openExternally = openExternally,
                savedUsername = savedUsername.trim(),
                savedPassword = savedPassword
            )
        }

        val finalId = if (existing != null) {
            siteDao.updateSite(entity)
            entity.id
        } else {
            siteDao.insertSite(entity)
        }

        return entity.copy(id = finalId)
    }

    suspend fun refreshMetadata(site: SiteEntity) {
        val metadata = metadataFetcher.fetch(site.url, site.id)
        if (!metadata.faviconPath.isNullOrBlank()) {
            siteDao.updateFavicon(site.id, metadata.faviconPath)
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
