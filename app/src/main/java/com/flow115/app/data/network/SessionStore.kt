package com.flow115.app.data.network

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.flow115.app.BuildConfig
import com.flow115.app.data.model.LibraryViewMode
import com.flow115.app.data.model.LoginClientChannel
import com.flow115.app.data.model.QualityMode
import com.flow115.app.data.model.UserProfile
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.flowDataStore by preferencesDataStore(name = "flow115_prefs")

class SessionStore(private val context: Context) {

    private val gson = Gson()

    @Volatile
    var currentCookie: String = ""
        private set

    @Volatile
    var currentUserId: String = ""
        private set

    val cookieFlow: Flow<String> = context.flowDataStore.data.map { it[KEY_COOKIE].orEmpty() }

    val profileFlow: Flow<UserProfile?> = context.flowDataStore.data.map { prefs ->
        prefs[KEY_PROFILE]?.let { runCatching { gson.fromJson(it, UserProfile::class.java) }.getOrNull() }
    }

    val defaultQualityFlow: Flow<QualityMode> = context.flowDataStore.data.map { prefs ->
        when (prefs[KEY_QUALITY]) {
            QualityMode.ORIGINAL.name -> QualityMode.ORIGINAL
            else -> QualityMode.INSTANT_M3U8
        }
    }

    val autoAdvanceFlow: Flow<Boolean> = context.flowDataStore.data.map { prefs ->
        prefs[KEY_AUTO_ADVANCE] ?: false
    }

    val videoOnlyDefaultFlow: Flow<Boolean> = context.flowDataStore.data.map { prefs ->
        prefs[KEY_VIDEO_ONLY] ?: true
    }

    val viewModeFlow: Flow<LibraryViewMode> = context.flowDataStore.data.map { prefs ->
        when (prefs[KEY_VIEW_MODE]) {
            LibraryViewMode.LIST.name -> LibraryViewMode.LIST
            else -> LibraryViewMode.GRID
        }
    }

    val hudAutoHideSecFlow: Flow<Int> = context.flowDataStore.data.map { prefs ->
        prefs[KEY_HUD_AUTO_HIDE_SEC] ?: DEFAULT_HUD_AUTO_HIDE_SEC
    }

    val loginChannelFlow: Flow<LoginClientChannel> = context.flowDataStore.data.map { prefs ->
        val cookie = prefs[KEY_COOKIE].orEmpty()
        LoginClientChannel.detectFromCookie(cookie)
            ?: LoginClientChannel.fromAppOrDefault(prefs[KEY_LOGIN_CHANNEL])
    }

    val conflictBannerDismissedFlow: Flow<Boolean> = context.flowDataStore.data.map { prefs ->
        prefs[KEY_CONFLICT_BANNER_DISMISSED] ?: false
    }

    val updateManifestUrlFlow: Flow<String> = context.flowDataStore.data.map { prefs ->
        prefs[KEY_UPDATE_URL]?.takeIf { it.isNotBlank() } ?: BuildConfig.DEFAULT_UPDATE_MANIFEST_URL
    }

    suspend fun getUpdateManifestUrl(): String = updateManifestUrlFlow.first()

    suspend fun setUpdateManifestUrl(url: String) {
        context.flowDataStore.edit { prefs ->
            val trimmed = url.trim()
            if (trimmed.isEmpty()) prefs.remove(KEY_UPDATE_URL) else prefs[KEY_UPDATE_URL] = trimmed
        }
    }

    suspend fun getLastNotifiedVersionCode(): Int =
        context.flowDataStore.data.first()[KEY_LAST_NOTIFIED_VERSION] ?: 0

    suspend fun setLastNotifiedVersionCode(versionCode: Int) {
        context.flowDataStore.edit { it[KEY_LAST_NOTIFIED_VERSION] = versionCode }
    }

    suspend fun getDismissedVersionCode(): Int =
        context.flowDataStore.data.first()[KEY_DISMISSED_VERSION] ?: 0

