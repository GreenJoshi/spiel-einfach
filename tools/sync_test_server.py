#!/usr/bin/env python3
"""Testserver für docs/sync-api.md: ohne HTTPS, Daten nur im Arbeitsspeicher. Nicht für den echten Betrieb.

Start: python3 tools/sync_test_server.py [Port]   (Schlüssel: test-key-0123456789)
Im Android-Emulator ist der Rechner unter http://10.0.2.2:<Port> erreichbar.
"""
import hmac
import json
import sys
import threading
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

KEY = "test-key-0123456789"
MAX_BYTES = 10 * 1024 * 1024
LIBRARY = str(uuid.uuid4())
lock = threading.Lock()
records = {}  # (type, id) -> (revision, Eintrag)
revision = 0


def sync(since, changes):
    global revision
    with lock:
        for change in changes:
            key = (change["type"], change["id"])
            if key not in records or change["updatedAt"] > records[key][1]["updatedAt"]:
                revision += 1
                records[key] = (revision, change)
        newer = sorted((r for r in records.values() if r[0] > since), key=lambda r: r[0])
        return {"library": LIBRARY, "revision": revision, "changes": [entry for _, entry in newer]}


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        size = int(self.headers.get("Content-Length", 0))
        if size > MAX_BYTES:
            return self.reply(413, {})
        body = self.rfile.read(size)
        if not hmac.compare_digest(self.headers.get("Authorization", "").encode(), f"Bearer {KEY}".encode()):
            return self.reply(401, {})
        if self.path != "/v1/sync":
            return self.reply(404, {})
        try:
            request = json.loads(body)
            answer = sync(int(request["since"]), request["changes"])
        except (ValueError, KeyError, TypeError):
            return self.reply(400, {})
        self.reply(200, answer)

    def reply(self, status, content):
        data = json.dumps(content).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8765
    ThreadingHTTPServer(("127.0.0.1", port), Handler).serve_forever()
