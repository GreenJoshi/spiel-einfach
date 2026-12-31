# Spiel einfach!

Android-App für die eigene Brettspielsammlung: Überblick, Verleih, Listen und Tags, dazu Vorschläge für den
Spieleabend anhand weniger Fragen. Die App ist auf Deutsch und läuft ab Android 8.

## Installieren
Unter [Releases](https://github.com/GreenJoshi/spiel-einfach/releases/latest) die Datei `spiel-einfach.apk` laden und
auf dem Handy öffnen. Neue Versionen zeigt die App danach selbst an.

## Woher die Angaben kommen
- **BoardGameGeek:** Spielerzahl, Dauer, Beschreibung und die Titelsuche. Dafür braucht ihr einen eigenen Token.
- **GameUPC:** Barcodes. Ohne eigenen Schlüssel gibt es nur Testdaten.
- **Wikidata und Wikipedia:** ergänzen, was dort fehlt.

Token und Schlüssel tragt ihr in der App unter *Einstellungen → Datenquellen* ein. Alles andere lässt sich von Hand
erfassen. Eure Sammlung bleibt auf dem Handy.

## Gemeinsame Bibliothek
Mit einem eigenen kleinen Server teilen sich mehrere Handys eine Sammlung, und Freunde können sie im Browser ansehen.
Die [Anleitung](docs/Servereinrichtung.pdf) erklärt, was er macht, wie ihr ihn einrichtet und wie ihr selbst einen
schreibt. Alle Endpunkte im Einzelnen beschreibt [sync-api.md](docs/sync-api.md).

## Selbst bauen
```
./gradlew assembleDebug
```
Die Tests: `./gradlew testDebugUnitTest`, für den Server im Ordner `server`: `python3 -m unittest test_server`.
Zum Verteilen braucht ihr einen eigenen App-Schlüssel (`tools/create-key.sh`).

## Lizenz
Der Code steht unter der [MIT-Lizenz](LICENSE): Ihr dürft ihn verwenden, ändern und weitergeben. Das App-Logo wurde mit
ChatGPT erstellt.

## Fremde Inhalte
Spieldaten und das Logo „Powered by BGG“ gehören BoardGameGeek und fallen nicht unter diese Lizenz. Dieses Projekt steht in keiner Verbindung zu
BoardGameGeek oder GameUPC.
