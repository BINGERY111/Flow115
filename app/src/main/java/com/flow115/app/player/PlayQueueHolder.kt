package com.flow115.app.player

import com.flow115.app.data.model.FeedSource
import com.flow115.app.data.model.FileItem
import com.flow115.app.data.model.SortOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlayQueueState(
    val title: String = "",
    val source: FeedSource = FeedSource.FOLDER,
    val folderCid: String = "0",
    val searchQuery: String = "",
    val sortOption: SortOption = SortOption.NEWEST,
    val items: List<FileItem> = emptyList(),
    val initialIndex: Int = 0,
    val nextOffset: Int = 0,
    val totalCount: Int = 0
) {
    val hasMore: Boolean
        get() = totalCount > nextOffset && items.isNotEmpty()
}

/**
 * 内存共享播放队列，同时同步收藏状态变更回目录与收藏夹列表。
 */
class PlayQueueHolder {
    private val _queue = MutableStateFlow(PlayQueueState())
    val queue: StateFlow<PlayQueueState> = _queue.asStateFlow()

    private val _starMutations = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val starMutations: StateFlow<Map<String, Boolean>> = _starMutations.asStateFlow()

    fun setQueue(state: PlayQueueState) {
        _queue.value = state
    }

    fun appendVideos(newVideos: List<FileItem>, nextOffset: Int, totalCount: Int) {
        _queue.update { cur ->
            val existingKeys = cur.items.mapTo(HashSet()) { it.pickCode }
            val merged = cur.items + newVideos.filter { it.pickCode !in existingKeys }
            cur.copy(items = merged, nextOffset = nextOffset, totalCount = totalCount)
        }
    }

    fun notifyStarChanged(fileId: String, isStarred: Boolean) {
        if (fileId.isBlank()) return
        _starMutations.update { it + (fileId to isStarred) }
        _queue.update { cur ->
            cur.copy(
                items = cur.items.map { item ->
                    if (item.fileId == fileId) item.copy(rawStar = if (isStarred) 1 else 0) else item
                }
            )
        }
    }
}
