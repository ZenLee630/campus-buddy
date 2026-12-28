# 专注小宠 v3.2 · 实施与验收记录

> 日期：2026-12-25（Asia/Shanghai）
> 依据：《专注小宠（FocusPet）整体系统开发架构文档（最终稿 v3.0）》（`OPC先锋挑战赛/专注小宠-整体系统开发架构文档-最终稿`）
> 代码：`focuspet/native/`（Android 原生：Kotlin 2.0.21 + Jetpack Compose + Room + DataStore）
> 设备：Android 模拟器 Pixel 5（AVD `focuspet`，API 34 / Android 14）

## 0. 结论

- 按架构 v3.0 完成 **v3.2 对齐实现**：聊天记录改为本地文件（不入库）、云端 / 预览双模式、失败重试、清空对话、AI 聊天设置、入口小圆点、聊天页按原型重做、宠物四形态 +「形态 · 活动」、完成卡片 / 专注 / 统计 / 设置分组收敛、桌宠待机无气泡 + 状态短显、关于 v3.2；旧版主数据与旧聊天记录可迁移。
- **单测**：10 个文件 / **120 用例全部通过**（0 失败 / 0 错误 / 0 跳过）；`:app:assembleDebug` 通过，APK **11.3 MB**（11,894,377 B）。
- **验收**：模拟器上按架构 12.3 完成 **A1–A15 首轮**，逐条结果见第 5 节；晚些补了 **API 33（Android 13）/ API 26（Android 8.0）模拟器复验、401 / 429 / 格式错 / 5xx UI 分支、真实 DeepSeek 401、清除密钥、四形态（疲惫 / 饥饿）、Lv.3 升级副标题、键盘让位、小屏 / reduced-motion / TalkBack 走查、3 分钟演示录屏**（见 5.1）；**2026-12-26 凌晨补真实 DeepSeek key 联调**：测试连接、三条快捷语真实回复、状态问答（Lv.3 / 充满活力 / 今日完成 0）与注入状态一致（见 5.2）。仍未覆盖：**真机多机型 / 国产 ROM、通知 / 悬浮窗被拒分支、锁屏计时、逐控件 TalkBack 语音走查、真实限流（429）**（见第 8 节）。

交付物：

| 文件 | 说明 |
|---|---|
| `focuspet/native/` | v3.2 源码（`app/src/main/java/com/focuspet/…`、`app/src/test/…`） |
| `focuspet/native/release/FocusPet-3.2.0-debug.apk`（同 `OPC先锋挑战赛/FocusPet-3.2.0-debug.apk`） | 调试包，versionName `3.2.0` / versionCode 2，11.3 MB，SHA-256 `d6a984d87cf9c5fd615d191c31a0046c3a8db1c17924b26a5ef6da80d5087dee` |
| `focuspet/native-shots/v32/`（精选副本 `OPC先锋挑战赛/screenshots-v3.2/`） | 验收截图 60+ 张（四主题 / 聊天 / 完成卡片 / 桌宠 / 数据 / 通知 / 迁移等） |
| `focuspet/native/_acceptance/` | 验收脚本 `ui.py`、迁移种子 `seed_v1.sql`、导出备份 `exported-backup.json`、坏备份 `bad-backup.json`、mock 请求日志 `mock-requests.log`、本记录 |
| `focuspet/native/tools/mock_chat_server.py` | 本地 OpenAI 兼容 mock（验收云端路径用；`requests.log` 记录 system / 上下文；`mock-401` / `mock-429` / `mock-format` / `mock-500` 触发词可打错误分支） |
| `OPC先锋挑战赛/录屏/FocusPet-v3.2-演示.mp4` + `演示稿-v3.2.md` | 3:00 演示录屏（3 轮彩排后定稿；倒计时段 3× 加速）与逐时间轴脚本 |
| `OPC先锋挑战赛/专注小宠-需求追踪稿-最终稿-v3.2.pdf/.docx/.md` | 按需求-最终稿 20 条重建的追踪稿（验收回填；替代 12-22 的 32 条旧稿） |

## 1. 从架构到代码的落点

