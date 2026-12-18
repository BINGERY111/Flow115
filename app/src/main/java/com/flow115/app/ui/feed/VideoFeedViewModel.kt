package com.flow115.app.ui.feed

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.flow115.app.data.download.MediaDownloadState
import com.flow115.app.data.download.VideoDownloadManager
import com.flow115.app.data.model.FeedSource
import com.flow115.app.data.model.FileItem
import com.flow115.app.data.model.QualityMode
import com.flow115.app.data.network.SessionStore
import com.flow115.app.data.repository.Flow115Repository
import com.flow115.app.player.FeedPlayerPool
import com.flow115.app.player.PlayQueueHolder
import com.flow115.app.player.VideoCacheHolder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PagePlaybackState(
    val hasFirstFrame: Boolean = false,
    val isBuffering: Boolean = true,
    val isPlaying: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val activeQuality: QualityMode = QualityMode.INSTANT_M3U8,
    val statusNotice: String? = null,
    val errorMessage: String? = null,
    val resumedFromMs: Long = 0L,
    val playerBindNonce: Int = 0
)

data class VideoFeedUiState(
    val queueTitle: String = "",
    val items: List<FileItem> = emptyList(),
    val initialIndex: Int = 0,
    val currentIndex: Int = 0,
    val pageStates: Map<Int, PagePlaybackState> = emptyMap(),
    val currentPositionMs: Long = 0L,
    val currentDurationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isLongPressFastForward: Boolean = false,
    val autoAdvance: Boolean = false,
    val hudAutoHideSec: Int = SessionStore.DEFAULT_HUD_AUTO_HIDE_SEC,
    val preferFillScreen: Boolean = false,
    val isLandscape: Boolean = false,
    val isCleanMode: Boolean = false,
    val isLoadingMore: Boolean = false,
    val toastMessage: String? = null,
    val downloads: Map<String, MediaDownloadState> = emptyMap()
)

