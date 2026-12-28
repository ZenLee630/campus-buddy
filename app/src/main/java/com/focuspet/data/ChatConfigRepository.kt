package com.focuspet.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.focuspet.domain.ChatConfig
import com.focuspet.domain.PersonaRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.chatDataStore by preferencesDataStore(name = "focuspet_chat_prefs")

/**
 * 聊天配置（独立 DataStore `focuspet_chat_prefs`）：使用云端接口 / API 密钥 / 接口地址 / 模型名。
 * 不写主数据（Room）、不进备份、不被「清除数据」清掉；密钥只存在本机、可单独清除。
 */
class ChatConfigRepository(
    private val context: Context,
    private val legacy: SettingsRepository? = null,
) {
    private object Keys {
        val useCloud = booleanPreferencesKey("use_cloud")
        val apiKey = stringPreferencesKey("api_key")
        val endpoint = stringPreferencesKey("endpoint")
        val model = stringPreferencesKey("model")
    }

    private val safeData = context.chatDataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val config: Flow<ChatConfig> = safeData.map { p ->
        ChatConfig(
            useCloud = p[Keys.useCloud] ?: true,
            apiKey = p[Keys.apiKey] ?: "",
            endpoint = PersonaRules.normalizeEndpoint(p[Keys.endpoint] ?: "") ?: PersonaRules.DEFAULT_ENDPOINT,
            model = PersonaRules.normalizeModel(p[Keys.model] ?: ""),
        )
    }

    suspend fun current(): ChatConfig = config.first()

    suspend fun save(config: ChatConfig) {
        context.chatDataStore.edit { p ->
            p[Keys.useCloud] = config.useCloud
            p[Keys.apiKey] = config.apiKey.trim()
            p[Keys.endpoint] = PersonaRules.normalizeEndpoint(config.endpoint) ?: PersonaRules.DEFAULT_ENDPOINT
            p[Keys.model] = PersonaRules.normalizeModel(config.model)
        }
    }

    suspend fun setUseCloud(on: Boolean) {
        context.chatDataStore.edit { p -> p[Keys.useCloud] = on }
    }

    suspend fun clearKey() {
        context.chatDataStore.edit { p -> p.remove(Keys.apiKey) }
    }

    /**
     * 旧版把 key / endpoint / model 存在 `focuspet_prefs` 的 `persona_*` 键里；
     * 首次启动（新 prefs 还没有 use_cloud 键）时把这些配置搬过来，然后清掉旧键。
     * 不丢用户已填的配置；没有旧配置时写入默认值（use_cloud=true）。
     */
    suspend fun migrateLegacyIfNeeded() {
        val p = safeData.first()
        if (p[Keys.useCloud] != null) return
        val old = legacy?.readLegacyPersona()
        context.chatDataStore.edit { np ->
            np[Keys.useCloud] = true
            np[Keys.apiKey] = old?.apiKey.orEmpty()
            np[Keys.endpoint] = PersonaRules.normalizeEndpoint(old?.endpoint ?: "") ?: PersonaRules.DEFAULT_ENDPOINT
            np[Keys.model] = PersonaRules.normalizeModel(old?.model ?: "")
        }
        legacy?.clearLegacyPersona()
    }
}
