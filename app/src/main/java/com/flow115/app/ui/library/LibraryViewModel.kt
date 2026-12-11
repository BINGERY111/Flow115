package com.flow115.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flow115.app.data.download.DownloadTaskRecord
import com.flow115.app.data.download.MediaDownloadState
import com.flow115.app.data.download.VideoDownloadManager
import com.flow115.app.data.model.FeedSource
import com.flow115.app.data.model.FileItem
import com.flow115.app.data.model.LibraryViewMode
import com.flow115.app.data.model.LoginClientChannel
import com.flow115.app.data.model.PathNode
import com.flow115.app.data.model.QualityMode
import com.flow115.app.data.model.SortOption
import com.flow115.app.data.model.UserProfile
import com.flow115.app.data.model.sortFileItems
import com.flow115.app.data.network.SessionStore
import com.flow115.app.data.repository.Flow115Repository
import com.flow115.app.player.PlayQueueHolder
import com.flow115.app.player.PlayQueueState
import com.flow115.app.player.VideoCacheHolder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryTab(val label: String) {
    FILES("文件库"),
    FAVORITES("收藏夹")
}

data class LibraryUiState(
    val activeTab: LibraryTab = LibraryTab.FILES,
    val currentCid: String = "0",
    val breadcrumbs: List<PathNode> = listOf(PathNode("0", "全部文件", "0")),
    val folders: List<FileItem> = emptyList(),
    val videos: List<FileItem> = emptyList(),
    val otherFiles: List<FileItem> = emptyList(),
    val videoOnly: Boolean = true,
    val viewMode: LibraryViewMode = LibraryViewMode.GRID,
    val sortOption: SortOption = SortOption.NEWEST,
    val isSearchMode: Boolean = false,
    val searchQuery: String = "",
    val isBatchMode: Boolean = false,
    val selectedKeys: Set<String> = emptySet(),
    val isBatchOperating: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val toastMessage: String? = null,
    val totalCount: Int = 0,
    val nextOffset: Int = 0,
    val profile: UserProfile? = null,
    val loginChannel: LoginClientChannel = LoginClientChannel.TV,
    val conflictBannerDismissed: Boolean = false,
    val defaultQuality: QualityMode = QualityMode.INSTANT_M3U8,
    val autoAdvance: Boolean = false,
    val hudAutoHideSec: Int = SessionStore.DEFAULT_HUD_AUTO_HIDE_SEC,
    val updateManifestUrl: String = "",
    val downloads: Map<String, MediaDownloadState> = emptyMap(),
    val downloadRecords: List<DownloadTaskRecord> = emptyList()
) {
    val hasMore: Boolean
        get() = totalCount > nextOffset && (folders.isNotEmpty() || videos.isNotEmpty() || otherFiles.isNotEmpty())

    val activeDownloadCount: Int
        get() = downloadRecords.count { it.state.isActive }

    val selectableItems: List<FileItem>
        get() = if (videoOnly) videos else otherFiles + videos

    val allVisibleSelected: Boolean
        get() {
            val all = selectableItems
            return all.isNotEmpty() && selectedKeys.size >= all.size && all.all { it.uniqueKey in selectedKeys }
        }

    val currentTitle: String
        get() = when {
            isSearchMode && searchQuery.isNotBlank() -> "搜索：$searchQuery"
            activeTab == LibraryTab.FAVORITES -> "115 收藏夹"
            else -> breadcrumbs.lastOrNull()?.name?.ifBlank { "全部文件" } ?: "全部文件"
        }
}

