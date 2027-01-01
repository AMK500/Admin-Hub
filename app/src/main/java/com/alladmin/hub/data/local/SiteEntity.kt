package com.alladmin.hub.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "sites")
data class SiteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val isCustomName: Boolean = true,
    val url: String,
    val autoAppendAdmin: Boolean = true,
    val category: String = "",
    val faviconPath: String? = null,
    val isCustomIcon: Boolean = false,
    val isFavorite: Boolean = false,
    val openExternally: Boolean? = null, // null = follow global setting
    val savedUsername: String = "",
    val savedPassword: String = "",
    val entryType: String = TYPE_ADMIN,
    val createdAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L
) {
    companion object {
        const val TYPE_ADMIN = "ADMIN"
        const val TYPE_SITE = "SITE"
    }
}
