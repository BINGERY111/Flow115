package com.flow115.app.data.model

import androidx.compose.runtime.Immutable
import com.google.gson.annotations.SerializedName

@Immutable
data class FileItem(
    @SerializedName("cid") val categoryId: String = "",
    @SerializedName("pid") val parentId: String = "",
    @SerializedName("fid") val fileId: String = "",
    @SerializedName("n") val name: String = "",
    @SerializedName("pc") val pickCode: String = "",
    @SerializedName("ico") val ext: String = "",
    @SerializedName("s") val rawSize: String = "0",
    @SerializedName("m") val rawStar: Int = 0,
    @SerializedName("iv") val rawIsVideo: Int = 0,
    @SerializedName("vdi") val videoDefinition: Int = 0,
    @SerializedName("u") val thumbUrl: String = "",
    @SerializedName("te") val modifiedTime: String = "",
    @SerializedName("tp") val createTime: String = "",
    @SerializedName("t") val fallbackTime: String = "",
    @SerializedName("play_long") val playLongSeconds: Double = 0.0,
    @SerializedName("current_time") val watchedSeconds: Int = 0,
    @SerializedName("is_top") val isTop: Int = 0,
    @SerializedName("sha") val sha1: String = ""
) {
    val isFolder: Boolean
        get() = fileId.isEmpty()

    val isStarred: Boolean
        get() = rawStar == 1

    val sizeBytes: Long
        get() = rawSize.toLongOrNull() ?: 0L

    val createEpochSec: Long
        get() = createTime.toLongOrNull()
            ?: modifiedTime.toLongOrNull()
            ?: fallbackTime.toLongOrNull()
            ?: 0L

    val modifiedEpochSec: Long
        get() = modifiedTime.toLongOrNull()
            ?: createTime.toLongOrNull()
            ?: fallbackTime.toLongOrNull()
            ?: 0L

    val uniqueKey: String
        get() = fileId.ifEmpty { categoryId.ifEmpty { pickCode.ifEmpty { name } } }

    val isVideo: Boolean
        get() {
            if (isFolder) return false
            if (rawIsVideo == 1) return true
            val lowerExt = ext.lowercase().ifEmpty {
                name.substringAfterLast('.', "").lowercase()
            }
            return lowerExt in VIDEO_EXTENSIONS
        }

    val isPlayableVideo: Boolean
        get() = isVideo && pickCode.isNotBlank()

    val isImage: Boolean
        get() {
            if (isFolder) return false
            val lowerExt = ext.lowercase().ifEmpty {
                name.substringAfterLast('.', "").lowercase()
            }
            return lowerExt in IMAGE_EXTENSIONS
        }

    fun guessMimeType(): String {
        val lowerExt = ext.lowercase().ifEmpty {
            name.substringAfterLast('.', "").lowercase()
        }
        return when (lowerExt) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "flv" -> "video/x-flv"
            "ts", "m2ts" -> "video/mp2t"
            "3gp" -> "video/3gpp"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            else -> if (isVideo) "video/mp4" else "application/octet-stream"
        }
    }

    val progressFraction: Float
        get() = if (playLongSeconds > 1.0 && watchedSeconds > 0) {
            (watchedSeconds / playLongSeconds.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val qualityBadge: String
        get() = when (videoDefinition) {
            1 -> "标清"
            2 -> "高清"
            3 -> "超清"
            4 -> "1080P"
            5 -> "4K"
            100 -> "原画"
            else -> ""
        }

    fun formattedDuration(): String {
        val total = playLongSeconds.toLong()
        if (total <= 0L) return ""
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    fun formattedSize(): String {
        val b = sizeBytes
        if (b <= 0L) return ""
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            b >= gb -> "%.2f GB".format(b / gb)
            b >= mb -> "%.1f MB".format(b / mb)
            b >= kb -> "%.0f KB".format(b / kb)
            else -> "$b B"
        }
    }

    companion object {
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "mov", "avi", "wmv", "flv", "webm", "m4v", "ts", "m2ts", "rmvb", "3gp", "mpg", "mpeg"
        )
        private val IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif"
        )
    }
}

