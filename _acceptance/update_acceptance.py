# -*- coding: utf-8 -*-
"""在验收记录里补 5.1 补充验收 / 更新遗留项与结论（2026-12-25 晚补测）。"""
import io

p = r"C:\Users\sora\Documents\deepseek-harness\default-workspace\focuspet\native\_acceptance\ACCEPTANCE-v3.2.md"
s = io.open(p, encoding="utf-8").read()


def rep(old, new):
    global s
    assert old in s, "NOT FOUND: " + old[:70]
    s = s.replace(old, new, 1)


rep(
    "- **验收**：模拟器上按架构 12.3 完成 **A1–A15 首轮**，逐条结果与证据见第 5 节；**真机多机型、真实 DeepSeek key / 真实 401 / 429** 未在本轮执行（见第 8 节「遗留项」），以 mock + 单测 + 断网 / 超时 / 坏备份实测覆盖。",
    "- **验收**：模拟器上按架构 12.3 完成 **A1–A15 首轮**，逐条结果见第 5 节；晚些补了 **API 33（Android 13）/ API 26（Android 8.0）模拟器复验、401 / 429 / 格式错 / 5xx UI 分支、真实 DeepSeek 401、清除密钥、四形态（疲惫 / 饥饿）、Lv.3 升级副标题、键盘让位、小屏 / reduced-motion / TalkBack 走查、3 分钟演示录屏**（见 5.1）。仍未覆盖：**真机多机型 / 国产 ROM、真实 DeepSeek key 成功回复、通知 / 悬浮窗被拒分支、锁屏计时、逐控件 TalkBack 语音走查**（见第 8 节）。",
)

rep(
    "| `focuspet/native/tools/mock_chat_server.py` | 本地 OpenAI 兼容 mock（验收云端路径用；`requests.log` 记录 system / 上下文，便于核对） |",
    "| `focuspet/native/tools/mock_chat_server.py` | 本地 OpenAI 兼容 mock（验收云端路径用；`requests.log` 记录 system / 上下文；`mock-401` / `mock-429` / `mock-format` / `mock-500` 触发词可打错误分支） |\n| `OPC先锋挑战赛/录屏/FocusPet-v3.2-演示.mp4` + `演示稿-v3.2.md` | 3:00 演示录屏（3 轮彩排后定稿；倒计时段 3× 加速）与逐时间轴脚本 |\n| `OPC先锋挑战赛/专注小宠-需求追踪稿-最终稿-v3.2.pdf/.docx/.md` | 按需求-最终稿 20 条重建的追踪稿（验收回填；替代 12-22 的 32 条旧稿） |",
)

# 5.1 补测段：插在 A 表后面（第 5 节表末，即 "## 6. 隐私 / 密钥核对" 之前）
marker = "## 6. 隐私 / 密钥核对"
extra = """### 5.1 补充验收（2026-12-25 晚）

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

"""
rep(marker, extra + marker)

# 7. 小差异：键盘问题改成已修
rep(
    "1. **键盘弹出时底部导航未隐藏**：非 edge-to-edge + `adjustResize` 下 `WindowInsets.ime` 在键盘打开时被系统消费为 0（`isImeVisible` 在该配置下关着键盘也会误报 true，已弃用）；导航留在输入框下方，输入框在键盘上方、可正常输入。属交互小瑕疵，不挡功能；后续可在 Manifest / insets 层单独处理。\n",
    "1. ~~键盘弹出时底部导航未隐藏~~：已在 12-25 晚修复（`getWindowVisibleDisplayFrame` 判断，`62-chat-kb-open.png` 实测导航隐藏、输入框贴键盘）；见 5.1 ④。\n",
)

