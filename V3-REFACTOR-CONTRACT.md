# 专注小宠 v3.2 对齐改造 · 开发契约（依据架构文档 v3.0）

> 目标：按 `OPC先锋挑战赛/专注小宠-整体系统开发架构文档-最终稿.md`（v3.0）把 `focuspet/native/` 从 12-22 版对齐到 v3.2。
> 本文件是唯一接口契约：**所有模块按这里的类名 / 签名 / 行为写，不要自行改接口名**；有疑问先看架构文档第 6、9、10、12、13 节。
> 当前状态：主线代码正在被 lead 重构（domain/data/service/AppViewModel）。**不要碰别人负责的文件**；完成后报告改了哪些文件、还有哪些假设。

## 文件归属（只改自己名下的文件）

| 角色 | 文件 |
|---|---|
| lead（核心） | `domain/{Models,TimerEngine,ChatLogic,DemoReplies,ChatStoreCodec,PetVisual,GrowthRules,BackupCodec}.kt`、删 `Encourage.kt`、`data/{ChatStore,ChatConfigRepository,ChatRepository,ChatApi,SettingsRepository,FocusRepository,Entities,AppDatabase}.kt`、`FocusPetApp.kt`、`service/{TimerService,OverlayService}.kt`、`ui/AppViewModel.kt`、`app/build.gradle.kts` |
| ui-chat-dev | `ui/chat/ChatScreen.kt`、`ui/FocusPetRoot.kt` |
| ui-pages-dev | `ui/settings/SettingsScreen.kt`、`ui/timer/FocusScreen.kt`、`ui/stats/StatsScreen.kt` |
| tests-dev | `app/src/test/java/com/focuspet/domain/*.kt`（全部 10 个文件） |

其他文件（`MainActivity.kt`、`FocusPetApp.kt`、`ui/theme/Theme.kt`、`ui/components/Common.kt`、`AndroidManifest.xml`、资源）默认不动；确需小改先报告（`Common.kt` 由 lead 负责，需要新组件先自己在本文件内实现）。

**不要运行 gradle**（lead 统一编译 / 跑测试）；写完代码报告，lead 编译后把错误发回对应负责人修。tests-dev 例外：等 `focuspet/native/.core_compiled` 文件出现后再跑 `gradle --no-daemon :app:testDebugUnitTest`（最多等 45 分钟，每 30 秒看一次；出现就只跑这一次，把失败结果发给 lead）。

---

## 1. 新领域模型（`domain/Models.kt`）

```kotlin
@Serializable data class PetState(level=1, exp=0, mood=70, streakDays=0, lastCheckinDate: String?=null, roundCount=0)

@Serializable data class FocusSession(   // 已去掉 intent
    id: Long = 0L, kind: String = "FOCUS", plannedMin: Int = 0, startAt: Long = 0L,
    endAt: Long? = null, result: String? = null, expGain: Int = 0, createdAt: Long = 0L)

@Serializable data class SettingsSnapshot(
    focusMin=25, shortBreakMin=5, longBreakMin=15, soundOn=true, vibrateOn=true, notifyOn=true,
    theme="moss", onboardingDone=false)

@Serializable data class ChatConfig(
    val useCloud: Boolean = true,
    val apiKey: String = "",
    val endpoint: String = PersonaRules.DEFAULT_ENDPOINT,
    val model: String = PersonaRules.DEFAULT_MODEL,
) { val configured: Boolean get() = apiKey.isNotBlank() }

data class ChatMessage(id: Long = 0L, role: String, text: String, ts: Long = 0L)
data class ChatFailure(val text: String, val reason: String)   // 发送失败、待重试的用户消息
data class FocusEvent(kind: String, resumed: Boolean = false, plannedMin: Int = 0, levelUp: Boolean = false)
```
- 移除 `PersonaConfig`、`MemoryItem`（统一用 `ChatConfig`；`PersonaRules` 保留）。
- `TimerState` / `TimerEngine.start(state, kind, plannedMs, now)` 不再有 `intent`；`FocusEvent` 无 `intent`。
- `GrowthRules`：删 `isWilted`/`WILT_*`；新增
  ```kotlin
  fun conditionOf(pet: PetState, today: LocalDate): PetCondition
  ```
  规则（按顺序）：`exp > 0 && 距 lastCheckinDate 超过 2 天`（无日期视为超过）→ `HUNGRY`；`mood < 40` → `TIRED`；`mood >= 80` → `ENERGETIC`；否则 `NORMAL`。其余（levelOf/expInLevel/applyFocusCompleted/applyAbandoned/computeStreak/effectiveStreak）不变。
