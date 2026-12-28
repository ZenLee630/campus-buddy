# -*- coding: utf-8 -*-
"""把「12-23 时点」的状态描述更新为「12-25 已按 v3.0 落地 + 模拟器验收」后的口径（只改状态，不改架构决策）。"""
import io
import re

p = r"C:\Users\sora\Documents\deepseek-harness\default-workspace\OPC先锋挑战赛\arch_doc_content.py"
s = io.open(p, encoding="utf-8").read()

def rep(old, new):
    global s
    assert old in s, "NOT FOUND: " + old[:80]
    s = s.replace(old, new, 1)

# 12.2 标题与用例数
rep('("h2", "12.2 单元测试清单（目标）"),', '("h2", "12.2 单元测试清单（已落地）"),')
rep('["TimerEngineTest", "13", "F1 / F2",', '["TimerEngineTest", "12", "F1 / F2",')
rep('["GrowthRulesTest", "13", "F4 / F5",', '["GrowthRulesTest", "16", "F4 / F5",')
rep('["BackupCodecTest", "10", "F7 / F8",', '["BackupCodecTest", "12", "F7 / F8",')
rep('["ChatLogicTest", "约 18", "N2 / N3 / N4",', '["ChatLogicTest", "22", "N2 / N3 / N4",')
rep('["DemoRepliesTest", "约 8", "N3",', '["DemoRepliesTest", "10", "N3",')
rep('["ChatStoreCodecTest", "约 10", "N4",', '["ChatStoreCodecTest", "12", "N4",')
rep('["PetVisualRulesTest", "9", "F5 / U1 / N7",', '["PetVisualRulesTest", "14", "F5 / U1 / N7",')

rep(
    '("p", "合计 **10 个文件、约 103 个用例**（目标）。现有工程已有 8 个文件、94 个用例通过（TimerEngine 13、GrowthRules 13、StatsCalculator 5、BackupCodec 10、ChatLogic 27、PersonaRules 12、PetVisualRules 9、DateText 5）；聊天子系统按本稿对齐后，`ChatLogic` 改为 prompt / 上下文 / 错误 / 测试连接，并新增 `DemoRepliesTest`、`ChatStoreCodecTest`。单测只覆盖纯 Kotlin 的 domain 规则；UI、Service、Room / DataStore、权限与 SAF 由手工验收与静态核对覆盖。"),',
    '("p", "合计 **10 个文件、120 个用例**；2026-12-25 随 v3.2 实现全部落地，`:app:testDebugUnitTest` 结果 120 / 120 通过（0 失败、0 错误、0 跳过）。单测只覆盖纯 Kotlin 的 domain 规则（状态机、成长 / 四形态、统计、备份、聊天 prompt / 上下文 / 错误映射 / 演示回复 / 文件编解码、配置校验、日期）；UI、Service、Room / DataStore、权限与 SAF 由手工验收与静态核对覆盖。"),',
)

# 12.3 说明
rep(
    '("p", "验收步骤与记录回填到 `focuspet/native/README.md`；状态（通过 / 失败 / 缺陷）在验收执行时记录，《需求-最终稿》状态列同步回填。"),',
    '("p", "验收步骤与记录见 `focuspet/native/README.md` 与 `focuspet/native/_acceptance/ACCEPTANCE-v3.2.md`；截图 / 录屏见 `focuspet/native-shots/v32/`。**2026-12-25 在模拟器（Pixel 5 / API 34）按本表完成首轮验收：A1–A15 通过**（云端路径用 `tools/mock_chat_server.py` + 请求日志核对；401 / 429 / 格式错等错误分支以单测 + 超时 / 断网 / 坏备份实测覆盖；真机多机型与真实 DeepSeek key 复验待补，见 12.5）。"),',
)

