package com.focuspet.data

import com.focuspet.domain.ChatConfig
import com.focuspet.domain.ChatFailure
import com.focuspet.domain.ChatLogic
import com.focuspet.domain.ChatMessage
import com.focuspet.domain.ChatStateInfo
import com.focuspet.domain.ChatStoreCodec
import com.focuspet.domain.ChatTurn
import com.focuspet.domain.DateText
import com.focuspet.domain.DemoReplies
import com.focuspet.domain.GrowthRules
import com.focuspet.domain.PetVisualRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** 一次发送的结果：Sent = 已接受（UI 清输入）；BlockedNoKey = 未配置密钥被拦（UI 保留输入并提示）；Empty/Busy 忽略。 */
sealed interface ChatSendOutcome {
    data object Sent : ChatSendOutcome
    data object BlockedNoKey : ChatSendOutcome
    data object Empty : ChatSendOutcome
    data object Busy : ChatSendOutcome
}

data class ChatTestResult(val ok: Boolean, val message: String)

/**
 * 聊天状态机（v3.2）：
 *  - 云端模式（useCloud=true）：ChatApi 调 OpenAI 兼容接口；无 key 拦截引导；失败保留用户消息 + 重试（成功后一起落盘）。
 *  - 预览模式（useCloud=false）：DemoReplies 本地演示回复，不联网。
 *  - 聊天记录不入库：只通过 ChatStore 读写本机 files/chat/history.json；只有成功轮次（user+assistant）才落盘；
 *    发送中 / 失败待重试的用户消息只在内存（pending / failed）。
 *  - 上下文：system（人设 + 当前形态 / 等级 / 今日完成）+ 最近 12 条（含本条）；不注入长期记忆。
 */