- `PetVisual.kt`：
  ```kotlin
  enum class PetCondition(val label: String) { NORMAL("正常"), ENERGETIC("充满活力"), TIRED("疲惫"), HUNGRY("饥饿") }
  enum class PetActivity(val label: String) { IDLE("待机"), FOCUSING("专注中"), PAUSED("已暂停"), BREAKING("休息中"), HAPPY("开心") }
  enum class PetArt { UNIFORM, OUTDOOR, EVENING, PIXEL_UNIFORM, PIXEL_OUTDOOR, PIXEL_EVENING }
  data class PetVisual(val condition: PetCondition, val activity: PetActivity, val art: PetArt, val statusLabel: String, val bubble: String)
  object PetVisualRules {
      fun activityOf(timer: TimerState, celebrating: Boolean = false): PetActivity
      fun statusLabel(condition: PetCondition, activity: PetActivity): String   // "正常 · 待机"
      fun bubble(condition: PetCondition, activity: PetActivity): String
      fun artFor(theme: String, condition: PetCondition, activity: PetActivity): PetArt
      fun visualFor(theme: String, timer: TimerState, pet: PetState, today: LocalDate, celebrating: Boolean = false): PetVisual
  }
  ```
  - `activityOf`：Focusing→FOCUSING，Paused→PAUSED，Breaking→BREAKING，否则 celebrating→HAPPY，否则 IDLE（计时优先）。
  - `statusLabel` = `"${condition.label} · ${activity.label}"`。
  - `bubble`：FOCUSING「别摸鱼，我陪你」/ PAUSED「先歇一下？」/ BREAKING「休息一下，伸个懒腰」/ HAPPY「完成啦！」/ IDLE：HUNGRY「有点饿了，陪我待一会儿」、TIRED「有点蔫，陪我待一会儿」、ENERGETIC「状态满满，一起开始吧」、NORMAL「一起开始吧」。
  - `artFor`：cassette：BREAKING→PIXEL_OUTDOOR；TIRED/HUNGRY→PIXEL_EVENING；其余 PIXEL_UNIFORM。quiet：BREAKING→OUTDOOR；TIRED/HUNGRY→EVENING；其余 UNIFORM。moss/glass：BREAKING→OUTDOOR；其余 UNIFORM。
  - `visualFor` 的 condition 用 `GrowthRules.conditionOf(pet, today)`。
- `Encourage.kt` 删除（完成卡片不再有「栗子说一句」）。

## 2. 聊天领域规则（`domain/ChatLogic.kt`、`DemoReplies.kt`、`ChatStoreCodec.kt`）

```kotlin
data class ApiMessage(val role: String, val content: String)
data class ChatTurn(val role: String, val text: String)
data class ChatStateInfo(
    val condition: String, val activity: String, val level: Int, val expInLevel: Int,
    val todayCount: Int, val todayMinutes: Int, val todayLabel: String)

object ChatLogic {
    const val MAX_MESSAGES = 200
    const val CONTEXT_MESSAGES = 12
    const val CONTEXT_CHARS = 3000
    const val USER_TEXT_MAX_LEN = 500
    const val REPLY_MAX_LEN = 2000
    const val CHAT_MAX_TOKENS = 260
    const val CHAT_TEMPERATURE = 0.85
    const val CHAT_TIMEOUT_MS = 20_000L
    const val TEST_TIMEOUT_MS = 15_000L
    const val MISSING_KEY_MESSAGE = "还没配置云端密钥，去「设置 → AI 聊天」填一个；或关掉「使用云端接口」用本地演示回复"

    fun normalizeUserText(raw: String): String            // trim + take(500)
    fun truncateReply(raw: String): String                // trim + take(2000)
    fun cleanHistory(history: List<ChatTurn>): List<ChatTurn>   // 最近 12 条、总字数≤3000、至少留最新 1 条
    fun buildSystemPrompt(info: ChatStateInfo): String
    fun buildApiMessages(info: ChatStateInfo, history: List<ChatTurn>): List<ApiMessage>  // [system] + cleanHistory
    fun friendlyError(raw: String?): String
    fun testMessages(): List<ApiMessage>                  // system「你是一个连接测试助手，只需回复 OK。」+ user「ping」
}
```
- `buildSystemPrompt` 逐字用架构文档附录 A.2 模板（开头「你是『栗子』…」→【主人当前状态】五行 → 【对话】）；**不含**「长期记忆」。
- `friendlyError(raw)` 映射（`ChatApi` 抛 raw code）：
  - 含 `401`/`403` →「密钥无效或没有权限，去「设置 → AI 聊天」检查一下」
  - 含 `402` →「账户余额不足，先换个密钥或稍后再试」
  - 含 `404` →「接口地址不对，或模型名不存在，检查一下设置」
  - 含 `429` →「请求太频繁或额度受限，缓一会儿再试」
  - `HTTP 5xx`/其它 `HTTP nnn` →「服务返回异常（HTTP nnn），稍后再试」；只有 HTTP →「服务返回异常，稍后再试」
  - `TIMEOUT_20` →「连接超时（20 秒），检查网络后再试」；`TIMEOUT_15` →「连接超时（15 秒），检查网络后再试」；`TIMEOUT` →「连接超时，检查网络后再试」
  - `NETWORK` →「网络不通，或接口不允许访问」；`FORMAT` →「返回格式异常，稍后再试」
  - `NO_KEY`/空/其它 → `MISSING_KEY_MESSAGE`（NO_KEY）或「连接失败，稍后再试」
