# -*- coding: utf-8 -*-
"""验收：云端错误分支（mock-401 / mock-429 / mock-format / mock-500）在聊天页的 UI 表现。"""
import sys
import time

import ui


def send(text, wait_ms=2200):
    ed = ui.find(cls="EditText")
    if not ed:
        print("  [ERR] no EditText")
        return
    ui.tap_xy(*ed["center"])
    time.sleep(0.7)
    ui.text_input(text)
    time.sleep(0.5)
    # 发送按钮：空文本的 Button（键盘开着时在输入框右侧）
    btns = [n for n in ui.nodes() if "Button" in n["cls"] and not n["text"] and n["clickable"]]
    if not btns:
        print("  [ERR] no send button")
        return
    # 取最靠下的那个（发送）或最靠右的
    b = sorted(btns, key=lambda n: (n["center"][1], n["center"][0]))[-1]
    ui.tap_xy(*b["center"])
    time.sleep(wait_ms / 1000.0)
    ts = ui.texts()
    hit = [t for t in ts if "发送失败" in t or "重试" in t or "输入中" in t]
    print(f"  [{text}] -> " + " | ".join(hit))


if __name__ == "__main__":
    # 先收起输入法，回到聊天页
    ui.sh("input keyevent KEYCODE_BACK")
    time.sleep(0.8)
    for case in ["mock-401", "mock-429", "mock-format", "mock-500"]:
        send(case)
    ui.shot("63-chat-error-branches.png")
