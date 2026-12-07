package com.flow115.app.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.flow115.app.data.network.NetworkClient
import com.flow115.app.data.network.SessionStore
import java.io.File

/**
 * 全局唯一的 Media3 磁盘缓存与数据源工厂：
 * - HLS (.m3u8) 使用直连 OkHttp + Chunkless Preparation 实现零延迟秒开，且避免缓存过期 m3u8 清单；
 * - 原画直链 (MP4/MKV) 使用 200MB LRU SimpleCache 边下边播，拖动进度与循环播放更稳更快。
 */
class VideoCacheHolder(
    context: Context,
    networkClient: NetworkClient
) {
    private val appContext = context.applicationContext

    private val okHttpDataSourceFactory: OkHttpDataSource.Factory =
        OkHttpDataSource.Factory(networkClient.mediaOkHttpClient)
            .setUserAgent(SessionStore.USER_AGENT)

    val simpleCache: SimpleCache by lazy {
        val cacheDir = File(appContext.cacheDir, "flow115_media_cache")
        val evictor = LeastRecentlyUsedCacheEvictor(200L * 1024L * 1024L)
        val dbProvider = StandaloneDatabaseProvider(appContext)
        SimpleCache(cacheDir, evictor, dbProvider)
    }

    private val progressiveCacheDataSourceFactory: DataSource.Factory by lazy {
        CacheDataSource.Factory()
            .setCache(simpleCache)
            .setUpstreamDataSourceFactory(okHttpDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun buildMediaSource(url: String, cacheKey: String): MediaSource {
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .setCustomCacheKey(cacheKey)
            .build()

        val lower = url.lowercase()
        return when {
            lower.contains(".m3u8") || lower.contains("/m3u8/") -> {
                HlsMediaSource.Factory(okHttpDataSourceFactory)
                    .setAllowChunklessPreparation(true)
                    .createMediaSource(mediaItem)
            }
            lower.startsWith("http://") || lower.startsWith("https://") -> {
                ProgressiveMediaSource.Factory(progressiveCacheDataSourceFactory)
                    .createMediaSource(mediaItem)
            }
            else -> {
                DefaultMediaSourceFactory(okHttpDataSourceFactory)
                    .createMediaSource(mediaItem)
            }
        }
    }

    fun clearDiskCache() {
        runCatching {
            simpleCache.keys.toList().forEach { key ->
                simpleCache.removeResource(key)
            }
        }
    }
}