    suspend fun setDismissedVersionCode(versionCode: Int) {
        context.flowDataStore.edit { it[KEY_DISMISSED_VERSION] = versionCode }
    }

    suspend fun hydrate() {
        val prefs = context.flowDataStore.data.first()
        currentCookie = prefs[KEY_COOKIE].orEmpty()
        currentUserId = prefs[KEY_UID].orEmpty()
    }

    suspend fun saveSession(
        cookie: String,
        profile: UserProfile,
        channel: LoginClientChannel? = null
    ) {
        currentCookie = cookie
        currentUserId = profile.userId
        val resolvedChannel = LoginClientChannel.detectFromCookie(cookie) ?: channel ?: LoginClientChannel.TV
        context.flowDataStore.edit { prefs ->
            prefs[KEY_COOKIE] = cookie
            prefs[KEY_UID] = profile.userId
            prefs[KEY_PROFILE] = gson.toJson(profile)
            prefs[KEY_LOGIN_CHANNEL] = resolvedChannel.app
            prefs[KEY_CONFLICT_BANNER_DISMISSED] = false
        }
    }

    suspend fun clearSession() {
        currentCookie = ""
        currentUserId = ""
        context.flowDataStore.edit { prefs ->
            prefs.remove(KEY_COOKIE)
            prefs.remove(KEY_UID)
            prefs.remove(KEY_PROFILE)
            prefs.remove(KEY_LOGIN_CHANNEL)
        }
    }

    suspend fun setDefaultQuality(mode: QualityMode) {
        context.flowDataStore.edit { it[KEY_QUALITY] = mode.name }
    }

    suspend fun setAutoAdvance(enabled: Boolean) {
        context.flowDataStore.edit { it[KEY_AUTO_ADVANCE] = enabled }
    }

    suspend fun setVideoOnlyDefault(enabled: Boolean) {
        context.flowDataStore.edit { it[KEY_VIDEO_ONLY] = enabled }
    }

    suspend fun setViewMode(mode: LibraryViewMode) {
        context.flowDataStore.edit { it[KEY_VIEW_MODE] = mode.name }
    }

    suspend fun setHudAutoHideSec(seconds: Int) {
        context.flowDataStore.edit { it[KEY_HUD_AUTO_HIDE_SEC] = seconds.coerceIn(0, 30) }
    }

    suspend fun setConflictBannerDismissed(dismissed: Boolean) {
        context.flowDataStore.edit { it[KEY_CONFLICT_BANNER_DISMISSED] = dismissed }
    }

    companion object {
        const val DEFAULT_HUD_AUTO_HIDE_SEC = 4
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/83.0.4103.61 Safari/537.36 115Browser/23.9.3.6"

        private val KEY_COOKIE = stringPreferencesKey("cookie")
        private val KEY_UID = stringPreferencesKey("uid")
        private val KEY_PROFILE = stringPreferencesKey("profile_json")
        private val KEY_LOGIN_CHANNEL = stringPreferencesKey("login_channel")
        private val KEY_QUALITY = stringPreferencesKey("default_quality")
        private val KEY_AUTO_ADVANCE = booleanPreferencesKey("auto_advance")
        private val KEY_VIDEO_ONLY = booleanPreferencesKey("video_only_default")
        private val KEY_VIEW_MODE = stringPreferencesKey("library_view_mode")
        private val KEY_HUD_AUTO_HIDE_SEC = intPreferencesKey("hud_auto_hide_sec")
        private val KEY_CONFLICT_BANNER_DISMISSED = booleanPreferencesKey("conflict_banner_dismissed")
        private val KEY_UPDATE_URL = stringPreferencesKey("update_manifest_url")
        private val KEY_LAST_NOTIFIED_VERSION = intPreferencesKey("last_notified_version_code")
        private val KEY_DISMISSED_VERSION = intPreferencesKey("dismissed_version_code")
    }
}