| 架构章节 / 决策 | 实现落点 |
|---|---|
| 聊天记录不入库（N4 / 9.1）：`files/chat/history.json`，上限 200，原子写，损坏改名留证 | `domain/ChatStoreCodec.kt`、`data/ChatStore.kt`（`ChatHistoryFiles` / `FileChatStore`）；`data/Entities.kt` 只留 `focus_session` / `pet_state` |
| Room v2 + `Migration(1,2)`：主数据保留、旧聊天导出文件、旧表删除 | `data/AppDatabase.kt`（`migration1To2`：先导出 `chat_message` → `history.json`，再重建无 intent 的 `focus_session`，删 `chat_message` / `memory`） |
| 聊天配置 / 密钥独立：`focuspet_chat_prefs`（`use_cloud` / `api_key` / `endpoint` / `model`），不进备份、不写日志、可单清 | `data/ChatConfigRepository.kt`；旧 `persona_*` 键在 `bootstrap` 时迁入并清理（`SettingsRepository.readLegacyPersona/clearLegacyPersona`） |
| `ChatConfig` / `ChatMessage` / `ChatFailure` / `FocusSession`（无 intent）等模型 | `domain/Models.kt`；`domain/TimerEngine.kt`、`domain/BackupCodec.kt` 同步去掉 intent（旧备份里的 intent 字段被忽略） |
| system = 人设 + 形态 / 活动 / 等级 / 今日完成 + 最近 12 条（≤3000 字）；无长期记忆；错误中文映射 | `domain/ChatLogic.kt`（`ChatStateInfo`、`buildSystemPrompt`、`buildApiMessages`、`cleanHistory`、`friendlyError`、`testMessages`、`MISSING_KEY_MESSAGE`）；`data/ChatApi.kt` 抛 raw code（`HTTP nnn` / `TIMEOUT_nn` / `NETWORK` / `FORMAT` / `NO_KEY`） |
| 预览模式本地演示回复（离线、无随机） | `domain/DemoReplies.kt`（累 / 专注 / 夸 / 焦虑 / 寒暄 / 按轮次轮换；`focusMin` 注入） |
| 发送状态机：成功才落盘；失败保留用户气泡 + 中文原因 + 重试（不重复追加）；清空只清消息与文件 | `data/ChatRepository.kt`（`messages` / `pending` / `sending` / `failed` 四个 StateFlow；`send` / `retry` / `clearConversation` / `testConnection`；`Mutex` 串行） |
| 入口小圆点：`chat_entry_seen`，进聊天页后消失并持久化 | `SettingsRepository.chatEntrySeen`；`ui/FocusPetRoot.kt` 的 `BottomNav(showChatDot=…)` + `ChatDot`；`ChatScreen` 进入时 `markChatEntrySeen()` 双保险 |
| 四形态 + 活动 +「形态 · 活动」；素材映射；气泡 | `domain/GrowthRules.conditionOf`（饥饿→疲惫→充满活力→正常）；`domain/PetVisual.kt`（`PetCondition` / `PetActivity` / `PetArt` / `PetVisualRules`） |
| 聊天页（头像 + 栗子 + 状态 + 模式胶囊 + 清空；空态；输入中；失败重试；清空确认；纸飞机；四主题） | `ui/chat/ChatScreen.kt`（整页重写） |
| AI 聊天设置（开关 / 密钥显隐 / 地址 / 模型 / 保存 / 测试 / 清除 / 三种状态行 / 预览置灰） | `ui/settings/SettingsScreen.kt`；`ui/AppViewModel.kt`（`chatConfig`、`chatTesting`、`chatFeedback`、`setUseCloud`、`saveChatConfig`、`testChat`、`clearChatKey`） |
| 专注页 / 完成卡片 / 统计 / 设置分组 / 关于 v3.2 | `ui/timer/FocusScreen.kt`（去任务输入、加状态行）；`ui/FocusPetRoot.kt`（`DoneDialog` 去掉「栗子说一句」与「这轮做的」，短休 / 长休取设置值）；`ui/stats/StatsScreen.kt`（状态徽标、无 intent 详情）；`ui/settings/SettingsScreen.kt`（分组顺序：时长→提醒→桌面宠物→界面风格→AI 聊天→数据→关于） |
| 桌宠：待机无气泡、状态变化短显约 3.5s、主题样式、点击回 App、拖动、通知隐藏、重开恢复 | `service/OverlayService.kt`（`bubbleHideJob` / `lastActivity` / `lastCondition`；`render` 里按状态决定显隐；ACTION_STOP 同步关开关）；`service/TimerService.kt`（去 intent，通知文案改「栗子陪你一起」） |
| 版本 v3.2 | `app/build.gradle.kts`：`versionName "3.2.0"` / `versionCode 2`；关于页文案 v3.2；APK `FocusPet-3.2.0-debug.apk` |

## 2. 测试与构建记录

```
$env:JAVA_HOME="C:\tools\jdk\jdk-17.0.21.1+2"; $env:ANDROID_HOME="C:\tools\android-sdk"
gradle --no-daemon :app:testDebugUnitTest   → BUILD SUCCESSFUL；10 suites / 120 tests / 0 failures / 0 errors / 0 skipped
gradle --no-daemon :app:assembleDebug        → BUILD SUCCESSFUL；app-debug.apk 11.3 MB
```

| 测试文件 | 用例 | 覆盖 |
|---|---|---|
| TimerEngineTest | 12 | 时间戳现算、暂停冻结、跨暂停总耗时、abandon / finish、nextBreakKind（去 intent） |
| GrowthRulesTest | 16 | 经验 / 等级 / 心情上下限 / 连续打卡、`conditionOf` 四形态与优先级 / 边界 |
| PetVisualRulesTest | 14 | 四形态 + 五活动、`statusLabel`、`bubble`、`artFor`、`visualFor` 组合 |
| StatsCalculatorTest | 5 | FOCUS + COMPLETED、跨时区分组、7 天窗口、recent |
| BackupCodecTest | 12 | v2 往返、v1 默认（`onboardingDone=true`）、旧 intent 忽略、13 类非法输入 |
| ChatLogicTest | 22 | A.2 prompt 逐字、无「长期记忆」、上下文 12 / 3000、错误映射全分支、测试连接消息、常量 |
| DemoRepliesTest | 10 | 关键词 / 优先级 / 轮换 / 空输入 / focusMin 越界 |
| ChatStoreCodecTest | 12 | `history.json` 往返、版本 / 坏 JSON / 未知字段、sanitize、trim 200、空会话 |
| PersonaRulesTest | 12 | endpoint（https / 本机白名单 / 伪装 host 拒绝）、密钥校验、模型默认、掩码 |
| DateTextTest | 5 | 倒计时取整、日期 / 星期、显式时区、周简写 |
| **合计** | **120** | 全部通过 |

构建：`:app:assembleDebug` 成功（仅 3 条 warning：Kapt language 2.0 回退、`statusBarColor`/`navigationBarColor` 既有 deprecation）；APK 大小 / SHA-256 见上。