class VideoFeedViewModel(
    appContext: Context,
    private val repository: Flow115Repository,
    private val sessionStore: SessionStore,
    private val playQueueHolder: PlayQueueHolder,
    videoCacheHolder: VideoCacheHolder,
    private val videoDownloadManager: VideoDownloadManager
) : ViewModel() {

    val playerPool = FeedPlayerPool(appContext, videoCacheHolder)

    private val _uiState = MutableStateFlow(VideoFeedUiState())
    val uiState: StateFlow<VideoFeedUiState> = _uiState.asStateFlow()

    private val _autoSwipeEvents = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val autoSwipeEvents: SharedFlow<Int> = _autoSwipeEvents.asSharedFlow()

    private val fallbackAttempted = HashSet<String>()
    private val resumedHandled = HashSet<String>()
    private val pageJobs = HashMap<Int, Job>()
    private var defaultQuality: QualityMode = QualityMode.INSTANT_M3U8
    private var progressPollingJob: Job? = null
    private var lastSettledIndex: Int = -1
    private var isDraggingProgress: Boolean = false
    @Volatile
    private var isHostActive: Boolean = true
    @Volatile
    private var isExiting: Boolean = false
    @Volatile
    private var wasPlayingBeforeHostPause: Boolean = true

    init {
        val initialQueue = playQueueHolder.queue.value
        _uiState.update {
            it.copy(
                queueTitle = initialQueue.title,
                items = initialQueue.items,
                initialIndex = initialQueue.initialIndex,
                currentIndex = initialQueue.initialIndex
            )
        }

        playerPool.attachCallbacks(
            FeedPlayerPool.SlotCallbacks(
                onFirstFrame = { pageIdx ->
                    updatePageState(pageIdx) {
                        it.copy(hasFirstFrame = true, isBuffering = false, statusNotice = null, errorMessage = null)
                    }
                },
                onVideoSize = { pageIdx, w, h ->
                    updatePageState(pageIdx) { it.copy(videoWidth = w, videoHeight = h) }
                },
                onPlaybackState = { pageIdx, state, isPlaying ->
                    updatePageState(pageIdx) {
                        it.copy(
                            isBuffering = state == Player.STATE_BUFFERING,
                            isPlaying = isPlaying
                        )
                    }
                },
                onError = { pageIdx, error ->
                    handlePlaybackError(pageIdx, error)
                },
                onVideoEnded = { pageIdx ->
                    if (_uiState.value.autoAdvance && pageIdx == _uiState.value.currentIndex) {
                        val next = pageIdx + 1
                        if (next < _uiState.value.items.size) {
                            _autoSwipeEvents.tryEmit(next)
                        }
                    }
                },
                onUnsupportedAudio = { pageIdx ->
                    val pageMode = _uiState.value.pageStates[pageIdx]?.activeQuality
                    if (!isExiting && pageMode == QualityMode.ORIGINAL && pageIdx == _uiState.value.currentIndex) {
                        val item = _uiState.value.items.getOrNull(pageIdx)
                        if (item != null) {
                            val resumePos = playerPool.currentPositionMs(pageIdx)
                            showToast("原画音轨暂不支持，已自动切至极速音轨")
                            preparePage(
                                pageIndex = pageIdx,
                                item = item,
                                mode = QualityMode.INSTANT_M3U8,
                                autoPlay = isHostActive,
                                forceApiResolve = false,
                                seekToMs = resumePos,
                                forceReload = true
                            )
                        }
                    }
                }
            )
        )

        viewModelScope.launch {
            defaultQuality = sessionStore.defaultQualityFlow.first()
            val autoAdv = sessionStore.autoAdvanceFlow.first()
            playerPool.setAutoAdvance(autoAdv)
            _uiState.update { it.copy(autoAdvance = autoAdv) }
            if (_uiState.value.items.isNotEmpty()) {
                onPageSettled(_uiState.value.initialIndex)
            }
        }

        // 保持队列增量更新与收藏状态同步
        viewModelScope.launch {
            playQueueHolder.queue.collect { q ->
                _uiState.update { it.copy(items = q.items, queueTitle = q.title) }
            }
        }
        viewModelScope.launch {
            videoDownloadManager.tasks.collect { map ->
                _uiState.update { it.copy(downloads = map) }
            }
        }
        viewModelScope.launch {
            sessionStore.hudAutoHideSecFlow.collect { sec ->
                _uiState.update { it.copy(hudAutoHideSec = sec) }
            }
        }

        startProgressPoller()
    }

    fun getPlayerForPage(pageIndex: Int): ExoPlayer? = playerPool.getPlayerForPage(pageIndex)

    fun onPageSettled(pageIndex: Int) {
        if (isExiting) return
        val items = _uiState.value.items
        if (pageIndex !in items.indices) return

        // 离开上一个视频时上报观看进度到 115
        if (lastSettledIndex in items.indices && lastSettledIndex != pageIndex) {
            val prevItem = items[lastSettledIndex]
            val prevPosSec = (playerPool.currentPositionMs(lastSettledIndex) / 1000L).toInt()
            if (prevPosSec >= 5) {
                viewModelScope.launch {
                    repository.syncWatchProgress(prevItem.pickCode, prevPosSec)
                }
            }
        }
        lastSettledIndex = pageIndex
        playerPool.setTargetPage(pageIndex)
        if (isHostActive) {
            wasPlayingBeforeHostPause = true
        }

        _uiState.update {
            it.copy(
                currentIndex = pageIndex,
                currentPositionMs = playerPool.currentPositionMs(pageIndex),
                currentDurationMs = playerPool.durationMs(pageIndex)
            )
        }

        val currentItem = items[pageIndex]
        val desiredQuality = _uiState.value.pageStates[pageIndex]?.activeQuality ?: defaultQuality
        val cloudResumeMs = computeResumePositionMs(currentItem)
        val initialSeekMs = if (cloudResumeMs > 0L && resumedHandled.add(currentItem.pickCode)) {
            updatePageState(pageIndex) { it.copy(resumedFromMs = cloudResumeMs) }
            cloudResumeMs
        } else {
            0L
        }
        preparePage(
            pageIndex = pageIndex,
            item = currentItem,
            mode = desiredQuality,
            autoPlay = true,
            forceApiResolve = false,
            seekToMs = initialSeekMs
        )

        // 克制的 N+1 单条静默预热：保证上滑秒开，同时不触发 115 频控
        val nextIndex = pageIndex + 1
        if (nextIndex in items.indices) {
            val nextItem = items[nextIndex]
            if (playerPool.getPlayerForPage(nextIndex) == null) {
                preparePage(nextIndex, nextItem, QualityMode.INSTANT_M3U8, autoPlay = false, forceApiResolve = false)
            }
        }

        // 接近队尾时无缝分页拉取同一文件夹/收藏夹的更多视频
        if (pageIndex >= items.size - 4 && playQueueHolder.queue.value.hasMore) {
            loadMoreQueueItems()
        }
    }

    private fun preparePage(
        pageIndex: Int,
        item: FileItem,
        mode: QualityMode,
        autoPlay: Boolean,
        forceApiResolve: Boolean,
        seekToMs: Long = 0L,
        forceReload: Boolean = false
    ) {
        if (isExiting) return
        pageJobs[pageIndex]?.cancel()
        pageJobs[pageIndex] = viewModelScope.launch {
            val existingPlayer = playerPool.getPlayerForPage(pageIndex)
            if (!forceReload && existingPlayer != null && !forceApiResolve &&
                _uiState.value.pageStates[pageIndex]?.activeQuality == mode &&
                _uiState.value.pageStates[pageIndex]?.errorMessage == null
            ) {
                if (seekToMs > 0L && existingPlayer.currentPosition < 3_000L) {
                    existingPlayer.seekTo(seekToMs)
                }
                if (autoPlay && isHostActive && !isExiting) {
                    playerPool.activatePage(pageIndex)
                } else if (autoPlay && !isHostActive) {
                    wasPlayingBeforeHostPause = true
                }
                return@launch
            }

            updatePageState(pageIndex) {
                it.copy(
                    isBuffering = true,
                    activeQuality = mode,
                    errorMessage = null,
                    statusNotice = if (mode == QualityMode.ORIGINAL) "正在获取原画直链..." else if (forceApiResolve) "正在切换备用线路..." else null
                )
            }

            repository.resolveStream(item, mode, forceApiResolve)
                .onSuccess { stream ->
                    if (isExiting) return@launch
                    val shouldPlayNow = autoPlay && isHostActive
                    if (autoPlay && !isHostActive) {
                        wasPlayingBeforeHostPause = true
                    }
                    playerPool.bindAndPrepare(
                        pageIndex = pageIndex,
                        pickCode = item.pickCode,
                        streamUrl = stream.url,
                        mode = stream.mode,
                        autoPlay = shouldPlayNow,
                        seekToMs = seekToMs,
                        forceReload = forceReload || forceApiResolve
                    )
                    updatePageState(pageIndex) {
                        it.copy(
                            activeQuality = stream.mode,
                            videoWidth = if (stream.width > 0) stream.width else it.videoWidth,
                            videoHeight = if (stream.height > 0) stream.height else it.videoHeight,
                            statusNotice = if (stream.isFallback) "已自动切至稳定线路" else null,
                            playerBindNonce = it.playerBindNonce + 1
                        )
                    }
                }
                .onFailure { err ->
                    if (isExiting) return@launch
                    updatePageState(pageIndex) {
                        it.copy(
                            isBuffering = false,
                            statusNotice = null,
                            errorMessage = err.message ?: "视频加载失败，点击重试"
                        )
                    }
                }
        }
    }

    private fun handlePlaybackError(pageIndex: Int, error: PlaybackException) {
        if (isExiting) return
        val items = _uiState.value.items
        val item = items.getOrNull(pageIndex) ?: return
        val fallbackKey = "${item.pickCode}_fallback"
        val isActive = pageIndex == _uiState.value.currentIndex

        if (fallbackAttempted.add(fallbackKey)) {
            val resumePos = playerPool.currentPositionMs(pageIndex)
            val currentMode = _uiState.value.pageStates[pageIndex]?.activeQuality ?: QualityMode.INSTANT_M3U8
            preparePage(
                pageIndex = pageIndex,
                item = item,
                mode = currentMode,
                autoPlay = isActive,
                forceApiResolve = true,
                seekToMs = resumePos,
                forceReload = true
            )
        } else {
            updatePageState(pageIndex) {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    statusNotice = null,
                    errorMessage = "播放异常 (${error.errorCodeName})，点此重试或切换原画"
                )
            }
        }
    }

    fun retryPage(pageIndex: Int) {
        val item = _uiState.value.items.getOrNull(pageIndex) ?: return
        val currentMode = _uiState.value.pageStates[pageIndex]?.activeQuality ?: defaultQuality
        preparePage(
            pageIndex = pageIndex,
            item = item,
            mode = currentMode,
            autoPlay = pageIndex == _uiState.value.currentIndex,
            forceApiResolve = true,
            seekToMs = playerPool.currentPositionMs(pageIndex),
            forceReload = true
        )
    }

    fun toggleQuality(pageIndex: Int) {
        val item = _uiState.value.items.getOrNull(pageIndex) ?: return
        val currentMode = _uiState.value.pageStates[pageIndex]?.activeQuality ?: QualityMode.INSTANT_M3U8
        val nextMode = if (currentMode == QualityMode.INSTANT_M3U8) {
            QualityMode.ORIGINAL
        } else {
            QualityMode.INSTANT_M3U8
        }
        val currentPos = playerPool.currentPositionMs(pageIndex)
        showToast(if (nextMode == QualityMode.ORIGINAL) "正在无缝切换至原画直链..." else "切换回极速秒开 M3U8")
        preparePage(
            pageIndex = pageIndex,
            item = item,
            mode = nextMode,
            autoPlay = true,
            forceApiResolve = nextMode == QualityMode.ORIGINAL,
            seekToMs = currentPos,
            forceReload = true
        )
    }

    fun togglePlayPause(pageIndex: Int) {
        if (isExiting) return
        val next = playerPool.togglePlayPause(pageIndex)
        if (pageIndex == _uiState.value.currentIndex) {
            wasPlayingBeforeHostPause = next
        }
    }

    fun cycleSpeed() {
        val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.75f)
        val cur = _uiState.value.playbackSpeed
        val next = speeds[(speeds.indexOf(cur) + 1) % speeds.size]
        _uiState.update { it.copy(playbackSpeed = next) }
        playerPool.setPlaybackSpeed(next)
    }

    fun setLongPressFastForward(active: Boolean) {
        if (_uiState.value.isLongPressFastForward == active) return
        _uiState.update { it.copy(isLongPressFastForward = active) }
        playerPool.setPlaybackSpeed(if (active) 2.0f else _uiState.value.playbackSpeed)
    }

    fun toggleAutoAdvance() {
        val next = !_uiState.value.autoAdvance
        _uiState.update { it.copy(autoAdvance = next) }
        playerPool.setAutoAdvance(next)
        viewModelScope.launch { sessionStore.setAutoAdvance(next) }
    }

    fun toggleFillScreen() {
        val next = !_uiState.value.preferFillScreen
        _uiState.update { it.copy(preferFillScreen = next) }
    }

    fun toggleCleanMode() {
        _uiState.update { it.copy(isCleanMode = !it.isCleanMode) }
    }

    fun setLandscape(landscape: Boolean) {
        _uiState.update { it.copy(isLandscape = landscape) }
    }

    fun onSeekStart() {
        isDraggingProgress = true
    }

    fun onSeekPreview(positionMs: Long) {
        _uiState.update { it.copy(currentPositionMs = positionMs) }
    }

    fun onSeekCommit(positionMs: Long) {
        isDraggingProgress = false
        val idx = _uiState.value.currentIndex
        playerPool.seekTo(idx, positionMs)
        _uiState.update { it.copy(currentPositionMs = positionMs) }
    }

    fun restartFromBeginning(pageIndex: Int) {
        playerPool.seekTo(pageIndex, 0L)
        updatePageState(pageIndex) { it.copy(resumedFromMs = 0L) }
        _uiState.update { it.copy(currentPositionMs = 0L) }
        showToast("已从头开始播放")
    }

    fun dismissResumePrompt(pageIndex: Int) {
        updatePageState(pageIndex) { it.copy(resumedFromMs = 0L) }
    }

    private fun computeResumePositionMs(item: FileItem): Long {
        if (item.watchedSeconds < 5) return 0L
        val totalSec = item.playLongSeconds
        if (totalSec > 10.0 && item.watchedSeconds >= totalSec * 0.95) return 0L
        return item.watchedSeconds * 1000L
    }

    fun toggleStar(pageIndex: Int, forceStarOnly: Boolean = false) {
        val item = _uiState.value.items.getOrNull(pageIndex) ?: return
        if (item.fileId.isBlank()) return
        val targetStar = if (forceStarOnly) true else !item.isStarred
        if (forceStarOnly && item.isStarred) return

        playQueueHolder.notifyStarChanged(item.fileId, targetStar)
        viewModelScope.launch {
            repository.toggleStar(item.fileId, targetStar)
                .onFailure { err ->
                    playQueueHolder.notifyStarChanged(item.fileId, !targetStar)
                    showToast(err.message ?: "收藏同步失败")
                }
        }
    }

    fun downloadVideo(pageIndex: Int) {
        val item = _uiState.value.items.getOrNull(pageIndex) ?: return
        val message = videoDownloadManager.startOrToggleDownload(item)
        showToast(message)
    }

    fun onHostPause() {
        if (isExiting) return
        val idx = _uiState.value.currentIndex
        if (isHostActive) {
            if (playerPool.getPlayerForPage(idx) != null) {
                wasPlayingBeforeHostPause = playerPool.isActivePlayWhenReady(idx)
            }
            isHostActive = false
        }
        playerPool.pauseAll()
        syncCurrentProgress(idx)
    }

    fun onHostResume() {
        if (isExiting || isHostActive) return
        isHostActive = true
        if (wasPlayingBeforeHostPause) {
            playerPool.resumeActive()
        }
    }

    /**
     * 退出视频流页面时立即同步静音/停止并取消所有预加载任务，避免过渡动画期间或退回列表后残留声音。
     */
    fun exitAndStop() {
        if (isExiting) return
        isExiting = true
        isHostActive = false
        wasPlayingBeforeHostPause = false
        val idx = _uiState.value.currentIndex
        syncCurrentProgress(idx)
        progressPollingJob?.cancel()
        pageJobs.values.forEach { it.cancel() }
        pageJobs.clear()
        playerPool.stopAll()
    }

    private fun syncCurrentProgress(idx: Int) {
        val item = _uiState.value.items.getOrNull(idx) ?: return
        val posSec = (playerPool.currentPositionMs(idx) / 1000L).toInt()
        if (posSec >= 5) {
            viewModelScope.launch { repository.syncWatchProgress(item.pickCode, posSec) }
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun loadMoreQueueItems() {
        if (_uiState.value.isLoadingMore) return
        val q = playQueueHolder.queue.value
        if (!q.hasMore) return
        _uiState.update { it.copy(isLoadingMore = true) }

        viewModelScope.launch {
            val res = when (q.source) {
                FeedSource.FAVORITES -> repository.loadFavorites(q.sortOption, offset = q.nextOffset)
                FeedSource.SEARCH -> repository.searchVideos(q.searchQuery, cid = q.folderCid, offset = q.nextOffset)
                FeedSource.FOLDER -> repository.loadFolder(q.folderCid, q.sortOption, offset = q.nextOffset)
            }
            res.onSuccess { resp ->
                val newVideos = resp.files.filter { it.isPlayableVideo }
                playQueueHolder.appendVideos(newVideos, q.nextOffset + resp.files.size, resp.count)
            }
            _uiState.update { it.copy(isLoadingMore = false) }
        }
    }

    private fun startProgressPoller() {
        progressPollingJob?.cancel()
        progressPollingJob = viewModelScope.launch {
            while (isActive) {
                if (!isDraggingProgress) {
                    val idx = _uiState.value.currentIndex
                    val pos = playerPool.currentPositionMs(idx)
                    val dur = playerPool.durationMs(idx)
                    if (pos != _uiState.value.currentPositionMs || dur != _uiState.value.currentDurationMs) {
                        _uiState.update { it.copy(currentPositionMs = pos, currentDurationMs = dur) }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun updatePageState(pageIndex: Int, transform: (PagePlaybackState) -> PagePlaybackState) {
        _uiState.update { state ->
            val current = state.pageStates[pageIndex] ?: PagePlaybackState(activeQuality = defaultQuality)
            state.copy(pageStates = state.pageStates + (pageIndex to transform(current)))
        }
    }

    private fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    override fun onCleared() {
        exitAndStop()
        playerPool.releaseAll()
        super.onCleared()
    }
}
