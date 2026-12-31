"""Familienserver für "Spiel einfach!", Schnittstelle siehe docs/sync-api.md.

Befehle: serve | add-key NAME | list-keys | remove-key NAME | backup | list-backups | restore DATEI (oder - für die Standardeingabe)
         set-bgg-token (fragt nach dem Token) | set-gameupc-key (fragt nach dem Schlüssel)
         add-update NUMMER NAME (APK über die Standardeingabe)
         list-updates | remove-update NUMMER
         add-guest NAME TAGE (Link und QR-Code zur Gästeseite, läuft nach den Tagen ab) | list-guests | remove-guest NAME
"""
import contextlib
import getpass
import hashlib
import hmac
import ipaddress
import json
import os
import re
import secrets
import sqlite3
import sys
import threading
import time
import urllib.parse
from pathlib import Path

import guest
from bgg import MAX_QUERY, Bgg, Unavailable, parse_ids
from gameupc import GameUpc
from updates import Updates

DATA = Path(os.environ.get("DATA_DIR", "/data"))
DATABASE = DATA / "library.db"
BACKUPS = DATA / "backups"
KEEP_BACKUPS = 14
MAX_BYTES = 10 * 1024 * 1024
MAX_CHANGES = 50_000
MAX_TEXT = 100
MAX_GUESTS = 50
MAX_GUEST_NAME = 40
BARCODE = r"[0-9]{8,14}"
MAX_TIME = 4_102_444_800_000  # 1.1.2100
MAX_WRONG_KEYS = 10
MAX_CLIENTS = 10_000  # Mehr Absender merkt sich der Server nicht, sonst füllen viele falsche Anfragen den Speicher
MAX_GUEST_DAYS = 366
MAX_KEYS = 50  # Handys und offene Einladungen zusammen
INVITE_SECONDS = 24 * 60 * 60
WRONG_KEY_WINDOW = 600  # Sekunden
BGG = Bgg(DATA)
GAMEUPC = GameUpc(DATA)
UPDATES = Updates(DATA)
STATUS = {200: "OK", 400: "Bad Request", 401: "Unauthorized", 404: "Not Found", 405: "Method Not Allowed",
          413: "Content Too Large", 429: "Too Many Requests", 500: "Internal Server Error",
          502: "Bad Gateway", 503: "Service Unavailable",
          409: "Conflict", 410: "Gone", 507: "Insufficient Storage"}


class BadRequest(Exception):
    pass


@contextlib.contextmanager
def database():
    connection = sqlite3.connect(DATABASE, timeout=20, isolation_level=None)
    try:
        yield connection
    finally:
        connection.close()


@contextlib.contextmanager
def transaction(connection):
    """IMMEDIATE: Gleichzeitige Anfragen schreiben nacheinander."""
    connection.execute("BEGIN IMMEDIATE")
    try:
        yield
        connection.execute("COMMIT")
    except BaseException:
        connection.execute("ROLLBACK")
        raise


def set_up():
    BACKUPS.mkdir(parents=True, exist_ok=True)
    with database() as db:
        db.execute("PRAGMA journal_mode = WAL")
        with transaction(db):
            db.execute("CREATE TABLE IF NOT EXISTS state (library TEXT NOT NULL, revision INTEGER NOT NULL)")
            db.execute("CREATE TABLE IF NOT EXISTS keys (name TEXT PRIMARY KEY, hash TEXT NOT NULL)")
            db.execute("CREATE TABLE IF NOT EXISTS guests (name TEXT PRIMARY KEY, hash TEXT NOT NULL, "
                       "expires INTEGER NOT NULL)")
            db.execute("CREATE TABLE IF NOT EXISTS invites (name TEXT PRIMARY KEY, hash TEXT NOT NULL, "
                       "expires INTEGER NOT NULL)")
            db.execute("CREATE TABLE IF NOT EXISTS records (type TEXT NOT NULL, id TEXT NOT NULL, "
                       "updated_at INTEGER NOT NULL, data TEXT, revision INTEGER NOT NULL, PRIMARY KEY (type, id))")
            db.execute("CREATE INDEX IF NOT EXISTS records_revision ON records (revision)")
            if db.execute("SELECT COUNT(*) FROM state").fetchone()[0] == 0:
                db.execute("INSERT INTO state VALUES (?, 0)", (secrets.token_hex(16),))


