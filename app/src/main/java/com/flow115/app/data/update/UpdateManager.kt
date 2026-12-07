package com.flow115.app.data.update

import android.content.Context
import com.flow115.app.BuildConfig
import com.flow115.app.data.network.SessionStore
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Flow115 应用内 OTA 自动更新管理器：
 * - 拉取云端 latest.json 版本清单（不携带 115 Cookie）；
 * - 支持实时流式下载进度百分比、已下载体积与瞬时网速；
 * - 自动校验 APK 文件头（防网页拦截页）与 SHA-256 哈希；
 * - 配合 FileProvider 与固定签名证书实现无缝覆盖升级。
 */
class UpdateManager(
    context: Context,
    private val sessionStore: SessionStore
) {
    private val appContext = context.applicationContext
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // 独立纯净 OkHttpClient：严禁携带 115 Cookie，自动跟随 Google Drive / 镜像重定向
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _dialogVisible = MutableStateFlow(false)
    val dialogVisible: StateFlow<Boolean> = _dialogVisible.asStateFlow()

    private var downloadJob: Job? = null

    fun showDialog() {
        _dialogVisible.value = true
    }

    fun dismissDialog(rememberSkip: Boolean = false) {
        _dialogVisible.value = false
        val current = _state.value
        if (rememberSkip && current is UpdateState.Available) {
            scope.launch { sessionStore.setDismissedVersionCode(current.manifest.versionCode) }
        }
        if (current is UpdateState.UpToDate || current is UpdateState.Error) {
            _state.value = UpdateState.Idle
        }
    }

    /**
     * 拉取远端最新清单（可供前台启动检查、手动检查及后台 WorkManager 复用）。
     * 针对 github.com 链接自动启用「直连 + 国内镜像加速」多线路容灾。
     */
    suspend fun fetchRemoteManifest(): Result<UpdateManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val manifestUrl = sessionStore.getUpdateManifestUrl().trim()
            require(manifestUrl.startsWith("http://") || manifestUrl.startsWith("https://")) {
                "尚未配置有效的更新清单地址，可在设置中填写"
            }

            val candidates = buildCandidateUrls(manifestUrl)
            var lastError: Throwable? = null

            for (candidateUrl in candidates) {
                try {
                    val req = Request.Builder()
                        .url(candidateUrl)
                        .header("Cache-Control", "no-cache")
                        .header("Accept", "application/json")
                        .header("User-Agent", "Flow115-Updater/${BuildConfig.VERSION_NAME}")
                        .get()
                        .build()

                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val body = resp.body?.string().orEmpty().trim()
                        if (!body.startsWith("{")) error("返回内容非有效 JSON")
                        val manifest = gson.fromJson(body, UpdateManifest::class.java)
                            ?: error("无法解析版本清单")
                        if (manifest.versionCode <= 0 || manifest.apkUrl.isBlank()) {
                            error("版本清单缺少有效版本号或下载地址")
                        }
                        return@runCatching manifest
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    lastError = e
                }
            }
            throw (lastError ?: IllegalStateException("所有更新线路均暂不可达，请检查网络"))
        }
    }

    fun checkForUpdates(manual: Boolean, forceOpenIfAvailable: Boolean = false) {
        if (_state.value is UpdateState.Downloading || _state.value is UpdateState.Verifying) {
            if (manual || forceOpenIfAvailable) _dialogVisible.value = true
            return
        }
        scope.launch {
            if (manual) {
                _state.value = UpdateState.Checking
                _dialogVisible.value = true
            }
            fetchRemoteManifest()
                .onSuccess { manifest ->
                    if (manifest.isNewerThan(BuildConfig.VERSION_CODE)) {
                        val dismissed = sessionStore.getDismissedVersionCode()
                        _state.value = UpdateState.Available(manifest)
                        if (manual || forceOpenIfAvailable || dismissed < manifest.versionCode) {
                            _dialogVisible.value = true
                        }
                    } else if (manual) {
                        _state.value = UpdateState.UpToDate(BuildConfig.VERSION_NAME)
                    }
                }
                .onFailure { err ->
                    if (manual) {
                        _state.value = UpdateState.Error(err.message ?: "检查更新失败，请检查网络连接")
                        _dialogVisible.value = true
                    }
                }
        }
    }

    fun startDownload(manifest: UpdateManifest) {
        downloadJob?.cancel()
        _dialogVisible.value = true
        downloadJob = scope.launch {
            val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
            // 清理旧版本缓存 APK，保持磁盘轻量
            updatesDir.listFiles()?.forEach { old ->
                if (!old.name.contains("build${manifest.versionCode}")) old.delete()
            }

            val finalFile = File(updatesDir, "Flow115-v${manifest.versionName}-build${manifest.versionCode}.apk")
            // 若本地已缓存完整且哈希一致的 APK，直接秒进安装
            if (finalFile.exists() && isValidApk(finalFile, manifest.sha256)) {
                _state.value = UpdateState.ReadyToInstall(manifest, finalFile)
                return@launch
            }

            val tmpFile = File(updatesDir, "${finalFile.name}.tmp")
            if (tmpFile.exists()) tmpFile.delete()

            try {
                _state.value = UpdateState.Downloading(
                    manifest = manifest,
                    downloadedBytes = 0L,
                    totalBytes = manifest.sizeBytes,
                    speedBytesPerSec = 0L
                )

                val downloadCandidates = buildCandidateUrls(manifest.apkUrl)
                var downloadedOk = false
                var lastDownloadErr: Throwable? = null

                for (candidateApkUrl in downloadCandidates) {
                    if (tmpFile.exists()) tmpFile.delete()
                    try {
                        val req = Request.Builder()
                            .url(candidateApkUrl)
                            .header("Accept", "application/vnd.android.package-archive,*/*")
                            .header("User-Agent", "Flow115-Updater/${BuildConfig.VERSION_NAME}")
                            .get()
                            .build()

                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("下载失败 (HTTP ${resp.code})")
                            val body = resp.body ?: error("服务器未返回安装包数据")
                            val contentLength = body.contentLength().takeIf { it > 0L } ?: manifest.sizeBytes

                            body.byteStream().use { input ->
                                FileOutputStream(tmpFile).use { output ->
                                    val buffer = ByteArray(16 * 1024)
                                    var downloaded = 0L
                                    var lastEmitMs = System.currentTimeMillis()
                                    var lastEmitBytes = 0L

                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read == -1) break
                                        output.write(buffer, 0, read)
                                        downloaded += read

                                        val now = System.currentTimeMillis()
                                        val elapsed = now - lastEmitMs
                                        if (elapsed >= 120L) {
                                            val deltaBytes = downloaded - lastEmitBytes
                                            val speed = if (elapsed > 0L) (deltaBytes * 1000L) / elapsed else 0L
                                            _state.value = UpdateState.Downloading(
                                                manifest = manifest,
                                                downloadedBytes = downloaded,
                                                totalBytes = contentLength.coerceAtLeast(downloaded),
                                                speedBytesPerSec = speed
                                            )
                                            lastEmitMs = now
                                            lastEmitBytes = downloaded
                                        }
                                    }
                                    output.flush()
                                }
                            }
                        }

                        if (!hasZipMagicHeader(tmpFile)) {
                            tmpFile.delete()
                            error("线路返回内容非 APK，自动尝试下一线路")
                        }
                        downloadedOk = true
                        break
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Throwable) {
                        tmpFile.delete()
                        lastDownloadErr = e
                    }
                }

                if (!downloadedOk) {
                    throw (lastDownloadErr ?: IllegalStateException("所有下载线路均失败，请稍后重试"))
                }

                _state.value = UpdateState.Verifying(manifest)
                if (manifest.sha256.isNotBlank()) {
                    val actualSha = computeSha256(tmpFile)
                    if (!actualSha.equals(manifest.sha256.trim(), ignoreCase = true)) {
                        tmpFile.delete()
                        error("安装包校验失败（SHA-256 不匹配），已阻止安装以保护安全")
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!tmpFile.renameTo(finalFile)) {
                    tmpFile.copyTo(finalFile, overwrite = true)
                    tmpFile.delete()
                }
                _state.value = UpdateState.ReadyToInstall(manifest, finalFile)
            } catch (ce: CancellationException) {
                tmpFile.delete()
                _state.value = UpdateState.Available(manifest)
                throw ce
            } catch (e: Exception) {
                tmpFile.delete()
                _state.value = UpdateState.Error(e.message ?: "下载失败，请重试", manifest)
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    private fun isValidApk(file: File, expectedSha256: String): Boolean {
        if (!file.exists() || file.length() < 1024L || !hasZipMagicHeader(file)) return false
        if (expectedSha256.isBlank()) return true
        return computeSha256(file).equals(expectedSha256.trim(), ignoreCase = true)
    }

    private fun hasZipMagicHeader(file: File): Boolean = runCatching {
        FileInputStream(file).use { fis ->
            val header = ByteArray(4)
            fis.read(header) == 4 &&
                header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }
    }.getOrDefault(false)

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private val GITHUB_MIRROR_PREFIXES = listOf(
            "https://ghfast.top/",
            "https://gh-proxy.com/"
        )

        /**
         * 针对 GitHub Release / Raw 链接生成多线路候选列表：
         * 优先直连 GitHub，若无梯子超时/失败则自动降级走国内加速镜像，下载完成后强制 SHA-256 校验防篡改。
         */
        fun buildCandidateUrls(rawUrl: String): List<String> {
            val trimmed = rawUrl.trim()
            if (!trimmed.startsWith("https://github.com/") && !trimmed.startsWith("https://raw.githubusercontent.com/")) {
                return listOf(trimmed)
            }
            return buildList {
                add(trimmed)
                GITHUB_MIRROR_PREFIXES.forEach { prefix -> add(prefix + trimmed) }
            }
        }
    }
}
