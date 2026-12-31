"""Fragt BoardGameGeek mit dem Token der Familie ab und merkt sich die Antworten.

Die Handys bekommen den Token nie zu sehen. Gespeicherte Antworten liegen in einer eigenen Datei und
gehören nicht zur Sicherung, sie lassen sich jederzeit neu holen.
"""
import contextlib
import os
import re
import sqlite3
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ElementTree
from pathlib import Path

BASE = os.environ.get("BGG_URL", "https://boardgamegeek.com/xmlapi2")
MAX_IDS = 20  # Mehr nimmt BGG nicht auf einmal an
MAX_QUERY = 100
MAX_BYTES = 5 * 1024 * 1024
DAY = 24 * 60 * 60
KEEP_GAME = 30 * DAY
KEEP_SEARCH = 7 * DAY
PAUSE = 2  # Sekunden zwischen zwei Abfragen
PAUSE_AFTER_REFUSAL = 60
MAX_WAIT = 6  # So lange darf eine Anfrage auf andere warten, sonst blockiert sie den Abgleich
TIMEOUT = 8


class Unavailable(Exception):
    """status sagt dem Handy, ob es sich lohnt, es gleich noch einmal zu versuchen."""

    def __init__(self, status):
        super().__init__(status)
        self.status = status


class NoRedirect(urllib.request.HTTPRedirectHandler):
    """Eine Weiterleitung bekäme sonst den Token mitgeschickt."""

    def redirect_request(self, *args, **kwargs):
        return None


class Bgg:
    def __init__(self, folder: Path):
        self.token_file = folder / "bgg-token"
        self.cache = folder / "bgg-cache.db"
        self.opener = urllib.request.build_opener(NoRedirect)
        self.lock = threading.Lock()
        self.next_request = 0.0

    # --- Token ---

    def token(self):
        try:
            return self.token_file.read_text().strip()
        except FileNotFoundError:
            return ""

    def save_token(self, token):
        if not re.fullmatch(r"[\x21-\x7E]{16,500}", token):
            raise ValueError
        self.token_file.write_text(token)
        self.token_file.chmod(0o600)

    # --- Abfragen ---

    def things(self, ids):
        """Liefert die Spiele als XML; was BGG nicht kennt, fehlt."""
        known = self._load("thing", ids)
        now = time.time()
        missing = [i for i in ids if i not in known or known[i][1] < now - KEEP_GAME]
        if missing:
            try:
                root = self._fetch("thing", id=",".join(missing), stats="1")
                found = {item.get("id"): ElementTree.tostring(item, encoding="unicode")
                         for item in root.findall("item")}
                fresh = {i: found.get(i, "") for i in missing}
                self._store("thing", fresh)
                known.update({i: (xml, now) for i, xml in fresh.items()})
            except Unavailable:
                if any(i not in known for i in missing):
                    raise
                # Sonst reicht der ältere Stand.
        return "<items>" + "".join(known[i][0] for i in ids) + "</items>"

    def search(self, query):
        key = " ".join(query.lower().split())
        known = self._load("search", [key]).get(key)
        if known is None or known[1] < time.time() - KEEP_SEARCH:
            try:
                known = (ElementTree.tostring(self._fetch("search", type="boardgame", query=key),
                                              encoding="unicode"), 0)
                self._store("search", {key: known[0]})
            except Unavailable:
                if known is None:
                    raise
        return known[0]

    def _fetch(self, name, **parameters):
        token = self.token()
        if not token:
            raise Unavailable(503)
        request = urllib.request.Request(f"{BASE}/{name}?{urllib.parse.urlencode(parameters)}", headers={
            "Authorization": f"Bearer {token}", "User-Agent": "BoardGameLibrary/1.0 (private server)"})
        if not self.lock.acquire(timeout=MAX_WAIT):
            raise Unavailable(429)
        try:
            wait = self.next_request - time.monotonic()
            if wait > PAUSE:
                raise Unavailable(429)
            if wait > 0:
                time.sleep(wait)
            pause = PAUSE
            try:
                with self.opener.open(request, timeout=TIMEOUT) as response:
                    body = response.read(MAX_BYTES + 1)
            except urllib.error.HTTPError as error:
                error.close()
                print("BoardGameGeek antwortet mit", error.code, flush=True)
                if error.code == 429:
                    pause = PAUSE_AFTER_REFUSAL
                raise Unavailable(429 if error.code == 429 else 502) from None
            except OSError:
                raise Unavailable(502) from None
            finally:
                self.next_request = time.monotonic() + pause
        finally:
            self.lock.release()
        # Eigene Entitäten braucht BGG nicht, sie könnten beim Lesen den Speicher füllen.
        if len(body) > MAX_BYTES or b"<!DOCTYPE" in body or b"<!ENTITY" in body:
            raise Unavailable(502)
        try:
            root = ElementTree.fromstring(body)
        except ElementTree.ParseError:
            raise Unavailable(502) from None
        if root.tag != "items":
            raise Unavailable(502)
        return root

    # --- Zwischenspeicher ---

    @contextlib.contextmanager
    def _database(self):
        connection = sqlite3.connect(self.cache, timeout=20)
        try:
            with connection:
                connection.execute("CREATE TABLE IF NOT EXISTS answers (kind TEXT, key TEXT, xml TEXT NOT NULL, "
                                   "fetched REAL NOT NULL, PRIMARY KEY (kind, key))")
                yield connection
        finally:
            connection.close()

    def _load(self, kind, keys):
        with self._database() as db:
            rows = [(key, db.execute("SELECT xml, fetched FROM answers WHERE kind = ? AND key = ?",
                                     (kind, key)).fetchone()) for key in keys]
        return {key: row for key, row in rows if row}

    def _store(self, kind, answers):
        now = time.time()
        with self._database() as db:
            db.execute("DELETE FROM answers WHERE kind = 'search' AND fetched < ?", (now - KEEP_SEARCH,))
            db.executemany("INSERT OR REPLACE INTO answers VALUES (?, ?, ?, ?)",
                           [(kind, key, xml, now) for key, xml in answers.items()])


def parse_ids(text):
    """Liefert None, wenn die Anfrage nicht stimmt."""
    ids = list(dict.fromkeys(text.split(",")))
    valid = len(ids) <= MAX_IDS and all(re.fullmatch(r"[1-9][0-9]{0,8}", i) for i in ids)
    return ids if valid else None
