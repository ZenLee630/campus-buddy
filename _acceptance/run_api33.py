# -*- coding: utf-8 -*-
"""Android 13 (API 33) 模拟器兼容性验收：首次说明 → 设置/专注 1 分钟 → 完成卡片 → 统计 → 聊天(预览/云端/401) → 桌宠 → 主题。"""
import sys
import time

import ui


def key(code):
    ui.sh(f"input keyevent {code}")


def clear_type(text, dels=20):
    ui.sh("input keyevent KEYCODE_MOVE_END")
    for _ in range(dels):
        ui.sh("input keyevent KEYCODE_DEL")
    ui.sh(f"input text '{text}'")


def tap_switch(label):
    lab = ui.find(text=label)
    if not lab:
        print(f"  [ERR] no label {label}")
        return False
    ly = lab["center"][1]
    cands = [n for n in ui.nodes() if n["clickable"] and not n["text"] and n["center"][0] > 780 and abs(n["center"][1] - ly) < 70]
    if not cands:
        print(f"  [ERR] no switch near {label} (label y={ly})")
        return False
    ui.tap_xy(*cands[0]["center"])
    return True


def send_chat(text, wait_ms=2600):
    ed = ui.find(cls="EditText")
    if not ed:
        print("  [ERR] no chat EditText")
        return
    ui.tap_xy(*ed["center"])
    time.sleep(0.7)
    clear_type(text, dels=20)
    time.sleep(0.5)
    btns = [n for n in ui.nodes() if "Button" in n["cls"] and not n["text"] and n["clickable"]]
    if not btns:
        print("  [ERR] no send button")
        return
    b = sorted(btns, key=lambda n: (n["center"][1], n["center"][0]))[-1]
    ui.tap_xy(*b["center"])
    time.sleep(wait_ms / 1000.0)


def texts_has(*kws):
    ts = ui.texts()
    return [t for t in ts if any(k in t for k in kws)]


print("== 1) onboarding ==")
if texts_has("开始"):
    ui.tap(text="开始")
    time.sleep(3)
print("  main:", texts_has("一起开始吧", "正常 · 待机", "开始专注"))

print("== 2) settings: focus=1, short=1 ==")
ui.tap(text="设置")
time.sleep(1.3)
for idx, val in ((0, "1"), (1, "1")):
    ed = ui.find(cls="EditText", index=idx)
    if not ed:
        print(f"  [ERR] no duration field {idx}")
        break
    ui.tap_xy(*ed["center"])
    time.sleep(0.7)
    clear_type(val, dels=6)
    time.sleep(0.3)
    key("KEYCODE_BACK")
    time.sleep(0.7)
print("  durations:", texts_has("专注（分钟）", "短休（分钟）", "长休（分钟）", "^1$"))

print("== 3) focus 1 min ==")
ui.tap(text="专注", contains=False)
time.sleep(1.3)
ui.tap(text="开始专注")
time.sleep(2.5)
# Android 13 通知权限弹窗
if texts_has("Allow", "允许"):
    ui.tap(text="允许") or ui.tap(text="Allow")
    time.sleep(1.5)
print("  running:", texts_has("正常 · 专注中", "别摸鱼", "暂停"))
ui.shot("81-api33-focus-running.png")
time.sleep(62)
print("  after 62s:", texts_has("完成啦", "栗子跳起来了", "先不休息", "该长休息"))
ui.shot("82-api33-done.png")
if texts_has("先不休息"):
    ui.tap(text="先不休息")
    time.sleep(1.5)

print("== 4) stats ==")
ui.tap(text="统计")
time.sleep(1.6)
print("  stats:", texts_has("今日完成", "连续打卡", "最近记录", "正常 · 待机", "专注完成"))
ui.shot("83-api33-stats.png")

