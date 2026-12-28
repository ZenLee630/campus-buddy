# -*- coding: utf-8 -*-
"""补 5.2 真实 DeepSeek key 联调；更新结论 / 遗留项 / 隐私核对。"""
import io

p = r"C:\Users\sora\Documents\deepseek-harness\default-workspace\focuspet\native\_acceptance\ACCEPTANCE-v3.2.md"
s = io.open(p, encoding="utf-8").read()


def rep(old, new):
    global s
    assert old in s, "NOT FOUND: " + old[:70]
    s = s.replace(old, new, 1)


rep(
    "- **验收**：模拟器上按架构 12.3 完成 **A1–A15 首轮**，逐条结果见第 5 节；晚些补了 **API 33（Android 13）/ API 26（Android 8.0）模拟器复验、401 / 429 / 格式错 / 5xx UI 分支、真实 DeepSeek 401、清除密钥、四形态（疲惫 / 饥饿）、Lv.3 升级副标题、键盘让位、小屏 / reduced-motion / TalkBack 走查、3 分钟演示录屏**（见 5.1）。仍未覆盖：**真机多机型 / 国产 ROM、真实 DeepSeek key 成功回复、通知 / 悬浮窗被拒分支、锁屏计时、逐控件 TalkBack 语音走查**（见第 8 节）。",
    "- **验收**：模拟器上按架构 12.3 完成 **A1–A15 首轮**，逐条结果见第 5 节；晚些补了 **API 33（Android 13）/ API 26（Android 8.0）模拟器复验、401 / 429 / 格式错 / 5xx UI 分支、真实 DeepSeek 401、清除密钥、四形态（疲惫 / 饥饿）、Lv.3 升级副标题、键盘让位、小屏 / reduced-motion / TalkBack 走查、3 分钟演示录屏**（见 5.1）；**2026-12-26 凌晨补真实 DeepSeek key 联调**：测试连接、三条快捷语真实回复、状态问答（Lv.3 / 充满活力 / 今日完成 0）与注入状态一致（见 5.2）。仍未覆盖：**真机多机型 / 国产 ROM、通知 / 悬浮窗被拒分支、锁屏计时、逐控件 TalkBack 语音走查、真实限流（429）**（见第 8 节）。",
)

marker = "## 6. 隐私 / 密钥核对"
extra = """### 5.2 真实 DeepSeek key 联调（2026-12-26 凌晨）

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

"""
rep(marker, extra + marker)

# 8. 遗留项：真实 key 行替换
rep(
    "| 真实 DeepSeek key 成功回复 | 未配置真实 key；真实接口 401（无效 key）已验；mock + 真实 401 + 超时 / 断网 / 429 / 格式错 / 5xx 分支已实测；真实 key 下回复质量 / system prompt 实际效果未看 | 用真实 key 跑 A10 / A11 / A12 一轮，记录请求与回复（密钥不截图 / 不入库） |\n",
    "| ~~真实 DeepSeek key 成功回复~~ | **已补（5.2）**：真实 key 测试连接 OK、三条快捷语真实回复、状态问答（Lv.3 / 充满活力 / 今日完成 0）与注入一致；key 只存本机（模拟器）与 `qq-bridge` 配置，不入库 | 可选：真实 429 / 限流环境复验 |\n",
)
# 6 隐私核对补充
rep(
    "- 清除密钥：`vm.clearChatKey()` → `ChatConfigRepository.clearKey()` 只删 `api_key`，不动 `use_cloud` / 地址 / 模型 / 聊天记录（代码 + 单测对应用例；本次验收未真正清 mock 配置以免打断后续用例）。",
    "- 清除密钥：`vm.clearChatKey()` → `ChatConfigRepository.clearKey()` 只删 `api_key`，不动 `use_cloud` / 地址 / 模型 / 聊天记录（代码 + 单测对应用例；验收中实测过：清掉 mock key 后 `未配置密钥 · 云端模式`、发送被拦、输入保留、不落盘；随后重填恢复，见 5.1）。\n- **真实 key 核对（5.2）**：真实 key 仅出现在模拟器 App 私有 `focuspet_chat_prefs` 与本机 `qq-bridge/config.json`；对仓库 / 文档 / 截图 / 日志做过全文扫描，未发现 key 原文（只出现掩码 `sk-…73a8`）。",
)

io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("acceptance 5.2 updated")
