package com.flow115.app.ui.feed

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.flow115.app.data.download.MediaDownloadState
import com.flow115.app.data.model.FileItem
import com.flow115.app.data.model.QualityMode
import com.flow115.app.data.update.formatFileBytes
import com.flow115.app.data.update.formatTransferSpeed
import com.flow115.app.ui.theme.FlowColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun VideoFeedScreen(
    viewModel: VideoFeedViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var showQueueDrawer by remember { mutableStateOf(false) }

    // 保持屏幕常亮 & 退出时恢复竖屏与系统栏
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.setImmersiveSystemBars(false)
        }
    }

    // 横竖屏沉浸式系统栏联动
    LaunchedEffect(state.isLandscape, activity) {
        activity?.requestedOrientation = if (state.isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        activity?.setImmersiveSystemBars(state.isLandscape)
    }

    // 切后台自动暂停并上报进度；离开页面时兜底停止播放
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> viewModel.onHostPause()
                Lifecycle.Event.ON_RESUME -> viewModel.onHostResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onHostPause()
        }
    }

    BackHandler {
        if (state.isLandscape) {
            viewModel.setLandscape(false)
        } else {
            onBack()
        }
    }

    if (state.items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("暂无可播放视频", color = FlowColors.TextSecondary)
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onBack) {
                    Text("返回列表", color = FlowColors.Cyan)
                }
            }
        }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = state.initialIndex.coerceIn(0, state.items.lastIndex),
        pageCount = { state.items.size }
    )

    // 监听翻页落定：触发当前页秒开 + N+1 预热
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                viewModel.onPageSettled(settled)
            }
    }

    // 自动连播事件：顺滑滚向下一个视频
    LaunchedEffect(Unit) {
        viewModel.autoSwipeEvents.collect { targetIndex ->
            if (targetIndex in state.items.indices) {
                pagerState.animateScrollToPage(targetIndex)
            }
        }
    }

    // 轻提示自动消失
    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(1800L)
            viewModel.clearToast()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            key = { index -> state.items[index].pickCode.ifBlank { index } },
            modifier = Modifier.fillMaxSize()
        ) { pageIndex ->
            val item = state.items[pageIndex]
            val pageState = state.pageStates[pageIndex] ?: PagePlaybackState()
            val player = remember(pageIndex, pageState.playerBindNonce) {
                viewModel.getPlayerForPage(pageIndex)
            }
            val isCurrentPage = pageIndex == pagerState.currentPage
            val downloadKey = item.pickCode.ifBlank { item.uniqueKey }
            val downloadState = state.downloads[downloadKey]

            VideoFeedPage(
                item = item,
                pageIndex = pageIndex,
                totalCount = state.items.size,
                queueTitle = state.queueTitle,
                pageState = pageState,
                downloadState = downloadState,
                player = player,
                isCurrentPage = isCurrentPage,
                currentPositionMs = if (isCurrentPage) state.currentPositionMs else 0L,
                currentDurationMs = if (isCurrentPage) state.currentDurationMs else (item.playLongSeconds * 1000).toLong(),
                playbackSpeed = state.playbackSpeed,
                isFastForwarding = isCurrentPage && state.isLongPressFastForward,
                autoAdvance = state.autoAdvance,
                hudAutoHideSec = state.hudAutoHideSec,
                isQueueDrawerOpen = showQueueDrawer,
                preferFillScreen = state.preferFillScreen,
                isLandscape = state.isLandscape,
                isCleanMode = state.isCleanMode,
                onBack = {
                    if (state.isLandscape) viewModel.setLandscape(false) else onBack()
                },
                onTogglePlayPause = { viewModel.togglePlayPause(pageIndex) },
                onDoubleTapStar = { viewModel.toggleStar(pageIndex, forceStarOnly = true) },
                onToggleStar = { viewModel.toggleStar(pageIndex, forceStarOnly = false) },
                onDownloadClick = { viewModel.downloadVideo(pageIndex) },
                onLongPressFastForward = viewModel::setLongPressFastForward,
                onToggleQuality = { viewModel.toggleQuality(pageIndex) },
                onCycleSpeed = viewModel::cycleSpeed,
                onToggleFill = viewModel::toggleFillScreen,
                onToggleAutoAdvance = viewModel::toggleAutoAdvance,
                onToggleLandscape = { viewModel.setLandscape(!state.isLandscape) },
                onToggleCleanMode = viewModel::toggleCleanMode,
                onOpenQueue = { showQueueDrawer = true },
                onRetry = { viewModel.retryPage(pageIndex) },
                onRestartFromBeginning = { viewModel.restartFromBeginning(pageIndex) },
                onDismissResume = { viewModel.dismissResumePrompt(pageIndex) },
                onSeekStart = viewModel::onSeekStart,
                onSeekPreview = viewModel::onSeekPreview,
                onSeekCommit = viewModel::onSeekCommit
            )
        }

        // 顶部悬浮 Toast 胶囊
        AnimatedVisibility(
            visible = !state.toastMessage.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xCC111624))
                    .border(1.dp, FlowColors.GlassBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = state.toastMessage.orEmpty(),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    // 选集 / 队列快速跳转抽屉
    if (showQueueDrawer) {
        ModalBottomSheet(
            onDismissRequest = { showQueueDrawer = false },
            containerColor = FlowColors.BgCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.62f)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = state.queueTitle.ifBlank { "当前播放队列" },
                            color = FlowColors.TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "共 ${state.items.size} 个视频 · 上下滑动或点选跳转",
                            color = FlowColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "${pagerState.currentPage + 1}/${state.items.size}",
                        color = FlowColors.Cyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(state.items, key = { idx, item -> "${item.pickCode}_$idx" }) { idx, item ->
                        val isPlayingItem = idx == pagerState.currentPage
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isPlayingItem) Color(0x2238BDF8) else FlowColors.BgSurface)
                                .border(
                                    width = 1.dp,
                                    color = if (isPlayingItem) FlowColors.Cyan else FlowColors.Hairline,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    showQueueDrawer = false
                                    coroutineScope.launch { pagerState.scrollToPage(idx) }
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(72.dp)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(FlowColors.BgElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.thumbUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = item.thumbUrl,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                if (isPlayingItem) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(0x66000000)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = FlowColors.Cyan,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    color = if (isPlayingItem) FlowColors.Cyan else FlowColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (isPlayingItem) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = listOfNotNull(
                                        item.formattedDuration().takeIf { it.isNotEmpty() },
                                        item.formattedSize().takeIf { it.isNotEmpty() }
                                    ).joinToString(" · "),
                                    color = FlowColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            if (item.isStarred) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = FlowColors.Gold,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoFeedPage(
    item: FileItem,
    pageIndex: Int,
    totalCount: Int,
    queueTitle: String,
    pageState: PagePlaybackState,
    downloadState: MediaDownloadState?,
    player: ExoPlayer?,
    isCurrentPage: Boolean,
    currentPositionMs: Long,
    currentDurationMs: Long,
    playbackSpeed: Float,
    isFastForwarding: Boolean,
    autoAdvance: Boolean,
    hudAutoHideSec: Int,
    isQueueDrawerOpen: Boolean,
    preferFillScreen: Boolean,
    isLandscape: Boolean,
    isCleanMode: Boolean,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onDoubleTapStar: () -> Unit,
    onToggleStar: () -> Unit,
    onDownloadClick: () -> Unit,
    onLongPressFastForward: (Boolean) -> Unit,
    onToggleQuality: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleFill: () -> Unit,
    onToggleAutoAdvance: () -> Unit,
    onToggleLandscape: () -> Unit,
    onToggleCleanMode: () -> Unit,
    onOpenQueue: () -> Unit,
    onRetry: () -> Unit,
    onRestartFromBeginning: () -> Unit,
    onDismissResume: () -> Unit,
    onSeekStart: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit
) {
    var starBurstOffset by remember { mutableStateOf<Offset?>(null) }
    val burstScale by animateFloatAsState(
        targetValue = if (starBurstOffset != null) 1.25f else 0.2f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "starBurst"
    )
    LaunchedEffect(starBurstOffset) {
        if (starBurstOffset != null) {
            delay(650L)
            starBurstOffset = null
        }
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableFloatStateOf(0f) }
    var isGestureSeeking by remember { mutableStateOf(false) }
    var gestureStartMs by remember { mutableFloatStateOf(0f) }
    var gestureTargetMs by remember { mutableFloatStateOf(0f) }

    // 沉浸式控件自动隐藏：播放一段时间后淡出所有按钮仅保留纯视频；按屏幕暂停立刻唤出并常显，恢复播放后延时淡出
    var controlsVisible by remember(pageIndex) { mutableStateOf(true) }
    var hudInteractionNonce by remember(pageIndex) { mutableIntStateOf(0) }
    fun bumpHudTimer() {
        controlsVisible = true
        hudInteractionNonce += 1
    }

    LaunchedEffect(isCurrentPage) {
        if (isCurrentPage) {
            controlsVisible = true
            hudInteractionNonce += 1
        }
    }

    LaunchedEffect(
        isCurrentPage,
        controlsVisible,
        pageState.isPlaying,
        pageState.hasFirstFrame,
        isScrubbing,
        isGestureSeeking,
        isQueueDrawerOpen,
        isCleanMode,
        hudInteractionNonce,
        hudAutoHideSec
    ) {
        if (!isCurrentPage) return@LaunchedEffect
        if (!pageState.isPlaying) {
            controlsVisible = true
            return@LaunchedEffect
        }
        if (pageState.hasFirstFrame &&
            controlsVisible &&
            !isCleanMode &&
            !isScrubbing &&
            !isGestureSeeking &&
            !isQueueDrawerOpen &&
            hudAutoHideSec > 0
        ) {
            delay(hudAutoHideSec * 1000L)
            controlsVisible = false
        }
    }

    val showHud = !isCleanMode && controlsVisible

    LaunchedEffect(pageState.resumedFromMs, isCurrentPage) {
        if (isCurrentPage && pageState.resumedFromMs > 0L) {
            delay(5000L)
            onDismissResume()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(pageIndex) {
                detectTapGestures(
                    onTap = {
                        onTogglePlayPause()
                        controlsVisible = true
                        hudInteractionNonce += 1
                    },
                    onDoubleTap = { offset ->
                        starBurstOffset = offset
                        onDoubleTapStar()
                    },
                    onLongPress = {
                        onLongPressFastForward(true)
                    },
                    onPress = {
                        tryAwaitRelease()
                        onLongPressFastForward(false)
                    }
                )
            }
            .pointerInput(pageIndex, currentDurationMs) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        if (currentDurationMs > 0L) {
                            isGestureSeeking = true
                            gestureStartMs = currentPositionMs.toFloat()
                            gestureTargetMs = currentPositionMs.toFloat()
                            onSeekStart()
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        if (isGestureSeeking && currentDurationMs > 0L) {
                            change.consume()
                            val widthPx = size.width.toFloat().coerceAtLeast(1f)
                            val spanMs = minOf(currentDurationMs.toFloat(), 180_000f).coerceAtLeast(30_000f)
                            val deltaMs = (dragAmount / widthPx) * spanMs
                            gestureTargetMs = (gestureTargetMs + deltaMs)
                                .coerceIn(0f, currentDurationMs.toFloat())
                            onSeekPreview(gestureTargetMs.toLong())
                        }
                    },
                    onDragEnd = {
                        if (isGestureSeeking) {
                            isGestureSeeking = false
                            onSeekCommit(gestureTargetMs.toLong())
                        }
                    },
                    onDragCancel = {
                        if (isGestureSeeking) {
                            isGestureSeeking = false
                            onSeekCommit(gestureStartMs.toLong())
                        }
                    }
                )
            }
    ) {
        val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val videoW = pageState.videoWidth.toFloat()
        val videoH = pageState.videoHeight.toFloat()

        // 竖屏视频默认铺满（抖音质感），横屏视频默认完整适应；支持用户手动切换
        val isPortraitVideo = videoW > 0f && videoH > 0f && videoH > videoW
        val useCropFill = preferFillScreen || (isPortraitVideo && !isLandscape)

        val (renderW, renderH) = remember(containerW, containerH, videoW, videoH, useCropFill) {
            if (videoW <= 0f || videoH <= 0f) {
                containerW to containerH
            } else {
                val videoRatio = videoW / videoH
                val boxRatio = containerW / containerH
                if (useCropFill) {
                    if (videoRatio > boxRatio) {
                        (containerH * videoRatio) to containerH
                    } else {
                        containerW to (containerW / videoRatio)
                    }
                } else {
                    if (videoRatio > boxRatio) {
                        containerW to (containerW / videoRatio)
                    } else {
                        (containerH * videoRatio) to containerH
                    }
                }
            }
        }
        val density = LocalDensity.current

        // 核心视频渲染层：TextureView 完美适配 VerticalPager 滑动，零黑块裁切异常
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(with(density) { renderW.toDp() })
                .height(with(density) { renderH.toDp() })
        ) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        keepScreenOn = true
                    }
                },
                update = { textureView ->
                    val prevPlayer = textureView.tag as? ExoPlayer
                    if (prevPlayer !== player) {
                        prevPlayer?.clearVideoTextureView(textureView)
                        textureView.tag = player
                        player?.setVideoTextureView(textureView)
                    }
                },
                onRelease = { textureView ->
                    (textureView.tag as? ExoPlayer)?.clearVideoTextureView(textureView)
                    textureView.tag = null
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // 零黑屏首帧封面占位：首帧渲染出来瞬间丝滑淡出
        val thumbAlpha by animateFloatAsState(
            targetValue = if (pageState.hasFirstFrame) 0f else 1f,
            animationSpec = tween(220),
            label = "thumbFade"
        )
        if (thumbAlpha > 0.01f && item.thumbUrl.isNotBlank()) {
            AsyncImage(
                model = item.thumbUrl,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(thumbAlpha),
                contentScale = if (useCropFill) ContentScale.Crop else ContentScale.Fit
            )
        }

        // 上下微渐变遮罩，跟随 HUD 平滑显隐，隐藏后画面 100% 纯净无遮挡
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(340)),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent)))
            )
        }
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(340)),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
            )
        }

        // 中央暂停指示图标
        AnimatedVisibility(
            visible = isCurrentPage && pageState.hasFirstFrame && !pageState.isPlaying && !pageState.isBuffering && pageState.errorMessage == null,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color(0x77080A10))
                    .border(1.dp, Color(0x44FFFFFF), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "播放",
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        // 缓冲/线路切换微提示
        if (isCurrentPage && pageState.isBuffering && pageState.errorMessage == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(34.dp),
                    color = FlowColors.Cyan,
                    strokeWidth = 3.dp
                )
                if (!pageState.statusNotice.isNullOrBlank()) {
                    Text(
                        text = pageState.statusNotice,
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x99080A10))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // 播放错误自愈重试卡片
        if (!pageState.errorMessage.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xCC121520))
                    .border(1.dp, FlowColors.GlassBorder, RoundedCornerShape(20.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = pageState.errorMessage,
                    color = FlowColors.TextPrimary,
                    fontSize = 13.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = onRetry) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = FlowColors.Cyan)
                        Spacer(Modifier.width(4.dp))
                        Text("重试", color = FlowColors.Cyan, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = onToggleQuality) {
                        Icon(Icons.Rounded.Hd, contentDescription = null, tint = FlowColors.Gold)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (pageState.activeQuality == QualityMode.INSTANT_M3U8) "切原画" else "切极速",
                            color = FlowColors.Gold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 横向滑屏快进/快退实时预览卡片
        AnimatedVisibility(
            visible = isGestureSeeking && currentDurationMs > 0L,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val deltaSec = ((gestureTargetMs - gestureStartMs) / 1000f).roundToInt()
            val deltaLabel = if (deltaSec >= 0) "+${deltaSec}s" else "${deltaSec}s"
            val ratio = (gestureTargetMs / currentDurationMs.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xCC0A0D16))
                    .border(1.dp, FlowColors.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = deltaLabel,
                    color = FlowColors.Cyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${formatTimeMs(gestureTargetMs.toLong())} / ${formatTimeMs(currentDurationMs)}",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Box(
                    modifier = Modifier
                        .width(150.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0x33FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio)
                            .fillMaxHeight()
                            .background(FlowColors.BrandGradient)
                    )
                }
            }
        }

        // 云端断点续播提示胶囊
        AnimatedVisibility(
            visible = !isCleanMode && isCurrentPage && pageState.resumedFromMs > 0L && pageState.hasFirstFrame,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 16.dp, bottom = 140.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xCC111624))
                    .border(1.dp, FlowColors.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "已从 ${formatTimeMs(pageState.resumedFromMs)} 续播",
                    color = Color(0xEEFFFFFF),
                    fontSize = 12.sp
                )
                Text(
                    text = "从头看",
                    color = FlowColors.Cyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onRestartFromBeginning)
                )
            }
        }

        // 长按 2.0x 极速倍速浮窗
        AnimatedVisibility(
            visible = isFastForwarding,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xCC0A0E18))
                    .border(1.dp, FlowColors.Cyan.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.FastForward, contentDescription = null, tint = FlowColors.Cyan, modifier = Modifier.size(16.dp))
                Text("2.0x 倍速快进中", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 双击收藏光效
        starBurstOffset?.let { pos ->
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = FlowColors.Gold,
                modifier = Modifier
                    .offset { IntOffset((pos.x - 44.dp.toPx()).roundToInt(), (pos.y - 44.dp.toPx()).roundToInt()) }
                    .size(88.dp)
                    .scale(burstScale)
            )
        }

        // 顶部导航与画质/横屏栏（播放一段时间后平滑淡出，暂停立即出现）
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(340)),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0x55080A10))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = Color.White
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = queueTitle.ifBlank { "视频流" },
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${pageIndex + 1} / $totalCount",
                        color = Color(0xCCFFFFFF),
                        fontSize = 11.sp
                    )
                }

                // 一键切换 极速 M3U8 <-> 原画直链
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (pageState.activeQuality == QualityMode.ORIGINAL) Color(0x33FBBF24)
                            else Color(0x3338BDF8)
                        )
                        .border(
                            width = 1.dp,
                            color = if (pageState.activeQuality == QualityMode.ORIGINAL) FlowColors.Gold else FlowColors.Cyan,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            bumpHudTimer()
                            onToggleQuality()
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = pageState.activeQuality.shortLabel,
                        color = if (pageState.activeQuality == QualityMode.ORIGINAL) FlowColors.Gold else FlowColors.Cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.width(8.dp))

                IconButton(
                    onClick = {
                        bumpHudTimer()
                        onToggleLandscape()
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0x55080A10))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenRotation,
                        contentDescription = "横竖屏",
                        tint = if (isLandscape) FlowColors.Cyan else Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        // 右侧抖音式悬浮玻璃操作栏（自动延时淡出，暂停立现，交互重置延时）
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(340)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 12.dp, bottom = 92.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FeedActionButton(
                    icon = if (item.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    label = if (item.isStarred) "已收藏" else "收藏",
                    tint = if (item.isStarred) FlowColors.Gold else Color.White,
                    onClick = {
                        bumpHudTimer()
                        onToggleStar()
                    }
                )
                FeedDownloadButton(
                    downloadState = downloadState,
                    onClick = {
                        bumpHudTimer()
                        onDownloadClick()
                    }
                )
                FeedActionButton(
                    icon = Icons.Rounded.Speed,
                    label = "${playbackSpeed}x",
                    tint = if (playbackSpeed != 1.0f) FlowColors.Cyan else Color.White,
                    onClick = {
                        bumpHudTimer()
                        onCycleSpeed()
                    }
                )
                FeedActionButton(
                    icon = Icons.Rounded.AspectRatio,
                    label = if (preferFillScreen) "铺满" else "适应",
                    tint = if (preferFillScreen) FlowColors.Cyan else Color.White,
                    onClick = {
                        bumpHudTimer()
                        onToggleFill()
                    }
                )
                FeedActionButton(
                    icon = if (autoAdvance) Icons.Rounded.Autorenew else Icons.Rounded.RepeatOne,
                    label = if (autoAdvance) "连播" else "循环",
                    tint = if (autoAdvance) FlowColors.Cyan else Color.White,
                    onClick = {
                        bumpHudTimer()
                        onToggleAutoAdvance()
                    }
                )
                FeedActionButton(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    label = "选集",
                    tint = Color.White,
                    onClick = {
                        bumpHudTimer()
                        onOpenQueue()
                    }
                )
                FeedActionButton(
                    icon = Icons.Rounded.VisibilityOff,
                    label = "清屏",
                    tint = Color(0xCCFFFFFF),
                    onClick = onToggleCleanMode
                )
            }
        }

        // 底部标题 + 可拖动进度条（自动延时淡出，暂停立现）
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(340)),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 62.dp)
                ) {
                    Text(
                        text = item.name,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 20.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    if (downloadState is MediaDownloadState.Downloading) {
                        val spd = formatTransferSpeed(downloadState.speedBytesPerSec)
                        Text(
                            text = buildString {
                                append("原画下载中 ${downloadState.percent}% · ${formatFileBytes(downloadState.downloadedBytes)}")
                                if (downloadState.totalBytes > 0L) append("/${formatFileBytes(downloadState.totalBytes)}")
                                if (spd.isNotEmpty()) append(" · $spd")
                            },
                            color = FlowColors.Cyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .padding(bottom = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x99080A10))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val tags = listOfNotNull(
                            item.qualityBadge.takeIf { it.isNotEmpty() },
                            item.formattedSize().takeIf { it.isNotEmpty() },
                            if (pageState.activeQuality == QualityMode.INSTANT_M3U8) "秒开流" else "原画直连"
                        )
                        tags.forEach { tag ->
                            Text(
                                text = tag,
                                color = Color(0xCCFFFFFF),
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x44FFFFFF))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                // 拖动时显示放大时间提示
                val safeDuration = currentDurationMs.coerceAtLeast(1L)
                val displayedPos = if (isScrubbing) scrubPositionMs.toLong() else currentPositionMs
                if (isScrubbing) {
                    Text(
                        text = "${formatTimeMs(displayedPos)}  /  ${formatTimeMs(currentDurationMs)}",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(bottom = 4.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatTimeMs(displayedPos),
                        color = Color(0xCCFFFFFF),
                        fontSize = 11.sp
                    )
                    Slider(
                        value = (displayedPos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { fraction ->
                            bumpHudTimer()
                            if (!isScrubbing) {
                                isScrubbing = true
                                onSeekStart()
                            }
                            scrubPositionMs = fraction * safeDuration
                            onSeekPreview(scrubPositionMs.toLong())
                        },
                        onValueChangeFinished = {
                            isScrubbing = false
                            bumpHudTimer()
                            onSeekCommit(scrubPositionMs.toLong())
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = FlowColors.Cyan,
                            activeTrackColor = FlowColors.Cyan,
                            inactiveTrackColor = Color(0x44FFFFFF)
                        )
                    )
                    Text(
                        text = formatTimeMs(currentDurationMs),
                        color = Color(0xCCFFFFFF),
                        fontSize = 11.sp
                    )
                }
            }
        }

        if (isCleanMode) {
            // 手动清屏模式下右下角留一个极轻透明的退出清屏按钮
            IconButton(
                onClick = {
                    onToggleCleanMode()
                    bumpHudTimer()
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0x44000000))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = "退出清屏",
                    tint = Color(0xCCFFFFFF),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun FeedDownloadButton(
    downloadState: MediaDownloadState?,
    onClick: () -> Unit
) {
    val label = when (downloadState) {
        MediaDownloadState.Queued -> "排队中"
        MediaDownloadState.Resolving -> "解析中"
        is MediaDownloadState.Downloading -> "${downloadState.percent}%"
        is MediaDownloadState.Completed -> "已保存"
        is MediaDownloadState.Failed -> "重试"
        null -> "下载"
    }
    val tint = when (downloadState) {
        MediaDownloadState.Queued, MediaDownloadState.Resolving, is MediaDownloadState.Downloading -> FlowColors.Cyan
        is MediaDownloadState.Completed -> FlowColors.Emerald
        is MediaDownloadState.Failed -> FlowColors.Rose
        null -> Color.White
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color(0x55080A10))
                .border(0.8.dp, if (downloadState != null) tint.copy(alpha = 0.65f) else Color(0x33FFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when (downloadState) {
                MediaDownloadState.Queued -> {
                    Icon(
                        imageVector = Icons.Rounded.HourglassEmpty,
                        contentDescription = "排队中",
                        tint = FlowColors.Cyan,
                        modifier = Modifier.size(22.dp)
                    )
                }

                MediaDownloadState.Resolving -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = FlowColors.Cyan,
                        strokeWidth = 2.4.dp
                    )
                }

                is MediaDownloadState.Downloading -> {
                    CircularProgressIndicator(
                        progress = { downloadState.progress.coerceIn(0.04f, 1f) },
                        modifier = Modifier.size(34.dp),
                        color = FlowColors.Cyan,
                        trackColor = Color(0x33FFFFFF),
                        strokeWidth = 2.8.dp
                    )
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "下载中",
                        tint = FlowColors.Cyan,
                        modifier = Modifier.size(16.dp)
                    )
                }

                is MediaDownloadState.Completed -> {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "已保存",
                        tint = FlowColors.Emerald,
                        modifier = Modifier.size(23.dp)
                    )
                }

                else -> {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "下载视频",
                        tint = tint,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = if (downloadState != null) tint else Color(0xEEFFFFFF),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun FeedActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color(0x55080A10))
                .border(0.8.dp, Color(0x33FFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(23.dp)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = Color(0xEEFFFFFF),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Activity.setImmersiveSystemBars(immersive: Boolean) {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (immersive) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
    }
}
