package com.focuspet.ui

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.focuspet.FocusPetApp
import com.focuspet.data.ChatSendOutcome
import com.focuspet.domain.ChatConfig
import com.focuspet.domain.ChatFailure
import com.focuspet.domain.ChatLogic
import com.focuspet.domain.ChatMessage
import com.focuspet.domain.FocusEvent
import com.focuspet.domain.FocusSession
import com.focuspet.domain.PersonaRules
import com.focuspet.domain.PetState
import com.focuspet.domain.SettingsSnapshot
import com.focuspet.domain.TimerKind
import com.focuspet.domain.TimerState
import com.focuspet.service.OverlayService
import com.focuspet.service.TimerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatFeedback(val ok: Boolean, val text: String)

/**
 * 应用级 ViewModel（v3.2）：把仓库 Flow 暴露成 StateFlow，并统一收口计时 / 聊天 / 设置 / 悬浮窗动作。
 * UI 不直接碰仓库和 Service。
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as FocusPetApp).focusRepository
    private val chatRepo = (app as FocusPetApp).chatRepository
    private val configRepo = (app as FocusPetApp).chatConfigRepository
    private val appContext: Context get() = getApplication<Application>().applicationContext

    val settings: StateFlow<SettingsSnapshot> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsSnapshot())
    val timer: StateFlow<TimerState> = repo.timer.stateIn(viewModelScope, SharingStarted.Eagerly, TimerState())
    val pet: StateFlow<PetState> = repo.pet.stateIn(viewModelScope, SharingStarted.Eagerly, PetState())
    val sessions: StateFlow<List<FocusSession>> = repo.sessions.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val overlayEnabled: StateFlow<Boolean> = repo.overlayEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val event: StateFlow<FocusEvent?> = repo.event
    /** 聊天入口小圆点：false = 还没进过聊天页（显示小圆点）；进过一次后持久化为 true。 */
    val chatEntrySeen: StateFlow<Boolean> = repo.chatEntrySeen.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // ---------- 聊天 ----------
    val chatConfig: StateFlow<ChatConfig> = configRepo.config.stateIn(viewModelScope, SharingStarted.Eagerly, ChatConfig())
    val chatMessages: StateFlow<List<ChatMessage>> = chatRepo.messages
    /** 正在发送的用户文本（非 null 时 UI 显示用户气泡 + 「输入中」）。 */
    val chatPending: StateFlow<String?> = chatRepo.pending
    /** 云端发送失败、待重试的用户消息（仅内存）。 */
    val chatFailed: StateFlow<ChatFailure?> = chatRepo.failed
    val chatSending: StateFlow<Boolean> = chatRepo.sending
    private val _chatNotice = MutableStateFlow<String?>(null)
    /** 未配置密钥被拦时的提示（可关闭；点「去设置」跳 AI 聊天）。 */
    val chatNotice: StateFlow<String?> = _chatNotice.asStateFlow()

    // ---------- AI 聊天设置 ----------
    private val _chatTesting = MutableStateFlow(false)
    val chatTesting: StateFlow<Boolean> = _chatTesting.asStateFlow()
    private val _chatFeedback = MutableStateFlow<ChatFeedback?>(null)
    val chatFeedback: StateFlow<ChatFeedback?> = _chatFeedback.asStateFlow()

    private var bootstrapped = false

    /** 启动：初始化宠物 / 补记到点计时 / 迁移旧聊天配置 / 读聊天记录 / 恢复前台服务与悬浮桌宠。只跑一次。 */
    fun bootstrap() {
        if (bootstrapped) return
        bootstrapped = true
        viewModelScope.launch {
            repo.ensureInitialized()
            configRepo.migrateLegacyIfNeeded()
            chatRepo.ensureLoaded()
            if (repo.timer.first().isActive) TimerService.sync(appContext)
            if (repo.overlayEnabled.first() && Settings.canDrawOverlays(appContext)) OverlayService.start(appContext)
        }
    }

    fun consumeEvent() = repo.consumeEvent()

    // ---------- 计时（统一走 TimerService，保证前台服务与通知） ----------
    fun startFocus() = TimerService.startFocus(appContext)
    fun startBreak(kind: TimerKind? = null) = TimerService.startBreak(appContext, kind)
    fun pauseTimer() = TimerService.pause(appContext)
    fun resumeTimer() = TimerService.resume(appContext)
    fun abandonTimer() = TimerService.abandon(appContext)
    fun completeIfDue() {
        viewModelScope.launch { repo.completeIfDue() }
    }

    // ---------- 设置 / 主题 / 数据 ----------
    fun updateSettings(transform: (SettingsSnapshot) -> SettingsSnapshot) {
        viewModelScope.launch { repo.updateSettings(transform) }
    }

    fun setTheme(id: String) {
        viewModelScope.launch { repo.setTheme(id) }
    }

    fun finishOnboarding() {
        viewModelScope.launch { repo.finishOnboarding() }
    }

    fun loadSampleData() {
        viewModelScope.launch { repo.loadSampleData() }
    }

    fun clearAll() {
        viewModelScope.launch {
            TimerService.stop(appContext)
            repo.clearAll()
        }
    }

    // ---------- 备份（文本由 SettingsScreen 通过 SAF 读写文件） ----------
    suspend fun exportBackupText(): String = repo.exportBackup()

    /** 导入失败会抛 IllegalArgumentException（中文原因），由界面提示；旧数据不会被动。 */
    suspend fun importBackupText(text: String) = repo.importBackup(text)

    // ---------- 聊天 ----------
    /**
     * 发送一条消息。返回 true = 已接受（UI 清空输入框）；false = 空 / 正在发 / 未配置密钥被拦（输入保留，chatNotice 已设）。
     * 云端失败不算「未接受」：用户消息会显示为失败气泡 + 重试，输入框照常清空（返回 true）。
     */
    suspend fun sendChat(raw: String): Boolean {
        _chatNotice.value = null
        return when (chatRepo.send(raw)) {
            ChatSendOutcome.Sent -> true
            ChatSendOutcome.BlockedNoKey -> {
                _chatNotice.value = ChatLogic.MISSING_KEY_MESSAGE
                false
            }
            ChatSendOutcome.Empty, ChatSendOutcome.Busy -> false
        }
    }

    /** 点「重试」：重发失败的那条用户消息（不追加新消息）。 */
    suspend fun retryChat() {
        _chatNotice.value = null
        if (chatRepo.retry() == ChatSendOutcome.BlockedNoKey) {
            _chatNotice.value = ChatLogic.MISSING_KEY_MESSAGE
        }
    }

    fun dismissChatNotice() {
        _chatNotice.value = null
    }

    /** 清空对话（UI 先二次确认）；保留密钥 / 聊天配置 / 主数据。 */
    suspend fun clearChat() {
        chatRepo.clearConversation()
        _chatNotice.value = null
    }

    /** 进入聊天页：隐藏入口小圆点（持久化）。 */
    fun markChatEntrySeen() {
        viewModelScope.launch { repo.markChatEntrySeen() }
    }

    // ---------- AI 聊天设置 ----------
    fun setUseCloud(on: Boolean) {
        _chatFeedback.value = null
        _chatNotice.value = null
        viewModelScope.launch { configRepo.setUseCloud(on) }
    }

    /**
     * 保存聊天配置（密钥 / 地址 / 模型）。调用方先做本地校验并给出提示；这里再校验一次。
     * 预览模式（useCloud=false）不保存密钥；返回 false。成功则异步写入 focuspet_chat_prefs。
     */
    fun saveChatConfig(key: String, endpoint: String, model: String): Boolean {
        if (!chatConfig.value.useCloud) return false
        val k = key.trim()
        if (PersonaRules.validateKey(k) != null) return false
        val ep = PersonaRules.normalizeEndpoint(endpoint) ?: return false
        val cfg = ChatConfig(
            useCloud = true,
            apiKey = k,
            endpoint = ep,
            model = PersonaRules.normalizeModel(model),
        )
        _chatFeedback.value = null
        viewModelScope.launch { configRepo.save(cfg) }
        return true
    }

    /** 清除本机保存的密钥；不清聊天记录 / 其它配置。 */
    fun clearChatKey() {
        _chatFeedback.value = null
        viewModelScope.launch { configRepo.clearKey() }
    }

    /** 测试连接：用当前输入（未保存也可）发最小请求；不写聊天记录。 */
    fun testChat(key: String, endpoint: String, model: String) {
        if (_chatTesting.value) return
        val k = key.trim()
        val keyErr = PersonaRules.validateKey(k)
        if (keyErr != null) {
            _chatFeedback.value = ChatFeedback(false, keyErr)
            return
        }
        val ep = PersonaRules.normalizeEndpoint(endpoint)
        if (ep == null) {
            _chatFeedback.value = ChatFeedback(
                false,
                "接口地址需为 https:// 开头的完整地址（本机调试可用 http://127.0.0.1 或 http://10.0.2.2）",
            )
            return
        }
        _chatTesting.value = true
        _chatFeedback.value = null
        viewModelScope.launch {
            val r = chatRepo.testConnection(
                ChatConfig(useCloud = true, apiKey = k, endpoint = ep, model = PersonaRules.normalizeModel(model))
            )
            _chatFeedback.value = ChatFeedback(r.ok, r.message)
            _chatTesting.value = false
        }
    }

    fun clearChatFeedback() {
        _chatFeedback.value = null
    }

    // ---------- 悬浮桌宠 ----------
    fun setOverlayEnabled(on: Boolean) {
        viewModelScope.launch {
            repo.setOverlayEnabled(on)
            if (on) OverlayService.start(appContext) else OverlayService.stop(appContext)
        }
    }
}
