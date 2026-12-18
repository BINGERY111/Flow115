package com.flow115.app.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import com.flow115.app.data.model.QualityMode

/**
 * 3 实例 Media3 ExoPlayer 复用池：
 * 专门为抖音式 VerticalPager 上下滑动设计：
 * - 当前页立即播放，下一页 (N+1) 静默预热首帧，上一页 (N-1) 短暂保留；
 * - 极速起播 LoadControl（0.6s 即可渲染首帧）；
 * - 统一管理播放状态、首帧回调、尺寸变化与错误自动兜底。
 */
class FeedPlayerPool(
    context: Context,
    private val cacheHolder: VideoCacheHolder
) {
    private val appContext = context.applicationContext

    data class SlotCallbacks(
        val onFirstFrame: (pageIndex: Int) -> Unit,
        val onVideoSize: (pageIndex: Int, width: Int, height: Int) -> Unit,
        val onPlaybackState: (pageIndex: Int, state: Int, isPlaying: Boolean) -> Unit,
        val onError: (pageIndex: Int, error: PlaybackException) -> Unit,
        val onVideoEnded: (pageIndex: Int) -> Unit,
        val onUnsupportedAudio: (pageIndex: Int) -> Unit = {}
    )

    class PlayerSlot(
        val slotId: Int,
        val player: ExoPlayer
    ) {
        var boundPageIndex: Int = -1
        var boundPickCode: String = ""
        var boundUrl: String = ""
        var boundMode: QualityMode = QualityMode.INSTANT_M3U8
        var hasRenderedFirstFrame: Boolean = false
        var reportedUnsupportedAudio: Boolean = false
        var listener: Player.Listener? = null
    }

    private val mediaAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    private val slots: List<PlayerSlot> = List(POOL_SIZE) { id ->
        PlayerSlot(id, createExoPlayer())
    }

    private var callbacks: SlotCallbacks? = null
    private var activePageIndex: Int = -1
    private var globalRepeatOne: Boolean = true
    private var globalSpeed: Float = 1.0f
    private var isReleased: Boolean = false

    fun attachCallbacks(slotCallbacks: SlotCallbacks) {
        this.callbacks = slotCallbacks
    }

    fun setAutoAdvance(autoAdvance: Boolean) {
        globalRepeatOne = !autoAdvance
        val repeatMode = if (globalRepeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        slots.forEach { it.player.repeatMode = repeatMode }
    }

    fun setPlaybackSpeed(speed: Float) {
        globalSpeed = speed
        getPlayerForPage(activePageIndex)?.playbackParameters = PlaybackParameters(speed)
    }

    fun setTargetPage(pageIndex: Int) {
        if (isReleased || pageIndex < 0) return
        activePageIndex = pageIndex
    }

    fun getPlayerForPage(pageIndex: Int): ExoPlayer? {
        if (isReleased || pageIndex < 0) return null
        return slots.firstOrNull { it.boundPageIndex == pageIndex }?.player
    }

    fun hasFirstFrame(pageIndex: Int): Boolean {
        return slots.firstOrNull { it.boundPageIndex == pageIndex }?.hasRenderedFirstFrame == true
    }

    /**
     * 为指定页面分配并准备播放器：
     * 若已命中同 URL 的预热槽位则直接复用（零延迟秒开）。
     */
    fun bindAndPrepare(
        pageIndex: Int,
        pickCode: String,
        streamUrl: String,
        mode: QualityMode,
        autoPlay: Boolean,
        seekToMs: Long = 0L,
        forceReload: Boolean = false
    ): ExoPlayer? {
        if (isReleased) return null

        val existing = slots.firstOrNull { it.boundPageIndex == pageIndex }
        val slot = existing ?: pickSlotFor(pageIndex)

        val sameSource = !forceReload &&
            slot.boundPageIndex == pageIndex &&
            slot.boundPickCode == pickCode &&
            slot.boundUrl == streamUrl

        if (!sameSource) {
            rebindSlot(slot, pageIndex, pickCode, streamUrl, mode, seekToMs)
        } else if (seekToMs > 0L) {
            slot.player.seekTo(seekToMs)
        }

        if (autoPlay) {
            activatePage(pageIndex)
        } else {
            slot.player.playWhenReady = false
            slot.player.pause()
            slot.player.volume = 0f
            slot.player.setAudioAttributes(mediaAudioAttributes, false)
        }
        return slot.player
    }

    fun activatePage(pageIndex: Int) {
        if (isReleased) return
        activePageIndex = pageIndex
        // 先暂停并静音所有非当前槽位、释放它们的音频焦点，避免与当前视频抢占焦点
        slots.forEach { slot ->
            if (slot.boundPageIndex != pageIndex) {
                slot.player.playWhenReady = false
                slot.player.pause()
                slot.player.volume = 0f
                slot.player.setAudioAttributes(mediaAudioAttributes, false)
            }
        }
        // 最后恢复当前槽位音量、音频焦点并启动播放
        val target = slots.firstOrNull { it.boundPageIndex == pageIndex }?.player ?: return
        target.setAudioAttributes(mediaAudioAttributes, true)
        target.volume = 1f
        target.playbackParameters = PlaybackParameters(globalSpeed)
        target.repeatMode = if (globalRepeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        target.playWhenReady = true
        target.play()
    }

    fun togglePlayPause(pageIndex: Int): Boolean {
        if (isReleased) return false
        val player = getPlayerForPage(pageIndex) ?: return false
        val next = !player.playWhenReady
        if (next) {
            activatePage(pageIndex)
        } else {
            player.playWhenReady = false
            player.pause()
        }
        return next
    }

    fun isActivePlayWhenReady(pageIndex: Int): Boolean {
        if (isReleased) return false
        return getPlayerForPage(pageIndex)?.playWhenReady == true
    }

    fun pauseAll() {
        if (isReleased) return
        slots.forEach {
            it.player.playWhenReady = false
            it.player.pause()
            it.player.setAudioAttributes(mediaAudioAttributes, false)
        }
    }

    fun stopAll() {
        if (isReleased) return
        activePageIndex = -1
        slots.forEach {
            it.player.playWhenReady = false
            it.player.pause()
            it.player.volume = 0f
            it.player.setAudioAttributes(mediaAudioAttributes, false)
            it.player.stop()
        }
    }

    fun resumeActive() {
        if (isReleased || activePageIndex < 0) return
        if (getPlayerForPage(activePageIndex) != null) {
            activatePage(activePageIndex)
        }
    }

    fun currentPositionMs(pageIndex: Int): Long {
        return getPlayerForPage(pageIndex)?.currentPosition?.coerceAtLeast(0L) ?: 0L
    }

    fun durationMs(pageIndex: Int): Long {
        val d = getPlayerForPage(pageIndex)?.duration ?: C.TIME_UNSET
        return if (d == C.TIME_UNSET || d < 0L) 0L else d
    }

    fun seekTo(pageIndex: Int, positionMs: Long) {
        getPlayerForPage(pageIndex)?.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun releaseAll() {
        if (isReleased) return
        isReleased = true
        activePageIndex = -1
        callbacks = null
        slots.forEach { slot ->
            slot.listener?.let { slot.player.removeListener(it) }
            slot.listener = null
            slot.player.playWhenReady = false
            slot.player.volume = 0f
            slot.player.setAudioAttributes(mediaAudioAttributes, false)
            slot.player.stop()
            slot.player.clearMediaItems()
            slot.player.release()
        }
    }

    private fun pickSlotFor(targetPage: Int): PlayerSlot {
        // 1. 优先选尚未绑定的空闲槽位
        slots.firstOrNull { it.boundPageIndex == -1 }?.let { return it }
        // 2. 回收距离当前活跃页最远的槽位，绝不抢占当前活跃页
        return slots
            .filter { it.boundPageIndex != activePageIndex }
            .maxByOrNull { kotlin.math.abs(it.boundPageIndex - activePageIndex) }
            ?: slots.first()
    }

    private fun rebindSlot(
        slot: PlayerSlot,
        pageIndex: Int,
        pickCode: String,
        streamUrl: String,
        mode: QualityMode,
        seekToMs: Long
    ) {
        val player = slot.player
        slot.listener?.let { player.removeListener(it) }

        player.stop()
        player.clearMediaItems()

        slot.boundPageIndex = pageIndex
        slot.boundPickCode = pickCode
        slot.boundUrl = streamUrl
        slot.boundMode = mode
        slot.hasRenderedFirstFrame = false
        slot.reportedUnsupportedAudio = false

        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (slot.boundPageIndex == pageIndex) {
                    slot.hasRenderedFirstFrame = true
                    callbacks?.onFirstFrame(pageIndex)
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (slot.boundPageIndex == pageIndex && videoSize.width > 0 && videoSize.height > 0) {
                    callbacks?.onVideoSize(pageIndex, videoSize.width, videoSize.height)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (slot.boundPageIndex == pageIndex) {
                    callbacks?.onPlaybackState(pageIndex, playbackState, player.isPlaying)
                    if (playbackState == Player.STATE_ENDED && !globalRepeatOne) {
                        callbacks?.onVideoEnded(pageIndex)
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (slot.boundPageIndex == pageIndex) {
                    callbacks?.onPlaybackState(pageIndex, player.playbackState, isPlaying)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (slot.boundPageIndex == pageIndex) {
                    callbacks?.onError(pageIndex, error)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (slot.boundPageIndex != pageIndex || slot.reportedUnsupportedAudio) return
                val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                if (audioGroups.isNotEmpty() && audioGroups.none { it.isSupported }) {
                    slot.reportedUnsupportedAudio = true
                    callbacks?.onUnsupportedAudio(pageIndex)
                }
            }
        }
        slot.listener = listener
        player.addListener(listener)

        val cacheKey = "${pickCode}_${mode.name}"
        val mediaSource = cacheHolder.buildMediaSource(streamUrl, cacheKey)
        player.repeatMode = if (globalRepeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.setMediaSource(mediaSource, seekToMs.coerceAtLeast(0L))
        player.prepare()
    }

    private fun createExoPlayer(): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs
                35_000, // maxBufferMs
                600,    // bufferForPlaybackMs: 0.6s 极速秒开
                1_500   // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = DefaultRenderersFactory(appContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)

        return ExoPlayer.Builder(appContext, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(mediaAudioAttributes, false)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    companion object {
        private const val POOL_SIZE = 3
    }
}