class ChatRepository(
    private val store: ChatStore,
    private val configRepo: ChatConfigRepository,
    private val focusRepo: FocusRepository,
    private val settingsRepo: SettingsRepository,
    private val api: ChatApi = OpenAiChatApi(),
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val mutex = Mutex()
    private var loaded = false

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    /** 已落盘的成功轮次（user + assistant 成对，按时间升序）。 */
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _pending = MutableStateFlow<String?>(null)
    /** 正在发送的用户文本（null = 没在发）；UI 用它显示用户气泡 + 「输入中」。 */
    val pending: StateFlow<String?> = _pending.asStateFlow()

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    private val _failed = MutableStateFlow<ChatFailure?>(null)
    /** 云端发送失败、等待「重试」的用户消息（仅内存；成功后才随回复一起落盘）。 */
    val failed: StateFlow<ChatFailure?> = _failed.asStateFlow()

    suspend fun ensureLoaded() = mutex.withLock { ensureLoadedLocked() }

    private suspend fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        _messages.value = store.load()
    }

    suspend fun send(rawText: String): ChatSendOutcome {
        val text = ChatLogic.normalizeUserText(rawText)
        if (text.isEmpty()) return ChatSendOutcome.Empty
        if (_sending.value) return ChatSendOutcome.Busy
        return mutex.withLock {
            if (_sending.value) return@withLock ChatSendOutcome.Busy
            ensureLoadedLocked()
            _failed.value = null
            val cfg = configRepo.current()
            when {
                !cfg.useCloud -> {
                    runPreviewLocked(text)
                    ChatSendOutcome.Sent
                }
                !cfg.configured -> ChatSendOutcome.BlockedNoKey
                else -> {
                    runCloudLocked(text, cfg)
                    ChatSendOutcome.Sent
                }
            }
        }
    }

    /** 重试：用失败的那条用户消息重发——不追加新消息；成功后与回复一起落盘；失败更新原因。 */
    suspend fun retry(): ChatSendOutcome {
        if (_sending.value) return ChatSendOutcome.Busy
        return mutex.withLock {
            if (_sending.value) return@withLock ChatSendOutcome.Busy
            ensureLoadedLocked()
            val f = _failed.value ?: return@withLock ChatSendOutcome.Empty
            val cfg = configRepo.current()
            _failed.value = null
            when {
                !cfg.useCloud -> {
                    runPreviewLocked(f.text)
                    ChatSendOutcome.Sent
                }
                !cfg.configured -> {
                    _failed.value = ChatFailure(f.text, ChatLogic.MISSING_KEY_MESSAGE)
                    ChatSendOutcome.BlockedNoKey
                }
                else -> {
                    runCloudLocked(f.text, cfg)
                    ChatSendOutcome.Sent
                }
            }
        }
    }

    /** 清空对话：清消息与 history.json；保留 chat_prefs（密钥 / 模式 / 地址 / 模型）与主数据。 */
    suspend fun clearConversation() = mutex.withLock {
        ensureLoadedLocked()
        store.clear()
        _messages.value = emptyList()
        _failed.value = null
        _pending.value = null
        _sending.value = false
    }

    /** 测试连接：最小请求，不写聊天记录、不改对话状态。 */
    suspend fun testConnection(config: ChatConfig): ChatTestResult = try {
        val reply = api.complete(
            config = config,
            messages = ChatLogic.testMessages(),
            maxTokens = 16,
            temperature = 0.0,
            timeoutMs = ChatLogic.TEST_TIMEOUT_MS,
        )
        val shown = reply.trim().replace(Regex("\\s+"), " ").take(30)
        ChatTestResult(true, if (shown.isBlank()) "连接成功" else "连接成功，模型回了一句：$shown")
    } catch (e: Exception) {
        val raw = (e as? ChatApiException)?.message ?: "UNKNOWN"
        ChatTestResult(false, "连接失败：${ChatLogic.friendlyError(raw)}")
    }

    // ---------- 内部 ----------

    private suspend fun runPreviewLocked(text: String) {
        _pending.value = text
        _sending.value = true
        try {
            delay(350) // 让「输入中」有机会显示
            val turn = _messages.value.count { it.role == "user" }
            val min = settingsRepo.currentSettings().focusMin
            val reply = DemoReplies.reply(text, turn, min)
            persistRoundLocked(text, reply)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _failed.value = ChatFailure(text, ChatLogic.friendlyError("UNKNOWN"))
        } finally {
            _pending.value = null
            _sending.value = false
        }
    }

    private suspend fun runCloudLocked(text: String, cfg: ChatConfig) {
        _pending.value = text
        _sending.value = true
        try {
            val info = buildStateInfo()
            val history = _messages.value.map { ChatTurn(it.role, it.text) } + ChatTurn("user", text)
            val rawReply = api.complete(cfg, ChatLogic.buildApiMessages(info, history))
            val reply = ChatLogic.truncateReply(rawReply)
            if (reply.isBlank()) {
                _failed.value = ChatFailure(text, ChatLogic.friendlyError("FORMAT"))
            } else {
                persistRoundLocked(text, reply)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val raw = (e as? ChatApiException)?.message ?: "UNKNOWN"
            _failed.value = ChatFailure(text, ChatLogic.friendlyError(raw))
        } finally {
            _pending.value = null
            _sending.value = false
        }
    }

    private suspend fun persistRoundLocked(userText: String, assistantText: String) {
        val now = clock()
        val lastId = _messages.value.maxOfOrNull { it.id } ?: 0L
        val round = listOf(
            ChatMessage(id = lastId + 1, role = "user", text = userText, ts = now),
            ChatMessage(id = lastId + 2, role = "assistant", text = assistantText, ts = now + 1),
        )
        val next = ChatStoreCodec.trim(_messages.value + round)
        store.save(next, now)
        _messages.value = next
    }

    /** 给 system prompt 用的实时状态：形态 / 活动 / 等级 / 今日完成 / 今天。每轮现算。 */
    private suspend fun buildStateInfo(): ChatStateInfo {
        val pet = focusRepo.pet.first()
        val timer = focusRepo.timer.first()
        val stats = focusRepo.stats.first()
        val today = LocalDate.now()
        val condition = GrowthRules.conditionOf(pet, today)
        val activity = PetVisualRules.activityOf(timer)
        return ChatStateInfo(
            condition = condition.label,
            activity = activity.label,
            level = pet.level,
            expInLevel = GrowthRules.expInLevel(pet.exp),
            todayCount = stats.todayCount,
            todayMinutes = stats.todayMinutes,
            todayLabel = DateText.dateLabel(today),
        )
    }
}