- `DemoReplies.reply(userText: String, turn: Int = 0, focusMin: Int = 25): String`（`domain/DemoReplies.kt`，纯函数，无网络）：
  按顺序匹配关键词（包含）：累/辛苦/休息/困/好累 →「辛苦啦。先喝口水、伸个懒腰，我陪你缓一缓。」；专注/复习/学习/高数/考试/番茄/写作业 →「那先来一个 {min} 分钟的专注番茄吧，我会在计时里陪着你。」（min=`focusMin.coerceIn(1,120)`）；夸/棒/打气/加油/厉害 →「你已经很棒啦，能坐下来开始就已经赢了一半。」；焦虑/紧张/来不及 →「别急，我们一件一件来。先深呼吸一下，我陪着你。」；你好/在吗/嗨/hi/hello（忽略大小写）→「我在呀，今天想聊点什么？」；否则按 `turn` 轮换：`["嗯嗯，栗子在听。慢慢说，我陪着你。","我记着呢，你接着说。","累了就歇会儿，我在这儿。"]`（空输入也走默认轮换，turn=0 → 第一句）。
- `ChatStoreCodec`（`domain/ChatStoreCodec.kt`）：`chat/history.json` 编解码 + 上限；
  ```kotlin
  object ChatStoreCodec {
      const val VERSION = 1
      fun encode(messages: List<ChatMessage>, updatedAt: Long): String
      fun decode(text: String): List<ChatMessage>   // 空串→空表；坏 JSON/版本不对→抛 IllegalArgumentException（中文原因）
      fun sanitize(messages: List<ChatMessage>): List<ChatMessage>  // 只留 role∈{user,assistant}、text 非空；按 (ts,id) 排序；id 去重/补全为 1..n 递增
      fun trim(messages: List<ChatMessage>, max: Int = ChatLogic.MAX_MESSAGES): List<ChatMessage>  // 保留最近 max 条
  }
  ```
  JSON：`{"version":1,"updatedAt":...,"messages":[{"id":1,"role":"user","text":"…","ts":...}]}`；`ignoreUnknownKeys=true`；不写 `intent` 之类。
- `TimerEngine`：`start(state, kind, plannedMs, now)` 去掉 intent；`TimerState.intent`、`INTENT_MAX_LEN` 删除。

## 3. 数据层（`data/`）

- `ChatStore.kt`：
  ```kotlin
  interface ChatStore { suspend fun load(): List<ChatMessage>; suspend fun save(messages: List<ChatMessage>, updatedAt: Long); suspend fun clear() }
  class FileChatStore(context: Context, private val clock: () -> Long = { System.currentTimeMillis() }) : ChatStore
  // 文件：filesDir/chat/history.json；load：不存在→空；解析失败→改名 history.corrupt.json 后空；save：trim(200)+原子写（同目录 tmp → rename）；clear：save(emptyList, now)
  object ChatHistoryFiles { fun read(file: File): List<ChatMessage>; fun write(file: File, messages: List<ChatMessage>, updatedAt: Long) }  // 供 FileChatStore 与 DB 迁移复用
  ```
- `ChatConfigRepository.kt`：DataStore `focuspet_chat_prefs`；键 `use_cloud`(true)/`api_key`/`endpoint`/`model`；
  `val config: Flow<ChatConfig>`；`suspend fun current()`；`suspend fun save(config: ChatConfig)`（key trim；endpoint `PersonaRules.normalizeEndpoint ?: DEFAULT`；model `normalizeModel`）；`suspend fun setUseCloud(on: Boolean)`；`suspend fun clearKey()`；`suspend fun migrateLegacyIfNeeded()`：若 `use_cloud` 键不存在 → 读旧 `focuspet_prefs` 的 `persona_api_key/endpoint/model` 写进新 prefs（use_cloud=true，缺省用默认值），然后清掉旧键。
