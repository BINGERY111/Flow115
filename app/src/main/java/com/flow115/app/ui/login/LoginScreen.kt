package com.flow115.app.ui.login

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flow115.app.ui.components.CaptchaChallengeDialog
import com.flow115.app.ui.components.TwoFactorDialog
import com.flow115.app.ui.components.WebLoginDialog
import com.flow115.app.ui.theme.FlowColors

@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onLoginSuccess: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var passwordVisible by remember { mutableStateOf(false) }
    var cookieDraft by remember { mutableStateOf("") }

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
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 品牌徽章
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(FlowColors.BrandDiagonal)
                    .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color(0xFF061321),
                    modifier = Modifier.size(44.dp)
                )
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "Flow115",
                color = FlowColors.TextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "极速秒开 · 文件夹与收藏夹沉浸上下滑",
                color = FlowColors.TextSecondary,
                fontSize = 13.sp
            )

            Spacer(Modifier.height(34.dp))

            // 磨砂玻璃登录卡片
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(FlowColors.GlassBg)
                    .border(1.dp, FlowColors.GlassBorder, RoundedCornerShape(26.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "登录你的 115 账号",
                    color = FlowColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )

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
                        fontSize = 13.sp
                    )
                }

                // 渐变主按钮
                Button(
                    onClick = { viewModel.submitLogin(onLoginSuccess) },
                    enabled = !state.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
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
                                text = "登录进入视频流",
                                color = Color(0xFF04131E),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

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

            Spacer(Modifier.height(12.dp))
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
