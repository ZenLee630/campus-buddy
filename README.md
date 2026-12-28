# 专注小宠（FocusPet）Android 原生版 · v3.2

> 把番茄钟的专注时长，变成一只校园桌宠的成长。
> 按《整体系统开发架构文档（最终稿 v3.0）》实现的 Android 原生版：Kotlin 2.0.21 + Jetpack Compose（BOM 2024.10.01）+ Room 2.6.1 + DataStore 1.1.1；minSdk 26 / targetSdk 34 / compileSdk 35。

- 版本：`versionName 3.2.0` / `versionCode 2`；包名 `com.focuspet`；APK `release/FocusPet-3.2.0-debug.apk`（11.3 MB）。
- 实施与验收记录：[`_acceptance/ACCEPTANCE-v3.2.md`](_acceptance/ACCEPTANCE-v3.2.md)（A1–A15 逐条 + 5.1 晚补验收：API 33/26、错误分支、四形态、升级、清除密钥、键盘让位、小屏 / reduced-motion / TalkBack、录屏彩排；含迁移 / 聊天 / 数据证据与遗留项）。
- 架构文档：`../OPC先锋挑战赛/专注小宠-整体系统开发架构文档-最终稿.pdf`（v3.0；12.3 / 12.5 / 13.2 / 13.4 已回填 12-25 状态）。
- 需求追踪稿：`../OPC先锋挑战赛/专注小宠-需求追踪稿-最终稿-v3.2.pdf`（按 20 条需求重建；旧 32 条版在 `../OPC先锋挑战赛/内部工作稿/`）。
- 演示：`../OPC先锋挑战赛/演示稿-v3.2.md` + `录屏/FocusPet-v3.2-演示.mp4`（3:00）。
- 验收截图：`../native-shots/v32/`（110 张；同拷在 `../OPC先锋挑战赛/screenshots-v3.2/`）。

## 功能（v3.2 要点）

- **专注计时**：专注 / 短休 / 长休（默认 25 / 5 / 15 分钟，1–120 可改）；暂停 / 继续 / 放弃；时间戳现算，切后台 / 锁屏 / 杀进程不丢，到点补记。
- **成长与四形态**：完成 +10 经验、+2 心情；放弃 −5 心情；100 经验升级；连续打卡；**形态** = 正常 / 充满活力（心情 ≥80）/ 疲惫（心情 <40）/ 饥饿（经验 >0 且 >2 天没打卡）；**活动** = 待机 / 专注中 / 已暂停 / 休息中 / 开心；统一文案「形态 · 活动」。
- **完成卡片**：完成啦 / 副标题（栗子跳起来了 / 栗子又长大了一点 / 上一次专注已完成）/ 经验 +10 / 心情 +2 / 该长休息了（每 4 轮）/ 短休 / 长休 / 先不休息；无鼓励语、无任务行。
- **统计**：今日完成 / 今日专注 / 连续打卡 / 栗子状态（形态 · 活动 + 心情 + 经验）/ 近 7 天 / 最近记录与详情（无「这轮做的」）/ 空状态去专注。
- **四主题**：安静计时器 / 磁带未来（像素栗子 + 扫描线）/ 苔藓与栗子（地台 + 衬线）/ 液态玻璃；聊天页与桌宠共用同一套 palette。
- **聊天（N1–N4）**：
  - 入口小圆点（首次进入聊天后消失并持久化）；头部：头像 + 栗子 +「形态 · 活动」+ 模式胶囊（`云端 · 模型` / `预览 · 本地演示`）+ 清空；
  - 空态：桌宠 +「想聊点什么？」+ 三条快捷语（今天有点累 / 陪我专注 / 夸夸我）+ 未配置引导；
  - **云端模式**：OpenAI 兼容 `chat/completions`（默认 `https://api.deepseek.com/chat/completions`、`deepseek-chat`、Bearer、`max_tokens 260`、`temperature 0.85`、20s 超时）；system = 栗子人设 + 形态 / 活动 / 等级 / 今日完成 + 最近 12 条（≤3000 字）；无长期记忆；
  - **预览模式**：关闭「使用云端接口」后走 `DemoReplies` 本地脚本回复，不联网、不要密钥；
  - 发送中「输入中」+ 三点；失败保留用户气泡 + 中文原因 +「重试」（不重复追加，成功才落盘）；清空二次确认；
  - **AI 聊天设置**：使用云端接口开关、密钥显示 / 隐藏、接口地址 / 模型名校验、保存密钥、测试连接（不写聊天记录）、清除密钥、三种状态行、预览置灰、说明与隐私提示。
