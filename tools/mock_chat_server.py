# -*- coding: utf-8 -*-
"""本地 mock 的 OpenAI 兼容 /chat/completions 服务，给模拟器上的原生 App 验收云端聊天路径用。

用法：
  python mock_chat_server.py [端口，默认 8769]
模拟器里的验收：
  - 设置 → AI 聊天：打开「使用云端接口」；接口地址填 http://10.0.2.2:8769/chat/completions；
    密钥随便填一个 8 位以上的（如 sk-mock-123456）；点「测试连接」/ 聊天即可。
  - 请求会追加写进同目录 requests.log（每行一个 JSON：时间、messages、模型等），
    用来核对：system 是否含「人设 + 形态 / 等级 / 今日完成」、是否带了最近 12 条上下文、有没有长期记忆残留。
回复带「（云端mock）」前缀，方便和预览模式的本地演示回复区分。
"""
import json
import sys
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8769
LOG = Path(__file__).with_name("requests.log")

REPLIES = {
    "今天有点累": "（云端mock）辛苦啦，先喝口水歇一歇，栗子陪着你。",
    "陪我专注": "（云端mock）好呀，挑一个番茄开始吧，我在计时里守着你。",
    "夸夸我": "（云端mock）你已经很棒啦，能坐下来开始就已经赢了一半。",
    "在吗": "（云端mock）在呢，怎么啦？",
    "你好": "（云端mock）你好呀，今天想聊点什么？",
    "ping": "OK",
}


def last_user_text(messages):
    for m in reversed(messages):
        if m.get("role") == "user":
            return str(m.get("content", "")).strip()
    return ""


# 错误分支触发词（验收 401 / 429 / 5xx / 格式错 用）：把用户消息原样发成这些词即可。
ERROR_TRIGGERS = {
    "mock-401": (401, '{"error":{"message":"mock invalid api key"}}', "application/json"),
    "mock-429": (429, '{"error":{"message":"mock rate limited"}}', "application/json"),
    "mock-500": (500, '{"error":{"message":"mock server error"}}', "application/json"),
    # 200 但不是合法 chat/completions 结构：触发 App 的「返回格式异常」分支
    "mock-format": (200, '{"choices":[]}', "application/json"),
}


def reply_for(messages):
    last_user = last_user_text(messages)
    low = last_user.lower()
    if low in ("ping", "hi", "hello"):
        return "OK" if low == "ping" else "（云端mock）嗨，我在。"
    if last_user in REPLIES:
        return REPLIES[last_user]
    for key, val in REPLIES.items():
        if key != "ping" and key in last_user:
            return val
    if "记住" in last_user:
        return "（云端mock）好，我记下了。"
    return "（云端mock）嗯嗯，栗子在听，你接着说。"


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass

    def do_OPTIONS(self):
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "*")
        self.send_header("Access-Control-Allow-Methods", "POST, OPTIONS")
        self.end_headers()

    def do_POST(self):
        n = int(self.headers.get("Content-Length") or 0)
        raw = self.rfile.read(n) if n else b"{}"
        try:
            body = json.loads(raw.decode("utf-8", errors="replace"))
        except Exception:
            body = {"_raw": raw.decode("utf-8", errors="replace")}
        messages = body.get("messages") or []
        record = {
            "ts": time.strftime("%Y-%m-%d %H:%M:%S"),
            "path": self.path,
            "auth": "Bearer ***" if self.headers.get("Authorization") else "",
            "model": body.get("model"),
            "max_tokens": body.get("max_tokens"),
            "temperature": body.get("temperature"),
            "stream": body.get("stream"),
            "messages": messages,
        }
        with LOG.open("a", encoding="utf-8") as f:
            f.write(json.dumps(record, ensure_ascii=False) + "\n")
        if not self.path.rstrip("/").endswith("/chat/completions"):
            self.send_response(404)
            self.end_headers()
            self.wfile.write(b'{"error":{"message":"not found"}}')
            return
        trigger = last_user_text(messages).lower()
        if trigger in ERROR_TRIGGERS:
            code, body, ctype = ERROR_TRIGGERS[trigger]
            out = body.encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", ctype + "; charset=utf-8")
            self.send_header("Content-Length", str(len(out)))
            self.end_headers()
            self.wfile.write(out)
            return
        content = reply_for(messages)
        out = json.dumps({
            "id": "chatcmpl-mock",
            "object": "chat.completion",
            "model": body.get("model") or "deepseek-chat",
            "choices": [{"index": 0, "message": {"role": "assistant", "content": content}, "finish_reason": "stop"}],
            "usage": {"prompt_tokens": 0, "completion_tokens": 0, "total_tokens": 0},
        }, ensure_ascii=False).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(out)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(out)


if __name__ == "__main__":
    srv = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    print(f"mock chat server on http://127.0.0.1:{PORT} (emulator: http://10.0.2.2:{PORT}/chat/completions)")
    srv.serve_forever()