@Immutable
data class PathNode(
    @SerializedName("cid") val cid: String = "0",
    @SerializedName("name") val name: String = "根目录",
    @SerializedName("pid") val pid: String = "0"
)

@Immutable
data class FilesResponse(
    @SerializedName("state") val state: Boolean = false,
    @SerializedName("error") val error: String = "",
    @SerializedName("errNo", alternate = ["errno"]) val errNo: Int = 0,
    @SerializedName("data") val files: List<FileItem> = emptyList(),
    @SerializedName("cid") val cid: String = "0",
    @SerializedName("count") val count: Int = 0,
    @SerializedName("offset") val offset: Int = 0,
    @SerializedName("order") val order: String = "user_ptime",
    @SerializedName("is_asc") val isAsc: Int = 0,
    @SerializedName("path") val path: List<PathNode> = emptyList()
) {
    val isSuccess: Boolean
        get() = state && errNo == 0
}

@Immutable
data class BaseResponse(
    @SerializedName("state") val state: Boolean = false,
    @SerializedName("error") val error: String = "",
    @SerializedName("errno", alternate = ["errNo"]) val errNo: Int = 0
)

@Immutable
data class VideoInfoResponse(
    @SerializedName("state") val state: Boolean = false,
    @SerializedName("error") val error: String = "",
    @SerializedName("thumb_url") val thumbUrl: String = "",
    @SerializedName("width") val width: Int = 0,
    @SerializedName("height") val height: Int = 0,
    @SerializedName("video_url") val videoUrl: String = "",
    @SerializedName("origin_file_url") val originFileUrl: String = "",
    @SerializedName("play_long") val playLong: String = "",
    @SerializedName("pick_code") val pickCode: String = "",
    @SerializedName("file_name") val fileName: String = "",
    @SerializedName("file_size") val fileSize: String = "",
    @SerializedName("file_id") val fileId: String = "",
    @SerializedName("user_rotate") val userRotate: Int = 0,
    @SerializedName("download_url") val rawDownloadUrl: Any? = null
) {
    val downloadUrl: String
        get() = when (rawDownloadUrl) {
            is String -> rawDownloadUrl
            else -> ""
        }

    fun bestM3u8OrPlayableUrl(): String =
        videoUrl.ifBlank { originFileUrl.ifBlank { downloadUrl } }

    fun bestOriginalUrl(): String =
        originFileUrl.ifBlank { downloadUrl.ifBlank { videoUrl } }
}

@Immutable
data class UserProfile(
    @SerializedName("user_id") val userId: String = "",
    @SerializedName("user_name") val userName: String = "",
    @SerializedName("face") val avatarUrl: String = "",
    @SerializedName("expire") val vipExpireEpoch: Long = 0L
)

data class NavResponse(
    @SerializedName("state") val state: Boolean = false,
    @SerializedName("data") val data: UserProfile? = null
)

enum class SortOption(val apiField: String, val asc: Int, val label: String) {
    NEWEST("user_ptime", 0, "最新上传"),
    MODIFIED("user_utime", 0, "最近修改"),
    NAME_ASC("file_name", 1, "名称 A-Z"),
    SIZE_DESC("file_size", 0, "从大到小"),
    DURATION_DESC("local_duration", 0, "时长最长")
}

