package com.flow115.app.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.flow115.app.data.network.CaptchaChallenge
import com.flow115.app.ui.theme.FlowColors
import kotlinx.coroutines.delay

@Composable
fun CaptchaChallengeDialog(
    challenge: CaptchaChallenge?,
    loading: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onSubmit: (code: String, sign: String) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedIndices = remember(challenge?.sign) { mutableStateListOf<Int>() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = FlowColors.BgCard,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, FlowColors.GlassBorder, RoundedCornerShape(24.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "安全图形验证",
                        color = FlowColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row {
                        IconButton(onClick = {
                            selectedIndices.clear()
                            onRefresh()
                        }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "刷新", tint = FlowColors.Cyan)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = FlowColors.TextSecondary)
                        }
                    }
                }

                Text(
                    text = "请按顺序依次点击下方与目标图片对应的 4 个汉字",
                    color = FlowColors.TextSecondary,
                    fontSize = 13.sp
                )

                if (loading || challenge == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = FlowColors.Cyan, strokeWidth = 2.5.dp)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = challenge.targetImage,
                            contentDescription = "目标汉字",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }

                    // 2x5 候选字按钮
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (row in 0..1) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (col in 0..4) {
                                    val idx = row * 5 + col
                                    val order = selectedIndices.indexOf(idx)
                                    val isSelected = order >= 0
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White)
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) FlowColors.Cyan else FlowColors.GlassBorder,
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            .clickable {
                                                if (isSelected) {
                                                    selectedIndices.remove(idx)
                                                } else if (selectedIndices.size < 4) {
                                                    selectedIndices.add(idx)
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            bitmap = challenge.candidateImages[idx],
                                            contentDescription = "候选 $idx",
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(4.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(3.dp)
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(FlowColors.Cyan),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${order + 1}",
                                                    color = Color(0xFF04131E),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(text = errorMessage, color = FlowColors.Rose, fontSize = 12.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { selectedIndices.clear() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("重选", color = FlowColors.TextSecondary)
                    }
                    Button(
                        onClick = {
                            if (challenge != null && selectedIndices.size == 4) {
                                onSubmit(selectedIndices.joinToString(""), challenge.sign)
                            }
                        },
                        enabled = challenge != null && selectedIndices.size == 4 && !loading,
                        modifier = Modifier.weight(1.4f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FlowColors.Cyan,
                            contentColor = Color(0xFF04131E)
                        )
                    ) {
                        Text("确认验证 (${selectedIndices.size}/4)", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun TwoFactorDialog(
    maskedMobile: String,
    message: String,
    submitting: Boolean,
    errorMessage: String?,
    onSendSms: () -> Unit,
    onSubmitCode: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    var countdown by remember { mutableIntStateOf(0) }

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000L)
            countdown -= 1
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = FlowColors.BgCard
        ) {
            Column(
                modifier = Modifier
                    .border(1.dp, FlowColors.GlassBorder, RoundedCornerShape(24.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "二次安全验证",
                    color = FlowColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (maskedMobile.isNotBlank()) "手机号 $maskedMobile，$message" else message,
                    color = FlowColors.TextSecondary,
                    fontSize = 13.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { if (it.length <= 8) code = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("短信/安全令验证码") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FlowColors.Cyan,
                            unfocusedBorderColor = FlowColors.GlassBorder,
                            focusedTextColor = FlowColors.TextPrimary,
                            unfocusedTextColor = FlowColors.TextPrimary
                        ),
                        shape = RoundedCornerShape(14.dp)
                    )
                    TextButton(
                        enabled = countdown == 0 && !submitting,
                        onClick = {
                            countdown = 60
                            onSendSms()
                        }
                    ) {
                        Text(
                            text = if (countdown > 0) "${countdown}s" else "发短信",
                            color = if (countdown > 0) FlowColors.TextMuted else FlowColors.Cyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(text = errorMessage, color = FlowColors.Rose, fontSize = 12.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消", color = FlowColors.TextSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = code.trim().length >= 4 && !submitting,
                        onClick = { onSubmitCode(code.trim()) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FlowColors.Cyan,
                            contentColor = Color(0xFF04131E)
                        )
                    ) {
                        if (submitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color(0xFF04131E),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("验证并登录", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginDialog(
    onCookiesCaptured: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = FlowColors.BgDeep
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FlowColors.BgSurface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "115 网页辅助登录",
                            color = FlowColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "登录成功后将自动提取会话凭证",
                            color = FlowColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = FlowColors.TextPrimary)
                    }
                }

                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            cookieManager.setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    val cookies = cookieManager.getCookie("https://115.com").orEmpty()
                                    if (cookies.contains("UID=") && cookies.contains("CID=") && cookies.contains("SEID=")) {
                                        onCookiesCaptured(cookies)
                                    }
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean = false
                            }
                            loadUrl("https://115.com/")
                        }
                    }
                )
            }
        }
    }
}
