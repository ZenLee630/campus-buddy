package com.focuspet.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.focuspet.domain.ChatConfig
import com.focuspet.domain.PersonaRules
import com.focuspet.domain.SettingsSnapshot
import com.focuspet.domain.TimerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.dataStore by preferencesDataStore(name = "focuspet_prefs")

/**
 * 主设置 + 计时状态 + 悬浮窗开关 + 聊天入口提示（DataStore `focuspet_prefs`）。
 * 聊天配置 / 密钥在独立的 `focuspet_chat_prefs`（ChatConfigRepository）；聊天记录在 files/chat/history.json。
 * 这里还保留旧版 `persona_*` 键的读取 / 清理，仅供首次启动迁移到 `focuspet_chat_prefs`。
 */
class SettingsRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val focusMin = intPreferencesKey("focusMin")
        val shortBreakMin = intPreferencesKey("shortBreakMin")
        val longBreakMin = intPreferencesKey("longBreakMin")
        val soundOn = booleanPreferencesKey("soundOn")
        val vibrateOn = booleanPreferencesKey("vibrateOn")
        val notifyOn = booleanPreferencesKey("notifyOn")
        val theme = stringPreferencesKey("theme")
        val onboardingDone = booleanPreferencesKey("onboardingDone")
        val timer = stringPreferencesKey("timer_state")
        val overlayOn = booleanPreferencesKey("overlay_on")
        val chatEntrySeen = booleanPreferencesKey("chat_entry_seen")

        // 旧版人格模型配置（只读一次做迁移，然后清掉）
        val legacyPersonaKey = stringPreferencesKey("persona_api_key")
        val legacyPersonaEndpoint = stringPreferencesKey("persona_endpoint")
        val legacyPersonaModel = stringPreferencesKey("persona_model")
    }

    private val safeData: Flow<Preferences> = context.dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    private val themes = setOf("quiet", "cassette", "moss", "glass")

    val settings: Flow<SettingsSnapshot> = safeData.map { p ->
        SettingsSnapshot(
            focusMin = (p[Keys.focusMin] ?: 25).coerceIn(1, 120),
            shortBreakMin = (p[Keys.shortBreakMin] ?: 5).coerceIn(1, 120),
            longBreakMin = (p[Keys.longBreakMin] ?: 15).coerceIn(1, 120),
            soundOn = p[Keys.soundOn] ?: true,
            vibrateOn = p[Keys.vibrateOn] ?: true,
            notifyOn = p[Keys.notifyOn] ?: true,
            theme = (p[Keys.theme] ?: "moss").takeIf { it in themes } ?: "moss",
            onboardingDone = p[Keys.onboardingDone] ?: false,
        )
    }

    val timer: Flow<TimerState> = safeData.map { p -> parseTimer(p[Keys.timer]) }

    val overlayEnabled: Flow<Boolean> = safeData.map { p -> p[Keys.overlayOn] ?: false }

    /** 聊天入口小圆点是否已经提示过（首次进入聊天页后置 true）。 */
    val chatEntrySeen: Flow<Boolean> = safeData.map { p -> p[Keys.chatEntrySeen] ?: false }

    suspend fun currentSettings(): SettingsSnapshot = settings.first()

    suspend fun updateSettings(transform: (SettingsSnapshot) -> SettingsSnapshot) {
        val next = transform(currentSettings())
        context.dataStore.edit { p ->
            p[Keys.focusMin] = next.focusMin.coerceIn(1, 120)
            p[Keys.shortBreakMin] = next.shortBreakMin.coerceIn(1, 120)
            p[Keys.longBreakMin] = next.longBreakMin.coerceIn(1, 120)
            p[Keys.soundOn] = next.soundOn
            p[Keys.vibrateOn] = next.vibrateOn
            p[Keys.notifyOn] = next.notifyOn
            p[Keys.theme] = next.theme.takeIf { it in themes } ?: "moss"
            p[Keys.onboardingDone] = next.onboardingDone
        }
    }

    suspend fun setOverlayEnabled(on: Boolean) {
        context.dataStore.edit { p -> p[Keys.overlayOn] = on }
    }

    suspend fun markChatEntrySeen() {
        context.dataStore.edit { p -> p[Keys.chatEntrySeen] = true }
    }

    /** 旧版 persona_* 键：有 key 才返回（迁移用）。 */
    suspend fun readLegacyPersona(): ChatConfig? {
        val p = safeData.first()
        val key = p[Keys.legacyPersonaKey]?.trim().orEmpty()
        if (key.isEmpty()) return null
        return ChatConfig(
            useCloud = true,
            apiKey = key,
            endpoint = PersonaRules.normalizeEndpoint(p[Keys.legacyPersonaEndpoint] ?: "") ?: PersonaRules.DEFAULT_ENDPOINT,
            model = PersonaRules.normalizeModel(p[Keys.legacyPersonaModel] ?: ""),
        )
    }

    suspend fun clearLegacyPersona() {
        context.dataStore.edit { p ->
            p.remove(Keys.legacyPersonaKey)
            p.remove(Keys.legacyPersonaEndpoint)
            p.remove(Keys.legacyPersonaModel)
        }
    }

    suspend fun readTimer(): TimerState {
        val p = safeData.first()
        return parseTimer(p[Keys.timer])
    }

    suspend fun writeTimer(state: TimerState) {
        val text = json.encodeToString(TimerState.serializer(), state)
        context.dataStore.edit { p -> p[Keys.timer] = text }
    }

    private fun parseTimer(text: String?): TimerState {
        if (text.isNullOrBlank()) return TimerState()
        return runCatching { json.decodeFromString(TimerState.serializer(), text) }.getOrDefault(TimerState())
    }
}