- **桌面悬浮宠物**：悬浮窗权限引导；待机无气泡；状态切换 / 专注 / 休息 / 蔫时气泡短显约 3.5s；可拖动（位置保存）；点它回 App；专注 / 休息素材变化；通知「隐藏」= 关闭并同步开关；重开 App 自动恢复；与计时可同时运行。
- **数据**：导出 / 导入 JSON（v2；兼容 v1，自动忽略旧 `intent` 字段；坏文件中文报错且不动原数据）；清除数据只清记录与宠物；示例数据保留。
- **关于 v3.2**：文案与隐私说明按原型；权限仅 6 项：`INTERNET`、`POST_NOTIFICATIONS`、`VIBRATE`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`SYSTEM_ALERT_WINDOW`。

## 数据与隐私（v3.2 关键变化）

| 数据 | 位置 | 备份 | 「清除数据」 | 说明 |
|---|---|---|---|---|
| 专注记录 / 宠物状态 | Room `focuspet.db`（v2：`focus_session`、`pet_state`） | ✅ | 清空 | 旧版 4 表通过 `Migration(1,2)` 升级：记录 / 宠物保留、旧聊天导出文件、旧 `chat_message` / `memory` 删除 |
| 设置 / 计时 / 主题 / 悬浮窗开关 / 聊天入口已读 | DataStore `focuspet_prefs` | 设置进备份（不含悬浮窗坐标 / 入口已读） | 保留 | — |
| 聊天记录 | 本机文件 `files/chat/history.json`（≤200 条；原子写；损坏改名 `history.corrupt.json`） | ❌ | 保留 | **不入库（N4）**；旧版 Room 聊天在升级时迁入 |
| 聊天配置 / API 密钥 | DataStore `focuspet_chat_prefs`（`use_cloud` / `api_key` / `endpoint` / `model`） | ❌ | 保留 | 旧 `persona_*` 键首次启动迁入并清理；密钥只存本机、可单清、不写日志 |
| 悬浮窗坐标 | SharedPreferences `overlay_prefs` | ❌ | 保留 | — |

联网只发生在 `data/ChatApi.kt`（聊天 + 测试连接）；mock / 日志 / 源码均不落密钥。

## 工程结构

```
focuspet/native/
├─ app/src/main/java/com/focuspet/
│  ├─ FocusPetApp.kt / MainActivity.kt
│  ├─ domain/        Models、TimerEngine、GrowthRules、StatsCalculator、PetVisual、ChatLogic、
│  │                 DemoReplies、ChatStoreCodec、PersonaRules、BackupCodec、DateText
│  ├─ data/          AppDatabase(+Migration 1→2)、Entities、FocusRepository、SettingsRepository、
│  │                 ChatConfigRepository、ChatStore(FileChatStore/ChatHistoryFiles)、ChatApi、
│  │                 ChatRepository
│  ├─ service/       TimerService（前台计时 + 通知 + 提醒）、OverlayService（悬浮桌宠）
│  └─ ui/            AppViewModel、FocusPetRoot（导航 / 完成卡片 / 首次说明）、theme/、
│                    components/、timer/FocusScreen、stats/StatsScreen、chat/ChatScreen、
│                    settings/SettingsScreen
├─ app/src/test/java/com/focuspet/domain/   10 个测试文件 / 120 用例
├─ tools/mock_chat_server.py                 OpenAI 兼容 mock（验收云端路径；请求写 requests.log；mock-401/429/format/500 触发错误分支）
├─ _acceptance/                              验收脚本 ui.py / run_errors.py / run_api33*.py / run_api26.py / demo.py、
│                                            迁移种子 / 校验 SQL、导出 / 坏备份、mock 日志、demo-raw.mp4、验收记录
├─ release/FocusPet-3.2.0-debug.apk          交付 APK
├─ V3-REFACTOR-CONTRACT.md                   本次对齐的接口 / 行为 / UI / 测试契约（开发过程留档）
└─ README.md
```

依赖与版本：Kotlin 2.0.21、Compose BOM 2024.10.01、Room 2.6.1（kapt）、DataStore 1.1.1、kotlinx-serialization-json 1.7.3、coroutines 1.8.1、JUnit 4.13.2；不引 OkHttp / Retrofit / 图标包。

## 构建与测试

环境：JDK 17（`C:\tools\jdk\jdk-17.0.21.1+2`）、Gradle 8.9、Android SDK（`C:\tools\android-sdk`，platform 35 + build-tools 35.0.0）。

```powershell
cd focuspet\native
$env:JAVA_HOME="C:\tools\jdk\jdk-17.0.21.1+2"; $env:ANDROID_HOME="C:\tools\android-sdk"; $env:ANDROID_SDK_ROOT="C:\tools\android-sdk"
$env:Path="C:\tools\jdk\jdk-17.0.21.1+2\bin;C:\tools\gradle-8.9\bin;" + $env:Path

gradle --no-daemon :app:testDebugUnitTest    # 10 suites / 120 tests / 全部通过
gradle --no-daemon :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
copy app\build\outputs\apk\debug\app-debug.apk release\FocusPet-3.2.0-debug.apk
```

