# -*- coding: utf-8 -*-
"""用本机已配置的 DeepSeek API key 做一次最小连通性检查（key 读自 qq-bridge/config.json → webSearch.apiKey，不打印）。

用法：python check_real_key.py [model]
输出：status / 返回 model / 回复前 60 字 / 可用模型列表；不显示 key。
"""
import io
import json
import sys
import urllib.error
import urllib.request

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8")
CFG = r"C:\Users\sora\Documents\deepseek-harness\qq-bridge\config.json"
BASE = "https://api.deepseek.com"


def main():
    model = sys.argv[1] if len(sys.argv) > 1 else "deepseek-chat"
    key = json.load(open(CFG, encoding="utf-8"))["webSearch"]["apiKey"]
    print(f"key: len={len(key)} {key[:3]}…{key[-3:]}（不显示全文）")
    body = json.dumps({
        "model": model,
        "messages": [{"role": "user", "content": "ping"}],
        "max_tokens": 16,
        "temperature": 0,
        "stream": False,
    }).encode()
    req = urllib.request.Request(
        f"{BASE}/chat/completions",
        data=body,
        headers={"Content-Type": "application/json", "Authorization": f"Bearer {key}"},
    )
    try:
        r = urllib.request.urlopen(req, timeout=25)
        d = json.loads(r.read().decode())
        msg = (d.get("choices") or [{}])[0].get("message", {}).get("content", "")
        print(f"chat: HTTP {r.status}  model={d.get('model')}  reply={str(msg)[:60]!r}")
    except urllib.error.HTTPError as e:
        print(f"chat: HTTP {e.code}  {e.read().decode()[:160]}")
        return 1
    try:
        req = urllib.request.Request(f"{BASE}/models", headers={"Authorization": f"Bearer {key}"})
        r = urllib.request.urlopen(req, timeout=15)
        d = json.loads(r.read().decode())
        print("models:", [x.get("id") for x in d.get("data", [])])
    except Exception as e:
        print("models:", str(e)[:120])
    return 0


if __name__ == "__main__":
    sys.exit(main())
