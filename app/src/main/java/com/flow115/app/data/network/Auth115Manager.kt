package com.flow115.app.data.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.StringJoiner
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import kotlin.coroutines.resume

data class CaptchaChallenge(
    val sign: String,
    val targetImage: ImageBitmap,
    val candidateImages: List<ImageBitmap>
)

sealed class LoginResult {
    data class Success(val userId: Long, val cookies: String) : LoginResult()
    data class NeedTwoFactor(val userId: Long, val maskedMobile: String, val message: String) : LoginResult()
    data class NeedCaptcha(val code: Int, val message: String) : LoginResult()
    data class Failure(val code: Int, val message: String) : LoginResult()
}

/**
 * 115 账号密码登录管理器：支持 RSA 公钥加密、SSO 摘要、汉字点选图形验证码与短信二次验证。
 */
class Auth115Manager {

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val hostKey = rootDomain(url.host)
            val existing = cookieStore.getOrPut(hostKey) { mutableListOf() }
            synchronized(existing) {
                for (cookie in cookies) {
                    existing.removeAll { it.name == cookie.name }
                    existing.add(cookie)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val hostKey = rootDomain(url.host)
            val list = cookieStore[hostKey] ?: return emptyList()
            return synchronized(list) { list.toList() }
        }

        private fun rootDomain(host: String): String {
            return if (host.endsWith("115.com")) "115.com" else host
        }
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun clearSessionCookies() {
        cookieStore.clear()
    }

    private fun applyBrowserHeaders(
        builder: Request.Builder,
        referer: String = "https://115.com/"
    ): Request.Builder = builder
        .header(
            "User-Agent",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        )
        .header("Accept", "application/json, text/javascript, */*; q=0.01")
        .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
        .header("X-Requested-With", "XMLHttpRequest")
        .header("Origin", "https://115.com")
        .header("Referer", referer)

    suspend fun login(
        account: String,
        password: String,
        captchaCode: String? = null,
        captchaSign: String? = null
    ): LoginResult = withContext(Dispatchers.IO) {
        try {
            val trimmedAccount = account.trim()
            if (trimmedAccount.isEmpty() || password.isEmpty()) {
                return@withContext LoginResult.Failure(-1, "请输入账号和密码")
            }

            val publicKey = fetchPublicKey()
                ?: return@withContext LoginResult.Failure(-1, "获取 115 加密公钥失败，请检查网络")

            val timestamp = System.currentTimeMillis() / 1000
            val ssoext = UUID.randomUUID().toString().replace("-", "").take(16)
            val ssopw = calculateSsoPassword(password, trimmedAccount, ssoext)
            val encryptedPasswd = encryptRsa("${sha1(password)}_$timestamp", publicKey)
                ?: return@withContext LoginResult.Failure(-1, "密码加密失败")

            val formBuilder = FormBody.Builder()
                .add("login[ssoent]", "A1")
                .add("login[version]", "2.0")
                .add("login[ssoext]", ssoext)
                .add("login[ssoln]", trimmedAccount)
                .add("login[pwd_level]", calculatePwdLevel(password).toString())
                .add("login[ssovcode]", ssoext)
                .add("login[ssopw]", ssopw)
                .add("login[safe]", "1")
                .add("login[time]", "0")
                .add("login[safe_login]", "0")
                .add("goto", "//115.com?cid=0&offset=0&mode=wangpan")
                .add("login[country]", "")
                .add("country", "")
                .add("from_browser", "1")
                .add("cipher_ver", "2")
                .add("account", trimmedAccount)
                .add("passwd", encryptedPasswd)
                .add("time", timestamp.toString())

            if (!captchaCode.isNullOrBlank() && !captchaSign.isNullOrBlank()) {
                formBuilder.add("code", captchaCode)
                formBuilder.add("code_id", captchaSign)
                formBuilder.add("login[code]", captchaCode)
                formBuilder.add("login[sid]", captchaSign)
            }

            val req = applyBrowserHeaders(
                Request.Builder()
                    .url("https://passportapi.115.com/app/1.0/web/1.0/login/login")
                    .post(formBuilder.build())
            ).build()

            val body = executeText(req)
            val json = JsonParser.parseString(body).asJsonObject
            val ok = json.optInt("state", -1) == 1
            val code = json.optInt("code", json.optInt("errno", 0))
            val message = json.optString("message", json.optString("error", ""))

            if (code == 40101010 || code == 70128) {
                val dataObj = json.optObj("data") ?: JsonObject()
                return@withContext LoginResult.NeedTwoFactor(
                    userId = dataObj.optLong("user_id", 0L),
                    maskedMobile = dataObj.optString("mobile", ""),
                    message = message.ifBlank { "账号开启了二次验证，请输入短信或安全令验证码" }
                )
            }

            if (code in setOf(10098, 40101004, 40103000, 90059)) {
                return@withContext LoginResult.NeedCaptcha(
                    code = code,
                    message = message.ifBlank { "请完成图形验证码校验" }
                )
            }

            if (ok) {
                val dataObj = json.optObj("data") ?: JsonObject()
                val cookies = exportCookies()
                if (cookies.isBlank()) {
                    return@withContext LoginResult.Failure(-1, "登录成功但未收到有效会话 Cookie")
                }
                LoginResult.Success(dataObj.optLong("user_id", 0L), cookies)
            } else {
                LoginResult.Failure(code, message.ifBlank { "登录失败（错误码 $code）" })
            }
        } catch (e: Exception) {
            LoginResult.Failure(-1, e.message ?: "网络异常，请重试")
        }
    }

    suspend fun fetchCaptchaChallenge(): CaptchaChallenge? = withContext(Dispatchers.IO) {
        try {
            val t = System.currentTimeMillis()
            val signReq = applyBrowserHeaders(
                Request.Builder().url("https://captchaapi.115.com/?ac=code&t=sign").get()
            ).build()
            val signRes = JsonParser.parseString(executeText(signReq)).asJsonObject
            val sign = signRes.optString("sign", "")
            if (sign.isBlank()) return@withContext null

            coroutineScope {
                val targetDeferred = async {
                    val req = applyBrowserHeaders(
                        Request.Builder().url("https://captchaapi.115.com/?ct=index&ac=code&_t=$t").get()
                    ).build()
                    fetchBitmap(req)
                }
                val candidatesDeferred = (0..9).map { idx ->
                    async {
                        val req = applyBrowserHeaders(
                            Request.Builder()
                                .url("https://captchaapi.115.com/?ct=index&ac=code&t=single&id=$idx&_t=$t")
                                .get()
                        ).build()
                        fetchBitmap(req)
                    }
                }
                val target = targetDeferred.await() ?: return@coroutineScope null
                val candidates = candidatesDeferred.awaitAll().filterNotNull()
                if (candidates.size == 10) {
                    CaptchaChallenge(
                        sign = sign,
                        targetImage = target.asImageBitmap(),
                        candidateImages = candidates.map { it.asImageBitmap() }
                    )
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun sendTwoFactorSms(userId: Long): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder()
                .add("user_id", userId.toString())
                .add("tpl", "login_from_two_step")
                .add("cv21", "2")
                .build()
            val req = applyBrowserHeaders(
                Request.Builder()
                    .url("https://passportapi.115.com/app/1.0/web/1.0/code/sms/login")
                    .post(form)
            ).build()
            val json = JsonParser.parseString(executeText(req)).asJsonObject
            if (json.optInt("state", -1) == 1) {
                "短信验证码已发送"
            } else {
                error(json.optString("message", json.optString("error", "短信发送失败")))
            }
        }
    }

    suspend fun submitTwoFactorCode(userId: Long, code: String): LoginResult = withContext(Dispatchers.IO) {
        try {
            val form = FormBody.Builder()
                .add("account", userId.toString())
                .add("code", code.trim())
                .add("code_id", "0")
                .add("sso_mode", "0")
                .build()
            val req = applyBrowserHeaders(
                Request.Builder()
                    .url("https://passportapi.115.com/app/1.0/web/1.0/login/vip")
                    .post(form)
            ).build()
            val json = JsonParser.parseString(executeText(req)).asJsonObject
            if (json.optInt("state", -1) == 1) {
                val data = json.optObj("data") ?: JsonObject()
                LoginResult.Success(data.optLong("user_id", userId), exportCookies())
            } else {
                LoginResult.Failure(
                    json.optInt("code", -1),
                    json.optString("error", json.optString("message", "验证码不正确"))
                )
            }
        } catch (e: Exception) {
            LoginResult.Failure(-1, e.message ?: "二次验证失败")
        }
    }

    private suspend fun fetchPublicKey(): String? {
        val req = applyBrowserHeaders(
            Request.Builder().url("https://passportapi.115.com/app/1.0/web/5.0.1/login/getKey").get()
        ).build()
        val json = JsonParser.parseString(executeText(req)).asJsonObject
        return if (json.optInt("state", -1) == 1) {
            json.optObj("data")?.optString("key")?.takeIf { it.isNotBlank() }
        } else null
    }

    private suspend fun executeText(request: Request): String = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val text = it.body?.string().orEmpty()
                    if (cont.isActive) cont.resume(text)
                }
            }
        })
    }

    private suspend fun fetchBitmap(request: Request): Bitmap? = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (it.isSuccessful) {
                        val bytes = it.body?.bytes()
                        val bmp = bytes?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size) }
                        if (cont.isActive) cont.resume(bmp)
                    } else if (cont.isActive) {
                        cont.resume(null)
                    }
                }
            }
        })
    }

    private fun calculatePwdLevel(password: String): Int {
        if (password.length <= 5) return 0
        var mask = 0
        for (ch in password) {
            mask = mask or when (ch) {
                in '0'..'9' -> 1
                in 'A'..'Z' -> 2
                in 'a'..'z' -> 4
                else -> 8
            }
        }
        return Integer.bitCount(mask) + if (password.length > 8) 1 else 0
    }

    private fun sha1(input: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        return md.digest(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun calculateSsoPassword(password: String, account: String, ssoext: String): String {
        val step1 = sha1(password)
        val step2 = sha1(account)
        val step3 = sha1(step1 + step2)
        return sha1(step3 + ssoext.uppercase())
    }

    private fun encryptRsa(plainText: String, rawServerKey: String): String? = runCatching {
        val pemString = String(Base64.decode(rawServerKey, Base64.DEFAULT), Charsets.UTF_8)
        val cleanKey = pemString
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace("\r", "")
            .replace("\n", "")
            .trim()
        val derBytes = Base64.decode(cleanKey, Base64.DEFAULT)
        val publicKey: PublicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(derBytes))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        Base64.encodeToString(cipher.doFinal(plainText.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }.getOrNull()

    fun exportCookies(): String {
        val joiner = StringJoiner("; ")
        val seen = LinkedHashMap<String, String>()
        cookieStore.values.forEach { list ->
            synchronized(list) {
                list.forEach { cookie -> seen[cookie.name] = cookie.value }
            }
        }
        seen.forEach { (k, v) -> joiner.add("$k=$v") }
        return joiner.toString()
    }
}

private fun JsonObject.optInt(key: String, default: Int = 0): Int {
    val el = get(key) ?: return default
    return runCatching {
        if (!el.isJsonPrimitive) return default
        val p = el.asJsonPrimitive
        when {
            p.isNumber -> p.asInt
            p.isBoolean -> if (p.asBoolean) 1 else 0
            else -> p.asString.toIntOrNull() ?: default
        }
    }.getOrDefault(default)
}

private fun JsonObject.optLong(key: String, default: Long = 0L): Long {
    val el = get(key) ?: return default
    return runCatching {
        if (!el.isJsonPrimitive) return default
        val p = el.asJsonPrimitive
        if (p.isNumber) p.asLong else p.asString.toLongOrNull() ?: default
    }.getOrDefault(default)
}

private fun JsonObject.optString(key: String, default: String = ""): String {
    val el = get(key) ?: return default
    return runCatching {
        if (!el.isJsonPrimitive) return default
        val p = el.asJsonPrimitive
        if (p.isString) p.asString else p.toString()
    }.getOrDefault(default)
}

private fun JsonObject.optObj(key: String): JsonObject? {
    val el = get(key) ?: return null
    return if (el.isJsonObject) el.asJsonObject else null
}