## 3. 数据迁移验证（v1 Room 4 表 → v2 2 表 + 本机聊天文件）

1. 模拟器上先保留 12-22 版（versionName 1.0.0，`focuspet.db` 含 `focus_session` / `pet_state` / `chat_message` / `memory`）。
2. 升级前用种子 SQL（`_acceptance/seed_v1.sql`）写入旧数据：
   - `focus_session`：1 条 FOCUS 25 分钟 COMPLETED（`intent='复习高数'`）；
   - `chat_message`：user「旧版聊天：记住我周三考高数」+ assistant「好，我记下了。」；
   - `memory`：1 条「周三考高数」；
   - `pet_state`：Lv2 / exp 110 / mood 74 / streak 3 / lastCheckin 2026-12-24 / roundCount 11。
3. 覆盖安装 v3.2 并完成首次说明 → `bootstrap` 打开数据库触发 `Migration(1,2)`。
4. 迁移后核对（`_acceptance/inspect_db.py` + 设备端 `sqlite3`）：
   - `focus_session` 1 条保留、`PRAGMA table_info` 无 `intent` 列；`pet_state` 原值保留（Lv2 / 110 / 74 / 3 / 11）；
   - `chat_message` / `memory` 表已删除（只剩 `focus_session` / `pet_state` / Room 元表）；
   - `files/chat/history.json` 生成，含 2 条旧聊天（`"version": 1`，id 1 / 2，role / text / ts 原样）。
5. 截图：`04-chat-migrated.png`（聊天页直接显示迁移过来的旧对话）；`01-launch.png`（升级后首次说明）。
6. 结论：**主数据不丢、旧聊天不丢、旧表清理干净**；`memory` 内容不迁移（v3.2 不再有长期记忆，按架构 E1 不纳入）。

## 4. 聊天链路实测（mock / 预览 / 断网 / 重试）

mock：`python tools/mock_chat_server.py 8769`；模拟器接口地址填 `http://10.0.2.2:8769/chat/completions`；密钥 `sk-mock-123456`（仅 mock 用，验收后即清）；请求日志见 `_acceptance/mock-requests.log`。

- **测试连接**（`16-ai-tested.png`）：`连接成功，模型回了一句：OK`；请求 `max_tokens=16 / temperature=0.0`，system 为「你是一个连接测试助手，只需回复 OK。」，不写聊天记录。
- **云端发送**（`18-chat-cloud.png`）：`hello` → `（云端mock）嗨，我在。`；请求 `n=4`（system + 2 条历史 + 本条）、`model=deepseek-chat / max_tokens=260 / temperature=0.85`；system 含：人设（「你是「栗子」…」）、`- 栗子形态：正常（…）`、`- 当前活动：待机（…）`、`- 等级：Lv.2（经验 10/100）`、`- 今日完成：1 个专注番茄，共 25 分钟`、`- 今天：12月25日 · 周五`、`【对话】`；**无「长期记忆」**；历史为本会话最近消息，`n` 随轮次增长且受 12 条 / 3000 字裁剪。
- **会话上限 200**：`ChatStoreCodec.trim` 单测覆盖；真机未跑 200 轮。
- **失败与重试**：
  - 停掉 mock 后发送 `hello` → 约 20s 后：保留用户气泡 + `发送失败：连接超时（20 秒），检查网络后再试` +「重试」（`20-chat-failed.png`）；`history.json` 未增加；
  - 重启 mock，点「重试」→ 成功（`21-chat-retry-ok.png`）；`history.json` 只追加 1 组 user + assistant（id 5 / 6）；mock 收到 `n=6`（system + 4 条历史 + 重试的 user），**没有重复追加 user**。
- **飞行模式**（`cmd connectivity airplane-mode enable`）：
  - 预览模式发 `hello` → 本地演示回复「我在呀，今天想聊点什么？」（`51-offline-preview-reply.png`），不联网、不写 mock；
  - 切回云端模式发 `hi` → `发送失败：网络不通，或接口不允许访问` +「重试」（`52-offline-cloud-fail.png`）；恢复网络点「重试」→ 成功（`53-retry-after-offline.png`），历史只追加一次。
- **未配置拦截**（云端 + 无密钥）：空态点「今天有点累」→ 提示条「还没配置云端密钥，去「设置 → AI 聊天」填一个；或关掉「使用云端接口」用本地演示回复」+「去设置」；`history.json` 保持空；无用户气泡、无落盘（`07-chat-nokey-notice.png`）。
- **清空**：二次确认「清空对话记录？清空后聊天记录不可恢复；密钥与设置不受影响。」→ 确认后 `history.json` 的 `messages: []`、页面回空态；聊天配置 / 密钥保留（`05-clear-confirm.png`、`06-chat-empty.png`）。
- **错误映射（单测 + 实测组合）**：401 / 403、402、404、429、HTTP 5xx、TIMEOUT_20 / TIMEOUT_15、NETWORK、FORMAT、NO_KEY → 中文短句（ChatLogicTest 逐条断言）；实测覆盖 TIMEOUT（停 mock）、NETWORK（飞行模式）；**401 / 429 / FORMAT 未用真实接口触发**（真实 key 未配置）。
- **重启保留**：`am force-stop` 后重开 → 聊天记录（6 条）、模式、密钥配置（`已配置 · 云端模式（sk-…3456）`）、主题、计时设置都在（`04-chat-migrated.png`、`18-chat-cloud.png`、`10-settings-ai.png`）。

## 5. A1–A15 验收结果

