package com.flow115.app.data.update

import androidx.compose.runtime.Immutable
import com.google.gson.annotations.SerializedName
import java.io.File

@Immutable
data class UpdateManifest(
    @SerializedName("versionCode") val versionCode: Int = 0,
    @SerializedName("versionName") val versionName: String = "",
    @SerializedName("apkUrl") val apkUrl: String = "",
    @SerializedName("sha256") val sha256: String = "",
    @SerializedName("sizeBytes") val sizeBytes: Long = 0L,
    @SerializedName("publishedAt") val publishedAt: String = "",
    @SerializedName("changelog") val changelog: List<String> = emptyList()
) {
    fun isNewerThan(currentVersionCode: Int): Boolean =
        versionCode > currentVersionCode && apkUrl.isNotBlank()
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersionName: String) : UpdateState
    data class Available(val manifest: UpdateManifest) : UpdateState
    data class Downloading(
        val manifest: UpdateManifest,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : UpdateState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
    }

    data class Verifying(val manifest: UpdateManifest) : UpdateState
    data class ReadyToInstall(val manifest: UpdateManifest, val apkFile: File) : UpdateState
    data class Error(val message: String, val manifest: UpdateManifest? = null) : UpdateState
}

fun formatFileBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    return when {
        bytes >= mb -> "%.2f MB".format(bytes / mb)
        bytes >= kb -> "%.0f KB".format(bytes / kb)
        else -> "$bytes B"
    }
}

fun formatTransferSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return ""
    val kb = 1024.0
    val mb = kb * 1024.0
    return when {
        bytesPerSec >= mb -> "%.1f MB/s".format(bytesPerSec / mb)
        bytesPerSec >= kb -> "%.0f KB/s".format(bytesPerSec / kb)
        else -> "$bytesPerSec B/s"
    }
}
