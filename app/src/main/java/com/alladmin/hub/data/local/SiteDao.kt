package com.alladmin.hub.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SiteDao {

    @Query("SELECT * FROM sites ORDER BY isFavorite DESC, lastOpenedAt DESC, createdAt DESC")
    fun observeAllSites(): Flow<List<SiteEntity>>

    @Query("SELECT * FROM sites WHERE id = :id LIMIT 1")
    suspend fun getSiteById(id: Long): SiteEntity?

    @Query("SELECT * FROM sites")
    suspend fun getAllSitesOnce(): List<SiteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSite(site: SiteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sites: List<SiteEntity>)

    @Update
    suspend fun updateSite(site: SiteEntity)

    @Delete
    suspend fun deleteSite(site: SiteEntity)

    @Query("UPDATE sites SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    @Query("UPDATE sites SET lastOpenedAt = :timestamp WHERE id = :id")
    suspend fun updateLastOpened(id: Long, timestamp: Long)

    @Query("UPDATE sites SET faviconPath = :faviconPath, isCustomIcon = :isCustomIcon WHERE id = :id")
    suspend fun updateFavicon(id: Long, faviconPath: String?, isCustomIcon: Boolean = false)

    @Query("UPDATE sites SET name = :name WHERE id = :id AND isCustomName = 0")
    suspend fun updateAutoName(id: Long, name: String)

    @Query("UPDATE sites SET savedUsername = :username, savedPassword = :password WHERE id = :id")
    suspend fun updateCredentials(id: Long, username: String, password: String)
}