# --- Abgleich ---

def is_text(value):
    return isinstance(value, str) and 0 < len(value) <= MAX_TEXT


def is_number(value, highest):
    return type(value) is int and 0 <= value <= highest


def reject_constant(name):
    raise BadRequest(name)


def parse(body):
    """Prüft die ganze Anfrage, bevor etwas gespeichert wird."""
    try:
        request = json.loads(body, parse_constant=reject_constant)
    except (ValueError, RecursionError) as error:
        raise BadRequest from error
    if not isinstance(request, dict) or not is_number(request.get("since"), 2 ** 53):
        raise BadRequest
    changes = request.get("changes")
    if not isinstance(changes, list) or len(changes) > MAX_CHANGES:
        raise BadRequest
    rows = []
    for change in changes:
        if not isinstance(change, dict) or not is_text(change.get("type")) or not is_text(change.get("id")) \
                or not is_number(change.get("updatedAt"), MAX_TIME) or not isinstance(change.get("deleted"), bool):
            raise BadRequest
        data = None
        if not change["deleted"]:
            if not isinstance(change.get("data"), dict):
                raise BadRequest
            data = json.dumps(change["data"], ensure_ascii=True, separators=(",", ":"))
        rows.append((change["type"], change["id"], change["updatedAt"], data))
    return request["since"], rows


def sync(since, rows):
    with database() as db, transaction(db):
        library, revision = db.execute("SELECT library, revision FROM state").fetchone()
        for kind, entry_id, updated_at, data in rows:
            changed = db.execute(
                "INSERT INTO records VALUES (?, ?, ?, ?, ?) ON CONFLICT (type, id) DO UPDATE SET "
                "updated_at = excluded.updated_at, data = excluded.data, revision = excluded.revision "
                "WHERE excluded.updated_at > records.updated_at",
                (kind, entry_id, updated_at, data, revision + 1)).rowcount
            revision += changed
        db.execute("UPDATE state SET revision = ?", (revision,))
        changes = []
        for kind, entry_id, updated_at, data in db.execute(
                "SELECT type, id, updated_at, data FROM records WHERE revision > ? ORDER BY revision", (since,)):
            change = {"type": kind, "id": entry_id, "updatedAt": updated_at, "deleted": data is None}
            if data is not None:
                change["data"] = json.loads(data)
            changes.append(change)
        return {"library": library, "revision": revision, "changes": changes}


def offers():
    """Was der Server außer dem Abgleich kann; die App fragt nur danach, was hier steht."""
    offered = {"bgg": bool(BGG.token()), "gameupc": bool(GAMEUPC.key()), "invites": True}
    latest = UPDATES.latest()
    if latest:
        offered["update"] = latest
    return offered


# --- Zugang ---

wrong_keys = {}
wrong_keys_lock = threading.Lock()


def hash_key(key):
    return hashlib.sha256(key.encode("utf-8", "replace")).hexdigest()


def is_allowed(header, guests=False):
    """Familie und Gäste haben getrennte Schlüssel; der eines Gastes öffnet nur die Gästeseite."""
    given = hash_key(header.removeprefix("Bearer ")) if header.startswith("Bearer ") else ""
    with database() as db:
        rows = db.execute("SELECT hash FROM guests WHERE expires > ?", (int(time.time()),)) if guests \
            else db.execute("SELECT hash FROM keys")
        stored = [row[0] for row in rows]
    # Alle vergleichen, damit die Dauer nichts verrät.
    return any([hmac.compare_digest(given, entry) for entry in stored])


def sender(environ):
    """Den letzten Eintrag setzt der eigene Proxy, frühere kann der Absender erfinden."""
    address = environ.get("HTTP_X_FORWARDED_FOR", environ.get("REMOTE_ADDR", "")).split(",")[-1].strip()
    try:
        parsed = ipaddress.ip_address(address)
    except ValueError:
        return "unbekannt"
    # Bei IPv6 hat jeder Anschluss unzählige Adressen, darum zählt das Netz.
    return str(ipaddress.ip_network((parsed, 64), strict=False)) if parsed.version == 6 else str(parsed)