安装：`adb install -r release\FocusPet-3.2.0-debug.apk`。

## 聊天联调 / 验收工具

```powershell
# mock 服务（监听 127.0.0.1:8769；模拟器内用 http://10.0.2.2:8769/chat/completions；密钥填 8 位以上任意串，如 sk-mock-123456）
python tools\mock_chat_server.py 8769
# 请求记录：tools\requests.log（含 system / 上下文 / 模型 / max_tokens / temperature；Authorization 只记 Bearer ***）
# 错误分支触发词（发这些消息即可）：mock-401 / mock-429 / mock-500 / mock-format
# 真实 key：重装 / 清数据后运行 _acceptance\copy-api-key.ps1（复制本机 key 到剪贴板，不打印）→ 设置里粘贴；
#         连通性自检：python _acceptance\check_real_key.py（不显示 key）
# 若模拟器访问不到 10.0.2.2（API 33 实测如此）：adb reverse tcp:8769 tcp:8769，地址改 http://127.0.0.1:8769/chat/completions
```

- 模拟器验收：`_acceptance/ui.py`（`texts` / `shot` / `tap` / `tapxy` / `nodes`）；流程见 `_acceptance/ACCEPTANCE-v3.2.md` 第 9 节。
- 迁移验证：`_acceptance/seed_v1.sql`（旧 v1 数据种子）、`check_v2.sql`、`inspect_db.py`。
- 验收证据：`_acceptance/exported-backup.json`、`bad-backup.json`、`mock-requests.log`、`../native-shots/v32/`。

## 验收摘要（2026-12-25，模拟器）

- 单测 120 / 120；`:app:assembleDebug` 通过；APK 11.3 MB；**API 34（Pixel 5）/ API 33（Android 13）/ API 26（Android 8.0）三套模拟器复验通过**。
- A1–A15 首轮 + 补测通过；证据、逐条说明与**遗留项**见 [`_acceptance/ACCEPTANCE-v3.2.md`](_acceptance/ACCEPTANCE-v3.2.md)（5.1 为晚补验收）。
- **真实 DeepSeek key 联调（12-26 凌晨）**：真实 key（取本机 `qq-bridge/config.json → webSearch.apiKey`，不入库）测试连接 OK；`今天有点累` / `陪我专注` / `夸夸我` 三条真实回复；英文问状态 →「我是 Lv.3 的充满活力栗子，今天完成了 0 个番茄。」与注入一致（`_acceptance/ACCEPTANCE-v3.2.md` 5.2，截图 105–108）。
- 晚补覆盖：真实 DeepSeek 接口 401（无效 key）；`mock-401` / `mock-429` / `mock-format` / `mock-500` 触发词 UI 分支；清除密钥 → 未配置拦截（输入保留、不落盘）；四形态（正常 / 充满活力 / 疲惫 / 饥饿）UI 实测；Lv.3 升级副标题「栗子又长大了一点」；键盘弹出隐藏底部导航（已修，`62-chat-kb-open.png`）；小屏 720×1280 / reduced-motion / TalkBack 焦点走查；3 分钟演示录屏（3 轮彩排）。
- 仍未覆盖（待下一轮）：真机多机型 / 国产 ROM；通知 / 悬浮窗被拒分支；锁屏计时；逐控件 TalkBack 语音走查；API 26 桌宠关闭开关二次确认；真实限流（429）可选。
- 已知小瑕疵：聊天头部「清空」在模式胶囊下方（竖排）；小屏（360×640dp）专注页「开始专注」需下滑一屏（verticalScroll）；API 33 镜像 `10.0.2.2` 不可达，需 `adb reverse` + `127.0.0.1` 访问 mock（应用本身逻辑无差异）；API 26 为 AOSP 镜像（无 TalkBack / Google 应用）。

## 版本记录

- **3.2.0（2026-12-25）**：按架构 v3.0 对齐——聊天记录移入本机文件 + Room v1→v2 迁移；云端 / 预览双模式、未配置拦截、失败重试、清空、AI 聊天设置、入口小圆点、聊天页重做；四形态 +「形态 · 活动」；完成卡片 / 专注 / 统计 / 设置分组收敛；桌宠待机无气泡 + 状态短显；关于 v3.2；单测 120。晚补：键盘弹出隐藏底部导航；API 33 / 26 复验；四形态 / Lv.3 升级 / 401 / 429 / 格式错 / 5xx / 清除密钥实测；3 分钟演示录屏；需求追踪稿 v3.2。
- 1.1.0（2026-12-22）：首次原生版（Room 4 表 + 长期记忆 + 旧聊天页）；见仓库历史与 `OPC先锋挑战赛/内部工作稿/`。
- 1.0.0（2026-12-22 前）：WebView 壳版（`../android/`）。
