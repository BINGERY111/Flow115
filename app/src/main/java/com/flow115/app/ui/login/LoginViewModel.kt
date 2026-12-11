package com.flow115.app.ui.login

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flow115.app.data.model.LoginClientChannel
import com.flow115.app.data.network.Auth115Manager
import com.flow115.app.data.network.CaptchaChallenge
import com.flow115.app.data.network.LoginResult
import com.flow115.app.data.network.QrPollStatus
import com.flow115.app.data.network.QrSession
import com.flow115.app.data.repository.Flow115Repository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class LoginMode(val label: String) {
    PASSWORD("账号密码"),
    QR_CODE("扫码防互踢")
}

data class LoginUiState(
    val loginMode: LoginMode = LoginMode.PASSWORD,
    val selectedChannel: LoginClientChannel = LoginClientChannel.TV,
    val account: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val showCaptcha: Boolean = false,
    val captchaLoading: Boolean = false,
    val captchaChallenge: CaptchaChallenge? = null,
    val captchaError: String? = null,
    val twoFactorUserId: Long? = null,
    val twoFactorMobile: String = "",
    val twoFactorMessage: String = "",
    val twoFactorError: String? = null,
    val qrLoading: Boolean = false,
    val qrBitmap: Bitmap? = null,
    val qrStatusText: String = "请使用官方 115 App 扫一扫",
    val qrExpired: Boolean = false,
    val qrScanned: Boolean = false,
    val showWebLogin: Boolean = false,
    val showCookieInput: Boolean = false
)

