# -*- coding: utf-8 -*-
"""小工具：用 uiautomator dump + adb 做模拟器 UI 验收（点文字 / 输入 / 截图 / 等）。"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ADB = r"C:\tools\android-sdk\platform-tools\adb.exe"
PKG = "com.focuspet"
SHOTS = r"C:\Users\sora\Documents\deepseek-harness\default-workspace\focuspet\native-shots\v32"


def adb(*args, timeout=30):
    r = subprocess.run([ADB, *args], capture_output=True, timeout=timeout)
    return r.stdout.decode("utf-8", errors="replace")


def sh(cmd, timeout=30):
    return adb("shell", cmd, timeout=timeout)


def dump_xml():
    for _ in range(3):
        sh("uiautomator dump /sdcard/ui.xml")
        xml = sh("cat /sdcard/ui.xml")
        if xml.strip().startswith("<?xml"):
            return xml
        time.sleep(0.5)
    return ""


def nodes(xml=None):
    xml = xml if xml is not None else dump_xml()
    if not xml.strip():
        return []
    xml = re.sub(r"&(?!amp;|lt;|gt;|quot;|apos;|#)", "&amp;", xml)
    try:
        root = ET.fromstring(xml)
    except Exception:
        return []
    out = []
    for n in root.iter("node"):
        b = n.attrib.get("bounds", "")
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b)
        if not m:
            continue
        out.append({
            "text": n.attrib.get("text", ""),
            "desc": n.attrib.get("content-desc", ""),
            "cls": n.attrib.get("class", ""),
            "clickable": n.attrib.get("clickable") == "true",
            "bounds": tuple(int(x) for x in m.groups()),
            "center": ((int(m.group(1)) + int(m.group(3))) // 2, (int(m.group(2)) + int(m.group(4))) // 2),
        })
    return out


def texts():
    return [n["text"] for n in nodes() if n["text"]]


def find(text=None, cls=None, desc=None, contains=False, index=0):
    ns = nodes()
    hits = []
    for n in ns:
        if text is not None:
            t = n["text"]
            if (text in t) if contains else (t == text):
                hits.append(n)
                continue
        if cls is not None and cls in n["cls"]:
            if text is None:
                hits.append(n)
        if desc is not None and n["desc"] == desc:
            hits.append(n)
    if len(hits) <= index:
        return None
    return hits[index]


def tap(text=None, cls=None, contains=False, index=0, x=None, y=None):
    if x is not None and y is not None:
        sh(f"input tap {x} {y}")
        return True
    n = find(text=text, cls=cls, contains=contains, index=index)
    if not n:
        print(f"[tap] not found: text={text!r} cls={cls!r}")
        return False
    sh(f"input tap {n['center'][0]} {n['center'][1]}")
    return True


def tap_xy(x, y):
    sh(f"input tap {x} {y}")


def shot(name):
    os.makedirs(SHOTS, exist_ok=True)
    path = os.path.join(SHOTS, name)
    with open(path, "wb") as f:
        subprocess.run([ADB, "exec-out", "screencap", "-p"], stdout=f, timeout=30)
    return path


def text_input(value, clear=True):
    """往当前焦点输入框输入 ASCII 文本（adb input text 不支持中文；中文用剪贴板或直接 UI 点选）。"""
    if clear:
        sh("input keyevent KEYCODE_MOVE_END")
        for _ in range(40):
            sh("input keyevent KEYCODE_DEL")
    safe = value.replace(" ", "%s")
    sh(f"input text '{safe}'")


def wait(sec):
    time.sleep(sec)


def show():
    for t in texts():
        print("  |", t)


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else "texts"
    if cmd == "texts":
        show()
    elif cmd == "shot":
        print(shot(sys.argv[2]))
    elif cmd == "tap":
        print(tap(text=sys.argv[2], contains=len(sys.argv) > 3 and sys.argv[3] == "c"))
    elif cmd == "tapxy":
        tap_xy(int(sys.argv[2]), int(sys.argv[3]))
    elif cmd == "nodes":
        for n in nodes():
            if n["text"] or n["clickable"]:
                print(f"  {n['text']!r:42} {n['cls'].split('.')[-1]:14} {n['bounds']} click={n['clickable']}")
