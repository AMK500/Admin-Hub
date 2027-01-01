package com.alladmin.hub.data.remote

import com.alladmin.hub.BuildConfig
import com.alladmin.hub.domain.VersionComparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

data class UpdateInfo(
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
    val isUpdateAvailable: Boolean
)

sealed interface UpdateCheckResult {
    data class Success(val info: UpdateInfo) : UpdateCheckResult
    data class RepoNotConfigured(val message: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

class GitHubUpdateService(
    private val client: OkHttpClient = defaultClient(),
    private val json: Json = Json { ignoreUnknownKeys = true }
) {

    suspend fun checkLatestRelease(repoPath: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanedRepo = repoPath.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')

        if (cleanedRepo.isBlank() || !cleanedRepo.contains("/")) {
            return@withContext UpdateCheckResult.RepoNotConfigured(
                "لم يتم تحديد مستودع GitHub بعد. أضفه بصيغة owner/repo في الإعدادات."
            )
        }

        val apiUrl = "https://api.github.com/repos/$cleanedRepo/releases/latest"
        try {
            val request = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AdminHub/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                when {
                    response.code == 404 -> return@withContext UpdateCheckResult.Error(
                        "لم يتم العثور على إصدار منشور في ($cleanedRepo)."
                    )
                    !response.isSuccessful -> return@withContext UpdateCheckResult.Error(
                        "تعذر الاتصال بـ GitHub (كود ${response.code})."
                    )
                }

                val body = response.body?.string()
                    ?: return@withContext UpdateCheckResult.Error("استجابة فارغة من GitHub.")
                val dto = json.decodeFromString<GitHubReleaseDto>(body)
                val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                val remoteVersion = dto.tagName.ifBlank { dto.name }
                val isNewer = VersionComparator.isNewer(remoteVersion, BuildConfig.VERSION_NAME)

                UpdateCheckResult.Success(
                    UpdateInfo(
                        versionName = remoteVersion,
                        title = dto.name.ifBlank { remoteVersion },
                        releaseNotes = dto.body.ifBlank { "لا توجد ملاحظات مرفقة بهذا الإصدار." },
                        htmlUrl = dto.htmlUrl,
                        apkDownloadUrl = apkAsset?.downloadUrl,
                        apkSizeBytes = apkAsset?.size ?: 0L,
                        isUpdateAvailable = isNewer
                    )
                )
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error("فشل التحقق من التحديثات: ${e.localizedMessage ?: "خطأ في الشبكة"}")
        }
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