- `SettingsRepository.kt`：删 `persona` flow / `currentPersona` / `savePersona` / `clearPersona`；新增 `chatEntrySeen: Flow<Boolean>`（键 `chat_entry_seen`，默认 false）、`suspend fun markChatEntrySeen()`；保留 `readLegacyPersona(): ChatConfig?`（旧 `persona_*` 键，有 key 才返回，useCloud=true）与 `suspend fun clearLegacyPersona()` 仅供迁移；其余（settings/timer/overlayEnabled/updateSettings/readTimer/writeTimer/currentSettings）不变。
- `ChatApi.kt`：`complete(config: ChatConfig, …)`；错误改为抛 raw code（`ChatApiException`）：
  401/403→`"HTTP 401"`/`"HTTP 403"`（按实际 code）；402→`"HTTP 402"`；404→`"HTTP 404"`；429→`"HTTP 429"`；其它非 2xx→`"HTTP $code"`；SocketTimeout→`"TIMEOUT_${timeoutMs/1000}"`；IOException→`"NETWORK"`；JSON/结构/空内容→`"FORMAT"`；key 空→`"NO_KEY"`。
- `ChatRepository.kt`：
  ```kotlin
  sealed interface ChatSendOutcome { data object Sent : ChatSendOutcome; data object BlockedNoKey : ChatSendOutcome; data object Empty : ChatSendOutcome; data object Busy : ChatSendOutcome }
  data class ChatTestResult(val ok: Boolean, val message: String)
  class ChatRepository(
      private val store: ChatStore, private val configRepo: ChatConfigRepository,
      private val focusRepo: FocusRepository, private val settingsRepo: SettingsRepository,
      private val api: ChatApi = OpenAiChatApi(), private val clock: () -> Long = { System.currentTimeMillis() })
  {
      val messages: StateFlow<List<ChatMessage>>   // 已落盘的成功轮次（user+assistant 成对）
      val pending: StateFlow<String?>              // 正在发送的用户文本（null = 没在发）
      val sending: StateFlow<Boolean>              // pending != null
      val failed: StateFlow<ChatFailure?>          // 云端发送失败、待重试（仅内存）
      suspend fun ensureLoaded()
      suspend fun send(rawText: String): ChatSendOutcome
      suspend fun retry(): ChatSendOutcome
      suspend fun clearConversation()
      suspend fun testConnection(config: ChatConfig): ChatTestResult
  }
  ```
  行为（必须照做）：
  - 发送：`normalizeUserText`；空→Empty；正在发→Busy；先清 `failed`。`config.useCloud == false` → 预览：`pending=text, sending=true` → `delay(350)` → `DemoReplies.reply(text, turn=历史 user 条数, focusMin=当前设置)` → 落盘（user+assistant）→ `pending=null, sending=false` → Sent（不调用 ChatApi）。
  - 云端 + 未配置：**不发送、不落盘、不设 pending/failed**，返回 `BlockedNoKey`（输入框由 UI 保留）。
  - 云端 + 已配置：`pending=text, sending=true`；构造 `ChatStateInfo`（condition=GrowthRules.conditionOf(pet,today).label；activity=PetVisualRules.activityOf(timer).label；level；expInLevel；今日完成/分钟取 `focusRepo.stats.first()` 的 todayCount/todayMinutes；todayLabel=`DateText.dateLabel(today)`）；history = 已落盘 messages + 本条 user；`api.complete(cfg, ChatLogic.buildApiMessages(info, history))`；成功→`truncateReply`（空则按 FORMAT 失败）→ 落盘 → 清 pending → Sent；异常（非取消）→ `pending=null, sending=false`，`failed=ChatFailure(text, ChatLogic.friendlyError((e as? ChatApiException)?.message ?: "UNKNOWN"))`，返回 **Sent**（消息已被接受，UI 清输入并显示失败气泡+重试）。
  - 落盘：id = 当前最大 id +1/+2；Assistant ts = now+1；`ChatStoreCodec.trim` 后 `store.save`；`messages` 更新。
  - `retry()`：无 `failed` → Empty/Busy；`useCloud == false` → 走预览（把 failed 文本用 DemoReplies 回，成功后清 failed）；未配置 → 把 failed.reason 更新为 `ChatLogic.MISSING_KEY_MESSAGE` 并返回 `BlockedNoKey`（气泡保留）；否则清 failed、pending=text、sending=true、用 `messages + user(text)` 调云端（**不追加第二条 user**）；成功→落盘 + 清 pending；失败→`failed=ChatFailure(text, friendlyError)` + 清 pending；返回 Sent。
  - `clearConversation()`：`store.clear()`；messages=空、failed=null、pending=null、sending=false。
  - `testConnection(config)`：校验由调用方做；`api.complete(config, testMessages(), maxTokens=16, temperature=0.0, timeoutMs=TEST_TIMEOUT_MS)`；成功 → `ChatTestResult(true, "连接成功，模型回了一句：${reply…take(30)}")`；失败 → `ChatTestResult(false, "连接失败：${ChatLogic.friendlyError(raw)}")`；不写聊天记录。
  - 并发：内部 `Mutex`；`ensureLoaded` 只在首次读文件。
