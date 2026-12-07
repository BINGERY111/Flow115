package com.flow115.app.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flow115.app.data.network.Auth115Manager
import com.flow115.app.data.network.CaptchaChallenge
import com.flow115.app.data.network.LoginResult
import com.flow115.app.data.repository.Flow115Repository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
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
    val showWebLogin: Boolean = false,
    val showCookieInput: Boolean = false
)

class LoginViewModel(
    private val authManager: Auth115Manager,
    private val repository: Flow115Repository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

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
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            authManager.clearSessionCookies()
            val result = authManager.login(state.account, state.password)
            handleLoginResult(result, onLoggedIn)
        }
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
        viewModelScope.launch {
            _uiState.update { it.copy(captchaLoading = true, captchaError = null) }
            val result = authManager.login(state.account, state.password, code, sign)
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
        viewModelScope.launch {
            val res = authManager.sendTwoFactorSms(uid)
            res.onSuccess { msg ->
                _uiState.update { it.copy(twoFactorError = null, infoMessage = msg) }
            }.onFailure { err ->
                _uiState.update { it.copy(twoFactorError = err.message ?: "短信发送失败") }
            }
        }
    }

    fun submitTwoFactor(code: String, onLoggedIn: () -> Unit) {
        val uid = _uiState.value.twoFactorUserId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, twoFactorError = null) }
            val result = authManager.submitTwoFactorCode(uid, code)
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
                repository.verifyAndSaveCookie(result.cookies)
                    .onSuccess {
                        _uiState.update { it.copy(isLoading = false) }
                        onLoggedIn()
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = err.message ?: "会话校验失败，可尝试网页辅助登录"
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
}
