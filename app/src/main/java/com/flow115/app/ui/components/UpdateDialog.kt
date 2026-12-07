package com.flow115.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flow115.app.BuildConfig
import com.flow115.app.data.update.ApkInstaller
import com.flow115.app.data.update.UpdateManager
import com.flow115.app.data.update.UpdateState
import com.flow115.app.data.update.formatFileBytes
import com.flow115.app.data.update.formatTransferSpeed
import com.flow115.app.ui.theme.FlowColors

@Composable
fun UpdateDialogHost(updateManager: UpdateManager) {
    val visible by updateManager.dialogVisible.collectAsStateWithLifecycle()
    val state by updateManager.state.collectAsStateWithLifecycle()
    if (!visible || state is UpdateState.Idle) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var canInstall by remember { mutableStateOf(ApkInstaller.canInstallPackages(context)) }
    var installError by remember { mutableStateOf<String?>(null) }
    var autoLaunchedForCode by remember { mutableStateOf(-1) }

    // 从系统“允许安装未知应用”设置返回后自动检测并拉起安装
    DisposableEffect(lifecycleOwner, state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val allowedNow = ApkInstaller.canInstallPackages(context)
                val wasBlocked = !canInstall
                canInstall = allowedNow
                if (wasBlocked && allowedNow && state is UpdateState.ReadyToInstall) {
                    val ready = state as UpdateState.ReadyToInstall
                    ApkInstaller.launchInstaller(context, ready.apkFile)
                        .onFailure { installError = it.message }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state, canInstall) {
        if (state is UpdateState.ReadyToInstall) {
            val ready = state as UpdateState.ReadyToInstall
            if (canInstall && autoLaunchedForCode != ready.manifest.versionCode) {
                autoLaunchedForCode = ready.manifest.versionCode
                ApkInstaller.launchInstaller(context, ready.apkFile)
                    .onFailure { installError = it.message }
            }
        } else {
            installError = null
        }
    }

    val isBusy = state is UpdateState.Downloading || state is UpdateState.Verifying

    Dialog(
        onDismissRequest = { if (!isBusy) updateManager.dismissDialog() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            shape = RoundedCornerShape(26.dp),
            color = FlowColors.BgCard,
            tonalElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, FlowColors.GlassBorder, RoundedCornerShape(26.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (val s = state) {
                    UpdateState.Idle -> Unit

                    UpdateState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                color = FlowColors.Cyan,
                                strokeWidth = 2.8.dp
                            )
                            Column {
                                Text(
                                    text = "正在检查更新...",
                                    color = FlowColors.TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "当前版本 v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                                    color = FlowColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    is UpdateState.UpToDate -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = FlowColors.Emerald,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "已是最新版本",
                                    color = FlowColors.TextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Flow115 v${s.currentVersionName} 已是当前最新构建",
                                    color = FlowColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        GradientActionButton(
                            label = "知道了",
                            onClick = { updateManager.dismissDialog() }
                        )
                    }

                    is UpdateState.Available -> {
                        UpdateHeader(
                            title = "发现新版本 Flow115",
                            versionName = s.manifest.versionName,
                            sizeBytes = s.manifest.sizeBytes,
                            publishedAt = s.manifest.publishedAt,
                            onClose = { updateManager.dismissDialog(rememberSkip = false) }
                        )
                        ChangelogBox(lines = s.manifest.changelog)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { updateManager.dismissDialog(rememberSkip = true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("稍后再说", color = FlowColors.TextSecondary)
                            }
                            GradientActionButton(
                                label = "立即更新",
                                icon = Icons.Rounded.Download,
                                onClick = { updateManager.startDownload(s.manifest) },
                                modifier = Modifier.weight(1.45f)
                            )
                        }
                    }

                    is UpdateState.Downloading -> {
                        UpdateHeader(
                            title = "正在下载新版安装包",
                            versionName = s.manifest.versionName,
                            sizeBytes = s.totalBytes.takeIf { it > 0 } ?: s.manifest.sizeBytes,
                            publishedAt = s.manifest.publishedAt,
                            onClose = null
                        )

                        val animatedProgress by animateFloatAsState(
                            targetValue = if (s.progress >= 0f) s.progress else 0f,
                            animationSpec = tween(120),
                            label = "otaProgress"
                        )
                        val percent = if (s.progress >= 0f) (s.progress * 100).toInt().coerceIn(0, 100) else -1

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    text = if (percent >= 0) "$percent%" else "下载中...",
                                    color = FlowColors.Cyan,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = buildString {
                                        append(formatFileBytes(s.downloadedBytes))
                                        if (s.totalBytes > 0L) {
                                            append(" / ")
                                            append(formatFileBytes(s.totalBytes))
                                        }
                                        val spd = formatTransferSpeed(s.speedBytesPerSec)
                                        if (spd.isNotEmpty()) {
                                            append(" · ")
                                            append(spd)
                                        }
                                    },
                                    color = FlowColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }

                            if (s.progress >= 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(FlowColors.BgElevated)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(animatedProgress.coerceAtLeast(0.02f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(FlowColors.BrandGradient)
                                    )
                                }
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = FlowColors.Cyan,
                                    trackColor = FlowColors.BgElevated
                                )
                            }

                            Text(
                                text = "下载完成后将自动校验 SHA-256 并唤起同签名覆盖安装",
                                color = FlowColors.TextMuted,
                                fontSize = 11.sp
                            )
                        }

                        OutlinedButton(
                            onClick = { updateManager.cancelDownload() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("取消下载", color = FlowColors.TextSecondary)
                        }
                    }

                    is UpdateState.Verifying -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                color = FlowColors.Cyan,
                                strokeWidth = 2.8.dp
                            )
                            Column {
                                Text(
                                    text = "正在校验安装包完整性...",
                                    color = FlowColors.TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "核验 SHA-256 哈希，确保安装包安全完整",
                                    color = FlowColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    is UpdateState.ReadyToInstall -> {
                        UpdateHeader(
                            title = "下载完成，准备覆盖升级",
                            versionName = s.manifest.versionName,
                            sizeBytes = s.apkFile.length(),
                            publishedAt = s.manifest.publishedAt,
                            onClose = { updateManager.dismissDialog() }
                        )

                        if (!canInstall) {
                            Text(
                                text = "首次应用内升级需授权 Flow115「安装未知应用」，开启后返回本页面即可一键无缝覆盖更新（保留所有登录信息与设置）。",
                                color = FlowColors.Gold,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                            GradientActionButton(
                                label = "去开启安装权限",
                                icon = Icons.Rounded.InstallMobile,
                                onClick = { ApkInstaller.openInstallPermissionSettings(context) }
                            )
                        } else {
                            Text(
                                text = "安装包已通过 SHA-256 校验，点击下方按钮立即覆盖升级。",
                                color = FlowColors.Emerald,
                                fontSize = 13.sp
                            )
                            if (!installError.isNullOrBlank()) {
                                Text(text = installError.orEmpty(), color = FlowColors.Rose, fontSize = 12.sp)
                            }
                            GradientActionButton(
                                label = "立即覆盖安装",
                                icon = Icons.Rounded.InstallMobile,
                                onClick = {
                                    ApkInstaller.launchInstaller(context, s.apkFile)
                                        .onFailure { installError = it.message }
                                }
                            )
                        }
                    }

                    is UpdateState.Error -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = FlowColors.Rose,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "更新遇到问题",
                                    color = FlowColors.TextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = s.message,
                                    color = FlowColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { updateManager.dismissDialog() },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("关闭", color = FlowColors.TextSecondary)
                            }
                            GradientActionButton(
                                label = "重试",
                                onClick = {
                                    if (s.manifest != null) {
                                        updateManager.startDownload(s.manifest)
                                    } else {
                                        updateManager.checkForUpdates(manual = true)
                                    }
                                },
                                modifier = Modifier.weight(1.3f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateHeader(
    title: String,
    versionName: String,
    sizeBytes: Long,
    publishedAt: String,
    onClose: (() -> Unit)?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(FlowColors.BrandDiagonal),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = Color(0xFF04131E),
                modifier = Modifier.size(24.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = FlowColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "v${BuildConfig.VERSION_NAME} → v$versionName",
                    color = FlowColors.Cyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (sizeBytes > 0L) {
                    Text(
                        text = "· ${formatFileBytes(sizeBytes)}",
                        color = FlowColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
            if (publishedAt.isNotBlank()) {
                Text(
                    text = "发布于 $publishedAt",
                    color = FlowColors.TextMuted,
                    fontSize = 11.sp
                )
            }
        }
        if (onClose != null) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = FlowColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun ChangelogBox(lines: List<String>) {
    if (lines.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(FlowColors.BgSurface)
            .border(1.dp, FlowColors.Hairline, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "本次更新内容",
            color = FlowColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        lines.forEach { item ->
            Text(
                text = "• $item",
                color = FlowColors.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun GradientActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(FlowColors.BrandGradient, RoundedCornerShape(14.dp)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = Color(0xFF04131E), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                color = Color(0xFF04131E),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