- `FocusRepository.kt`：`startFocus(minutes: Int? = null, now = …)`（无 intent）；`FocusSessionEntity` 无 intent；`FocusEvent` 无 intent；`finishLocked` 不写 intent；删 `persona` flow / `savePersona` / `clearPersona`；新增 `val chatEntrySeen: Flow<Boolean>` 与 `suspend fun markChatEntrySeen()`（转调 settingsRepo）；`clearAll` 注释更新（保留设置 / 聊天记录 / 聊天配置 / 密钥 / 悬浮窗坐标）；`loadSampleData` 不再写 intent；`importBackup` 不变。
- `Entities.kt`：只留 `FocusSessionEntity`（无 intent）、`PetStateEntity`；删 `ChatMessageEntity`、`MemoryEntity` 及 mapper；`FocusSessionEntity`/`PetStateEntity` ↔ domain 映射。
- `AppDatabase.kt`：`@Database(entities=[FocusSessionEntity, PetStateEntity], version=2)`；删 `ChatDao`；`get(context)` 加 `.addMigrations(MIGRATION_1_2)` + 保留 `fallbackToDestructiveMigration()`；`val MIGRATION_1_2: Migration`（或 `fun migration1To2(chatFile: File)`）：
  1) 旧库若存在 `chat_message` 表：`SELECT role, text, ts FROM chat_message ORDER BY ts ASC, id ASC` 读最近 200 条 → `ChatHistoryFiles.write(File(context.filesDir,"chat/history.json"), …)`（try/catch 不影响迁移）；
  2) `CREATE TABLE focus_session_new (… 无 intent …)` → `INSERT … SELECT id,kind,plannedMin,startAt,endAt,result,expGain,createdAt FROM focus_session` → `DROP TABLE focus_session` → `ALTER TABLE focus_session_new RENAME TO focus_session`；
  3) `DROP TABLE IF EXISTS chat_message`；`DROP TABLE IF EXISTS memory`。
  （`pet_state` 不动；`AppDatabase.get` 需要 chat 文件路径，从 `context.filesDir` 拼。）
- `FocusPetApp.kt`：`database`、`settingsRepository`、`chatConfigRepository`、`chatStore: ChatStore`、`focusRepository`、`chatRepository`（构造按上面）。
- `service/TimerService.kt`：companion `startFocus(context, minutes: Int = 0)`（去掉 intent 参数与 `EXTRA_INTENT`）；`onStartCommand` 调 `repo.startFocus(minutes = minutes.takeIf { it > 0 })`；通知正文去掉「这轮做的：…」→ 专注中「栗子陪你一起」、已暂停保持；`notifyFinished(kind, settings)` 去掉 intent 参数与 bigText 里的「这轮做的」。
- `service/OverlayService.kt`：`PetMood`→`PetCondition`/`PetActivity`；`visualFor(...)` 新字段 `.condition/.activity/.art/.statusLabel/.bubble`；**气泡短显**：待机（activity==IDLE）不显示气泡；状态变化（activity 或 condition 变化；专注/休息/完成/疲惫/饥饿）时显示气泡，约 3.5 秒后隐藏；新状态重置计时；初始待机不显示；主题切换时重绘气泡样式；其余（窗口/拖动/轻晃/点击/通知隐藏/位置）不变。

## 4. `AppViewModel.kt` 契约（lead 写，UI 直接按此调用）

```kotlin
data class ChatFeedback(val ok: Boolean, val text: String)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    // 原有：settings / timer / pet / sessions / overlayEnabled / event
    val chatConfig: StateFlow<ChatConfig>
    val chatMessages: StateFlow<List<ChatMessage>>
    val chatPending: StateFlow<String?>
    val chatFailed: StateFlow<ChatFailure?>
    val chatSending: StateFlow<Boolean>
    val chatNotice: StateFlow<String?>        // 未配置密钥被拦截时的提示；可关闭
    val chatTesting: StateFlow<Boolean>
    val chatFeedback: StateFlow<ChatFeedback?>
    val chatEntrySeen: StateFlow<Boolean>     // 聊天入口小圆点：false = 还没进过聊天页（显示小圆点）

    fun bootstrap(); fun consumeEvent()
    fun startFocus(); fun startBreak(kind: TimerKind? = null); fun pauseTimer(); fun resumeTimer(); fun abandonTimer(); fun completeIfDue()
    fun updateSettings(transform); fun setTheme(id); fun finishOnboarding(); fun loadSampleData(); fun clearAll()
    suspend fun exportBackupText(): String; suspend fun importBackupText(text: String)
    // 聊天
    suspend fun sendChat(raw: String): Boolean   // true = 已接受（UI 清输入框）；false = 空 / 正在发 / 未配置被拦（输入保留，chatNotice 已设）
    suspend fun retryChat()                      // 点「重试」；若仍无 key → chatNotice 被设
    fun dismissChatNotice()
    suspend fun clearChat()                      // 清空对话（UI 先二次确认）
    fun markChatEntrySeen()                      // 进入聊天页时调用，隐藏入口小圆点
    // AI 聊天设置
    fun setUseCloud(on: Boolean)
    fun saveChatConfig(key: String, endpoint: String, model: String): Boolean   // 校验 key/endpoint；预览模式返回 false；成功则异步写 prefs 并清 feedback
    fun testChat(key: String, endpoint: String, model: String)                  // 校验后置 chatTesting/chatFeedback
    fun clearChatKey()                                                          // 清 key（不动聊天记录）
    fun clearChatFeedback()
    // 悬浮桌宠
    fun setOverlayEnabled(on: Boolean)
}
```
`bootstrap()`：`repo.ensureInitialized()` → `chatConfigRepository.migrateLegacyIfNeeded()` → `chatRepo.ensureLoaded()` → 恢复 TimerService / OverlayService。