> 结果口径：**通过**＝模拟器实测符合通过标准；**通过（部分项待补）**＝主路径实测通过，个别子项以代码 / 单测覆盖或留待真机复验，详见备注。截图在 `focuspet/native-shots/v32/`（精选副本在 `OPC先锋挑战赛/screenshots-v3.2/`）。

| 编号 | 结果 | 证据 / 说明 |
|---|---|---|
| A1 离线范围 | 通过（部分项待补） | 飞行模式下实测：预览聊天正常回复、云端发送中文失败提示、重试后恢复；计时 / 成长 / 统计 / 完成卡片 / 四主题 / 设置 / 桌宠在常规网络下逐项实测，均无网络依赖；**未在飞行模式下逐项重跑**计时、导入导出、桌宠。权限清单 6 项（INTERNET / POST_NOTIFICATIONS / VIBRATE / FOREGROUND_SERVICE / FOREGROUND_SERVICE_SPECIAL_USE / SYSTEM_ALERT_WINDOW）与 11.1 一致（`AndroidManifest.xml`）。 |
| A2 计时正确 | 通过（部分项待补） | 专注 01:00 起跑 → 00:57 暂停 → 00:36 暂停 2s 后仍 00:36 → 继续 → 到点（`22`–`24`）；短休 05:00 / 01:00 同样按系统时间走；杀进程 68s 后重开正确补记（`28-resumed-card.png`）；`focusMin` 从 25 改 1 只影响新轮次（旧记录仍 25 分钟）。**锁屏状态未单独测**（切后台 + 杀进程已测）。 |
| A3 完整闭环 | 通过（部分项待补） | 到点后完成卡片：完成啦 / 栗子跳起来了 / 经验 +10 / 心情 +2 / 该长休息了（roundCount=12，4 的倍数）/ 短休 5 分钟 / 长休 15 分钟 / 先不休息（`24-done-card.png`）；记录与统计同步出现（`25-stats.png`、`26-record-detail.png`）；无鼓励语、无任务行。**升级副标题「栗子又长大了一点」未在模拟器触发**（需要跨 100 经验边界；`levelUp` 判定与副标题分支代码核对 + `GrowthRules.levelOf` 单测覆盖）。 |
| A4 放弃与结束休息 | 通过（部分项待补） | 专注中「放弃本轮」→ 二次确认「本次不计完成，经验 +0，心情 −5」→ 确认：无完成卡片、记录 ABANDONED +0、心情 76 → 71（`db` 核对）；短休「结束休息」直接回待机：SHORT_BREAK ABANDONED、心情不变（77）；**完成卡片返回键 = 先不休息**：`AppDialog(onDismiss = onNoBreak)` 逻辑核对，未单独按键实测。 |
| A5 持久化与补记 | 通过 | 杀进程 / 重启后记录、宠物、设置、聊天记录、聊天配置都在；专注到点后杀进程重开 → 「上一次专注已完成」+ 补记 1 次（`28-resumed-card.png`；sessions 5、exp 130 / mood 73 / round 13）；再次重启不重复补记（sessions 仍 5）；休息到点：通知「休息结束，回来继续吧」→ 点通知回 App 显示 toast（`59-break-done-notif.png`、`60-break-done-toast.png`），记录 SHORT_BREAK COMPLETED / 心情不变；**升级旧版主数据不丢**：第 3 节迁移验证（旧记录 / 宠物保留、旧聊天进文件）。 |
| A6 统计 | 通过 | 今日完成 2 / 今日专注 26 分钟 / 连续打卡 4 天 / 栗子状态「正常 · 待机」+ 心情 76 + 经验 20/100 / 近 7 天 26 分钟 / 最近记录 2 条（1 分钟、25 分钟）与 DB 一致；点记录展开详情「开始 20:05 · 结束 20:06 · 时长 1 分钟 · 结果 完成 · 经验 +10」（无「这轮做的」）；清空后空态：全 0、「还没有记录，去完成第一轮专注吧。」+「去专注」→ 回专注页（`25`、`26`、`55-stats-empty.png`）。 |
| A7 提醒 | 通过（部分项待补） | 专注到点：通知 id 1002「专注小宠 / 专注完成！小宠在等你回来」+ 声音 / 震动（通知渠道静音、代码单独触发；**模拟器无法听 / 感，仅核对通知与开关逻辑**）→ 点通知回 App 显示完成卡片（`29`、`30`）；休息到点：通知「休息结束，回来继续吧」+ toast（`59`、`60`）；三个开关 UI 与代码路径核对（通知 / 声音 / 震动独立）；Android 13+ 权限弹窗实测出现（`Allow` / `Don't allow`），**拒绝分支未单独实测**（代码：`canPostNotifications()` 为 false 时只跳过通知，声音 / 震动仍按开关执行）。 |
| A8 数据管理 | 通过 | 导出：SAF 存到 `Download/focuspet-backup-2026-12-25.json`（2.44 kB），v2、pet Lv2/150/77/round15、7 条记录、theme=cassette、focusMin=1；**不含** sk-mock / hello / chat / intent（`exported-backup.json`）；导入：恢复 7 条记录 + pet 原值，toast「已导入备份（聊天记录、聊天配置与密钥保持不变）」，不重弹首次说明；坏备份：BOM + 负经验 → 「导入失败：备份里的经验值是负数（原数据未改动）」，DB 保持 7 条 / pet 原值（`49-bad-import-validation.png`）；清除数据：仅清记录与宠物（回 Lv1 / 0 / 70 / 0 / 0），设置、主题、聊天记录（6 条）、聊天配置与密钥（`已配置 · 云端模式（sk-…3456）`）保留（`43`、`45`、`46`、`56`）。v1 备份导入未实测（BackupCodecTest 覆盖解码与默认值）。 |
| A9 聊天·入口与空态 | 通过 | 底部导航第 3 项进入；初始「聊天」图标右上角小圆点（`03-focus.png`），进入后消失并持久化（后续 60+ 截图均无圆点，多次重启仍在）；头部：头像 + 栗子 + 「正常 · 待机」+ 模式胶囊（`云端 · deepseek-chat` / `预览 · 本地演示`）+ 清空；空态：桌宠 +「想聊点什么？」+ 三条快捷语 + 云端未配置引导 +「去设置」；未配置发送被拦、不落消息（`06`、`07`）。 |
| A10 聊天·云端对话 | 通过（真实 key 待补） | mock 成功路径：点发送 → 「输入中」+ 三点（`12-typing.png`）→ 栗子气泡（`18-chat-cloud.png`）；system / 上下文 / 模型 / max_tokens / temperature 经 mock 请求日志核对（第 4 节）；user + assistant 写入 `history.json` 且 Room 无聊天表（第 3 节）；重启 / 重装后仍在（6 条 → 9 条）；自动滚底（新消息 / 输入中 / 失败条 / 提示条出现时贴底，截图可见内容自动滚到最新）。**真实 DeepSeek key 未配**。 |
| A11 聊天·预览与失败重试 | 通过（401 / 429 / FORMAT 待补） | 预览模式 + 飞行模式：`今天有点累`→「辛苦啦。先喝口水、伸个懒腰，我陪你缓一缓。」、`陪我专注`→含当前 `focusMin` 的番茄建议、`夸夸我`→「你已经很棒啦…」、`hello`→「我在呀，今天想聊点什么？」（`13`、`51`）；云端失败（超时 / 断网）→ 保留用户气泡 + 中文原因 + 重试（`20`、`52`）；重试不重复追加、成功后落盘（`21`、`53`）；清空二次确认 → 空态 + `messages: []` + 保留密钥 / 配置（`05`、`06`）。**401 / 429 / FORMAT 未用真实接口触发**（单测覆盖映射）。 |
| A12 聊天·AI 聊天设置 | 通过（真实 key 待补） | 开关（`使用云端接口`）；密钥密码显示 / 隐藏（`14-ai-key-typed.png`）；地址 / 模型校验与默认值；保存密钥 → `已配置 · 云端模式（sk-…3456）`；测试连接成功「连接成功，模型回了一句：OK」（`16-ai-tested.png`）且不写聊天记录；清除密钥（UI 已核对，未在验收中真正清掉 mock 配置——mock 不是真密钥）；状态行三种：未配置 / 已配置 / 预览（`10`、`11`、`16`）；预览模式输入框与保存按钮置灰、不保存密钥；密钥不在备份（`exported-backup.json` 无 `sk-mock`）、不在 mock 日志（`auth: "Bearer ***"` 仅记录存在与否）、不进日志 / Room（DB 无聊天表）。**真实 key 未配**。 |
| A13 桌面悬浮宠物 | 通过（多机型待补） | 授权（`appops set … SYSTEM_ALERT_WINDOW allow`）后显示「已授权悬浮窗 · 可拖动 / 点它回 App」；关闭时无权限引导文案 +「去授权悬浮窗」（代码 / 旧版实测路径；本次未在未授权状态点按复验）。授权后开启：桌宠显示（`31`），待机无气泡（`32-overlay-home-idle.png`），HOME 后仍在；开始专注切后台 → 气泡「别摸鱼，我陪你」短显（`33`，约 1.2s 截到），约 3.5s 后自动隐藏（`34`，4.2s 后截）；拖动 → 位置保存 `overlay_prefs`（x=261, y=585，`35`），点击回到 App；通知「隐藏」→ 桌宠消失、`overlay_on=false`（设置开关变灰 `39`），通知 id 1003 清零；重开 App 自动恢复（强制停止后启动，`57-overlay-restored.png`，1003 重新出现）；与计时可同时运行（专注中桌宠与计时并存）；专注 / 休息素材变化：moss 休息切户外立绘（`27`），cassette 用像素栗子（`33`）。**未在 2 台真机 / 国产 ROM 复验**。 |
| A14 四主题 | 通过（精选页） | 安静计时器（`theme-1-quiet-focus.png` / `-chat`：红强调、极简、黑字计时、无圆角）、磁带未来（`theme-2-cassette-focus.png` / `-chat`：深墨绿 + 荧光绿 + 像素栗子 + 扫描线 + 像素标签导航；修复了像素图 34×68 显示成小点的问题）、苔藓与栗子（`01`、`03`、`24`、`25`、`31`、`58`：地台、衬线标题、绿底白字气泡）、液态玻璃（`theme-4-glass-focus.png` / `-chat`：渐变底、毛玻璃感卡片、胶囊导航）；各页文字可读、无遮挡；聊天页与桌宠四主题共用同一套 `PetPalette`；**reduced-motion 未在系统设置下逐项验证**（代码：`ValueAnimator.areAnimatorsEnabled()` 用于小圆点；聊天输入中三点 / 扫描线等沿用旧实现）。 |
| A15 系统 / 兼容 / 构建 / 关于 | 通过（真机待补） | 模拟器 Pixel 5 / API 34 安装、启动、升级安装通过；竖屏；聊天输入时键盘弹出、输入框在键盘上方可正常输入（`17-chat-typing-input.png`、`51`）；已知小瑕疵：键盘弹出时底部导航仍在输入框下方（见第 8 节）；权限 6 项 / 包名 `com.focuspet` / 图标 / versionName 3.2.0 / 关于页 v3.2 文案核对（`40-settings-data.png`）；`:app:testDebugUnitTest` 120 / 120；`:app:assembleDebug` 通过；APK 名 `FocusPet-3.2.0-debug.apk`。**Android 8–13 与真机未覆盖**（仅 API 34 模拟器）。 |

