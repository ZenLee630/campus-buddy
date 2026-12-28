# -*- coding: utf-8 -*-
"""API 33 补跑：云端配置 → 测试连接 → 云端回复 → 401 分支。"""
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
    return [t for t in ui.texts() if any(k in t for k in kws)]


ui.sh("am start -n com.focuspet/.MainActivity")
time.sleep(5)
ui.tap(text="设置")
time.sleep(1.4)
ui.sh("input swipe 540 1900 540 500 500")
time.sleep(0.8)
ui.sh("input swipe 540 1900 540 600 500")
time.sleep(1.0)
print("ai section:", texts_has("使用云端接口", "预览模式", "未配置", "已配置"))
tap_switch("使用云端接口")
time.sleep(1.3)
print("toggled:", texts_has("未配置密钥 · 云端模式", "已配置 · 云端模式", "预览模式"))
eds = [n for n in ui.nodes() if "EditText" in n["cls"]]
print("editTexts:", [e["bounds"] for e in eds])
if len(eds) >= 3:
    ui.tap_xy(*eds[0]["center"])
    time.sleep(0.8)
    clear_type("sk-mock-123456", dels=30)
    time.sleep(0.3)
    key("KEYCODE_BACK")
    time.sleep(0.8)
    eds = [n for n in ui.nodes() if "EditText" in n["cls"]]
    ui.tap_xy(*eds[1]["center"])
    time.sleep(0.8)
    clear_type("http://10.0.2.2:8769/chat/completions", dels=70)
    time.sleep(0.3)
    key("KEYCODE_BACK")
    time.sleep(0.9)
print("filled:", texts_has("10.0.2.2", "sk-", "未配置", "已配置"))
ui.tap(text="保存密钥")
time.sleep(1.6)
print("saved:", texts_has("已配置 · 云端模式"))
ui.tap(text="测试连接")
time.sleep(3.2)
print("test:", texts_has("连接成功", "连接失败"))
ui.shot("85-api33-ai-tested.png")
ui.tap(text="聊天")
time.sleep(1.6)
send_chat("hello")
print("cloud reply:", texts_has("（云端mock）嗨，我在。"))
send_chat("mock-401", wait_ms=2800)
print("401:", texts_has("发送失败", "密钥无效", "重试"))
ui.shot("86-api33-chat-401.png")
ui.sh("input keyevent KEYCODE_BACK")
time.sleep(0.8)
print("DONE")