fun sortFileItems(
    items: List<FileItem>,
    sort: SortOption,
    isFolderList: Boolean = false
): List<FileItem> {
    if (items.size <= 1) return items
    return when (sort) {
        SortOption.NEWEST -> items.sortedWith(
            compareByDescending<FileItem> { it.createEpochSec }
                .thenByDescending { it.createTime }
                .thenBy { it.name.lowercase() }
        )

        SortOption.MODIFIED -> items.sortedWith(
            compareByDescending<FileItem> { it.modifiedEpochSec }
                .thenByDescending { it.modifiedTime }
                .thenBy { it.name.lowercase() }
        )

        SortOption.NAME_ASC -> items.sortedBy { it.name.lowercase() }

        SortOption.SIZE_DESC -> if (isFolderList) {
            items.sortedBy { it.name.lowercase() }
        } else {
            items.sortedWith(
                compareByDescending<FileItem> { it.sizeBytes }
                    .thenBy { it.name.lowercase() }
            )
        }

        SortOption.DURATION_DESC -> if (isFolderList) {
            items.sortedBy { it.name.lowercase() }
        } else {
            items.sortedWith(
                compareByDescending<FileItem> { it.playLongSeconds > 0.0 }
                    .thenByDescending { it.playLongSeconds }
                    .thenByDescending { it.sizeBytes }
            )
        }
    }
}

enum class QualityMode(val label: String, val shortLabel: String) {
    INSTANT_M3U8("极速秒开 (M3U8)", "极速"),
    ORIGINAL("原画直链", "原画")
}

enum class FeedSource {
    FOLDER,
    FAVORITES,
    SEARCH
}

enum class LibraryViewMode(val label: String) {
    GRID("图标"),
    LIST("列表")
}

/**
 * 115 多端独立登录通道：
 * 电脑端网页/115浏览器占用 web (A1)，手机官方 115 App 占用 android (B1) / ios (D1)。
 * Flow115 默认使用独立 TV 端 (tv / I1) 或 iPad / 管理端 / 小程序端，实现与电脑、手机官方客户端同时在线不互踢。
 */
enum class LoginClientChannel(
    val app: String,
    val ssoent: String,
    val label: String,
    val shortDesc: String,
    val supportsPassword: Boolean,
    val supportsQr: Boolean,
    val conflictsWithPc: Boolean
) {
    TV("tv", "I1", "TV 端", "独立电视端 · 不与电脑/手机冲突", true, true, false),
    IPAD("ipad", "H1", "iPad 端", "独立平板端 · 不与电脑/手机冲突", true, true, false),
    QANDROID("qandroid", "M1", "115管理端", "独立管理端 · 不与电脑/手机冲突", true, true, false),
    ALIPAY_MINI("alipaymini", "R2", "支付宝小程序", "扫码专属独立端 · 零冲突", false, true, false),
    WECHAT_MINI("wechatmini", "R1", "微信小程序", "扫码专属独立端 · 零冲突", false, true, false),
    ANDROID("android", "B1", "安卓端", "不踢电脑 · 可能与手机官方115冲突", true, true, false),
    WEB("web", "A1", "网页端", "会与电脑网页/115浏览器互踢", true, true, true);

    companion object {
        fun fromAppOrDefault(app: String?): LoginClientChannel =
            entries.firstOrNull { it.app.equals(app, ignoreCase = true) } ?: TV

        fun detectFromCookie(cookie: String): LoginClientChannel? {
            if (cookie.isBlank()) return null
            val uidVal = cookie.split(';')
                .map { it.trim() }
                .firstOrNull { it.startsWith("UID=", ignoreCase = true) }
                ?.substringAfter('=')
                ?.trim()
                .orEmpty()
            val parts = uidVal.split('_')
            if (parts.size < 2) return null
            return when (parts[1].uppercase()) {
                "I1" -> TV
                "H1" -> IPAD
                "M1" -> QANDROID
                "R2" -> ALIPAY_MINI
                "R1" -> WECHAT_MINI
                "B1" -> ANDROID
                "A1" -> WEB
                else -> null
            }
        }
    }
}

data class ResolvedStream(
    val url: String,
    val mode: QualityMode,
    val thumbUrl: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val isFallback: Boolean = false
)