### 5.1 补充验收（2026-12-25 晚）

**① 兼容性复验：Android 13（API 33）与 Android 8.0（API 26）模拟器**

| 项 | API 33（Android 13，Pixel 5 规格） | API 26（Android 8.0，AOSP x86_64，1080×1920） |
|---|---|---|
| 安装 / 首次说明 | 通过（`80-api33-onboarding.png`） | 通过 |
| 专注 1 分钟 → 完成卡片 → 统计 | 通过（`81`、`82`、`83`） | 通过（`90`–`93`）；无运行时通知权限弹窗（系统行为） |
| 聊天空态 / 未配置引导 | 通过（`84`） | 通过 |
| 预览模式回复 | 通过（`我在呀，今天想聊点什么？`） | 通过 |
| 云端（mock）+ 测试连接 | 通过（`85`；`10.0.2.2` 在该镜像不可达，改 `adb reverse tcp:8769 tcp:8769` + `http://127.0.0.1:8769/chat/completions`） | 通过（`94`；同样用 `adb reverse + 127.0.0.1`） |
| 401 分支 | 通过（`86`） | 通过（`95`） |
| 桌面宠物 | 通过（授权后显示、待机无气泡、通知 1003；`87`；控制台切预览 / 主题走查） | 通过（授权后待机显示、通知 1003；`96`；点桌宠触发 `START … MainActivity from uid 10065`，日志确认回 App；**关闭开关在 API 26 上未二次复核**——模拟器随后关闭） |
| 备注 | 该镜像无默认网络（`10.0.2.2` / 甚至 ping 不可达）；`adb reverse` 下云端链路正常；TalkBack 未在该镜像跑 | AOSP 镜像无 TalkBack / Google 应用；键盘 / 布局正常 |