## 5. UI 契约

### 5.1 `ui/chat/ChatScreen.kt`（ui-chat-dev，整页重写）
签名保持：`@Composable fun ChatScreen(vm: AppViewModel, onOpenSettings: () -> Unit)`。
按架构 6.1 / 原型 v2.2 第 7 页 + 本契约：
- 顶部：`TopHeader(DateText.dateLabel(today), pet.level)`（与其他页一致）；聊天头部：左 = 圆头像（`painterResource(petArtRes(visual.art))`，圆形裁切、主题 chip 底）+ 列（「栗子」标题 + 小圆点 + `visual.statusLabel` 如「正常 · 待机」）；右 = 模式胶囊（`if (chatConfig.useCloud) "云端 · ${chatConfig.model}" else "预览 · 本地演示"`，过长截断，点击 `onOpenSettings`）+「清空」文字按钮（materials：>=1 条或 pending/failed 时可用；点击弹确认）。
- 空态（messages 空 && pending==null && failed==null）：桌宠图（`PetHero`/`PetImage` 小尺寸）+「想聊点什么？」+ 三个快捷语「今天有点累」「陪我专注」「夸夸我」（点击直接 `scope.launch { vm.sendChat(chip) }`）；`chatConfig.useCloud && !chatConfig.configured` 时加引导文案 +「去设置」按钮；预览模式可给一行小提示。
- 消息区：`messages`（user 右 / assistant 左）、`pending`（user 右侧气泡 + 左侧「输入中」气泡/三点动画）、`failed`（user 气泡 + 下方错误行「发送失败：${reason}」+「重试」按钮，点 `scope.launch { vm.retryChat() }`）、`chatNotice`（提示条 +「去设置」+ 关闭 ✕，调 `vm.dismissChatNotice()`）。无时间戳；新消息/输入中自动滚到底；长文本换行，气泡 `fillMaxWidth(0.78f)` 左右对齐；主题配色（四主题共用结构；建议：用户=主题强调色底/反色字，栗子=主题气泡底+描边/深色字；quiet 用户黑底白字、栗子透明+细边；cassette 用户荧光绿底深字；moss 用户绿底白字、栗子米白；glass 半透明白）。
- 输入区：圆角输入框（placeholder「和栗子说点什么…」，≤500 字，`AppTextField`，IME Send）；右侧圆形纸飞机发送按钮（Canvas 画纸飞机或 `Icons` 不用第三方；主题强调色底/反色图标；`sending` 时显示「…」禁用；空输入禁用）；点击/IME 发送：`scope.launch { val t = input; if (vm.sendChat(t)) input = "" }`，**只有返回 true 才清输入**；快捷语同理。
- 清空确认弹层：`AppDialog(onPaper=true)` + `DialogTitle("清空对话记录？")` + `DialogBody("清空后聊天记录不可恢复；密钥与设置不受影响。")` +「确认清空」→ `scope.launch { vm.clearChat() }` /「取消」。
- 移除全部记忆相关内容（记忆按钮/弹层/记住命令提示）；`ChatScreen` 内不得引用 `MemoryItem`、`persona`、`chatMemories`、`chatRestore`、`chatError`、`chatBusy`、`consumeChat*`、`deleteMemory`。
- 键盘弹出时底部导航让位由 `FocusPetRoot` 负责；输入框贴键盘（`imePadding` 或根布局 `adjustResize`）。