def too_many_wrong_keys(client):
    now = time.monotonic()
    with wrong_keys_lock:
        for address in [a for a, times in wrong_keys.items() if times[-1] < now - WRONG_KEY_WINDOW]:
            del wrong_keys[address]
        if client not in wrong_keys and len(wrong_keys) >= MAX_CLIENTS:
            return True
        recent = [t for t in wrong_keys.get(client, []) if t >= now - WRONG_KEY_WINDOW][-MAX_WRONG_KEYS:]
        wrong_keys[client] = recent + [now]
        if len(recent) < MAX_WRONG_KEYS:  # Danach nicht mehr, sonst füllt ein Angreifer das Protokoll.
            print("Falscher Schlüssel von", client, flush=True)
        return len(recent) >= MAX_WRONG_KEYS


# --- HTTP ---

def handle(environ):
    """Liefert Status und Inhalt. Der Inhalt ist JSON, XML, eine kleine Datei oder, bei einem Update,
    der Pfad der Datei.
    """
    path, method = environ.get("PATH_INFO", ""), environ["REQUEST_METHOD"]
    if path == "/health":
        return 200, {}
    if path in guest.PAGE:  # Die leere Seite; Spiele zeigt sie erst mit dem Schlüssel aus dem Link.
        return (200, guest.page(path)) if method == "GET" else (405, {})
    if path == "/v1/join":  # Hier zählt die Einladung, einen Schlüssel hat das neue Handy noch nicht.
        return handle_join(environ) if method == "POST" else (405, {})
    routes = {"/v1/sync": ("POST", handle_sync), "/v1/bgg/thing": ("GET", handle_thing),
              "/v1/bgg/search": ("GET", handle_search), "/v1/update": ("GET", handle_update),
              "/v1/gameupc/find": ("GET", handle_barcode), "/v1/gameupc/confirm": ("POST", handle_confirm),
              "/v1/gameupc/warmup": ("GET", handle_warm_up),
              "/v1/guests": ("GET", handle_guests), "/v1/guests/add": ("POST", handle_add_guest),
              "/v1/guests/remove": ("POST", handle_remove_guest),
              "/v1/invites/add": ("POST", handle_add_invite), "/v1/invites/remove": ("POST", handle_remove_invite),
              "/v1/guest/games": ("GET", handle_guest_games), "/v1/guest/photo": ("GET", handle_guest_photo)}
    if path not in routes:
        return 404, {}
    expected, action = routes[path]
    if method != expected:
        return 405, {}
    if not is_allowed(environ.get("HTTP_AUTHORIZATION", ""), guests=path.startswith("/v1/guest/")):
        return (429 if too_many_wrong_keys(sender(environ)) else 401), {}
    try:
        return action(environ)
    except BadRequest:
        return 400, {}
    except Unavailable as error:
        return error.status, {}


def handle_sync(environ):
    size = int(environ.get("CONTENT_LENGTH") or 0)
    if size > MAX_BYTES:
        return 413, {}
    return 200, sync(*parse(environ["wsgi.input"].read(size))) | offers()


def parameter(environ, name):
    values = urllib.parse.parse_qs(environ.get("QUERY_STRING", ""), max_num_fields=5).get(name, [])
    if len(values) != 1:
        raise BadRequest(name)
    return values[0]


def handle_thing(environ):
    ids = parse_ids(parameter(environ, "id"))
    if ids is None:
        raise BadRequest
    return 200, BGG.things(ids)


def handle_search(environ):
    query = parameter(environ, "query").strip()
    if not query or len(query) > MAX_QUERY:
        raise BadRequest
    return 200, BGG.search(query)


def number(environ, name, pattern=r"[1-9][0-9]{0,8}"):
    value = parameter(environ, name)
    if not re.fullmatch(pattern, value):
        raise BadRequest(name)
    return value


def handle_barcode(environ):
    return 200, GAMEUPC.find(number(environ, "ean", BARCODE))


def handle_confirm(environ):
    edition = number(environ, "edition") if "edition=" in environ.get("QUERY_STRING", "") else None
    GAMEUPC.confirm(number(environ, "ean", BARCODE), number(environ, "game"), edition)
    return 200, {}


def handle_warm_up(environ):
    GAMEUPC.warm_up()
    return 200, {}


def handle_update(environ):
    file = UPDATES.file(parameter(environ, "version"))
    return (200, file) if file else (404, {})


