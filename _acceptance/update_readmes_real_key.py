# -*- coding: utf-8 -*-
"""真实 key 联调后更新 README / 演示稿。"""
import io

W = r"C:\Users\sora\Documents\deepseek-harness\default-workspace"


def patch(path, reps, line_fixes=None):
    s = io.open(path, encoding="utf-8").read()
    for old, new in reps:
        assert old in s, "NOT FOUND in " + path + ": " + old[:70]
        s = s.replace(old, new, 1)
    if line_fixes:
        out = []
        for l in s.split("\n"):
            for prefix, newline in line_fixes:
                if l.startswith(prefix):
                    l = newline
            out.append(l)
        s = "\n".join(out)
    io.open(path, "w", encoding="utf-8", newline="\n").write(s)
    print("patched", path.split("\\")[-1])


patch(W + r"\OPC先锋挑战赛\README.md", [
    (
        "**A1–A15 逐条验收结果 + 5.1 晚补验收**（API 33/26、401/429/格式错/5xx、四形态、Lv.3 升级、清除密钥、键盘让位、小屏/reduced-motion/TalkBack、录屏彩排）、证据与遗留项",
        "**A1–A15 逐条验收结果 + 5.1 晚补验收**（API 33/26、401/429/格式错/5xx、四形态、Lv.3 升级、清除密钥、键盘让位、小屏/reduced-motion/TalkBack、录屏彩排）与 **5.2 真实 DeepSeek key 联调**（测试连接 OK、三条快捷语真实回复、状态问答与注入一致）、证据与遗留项",
    ),
    (
        "- **已补文档**：需求追踪稿按 20 条重出（`专注小宠-需求追踪稿-最终稿-v3.2`，旧 32 条版在 `内部工作稿/`）；演示稿 + 录屏归档；架构文档 12.3 / 12.5 / 13.2 / 13.4 已回填。",
        "- **真实 DeepSeek key 已联调（12-26 凌晨）**：key 取自本机 `qq-bridge/config.json → webSearch.apiKey`（只存本机，不入仓库 / 文档 / 截图 / 日志）；模拟器已保存真实配置（`已配置 · 云端模式（sk-…73a8）`）；真实对话三条自然回复，以及「我是 Lv.3 的充满活力栗子，今天完成了 0 个番茄。」与注入状态一致（验收记录 5.2，截图 105–108）。\n- **已补文档**：需求追踪稿按 20 条重出（`专注小宠-需求追踪稿-最终稿-v3.2`，19 条已完成 / 1 条待真机；旧 32 条版在 `内部工作稿/`）；演示稿 + 录屏归档；架构文档 12.3 / 12.5 / 13.2 / 13.4 已回填。",
    ),
    (
        "- **待补（不阻塞交付）**：真机多机型 / 国产 ROM；真实 DeepSeek key 成功回复；通知 / 悬浮窗被拒分支；锁屏计时；逐控件 TalkBack 语音走查；API 26 桌宠关闭开关二次确认。",
        "- **待补（不阻塞交付）**：真机多机型 / 国产 ROM；通知 / 悬浮窗被拒分支；锁屏计时；逐控件 TalkBack 语音走查；API 26 桌宠关闭开关二次确认；真实限流（429）可选。",
    ),
], line_fixes=[
    ("| `screenshots-v3.2/` |", "| `screenshots-v3.2/` | 验收截图 110 张 + 1 张完成卡片升级帧（`focuspet/native-shots/v32/` 110 张 PNG；本目录 111 个文件含 `102-done-levelup.jpg`） |"),
])

patch(W + r"\focuspet\native\README.md", [
    (
        "- 验收截图：`../native-shots/v32/`（100+ 张；精选在 `../OPC先锋挑战赛/screenshots-v3.2/`）。",
        "- 验收截图：`../native-shots/v32/`（110 张；同拷在 `../OPC先锋挑战赛/screenshots-v3.2/`）。",
    ),
    (
        "# 错误分支触发词（发这些消息即可）：mock-401 / mock-429 / mock-500 / mock-format",
        "# 错误分支触发词（发这些消息即可）：mock-401 / mock-429 / mock-500 / mock-format\n# 真实 key：重装 / 清数据后运行 _acceptance\\copy-api-key.ps1（复制本机 key 到剪贴板，不打印）→ 设置里粘贴；\n#         连通性自检：python _acceptance\\check_real_key.py（不显示 key）",
    ),
    (
        "- 晚补覆盖：真实 DeepSeek 接口 401（无效 key）；",
        "- **真实 DeepSeek key 联调（12-26 凌晨）**：真实 key（取本机 `qq-bridge/config.json → webSearch.apiKey`，不入库）测试连接 OK；`今天有点累` / `陪我专注` / `夸夸我` 三条真实回复；英文问状态 →「我是 Lv.3 的充满活力栗子，今天完成了 0 个番茄。」与注入一致（`_acceptance/ACCEPTANCE-v3.2.md` 5.2，截图 105–108）。\n- 晚补覆盖：真实 DeepSeek 接口 401（无效 key）；",
    ),
    (
        "- 仍未覆盖（待下一轮）：真机多机型 / 国产 ROM；真实 DeepSeek key 成功回复；通知 / 悬浮窗被拒分支；锁屏计时；逐控件 TalkBack 语音走查；API 26 桌宠关闭开关二次确认。",
        "- 仍未覆盖（待下一轮）：真机多机型 / 国产 ROM；通知 / 悬浮窗被拒分支；锁屏计时；逐控件 TalkBack 语音走查；API 26 桌宠关闭开关二次确认；真实限流（429）可选。",
    ),
])

patch(W + r"\OPC先锋挑战赛\演示稿-v3.2.md", [
    (
        "- 聊天**云端**用 mock 演示（说明：「演示用本地 mock 替真实模型，接口是 OpenAI 兼容的，换成真实 key 即可」）；真实 key 成功路径未在验收中跑（见验收记录 3.2）。",
        "- 聊天**云端**：模拟器已保存真实 DeepSeek key（来源本机 `qq-bridge/config.json → webSearch.apiKey`，不入仓库；地址 `https://api.deepseek.com/chat/completions`、模型 `deepseek-chat`），可直接用真实模型演示；想省额度 / 防网络抖动就切回 mock（启动 `mock_chat_server.py`，地址 `10.0.2.2:8769` 或 `adb reverse` 后 `127.0.0.1:8769`，密钥 `sk-mock-123456`）。真实 key 已联调（验收记录 5.2）：`今天有点累` / `陪我专注` / `夸夸我` 与状态问答均正常。",
    ),
    (
        "- **预览模式**才是离线兜底（飞行模式实测）；mock 不是离线。",
        "- **预览模式**才是离线兜底（飞行模式实测）；mock 不是离线；真实 key 需要网络。",
    ),
    (
        "- 真实接口 401 已用无效 key 实测（截图 64）；429 / 格式错 / 500 用 mock 触发词实测。",
        "- 真实接口 401 已用无效 key 实测（截图 64）；真实 key 成功路径已联调（5.2）；429 / 格式错 / 500 用 mock 触发词实测。",
    ),
])

print("done")
