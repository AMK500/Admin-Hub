package com.alladmin.hub.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(val progress: Float, val downloadedBytes: Long, val totalBytes: Long) : DownloadState
    data class Completed(val apkFile: File) : DownloadState
    data class Failed(val message: String) : DownloadState
}

class ApkDownloader(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {

    fun download(apkUrl: String): Flow<DownloadState> = flow {
        emit(DownloadState.Downloading(0f, 0L, 0L))
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val destination = File(updatesDir, "adminhub-update.apk")
            if (destination.exists()) destination.delete()

            val request = Request.Builder()
                .url(apkUrl)
                .header("Accept", "application/octet-stream")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(DownloadState.Failed("تعذر تحميل التحديث (كود ${response.code})."))
                    return@flow
                }
                val body = response.body ?: run {
                    emit(DownloadState.Failed("ملف التحديث فارغ."))
                    return@flow
                }

                val totalBytes = body.contentLength()
                var downloaded = 0L
                var lastEmitTime = 0L

                body.byteStream().use { input ->
                    FileOutputStream(destination).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime >= 120L) {
                                val progress = if (totalBytes > 0) downloaded.toFloat() / totalBytes else 0f
                                emit(DownloadState.Downloading(progress.coerceIn(0f, 1f), downloaded, totalBytes))
                                lastEmitTime = now
                            }
                        }
                        output.flush()
                    }
                }
                emit(DownloadState.Downloading(1f, downloaded, if (totalBytes > 0) totalBytes else downloaded))
                emit(DownloadState.Completed(destination))
            }
        } catch (e: Exception) {
            emit(DownloadState.Failed("فشل التحميل: ${e.localizedMessage ?: "خطأ غير متوقع"}"))
        }
    }.flowOn(Dispatchers.IO)

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchInstaller(apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}