class LibraryViewModel(
    private val repository: Flow115Repository,
    private val sessionStore: SessionStore,
    private val playQueueHolder: PlayQueueHolder,
    private val videoCacheHolder: VideoCacheHolder,
    private val videoDownloadManager: VideoDownloadManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private val _scrollToTopEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val scrollToTopEvents: SharedFlow<Unit> = _scrollToTopEvents.asSharedFlow()

    private val rawItems = mutableListOf<FileItem>()

    init {
        viewModelScope.launch {
            sessionStore.profileFlow.collect { profile ->
                _uiState.update { it.copy(profile = profile) }
            }
        }
        viewModelScope.launch {
            sessionStore.loginChannelFlow.collect { channel ->
                _uiState.update { it.copy(loginChannel = channel) }
            }
        }
        viewModelScope.launch {
            sessionStore.conflictBannerDismissedFlow.collect { dismissed ->
                _uiState.update { it.copy(conflictBannerDismissed = dismissed) }
            }
        }
        viewModelScope.launch {
            sessionStore.defaultQualityFlow.collect { mode ->
                _uiState.update { it.copy(defaultQuality = mode) }
            }
        }
        viewModelScope.launch {
            sessionStore.autoAdvanceFlow.collect { enabled ->
                _uiState.update { it.copy(autoAdvance = enabled) }
            }
        }
        viewModelScope.launch {
            sessionStore.videoOnlyDefaultFlow.collect { videoOnly ->
                _uiState.update { it.copy(videoOnly = videoOnly) }
            }
        }
        viewModelScope.launch {
            sessionStore.viewModeFlow.collect { mode ->
                _uiState.update { it.copy(viewMode = mode) }
            }
        }
        viewModelScope.launch {
            sessionStore.hudAutoHideSecFlow.collect { sec ->
                _uiState.update { it.copy(hudAutoHideSec = sec) }
            }
        }
        viewModelScope.launch {
            sessionStore.updateManifestUrlFlow.collect { url ->
                _uiState.update { it.copy(updateManifestUrl = url) }
            }
        }
        viewModelScope.launch {
            videoDownloadManager.tasks.collect { map ->
                _uiState.update { it.copy(downloads = map) }
            }
        }
        viewModelScope.launch {
            videoDownloadManager.records.collect { list ->
                _uiState.update { it.copy(downloadRecords = list) }
            }
        }
        // 监听短视频流里的点赞/星标变更，实时回写到文件库/收藏夹卡片
        viewModelScope.launch {
            playQueueHolder.starMutations.collect { mutations ->
                if (mutations.isEmpty()) return@collect
                var changed = false
                for (i in rawItems.indices) {
                    val item = rawItems[i]
                    val target = mutations[item.fileId]
                    if (target != null && item.isStarred != target) {
                        rawItems[i] = item.copy(rawStar = if (target) 1 else 0)
                        changed = true
                    }
                }
                if (changed) publishPartitionedItems()
            }
        }
        refresh()
    }

    fun selectTab(tab: LibraryTab) {
        if (_uiState.value.activeTab == tab && !_uiState.value.isSearchMode) return
        _uiState.update {
            it.copy(
                activeTab = tab,
                isSearchMode = false,
                searchQuery = "",
                isBatchMode = false,
                selectedKeys = emptySet(),
                errorMessage = null
            )
        }
        refresh()
    }

    fun openFolder(folder: FileItem) {
        val targetCid = folder.categoryId.ifBlank { return }
        val newCrumbs = if (_uiState.value.activeTab == LibraryTab.FAVORITES) {
            listOf(PathNode("0", "全部文件", "0"), PathNode(targetCid, folder.name, folder.parentId))
        } else {
            val existingIndex = _uiState.value.breadcrumbs.indexOfFirst { it.cid == targetCid }
            if (existingIndex >= 0) {
                _uiState.value.breadcrumbs.take(existingIndex + 1)
            } else {
                _uiState.value.breadcrumbs + PathNode(targetCid, folder.name, folder.parentId)
            }
        }
        _uiState.update {
            it.copy(
                activeTab = LibraryTab.FILES,
                isSearchMode = false,
                isBatchMode = false,
                selectedKeys = emptySet(),
                currentCid = targetCid,
                breadcrumbs = newCrumbs
            )
        }
        refresh()
    }

    fun navigateToBreadcrumb(index: Int) {
        val crumbs = _uiState.value.breadcrumbs
        if (index !in crumbs.indices) return
        val trimmed = crumbs.take(index + 1)
        _uiState.update {
            it.copy(
                activeTab = LibraryTab.FILES,
                isSearchMode = false,
                isBatchMode = false,
                selectedKeys = emptySet(),
                currentCid = trimmed.last().cid,
                breadcrumbs = trimmed
            )
        }
        refresh()
    }

    fun navigateBack(): Boolean {
        val state = _uiState.value
        if (state.isBatchMode) {
            exitBatchMode()
            return true
        }
        if (state.isSearchMode) {
            closeSearch()
            return true
        }
        if (state.activeTab == LibraryTab.FILES && state.breadcrumbs.size > 1) {
            navigateToBreadcrumb(state.breadcrumbs.lastIndex - 1)
            return true
        }
        return false
    }

    /**
     * 静默切换「仅视频 / 全部文件」模式（不弹提示，直接生效）
     */
    fun setVideoOnly(videoOnly: Boolean) {
        if (_uiState.value.videoOnly == videoOnly) return
        _uiState.update { it.copy(videoOnly = videoOnly) }
        viewModelScope.launch { sessionStore.setVideoOnlyDefault(videoOnly) }

        val state = _uiState.value
        _scrollToTopEvents.tryEmit(Unit)

        if (state.activeTab == LibraryTab.FAVORITES || state.isSearchMode) {
            refresh()
        }
    }

    /**
     * 静默切换图标/列表展示模式（不弹提示，直接生效并持久化）
     */
    fun setViewMode(mode: LibraryViewMode) {
        if (_uiState.value.viewMode == mode) return
        _uiState.update { it.copy(viewMode = mode) }
        viewModelScope.launch { sessionStore.setViewMode(mode) }
    }

    fun toggleViewMode() {
        val next = if (_uiState.value.viewMode == LibraryViewMode.GRID) {
            LibraryViewMode.LIST
        } else {
            LibraryViewMode.GRID
        }
        setViewMode(next)
    }

    fun enterBatchMode(initialItem: FileItem? = null) {
        val keys = if (initialItem != null && !initialItem.isFolder) {
            setOf(initialItem.uniqueKey)
        } else {
            emptySet()
        }
        _uiState.update { it.copy(isBatchMode = true, selectedKeys = keys) }
    }

    fun exitBatchMode() {
        _uiState.update { it.copy(isBatchMode = false, selectedKeys = emptySet()) }
    }

    fun toggleSelectItem(item: FileItem) {
        if (item.isFolder) return
        val key = item.uniqueKey
        _uiState.update { state ->
            val next = if (key in state.selectedKeys) state.selectedKeys - key else state.selectedKeys + key
            state.copy(selectedKeys = next)
        }
    }

    fun toggleSelectAllVisible() {
        _uiState.update { state ->
            val visible = state.selectableItems
            val next = if (state.allVisibleSelected) {
                emptySet()
            } else {
                visible.mapTo(LinkedHashSet()) { it.uniqueKey }
            }
            state.copy(selectedKeys = next)
        }
    }

    fun batchDownloadSelected() {
        val state = _uiState.value
        val selectedItems = state.selectableItems.filter { it.uniqueKey in state.selectedKeys }
        if (selectedItems.isEmpty()) return
        val count = videoDownloadManager.enqueueBatch(selectedItems)
        exitBatchMode()
        showToast(
            if (count > 0) "已加入后台下载队列：$count 个文件" else "所选文件已在下载中或已保存"
        )
    }

    fun batchStarSelected(targetStar: Boolean) {
        val state = _uiState.value
        if (state.isBatchOperating) return
        val selectedItems = state.selectableItems.filter {
            it.uniqueKey in state.selectedKeys && it.fileId.isNotBlank()
        }
        if (selectedItems.isEmpty()) return

        val fileIds = selectedItems.map { it.fileId }
        val fileIdSet = fileIds.toHashSet()
        _uiState.update { it.copy(isBatchOperating = true) }

        viewModelScope.launch {
            val succeededIds = repository.batchToggleStar(fileIds, targetStar)
            if (succeededIds.isNotEmpty()) {
                for (i in rawItems.indices) {
                    val item = rawItems[i]
                    if (item.fileId in succeededIds) {
                        rawItems[i] = item.copy(rawStar = if (targetStar) 1 else 0)
                    }
                }
                succeededIds.forEach { id -> playQueueHolder.notifyStarChanged(id, targetStar) }
                publishPartitionedItems()
            }
            _uiState.update {
                it.copy(
                    isBatchOperating = false,
                    isBatchMode = false,
                    selectedKeys = emptySet()
                )
            }
            val msg = when {
                succeededIds.isEmpty() -> "批量操作失败，请稍后重试"
                succeededIds.size == fileIdSet.size ->
                    if (targetStar) "已批量收藏 ${succeededIds.size} 项至 115 收藏夹" else "已批量取消收藏 ${succeededIds.size} 项"
                else ->
                    if (targetStar) "已收藏 ${succeededIds.size}/${fileIdSet.size} 项" else "已取消收藏 ${succeededIds.size}/${fileIdSet.size} 项"
            }
            showToast(msg)
        }
    }

    fun downloadFile(item: FileItem) {
        val msg = videoDownloadManager.startOrToggleDownload(item)
        showToast(msg)
    }

    fun cancelDownload(key: String) {
        videoDownloadManager.cancelDownload(key)
    }

    fun retryDownload(key: String) {
        videoDownloadManager.retryDownload(key)
    }

    fun cancelAllDownloads() {
        videoDownloadManager.cancelAllActive()
        showToast("已取消所有进行中的下载")
    }

    fun clearFinishedDownloads() {
        videoDownloadManager.clearFinished()
    }

    /**
     * 静默切换排序方式（不弹提示，立即本地重排 + 同步 115 云端排序）
     */
    fun selectSort(sort: SortOption) {
        if (_uiState.value.sortOption == sort) return
        _uiState.update { it.copy(sortOption = sort) }

        val state = _uiState.value
        publishPartitionedItems()
        _scrollToTopEvents.tryEmit(Unit)

        if (sort == SortOption.DURATION_DESC || state.isSearchMode) {
            return
        }

        viewModelScope.launch {
            val targetCid = if (state.activeTab == LibraryTab.FAVORITES) "0" else state.currentCid
            repository.applyCloudSortOrder(targetCid, sort)
            _uiState.update { it.copy(isLoading = true, errorMessage = null, nextOffset = 0, totalCount = 0) }
            rawItems.clear()
            fetchPage(offset = 0, append = false)
            _scrollToTopEvents.tryEmit(Unit)
        }
    }

    fun openSearch() {
        _uiState.update { it.copy(isSearchMode = true, isBatchMode = false, selectedKeys = emptySet()) }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun submitSearch() {
        val q = _uiState.value.searchQuery.trim()
        if (q.isEmpty()) return
        refresh()
    }

    fun closeSearch() {
        _uiState.update { it.copy(isSearchMode = false, searchQuery = "", isBatchMode = false, selectedKeys = emptySet()) }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, nextOffset = 0, totalCount = 0) }
            rawItems.clear()
            fetchPage(offset = 0, append = false)
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            fetchPage(offset = state.nextOffset, append = true)
        }
    }

    private suspend fun fetchPage(offset: Int, append: Boolean) {
        val state = _uiState.value
        val result = when {
            state.isSearchMode && state.searchQuery.isNotBlank() -> {
                repository.searchVideos(
                    query = state.searchQuery,
                    cid = if (state.activeTab == LibraryTab.FILES) state.currentCid else "0",
                    videoOnly = state.videoOnly,
                    offset = offset
                )
            }

            state.activeTab == LibraryTab.FAVORITES -> {
                repository.loadFavorites(
                    sort = state.sortOption,
                    videoOnly = state.videoOnly,
                    offset = offset
                )
            }

            else -> {
                repository.loadFolder(cid = state.currentCid, sort = state.sortOption, offset = offset)
            }
        }

        result.onSuccess { resp ->
            if (!append) {
                rawItems.clear()
                if (state.activeTab == LibraryTab.FILES && !state.isSearchMode && resp.path.isNotEmpty()) {
                    val serverCrumbs = resp.path.map { PathNode(it.cid, it.name.ifBlank { "全部文件" }, it.pid) }
                    _uiState.update { it.copy(breadcrumbs = serverCrumbs) }
                }
            }
            val existing = rawItems.mapTo(HashSet()) { it.uniqueKey }
            rawItems.addAll(resp.files.filter { it.uniqueKey !in existing })

            val nextOff = offset + resp.files.size
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    totalCount = resp.count,
                    nextOffset = nextOff,
                    errorMessage = null
                )
            }
            publishPartitionedItems()
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    errorMessage = err.message ?: "加载失败，请下拉重试"
                )
            }
        }
    }

    private fun publishPartitionedItems() {
        val sort = _uiState.value.sortOption
        val folders = sortFileItems(rawItems.filter { it.isFolder }, sort, isFolderList = true)
        val videos = sortFileItems(rawItems.filter { it.isPlayableVideo }, sort, isFolderList = false)
        val others = sortFileItems(rawItems.filter { !it.isFolder && !it.isPlayableVideo }, sort, isFolderList = false)
        _uiState.update {
            it.copy(
                folders = folders,
                videos = videos,
                otherFiles = others
            )
        }
    }

    fun toggleStar(item: FileItem) {
        if (item.fileId.isBlank()) return
        val targetStar = !item.isStarred
        val idx = rawItems.indexOfFirst { it.fileId == item.fileId }
        if (idx >= 0) {
            rawItems[idx] = rawItems[idx].copy(rawStar = if (targetStar) 1 else 0)
            publishPartitionedItems()
        }
        viewModelScope.launch {
            repository.toggleStar(item.fileId, targetStar)
                .onSuccess {
                    playQueueHolder.notifyStarChanged(item.fileId, targetStar)
                }
                .onFailure { err ->
                    if (idx >= 0 && idx < rawItems.size) {
                        rawItems[idx] = rawItems[idx].copy(rawStar = if (!targetStar) 1 else 0)
                        publishPartitionedItems()
                    }
                    showToast(err.message ?: "收藏操作失败")
                }
        }
    }

    fun launchVideoFeed(startIndex: Int, onNavigateToFeed: () -> Unit) {
        val state = _uiState.value
        val videos = state.videos
        if (videos.isEmpty()) {
            showToast("当前列表暂无可播放视频")
            return
        }
        val safeIndex = startIndex.coerceIn(0, videos.lastIndex)
        val source = when {
            state.isSearchMode -> FeedSource.SEARCH
            state.activeTab == LibraryTab.FAVORITES -> FeedSource.FAVORITES
            else -> FeedSource.FOLDER
        }
        playQueueHolder.setQueue(
            PlayQueueState(
                title = state.currentTitle,
                source = source,
                folderCid = state.currentCid,
                searchQuery = state.searchQuery,
                sortOption = state.sortOption,
                items = videos,
                initialIndex = safeIndex,
                nextOffset = state.nextOffset,
                totalCount = state.totalCount
            )
        )
        onNavigateToFeed()
    }

    fun setDefaultQuality(mode: QualityMode) {
        viewModelScope.launch { sessionStore.setDefaultQuality(mode) }
    }

    fun setAutoAdvance(enabled: Boolean) {
        viewModelScope.launch { sessionStore.setAutoAdvance(enabled) }
    }

    fun setHudAutoHideSec(seconds: Int) {
        viewModelScope.launch { sessionStore.setHudAutoHideSec(seconds) }
    }

    fun dismissConflictBanner() {
        viewModelScope.launch { sessionStore.setConflictBannerDismissed(true) }
    }

    fun setUpdateManifestUrl(url: String) {
        viewModelScope.launch {
            sessionStore.setUpdateManifestUrl(url)
            showToast("更新源地址已保存")
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearStreamCache()
            videoCacheHolder.clearDiskCache()
            showToast("已清理视频播放缓存")
        }
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            repository.clearStreamCache()
            sessionStore.clearSession()
            onLoggedOut()
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }
}