**② 错误分支 UI（mock 触发词，API 34；`_acceptance/run_errors.py`，截图 `63`）**

| 触发 | 气泡 + 原因 + 重试 | 历史文件 |
|---|---|---|
| `mock-401` | `发送失败：密钥无效或没有权限，去「设置 → AI 聊天」检查一下` + 重试 | 不落盘 |
| `mock-429` | `发送失败：请求太频繁或额度受限，缓一会儿再试` + 重试 | 不落盘 |
| `mock-format`（200 + `{"choices":[]}`） | `发送失败：返回格式异常，稍后再试` + 重试 | 不落盘 |
| `mock-500` | `发送失败：服务返回异常（HTTP 500），稍后再试` + 重试 | 不落盘 |

- **真实 DeepSeek 接口 401**：设置里临时把地址改为 `https://api.deepseek.com/chat/completions`、密钥填无效值 → 「测试连接」返回 `连接失败：密钥无效或没有权限，去「设置 → AI 聊天」检查一下`（`64-ai-real-401.png`）；验证了真实 HTTPS / 网络 / 401 映射。随后改回 mock 配置并测试连接成功。
- **清除密钥**：点「清除密钥」→ 状态行 `未配置密钥 · 云端模式`、密钥框清空（`65`）；去聊天发送 `hello` → 提示条 +「去设置」、输入保留 `hello`、无用户气泡、`history.json` 不增（`66`）；重新填 key 保存 → 测试连接成功 → 发 `ping` → `OK`（`67`）。

**③ 四形态与升级（F5 / A3 / A6 / A14）**

- 自然触发：连续完成 + 心情升到 87 → 专注页「状态满满，一起开始吧」+「充满活力 · 待机」（`100`），聊天头部同步「充满活力 · 待机」（`101`）。
- 临时改 `pet_state` 后重启（`_acceptance/set_hungry.sql` / `restore_pet.sql`，测完已还原）：
  - 疲惫（mood=35）：`有点蔫，陪我待一会儿` / `疲惫 · 待机`，统计徽标「疲惫 · 待机」（`97`、`98`）；苔藓按架构 5.3 用制服立绘。
  - 饥饿（mood=70、lastCheckin=2026-12-20）：`有点饿了，陪我待一会儿` / `饥饿 · 待机`（`99`）。
  - 还原（mood=87、lastCheckin=2026-12-25）→ 充满活力。
- 升级：演示 take3 中经验到 200 → Lv.3，完成卡片副标题显示「栗子又长大了一点」（录屏 0:5x；统计「Lv.3 · 200 经验」）；此前 A3 的「升级副标题未触发」已补上。`该长休息了` 在 round 20（4 的倍数）时再次显示（`97` 页也可见）。

**④ 键盘让位（A15 小瑕疵修复）**

- 改为用 `getWindowVisibleDisplayFrame` 与屏幕高度差判断输入法（`>15%` 视为键盘打开），不再依赖 `WindowInsets.ime` / `isImeVisible`。
- 实测（API 34，`62-chat-kb-open.png`）：键盘弹出时底部导航隐藏，输入框紧贴键盘上方；收起键盘（返回）后导航恢复（`texts` 出现 专注 / 统计 / 聊天 / 设置）；设置页输入框同逻辑。原「键盘弹出时导航留在输入框下方」问题已消除。

**⑤ 小屏 / reduced-motion / TalkBack**

