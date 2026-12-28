# -*- coding: utf-8 -*-
"""3 分钟演示录屏脚本（API 34 模拟器）：专注 1 分钟 → 完成卡片 → 统计 → 四主题 → 聊天（云端 / 预览）→ 桌宠。

关于 v3.2 / 数据管理 见截图与验收记录；录屏在「点桌宠回 App」处收尾（约 2:50）。
录制：先 `adb shell screenrecord --size 720x1560 --bit-rate 4000000 --time-limit 180 /sdcard/demo.mp4`，
再运行本脚本。
"""
import time

import ui

T0 = time.time()


def mark(msg):
    print(f"[{time.time() - T0:6.1f}s] {msg}", flush=True)


def key(c):
    ui.sh(f"input keyevent {c}")


def wait(s):
    time.sleep(s)


def has(*kws):
    return [t for t in ui.texts() if any(k in t for k in kws)]


def wait_for(*kws, timeout=9.0):
    end = time.time() + timeout
    while time.time() < end:
        hit = has(*kws)
        if hit:
            return hit
        wait(0.55)
    return []


def swipe_up():
    ui.sh("input swipe 540 1900 540 500 500")


def swipe_down():
    ui.sh("input swipe 540 600 540 1600 450")


def tap_switch(label):
    lab = ui.find(text=label)
    if not lab:
        mark(f"ERR no label {label}")
        return False
    ly = lab["center"][1]
    cands = [n for n in ui.nodes() if n["clickable"] and not n["text"] and n["center"][0] > 780 and abs(n["center"][1] - ly) < 70]
    if not cands:
        mark(f"ERR no switch {label}")
        return False
    ui.tap_xy(*cands[0]["center"])
    return True


def send_chat(text, wait_ms=3000):
    ed = ui.find(cls="EditText")
    if not ed:
        mark("ERR no chat input")
        return
    ui.tap_xy(*ed["center"])
    wait(0.8)
    ui.sh("input keyevent KEYCODE_MOVE_END")
    for _ in range(12):
        ui.sh("input keyevent KEYCODE_DEL")
    ui.sh(f"input text '{text}'")
    wait(0.6)
    btns = [n for n in ui.nodes() if "Button" in n["cls"] and not n["text"] and n["clickable"]]
    if not btns:
        mark("ERR no send button")
        return
    b = sorted(btns, key=lambda n: (n["center"][1], n["center"][0]))[-1]
    ui.tap_xy(*b["center"])
    wait(wait_ms / 1000.0)


# 0) 从首页冷启动（每轮开场前重置到专注页）
ui.sh("am force-stop com.focuspet")
wait(0.7)
ui.sh("am start -n com.focuspet/.MainActivity")
wait(4.8)
mark("launch: " + " / ".join(has("一起开始吧", "充满活力", "正常 · 待机", "01:00")))

# 1) 开始专注 → 暂停 → 继续
ui.tap(text="开始专注")
t_start = time.time()
wait(2.4)
mark("focusing: " + " / ".join(has("正常 · 专注中", "充满活力 · 专注中", "别摸鱼", "暂停")))
ui.tap(text="暂停")
wait(1.8)
mark("paused: " + " / ".join(has("已暂停", "继续专注", "放弃本轮")))
ui.tap(text="继续专注")
wait(1.6)
mark("resumed: " + " / ".join(has("专注中", "暂停", "别摸鱼")))

# 2) 切后台，计时继续，再回来
key("KEYCODE_HOME")
wait(2.8)
mark("home (timer keeps running)")
ui.sh("am start -n com.focuspet/.MainActivity")
wait(2.8)
mark("back: " + " / ".join(has("专注中", "00:", "暂停")))

# 3) 等到点 → 完成卡片
while time.time() - t_start < 60.2:
    wait(0.6)
wait_for("先不休息", timeout=9.0)
wait(0.9)
mark("done card: " + " / ".join(has("完成啦", "栗子跳起来了", "经验", "该长休息", "短休 5 分钟", "长休 15 分钟", "先不休息")))
wait(2.4)
ui.tap(text="先不休息")
wait(1.2)

# 4) 统计
ui.tap(text="统计")
wait(2.2)
mark("stats: " + " / ".join(has("今日完成", "今日专注", "连续打卡", "最近记录", "充满活力", "正常 · 待机")))
wait(1.0)

# 5) 四主题：磁带未来 / 液态玻璃 / 回苔藓
ui.tap(text="设置")
wait(1.0)
swipe_up()
wait(0.6)
ui.tap(text="磁带未来")
wait(1.1)
ui.tap(text="专注")
wait(1.9)
mark("cassette: " + " / ".join(has("开始专注")))
wait(0.5)
ui.tap(text="设置")
wait(1.0)
swipe_up()
wait(0.6)
ui.tap(text="液态玻璃")
wait(1.1)
ui.tap(text="专注")
wait(1.9)
wait(0.4)
ui.tap(text="设置")
wait(1.0)
swipe_up()
wait(0.6)
ui.tap(text="苔藓与栗子")
wait(1.0)
ui.tap(text="聊天")
wait(2.2)
mark("chat (moss): " + " / ".join(has("云端 · deepseek-chat", "清空")))

# 6) 云端聊天（mock）
send_chat("hello", wait_ms=2800)
mark("cloud reply: " + " / ".join(has("（云端mock）嗨，我在。", "发送失败")))
wait(0.5)
key("KEYCODE_BACK")
wait(0.7)

# 7) AI 聊天设置：测试连接 → 切预览 → 预览回复
ui.tap(text="设置")
wait(1.0)
swipe_up()
wait(0.5)
swipe_up()
wait(0.5)
ui.tap(text="测试连接")
wait(2.3)
mark("test conn: " + " / ".join(has("连接成功", "连接失败")))
wait(0.5)
swipe_down()
wait(0.7)
tap_switch("使用云端接口")
wait(1.1)
mark("preview mode: " + " / ".join(has("预览模式 · 不保存密钥")))
wait(0.4)
ui.tap(text="聊天")
wait(1.7)
send_chat("hello", wait_ms=2600)
mark("preview reply: " + " / ".join(has("我在呀", "今天想聊点什么")))
wait(0.6)
key("KEYCODE_BACK")
wait(0.7)

# 8) 桌宠：显示在桌面 → 回桌面 → 点回 App
ui.tap(text="设置")
wait(1.0)
swipe_up()
wait(0.6)
if not ui.find(text="显示在桌面"):
    ui.sh("input swipe 540 700 540 1100 350")
    wait(0.7)
mark("pet section: " + " / ".join(has("显示在桌面", "已授权悬浮窗")))
tap_switch("显示在桌面")
wait(2.0)
key("KEYCODE_HOME")
wait(2.8)
mark("home with pet (idle, no bubble)")
wait(1.8)
ui.tap_xy(350, 820)  # 桌宠上次拖动保存的位置 (x=261, y=585) 附近
wait(2.6)
fr = ui.sh("dumpsys window | grep mCurrentFocus | head -1")
mark("tap pet -> focus: " + ("com.focuspet" if "com.focuspet" in fr else fr.strip()[:70]))
mark("END")
