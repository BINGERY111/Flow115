package com.flow115.app.data.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.flow115.app.data.model.FileItem
import com.flow115.app.data.network.NetworkClient
import com.flow115.app.data.repository.Flow115Repository
import com.flow115.app.data.update.formatFileBytes
import com.flow115.app.data.update.formatTransferSpeed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

sealed interface MediaDownloadState {
    data object Resolving : MediaDownloadState
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : MediaDownloadState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
        val percent: Int
            get() = if (progress >= 0f) (progress * 100).toInt().coerceIn(0, 100) else 0
    }

    data class Completed(val locationHint: String) : MediaDownloadState
    data class Failed(val message: String) : MediaDownloadState
}

/**
 * 后台常驻 115 原画视频/文件下载管理器：
 * - 切到下一个视频或退出播放页后依然持续在后台下载；
 * - Android 10+ 通过 MediaStore 写入 Movies/Flow115（视频自动进入相册）或 Download/Flow115（其他文件），免存储权限弹窗；
 * - 同步在系统通知栏实时更新下载进度与网速。
 */
class VideoDownloadManager(
    context: Context,
    private val repository: Flow115Repository,
    private val networkClient: NetworkClient
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _tasks = MutableStateFlow<Map<String, MediaDownloadState>>(emptyMap())
    val tasks: StateFlow<Map<String, MediaDownloadState>> = _tasks.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()

    init {
        ensureNotificationChannel()
    }

    fun startOrToggleDownload(item: FileItem): String {
        val key = item.pickCode.ifBlank { item.uniqueKey }
        val current = _tasks.value[key]
        if (current is MediaDownloadState.Resolving || current is MediaDownloadState.Downloading) {
            cancelDownload(key)
            return "已取消下载：${item.name}"
        }
        if (current is MediaDownloadState.Completed) {
            return "已保存至 ${current.locationHint}"
        }

        val notifId = 22000 + (abs(key.hashCode()) % 10000)
        updateTask(key, MediaDownloadState.Resolving)
        notifyProgress(notifId, item.name, "正在解析 115 原画直链...", -1, ongoing = true)

        val job = scope.launch {
            var pendingUri: Uri? = null
            var legacyFile: File? = null
            try {
                val url = repository.resolveDirectDownloadUrl(item).getOrThrow()
                val mime = item.guessMimeType()
                val safeName = sanitizeFileName(item.name.ifBlank { "Flow115_${item.pickCode}.mp4" })

                val req = Request.Builder()
                    .url(url)
                    .get()
                    .build()

                networkClient.mediaOkHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("下载失败 (HTTP ${resp.code})")
                    val body = resp.body ?: error("未收到文件数据流")
                    val totalBytes = body.contentLength().takeIf { it > 0L } ?: item.sizeBytes

                    val target = openOutputTarget(safeName, mime, item.isVideo)
                    pendingUri = target.mediaStoreUri
                    legacyFile = target.legacyFile

                    updateTask(key, MediaDownloadState.Downloading(0L, totalBytes, 0L))

                    body.byteStream().use { input ->
                        target.stream.use { output ->
                            val buffer = ByteArray(32 * 1024)
                            var downloaded = 0L
                            var lastUiMs = System.currentTimeMillis()
                            var lastNotifMs = lastUiMs
                            var lastBytes = 0L

                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read

                                val now = System.currentTimeMillis()
                                val elapsed = now - lastUiMs
                                if (elapsed >= 180L) {
                                    val speed = ((downloaded - lastBytes) * 1000L) / elapsed.coerceAtLeast(1L)
                                    val state = MediaDownloadState.Downloading(
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes.coerceAtLeast(downloaded),
                                        speedBytesPerSec = speed
                                    )
                                    updateTask(key, state)
                                    lastUiMs = now
                                    lastBytes = downloaded

                                    if (now - lastNotifMs >= 600L) {
                                        val detail = buildString {
                                            append("${state.percent}% · ${formatFileBytes(downloaded)}")
                                            if (state.totalBytes > 0L) append(" / ${formatFileBytes(state.totalBytes)}")
                                            val spd = formatTransferSpeed(speed)
                                            if (spd.isNotEmpty()) append(" · $spd")
                                        }
                                        notifyProgress(notifId, safeName, detail, state.percent, ongoing = true)
                                        lastNotifMs = now
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (pendingUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val doneValues = ContentValues().apply {
                            put(MediaStore.MediaColumns.IS_PENDING, 0)
                        }
                        appContext.contentResolver.update(pendingUri!!, doneValues, null, null)
                        pendingUri = null
                    }
                    if (legacyFile != null) {
                        MediaScannerConnection.scanFile(
                            appContext,
                            arrayOf(legacyFile!!.absolutePath),
                            arrayOf(mime),
                            null
                        )
                    }

                    updateTask(key, MediaDownloadState.Completed(target.locationHint))
                    notifyCompleted(notifId, safeName, target.locationHint)
                }
            } catch (ce: CancellationException) {
                cleanupIncomplete(pendingUri, legacyFile)
                removeTask(key)
                cancelNotification(notifId)
                throw ce
            } catch (e: Exception) {
                cleanupIncomplete(pendingUri, legacyFile)
                val msg = e.message ?: "下载失败"
                updateTask(key, MediaDownloadState.Failed(msg))
                notifyFailed(notifId, item.name, msg)
            } finally {
                activeJobs.remove(key)
            }
        }
        activeJobs[key] = job
        return "开始后台下载原画：${item.name}"
    }

    fun cancelDownload(pickCode: String) {
        activeJobs.remove(pickCode)?.cancel()
    }

    private data class OutputTarget(
        val stream: OutputStream,
        val mediaStoreUri: Uri?,
        val legacyFile: File?,
        val locationHint: String
    )

    private fun openOutputTarget(fileName: String, mimeType: String, isVideo: Boolean): OutputTarget {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            }
            val relativePath = if (isVideo) {
                "${Environment.DIRECTORY_MOVIES}/Flow115"
            } else {
                "${Environment.DIRECTORY_DOWNLOADS}/Flow115"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = appContext.contentResolver.insert(collection, values)
                ?: error("无法创建本地保存文件")
            val os = appContext.contentResolver.openOutputStream(uri)
                ?: error("无法打开文件写入流")
            val hint = if (isVideo) "相册 Movies/Flow115" else "下载 Download/Flow115"
            return OutputTarget(os, uri, null, hint)
        } else {
            val baseDir = appContext.getExternalFilesDir(
                if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_DOWNLOADS
            ) ?: appContext.cacheDir
            val folder = File(baseDir, "Flow115").apply { mkdirs() }
            val outFile = uniqueFile(folder, fileName)
            val hint = outFile.parentFile?.name ?: "Flow115"
            return OutputTarget(FileOutputStream(outFile), null, outFile, hint)
        }
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$index$ext")
            index++
        }
        return candidate
    }

    private fun cleanupIncomplete(uri: Uri?, file: File?) {
        runCatching {
            if (uri != null) appContext.contentResolver.delete(uri, null, null)
            if (file != null && file.exists()) file.delete()
        }
    }

    private fun updateTask(key: String, state: MediaDownloadState) {
        _tasks.update { it + (key to state) }
    }

    private fun removeTask(key: String) {
        _tasks.update { it - key }
    }

    private fun ensureNotificationChannel() {
        val mgr = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Flow115 视频下载进度",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "显示正在后台下载的 115 视频实时进度"
        }
        mgr.createNotificationChannel(channel)
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun notifyProgress(id: Int, title: String, content: String, percent: Int, ongoing: Boolean) {
        if (!canPostNotifications()) return
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(content)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (percent in 0..100) {
            builder.setProgress(100, percent, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        runCatching { NotificationManagerCompat.from(appContext).notify(id, builder.build()) }
    }

    private fun notifyCompleted(id: Int, title: String, location: String) {
        if (!canPostNotifications()) return
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("下载完成：$title")
            .setContentText("已保存至 $location")
            .setAutoCancel(true)
            .setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(appContext).notify(id, notification) }
    }

    private fun notifyFailed(id: Int, title: String, reason: String) {
        if (!canPostNotifications()) return
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("下载失败：$title")
            .setContentText(reason)
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
        runCatching { NotificationManagerCompat.from(appContext).notify(id, notification) }
    }

    private fun cancelNotification(id: Int) {
        runCatching { NotificationManagerCompat.from(appContext).cancel(id) }
    }

    companion object {
        private const val CHANNEL_ID = "flow115_media_downloads"

        fun sanitizeFileName(raw: String): String {
            return raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "Flow115_video.mp4" }
        }
    }
}