### 5.2 `ui/FocusPetRoot.kt`（ui-chat-dev）
- `MainScaffold`：`val chatEntrySeen by vm.chatEntrySeen.collectAsStateWithLifecycle()`；`BottomNav(current, onSelect, showChatDot = !chatEntrySeen)`；`onSelect` 若选 "chat" → `vm.markChatEntrySeen()`。`BottomNav` 的「聊天」图标右上角画小圆点（约 7dp，`p.accent` 或主题强调色；`Box`+`offset`；仅 `showChatDot` 时显示）；其他导航样式不变。
- `DoneDialog`：去掉 `EncourageLines`「栗子说一句」与 `info.intent`「这轮做的」；副标题：`info.resumed`→「上一次专注已完成」、`info.levelUp`→「栗子又长大了一点」、否则「栗子跳起来了」；经验 +10 / 心情 +2；每 4 轮「该长休息了」提示保留；按钮「短休 ${settings.shortBreakMin} 分钟」/「长休 ${settings.longBreakMin} 分钟」/「先不休息」；`AppDialog(onDismiss = onNoBreak)`；其余保持。
- 不要引用 `EncourageLines`、`PetMood`、`info.intent`；`PetVisualRules.visualFor` 新字段（`.art/.bubble/.statusLabel/.condition/.activity`）。

### 5.3 `ui/settings/SettingsScreen.kt`（ui-pages-dev）
- 分组顺序：**时长 → 提醒 → 桌面宠物 → 界面风格 → AI 聊天 → 数据 → 关于**。
- 时长 / 提醒 / 数据（导出/导入/清除/示例）逻辑保留；文案把「聊天模型」改「AI 聊天」、「悬浮桌宠」改「桌面宠物」；清除弹窗文案：清记录与宠物，保留设置 / 聊天记录 / 聊天配置 / 密钥；备份说明：不含聊天记录、聊天配置与密钥。
- 桌面宠物：`ToggleRow("显示在桌面", …)`，未授权时「去授权悬浮窗」+ 引导；逻辑同现有（`overlayEnabled`、`canOverlay`、`ACTION_MANAGE_OVERLAY_PERMISSION`、ON_RESUME 刷新、`vm.setOverlayEnabled`）。
- 界面风格：原「外观」四主题行，标题改「界面风格」。
- AI 聊天（按 6.6）：
  - `val chatConfig by vm.chatConfig.collectAsStateWithLifecycle()`；`chatTesting` / `chatFeedback`；本地 `keyInput/endpointInput/modelInput` 从 `chatConfig` 同步（保留现有同步套路）。
  - `ToggleRow("使用云端接口", "开启：云端模型回复；关闭：预览模式（本地演示回复，不联网）", chatConfig.useCloud) { vm.setUseCloud(it); vm.clearChatFeedback() }`
  - API 密钥（AppTextField 密码/明文 + 显示/隐藏；`enabled = chatConfig.useCloud`；占位 `sk-…`）；接口地址（`enabled = chatConfig.useCloud`，默认 `https://api.deepseek.com/chat/completions`）；模型名（`enabled = chatConfig.useCloud`，默认 `deepseek-chat`）。
  - 按钮：**保存密钥**（主，`enabled = chatConfig.useCloud && !chatTesting`；校验：`PersonaRules.validateKey`、`PersonaRules.normalizeEndpoint`（失败本地提示）；`vm.saveChatConfig(...)` 成功 → toast「已保存密钥（仅本机）」）、**测试连接**（次，`enabled = !chatTesting`；校验后 `vm.testChat(key, endpoint, model)`）、**清除密钥**（危险；`enabled = chatConfig.configured || keyInput.isNotEmpty()`；清空输入 + `vm.clearChatKey()` + toast「已清除本机保存的密钥」）。
  - 状态行：预览 →「预览模式 · 不保存密钥」；云端+已配置 →「已配置 · 云端模式（${PersonaRules.maskKey(chatConfig.apiKey)}）」；云端+未配置 →「未配置密钥 · 云端模式」。
  - 反馈：本地错误（`chatLocalError`）或 `chatFeedback`（ok 绿色 `Color(0xFF3F7D55)` / 错 `p.dangerText`）。
  - 说明：「密钥只存在本机，不随备份导出、不上传；只有聊天和「测试连接」会请求这个地址。预览模式不联网、不保存密钥。」+ 公共设备提示。
- 关于：`专注小宠 v3.2 · 把番茄钟的专注时长，变成一只校园桌宠的成长。` / `专注、记录与桌面宠物不依赖网络；聊天需配置云端接口，数据只存在本机。` / `Android 原生版：Kotlin + Jetpack Compose + Room + DataStore。聊天记录与密钥单独保存在本机，不写入数据库、不进备份；无账号、无埋点。` / 隐私说明。
- 不要引用 `persona`、`savePersona`、`testPersona`、`clearPersona`、`personaFeedback`、`personaTesting`、`PersonaConfig`。

### 5.4 `ui/timer/FocusScreen.kt`（ui-pages-dev）
- 去掉「这轮 要做什么」输入与 `intent` 状态、`activeIntent` 展示；`vm.startFocus(intent)` → `vm.startFocus()`。
- 桌宠下方：气泡（`visual.bubble`）→ 状态行（小圆点 + `visual.statusLabel`，如「正常 · 待机」）→ 模式小标签（专注 / 短休 / 长休）→ 倒计时；`visual = PetVisualRules.visualFor(settings.theme, timer, pet, today)`；其余（模式 tabs、按钮、暂停/放弃确认、权限请求、提示文案）保留。

