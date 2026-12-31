"""Hält die neueste App-Version bereit. Ob sie echt ist, prüft Android an der Unterschrift der APK."""
import hashlib
import json
import os
import re
import zipfile
import zlib
from pathlib import Path

MAX_BYTES = 200 * 1024 * 1024
KEEP = 3
NEWS = "assets/neuigkeiten.json"
MAX_NEWS = 20_000


def read_news(apk):
    """Was neu ist, steht in der APK selbst. Fehlt es, gibt es das Update trotzdem."""
    try:
        with zipfile.ZipFile(apk) as content, content.open(NEWS) as file:
            raw = file.read(MAX_NEWS + 1)
        news = json.loads(raw) if len(raw) <= MAX_NEWS else None
        return news if isinstance(news, list) else None
    except (KeyError, ValueError, OSError, RuntimeError, NotImplementedError, zipfile.BadZipFile, zlib.error):
        return None


class Updates:
    def __init__(self, folder: Path):
        self.folder = folder / "updates"

    def _codes(self):
        return sorted(int(path.stem) for path in self.folder.glob("*.json") if path.stem.isdigit())

    def latest(self):
        codes = self._codes()
        return json.loads((self.folder / f"{codes[-1]}.json").read_text()) if codes else None

    def file(self, code):
        """Liefert None, wenn es diese Version nicht gibt."""
        path = self.folder / f"{int(code)}.apk" if re.fullmatch(r"[1-9][0-9]{0,8}", code) else None
        return path if path and path.is_file() else None

    def add(self, code, name, source):
        if not re.fullmatch(r"[1-9][0-9]{0,8}", code) or not re.fullmatch(r"[0-9A-Za-z.\-]{1,30}", name):
            raise ValueError("Versionsnummer oder Versionsname stimmt nicht.")
        latest = self.latest()
        if latest and int(code) <= latest["versionCode"]:
            raise ValueError(f"Auf dem Server liegt schon Version {latest['versionCode']}.")
        self.folder.mkdir(parents=True, exist_ok=True)
        target, part = self.folder / f"{code}.apk", self.folder / "upload.part"
        size, digest, start = 0, hashlib.sha256(), b""
        try:
            with part.open("wb") as out:
                while block := source.read(1024 * 1024):
                    start = start or block[:4]
                    size += len(block)
                    if size > MAX_BYTES:
                        raise ValueError("Die Datei ist zu groß.")
                    digest.update(block)
                    out.write(block)
            if start != b"PK\x03\x04":
                raise ValueError("Das ist keine APK.")
            os.replace(part, target)
        finally:
            part.unlink(missing_ok=True)
        # Erst jetzt sichtbar, wenn die Datei vollständig da ist.
        info = {"versionCode": int(code), "versionName": name, "size": size, "sha256": digest.hexdigest()}
        if news := read_news(target):
            info["news"] = news
        (self.folder / f"{code}.json").write_text(json.dumps(info))
        for old in self._codes()[:-KEEP]:
            (self.folder / f"{old}.json").unlink()
            (self.folder / f"{old}.apk").unlink(missing_ok=True)
        return info

    def remove(self, code):
        """Zieht eine Version zurück; Handys, die sie schon haben, behalten sie."""
        if self.file(code) is None:
            return False
        (self.folder / f"{int(code)}.json").unlink(missing_ok=True)
        (self.folder / f"{int(code)}.apk").unlink()
        return True
