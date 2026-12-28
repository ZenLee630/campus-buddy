# -*- coding: utf-8 -*-
"""Android 8.0 (API 26, minSdk) 兼容性验收：首次说明 → 专注 1 分钟 → 完成卡片 → 统计 → 聊天(预览/云端/401) → 桌宠。"""
import time

import ui


def key(code):
    ui.sh(f"input keyevent {code}")


def clear_type(text, dels=20):
    ui.sh("input keyevent KEYCODE_MOVE_END")
    for _ in range(dels):
        ui.sh("input keyevent KEYCODE_DEL")
    ui.sh(f"input text '{text}'")


def texts_has(*kws):
    return [t for t in ui.texts() if any(k in t for k in kws)]


def ensure_visible(label, tries=8):
    for _ in range(tries):
        lab = ui.find(text=label)
        if lab and 150 < lab["center"][1] < 1550:
            return lab
        ui.sh("input swipe 540 1400 540 700 350")
        time.sleep(0.7)
    return ui.find(text=label)


def tap_switch(label):
    lab = ensure_visible(label)
    if not lab:
        print(f"  [ERR] no label {label}")
        return False
    ly = lab["center"][1]
    cands = [n for n in ui.nodes() if n["clickable"] and not n["text"] and n["center"][0] > 780 and abs(n["center"][1] - ly) < 70]
    if not cands:
        print(f"  [ERR] no switch near {label}")
        return False
    ui.tap_xy(*cands[0]["center"])
    return True


def send_chat(text, wait_ms=2800):
    ed = ui.find(cls="EditText")
    if not ed:
        print("  [ERR] no chat EditText")
        return
    ui.tap_xy(*ed["center"])
    time.sleep(0.8)
    clear_type(text, dels=20)
    time.sleep(0.5)
    btns = [n for n in ui.nodes() if "Button" in n["cls"] and not n["text"] and n["clickable"]]
    if not btns:
        print("  [ERR] no send button")
        return
    b = sorted(btns, key=lambda n: (n["center"][1], n["center"][0]))[-1]
    ui.tap_xy(*b["center"])
    time.sleep(wait_ms / 1000.0)


ui.sh("am start -n com.focuspet/.MainActivity")
time.sleep(6)
print("== 1) onboarding ==")
if texts_has("开始"):
    ui.tap(text="开始")
    time.sleep(3)
print("  main:", texts_has("一起开始吧", "开始专注", "正常 · 待机"))
ui.shot("90-api26-main.png")

print("== 2) settings: focus=1, short=1 ==")
ui.tap(text="设置")
time.sleep(1.4)
for idx, val in ((0, "1"), (1, "1")):
    ed = ui.find(cls="EditText", index=idx)
    if not ed:
        print(f"  [ERR] no duration field {idx}")
        break
    ui.tap_xy(*ed["center"])
    time.sleep(0.8)
    clear_type(val, dels=6)
    time.sleep(0.3)
    key("KEYCODE_BACK")
    time.sleep(0.8)
print("  durations:", texts_has("专注（分钟）", "短休（分钟）", "长休（分钟）"))

print("== 3) focus 1 min ==")
ui.tap(text="专注")
time.sleep(1.4)
ui.tap(text="开始专注")
time.sleep(2.6)
print("  running:", texts_has("正常 · 专注中", "别摸鱼", "暂停"))
ui.shot("91-api26-focus-running.png")
time.sleep(62)
print("  after 62s:", texts_has("完成啦", "栗子跳起来了", "先不休息", "该长休息"))
ui.shot("92-api26-done.png")
if texts_has("先不休息"):
    ui.tap(text="先不休息")
    time.sleep(1.6)

print("== 4) stats ==")
ui.tap(text="统计")
time.sleep(1.8)
print("  stats:", texts_has("今日完成", "连续打卡", "最近记录", "正常 · 待机", "专注完成"))
ui.shot("93-api26-stats.png")