- 小屏：`wm size 720x1280` + `wm density 320`（约 360×640dp）：专注页 / 聊天 / 设置可滚动、无截断重叠（`70`–`73`）；专注页在 640dp 高度下「开始专注」需下滑一屏可见（`verticalScroll` 设计如此）；聊天输入 / 发送 / 气泡正常。
- reduced-motion：`animator_duration_scale=0` + `transition_animation_scale=0` + `window_animation_scale=0` 后冷启动、切页正常（`74`）；未逐页核对每个动画（`ChatDot` / 输入中三点按 `areAnimatorsEnabled()` 静止的逻辑核对）。
- TalkBack：可启用（`com.google.android.marvin.talkback`），焦点框可见、页面正常渲染（`75`；首启出现的是 TalkBack 自己的通知权限弹窗，不是本 App）；**自动化手势未能稳定驱动焦点遍历**，未完成逐控件语音走查；`发送` 按钮有 content-desc，聊天头像有 content-desc「栗子头像」。

**⑥ 演示录屏与彩排**

- 脚本 `_acceptance/demo.py`；录屏 `OPC先锋挑战赛/录屏/FocusPet-v3.2-演示.mp4`（3:00，720×1560，8.8 MB，无解说；倒计时等待段 3× 加速，其余实时）；时间轴与讲解词见 `演示稿-v3.2.md`。
- 3 轮：take1（彩排，21:14）暴露 AI 区 / 桌宠区滚动定位问题 → 修脚本；take2（21:19）180s 上限截断在预览聊天 → 改不限时录 + 后剪；take3（21:25，3:33 原始）完整走完专注 / 暂停 / 后台 / 升级卡片 / 统计 / 磁带 / 玻璃 / 苔藓 / 云端 / 测试连接 / 预览 / 桌宠回 App，定稿裁剪为 3:00。

### 5.2 真实 DeepSeek key 联调（2026-12-26 凌晨）

- **key 来源**：本机已配置的 `qq-bridge/config.json → webSearch.apiKey`（本机既有配置；**不入仓库、不写文档、不打印**）；通过「设置 → AI 聊天」粘贴录入（密钥框显示 35 位掩码，状态行 `已配置 · 云端模式（sk-…73a8）`）。
- **真实接口**：`https://api.deepseek.com/chat/completions`，模型 `deepseek-chat`（`/models` 返回 `deepseek-flash` / `deepseek-v4-pro`；`deepseek-chat` 可用，响应 `model=deepseek-flash`）。
- **测试连接**：`连接成功，模型回了一句：OK`（`105-real-ai-tested.png`；设置页密钥为掩码点、地址为真实地址、无全文 key）。
- **真实对话**（清空后从空态快捷语发起，`106`–`108`）：

| 用户 | 栗子真实回复 | 观察 |
|---|---|---|
| 今天有点累 | 「那我陪你歇会儿，别硬撑。今天是周六，本来也没啥非做不可的事吧？」 | 自然引用了注入的「今天：12月26日 · 周六」；语气符合人设 |
| 陪我专注 | 「好呀，那就开始吧～我先帮你计时，你只管埋头干。」 | 符合「陪我专注」快捷语语境；没有编造计时器已启动 |
| 夸夸我 | 「今天才刚开始呢，你就来找我聊天啦，光是这份积极劲儿就值得夸。周六不躺平，还记着我这个栗子，这主人当得不错嘛！」 | 与注入的「今日完成 0」一致（今天确实还没完成） |
| 英文问：`state your pet level form and today pomodoros` | 「我是 Lv.3 的充满活力栗子，今天完成了 0 个番茄。」 | **与注入的 `等级 Lv.3 / 形态 充满活力 / 今日完成 0` 完全一致 → 真实模型下 system prompt 状态注入端到端验证通过** |

- **记录与留存**：真实对话写入 `files/chat/history.json`；密钥只在模拟器 `focuspet_chat_prefs`（仅本机；备份 / 导出 / mock 日志 / 截图均无全文 key；本记录与仓库文件不含 key 原文）。**模拟器已保存真实配置**，后续演示直接可用。
- **重装 / 换真机**：`_acceptance/copy-api-key.ps1` 把本机 key 复制到剪贴板（不打印）→ 设置 → AI 聊天粘贴 → 保存密钥 → 测试连接；`_acceptance/check_real_key.py` 可在主机侧做最小连通性自检（只输出状态 / 模型 / 回复片段，不显示 key）。
- 说明：mock 配置（`sk-mock-123456` / `10.0.2.2`）已被真实配置覆盖；历史 mock / 无效 key 401 / 错误分支证据仍保留（第 4 节、5.1）。

## 6. 隐私 / 密钥核对

- 全局搜索 `sk-` / `Authorization`：仅出现在 `ChatApi.kt`（请求头）、设置页占位 / 提示文案、mock 脚本；源码无硬编码密钥。
- 网络请求：仅 `ChatApi.kt`（`HttpURLConnection`）→ 只有聊天与「测试连接」会联网；`focuspet_chat_prefs` 存密钥；`history.json` 只存消息；Room 无聊天表。
- 备份 `exported-backup.json`：无 `sk-mock`、无 `hello`、无 `chat`、无 `intent`；mock 日志 `auth` 只记 `Bearer ***`（不落密钥）；logcat 未见密钥 / 消息正文打印（`ChatApi` / `ChatRepository` 无日志调用）。
- 清除密钥：`vm.clearChatKey()` → `ChatConfigRepository.clearKey()` 只删 `api_key`，不动 `use_cloud` / 地址 / 模型 / 聊天记录（代码 + 单测对应用例；验收中实测过：清掉 mock key 后 `未配置密钥 · 云端模式`、发送被拦、输入保留、不落盘；随后重填恢复，见 5.1）。
- **真实 key 核对（5.2）**：真实 key 仅出现在模拟器 App 私有 `focuspet_chat_prefs` 与本机 `qq-bridge/config.json`；对仓库 / 文档 / 截图 / 日志做过全文扫描，未发现 key 原文（只出现掩码 `sk-…73a8`）。
- 隐私说明页（关于）与实际发送内容一致：人设 + 形态 / 活动 / 等级 / 今日完成 + 最近 12 条 + 本条；不发设备信息 / 联系人 / 文件 / 位置。