class LoginViewModel(
    private val authManager: Auth115Manager,
    private val repository: Flow115Repository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private var qrPollJob: Job? = null
    private var activeQrSession: QrSession? = null

    fun selectLoginMode(mode: LoginMode, onLoggedIn: () -> Unit) {
        if (_uiState.value.loginMode == mode) return
        val adjustedChannel = if (mode == LoginMode.PASSWORD && !_uiState.value.selectedChannel.supportsPassword) {
            LoginClientChannel.TV
        } else {
            _uiState.value.selectedChannel
        }
        _uiState.update {
            it.copy(
                loginMode = mode,
                selectedChannel = adjustedChannel,
                errorMessage = null,
                infoMessage = null
            )
        }
        if (mode == LoginMode.QR_CODE) {
            startQrLogin(onLoggedIn)
        } else {
            stopQrPolling()
        }
    }

    fun selectChannel(channel: LoginClientChannel) {
        _uiState.update {
            it.copy(
                selectedChannel = channel,
                errorMessage = null
            )
        }
    }

    fun onAccountChange(value: String) {
        _uiState.update { it.copy(account = value, errorMessage = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun submitLogin(onLoggedIn: () -> Unit) {
        val state = _uiState.value
        if (state.account.isBlank() || state.password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "请输入 115 账号和密码") }
            return
        }
        val channel = if (state.selectedChannel.supportsPassword) state.selectedChannel else LoginClientChannel.TV
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            authManager.clearSessionCookies()
            val result = authManager.login(state.account, state.password, channel = channel)
            handleLoginResult(result, onLoggedIn)
        }
    }

    fun startQrLogin(onLoggedIn: () -> Unit) {
        stopQrPolling()
        qrPollJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    qrLoading = true,
                    qrExpired = false,
                    qrScanned = false,
                    qrStatusText = "正在生成独立防互踢二维码...",
                    errorMessage = null
                )
            }
            val sessionRes = authManager.createQrSession()
            val session = sessionRes.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        qrLoading = false,
                        qrExpired = true,
                        qrStatusText = err.message ?: "二维码获取失败，请点击刷新"
                    )
                }
                return@launch
            }
            activeQrSession = session
            _uiState.update {
                it.copy(
                    qrLoading = false,
                    qrBitmap = session.qrBitmap,
                    qrExpired = false,
                    qrScanned = false,
                    qrStatusText = "请使用官方 115 App 扫一扫授权"
                )
            }

            while (isActive) {
                delay(1800L)
                when (val status = authManager.pollQrStatus(session)) {
                    QrPollStatus.Waiting -> Unit
                    is QrPollStatus.Scanned -> {
                        _uiState.update {
                            it.copy(
                                qrScanned = true,
                                qrStatusText = status.message.ifBlank { "已扫码，请在 115 App 点击确认登录" }
                            )
                        }
                    }

                    QrPollStatus.Confirmed -> {
                        val channel = _uiState.value.selectedChannel
                        _uiState.update {
                            it.copy(
                                isLoading = true,
                                qrStatusText = "已确认，正在绑定「${channel.label}」独立通道..."
                            )
                        }
                        val loginResult = authManager.exchangeQrLogin(session.uid, channel)
                        handleLoginResult(loginResult, onLoggedIn)
                        return@launch
                    }

                    QrPollStatus.Expired -> {
                        _uiState.update {
                            it.copy(
                                qrExpired = true,
                                qrScanned = false,
                                qrStatusText = "二维码已过期，点击刷新重新获取"
                            )
                        }
                        return@launch
                    }

                    QrPollStatus.Canceled -> {
                        _uiState.update {
                            it.copy(
                                qrExpired = true,
                                qrScanned = false,
                                qrStatusText = "已取消扫码授权，点击刷新重试"
                            )
                        }
                        return@launch
                    }

                    is QrPollStatus.Error -> {
                        _uiState.update {
                            it.copy(qrStatusText = "网络波动，继续等待扫码...")
                        }
                    }
                }
            }
        }
    }

    fun saveQrToGallery(context: Context) {
        val bmp = activeQrSession?.qrBitmap ?: _uiState.value.qrBitmap ?: return
        viewModelScope.launch {
            authManager.saveQrBitmapToGallery(context, bmp)
                .onSuccess { msg ->
                    _uiState.update { it.copy(infoMessage = msg, errorMessage = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "保存二维码失败") }
                }
        }
    }

    fun stopQrPolling() {
        qrPollJob?.cancel()
        qrPollJob = null
    }

    fun refreshCaptcha() {
        viewModelScope.launch {
            _uiState.update { it.copy(captchaLoading = true, captchaError = null) }
            val challenge = authManager.fetchCaptchaChallenge()
            _uiState.update {
                it.copy(
                    captchaLoading = false,
                    captchaChallenge = challenge,
                    captchaError = if (challenge == null) "验证码加载失败，请点击右上角刷新" else null
                )
            }
        }
    }

    fun submitCaptcha(code: String, sign: String, onLoggedIn: () -> Unit) {
        val state = _uiState.value
        val channel = if (state.selectedChannel.supportsPassword) state.selectedChannel else LoginClientChannel.TV
        viewModelScope.launch {
            _uiState.update { it.copy(captchaLoading = true, captchaError = null) }
            val result = authManager.login(state.account, state.password, code, sign, channel)
            if (result is LoginResult.NeedCaptcha) {
                _uiState.update { it.copy(captchaError = "验证码顺序有误，请重新选择") }
                refreshCaptcha()
            } else {
                _uiState.update { it.copy(showCaptcha = false, captchaLoading = false) }
                handleLoginResult(result, onLoggedIn)
            }
        }
    }

    fun dismissCaptcha() {
        _uiState.update { it.copy(showCaptcha = false, captchaChallenge = null, captchaError = null) }
    }

    fun sendTwoFactorSms() {
        val uid = _uiState.value.twoFactorUserId ?: return
        val channel = _uiState.value.selectedChannel
        viewModelScope.launch {
            val res = authManager.sendTwoFactorSms(uid, channel)
            res.onSuccess { msg ->
                _uiState.update { it.copy(twoFactorError = null, infoMessage = msg) }
            }.onFailure { err ->
                _uiState.update { it.copy(twoFactorError = err.message ?: "短信发送失败") }
            }
        }
    }

    fun submitTwoFactor(code: String, onLoggedIn: () -> Unit) {
        val uid = _uiState.value.twoFactorUserId ?: return
        val channel = _uiState.value.selectedChannel
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, twoFactorError = null) }
            val result = authManager.submitTwoFactorCode(uid, code, channel)
            if (result is LoginResult.Failure) {
                _uiState.update { it.copy(isLoading = false, twoFactorError = result.message) }
            } else {
                _uiState.update { it.copy(twoFactorUserId = null) }
                handleLoginResult(result, onLoggedIn)
            }
        }
    }

    fun dismissTwoFactor() {
        _uiState.update { it.copy(twoFactorUserId = null, twoFactorError = null) }
    }

    fun setShowWebLogin(show: Boolean) {
        _uiState.update { it.copy(showWebLogin = show) }
    }

    fun setShowCookieInput(show: Boolean) {
        _uiState.update { it.copy(showCookieInput = show) }
    }

    fun loginWithCookie(cookie: String, onLoggedIn: () -> Unit) {
        stopQrPolling()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    showWebLogin = false,
                    showCookieInput = false
                )
            }
            repository.verifyAndSaveCookie(cookie)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false) }
                    onLoggedIn()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "凭证验证失败，请重试"
                        )
                    }
                }
        }
    }

    private suspend fun handleLoginResult(result: LoginResult, onLoggedIn: () -> Unit) {
        when (result) {
            is LoginResult.Success -> {
                stopQrPolling()
                repository.verifyAndSaveCookie(result.cookies, result.channel)
                    .onSuccess {
                        _uiState.update { it.copy(isLoading = false) }
                        onLoggedIn()
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = err.message ?: "会话校验失败，可尝试扫码防互踢登录"
                            )
                        }
                    }
            }

            is LoginResult.NeedCaptcha -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        showCaptcha = true,
                        captchaError = null
                    )
                }
                refreshCaptcha()
            }

            is LoginResult.NeedTwoFactor -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        twoFactorUserId = result.userId,
                        twoFactorMobile = result.maskedMobile,
                        twoFactorMessage = result.message,
                        twoFactorError = null
                    )
                }
            }

            is LoginResult.Failure -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    override fun onCleared() {
        stopQrPolling()
        super.onCleared()
    }
}