### 5.5 `ui/stats/StatsScreen.kt`（ui-pages-dev）
- 栗子状态：`condition = GrowthRules.conditionOf(pet, today)`、`activity = PetVisualRules.activityOf(timer)`、`statusLabel = PetVisualRules.statusLabel(condition, activity)`；徽标显示 `statusLabel`（如「正常 · 待机」）；心情/经验条保留。
- 删除 `session.intent` 引用（记录详情不再显示「这轮做的」）；其余保留。

## 6. 测试契约（tests-dev，`app/src/test/java/com/focuspet/domain/`）

目标：10 个文件、≥100 用例，全部离线 JVM，不依赖 Android。
- `TimerEngineTest`（改）：去掉 intent 相关；其余覆盖保留（约 11–12）。
- `GrowthRulesTest`（改）：去掉 `isWilted`；新增 `conditionOf`：初始→NORMAL；mood 80→ENERGETIC；mood 79→NORMAL；mood 39→TIRED；mood 40→NORMAL（或按 exp 优先判定）；exp>0 且 3 天未打卡→HUNGRY；exp>0 且 2 天未打卡→不 HUNGRY；exp==0 且很久没打卡→不 HUNGRY；HUNGRY 优先于 TIRED；保留经验/等级/心情/连续/effectiveStreak 全部（约 15–17）。
- `PetVisualRulesTest`（改）：`activityOf`（专注/暂停/休息/开心/待机；计时优先于 celebrating）；`statusLabel`（"正常 · 待机"、"正常 · 开心"、"充满活力 · 专注中" 等）；`bubble`（专注/休息/开心/饥饿/疲惫/活力/正常）；`artFor`（cassette：休息→PIXEL_OUTDOOR、疲惫/饥饿→PIXEL_EVENING、其余→PIXEL_UNIFORM；quiet：休息→OUTDOOR、疲惫/饥饿→EVENING；moss/glass：休息→OUTDOOR 否则 UNIFORM）；`visualFor` 组合（约 12–14）。
- `BackupCodecTest`（改）：`FocusSession` 无 intent；v2 往返（roundCount/theme/onboardingDone/sessions 顺序）；v1 缺字段默认；旧 v2 里的 `intent` 字段被忽略不报错；13 类非法输入照旧（约 10–12）。
- `ChatLogicTest`（重写）：`buildSystemPrompt` 含「你是『栗子』」/「栗子形态：」/「当前活动：」/「等级：Lv.」/「今日完成：」/「今天：」，**不含**「长期记忆」；`cleanHistory`（≤12 条、≤3000 字、至少 1 条）；`buildApiMessages`（system 第一 + 角色映射 + 截断）；`normalizeUserText`（trim、≤500）；`truncateReply`；`friendlyError` 全映射（401/403/402/404/429/HTTP 500/TIMEOUT_20/TIMEOUT_15/NETWORK/FORMAT/NO_KEY/空/未知）；`testMessages`（2 条、含 ping）；`MISSING_KEY_MESSAGE` 含「AI 聊天」（约 18–22）。
- `DemoRepliesTest`（新）：累/专注（focusMin=45 时文案含「45 分钟」）/夸/焦虑/你好/默认轮换（turn 0/1/2/3 → 第 1/2/3/1 句）/空输入/优先级（「今天有点累，陪我聊两句」→ 累；「陪我专注」→ 专注；「夸夸我」→ 夸）/focusMin 越界（0/999）仍合法（约 9–10）。
- `ChatStoreCodecTest`（新）：encode→decode 往返（id/role/text/ts）；encode 含 `"version": 1`；decode 空串→空；坏 JSON→IllegalArgumentException；版本≠1→异常；未知字段忽略；无效 role / 空 text 被 sanitize 过滤；trim 200 保留最新；sanitize 排序 & id 重建；decode 后 id 递增（约 9–11）。
- `PersonaRulesTest`（保持 12，仅确认不引用 PersonaConfig）。
- `StatsCalculatorTest` / `DateTextTest`（保持；若 `FocusSession` 构造用了 intent 则去掉）。

合计约 100–110。**不要为了让测试过而改 main 源码**（main 由 lead 改）；发现接口与契约不符或 bug，先按契约写测试，把失败清单报给 lead。

## 7. 完成标准（验收参照架构 12.3 / 14.4）

- 编译：`gradle --no-daemon :app:assembleDebug` 通过；单测全绿；
- 行为：A1–A15（lead 负责模拟器/真机验收）；`versionName 3.2.0`、关于 v3.2、APK `FocusPet-3.2.0-debug.apk`。