def handle_guests(environ):
    """Für die Familie: welche Links es gibt. Die Links selbst kennt der Server nicht mehr."""
    with database() as db:
        rows = db.execute("SELECT name, expires FROM guests ORDER BY expires DESC, name")
        return 200, {"guests": [{"name": name, "expires": expires} for name, expires in rows]}


def given_name(environ):
    name = parameter(environ, "name").strip()
    if not name or not name.isprintable():
        raise BadRequest
    return name


def handle_add_guest(environ):
    name, days = given_name(environ), int(number(environ, "days"))
    if len(name) > MAX_GUEST_NAME or days > MAX_GUEST_DAYS:
        raise BadRequest
    try:
        key, expires = create_guest(name, days)
    except NameTaken:
        return 409, {}
    return 200, {"key": key, "expires": expires}


def handle_remove_guest(environ):
    delete_guest(given_name(environ))
    return 200, {}


def handle_add_invite(environ):
    name = given_name(environ)
    if len(name) > MAX_GUEST_NAME:
        raise BadRequest
    try:
        code, expires = create_invite(name)
    except NameTaken:
        return 409, {}
    return 200, {"key": code, "expires": expires}


def handle_remove_invite(environ):
    with database() as db:
        db.execute("DELETE FROM invites WHERE name = ?", (given_name(environ),))
    return 200, {}


def handle_join(environ):
    header = environ.get("HTTP_AUTHORIZATION", "")
    try:
        key = accept_invite(header.removeprefix("Bearer ")) if header.startswith("Bearer ") else None
    except NameTaken:
        return 409, {}
    if key is None:
        return (429 if too_many_wrong_keys(sender(environ)) else 410), {}
    return 200, {"key": key}


def handle_guest_games(environ):
    with database() as db:
        return 200, {"games": guest.games(db)}


def handle_guest_photo(environ):
    with database() as db:
        image = guest.photo(db, parameter(environ, "id"))
    return (200, image) if image else (404, {})


def application(environ, start_response):
    try:
        status, content = handle(environ)
        if isinstance(content, Path):
            body, size, kind = content.open("rb"), content.stat().st_size, "application/vnd.android.package-archive"
        elif isinstance(content, guest.File):
            body, size, kind = [content.data], len(content.data), content.kind
        else:
            is_xml = isinstance(content, str)
            data = content.encode() if is_xml else json.dumps(content, separators=(",", ":")).encode()
            body, size = [data], len(data)
            kind = "application/xml; charset=utf-8" if is_xml else "application/json; charset=utf-8"
    except Exception as error:  # Einzelheiten nur ins Protokoll, nie an den Absender
        print("Fehler:", type(error).__name__, file=sys.stderr, flush=True)
        status, body, size, kind = 500, [b"{}"], 2, "application/json; charset=utf-8"
    start_response(f"{status} {STATUS[status]}", [
        ("Content-Type", kind), ("Content-Length", str(size)),
        ("Cache-Control", "no-store"), ("X-Content-Type-Options", "nosniff"), *guest.HEADERS])
    return body if isinstance(body, list) else environ["wsgi.file_wrapper"](body, 65536)


def serve():
    from waitress import serve as run
    print("Familienserver läuft.", flush=True)
    run(application, listen="0.0.0.0:8765", threads=8, max_request_body_size=MAX_BYTES + 1,
        max_request_header_size=16384, channel_timeout=60, ident=None, clear_untrusted_proxy_headers=False)


# --- Verwaltung ---

def add_key(name):
    key = secrets.token_hex(32)
    with database() as db:
        try:
            db.execute("INSERT INTO keys VALUES (?, ?)", (name, hash_key(key)))
        except sqlite3.IntegrityError:
            sys.exit(f"Für {name} gibt es schon einen Schlüssel. Erst mit remove-key sperren.")
    print(f"Schlüssel für {name} (wird nur jetzt angezeigt):\n{key}")


def list_keys():
    with database() as db:
        print("\n".join(row[0] for row in db.execute("SELECT name FROM keys ORDER BY name")) or "Noch keine Schlüssel.")


def remove_key(name):
    with database() as db:
        removed = db.execute("DELETE FROM keys WHERE name = ?", (name,)).rowcount
        db.execute("DELETE FROM invites")  # Das Handy könnte noch jemanden eingeladen haben.
    print(f"{name} ist gesperrt, offene Einladungen auch. Seht mit list-keys und list-guests nach, ob das Handy "
          "andere Handys eingeladen oder Links für Freunde angelegt hat."
          if removed else f"{name} gibt es nicht.")