print("== 5) chat empty + preview ==")
ui.tap(text="聊天")
time.sleep(1.8)
print("  chat empty:", texts_has("想聊点什么", "今天有点累", "还没填密钥"))
ui.tap(text="去设置")
time.sleep(1.6)
ensure_visible("使用云端接口")
print("  ai:", texts_has("使用云端接口", "未配置", "预览模式", "已配置"))
tap_switch("使用云端接口")  # 关 → 预览
time.sleep(1.4)
print("  preview state:", texts_has("预览模式 · 不保存密钥"))
ui.tap(text="聊天")
time.sleep(1.6)
send_chat("hello")
print("  preview reply:", texts_has("我在呀", "今天想聊点什么"))
key("KEYCODE_BACK")
time.sleep(0.8)

print("== 6) cloud (adb reverse → 127.0.0.1) ==")
ui.tap(text="设置")
time.sleep(1.4)
ensure_visible("使用云端接口")
tap_switch("使用云端接口")  # 开 → 云端
time.sleep(1.4)
print("  cloud state:", texts_has("未配置密钥 · 云端模式", "已配置 · 云端模式"))
eds = [n for n in ui.nodes() if "EditText" in n["cls"]]
print("  editTexts:", len(eds))
if len(eds) >= 2:
    ui.tap_xy(*eds[0]["center"])
    time.sleep(0.8)
    clear_type("sk-mock-123456", dels=30)
    time.sleep(0.3)
    key("KEYCODE_BACK")
    time.sleep(0.9)
    eds = [n for n in ui.nodes() if "EditText" in n["cls"]]
    if len(eds) >= 2:
        ui.tap_xy(*eds[1]["center"])
        time.sleep(0.8)
        clear_type("http://127.0.0.1:8769/chat/completions", dels=70)
        time.sleep(0.3)
        key("KEYCODE_BACK")
        time.sleep(0.9)
    else:
        print("  [WARN] endpoint field not found after key input; editTexts=", len(eds))
ui.tap(text="保存密钥")
time.sleep(1.6)
print("  saved:", texts_has("已配置 · 云端模式"))
ui.tap(text="测试连接")
time.sleep(3.2)
print("  test:", texts_has("连接成功", "连接失败"))
ui.shot("94-api26-ai-tested.png")
ui.tap(text="聊天")
time.sleep(1.6)
send_chat("hello")
print("  cloud reply:", texts_has("（云端mock）嗨，我在。"))
send_chat("mock-401", wait_ms=2800)
print("  401:", texts_has("发送失败", "密钥无效", "重试"))
ui.shot("95-api26-chat-401.png")
key("KEYCODE_BACK")
time.sleep(0.8)

print("== 7) overlay (API 26) ==")
ui.sh("appops set com.focuspet SYSTEM_ALERT_WINDOW allow")
ui.tap(text="设置")
time.sleep(1.5)
ensure_visible("显示在桌面")
print("  overlay section:", texts_has("桌面宠物", "显示在桌面", "已授权悬浮窗", "去授权"))
if tap_switch("显示在桌面"):
    time.sleep(2.6)
    ui.sh("input keyevent KEYCODE_HOME")
    time.sleep(2.0)
    ui.shot("96-api26-overlay-home.png")
    print("  overlay notif:", "id=1003" in ui.sh("dumpsys notification --noredact | grep 'com.focuspet' | grep -o 'id=1003' | head -1"))
    # 回 App：点桌宠默认位置（右侧中部）或直接拉起
    ui.tap_xy(890, 1200)
    time.sleep(2.2)
    fr = ui.sh("dumpsys window | grep mCurrentFocus | head -1")
    print("  focus after tap pet:", "com.focuspet" in fr)
    if "com.focuspet" not in fr:
        ui.sh("am start -n com.focuspet/.MainActivity")
        time.sleep(3)
    # 关掉桌宠，避免遮挡后续
    ensure_visible("显示在桌面")
    tap_switch("显示在桌面")
    time.sleep(2.0)
    print("  overlay off 1003:", "id=1003" in ui.sh("dumpsys notification --noredact | grep 'com.focuspet' | grep -o 'id=1003' | head -1"))
print("DONE")