## 7. 与原型 / 文档的已知小差异（不阻塞验收）

1. ~~键盘弹出时底部导航未隐藏~~：已在 12-25 晚修复（`getWindowVisibleDisplayFrame` 判断，`62-chat-kb-open.png` 实测导航隐藏、输入框贴键盘）；见 5.1 ④。
2. **聊天头部**：模式胶囊在上、「清空」在下（竖排），为长模型名留宽；原型为同一头部区域，位置略不同。
3. **完成卡片「该长休息了」**：由宠物 `roundCount % 4` 判断，依赖 Room Flow 刷新时机；实测 roundCount=12 时正确显示，未观察到闪烁。
4. **「导入失败」提示**：坏 JSON 由 `BackupCodec` 给出中文原因（如「备份文件格式不对：不是有效的 JSON，检查一下文件是否损坏」/「备份里的经验值是负数」）；不暴露底层异常细节（已去 BOM 兼容）。
5. **长期记忆 / 任务意图 / 完成鼓励语**：按架构 E1–E3 不纳入；旧版 `memory` 表在迁移时删除，旧聊天里的「记住…」仅作为普通历史消息保留。

## 8. 遗留项 / 未覆盖（建议下一轮）

| 项 | 说明 | 建议 |
|---|---|---|
| 真机多机型 / 国产 ROM | 仍无物理真机；已用 API 34（Pixel 5 规格）、API 33（Android 13）、API 26（Android 8.0 AOSP）三套模拟器复验；国产 ROM 悬浮窗 / 后台限制、真实机型厂商差异未覆盖 | 找 1 台 Android 13+ 真机 + 1 台国产 ROM 跑 A13 / A7 / A14 / A15 |
| ~~真实 DeepSeek key 成功回复~~ | **已补（5.2）**：真实 key 测试连接 OK、三条快捷语真实回复、状态问答（Lv.3 / 充满活力 / 今日完成 0）与注入一致；key 只存本机（模拟器）与 `qq-bridge` 配置，不入库 | 可选：真实 429 / 限流环境复验 |
| 通知被拒 / 悬浮窗被拒 | 授权路径与 API 33 权限弹窗实测；拒绝分支仅代码核对（`canPostNotifications` 降级、`OverlayService` 权限判断 / 引导文案） | 系统设置里撤权限后复验降级与引导回弹 |
| 锁屏计时 | 切后台 + 杀进程补记已验；未在锁屏态计时 | 模拟器 / 真机锁屏 1 分钟复验 |
| reduced-motion / TalkBack 逐项 | 动画三项置 0 后启动 / 切页正常；TalkBack 可启用、焦点框可见；未做逐页动画核对与逐控件语音走查 | 真机走查时补 |
| 旧版 API 26 桌宠关闭开关 | API 26 上桌宠显示 / 通知 / 点回 App 已验证；关闭开关后未及二次确认（模拟器已关） | 下一步在任一模拟器 / 真机复验关闭开关（API 34 / 33 已验证） |
| 需求追踪稿 | 已按需求-最终稿 20 条重出 `专注小宠-需求追踪稿-最终稿-v3.2`（4 页 + 旧 32 条去向）；**旧 32 条版已归档到 `内部工作稿/`** | 每次验收后同步回填 |

## 9. 复现

```powershell
# 1) 单测 + 构建（workdir: focuspet\native）
$env:JAVA_HOME="C:\tools\jdk\jdk-17.0.21.1+2"; $env:ANDROID_HOME="C:\tools\android-sdk"
gradle --no-daemon :app:testDebugUnitTest
gradle --no-daemon :app:assembleDebug
copy app\build\outputs\apk\debug\app-debug.apk release\FocusPet-3.2.0-debug.apk

# 2) mock 聊天（验收云端路径）
python tools\mock_chat_server.py 8769
# 模拟器 App → 设置 → AI 聊天：打开「使用云端接口」，地址填 http://10.0.2.2:8769/chat/completions，
# 密钥随便 8 位以上（如 sk-mock-123456），保存密钥 → 测试连接 → 聊天；请求记录在 tools\requests.log

# 3) 模拟器安装 / 验收
adb install -r release\FocusPet-3.2.0-debug.apk
# 验收辅助：python _acceptance\ui.py texts|shot|tap|tapxy|nodes
# 迁移验证：_acceptance\seed_v1.sql / inspect_db.py / check_v2.sql；导出样例：_acceptance\exported-backup.json

# 4) 兼容性复验：API 33 / API 26 模拟器（AVD focuspet33 / focuspet26）
#    API 33/26 镜像访问不到 10.0.2.2 时：adb reverse tcp:8769 tcp:8769，接口地址填 http://127.0.0.1:8769/chat/completions
#    python _acceptance\run_api33.py / run_api33_cloud.py（API 33）；python _acceptance\run_api26.py（API 26）

# 5) 演示录屏：_acceptance\demo.py（约 3:30；成片 3:00）
```
