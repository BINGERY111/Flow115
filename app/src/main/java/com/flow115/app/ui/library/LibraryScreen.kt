package com.flow115.app.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as lazyColumnItems
import androidx.compose.foundation.lazy.itemsIndexed as lazyRowItemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.flow115.app.BuildConfig
import com.flow115.app.data.download.DownloadTaskRecord
import com.flow115.app.data.download.MediaDownloadState
import com.flow115.app.data.model.FileItem
import com.flow115.app.data.model.LibraryViewMode
import com.flow115.app.data.model.QualityMode
import com.flow115.app.data.model.SortOption
import com.flow115.app.data.update.UpdateManager
import com.flow115.app.data.update.UpdateState
import com.flow115.app.data.update.formatFileBytes
import com.flow115.app.data.update.formatTransferSpeed
import com.flow115.app.ui.components.FolderListRow
import com.flow115.app.ui.components.NonVideoFileRow
import com.flow115.app.ui.components.VideoGridSkeleton
import com.flow115.app.ui.components.VideoListRow
import com.flow115.app.ui.components.VideoPosterCard
import com.flow115.app.ui.theme.FlowColors

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    updateManager: UpdateManager,
    onOpenVideoFeed: () -> Unit,
    onLoggedOut: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by updateManager.state.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    var showUpdateUrlDialog by remember { mutableStateOf(false) }
    var updateUrlDraft by remember { mutableStateOf("") }
    var previewImageItem by remember { mutableStateOf<FileItem?>(null) }
    var foldersCollapsed by remember(state.currentCid, state.activeTab) { mutableStateOf(false) }
    var othersCollapsed by remember(state.currentCid, state.activeTab) { mutableStateOf(false) }

    BackHandler(
        enabled = state.isBatchMode || state.isSearchMode || (state.activeTab == LibraryTab.FILES && state.breadcrumbs.size > 1)
    ) {
        viewModel.navigateBack()
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    LaunchedEffect(Unit) {
        viewModel.scrollToTopEvents.collect {
            gridState.scrollToItem(0)
        }
    }

    // 滚动接近底部自动翻页
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 6
        }
    }
    LaunchedEffect(shouldLoadMore, state.hasMore) {
        if (shouldLoadMore && state.hasMore) {
            viewModel.loadMore()
        }
    }

    val ambientGlowColor by animateColorAsState(
        targetValue = if (state.activeTab == LibraryTab.FAVORITES) {
            Color(0x24FBBF24)
        } else {
            Color(0x2638BDF8)
        },
        animationSpec = tween(420),
        label = "ambientGlow"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FlowColors.BgDeep)
    ) {
        // 电影级顶部动态氛围微光（文件库流光青蓝 / 收藏夹琥珀星光金）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(ambientGlowColor, Color.Transparent),
                        center = Offset(220f, 40f),
                        radius = 720f
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // 顶部栏（批量选择模式 / 搜索模式 / 正常模式）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    state.isBatchMode -> {
                        IconButton(
                            onClick = viewModel::exitBatchMode,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "退出多选", tint = FlowColors.TextPrimary)
                        }
                        Spacer(Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "已选择 ${state.selectedKeys.size} 项",
                                color = FlowColors.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "点选视频或文件进行批量下载 / 收藏",
                                color = FlowColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        FilterPill(
                            label = if (state.allVisibleSelected) "取消全选" else "全选 (${state.selectableItems.size})",
                            selected = state.allVisibleSelected,
                            onClick = viewModel::toggleSelectAllVisible
                        )
                    }

                    state.isSearchMode -> {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = viewModel::onSearchQueryChange,
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text("搜索 115 视频或文件...", color = FlowColors.TextMuted, fontSize = 14.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = FlowColors.Cyan) },
                            trailingIcon = {
                                IconButton(onClick = viewModel::closeSearch) {
                                    Icon(Icons.Rounded.Close, contentDescription = "关闭搜索", tint = FlowColors.TextSecondary)
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FlowColors.Cyan,
                                unfocusedBorderColor = FlowColors.GlassBorder,
                                focusedContainerColor = FlowColors.BgCard,
                                unfocusedContainerColor = FlowColors.BgCard,
                                focusedTextColor = FlowColors.TextPrimary,
                                unfocusedTextColor = FlowColors.TextPrimary
                            )
                        )
                    }

                    else -> {
                        if (state.activeTab == LibraryTab.FILES && state.breadcrumbs.size > 1) {
                            IconButton(
                                onClick = { viewModel.navigateBack() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "返回上级",
                                    tint = FlowColors.TextPrimary
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.currentTitle,
                                color = FlowColors.TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${state.videos.size} 个视频")
                                    if (!state.videoOnly && state.otherFiles.isNotEmpty()) {
                                        append(" · ${state.otherFiles.size} 个其他")
                                    }
                                    if (state.folders.isNotEmpty()) append(" · ${state.folders.size} 文件夹")
                                },
                                color = FlowColors.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // 下载管理入口（带实时任务数徽标）
                        Box {
                            IconButton(
                                onClick = { showDownloadsSheet = true },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "下载管理",
                                    tint = if (state.activeDownloadCount > 0) FlowColors.Cyan else FlowColors.TextPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            if (state.activeDownloadCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 4.dp, end = 3.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(FlowColors.Cyan),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = state.activeDownloadCount.coerceAtMost(99).toString(),
                                        color = Color(0xFF04131E),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }

                        // 批量多选入口
                        IconButton(
                            onClick = { viewModel.enterBatchMode() },
                            enabled = state.selectableItems.isNotEmpty(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Checklist,
                                contentDescription = "批量操作",
                                tint = if (state.selectableItems.isNotEmpty()) FlowColors.TextPrimary else FlowColors.TextMuted,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        IconButton(
                            onClick = viewModel::openSearch,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "搜索",
                                tint = FlowColors.TextPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Spacer(Modifier.width(2.dp))

                        // 头像/设置入口
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(FlowColors.BgCard)
                                .border(1.dp, FlowColors.GlassBorder, CircleShape)
                                .clickable { showSettingsSheet = true },
                            contentAlignment = Alignment.Center
                        ) {
                            val avatar = state.profile?.avatarUrl
                            if (!avatar.isNullOrBlank()) {
                                AsyncImage(
                                    model = avatar,
                                    contentDescription = "个人设置",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "设置",
                                    tint = FlowColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 旧版网页端会话防互踢提示条（升级后检测到旧 web/A1 会话时一次性提示切换独立通道）
            AnimatedVisibility(
                visible = state.loginChannel.conflictsWithPc && !state.conflictBannerDismissed && !state.isBatchMode
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x22FBBF24))
                        .border(1.dp, FlowColors.Gold.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = FlowColors.Gold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "当前为网页端会话，易与电脑 115 互踢",
                        color = FlowColors.TextPrimary,
                        fontSize = 11.5.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "切独立端",
                        color = Color(0xFF04131E),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(FlowColors.Gold)
                            .clickable { viewModel.logout(onLoggedOut) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "忽略提示",
                        tint = FlowColors.TextSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable(onClick = viewModel::dismissConflictBanner)
                    )
                }
            }

            // 面包屑导航（文件夹深层目录时展示）
            AnimatedVisibility(visible = state.activeTab == LibraryTab.FILES && !state.isSearchMode && state.breadcrumbs.size > 1) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    lazyRowItemsIndexed(state.breadcrumbs) { idx, node ->
                        val isLast = idx == state.breadcrumbs.lastIndex
                        Text(
                            text = node.name.ifBlank { "全部文件" },
                            color = if (isLast) FlowColors.Cyan else FlowColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.navigateToBreadcrumb(idx) }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        if (!isLast) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = FlowColors.TextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // 筛选、排序与视图模式切换栏（静默切换无多余提示）
            AnimatedVisibility(visible = !state.isBatchMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(13.dp))
                            .background(FlowColors.BgCard)
                            .border(1.dp, FlowColors.Hairline, RoundedCornerShape(13.dp))
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SegmentFilterChip(
                            label = "仅视频",
                            selected = state.videoOnly,
                            onClick = { viewModel.setVideoOnly(true) }
                        )
                        SegmentFilterChip(
                            label = if (state.otherFiles.isNotEmpty()) "全部 (${state.otherFiles.size + state.videos.size})" else "全部文件",
                            selected = !state.videoOnly,
                            onClick = { viewModel.setVideoOnly(false) }
                        )
                    }

                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(FlowColors.BgCard)
                                .border(1.dp, FlowColors.Hairline, RoundedCornerShape(12.dp))
                                .clickable { showSortMenu = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = null,
                                tint = FlowColors.TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = state.sortOption.label,
                                color = FlowColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            containerColor = FlowColors.BgCard
                        ) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            color = if (state.sortOption == option) FlowColors.Cyan else FlowColors.TextPrimary,
                                            fontWeight = if (state.sortOption == option) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        showSortMenu = false
                                        viewModel.selectSort(option)
                                    }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    // 图标 / 列表双视图一键切换
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(FlowColors.BgCard)
                            .border(1.dp, FlowColors.Hairline, RoundedCornerShape(12.dp))
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ViewModeIconButton(
                            icon = Icons.Rounded.GridView,
                            contentDescription = "图标模式",
                            selected = state.viewMode == LibraryViewMode.GRID,
                            onClick = { viewModel.setViewMode(LibraryViewMode.GRID) }
                        )
                        ViewModeIconButton(
                            icon = Icons.AutoMirrored.Rounded.ViewList,
                            contentDescription = "列表模式",
                            selected = state.viewMode == LibraryViewMode.LIST,
                            onClick = { viewModel.setViewMode(LibraryViewMode.LIST) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // 主内容区（下拉刷新 + 文件夹条 + 图标/列表双模式视频墙）
            PullToRefreshBox(
                isRefreshing = state.isLoading && (state.videos.isNotEmpty() || state.folders.isNotEmpty()),
                onRefresh = viewModel::refresh,
                modifier = Modifier.weight(1f)
            ) {
                when {
                    state.isLoading && state.videos.isEmpty() && state.folders.isEmpty() -> {
                        VideoGridSkeleton(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }

                    !state.errorMessage.isNullOrBlank() && state.videos.isEmpty() && state.folders.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Text(
                                    text = state.errorMessage.orEmpty(),
                                    color = FlowColors.TextSecondary,
                                    fontSize = 14.sp
                                )
                                TextButton(onClick = viewModel::refresh) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = FlowColors.Cyan)
                                    Spacer(Modifier.width(6.dp))
                                    Text("重新加载", color = FlowColors.Cyan, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    else -> {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 6.dp,
                                bottom = 152.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            // 竖向文件夹列表
                            if (state.folders.isNotEmpty()) {
                                item(span = { GridItemSpan(2) }, key = "folders_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (state.activeTab == LibraryTab.FAVORITES) {
                                                "收藏的文件夹 (${state.folders.size})"
                                            } else {
                                                "文件夹 (${state.folders.size})"
                                            },
                                            color = FlowColors.TextSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (state.videos.isNotEmpty()) {
                                            Text(
                                                text = if (foldersCollapsed) "展开全部" else "收起",
                                                color = FlowColors.Cyan,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { foldersCollapsed = !foldersCollapsed }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (!foldersCollapsed) {
                                    items(
                                        count = state.folders.size,
                                        span = { GridItemSpan(2) },
                                        key = { "folder_${state.folders[it].uniqueKey}" }
                                    ) { idx ->
                                        val folder = state.folders[idx]
                                        FolderListRow(
                                            folder = folder,
                                            onClick = { viewModel.openFolder(folder) }
                                        )
                                    }
                                }
                            }

                            // 切换到「全部文件」时展示其他类型文件
                            if (!state.videoOnly && state.otherFiles.isNotEmpty()) {
                                item(span = { GridItemSpan(2) }, key = "others_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "其他文件 (${state.otherFiles.size})",
                                            color = FlowColors.Indigo,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (state.videos.isNotEmpty()) {
                                            Text(
                                                text = if (othersCollapsed) "展开" else "收起",
                                                color = FlowColors.Cyan,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { othersCollapsed = !othersCollapsed }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (!othersCollapsed) {
                                    items(
                                        count = state.otherFiles.size,
                                        span = { GridItemSpan(2) },
                                        key = { "other_${state.otherFiles[it].uniqueKey}" }
                                    ) { idx ->
                                        val other = state.otherFiles[idx]
                                        val dlKey = other.pickCode.ifBlank { other.uniqueKey }
                                        val selected = other.uniqueKey in state.selectedKeys
                                        NonVideoFileRow(
                                            item = other,
                                            downloadState = state.downloads[dlKey],
                                            isBatchMode = state.isBatchMode,
                                            isSelected = selected,
                                            onClick = {
                                                if (state.isBatchMode) {
                                                    viewModel.toggleSelectItem(other)
                                                } else if (other.isImage && other.thumbUrl.isNotBlank()) {
                                                    previewImageItem = other
                                                } else {
                                                    viewModel.downloadFile(other)
                                                }
                                            },
                                            onLongClick = {
                                                if (!state.isBatchMode) viewModel.enterBatchMode(other)
                                                else viewModel.toggleSelectItem(other)
                                            },
                                            onToggleStar = { viewModel.toggleStar(other) },
                                            onDownloadClick = { viewModel.downloadFile(other) }
                                        )
                                    }
                                }
                            }

                            if ((state.folders.isNotEmpty() || (!state.videoOnly && state.otherFiles.isNotEmpty())) && state.videos.isNotEmpty()) {
                                item(span = { GridItemSpan(2) }, key = "videos_header") {
                                    Text(
                                        text = "视频 (${state.videos.size})",
                                        color = FlowColors.TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                            }

                            val showEmptyState = state.videos.isEmpty() && (state.videoOnly || state.otherFiles.isEmpty())
                            if (showEmptyState) {
                                item(span = { GridItemSpan(2) }, key = "empty_videos") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 48.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.VideoLibrary,
                                                contentDescription = null,
                                                tint = FlowColors.TextMuted,
                                                modifier = Modifier.size(44.dp)
                                            )
                                            Text(
                                                text = when {
                                                    state.videoOnly && state.otherFiles.isNotEmpty() ->
                                                        "当前目录暂无视频，已隐藏 ${state.otherFiles.size} 个其他文件"
                                                    state.folders.isNotEmpty() ->
                                                        "当前目录暂无视频，点上方文件夹进入"
                                                    state.activeTab == LibraryTab.FAVORITES ->
                                                        "115 收藏夹中还没有星标视频"
                                                    else -> "这里空空如也"
                                                },
                                                color = FlowColors.TextSecondary,
                                                fontSize = 14.sp
                                            )
                                            if (state.videoOnly && state.otherFiles.isNotEmpty()) {
                                                TextButton(onClick = { viewModel.setVideoOnly(false) }) {
                                                    Text("切换显示全部文件", color = FlowColors.Cyan, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (state.videos.isNotEmpty()) {
                                if (state.viewMode == LibraryViewMode.GRID) {
                                    itemsIndexed(
                                        items = state.videos,
                                        key = { _, item -> "grid_${item.uniqueKey}" }
                                    ) { index, video ->
                                        val dlKey = video.pickCode.ifBlank { video.uniqueKey }
                                        val selected = video.uniqueKey in state.selectedKeys
                                        VideoPosterCard(
                                            item = video,
                                            downloadState = state.downloads[dlKey],
                                            isBatchMode = state.isBatchMode,
                                            isSelected = selected,
                                            onClick = {
                                                if (state.isBatchMode) {
                                                    viewModel.toggleSelectItem(video)
                                                } else {
                                                    viewModel.launchVideoFeed(index, onOpenVideoFeed)
                                                }
                                            },
                                            onLongClick = {
                                                if (!state.isBatchMode) viewModel.enterBatchMode(video)
                                                else viewModel.toggleSelectItem(video)
                                            },
                                            onToggleStar = { viewModel.toggleStar(video) },
                                            onDownloadClick = { viewModel.downloadFile(video) }
                                        )
                                    }
                                } else {
                                    itemsIndexed(
                                        items = state.videos,
                                        span = { _, _ -> GridItemSpan(2) },
                                        key = { _, item -> "list_${item.uniqueKey}" }
                                    ) { index, video ->
                                        val dlKey = video.pickCode.ifBlank { video.uniqueKey }
                                        val selected = video.uniqueKey in state.selectedKeys
                                        VideoListRow(
                                            item = video,
                                            downloadState = state.downloads[dlKey],
                                            isBatchMode = state.isBatchMode,
                                            isSelected = selected,
                                            onClick = {
                                                if (state.isBatchMode) {
                                                    viewModel.toggleSelectItem(video)
                                                } else {
                                                    viewModel.launchVideoFeed(index, onOpenVideoFeed)
                                                }
                                            },
                                            onLongClick = {
                                                if (!state.isBatchMode) viewModel.enterBatchMode(video)
                                                else viewModel.toggleSelectItem(video)
                                            },
                                            onToggleStar = { viewModel.toggleStar(video) },
                                            onDownloadClick = { viewModel.downloadFile(video) }
                                        )
                                    }
                                }
                            }

                            if (state.isLoadingMore) {
                                item(span = { GridItemSpan(2) }, key = "loading_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            color = FlowColors.Cyan,
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 悬浮「一键沉浸刷本页视频」渐变胶囊按钮（非批量模式显示）
        AnimatedVisibility(
            visible = state.videos.isNotEmpty() && !state.isBatchMode,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 18.dp, bottom = 84.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(26.dp))
                    .background(FlowColors.BrandGradient)
                    .clickable { viewModel.launchVideoFeed(0, onOpenVideoFeed) }
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color(0xFF04131E),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "刷本页视频 (${state.videos.size})",
                    color = Color(0xFF04131E),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 底部栏：正常模式为双 Tab 导航，批量模式平滑切换为「批量下载 / 批量收藏 / 取消收藏」操作栏
        if (state.isBatchMode) {
            val hasSelection = state.selectedKeys.isNotEmpty() && !state.isBatchOperating
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .height(62.dp)
                    .clip(RoundedCornerShape(31.dp))
                    .background(FlowColors.GlassBg)
                    .border(1.dp, FlowColors.Cyan.copy(alpha = 0.45f), RoundedCornerShape(31.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BatchBarActionButton(
                    label = "下载 (${state.selectedKeys.size})",
                    icon = Icons.Rounded.Download,
                    accentColor = FlowColors.Cyan,
                    enabled = hasSelection,
                    onClick = viewModel::batchDownloadSelected,
                    modifier = Modifier.weight(1f)
                )
                BatchBarActionButton(
                    label = "批量收藏",
                    icon = Icons.Rounded.Star,
                    accentColor = FlowColors.Gold,
                    enabled = hasSelection,
                    onClick = { viewModel.batchStarSelected(true) },
                    modifier = Modifier.weight(1f)
                )
                BatchBarActionButton(
                    label = "取消收藏",
                    icon = Icons.Rounded.StarOutline,
                    accentColor = FlowColors.TextPrimary,
                    enabled = hasSelection,
                    onClick = { viewModel.batchStarSelected(false) },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(FlowColors.GlassBg)
                    .border(1.dp, FlowColors.GlassBorder, RoundedCornerShape(30.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BottomNavPill(
                    label = LibraryTab.FILES.label,
                    icon = Icons.Rounded.Folder,
                    selected = state.activeTab == LibraryTab.FILES,
                    accentColor = FlowColors.Cyan,
                    onClick = { viewModel.selectTab(LibraryTab.FILES) },
                    modifier = Modifier.weight(1f)
                )
                BottomNavPill(
                    label = LibraryTab.FAVORITES.label,
                    icon = Icons.Rounded.Star,
                    selected = state.activeTab == LibraryTab.FAVORITES,
                    accentColor = FlowColors.Gold,
                    onClick = { viewModel.selectTab(LibraryTab.FAVORITES) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 58.dp)
        )
    }

    // 下载任务管理抽屉
    if (showDownloadsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDownloadsSheet = false },
            containerColor = FlowColors.BgCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.65f)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "下载管理",
                            color = FlowColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "视频保存至相册 Movies/Flow115 · 支持 2 路并发队列",
                            color = FlowColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.downloadRecords.any { it.state is MediaDownloadState.Completed || it.state is MediaDownloadState.Failed }) {
                            TextButton(onClick = viewModel::clearFinishedDownloads) {
                                Text("清理记录", color = FlowColors.Cyan, fontSize = 12.sp)
                            }
                        }
                        if (state.activeDownloadCount > 0) {
                            TextButton(onClick = viewModel::cancelAllDownloads) {
                                Text("全部取消", color = FlowColors.Rose, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (state.downloadRecords.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = FlowColors.TextMuted,
                                modifier = Modifier.size(40.dp)
                            )
                            Text("暂无下载任务", color = FlowColors.TextSecondary, fontSize = 14.sp)
                            Text(
                                text = "点击视频右下角下载图标，或长按多选批量下载",
                                color = FlowColors.TextMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 20.dp)
                    ) {
                        lazyColumnItems(state.downloadRecords, key = { it.key }) { record ->
                            DownloadTaskRow(
                                record = record,
                                onCancel = { viewModel.cancelDownload(record.key) },
                                onRetry = { viewModel.retryDownload(record.key) }
                            )
                        }
                    }
                }
            }
        }
    }

    // 增强版设置面板
    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = FlowColors.BgCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(FlowColors.BgElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        val avatar = state.profile?.avatarUrl
                        if (!avatar.isNullOrBlank()) {
                            AsyncImage(
                                model = avatar,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Text("115", color = FlowColors.Cyan, fontWeight = FontWeight.Bold)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.profile?.userName?.ifBlank { "115 用户" } ?: "115 用户",
                            color = FlowColors.TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "UID: ${state.profile?.userId.orEmpty()}",
                            color = FlowColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                // 当前登录端通道状态卡片（防电脑/手机 115 互踢）
                val channelAccent = if (state.loginChannel.conflictsWithPc) FlowColors.Gold else FlowColors.Emerald
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(channelAccent.copy(alpha = 0.12f))
                        .border(1.dp, channelAccent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = channelAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "当前设备通道：${state.loginChannel.label} (${state.loginChannel.ssoent})",
                            color = FlowColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = state.loginChannel.shortDesc,
                            color = channelAccent,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = "切换通道",
                        color = FlowColors.Cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                showSettingsSheet = false
                                viewModel.logout(onLoggedOut)
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }

                HorizontalDivider(color = FlowColors.Hairline)

                // 默认播放画质
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("默认起播模式", color = FlowColors.TextPrimary, fontWeight = FontWeight.Medium)
                        Text(
                            text = "极速 M3U8 零延迟秒开，播放时可一键切原画",
                            color = FlowColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QualityMode.entries.forEach { mode ->
                            FilterPill(
                                label = mode.shortLabel,
                                selected = state.defaultQuality == mode,
                                onClick = { viewModel.setDefaultQuality(mode) }
                            )
                        }
                    }
                }

                // 默认视频展示模式（图标 / 列表）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("主界面视图模式", color = FlowColors.TextPrimary, fontWeight = FontWeight.Medium)
                        Text(
                            text = "支持双列海报图标或紧凑列表视图随时切换",
                            color = FlowColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LibraryViewMode.entries.forEach { mode ->
                            FilterPill(
                                label = mode.label,
                                selected = state.viewMode == mode,
                                onClick = { viewModel.setViewMode(mode) }
                            )
                        }
                    }
                }

                // 播放器控件自动隐藏延时
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column {
                        Text("播放界面按钮自动隐藏", color = FlowColors.TextPrimary, fontWeight = FontWeight.Medium)
                        Text(
                            text = "播放时自动淡出收藏/下载等按钮仅留纯粹画面，轻触暂停即刻唤出",
                            color = FlowColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3 to "3秒", 4 to "4秒", 6 to "6秒", 0 to "常显").forEach { (sec, label) ->
                            FilterPill(
                                label = label,
                                selected = state.hudAutoHideSec == sec,
                                onClick = { viewModel.setHudAutoHideSec(sec) }
                            )
                        }
                    }
                }

                // 播完自动下滑
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("播完自动切换下一个", color = FlowColors.TextPrimary, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (state.autoAdvance) "当前视频播完自动滑向下一个" else "默认像短视频一样单集循环播放",
                            color = FlowColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = state.autoAdvance,
                        onCheckedChange = viewModel::setAutoAdvance,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF04131E),
                            checkedTrackColor = FlowColors.Cyan
                        )
                    )
                }

                HorizontalDivider(color = FlowColors.Hairline)

                // 下载管理快捷入口
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(FlowColors.BgSurface)
                        .border(1.dp, FlowColors.Hairline, RoundedCornerShape(14.dp))
                        .clickable {
                            showSettingsSheet = false
                            showDownloadsSheet = true
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = FlowColors.Cyan, modifier = Modifier.size(20.dp))
                        Column {
                            Text("下载任务管理", color = FlowColors.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text(
                                text = if (state.activeDownloadCount > 0) {
                                    "正在下载 ${state.activeDownloadCount} 项 · 共 ${state.downloadRecords.size} 条记录"
                                } else {
                                    "共 ${state.downloadRecords.size} 条记录 · Movies/Flow115"
                                },
                                color = FlowColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = FlowColors.TextMuted)
                }

                // 应用内自动更新检查
                val availableUpdate = (updateState as? UpdateState.Available)?.manifest
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(FlowColors.BgSurface)
                        .border(
                            1.dp,
                            if (availableUpdate != null) FlowColors.Cyan else FlowColors.Hairline,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            showSettingsSheet = false
                            updateManager.checkForUpdates(manual = true)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = if (availableUpdate != null) FlowColors.Cyan else FlowColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "检查远程更新",
                                color = FlowColors.TextPrimary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "当前版本 v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                                color = FlowColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (availableUpdate != null) {
                            Text(
                                text = "发现 v${availableUpdate.versionName}",
                                color = Color(0xFF04131E),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(FlowColors.Cyan)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        } else {
                            Text(
                                text = "立即检查",
                                color = FlowColors.Cyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(
                            onClick = {
                                updateUrlDraft = state.updateManifestUrl
                                showUpdateUrlDialog = true
                            }
                        ) {
                            Text("源", color = FlowColors.TextMuted, fontSize = 12.sp)
                        }
                    }
                }

                HorizontalDivider(color = FlowColors.Hairline)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = {
                            viewModel.clearCache()
                            showSettingsSheet = false
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = FlowColors.TextSecondary)
                        Spacer(Modifier.width(6.dp))
                        Text("清理播放缓存", color = FlowColors.TextSecondary)
                    }
                    TextButton(
                        onClick = {
                            showSettingsSheet = false
                            viewModel.logout(onLoggedOut)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = FlowColors.Rose)
                        Spacer(Modifier.width(6.dp))
                        Text("退出登录", color = FlowColors.Rose, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showUpdateUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUpdateUrlDialog = false },
            containerColor = FlowColors.BgCard,
            title = { Text("远程更新清单地址", color = FlowColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "默认指向 Flow115 的 GitHub Releases latest.json（支持自动多线路镜像加速），留空可恢复默认地址。",
                        color = FlowColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = updateUrlDraft,
                        onValueChange = { updateUrlDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = false,
                        maxLines = 3,
                        placeholder = { Text("https://...", color = FlowColors.TextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FlowColors.Cyan,
                            unfocusedBorderColor = FlowColors.GlassBorder,
                            focusedTextColor = FlowColors.TextPrimary,
                            unfocusedTextColor = FlowColors.TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setUpdateManifestUrl(updateUrlDraft)
                        showUpdateUrlDialog = false
                    }
                ) {
                    Text("保存", color = FlowColors.Cyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUpdateUrlDialog = false }) {
                    Text("取消", color = FlowColors.TextSecondary)
                }
            }
        )
    }

    previewImageItem?.let { img ->
        Dialog(
            onDismissRequest = { previewImageItem = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xEE05070B))
                    .clickable { previewImageItem = null }
            ) {
                AsyncImage(
                    model = img.thumbUrl,
                    contentDescription = img.name,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentScale = ContentScale.Fit
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = img.name,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row {
                        IconButton(onClick = { viewModel.downloadFile(img) }) {
                            Icon(Icons.Rounded.Download, contentDescription = "下载原图", tint = FlowColors.Cyan)
                        }
                        IconButton(onClick = { previewImageItem = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskRow(
    record: DownloadTaskRecord,
    onCancel: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FlowColors.BgSurface)
            .border(1.dp, FlowColors.Hairline, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.item.name,
                    color = FlowColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusLabel = when (val st = record.state) {
                    MediaDownloadState.Queued -> "等待队列中..."
                    MediaDownloadState.Resolving -> "正在解析 115 原画直链..."
                    is MediaDownloadState.Downloading -> buildString {
                        append("${st.percent}% · ${formatFileBytes(st.downloadedBytes)}")
                        if (st.totalBytes > 0L) append(" / ${formatFileBytes(st.totalBytes)}")
                        val spd = formatTransferSpeed(st.speedBytesPerSec)
                        if (spd.isNotEmpty()) append(" · $spd")
                    }

                    is MediaDownloadState.Completed -> "已完成 · ${st.locationHint}"
                    is MediaDownloadState.Failed -> "失败：${st.message}"
                }
                Text(
                    text = statusLabel,
                    color = when (record.state) {
                        is MediaDownloadState.Completed -> FlowColors.Emerald
                        is MediaDownloadState.Failed -> FlowColors.Rose
                        else -> FlowColors.Cyan
                    },
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            when (record.state) {
                is MediaDownloadState.Completed -> {
                    Icon(Icons.Rounded.DownloadDone, contentDescription = "已完成", tint = FlowColors.Emerald, modifier = Modifier.size(20.dp))
                }

                is MediaDownloadState.Failed -> {
                    TextButton(onClick = onRetry) {
                        Text("重试", color = FlowColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                else -> {
                    IconButton(onClick = onCancel, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "取消", tint = FlowColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        when (val st = record.state) {
            is MediaDownloadState.Downloading -> {
                LinearProgressIndicator(
                    progress = { st.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = FlowColors.Cyan,
                    trackColor = Color(0x28FFFFFF)
                )
            }

            MediaDownloadState.Resolving -> {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = FlowColors.Cyan,
                    trackColor = Color(0x22FFFFFF)
                )
            }

            else -> Unit
        }
    }
}

@Composable
private fun ViewModeIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) Color(0x3338BDF8) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) FlowColors.Cyan else FlowColors.TextSecondary,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun BatchBarActionButton(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (enabled) accentColor.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            color = accentColor,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun SegmentFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0x3338BDF8) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) FlowColors.Cyan else FlowColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0x2838BDF8) else FlowColors.BgCard)
            .border(
                width = 1.dp,
                color = if (selected) FlowColors.Cyan else FlowColors.Hairline,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) FlowColors.Cyan else FlowColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun BottomNavPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) accentColor.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) accentColor else FlowColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = if (selected) accentColor else FlowColors.TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
