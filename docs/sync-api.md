# Schnittstelle des Familienservers

Diese Seite ist zum Nachschlagen, wenn ihr den Server verstehen, ändern oder selbst schreiben wollt. Einen Überblick
und die Einrichtung des fertigen Servers findet ihr in der [Anleitung](Servereinrichtung.pdf).

## Das Prinzip

Mehrere Handys teilen sich eine Sammlung. Jedes hat alle Daten selbst und arbeitet auch ohne Netz. Der Server ist nur
der gemeinsame Treffpunkt: Er speichert Einträge, behält je Eintrag die neueste Fassung und liefert, was ein Handy noch
nicht kennt. Von Spielen muss er dafür nichts wissen.

1. Jede übernommene Änderung bekommt eine fortlaufende Nummer, die `revision`.
2. Das Handy schickt seine Änderungen und die letzte Nummer, die es kennt.
3. Der Server antwortet mit allen Einträgen danach und der neuen Nummer.

Das passiert beim Öffnen der App, kurz nach Änderungen und zweimal am Tag, jeweils im WLAN, oder von Hand.

**Nötig ist nur `POST /v1/sync`.** Alle anderen Adressen sind Zusätze. Ein lauffähiges Beispiel in rund 60 Zeilen ist
`tools/sync_test_server.py`, nur zum Testen: ohne HTTPS, Daten nur im Arbeitsspeicher.

Alles geht über HTTPS, die Inhalte sind JSON in UTF-8. Jede Anfrage enthält `Authorization: Bearer <Zugangsschlüssel>`,
ausgenommen `/health` und die Seiten `/gast` und `/einladung`. Bei `/v1/join` steht dort der Code der Einladung.

# Der Abgleich

## Anfrage

`POST /v1/sync`, hinter der in der App eingetragenen Adresse. Aus `https://example.org/spiele`
wird also `https://example.org/spiele/v1/sync`.

```
Authorization: Bearer <Zugangsschlüssel>
Content-Type: application/json; charset=utf-8
```

```json
{
  "since": 41,
  "changes": [
    {"type": "game", "id": "6f0c…", "updatedAt": 1798400000000, "deleted": false,
     "data": {"title": "Catan", "minPlayers": 3, "maxPlayers": 4, "cooperative": false, "addedAt": 1798300000000}},
    {"type": "loan", "id": "6f0c…", "updatedAt": 1798400005000, "deleted": true}
  ]
}
```

- `since`: letzter Stand, den das Handy kennt; `0` beim ersten Mal
- `changes`: eigene Änderungen, darf leer sein
- `updatedAt`: Zeitpunkt der Änderung in Millisekunden seit 1970
- `data`: fehlt bei gelöschten Einträgen

## Antwort

Status `200`:

```json
{"library": "b1946ac9…", "revision": 43, "changes": [ … ]}
```

- `library`: zufällige Kennung, die der Server einmal beim Anlegen seiner Datenbank erzeugt
- `revision`: aktueller Stand des Servers
- `changes`: **alle** Einträge, deren Stand größer als `since` ist, im selben Format wie oben

Diese Angaben sind freiwillig. Fehlen sie, bietet die App die Funktion nicht an:

- `bgg`: `true`, wenn der Server BoardGameGeek für die Handys abfragt
- `gameupc`: `true`, wenn der Server Barcodes bei GameUPC nachschlägt
- `invites`: `true`, wenn der Server Einladungen kennt
- `update`: nur noch für App-Versionen bis 0.4.9, neuere fragen GitHub; neueste App-Version, `{"versionCode": 3, "versionName": "0.3.0", "size": 8311158, "sha256": "…", "news": […]}`;
  `news` ist freiwillig und stammt aus `assets/neuigkeiten.json` in der APK

