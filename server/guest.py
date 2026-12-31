"""Was Gäste von der Bibliothek sehen: nur die hier genannten Angaben, nie Notizen, Namen oder Verleihe."""
import base64
import binascii
import hashlib
import json
import re
from collections import namedtuple
from pathlib import Path

File = namedtuple("File", "data kind")

FOLDER = Path(__file__).parent / "guest"
PAGE = {"/gast": ("index.html", "text/html; charset=utf-8"),
        "/einladung": ("invite.html", "text/html; charset=utf-8"),
        "/gast/guest.css": ("guest.css", "text/css; charset=utf-8"),
        "/gast/guest.js": ("guest.js", "text/javascript; charset=utf-8"),
        "/gast/powered_by_bgg.png": ("powered_by_bgg.png", "image/png")}
# Bilder kommen von BoardGameGeek und anderen Quellen, eigene Fotos als blob: vom Familienserver.
HEADERS = [("Content-Security-Policy", "default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; "
                                       "img-src 'self' https: blob:; base-uri 'none'; form-action 'none'; "
                                       "frame-ancestors 'none'"),
           ("Referrer-Policy", "no-referrer"), ("X-Robots-Tag", "noindex, nofollow"),
           ("Cross-Origin-Opener-Policy", "same-origin"), ("Cross-Origin-Resource-Policy", "same-origin"),
           ("Permissions-Policy", "camera=(), geolocation=(), microphone=()")]
PHOTO = "data:image/jpeg;base64,"
BGG = "https://boardgamegeek.com/boardgame/"
WIKIPEDIA = "https://de.wikipedia.org/wiki/"
NUMBERS = ["minPlayers", "maxPlayers", "minMinutes", "maxMinutes", "minAge", "complexity"]
# Dieselben Namen wie Category in der App; die allgemeinen stehen dort wie hier hinten.
CATEGORIES = {
    "BOARD": "Brettspiel", "CARDS": "Kartenspiel", "TRICK_TAKING": "Stichspiel", "DICE": "Würfelspiel",
    "TILES": "Legespiel", "PEN": "Zettel und Stift", "DECK_BUILDING": "Deckbau", "BLUFF": "Bluffspiel",
    "PUSH_LUCK": "Zocken", "RACE": "Rennspiel", "CHILDREN": "Kinderspiel", "PARTY": "Partyspiel",
    "DEXTERITY": "Geschicklichkeit", "REACTION": "Aktion und Reaktion", "MEMO": "Memo-Spiel", "CRIME": "Krimispiel",
    "ESCAPE": "Escape-Spiel", "ROLE_PLAYING": "Rollenspiel", "COLLECTION": "Spielesammlung",
    "GAMBLING": "Glücksspiel", "TRAVEL": "Reisespiel", "OUTDOOR": "Outdoor-Spiel", "HYBRID": "Hybridspiel",
    "EXPANSION": "Erweiterung", "STRATEGY": "Strategie", "LOGIC": "Logik und Rätsel", "MEMORY": "Gedächtnis",
    "QUIZ": "Quiz und Wissen", "WORDS": "Wörter", "NUMBERS": "Rechnen", "LEARNING": "Lernspiel",
    "COMMUNICATION": "Kommunikation", "CREATIVE": "Kreativität", "MOVEMENT": "Bewegung", "FANTASY": "Fantasy"}
GENERIC = {"BOARD", "CARDS", "DICE", "TILES"}


def page(path):
    name, kind = PAGE[path]
    return File((FOLDER / name).read_bytes(), kind)


def public_id(game_id):
    return hashlib.sha256(game_id.encode()).hexdigest()[:16]


def text(value, longest):
    return value[:longest] if isinstance(value, str) and value.strip() else None


def games(db):
    """Alle Spiele, die noch da sind. Die Daten stammen von den Handys und gelten als ungeprüft."""
    lent = {row[0] for row in db.execute("SELECT id FROM records WHERE type = 'loan' AND data IS NOT NULL")}
    found = []
    for game_id, data in db.execute("SELECT id, data FROM records WHERE type = 'game' AND data IS NOT NULL"):
        game = json.loads(data)
        title = text(game.get("title"), 300)
        if title is None or game.get("givenAwayAt") is not None:
            continue
        shown = {"id": public_id(game_id), "title": title, "lent": game_id in lent,
                 "cooperative": game.get("cooperative") is True, "bestPlayers": text(game.get("bestPlayers"), 50),
                 "categories": categories(game.get("categories"))}
        for name in NUMBERS:
            value = game.get(name)
            shown[name] = value if type(value) in (int, float) and 0 < value < 100_000 else None
        cover = game.get("coverUrl")
        if isinstance(cover, str) and cover.startswith(PHOTO):
            shown["photo"] = True
        elif isinstance(cover, str) and cover.startswith("https://") and len(cover) < 2000:
            shown["cover"] = cover
        bgg_id = game.get("bggId")
        if type(bgg_id) is int and bgg_id > 0:
            shown["bgg"] = BGG + str(bgg_id)
        source = game.get("descriptionUrl")
        source = source if isinstance(source, str) else ""
        shown["description"] = text(game.get("description"), 20_000)
        shown["english"] = source.startswith(BGG)
        shown["wikipedia"] = source if source.startswith(WIKIPEDIA) else None
        found.append({key: value for key, value in shown.items() if value not in (None, False, [])})
    return found


def categories(stored):
    names = [name for name in CATEGORIES if name in stored.split(",")] if isinstance(stored, str) else []
    return [CATEGORIES[name] for name in sorted(names, key=lambda name: name in GENERIC)]


def photo(db, wanted):
    """Ein eigenes Foto als JPEG; None, wenn es keines gibt."""
    if not re.fullmatch(r"[0-9a-f]{16}", wanted):
        return None
    for game_id, data in db.execute("SELECT id, data FROM records WHERE type = 'game' AND data IS NOT NULL"):
        if public_id(game_id) == wanted:
            game = json.loads(data)
            cover = game.get("coverUrl")
            if game.get("givenAwayAt") is not None or not isinstance(cover, str) or not cover.startswith(PHOTO):
                return None
            try:
                image = base64.b64decode(cover.removeprefix(PHOTO), validate=True)
            except binascii.Error:
                return None
            return File(image, "image/jpeg") if image.startswith(b"\xff\xd8\xff") else None
    return None
