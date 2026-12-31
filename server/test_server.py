"""Prüft den Familienserver gegen ein nachgebautes BoardGameGeek: python3 -m unittest test_server (im Ordner server)"""
import base64
import contextlib
import io
import json
import os
import re
import tempfile
import time
import threading
import unittest
import zipfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit
from wsgiref.util import FileWrapper

TOKEN = "geheimer-token-0123456789"


class FakeBgg(BaseHTTPRequestHandler):
    asked = []
    status = 200
    body = None

    def do_GET(self):
        url = urlsplit(self.path)
        query = parse_qs(url.query)
        FakeBgg.asked.append((url.path, query, self.headers.get("Authorization")))
        ids = query.get("id", ["7"])[0].split(",")
        items = "".join(f'<item type="boardgame" id="{i}"><name value="Käse {i}"/></item>' for i in ids if i != "999")
        body = FakeBgg.body or f"<?xml version='1.0' encoding='utf-8'?><items>{items}</items>".encode()
        self.send_response(FakeBgg.status)
        if FakeBgg.status == 302:
            self.send_header("Location", "/fremd")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass


fake = ThreadingHTTPServer(("127.0.0.1", 0), FakeBgg)
threading.Thread(target=fake.serve_forever, daemon=True).start()
os.environ["BGG_URL"] = f"http://127.0.0.1:{fake.server_port}/xmlapi2"
os.environ["DATA_DIR"] = tempfile.mkdtemp()

import bgg  # noqa: E402  (liest die Umgebung beim Laden)
import gameupc  # noqa: E402
import guest  # noqa: E402
import server  # noqa: E402
import updates  # noqa: E402

bgg.PAUSE = 0


class FakeGameUpc(BaseHTTPRequestHandler):
    asked = []
    status = 200
    body = b'{"bgg_info_status":"verified","bgg_info":[{"id":13,"name":"K\\u00e4se"}]}'

    def answer(self):
        body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        FakeGameUpc.asked.append((self.command, self.path, self.headers.get("x-api-key"), body))
        self.send_response(FakeGameUpc.status)
        self.send_header("Content-Length", str(len(FakeGameUpc.body)))
        self.end_headers()
        self.wfile.write(FakeGameUpc.body)

    do_GET = do_POST = answer

    def log_message(self, *args):
        pass


fake_gameupc = ThreadingHTTPServer(("127.0.0.1", 0), FakeGameUpc)
threading.Thread(target=fake_gameupc.serve_forever, daemon=True).start()
gameupc.BASE = f"http://127.0.0.1:{fake_gameupc.server_port}/v1"


class ServerTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        data = Path(self.folder.name)
        server.DATA, server.DATABASE, server.BACKUPS = data, data / "library.db", data / "backups"
        server.BGG, server.UPDATES = bgg.Bgg(data), updates.Updates(data)
        server.GAMEUPC = gameupc.GameUpc(data)
        FakeGameUpc.asked, FakeGameUpc.status = [], 200
        server.wrong_keys.clear()
        server.set_up()
        with server.database() as db:
            db.execute("INSERT INTO keys VALUES ('Test', ?)", (server.hash_key("k" * 32),))
        FakeBgg.asked, FakeBgg.status, FakeBgg.body = [], 200, None

    def tearDown(self):
        self.folder.cleanup()

    def request(self, method, target, body=b"", key="k" * 32):
        url, answer = urlsplit(target), {}
        environ = {"REQUEST_METHOD": method, "PATH_INFO": url.path, "QUERY_STRING": url.query,
                   "CONTENT_LENGTH": str(len(body)), "wsgi.input": io.BytesIO(body), "REMOTE_ADDR": "1.2.3.4",
                   "HTTP_AUTHORIZATION": f"Bearer {key}", "wsgi.file_wrapper": FileWrapper}
        content = b"".join(server.application(environ, lambda status, headers: answer.update(
            status=int(status.split()[0]), headers=dict(headers))))
        self.assertEqual(str(len(content)), answer["headers"]["Content-Length"])
        return answer["status"], content

    def sync(self):
        status, content = self.request("POST", "/v1/sync", b'{"since":0,"changes":[]}')
        self.assertEqual(200, status)
        return json.loads(content)

    def test_everything_needs_a_key(self):
        for method, target in [("POST", "/v1/sync"), ("GET", "/v1/bgg/thing?id=13"),
                               ("GET", "/v1/bgg/search?query=a"), ("GET", "/v1/update?version=1")]:
            self.assertEqual(401, self.request(method, target, key="falsch")[0])
        self.assertEqual([], FakeBgg.asked)

    def test_announces_only_what_it_can_do(self):
        self.assertEqual(False, self.sync()["bgg"])
        self.assertNotIn("update", self.sync())
        self.assertEqual(503, self.request("GET", "/v1/bgg/thing?id=13")[0])
        server.BGG.save_token(TOKEN)
        self.assertEqual(True, self.sync()["bgg"])

    def test_looks_up_and_confirms_barcodes(self):
        self.assertEqual(False, self.sync()["gameupc"])
        self.assertEqual(503, self.request("GET", "/v1/gameupc/find?ean=4002051693602")[0])
        server.GAMEUPC.save_key(TOKEN)
        self.assertEqual(0o600, server.GAMEUPC.key_file.stat().st_mode & 0o777)
        self.assertEqual(True, self.sync()["gameupc"])
        status, content = self.request("GET", "/v1/gameupc/find?ean=4002051693602")
        self.assertEqual((200, "Käse"), (status, json.loads(content)["bgg_info"][0]["name"]))
        self.assertEqual((200, b"{}"), self.request("GET", "/v1/gameupc/warmup"))
        for target in ["game=13", "game=13&edition=7"]:
            self.assertEqual((200, b"{}"), self.request("POST", "/v1/gameupc/confirm?ean=4002051693602&" + target))
        self.assertEqual([("GET", "/v1/upc/4002051693602"), ("GET", "/v1/warmup"),
                          ("POST", "/v1/upc/4002051693602/bgg_id/13"),
                          ("POST", "/v1/upc/4002051693602/bgg_id/13/version/7")], [a[:2] for a in FakeGameUpc.asked])
        self.assertEqual({TOKEN}, {asked[2] for asked in FakeGameUpc.asked})
        users = {json.loads(asked[3])["user_id"] for asked in FakeGameUpc.asked[2:]}
        self.assertEqual(1, len(users))
        self.assertNotIn(TOKEN, users.pop())

    def test_barcode_requests_are_checked_and_limited(self):
        server.GAMEUPC.save_key(TOKEN)
        for method, target in [("GET", "find?ean=../warmup"), ("GET", "find?ean=1234567"), ("GET", "find"),
                               ("GET", "find?ean=12345678%0a"), ("GET", "find?ean=%D9%A1%D9%A2345678"),
                               ("POST", "confirm?ean=12345678&game=0"), ("POST", "confirm?ean=12345678&game=1/2"),
                               ("POST", "confirm?ean=12345678&game=1&edition=x"), ("POST", "confirm?ean=12345678")]:
            self.assertEqual(400, self.request(method, "/v1/gameupc/" + target)[0], target)
        self.assertEqual(405, self.request("GET", "/v1/gameupc/confirm?ean=12345678&game=1")[0])
        for path in ["find?ean=12345678", "warmup"]:
            self.assertEqual(401, self.request("GET", "/v1/gameupc/" + path, key=self.add_guest())[0])
            with server.database() as db:
                db.execute("DELETE FROM guests")
        self.assertEqual([], FakeGameUpc.asked)
        answers = [self.request("GET", "/v1/gameupc/find?ean=12345678")[0] for _ in range(gameupc.MAX_PER_MINUTE + 1)]
        self.assertEqual([200] * gameupc.MAX_PER_MINUTE + [429], answers)

    def test_gameupc_errors_stay_on_the_server(self):
        server.GAMEUPC.save_key(TOKEN)
        for status, expected in [(403, 502), (429, 429), (500, 502), (302, 502)]:
            FakeGameUpc.status = status
            self.assertEqual((expected, b"{}"), self.request("GET", "/v1/gameupc/find?ean=12345678"))
        FakeGameUpc.status, original, FakeGameUpc.body = 200, FakeGameUpc.body, b"<html>"
        try:
            self.assertEqual(502, self.request("GET", "/v1/gameupc/find?ean=12345678")[0])
        finally:
            FakeGameUpc.body = original

    def test_asks_bgg_only_for_what_is_missing(self):
        server.BGG.save_token(TOKEN)
        status, content = self.request("GET", "/v1/bgg/thing?id=13,999")
        self.assertEqual(200, status)
        self.assertIn("Käse 13", content.decode())
        self.assertEqual(f"Bearer {TOKEN}", FakeBgg.asked[0][2])
        content = self.request("GET", "/v1/bgg/thing?id=13,999,14")[1].decode()
        self.assertTrue("Käse 13" in content and "Käse 14" in content)
        self.assertEqual([["13,999"], ["14"]], [query["id"] for _, query, _ in FakeBgg.asked])

    def test_searches_once_for_the_same_title(self):
        server.BGG.save_token(TOKEN)
        self.assertEqual(200, self.request("GET", "/v1/bgg/search?query=K%C3%A4se")[0])
        self.assertEqual(200, self.request("GET", "/v1/bgg/search?query=%20k%C3%A4se%20")[0])
        self.assertEqual(1, len(FakeBgg.asked))

    def test_uses_the_old_answer_when_bgg_fails(self):
        server.BGG.save_token(TOKEN)
        self.request("GET", "/v1/bgg/thing?id=13")
        with server.BGG._database() as db:
            db.execute("UPDATE answers SET fetched = 0")
        FakeBgg.status = 500
        self.assertIn("Käse 13", self.request("GET", "/v1/bgg/thing?id=13")[1].decode())
        self.assertEqual(502, self.request("GET", "/v1/bgg/thing?id=14")[0])

    def test_pauses_when_bgg_asks_for_it(self):
        server.BGG.save_token(TOKEN)
        FakeBgg.status = 429
        self.assertEqual(429, self.request("GET", "/v1/bgg/thing?id=13")[0])
        self.assertEqual(429, self.request("GET", "/v1/bgg/thing?id=13")[0])
        self.assertEqual(1, len(FakeBgg.asked))

    def test_never_takes_the_token_elsewhere(self):
        server.BGG.save_token(TOKEN)
        FakeBgg.status = 302
        self.assertEqual(502, self.request("GET", "/v1/bgg/thing?id=13")[0])
        self.assertEqual(1, len(FakeBgg.asked))

    def test_rejects_dangerous_answers(self):
        server.BGG.save_token(TOKEN)
        FakeBgg.body = b'<!DOCTYPE items [<!ENTITY a "b">]><items>&a;</items>'
        self.assertEqual(502, self.request("GET", "/v1/bgg/thing?id=13")[0])

    def test_rejects_bad_parameters(self):
        server.BGG.save_token(TOKEN)
        many = ",".join(str(i) for i in range(1, 22))
        for target in ["thing", "thing?id=", "thing?id=1%26x", "thing?id=0", "thing?id=1&id=2", f"thing?id={many}",
                       "search?query=%20", "search?query=" + "a" * 101]:
            self.assertEqual(400, self.request("GET", "/v1/bgg/" + target)[0], target)
        self.assertEqual([], FakeBgg.asked)

    def test_delivers_updates(self):
        apk = b"PK\x03\x04" + os.urandom(200_000)
        info = server.UPDATES.add("2", "0.2.0", io.BytesIO(apk))
        self.assertEqual(info, self.sync()["update"])
        self.assertEqual((200, apk), self.request("GET", "/v1/update?version=2"))
        for version in ["1", "../2", "2.apk", ""]:
            self.assertIn(self.request("GET", "/v1/update?version=" + version)[0], (400, 404))

    def test_reads_the_news_from_the_apk(self):
        def apk(news):
            content = io.BytesIO()
            with zipfile.ZipFile(content, "w", zipfile.ZIP_DEFLATED) as file:
                file.writestr("AndroidManifest.xml", "x")
                if news is not None:
                    file.writestr(updates.NEWS, news)
            return io.BytesIO(content.getvalue())
        news = [{"versionCode": 1, "versionName": "0.1", "changes": ["Schöner"]}]
        server.UPDATES.add("1", "0.1", apk(json.dumps(news)))
        self.assertEqual(news, self.sync()["update"]["news"])
        for code, unusable in enumerate([None, "{", "{}", '["' + "x" * updates.MAX_NEWS + '"]'], start=2):
            server.UPDATES.add(str(code), "0.2", apk(unusable))
            self.assertEqual(code, self.sync()["update"]["versionCode"])
            self.assertNotIn("news", self.sync()["update"])

    def test_refuses_unsuitable_updates(self):
        server.UPDATES.add("2", "0.2.0", io.BytesIO(b"PK\x03\x04"))
        for code, name, content in [("2", "0.2.1", b"PK\x03\x04"), ("3", "0.3.0", b"text"),
                                    ("x", "1", b"PK\x03\x04"), ("3", "../1", b"PK\x03\x04")]:
            with self.assertRaises(ValueError):
                server.UPDATES.add(code, name, io.BytesIO(content))
        self.assertEqual(2, server.UPDATES.latest()["versionCode"])

    def test_keeps_three_updates_and_takes_one_back(self):
        for code in range(1, 6):
            server.UPDATES.add(str(code), f"0.{code}", io.BytesIO(b"PK\x03\x04"))
        self.assertEqual([3, 4, 5], server.UPDATES._codes())
        self.assertTrue(server.UPDATES.remove("5"))
        self.assertEqual(4, server.UPDATES.latest()["versionCode"])


    # --- Gästeseite ---

    def add_guest(self, key="g" * 32):
        with server.database() as db:
            db.execute("INSERT INTO guests VALUES ('Gäste', ?, ?)", (server.hash_key(key), int(time.time()) + 60))
        return key

    def store(self, *entries):
        changes = [{"type": kind, "id": entry_id, "updatedAt": 5, "deleted": False, "data": data}
                   for kind, entry_id, data in entries]
        self.assertEqual(200, self.request("POST", "/v1/sync", json.dumps({"since": 0, "changes": changes}).encode())[0])

    def test_guests_see_only_what_is_meant_for_them(self):
        self.store(("game", "a", {"title": "Azul", "minPlayers": 2, "categories": "BOARD,STRATEGY,NEU",
                                  "notes": "GEHEIM", "coverUrl": "javascript:alert(1)", "bggId": 13,
                                  "ean": "GEHEIM", "descriptionUrl": "https://fremd.example/", "minAge": "x"}),
                   ("game", "weg", {"title": "GEHEIM", "givenAwayAt": 5}),
                   ("loan", "a", {"borrower": "GEHEIM", "lentAt": 1}), ("person", "x", {"name": "GEHEIM"}),
                   ("play", "p", {"gameId": "a", "players": "GEHEIM"}),
                   ("label", "l", {"kind": "TAG", "name": "GEHEIM"}))
        status, content = self.request("GET", "/v1/guest/games", key=self.add_guest())
        self.assertEqual(200, status)
        self.assertNotIn("GEHEIM", content.decode())
        self.assertEqual({"games": [{"id": guest.public_id("a"), "title": "Azul", "lent": True, "minPlayers": 2,
                                     "categories": ["Strategie", "Brettspiel"],
                                     "bgg": "https://boardgamegeek.com/boardgame/13"}]}, json.loads(content))

    def test_guest_key_opens_nothing_else(self):
        key = self.add_guest()
        for method, target in [("POST", "/v1/sync"), ("GET", "/v1/bgg/thing?id=13"), ("GET", "/v1/update?version=1")]:
            self.assertEqual(401, self.request(method, target, key=key)[0])
        for target in ["/v1/guest/games", "/v1/guest/photo?id=" + "0" * 16]:
            self.assertEqual(401, self.request("GET", target, key="falsch")[0])
            self.assertEqual(401, self.request("GET", target)[0])  # Auch ein Familienschlüssel ist keiner für Gäste.
        self.assertEqual(405, self.request("POST", "/v1/guest/games", key=key)[0])
        with contextlib.redirect_stdout(io.StringIO()):
            server.remove_guest("Gäste")
        self.assertEqual(401, self.request("GET", "/v1/guest/games", key=key)[0])

    def test_guest_photos(self):
        def photo(content):
            return {"title": "Foto", "coverUrl": guest.PHOTO + base64.b64encode(content).decode()}
        self.store(("game", "a", photo(b"\xff\xd8\xff\xe0bild")), ("game", "b", photo(b"<script>")),
                   ("game", "c", photo(b"\xff\xd8\xff\xe0weg") | {"givenAwayAt": 5}))
        key = self.add_guest()
        self.assertEqual((200, b"\xff\xd8\xff\xe0bild"),
                         self.request("GET", "/v1/guest/photo?id=" + guest.public_id("a"), key=key))
        for wanted in [guest.public_id("b"), guest.public_id("c"), "a", "..", "0" * 16]:
            self.assertEqual(404, self.request("GET", "/v1/guest/photo?id=" + wanted, key=key)[0])

    def test_guest_page_is_empty_and_locked_down(self):
        for path in guest.PAGE:
            self.assertEqual(200, self.request("GET", path, key="")[0])
        for path in ["/gast/", "/gast/../server.py", "/gast/server.py"]:
            self.assertEqual(404, self.request("GET", path, key="")[0])
        page = self.request("GET", "/gast", key="")[1].decode()
        self.assertNotIn("<style", page)
        self.assertIn("script-src 'self'", dict(guest.HEADERS)["Content-Security-Policy"])

    def test_new_guest_link_works(self):
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            server.add_guest("Spieleabend", "30")
        key = re.search(r"/gast#(\S+)", output.getvalue()).group(1)
        self.assertEqual(200, self.request("GET", "/v1/guest/games", key=key)[0])

    def test_family_manages_guest_links(self):
        def names():
            return [entry["name"] for entry in json.loads(self.request("GET", "/v1/guests")[1])["guests"]]
        self.assertEqual([], names())
        status, content = self.request("POST", "/v1/guests/add?name=Anna%20%26%20Bj%C3%B6rn&days=30")
        created = json.loads(content)
        self.assertEqual(200, status)
        self.assertAlmostEqual(time.time() + 30 * 86400, created["expires"], delta=5)
        self.assertEqual(200, self.request("GET", "/v1/guest/games", key=created["key"])[0])
        self.assertEqual(["Anna & Björn"], names())
        self.assertNotIn(created["key"], self.request("GET", "/v1/guests")[1].decode())
        self.assertEqual(409, self.request("POST", "/v1/guests/add?name=Anna%20%26%20Bj%C3%B6rn&days=7")[0])
        for method, path in [("GET", ""), ("POST", "/add?name=x&days=1"), ("POST", "/remove?name=x")]:
            for key in [created["key"], "falsch"]:  # Gäste laden keine weiteren Gäste ein.
                self.assertEqual(401, self.request(method, "/v1/guests" + path, key=key)[0])
        for query in ["name=x", "days=3", "name=x&days=0", "name=x&days=367", "name=x&days=-1", "name=%20&days=3",
                      "name=a%0ab&days=3", "name=" + "x" * 41 + "&days=3"]:
            self.assertEqual(400, self.request("POST", "/v1/guests/add?" + query)[0], query)
        self.assertEqual(405, self.request("GET", "/v1/guests/add?name=x&days=1")[0])
        self.assertEqual(200, self.request("POST", "/v1/guests/remove?name=Anna%20%26%20Bj%C3%B6rn")[0])
        self.assertEqual(401, self.request("GET", "/v1/guest/games", key=created["key"])[0])

    def test_expired_guest_names_are_free_again_and_links_are_limited(self):
        self.add_guest()
        with server.database() as db:
            db.execute("UPDATE guests SET expires = ?", (int(time.time()) - 1,))
        for number in range(server.MAX_GUESTS - 1):
            server.create_guest(f"Gast {number}", 1)
        self.assertEqual(200, self.request("POST", "/v1/guests/add?name=G%C3%A4ste&days=1")[0])
        self.assertEqual(507, self.request("POST", "/v1/guests/add?name=Zu%20viel&days=1")[0])

    def test_guest_links_expire(self):
        key = self.add_guest()
        self.assertEqual(200, self.request("GET", "/v1/guest/games", key=key)[0])
        with server.database() as db:
            db.execute("UPDATE guests SET expires = ?", (int(time.time()) - 1,))
        self.assertEqual(401, self.request("GET", "/v1/guest/games", key=key)[0])
        for days in ["0", "-1", "367", "x", "1.5", ""]:
            with self.assertRaises(SystemExit):
                server.add_guest("Lang", days)

    def test_slows_down_guessing_without_running_out_of_memory(self):
        answers = [self.request("POST", "/v1/sync", key="falsch")[0] for _ in range(12)]
        self.assertEqual([401] * 10 + [429] * 2, answers)
        self.assertEqual(200, self.request("POST", "/v1/sync", b'{"since":0,"changes":[]}')[0])
        self.assertEqual(server.sender({"HTTP_X_FORWARDED_FOR": "9.9.9.9, 2001:db8::1"}),
                         server.sender({"HTTP_X_FORWARDED_FOR": "2001:db8::ffff"}))
        self.assertEqual("unbekannt", server.sender({"HTTP_X_FORWARDED_FOR": "\nErfunden"}))
        original, server.MAX_CLIENTS = server.MAX_CLIENTS, 1
        try:
            self.assertTrue(server.too_many_wrong_keys("5.5.5.5"))
            self.assertEqual(1, len(server.wrong_keys))
        finally:
            server.MAX_CLIENTS = original

    def test_restoring_an_old_backup_keeps_guests_possible(self):
        with server.database() as db:
            db.execute("DROP TABLE guests")
        with contextlib.redirect_stdout(io.StringIO()):
            server.backup()
            server.restore(next(server.BACKUPS.glob("*.db")).name)
        self.assertEqual(401, self.request("GET", "/v1/guest/games")[0])

    def invite(self, name="Handy%20Ben"):
        status, content = self.request("POST", "/v1/invites/add?name=" + name)
        self.assertEqual(200, status)
        return json.loads(content)["key"]

    def test_invitation_gives_a_phone_its_own_key_once(self):
        self.assertEqual(True, self.sync()["invites"])
        code = self.invite()
        for method, target in [("POST", "/v1/sync"), ("GET", "/v1/guests"), ("GET", "/v1/guest/games")]:
            self.assertEqual(401, self.request(method, target, key=code)[0])
        status, content = self.request("POST", "/v1/join", key=code)
        key = json.loads(content)["key"]
        self.assertEqual(200, status)
        self.assertEqual(200, self.request("POST", "/v1/sync", b'{"since":0,"changes":[]}', key=key)[0])
        self.assertEqual(410, self.request("POST", "/v1/join", key=code)[0])
        self.assertEqual(409, self.request("POST", "/v1/invites/add?name=Handy%20Ben")[0])
        with server.database() as db:
            self.assertNotIn(key, str(db.execute("SELECT * FROM keys").fetchall()))

    def test_only_one_of_two_phones_can_use_an_invitation(self):
        code, keys = self.invite(), []
        threads = [threading.Thread(target=lambda: keys.append(server.accept_invite(code))) for _ in range(8)]
        for thread in threads:
            thread.start()
        for thread in threads:
            thread.join()
        self.assertEqual(8, len(keys))
        self.assertEqual(1, len([key for key in keys if key]))

    def test_invitations_end(self):
        def join(code):
            server.wrong_keys.clear()
            return self.request("POST", "/v1/join", key=code)[0]
        code = self.invite()
        with server.database() as db:
            db.execute("UPDATE invites SET expires = ?", (int(time.time()),))
        self.assertEqual(410, join(code))
        old, new = self.invite(), self.invite()
        self.assertEqual(410, join(old))
        self.assertEqual(200, self.request("POST", "/v1/invites/remove?name=Handy%20Ben")[0])
        self.assertEqual(410, join(new))
        code = self.invite()
        with contextlib.redirect_stdout(io.StringIO()):
            server.backup()
            server.restore(next(server.BACKUPS.glob("*.db")).name)
            self.assertEqual(410, join(code))
            code = self.invite()
            server.remove_key("Test")
        self.assertEqual(410, join(code))

    def test_only_the_family_invites_and_guessing_is_slowed_down(self):
        self.assertEqual(401, self.request("POST", "/v1/invites/add?name=Eva", key=self.add_guest())[0])
        for name in ["", "%0A", "a" * 41]:
            self.assertEqual(400, self.request("POST", "/v1/invites/add?name=" + name)[0])
        self.assertEqual(405, self.request("GET", "/v1/join")[0])
        server.wrong_keys.clear()
        answers = [self.request("POST", "/v1/join", key="falsch")[0] for _ in range(server.MAX_WRONG_KEYS + 1)]
        self.assertEqual([410] * server.MAX_WRONG_KEYS + [429], answers)
        for number in range(server.MAX_KEYS - 1):
            self.invite(f"Handy{number}")
        self.assertEqual(507, self.request("POST", "/v1/invites/add?name=Eva")[0])

    def test_categories_match_the_app(self):
        source = Path(__file__).parent.parent / "app/src/main/java/io/github/greenjoshi/spieleinfach/domain/Category.java"
        if not source.exists():
            self.skipTest("Ohne den Quelltext der App")
        listed = source.read_text().split("SEPARATOR")[0]
        self.assertEqual(dict(re.findall(r'([A-Z_]+)\("([^"]+)"\)', listed)), guest.CATEGORIES)


if __name__ == "__main__":
    unittest.main()
