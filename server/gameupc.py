"""Fragt GameUPC mit dem Schlüssel der Familie, welches Spiel zu einem Barcode gehört, und meldet es zurück.

Die Handys bekommen den Schlüssel nie zu sehen. Gespeichert wird hier nichts außer dem Schlüssel.
"""
import collections
import hashlib
import json
import os
import re
import threading
import time
import urllib.error
import urllib.request
from pathlib import Path

from bgg import NoRedirect, Unavailable

BASE = os.environ.get("GAMEUPC_URL", "https://api.gameupc.com/v1")
MAX_BYTES = 5 * 1024 * 1024
MAX_PER_MINUTE = 25  # Der Betreiber bittet, unter etwa 30 zu bleiben; neue Barcodes kosten ihn Geld
TIMEOUT = 20  # Unbekannte Barcodes sucht GameUPC erst im Netz


class GameUpc:
    def __init__(self, folder: Path):
        self.key_file = folder / "gameupc-key"
        self.opener = urllib.request.build_opener(NoRedirect)
        self.lock = threading.Lock()
        self.recent = collections.deque()

    def key(self):
        try:
            return self.key_file.read_text().strip()
        except FileNotFoundError:
            return ""

    def save_key(self, key):
        if not re.fullmatch(r"[\x21-\x7E]{8,500}", key):
            raise ValueError
        self.key_file.touch(0o600)
        self.key_file.write_text(key)

    def find(self, ean):
        return self._fetch(f"upc/{ean}")

    def confirm(self, ean, game, edition=None):
        """Mit der Ausgabe gilt auch das Spiel als bestätigt."""
        # GameUPC möchte Rückmeldungen auseinanderhalten. Die Kennung bleibt gleich und verrät nichts über euch.
        user = hashlib.sha256(b"spiel-einfach:" + self.key().encode()).hexdigest()[:32]
        self._fetch(f"upc/{ean}/bgg_id/{game}" + (f"/version/{edition}" if edition else ""), {"user_id": user})

    def warm_up(self):
        self._fetch("warmup")

    def _fetch(self, path, body=None):
        key = self.key()
        if not key:
            raise Unavailable(503)
        self._count()
        request = urllib.request.Request(
            f"{BASE}/{path}", data=None if body is None else json.dumps(body).encode(),
            headers={"x-api-key": key, "Content-Type": "application/json",
                     "User-Agent": "BoardGameLibrary/1.0 (private server)"})
        try:
            with self.opener.open(request, timeout=TIMEOUT) as response:
                content = response.read(MAX_BYTES + 1)
        except urllib.error.HTTPError as error:
            error.close()
            print("GameUPC antwortet mit", error.code, flush=True)
            raise Unavailable(429 if error.code == 429 else 502) from None
        except OSError:
            raise Unavailable(502) from None
        try:
            answer = json.loads(content) if len(content) <= MAX_BYTES else None
        except (ValueError, RecursionError):
            answer = None
        if not isinstance(answer, dict):
            raise Unavailable(502)
        return answer

    def _count(self):
        now = time.monotonic()
        with self.lock:
            while self.recent and self.recent[0] < now - 60:
                self.recent.popleft()
            if len(self.recent) >= MAX_PER_MINUTE:
                raise Unavailable(429)
            self.recent.append(now)