# 8. 遗留项表更新
old_8 = """| 项 | 说明 | 建议 |
|---|---|---|
| 真机多机型 | 仅 API 34 模拟器；国产 ROM 悬浮窗 / 后台限制、Android 8–13 未实测 | 找 1 台 Android 13+ 真机 + 1 台国产 ROM 跑 A13 / A7 / A14 / A15 |
| 真实 DeepSeek key | 未配置真实 key；401 / 429 / FORMAT / 真实模型回复未实测；真实 key 下 system prompt 实际效果未看 | 用真实 key 跑 A10 / A11 / A12 一轮，记录请求与回复（密钥不截图 / 不入库） |
| 录屏与彩排 | 无 3 分钟演示录屏；无彩排 | 按 13.2 M5 补录屏（四主题切换 + 聊天 mock / 预览切换 + 桌宠 + 完成卡片）并彩排 ×2 |
| 故事化数据 / 需求追踪 | 需求追踪稿仍为旧 32 项基线；A1–A15 未回填到需求追踪稿 | 按需求-最终稿 20 条重出追踪稿并回填验收状态 |
| 无障碍 / 小屏 | 未做 TalkBack / 小屏走查；`reduced-motion` 未在系统设置下逐项验证 | 真机走查后补 |
"""
new_8 = """| 项 | 说明 | 建议 |
|---|---|---|
| 真机多机型 / 国产 ROM | 仍无物理真机；已用 API 34（Pixel 5 规格）、API 33（Android 13）、API 26（Android 8.0 AOSP）三套模拟器复验；国产 ROM 悬浮窗 / 后台限制、真实机型厂商差异未覆盖 | 找 1 台 Android 13+ 真机 + 1 台国产 ROM 跑 A13 / A7 / A14 / A15 |
| 真实 DeepSeek key 成功回复 | 未配置真实 key；真实接口 401（无效 key）已验；mock + 真实 401 + 超时 / 断网 / 429 / 格式错 / 5xx 分支已实测；真实 key 下回复质量 / system prompt 实际效果未看 | 用真实 key 跑 A10 / A11 / A12 一轮，记录请求与回复（密钥不截图 / 不入库） |
| 通知被拒 / 悬浮窗被拒 | 授权路径与 API 33 权限弹窗实测；拒绝分支仅代码核对（`canPostNotifications` 降级、`OverlayService` 权限判断 / 引导文案） | 系统设置里撤权限后复验降级与引导回弹 |
| 锁屏计时 | 切后台 + 杀进程补记已验；未在锁屏态计时 | 模拟器 / 真机锁屏 1 分钟复验 |
| reduced-motion / TalkBack 逐项 | 动画三项置 0 后启动 / 切页正常；TalkBack 可启用、焦点框可见；未做逐页动画核对与逐控件语音走查 | 真机走查时补 |
| 旧版 API 26 桌宠关闭开关 | API 26 上桌宠显示 / 通知 / 点回 App 已验证；关闭开关后未及二次确认（模拟器已关） | 下一步在任一模拟器 / 真机复验关闭开关（API 34 / 33 已验证） |
| 需求追踪稿 | 已按需求-最终稿 20 条重出 `专注小宠-需求追踪稿-最终稿-v3.2`（4 页 + 旧 32 条去向）；**旧 32 条版已归档到 `内部工作稿/`** | 每次验收后同步回填 |
"""
rep(old_8, new_8)

# 9. 复现：补 API33/26 与 demo
rep(
    "# 迁移验证：_acceptance\\seed_v1.sql / inspect_db.py / check_v2.sql；导出样例：_acceptance\\exported-backup.json\n```",
    "# 迁移验证：_acceptance\\seed_v1.sql / inspect_db.py / check_v2.sql；导出样例：_acceptance\\exported-backup.json\n\n# 4) 兼容性复验：API 33 / API 26 模拟器（AVD focuspet33 / focuspet26）\n#    API 33/26 镜像访问不到 10.0.2.2 时：adb reverse tcp:8769 tcp:8769，接口地址填 http://127.0.0.1:8769/chat/completions\n#    python _acceptance\\run_api33.py / run_api33_cloud.py（API 33）；python _acceptance\\run_api26.py（API 26）\n\n# 5) 演示录屏：_acceptance\\demo.py（约 3:30；成片 3:00）\n```",
)

io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("acceptance updated")
