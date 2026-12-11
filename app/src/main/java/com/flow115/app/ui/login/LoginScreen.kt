package com.flow115.app.ui.login

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flow115.app.data.model.LoginClientChannel
import com.flow115.app.ui.components.CaptchaChallengeDialog
import com.flow115.app.ui.components.TwoFactorDialog
import com.flow115.app.ui.components.WebLoginDialog
import com.flow115.app.ui.theme.FlowColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onLoginSuccess: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var passwordVisible by remember { mutableStateOf(false) }
    var cookieDraft by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopQrPolling() }
    }

    val passwordChannels = remember {
        listOf(
            LoginClientChannel.TV,
            LoginClientChannel.IPAD,
            LoginClientChannel.QANDROID,
            LoginClientChannel.WEB
        )
    }
    val qrChannels = remember {
        listOf(
            LoginClientChannel.TV,
            LoginClientChannel.ALIPAY_MINI,
            LoginClientChannel.WECHAT_MINI,
            LoginClientChannel.IPAD,
            LoginClientChannel.QANDROID
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FlowColors.BgDeep)
    ) {
        // 电影级暗黑流光背景氛围
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x3338BDF8), Color.Transparent),
                        center = Offset(180f, 260f),
                        radius = 750f
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x2B818CF8), Color.Transparent),
                        center = Offset(920f, 1550f),
                        radius = 850f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 品牌徽章
            Box(
                modifier = Modifier
                    .size(70.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(FlowColors.BrandDiagonal)
                    .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color(0xFF061321),
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = "Flow115",
                color = FlowColors.TextPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "极速秒开 · 独立通道与电脑/手机同时在线",
                color = FlowColors.TextSecondary,
                fontSize = 13.sp
            )

            Spacer(Modifier.height(24.dp))

            // 磨砂玻璃登录卡片
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(FlowColors.GlassBg)
                    .border(1.dp, FlowColors.GlassBorder, RoundedCornerShape(26.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 双模式切换：账号密码 | 扫码防互踢
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x660B0E17))
                        .border(1.dp, FlowColors.Hairline, RoundedCornerShape(14.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LoginMode.entries.forEach { mode ->
                        val active = state.loginMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (active) Color(0x3338BDF8) else Color.Transparent)
                                .clickable { viewModel.selectLoginMode(mode, onLoginSuccess) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = if (active) FlowColors.Cyan else FlowColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                // 独立设备通道选择（解决电脑 115 与手机 115 互踢冲突）
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = if (state.selectedChannel.conflictsWithPc) FlowColors.Gold else FlowColors.Emerald,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "登录设备通道（防电脑互踢）",
                            color = FlowColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    val channels = if (state.loginMode == LoginMode.PASSWORD) passwordChannels else qrChannels
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        channels.forEach { channel ->
                            val selected = state.selectedChannel == channel
                            val accent = if (channel.conflictsWithPc) FlowColors.Gold else FlowColors.Cyan
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accent.copy(alpha = 0.2f) else Color(0x440B0E17))
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) accent else FlowColors.Hairline,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { viewModel.selectChannel(channel) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (channel == LoginClientChannel.TV) "${channel.label} · 推荐" else channel.label,
                                    color = if (selected) accent else FlowColors.TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                    Text(
                        text = state.selectedChannel.shortDesc,
                        color = if (state.selectedChannel.conflictsWithPc) FlowColors.Gold else FlowColors.Emerald,
                        fontSize = 11.sp
                    )
                }

                if (state.loginMode == LoginMode.PASSWORD) {
                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FlowColors.Cyan,
                        unfocusedBorderColor = FlowColors.GlassBorder,
                        focusedContainerColor = Color(0x660B0E17),
                        unfocusedContainerColor = Color(0x440B0E17),
                        focusedTextColor = FlowColors.TextPrimary,
                        unfocusedTextColor = FlowColors.TextPrimary,
                        focusedLeadingIconColor = FlowColors.Cyan,
                        unfocusedLeadingIconColor = FlowColors.TextSecondary,
                        focusedLabelColor = FlowColors.Cyan,
                        unfocusedLabelColor = FlowColors.TextSecondary
                    )

                    OutlinedTextField(
                        value = state.account,
                        onValueChange = viewModel::onAccountChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("手机号 / 账号") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors
                    )

                    OutlinedTextField(
                        value = state.password,
                        onValueChange = viewModel::onPasswordChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("密码") },
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "切换可见",
                                    tint = FlowColors.TextSecondary
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { viewModel.submitLogin(onLoginSuccess) }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors
                    )

                    // 渐变主按钮
                    Button(
                        onClick = { viewModel.submitLogin(onLoginSuccess) },
                        enabled = !state.isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(FlowColors.BrandGradient, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (state.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = Color(0xFF04131E),
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Text(
                                    text = "以「${state.selectedChannel.label}」登录",
                                    color = Color(0xFF04131E),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    // 扫码独立通道登录视图
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(196.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White)
                                .clickable(enabled = state.qrExpired || state.qrBitmap == null) {
                                    viewModel.startQrLogin(onLoginSuccess)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                state.qrLoading || state.isLoading -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(30.dp),
                                        color = Color(0xFF0B0F1A),
                                        strokeWidth = 3.dp
                                    )
                                }

                                state.qrBitmap != null -> {
                                    val img = remember(state.qrBitmap) { state.qrBitmap!!.asImageBitmap() }
                                    Image(
                                        bitmap = img,
                                        contentDescription = "115 登录二维码",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(10.dp)
                                    )
                                    if (state.qrExpired) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color(0xCC0A0D16)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Refresh,
                                                    contentDescription = "刷新",
                                                    tint = FlowColors.Cyan,
                                                    modifier = Modifier.size(30.dp)
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Text("点击刷新二维码", color = Color.White, fontSize = 12.sp)
                                            }
                                        }
                                    } else if (state.qrScanned) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color(0xCC0A0D16)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = FlowColors.Emerald,
                                                    modifier = Modifier.size(34.dp)
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = "请在 115 App 确认",
                                                    color = Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                else -> {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCode2,
                                        contentDescription = null,
                                        tint = Color(0xFF334155),
                                        modifier = Modifier.size(64.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = state.qrStatusText,
                            color = if (state.qrScanned) FlowColors.Emerald else FlowColors.TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.saveQrToGallery(context) },
                                enabled = state.qrBitmap != null && !state.qrExpired,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, tint = FlowColors.Cyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("存相册扫码", color = FlowColors.Cyan, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.startQrLogin(onLoginSuccess) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = FlowColors.TextSecondary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("刷新二维码", color = FlowColors.TextPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = !state.errorMessage.isNullOrBlank()) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        color = FlowColors.Rose,
                        fontSize = 13.sp
                    )
                }

                AnimatedVisibility(visible = !state.infoMessage.isNullOrBlank()) {
                    Text(
                        text = state.infoMessage.orEmpty(),
                        color = FlowColors.Emerald,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 备用入口（风控兜底，不干扰主视觉）
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { viewModel.setShowWebLogin(true) }) {
                    Text("网页辅助登录", color = FlowColors.TextSecondary, fontSize = 13.sp)
                }
                Box(
                    modifier = Modifier
                        .size(3.dp)
                        .clip(CircleShape)
                        .background(FlowColors.TextMuted)
                )
                TextButton(onClick = { viewModel.setShowCookieInput(true) }) {
                    Text("导入 Cookie", color = FlowColors.TextSecondary, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "凭证仅保存在本机，直连 115 官方服务器",
                color = FlowColors.TextMuted,
                fontSize = 11.sp
            )
        }
    }

    if (state.showCaptcha) {
        CaptchaChallengeDialog(
            challenge = state.captchaChallenge,
            loading = state.captchaLoading,
            errorMessage = state.captchaError,
            onRefresh = viewModel::refreshCaptcha,
            onSubmit = { code, sign -> viewModel.submitCaptcha(code, sign, onLoginSuccess) },
            onDismiss = viewModel::dismissCaptcha
        )
    }

    if (state.twoFactorUserId != null) {
        TwoFactorDialog(
            maskedMobile = state.twoFactorMobile,
            message = state.twoFactorMessage,
            submitting = state.isLoading,
            errorMessage = state.twoFactorError,
            onSendSms = viewModel::sendTwoFactorSms,
            onSubmitCode = { code -> viewModel.submitTwoFactor(code, onLoginSuccess) },
            onDismiss = viewModel::dismissTwoFactor
        )
    }

    if (state.showWebLogin) {
        WebLoginDialog(
            onCookiesCaptured = { cookies -> viewModel.loginWithCookie(cookies, onLoginSuccess) },
            onDismiss = { viewModel.setShowWebLogin(false) }
        )
    }

    if (state.showCookieInput) {
        AlertDialog(
            onDismissRequest = { viewModel.setShowCookieInput(false) },
            containerColor = FlowColors.BgCard,
            title = { Text("手动导入 115 Cookie", color = FlowColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = cookieDraft,
                    onValueChange = { cookieDraft = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    placeholder = { Text("UID=...; CID=...; SEID=...", color = FlowColors.TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FlowColors.Cyan,
                        unfocusedBorderColor = FlowColors.GlassBorder,
                        focusedTextColor = FlowColors.TextPrimary,
                        unfocusedTextColor = FlowColors.TextPrimary
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
            },
            confirmButton = {
                TextButton(
                    enabled = cookieDraft.isNotBlank(),
                    onClick = { viewModel.loginWithCookie(cookieDraft, onLoginSuccess) }
                ) {
                    Text("验证并登录", color = FlowColors.Cyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setShowCookieInput(false) }) {
                    Text("取消", color = FlowColors.TextSecondary)
                }
            }
        )
    }
}