| Status | Bedeutung |
|---|---|
| `400` | Anfrage nicht lesbar |
| `401` | Schlüssel fehlt, ist falsch oder gesperrt |
| `404`, `405` | Adresse gibt es nicht, oder `GET` und `POST` vertauscht |
| `413` | Anfrage zu groß |
| `429` | zu viele falsche Schlüssel |

## Regeln für den Server

1. Ein Eintrag ist durch `type` und `id` eindeutig.
2. Eine Änderung gilt nur, wenn ihr `updatedAt` **größer** ist als das gespeicherte. Sonst wird sie
   ohne Fehler übergangen.
3. Jede übernommene Änderung bekommt den nächsten Stand: `revision` um 1 erhöhen und beim Eintrag merken.
4. Gelöschte Einträge bleiben als `deleted: true` ohne `data` gespeichert. Sonst kämen sie von
   Handys zurück, die länger nicht abgeglichen haben.
5. Eine Anfrage läuft in **einer** Transaktion: erst alle Änderungen übernehmen, dann die Antwort lesen.
   Gleichzeitige Anfragen müssen nacheinander schreiben.
6. `data` unverändert speichern und zurückgeben, auch unbekannte Felder. Neue Versionen der App können
   Felder ergänzen, ohne dass der Server angepasst werden muss.
7. Wird die Datenbank aus einer Sicherung wiederhergestellt, muss `library` neu erzeugt werden.
   Die Handys führen dann alles neu zusammen und nichts geht verloren.

Eine Tabelle reicht: `type, id, updated_at, deleted, data, revision`, dazu `library` und der aktuelle Stand.

## Arten von Einträgen

| `type` | `id` | `data` |
|---|---|---|
| `game` | ID des Spiels | `title`, `ean`, `bggId`, `coverUrl`, `minPlayers`, `maxPlayers`, `bestPlayers`, `minMinutes`, `maxMinutes`, `minAge`, `complexity`, `cooperative`, `categories`, `notes`, `description`, `descriptionUrl`, `detailsCheckedAt`, `addedAt`, `playOnce`, `givenAwayAt` |
| `label` | ID der Liste, des Tags oder des Fachs | `kind` (`LIST`, `TAG` oder `SHELF` = Standort, höchstens einer je Spiel), `name` |
| `gameLabel` | `<Spiel-ID>:<Label-ID>` | `gameId`, `labelId` |
| `loan` | ID des Spiels | `borrower`, `lentAt`, `remindAt` |
| `person` | Name in Kleinbuchstaben | `name` |
| `play` | ID der gespielten Runde | `gameId`, `players` (ein Name je Zeile), `playedOn` (Tage seit 1970), `note` |

`descriptionUrl` ist die Quelle der Beschreibung (Wikipedia oder BoardGameGeek). Texte von BoardGameGeek sind das
englische Original; übersetzt wird erst bei Bedarf auf dem Handy.

Unbekannte Angaben fehlen in `data`. Beispielspiele werden nicht übertragen.

## Sicherheit

- Nur HTTPS mit gültigem Zertifikat. Andere Adressen lehnt die App ab.
- Pro Handy ein eigener, zufälliger Schlüssel mit mindestens 32 Zeichen, zum Beispiel aus
  `openssl rand -hex 32`. So lässt sich ein verlorenes Handy einzeln sperren.
- Schlüssel nur als SHA-256-Hash speichern, in konstanter Zeit vergleichen und nie protokollieren.
- Größe der Anfrage begrenzen (10 MB), falsche Schlüssel bremsen (`429`).
- `type` und `id` prüfen (höchstens 100 Zeichen) und nur mit gebundenen Parametern in SQL verwenden.
- Die Daten enthalten Namen von Freunden: Zugriff auf Datenbank und Sicherungen beschränken.
- Die Antwort darf höchstens 20 MB groß sein. `coverUrl` kann ein eigenes Foto enthalten
  (`data:image/jpeg;base64,…`, bis 150.000 Zeichen).

# Freiwillige Zusätze

## Weitere Adressen