class NameTaken(Exception):
    pass


def create_invite(name):
    """Liefert den Code und das Ende; gespeichert wird nur der Hash. Eine neue Einladung ersetzt die alte."""
    now = int(time.time())
    code, expires = secrets.token_urlsafe(24), now + INVITE_SECONDS
    with database() as db, transaction(db):
        db.execute("DELETE FROM invites WHERE name = ? OR expires <= ?", (name, now))
        if db.execute("SELECT 1 FROM keys WHERE name = ?", (name,)).fetchone():
            raise NameTaken
        if db.execute("SELECT (SELECT count(*) FROM keys) + (SELECT count(*) FROM invites)").fetchone()[0] >= MAX_KEYS:
            raise Unavailable(507)
        db.execute("INSERT INTO invites VALUES (?, ?, ?)", (name, hash_key(code), expires))
    return code, expires


def accept_invite(code):
    """Tauscht eine Einladung gegen einen eigenen Schlüssel; sie gilt nur einmal. None, wenn sie ungültig ist."""
    given, key = hash_key(code), secrets.token_hex(32)
    with database() as db, transaction(db):
        invites = db.execute("SELECT name, hash FROM invites WHERE expires > ?", (int(time.time()),)).fetchall()
        names = [name for name, stored in invites if hmac.compare_digest(given, stored)]
        if not names:
            return None
        db.execute("DELETE FROM invites WHERE name = ?", (names[0],))
        try:
            db.execute("INSERT INTO keys VALUES (?, ?)", (names[0], hash_key(key)))
        except sqlite3.IntegrityError as error:
            raise NameTaken from error
    return key


def create_guest(name, days):
    """Liefert den Schlüssel für den Link und das Ende; gespeichert wird nur der Hash."""
    now = int(time.time())
    expires = now + days * 24 * 60 * 60
    key = secrets.token_urlsafe(24)
    with database() as db, transaction(db):
        db.execute("DELETE FROM guests WHERE name = ? AND expires <= ?", (name, now))
        if db.execute("SELECT 1 FROM guests WHERE name = ?", (name,)).fetchone():
            raise NameTaken
        if db.execute("SELECT count(*) FROM guests").fetchone()[0] >= MAX_GUESTS:
            raise Unavailable(507)
        db.execute("INSERT INTO guests VALUES (?, ?, ?)", (name, hash_key(key), expires))
    return key, expires


def delete_guest(name):
    with database() as db:
        return db.execute("DELETE FROM guests WHERE name = ?", (name,)).rowcount > 0


def add_guest(name, days):
    if not re.fullmatch(r"[1-9][0-9]{0,2}", days) or int(days) > MAX_GUEST_DAYS:
        sys.exit(f"Bitte 1 bis {MAX_GUEST_DAYS} Tage angeben.")
    try:
        key, expires = create_guest(name, int(days))
    except NameTaken:
        sys.exit(f"Für {name} gibt es schon einen Link. Erst mit remove-guest sperren.")
    except Unavailable:
        sys.exit("Es gibt zu viele Links. Erst alte mit remove-guest sperren.")
    # Hinter dem # bleibt der Schlüssel im Browser und taucht in keinem Serverprotokoll auf.
    link = f"https://{os.environ.get('DOMAIN') or 'EURE-ADRESSE'}/gast#{key}"
    print(f"Link für {name}, gültig bis {day(expires)} (wird nur jetzt angezeigt):\n{link}\n")
    if sys.stdout.isatty():
        import segno
        segno.make(link, micro=False).terminal(compact=True)


def day(timestamp):
    return time.strftime("%d.%m.%Y", time.localtime(timestamp))


def list_guests():
    with database() as db:
        now = time.time()
        print("\n".join(f"{name}, {'gültig bis' if expires > now else 'abgelaufen am'} {day(expires)}" for name, expires
                        in db.execute("SELECT name, expires FROM guests ORDER BY name")) or "Noch keine Links.")


def remove_guest(name):
    print(f"Der Link für {name} ist gesperrt." if delete_guest(name) else f"{name} gibt es nicht.")


