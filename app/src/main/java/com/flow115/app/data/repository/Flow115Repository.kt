package com.flow115.app.data.repository

import com.flow115.app.data.model.FileItem
import com.flow115.app.data.model.FilesResponse
import com.flow115.app.data.model.LoginClientChannel
import com.flow115.app.data.model.NavResponse
import com.flow115.app.data.model.QualityMode
import com.flow115.app.data.model.ResolvedStream
import com.flow115.app.data.model.SortOption
import com.flow115.app.data.model.UserProfile
import com.flow115.app.data.model.VideoInfoResponse
import com.flow115.app.data.network.M115Crypto
import com.flow115.app.data.network.NetworkClient
import com.flow115.app.data.network.SessionStore
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

class Flow115Repository(
    private val networkClient: NetworkClient,
    private val sessionStore: SessionStore
) {
    private val api = networkClient.apiService
    private val gson = Gson()

    private data class CachedStream(
        val stream: ResolvedStream,
        val expiresAtMs: Long
    )

    // 内存缓存直链，避免上下滑动来回翻看时重复请求 115 接口触发频控
    private val streamCache = ConcurrentHashMap<String, CachedStream>()

    suspend fun verifyAndSaveCookie(
        cookie: String,
        preferredChannel: LoginClientChannel? = null
    ): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = cookie.trim()
            require(cleaned.isNotEmpty()) { "Cookie 不能为空" }

            val ts = System.currentTimeMillis() / 1000
            val req = Request.Builder()
                .url("https://my.115.com/?ct=ajax&ac=nav&_=$ts")
                .header("Cookie", cleaned)
                .header("User-Agent", SessionStore.USER_AGENT)
                .get()
                .build()

            networkClient.apiOkHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("验证失败: HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val nav = gson.fromJson(body, NavResponse::class.java)
                val profile = nav?.data ?: error("Cookie 无效或已过期，请重新登录")
                if (profile.userId.isBlank()) error("未能获取账号信息，请检查登录状态")
                sessionStore.saveSession(cleaned, profile, preferredChannel)
                profile
            }
        }
    }

    /**
     * 向 115 云端提交指定目录（或根目录 "0"）的排序方式，使后续分页 GET files 严格按新顺序返回
     */
    suspend fun applyCloudSortOrder(
        cid: String,
        sort: SortOption
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (sort == SortOption.DURATION_DESC) return@runCatching
            val resp = api.updateFolderOrder(
                mapOf(
                    "user_order" to sort.apiField,
                    "user_asc" to sort.asc.toString(),
                    "file_id" to cid.ifBlank { "0" },
                    "fc_mix" to "0"
                )
            )
            if (!resp.state) {
                error(resp.error.ifBlank { "云端排序更新失败" })
            }
        }
    }

    suspend fun loadFolder(
        cid: String,
        sort: SortOption,
        offset: Int = 0,
        limit: Int = 115
    ): Result<FilesResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val apiOrder = if (sort == SortOption.DURATION_DESC) SortOption.NEWEST.apiField else sort.apiField
            val apiAsc = if (sort == SortOption.DURATION_DESC) 0 else sort.asc
            val resp = api.getFiles(
                cid = cid,
                asc = apiAsc,
                order = apiOrder,
                limit = limit,
                offset = offset
            )
            if (!resp.isSuccess) {
                error(resp.error.ifBlank { "加载目录失败（错误码 ${resp.errNo}）" })
            }
            resp
        }
    }

    /**
     * 加载 115 原版收藏夹（星标文件与星标文件夹）
     * videoOnly=true 时传 type=4，只拉取星标视频避免被大量星标图片挤占分页；
     * videoOnly=false 时传 type=0，返回全部星标文件。
     */
    suspend fun loadFavorites(
        sort: SortOption,
        videoOnly: Boolean = true,
        offset: Int = 0,
        limit: Int = 115
    ): Result<FilesResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val apiOrder = when (sort) {
                SortOption.NEWEST, SortOption.DURATION_DESC -> "star_time"
                else -> sort.apiField
            }
            val resp = api.getStarredFiles(
                offset = offset,
                limit = limit,
                type = if (videoOnly) 4 else 0,
                asc = sort.asc,
                order = apiOrder
            )
            if (!resp.isSuccess) {
                error(resp.error.ifBlank { "加载收藏夹失败（错误码 ${resp.errNo}）" })
            }
            resp
        }
    }

    suspend fun searchVideos(
        query: String,
        cid: String = "0",
        videoOnly: Boolean = true,
        offset: Int = 0,
        limit: Int = 100
    ): Result<FilesResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = api.searchFiles(
                cid = cid,
                query = query.trim(),
                offset = offset,
                limit = limit,
                type = if (videoOnly) 4 else null
            )
            if (!resp.isSuccess) {
                error(resp.error.ifBlank { "搜索失败（错误码 ${resp.errNo}）" })
            }
            resp
        }
    }

    /**
     * 同步收藏/取消收藏到 115 原版星标
     */
    suspend fun toggleStar(fileId: String, targetStar: Boolean): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = api.setStar(fileId, if (targetStar) "1" else "0")
            if (!resp.state) error(resp.error.ifBlank { "收藏状态同步失败" })
            targetStar
        }
    }

    /**
     * 批量收藏/取消收藏到 115 原版星标（分批并发 4 条，兼顾速度与频控安全）。
     * 返回实际成功同步的文件 ID 集合。
     */
    suspend fun batchToggleStar(fileIds: List<String>, targetStar: Boolean): Set<String> = withContext(Dispatchers.IO) {
        val validIds = fileIds.filter { it.isNotBlank() }.distinct()
        if (validIds.isEmpty()) return@withContext emptySet()
        val starFlag = if (targetStar) "1" else "0"
        val succeeded = LinkedHashSet<String>()
        validIds.chunked(4).forEach { batch ->
            coroutineScope {
                val results = batch.map { id ->
                    async {
                        val ok = runCatching { api.setStar(id, starFlag).state }.getOrDefault(false)
                        if (ok) id else null
                    }
                }.awaitAll()
                results.filterNotNullTo(succeeded)
            }
        }
        succeeded
    }

    /**
     * 同步视频播放进度至 115 云端历史记录
     */
    suspend fun syncWatchProgress(pickCode: String, positionSeconds: Int) =
        withContext(Dispatchers.IO + NonCancellable) {
            if (pickCode.isBlank() || positionSeconds < 5) return@withContext
            runCatching {
                api.updateVideoHistory(
                    mapOf(
                        "op" to "update",
                        "pick_code" to pickCode,
                        "time" to positionSeconds.toString(),
                        "category" to "1",
                        "format" to "json"
                    )
                )
            }
        }

    /**
     * 默认秒开直拼地址：零额外 API 往返，Media3 直接以 Cookie + UA 起播。
     */
    fun buildInstantM3u8Url(pickCode: String): String =
        "https://115.com/api/video/m3u8/$pickCode.m3u8"

    /**
     * 根据画质模式解析视频播放流：
     * - INSTANT_M3U8：优先直接返回秒开 m3u8 地址（无需等待接口）；
     * - forceApiResolve = true 时（例如秒开失败兜底）：请求 115vod 视频接口并自动回退原画；
     * - ORIGINAL：优先走 proapi M115 加密直链，失败回退 115vod origin_file_url。
     */
    suspend fun resolveStream(
        item: FileItem,
        preferredMode: QualityMode,
        forceApiResolve: Boolean = false
    ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheKey = "${item.pickCode}_${preferredMode.name}_$forceApiResolve"
            val now = System.currentTimeMillis()
            streamCache[cacheKey]?.takeIf { it.expiresAtMs > now }?.let {
                return@runCatching it.stream
            }

            if (preferredMode == QualityMode.INSTANT_M3U8 && !forceApiResolve) {
                return@runCatching ResolvedStream(
                    url = buildInstantM3u8Url(item.pickCode),
                    mode = QualityMode.INSTANT_M3U8,
                    thumbUrl = item.thumbUrl
                )
            }

            if (preferredMode == QualityMode.ORIGINAL) {
                val direct = fetchOriginalDownloadUrl(item.pickCode, item.fileId)
                if (!direct.isNullOrBlank()) {
                    val stream = ResolvedStream(
                        url = direct,
                        mode = QualityMode.ORIGINAL,
                        thumbUrl = item.thumbUrl
                    )
                    streamCache[cacheKey] = CachedStream(stream, now + ORIGINAL_CACHE_TTL_MS)
                    return@runCatching stream
                }
            }

            // 请求 115vod 视频详情接口（兼容 M3U8 兜底 & 原画兜底）
            val info: VideoInfoResponse = api.getVideoInfo(item.pickCode)
            val resolvedUrl = if (preferredMode == QualityMode.ORIGINAL) {
                info.bestOriginalUrl()
            } else {
                info.bestM3u8OrPlayableUrl()
            }

            if (resolvedUrl.isNotBlank()) {
                val actualMode = if (resolvedUrl.contains(".m3u8", ignoreCase = true)) {
                    QualityMode.INSTANT_M3U8
                } else {
                    QualityMode.ORIGINAL
                }
                val stream = ResolvedStream(
                    url = resolvedUrl,
                    mode = actualMode,
                    thumbUrl = info.thumbUrl.ifBlank { item.thumbUrl },
                    width = info.width,
                    height = info.height,
                    isFallback = forceApiResolve
                )
                streamCache[cacheKey] = CachedStream(stream, now + M3U8_CACHE_TTL_MS)
                return@runCatching stream
            }

            // 终极兜底：再尝试一次原画直链
            val fallbackOriginal = fetchOriginalDownloadUrl(item.pickCode, item.fileId)
            if (!fallbackOriginal.isNullOrBlank()) {
                val stream = ResolvedStream(
                    url = fallbackOriginal,
                    mode = QualityMode.ORIGINAL,
                    thumbUrl = item.thumbUrl,
                    isFallback = true
                )
                streamCache[cacheKey] = CachedStream(stream, now + ORIGINAL_CACHE_TTL_MS)
                return@runCatching stream
            }

            error(info.error.ifBlank { "视频解析失败，可能尚未完成云端转码或需验证" })
        }
    }

    /**
     * 为下载器获取原始文件直链（优先 proapi M115 原画直链，视频失败时回退 115vod origin_file_url）。
     */
    suspend fun resolveDirectDownloadUrl(item: FileItem): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(item.pickCode.isNotBlank()) { "缺少文件提取码，无法下载" }
            val proUrl = fetchOriginalDownloadUrl(item.pickCode, item.fileId)
            if (!proUrl.isNullOrBlank()) return@runCatching proUrl

            if (item.isVideo) {
                val info = api.getVideoInfo(item.pickCode)
                val fallback = info.originFileUrl.ifBlank { info.downloadUrl }
                if (fallback.isNotBlank()) return@runCatching fallback
            }
            error("获取原文件直链失败，请稍后重试或检查登录状态")
        }
    }

    private fun fetchOriginalDownloadUrl(pickCode: String, fileId: String): String? = runCatching {
        val tm = System.currentTimeMillis() / 1000
        val encoded = M115Crypto.encode(pickCode, tm)
        val body = FormBody.Builder().add("data", encoded.data).build()
        val req = Request.Builder()
            .url("https://proapi.115.com/app/chrome/downurl?t=$tm")
            .header("Cookie", sessionStore.currentCookie)
            .header("User-Agent", SessionStore.USER_AGENT)
            .post(body)
            .build()

        networkClient.apiOkHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val raw = resp.body?.string().orEmpty()
            val root = JsonParser.parseString(raw).asJsonObject
            val encryptedData = root.get("data")?.asString ?: return null
            val decoded = M115Crypto.decode(encryptedData, encoded.key)
            val decodedObj = JsonParser.parseString(decoded).asJsonObject
            val fileObj = if (fileId.isNotBlank() && decodedObj.has(fileId)) {
                decodedObj.getAsJsonObject(fileId)
            } else {
                decodedObj.entrySet().firstOrNull()?.value?.asJsonObject
            } ?: return null

            val urlElem = fileObj.get("url")
            if (urlElem != null && urlElem.isJsonObject) {
                urlElem.asJsonObject.get("url")?.asString
            } else null
        }
    }.getOrNull()

    fun clearStreamCache() {
        streamCache.clear()
    }

    companion object {
        private const val M3U8_CACHE_TTL_MS = 12 * 60 * 1000L
        private const val ORIGINAL_CACHE_TTL_MS = 20 * 60 * 1000L
    }
}