print("== 5) chat: empty + preview ==")
ui.tap(text="聊天")
time.sleep(1.6)
print("  chat empty:", texts_has("想聊点什么", "今天有点累", "还没填密钥"))
ui.shot("84-api33-chat-empty.png")
ui.tap(text="去设置")
time.sleep(1.5)
ui.sh("input swipe 540 1900 540 500 500")
time.sleep(0.8)
ui.sh("input swipe 540 1900 540 600 500")
time.sleep(0.9)
print("  ai section:", texts_has("使用云端接口", "API 密钥", "已配置", "未配置", "预览模式"))
# 关闭云端 → 预览
tap_switch("使用云端接口")
time.sleep(1.2)
print("  preview:", texts_has("预览模式 · 不保存密钥"))
ui.tap(text="聊天")
time.sleep(1.5)
send_chat("hello")
print("  preview reply:", texts_has("我在呀", "今天想聊点什么", "辛苦啦"))

print("== 6) cloud: config mock + send + 401 ==")
ui.tap(text="设置")
time.sleep(1.3)
ui.sh("input swipe 540 1900 540 500 500")
time.sleep(0.7)
ui.sh("input swipe 540 1900 540 600 500")
time.sleep(0.9)
tap_switch("使用云端接口")
time.sleep(1.2)
eds = [n for n in ui.nodes() if "EditText" in n["cls"]]
print("  editTexts:", [(e["cls"], e["bounds"]) for e in eds])
if len(eds) >= 3:
    # 密钥（第 1 个）
    ui.tap_xy(*eds[0]["center"])
    time.sleep(0.7)
    clear_type("sk-mock-123456", dels=30)
    time.sleep(0.3)
    key("KEYCODE_BACK")
    time.sleep(0.7)
    # 地址（第 2 个）
    eds = [n for n in ui.nodes() if "EditText" in n["cls"]]
    ui.tap_xy(*eds[1]["center"])
    time.sleep(0.7)
    clear_type("http://10.0.2.2:8769/chat/completions", dels=70)
    time.sleep(0.3)
    key("KEYCODE_BACK")
    time.sleep(0.8)
ui.tap(text="保存密钥")
time.sleep(1.5)
print("  saved:", texts_has("已配置 · 云端模式"))
ui.tap(text="测试连接")
time.sleep(3.0)
print("  test:", texts_has("连接成功", "连接失败"))
ui.shot("85-api33-ai-tested.png")
ui.tap(text="聊天")
time.sleep(1.5)
send_chat("hello")
print("  cloud reply:", texts_has("（云端mock）嗨，我在。"))
send_chat("mock-401", wait_ms=2500)
print("  401:", texts_has("发送失败", "密钥无效", "重试"))
ui.shot("86-api33-chat-401.png")
ui.sh("input keyevent KEYCODE_BACK")
time.sleep(0.8)

print("== 7) overlay (API 33) ==")
ui.sh("appops set com.focuspet SYSTEM_ALERT_WINDOW allow")
ui.tap(text="设置")
time.sleep(1.3)
ui.sh("input swipe 540 1900 540 500 500")
time.sleep(0.8)
ui.sh("input swipe 540 800 540 1300 400")
time.sleep(0.9)
print("  overlay section:", texts_has("桌面宠物", "显示在桌面", "已授权悬浮窗"))
if tap_switch("显示在桌面"):
    time.sleep(2.5)
    ui.sh("input keyevent KEYCODE_HOME")
    time.sleep(1.8)
    ui.shot("87-api33-overlay-home.png")
    print("  overlay notif:", "1003" in ui.sh("dumpsys notification --noredact | grep 'pkg=com.focuspet' | grep -o 'id=1003' | head -1"))
    ui.tap_xy(890, 1480)
    time.sleep(2.0)
    print("  back to app:", texts_has("桌面宠物", "显示在桌面", "设置"))

print("== 8) theme cassette quick check ==")
# 当前在设置（桌面宠物/界面风格附近），点磁带未来
ui.sh("input swipe 540 1500 540 900 400")
time.sleep(0.9)
if ui.tap(text="磁带未来"):
    time.sleep(1.2)
    ui.tap(text="专注")
    time.sleep(1.4)
    ui.shot("88-api33-cassette-focus.png")
    print("  cassette focus:", texts_has("正常 · 待机", "开始专注"))
print("DONE")