# 12.5 状态表
old_125 = '''    ("h2", "12.5 实施与验收安排"),
    ("table", {
        "head": ["模块", "当前状态（2026-12-23）", "后续动作"],
        "widths": [26, 38, 36],
        "rows": [
            ["计时 / 提醒 / 成长 / 统计 / 四主题 / 设置 / 导入导出 / 桌宠", "已落地（10 条需求）；四主题细节、桌宠气泡、设置分组待对齐", "M2 按原型对齐；A2–A8 / A13–A15 验收"],
            ["聊天子系统（N1–N4）", "旧版聊天（Room 存记录 + 长期记忆 + 旧聊天页）；需按第 6 章重做：本地文件、双模式、重试、清空、AI 聊天设置、入口小圆点、聊天页布局", "M1 对齐；A9–A12 验收"],
            ["宠物四形态 / 状态文案", "旧版为六状态（含蔫）且无形态前缀", "M2 改为四形态 + 活动 +「形态 · 活动」；A6 / A14"],
            ["单测 / 构建", "8 文件 94 用例通过；APK 10.9 MB；模拟器冒烟通过", "M3 更新 / 新增单测 ≥100；重跑构建与权限核对"],
            ["验收 / 文档 / 交付", "A1–A15 未执行；截图 / 录屏 / 演示待补", "M4 验收；M5 截图 / 录屏 / README / 演示 / 交付"],
        ],
    }),
'''
new_125 = '''    ("h2", "12.5 实施与验收安排"),
    ("p", "2026-12-25：已按本稿完成 v3.2 对齐实现，并在模拟器（Pixel 5 / API 34）完成 A1–A15 首轮验收；逐条结果、截图与遗留项见 `focuspet/native/_acceptance/ACCEPTANCE-v3.2.md`。"),
    ("table", {
        "head": ["模块", "当前状态（2026-12-25）", "后续动作"],
        "widths": [24, 48, 28],
        "rows": [
            ["计时 / 提醒 / 成长 / 统计 / 四主题 / 设置 / 导入导出 / 桌宠", "已按原型对齐并验收：状态行「形态 · 活动」、完成卡片（无鼓励语 / 无任务行 / 短休长休取设置值）、设置分组（时长→提醒→桌面宠物→界面风格→AI 聊天→数据→关于）、桌宠待机无气泡 + 状态短显 3.5s、关于 v3.2；A2–A8 / A13–A15 通过", "真机多机型复验（含国产 ROM 悬浮窗）；录屏与彩排"],
            ["聊天子系统（N1–N4）", "已按第 6 章落地：聊天记录写 `files/chat/history.json`（不入库）、Room v1→v2 迁移旧聊天与主数据、`focuspet_chat_prefs` 独立配置、云端 / 预览双模式、未配置拦截、失败保留 + 重试、清空二次确认、AI 聊天设置、入口小圆点、聊天页按原型重做；A9–A12 通过", "真实 DeepSeek key 与 401 / 429 实测；真机键盘走查"],
            ["宠物四形态 / 状态文案", "已改为四形态（正常 / 充满活力 / 疲惫 / 饥饿）+ 五活动 +「形态 · 活动」；素材映射（磁带像素、安静夕阳、休息户外）；A5 / A6 / A14 通过", "补夕阳素材可选；真机走查"],
            ["单测 / 构建", "10 文件 120 用例全部通过；`:app:assembleDebug` 通过，APK 10.97 MB（`FocusPet-3.2.0-debug.apk`，versionName 3.2.0 / versionCode 2）；权限清单 6 项与 11.1 一致", "真实 key 联调记录归档；冻版前重跑"],
            ["验收 / 文档 / 交付", "A1–A15 首轮验收通过（模拟器）；截图 50+ 张归档 `focuspet/native-shots/v32/`；`native/README.md`、验收记录、mock 脚本、`_acceptance` 证据已保存", "真机复验与录屏；3 分钟演示彩排 ×2；需求追踪稿回填"],
        ],
    }),
'''
rep(old_125, new_125)

# 13.2 节奏更新
rep('["M0 基线定稿", "需求-最终稿、原型 v2.2、本架构 v3.0、验收清单 A1–A15", "需求 / 原型 / 架构文档", "口径一致，团队确认", "已完成（12/22–12/23）"],',
    '["M0 基线定稿", "需求-最终稿、原型 v2.2、本架构 v3.0、验收清单 A1–A15", "需求 / 原型 / 架构文档", "口径一致，团队确认", "已完成（12/22–12/23）"],')
rep('"N1–N4 单测通过；mock / 预览 / 真 401 各跑通；旧记录迁移不丢", "D1–D2（2 人并行）"],',
    '"N1–N4 单测通过；mock / 预览 / 真 401 各跑通；旧记录迁移不丢", "**已完成（12-25）**；真 401 / 真 key 待补"],')
rep('"F5 / U1 / N5–N9 对齐；四主题走查开始", "D2–D3"],',
    '"F5 / U1 / N5–N9 对齐；四主题走查开始", "**已完成（12-25）**"],')
rep('"单测全过；权限 / 版本 / 包名 / 关于核对", "D3"],',
    '"单测全过；权限 / 版本 / 包名 / 关于核对", "**已完成（12-25）**：120 / 120；APK 10.97 MB"],')
rep('"A1–A15 通过；P0 / P1 清零", "D3–D4"],',
    '"A1–A15 通过；P0 / P1 清零", "**模拟器 A1–A15 通过（12-25）**；真机复验待补"],')
rep('"彩排两遍走完；交付物齐", "D5"],',
    '"彩排两遍走完；交付物齐", "进行中：截图 / README / APK 已归档；录屏 / 彩排待补"],')

io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("arch_doc_content.py updated")