Alle mit demselben Schlüssel wie der Abgleich, `GET`, wenn nichts anderes dabeisteht:

| Adresse | Antwort |
|---|---|
| `/health` | `{}`, wenn der Server läuft, ohne Schlüssel |
| `/v1/bgg/search?query=<Titel>` | Suche der BGG XML API2, unverändertes XML |
| `/v1/bgg/thing?id=<bis zu 20 Nummern>` | Spieldetails der BGG XML API2 (`stats=1`) |
| `/v1/gameupc/find?ean=<8 bis 14 Ziffern>` | Antwort von GameUPC zu einem Barcode, JSON |
| `POST /v1/gameupc/confirm?ean=…&game=<BGG-Nummer>` | bestätigt das Spiel, mit `&edition=<Nummer>` auch die Ausgabe |
| `/v1/gameupc/warmup` | weckt GameUPC auf, wenn der Scanner öffnet |
| `/v1/guests` | Links für Freunde: `{"guests": [{"name", "expires"}]}`, Zeit in Sekunden |
| `POST /v1/guests/add?name=…&days=<1 bis 366>` | neuer Link: `{"key", "expires"}`, `409` wenn es den Namen gibt; die Adresse ist `/gast#<key>` |
| `POST /v1/guests/remove?name=…` | sperrt den Link |
| `POST /v1/invites/add?name=…` | Einladung für ein Handy: `{"key", "expires"}`, `409` wenn es ein Handy mit dem Namen gibt |
| `POST /v1/invites/remove?name=…` | zieht die Einladung zurück |
| `/v1/update?version=<versionCode>` | die APK, nur noch für App-Versionen bis 0.4.9 |

`429` heißt gerade zu viele Abfragen, `502` der Dienst antwortet nicht, `503` kein Token oder Schlüssel eingetragen,
`507` zu viele Links für Freunde oder zu viele Handys und Einladungen (zusammen höchstens 50).
Der Server speichert Spieldetails 30 Tage und Suchen 7 Tage, damit BGG selten gefragt wird.
GameUPC fragt er höchstens 25-mal je Minute und speichert davon nichts.

## Einladungen

Ein Zugangsschlüssel soll nie verschickt werden. Deshalb enthält der Link `/einladung#<key>` nur einen Code, der
24 Stunden und einmal gilt. Das neue Handy schickt ihn als `Authorization: Bearer <Code>` an `POST /v1/join` und bekommt
seinen eigenen Schlüssel: `{"key": "…"}`. Prüfen, entwerten und Schlüssel anlegen gehören in **eine** Transaktion, sonst
können zwei Handys dieselbe Einladung benutzen.

- `410`: Einladung unbekannt, abgelaufen oder schon benutzt; zählt wie ein falscher Schlüssel, danach `429`
- Vom Code nur den Hash speichern. Eine neue Einladung mit demselben Namen ersetzt die alte.
- Wird ein Handy gesperrt oder eine Sicherung zurückgespielt, enden alle offenen Einladungen.
- `/einladung` erklärt im Browser nur die Schritte. Der Code hinter dem `#` erreicht den Server dabei nicht.

## Gästeseite

`/gast` ist eine Webseite nur zum Ansehen. Der Schlüssel steht im Link hinter dem `#` und erreicht den Server nur als
`Authorization: Bearer …`. Gästeschlüssel und Familienschlüssel sind getrennt, keiner öffnet die Adressen des anderen.

| Adresse | Antwort |
|---|---|
| `GET /v1/guest/games` | `games`: Titel, Eckdaten, Kategorien, Bild, Beschreibung und ob das Spiel verliehen ist |
| `GET /v1/guest/photo?id=…` | ein eigenes Foto als JPEG |

Welche Angaben Gäste sehen, legt allein `server/guest.py` fest. Notizen, Namen, Barcodes, Verleihe, Runden, Listen, Tags
und weitergegebene Spiele gehören nicht dazu.
