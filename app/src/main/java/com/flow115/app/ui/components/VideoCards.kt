package com.flow115.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.flow115.app.data.download.MediaDownloadState
import com.flow115.app.data.model.FileItem
import com.flow115.app.ui.theme.FlowColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoPosterCard(
    item: FileItem,
    downloadState: MediaDownloadState?,
    isBatchMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleStar: () -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isBatchMode && isSelected) FlowColors.Cyan else FlowColors.Hairline
    val borderWidth = if (isBatchMode && isSelected) 1.5.dp else 1.dp

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (isBatchMode && isSelected) Color(0xFF162238) else FlowColors.BgCard)
            .border(borderWidth, borderColor, RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10.5f)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF14192B), Color(0xFF1C233D))
                    )
                )
        ) {
            if (item.thumbUrl.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = item.thumbUrl,
                    contentDescription = item.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    error = { VideoThumbPlaceholder() },
                    loading = { VideoThumbPlaceholder() }
                )
            } else {
                VideoThumbPlaceholder()
            }

            // 底部渐变暗角，保证时长角标清晰可读
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xCC06080E))
                        )
                    )
            )

            // 中心毛玻璃播放图标
            if (!isBatchMode) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .background(Color(0x66080A10))
                        .border(1.dp, Color(0x44FFFFFF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // 左上角画质角标
            val quality = item.qualityBadge
            if (quality.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xA6080A10))
                        .border(0.5.dp, Color(0x33FFFFFF), RoundedCornerShape(7.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = quality,
                        color = if (quality == "4K" || quality == "原画") FlowColors.Cyan else Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 右上角：批量模式下显示勾选框，正常模式下显示 115 星标按钮
            if (isBatchMode) {
                SelectionCheckBadge(
                    selected = isSelected,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0x88080A10))
                        .clickable(onClick = onToggleStar),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = "收藏",
                        tint = if (item.isStarred) FlowColors.Gold else Color(0xCCFFFFFF),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // 右下角视频时长
            val duration = item.formattedDuration()
            if (duration.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xB3080A10))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = duration,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // 底部观看进度条
            val progress = item.progressFraction
            if (progress > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                        .background(Color(0x44FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .background(FlowColors.BrandGradient)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = item.name,
                color = FlowColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val metaText = when (downloadState) {
                    MediaDownloadState.Queued -> "排队中"
                    MediaDownloadState.Resolving -> "解析中"
                    is MediaDownloadState.Downloading -> "下载 ${downloadState.percent}%"
                    is MediaDownloadState.Completed -> "已下载"
                    is MediaDownloadState.Failed -> "重试下载"
                    null -> buildString {
                        append(item.formattedSize().ifEmpty { "视频" })
                        if (item.progressFraction > 0.01f) {
                            append(" · ${(item.progressFraction * 100).toInt()}%")
                        }
                    }
                }
                Text(
                    text = metaText,
                    color = when (downloadState) {
                        is MediaDownloadState.Completed -> FlowColors.Emerald
                        MediaDownloadState.Queued, MediaDownloadState.Resolving, is MediaDownloadState.Downloading -> FlowColors.Cyan
                        is MediaDownloadState.Failed -> FlowColors.Rose
                        null -> if (item.progressFraction > 0.01f) FlowColors.Cyan else FlowColors.TextMuted
                    },
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!isBatchMode) {
                    Spacer(Modifier.width(4.dp))
                    CompactDownloadBadge(
                        downloadState = downloadState,
                        size = 26.dp,
                        onClick = onDownloadClick
                    )
                }
            }
        }
    }
}

/**
 * 列表模式视频条：宽幅横排封面 + 完整标题 + 画质/大小/进度 + 一键收藏与下载按钮
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoListRow(
    item: FileItem,
    downloadState: MediaDownloadState?,
    isBatchMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleStar: () -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isBatchMode && isSelected) FlowColors.Cyan else FlowColors.Hairline
    val borderWidth = if (isBatchMode && isSelected) 1.5.dp else 1.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isBatchMode && isSelected) Color(0xFF162238) else FlowColors.BgCard)
            .border(borderWidth, borderColor, RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isBatchMode) {
            SelectionCheckBadge(selected = isSelected)
        }

        // 左侧圆角视频缩略图
        Box(
            modifier = Modifier
                .width(114.dp)
                .height(68.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF14192B), Color(0xFF1C233D))
                    )
                )
        ) {
            if (item.thumbUrl.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = item.thumbUrl,
                    contentDescription = item.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    error = { VideoThumbPlaceholder(iconSize = 22.dp) },
                    loading = { VideoThumbPlaceholder(iconSize = 22.dp) }
                )
            } else {
                VideoThumbPlaceholder(iconSize = 22.dp)
            }

            val quality = item.qualityBadge
            if (quality.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xB3080A10))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = quality,
                        color = if (quality == "4K" || quality == "原画") FlowColors.Cyan else Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            val duration = item.formattedDuration()
            if (duration.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xC2080A10))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = duration,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            val progress = item.progressFraction
            if (progress > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .align(Alignment.BottomCenter)
                        .background(Color(0x44FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .background(FlowColors.BrandGradient)
                    )
                }
            }
        }

        // 中间标题 + 元信息
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = item.name,
                color = FlowColors.TextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp
            )
            val subInfo = buildString {
                val sz = item.formattedSize()
                if (sz.isNotEmpty()) append(sz)
                if (item.progressFraction > 0.01f) {
                    if (isNotEmpty()) append(" · ")
                    append("已看 ${(item.progressFraction * 100).toInt()}%")
                }
                when (downloadState) {
                    MediaDownloadState.Queued -> {
                        if (isNotEmpty()) append(" · ")
                        append("排队中")
                    }
                    MediaDownloadState.Resolving -> {
                        if (isNotEmpty()) append(" · ")
                        append("解析中")
                    }
                    is MediaDownloadState.Downloading -> {
                        if (isNotEmpty()) append(" · ")
                        append("下载 ${downloadState.percent}%")
                    }
                    is MediaDownloadState.Completed -> {
                        if (isNotEmpty()) append(" · ")
                        append("已保存")
                    }
                    is MediaDownloadState.Failed -> {
                        if (isNotEmpty()) append(" · ")
                        append("下载失败")
                    }
                    null -> Unit
                }
            }
            if (subInfo.isNotEmpty()) {
                Text(
                    text = subInfo,
                    color = when (downloadState) {
                        is MediaDownloadState.Completed -> FlowColors.Emerald
                        MediaDownloadState.Queued, MediaDownloadState.Resolving, is MediaDownloadState.Downloading -> FlowColors.Cyan
                        is MediaDownloadState.Failed -> FlowColors.Rose
                        null -> FlowColors.TextMuted
                    },
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 右侧快捷操作：星标 + 下载
        if (!isBatchMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(FlowColors.BgElevated)
                        .clickable(onClick = onToggleStar),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = "收藏",
                        tint = if (item.isStarred) FlowColors.Gold else FlowColors.TextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                CompactDownloadBadge(
                    downloadState = downloadState,
                    size = 32.dp,
                    onClick = onDownloadClick
                )
            }
        }
    }
}

@Composable
private fun CompactDownloadBadge(
    downloadState: MediaDownloadState?,
    size: Dp,
    onClick: () -> Unit
) {
    val iconSize = (size.value * 0.56f).dp
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                when (downloadState) {
                    is MediaDownloadState.Completed -> Color(0x2234D399)
                    MediaDownloadState.Queued, MediaDownloadState.Resolving, is MediaDownloadState.Downloading -> Color(0x2238BDF8)
                    is MediaDownloadState.Failed -> Color(0x22FB7185)
                    null -> FlowColors.BgElevated
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        when (downloadState) {
            MediaDownloadState.Queued -> Icon(
                imageVector = Icons.Rounded.HourglassEmpty,
                contentDescription = "排队中",
                tint = FlowColors.Cyan,
                modifier = Modifier.size(iconSize)
            )

            MediaDownloadState.Resolving -> CircularProgressIndicator(
                modifier = Modifier.size(iconSize),
                color = FlowColors.Cyan,
                strokeWidth = 2.dp
            )

            is MediaDownloadState.Downloading -> CircularProgressIndicator(
                progress = { downloadState.progress.coerceIn(0.05f, 1f) },
                modifier = Modifier.size(iconSize + 2.dp),
                color = FlowColors.Cyan,
                trackColor = Color(0x33FFFFFF),
                strokeWidth = 2.dp
            )

            is MediaDownloadState.Completed -> Icon(
                imageVector = Icons.Rounded.DownloadDone,
                contentDescription = "已下载",
                tint = FlowColors.Emerald,
                modifier = Modifier.size(iconSize)
            )

            else -> Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = "下载",
                tint = if (downloadState is MediaDownloadState.Failed) FlowColors.Rose else FlowColors.TextSecondary,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
private fun SelectionCheckBadge(
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) Color(0xFF04131E) else Color(0x88080A10)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (selected) "已选中" else "未选中",
            tint = if (selected) FlowColors.Cyan else Color(0xCCFFFFFF),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun VideoThumbPlaceholder(iconSize: Dp = 34.dp) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF13182A), Color(0xFF1A223B))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Movie,
            contentDescription = null,
            tint = Color(0x3338BDF8),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun FolderListRow(
    folder: FileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(FlowColors.BgCard)
            .border(1.dp, FlowColors.Hairline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (folder.isStarred) Color(0x22FBBF24) else Color(0x1F38BDF8)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = if (folder.isStarred) FlowColors.Gold else FlowColors.Cyan,
                modifier = Modifier.size(21.dp)
            )
        }
        Text(
            text = folder.name,
            color = FlowColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (folder.isStarred) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = "已收藏",
                tint = FlowColors.Gold,
                modifier = Modifier.size(15.dp)
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = FlowColors.TextMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NonVideoFileRow(
    item: FileItem,
    downloadState: MediaDownloadState?,
    isBatchMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onToggleStar: () -> Unit = {},
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isBatchMode && isSelected) FlowColors.Cyan else FlowColors.Hairline
    val borderWidth = if (isBatchMode && isSelected) 1.5.dp else 1.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(if (isBatchMode && isSelected) Color(0xFF162238) else FlowColors.BgCard)
            .border(borderWidth, borderColor, RoundedCornerShape(15.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isBatchMode) {
            SelectionCheckBadge(selected = isSelected)
        }

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(FlowColors.BgElevated),
            contentAlignment = Alignment.Center
        ) {
            if (item.isImage && item.thumbUrl.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = item.thumbUrl,
                    contentDescription = item.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    error = {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = FlowColors.Indigo,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                )
            } else {
                Icon(
                    imageVector = if (item.isImage) Icons.Rounded.Image else Icons.AutoMirrored.Rounded.InsertDriveFile,
                    contentDescription = null,
                    tint = if (item.isImage) FlowColors.Indigo else FlowColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = FlowColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subInfo = buildString {
                if (item.ext.isNotBlank()) append(item.ext.uppercase())
                if (item.formattedSize().isNotEmpty()) {
                    if (isNotEmpty()) append(" · ")
                    append(item.formattedSize())
                }
                when (downloadState) {
                    MediaDownloadState.Queued -> append(" · 排队中")
                    MediaDownloadState.Resolving -> append(" · 解析中...")
                    is MediaDownloadState.Downloading -> append(" · 下载 ${downloadState.percent}%")
                    is MediaDownloadState.Completed -> append(" · 已保存")
                    is MediaDownloadState.Failed -> append(" · 下载失败")
                    null -> Unit
                }
            }
            if (subInfo.isNotEmpty()) {
                Text(
                    text = subInfo,
                    color = when (downloadState) {
                        is MediaDownloadState.Completed -> FlowColors.Emerald
                        MediaDownloadState.Queued, MediaDownloadState.Resolving, is MediaDownloadState.Downloading -> FlowColors.Cyan
                        is MediaDownloadState.Failed -> FlowColors.Rose
                        null -> FlowColors.TextMuted
                    },
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!isBatchMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (item.fileId.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(FlowColors.BgElevated)
                            .clickable(onClick = onToggleStar),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (item.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "收藏",
                            tint = if (item.isStarred) FlowColors.Gold else FlowColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                CompactDownloadBadge(
                    downloadState = downloadState,
                    size = 32.dp,
                    onClick = onDownloadClick
                )
            }
        }
    }
}

@Composable
fun VideoGridSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(2) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(FlowColors.BgCard.copy(alpha = alpha))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10.5f)
                                .background(FlowColors.BgElevated.copy(alpha = alpha))
                        )
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 10.dp)
                                .fillMaxWidth(0.8f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(FlowColors.BgElevated.copy(alpha = alpha))
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 10.dp)
                                .fillMaxWidth(0.4f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(FlowColors.BgElevated.copy(alpha = alpha))
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}