def backup():
    target = BACKUPS / time.strftime("library-%Y-%m-%d-%H%M%S.db")
    with database() as db, contextlib.closing(sqlite3.connect(target)) as copy:
        db.backup(copy)
    target.chmod(0o600)
    for old in sorted(BACKUPS.glob("library-*.db"))[:-KEEP_BACKUPS]:
        old.unlink()
    print(f"Gesichert: {target.name}")


def list_backups():
    print("\n".join(sorted(path.name for path in BACKUPS.glob("library-*.db"))) or "Noch keine Sicherungen.")


def restore(name):
    if name == "-":  # Datei von außen, über die Standardeingabe
        name = time.strftime("library-%Y-%m-%d-%H%M%S.db")
        (BACKUPS / name).write_bytes(sys.stdin.buffer.read())
    source = BACKUPS / name
    if not re.fullmatch(r"library-[\d-]+\.db", name) or not source.is_file():
        sys.exit("Diese Sicherung gibt es nicht.")
    try:
        with contextlib.closing(sqlite3.connect(source)) as saved, database() as db:
            saved.execute("SELECT type, id, updated_at, data, revision FROM records LIMIT 1")
            saved.execute("SELECT name, hash FROM keys LIMIT 1")
            if saved.execute("PRAGMA integrity_check").fetchone()[0] != "ok":
                raise sqlite3.DatabaseError
            saved.backup(db)
            # Neue Kennung: Alle Handys führen ihren Stand neu zusammen, nichts geht verloren.
            db.execute("UPDATE state SET library = ?", (secrets.token_hex(16),))
    except sqlite3.DatabaseError:
        sys.exit("Das ist keine unbeschädigte Sicherung.")
    set_up()  # Älteren Sicherungen fehlen neuere Tabellen.
    with database() as db:
        db.execute("DELETE FROM invites")  # Sonst gälte eine schon benutzte wieder.
    print(f"Wiederhergestellt: {name}")


def ask_secret(name):
    question = f"{name} einfügen (bleibt unsichtbar): "
    return (getpass.getpass(question) if sys.stdin.isatty() else sys.stdin.readline()).strip()


def set_gameupc_key():
    try:
        GAMEUPC.save_key(ask_secret("GameUPC-Schlüssel"))
    except ValueError:
        sys.exit("Das sieht nicht nach einem Schlüssel aus.")
    try:
        GAMEUPC.warm_up()
    except Unavailable as error:
        sys.exit(f"Gespeichert, aber GameUPC antwortet nicht wie erwartet ({error.status}).")
    print("Gespeichert.")


def set_bgg_token():
    try:
        BGG.save_token(ask_secret("BGG-Token"))
    except ValueError:
        sys.exit("Das sieht nicht nach einem Token aus.")
    try:
        BGG.things(["13"])
    except Unavailable as error:
        sys.exit(f"Gespeichert, aber BoardGameGeek antwortet nicht wie erwartet ({error.status}).")
    print("Gespeichert.")


def add_update(code, name):
    try:
        info = UPDATES.add(code, name, sys.stdin.buffer)
    except ValueError as error:
        sys.exit(str(error))
    print(f"Version {name} ({info['size'] // 1024} kB) steht bereit. SHA-256: {info['sha256']}")


def list_updates():
    latest = UPDATES.latest()
    print(f"Neueste Version: {latest['versionName']} ({latest['versionCode']})" if latest else "Noch keine Version.")


def remove_update(code):
    print("Zurückgezogen." if UPDATES.remove(code) else "Diese Version gibt es nicht.")


COMMANDS = {"serve": serve, "add-key": add_key, "list-keys": list_keys, "remove-key": remove_key,
            "backup": backup, "list-backups": list_backups, "restore": restore, "set-bgg-token": set_bgg_token,
            "set-gameupc-key": set_gameupc_key,
            "add-update": add_update, "list-updates": list_updates, "remove-update": remove_update,
            "add-guest": add_guest, "list-guests": list_guests, "remove-guest": remove_guest}

if __name__ == "__main__":
    os.umask(0o077)
    command = COMMANDS.get(sys.argv[1] if len(sys.argv) > 1 else "")
    if command is None or len(sys.argv) - 2 != command.__code__.co_argcount:
        sys.exit(__doc__)
    set_up()
    command(*sys.argv[2:])
