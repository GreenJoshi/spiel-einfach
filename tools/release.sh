#!/usr/bin/env bash
# Baut die App zum Verteilen und veröffentlicht sie.
#
#   tools/release.sh            nur bauen und prüfen
#   tools/release.sh --github   danach auf GitHub veröffentlichen, alle Handys bekommen sie angeboten
#   tools/release.sh --upload   auf den Familienserver legen, nur noch für Handys bis Version 0.4.9
#
# Vorher in app/build.gradle.kts versionCode um 1 erhöhen, versionName anpassen und
# in app/src/main/assets/neuigkeiten.json eintragen, was neu ist (sonst schlagen die Tests fehl).
# Für --upload steht der Server in local.properties:
#   release.server=benutzer@server
#   release.folder=spiel-einfach
set -euo pipefail
cd "$(dirname "$0")/.."

[[ -f keystore.properties ]] || { echo "Der App-Schlüssel fehlt, siehe tools/create-key.sh." >&2; exit 1; }

property() { sed -n "s/^$1=//p" local.properties | tail -1; }

code=$(sed -n 's/^ *versionCode = \([0-9]*\)$/\1/p' app/build.gradle.kts)
name=$(sed -n 's/^ *versionName = "\(.*\)"$/\1/p' app/build.gradle.kts)
apk=app/build/outputs/apk/release/app-release.apk

./gradlew -q :app:testDebugUnitTest :app:assembleRelease
token=$(property bgg.token)
# Bricht auch ab, wenn die Prüfung selbst nicht läuft.
TOKEN="$token" python3 - "$apk" <<'CHECK'
import os, sys, zipfile
token = os.environ["TOKEN"].strip().encode()
with zipfile.ZipFile(sys.argv[1]) as apk:
    contents = [apk.read(name) for name in apk.namelist()]
if not any(b"boardgamegeek.com" in content for content in contents):
    sys.exit("Die Prüfung auf den BGG-Token funktioniert nicht, die APK wird nicht verteilt.")
if token and any(token in content for content in contents):
    sys.exit("Der BGG-Token steckt in der APK, sie wird nicht verteilt.")
CHECK
echo "Version $name ($code): $apk"

if [[ "${1:-}" == "--upload" ]]; then
    server=$(property release.server)
    folder=$(property release.folder)
    [[ "$server" =~ ^[A-Za-z0-9._@-]+$ && "$server" != -* && "$folder" =~ ^[A-Za-z0-9._/-]+$ ]] \
        || { echo "release.server oder release.folder fehlt in local.properties." >&2; exit 1; }
    ssh "$server" "cd '$folder' && docker compose exec -T sync python server.py add-update '$code' '$name'" < "$apk"
fi

if [[ "${1:-}" == "--github" ]]; then
    repository=$(sed -n 's/.*"UPDATE_REPOSITORY", "\\"\(.*\)\\"".*/\1/p' app/build.gradle.kts)
    [[ "$repository" =~ ^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$ ]] || { echo "UPDATE_REPOSITORY nicht gefunden." >&2; exit 1; }
    [[ $(gh repo view "$repository" --json visibility -q .visibility) == PUBLIC ]] \
        || { echo "$repository ist nicht öffentlich, die Handys fänden dort nichts." >&2; exit 1; }
    [[ -z $(git status --porcelain) ]] || { echo "Es gibt Änderungen, die noch nicht committet sind." >&2; exit 1; }
    commit=$(git rev-parse HEAD)
    gh api "repos/$repository/commits/$commit" --silent \
        || { echo "Dieser Stand ist noch nicht auf GitHub." >&2; exit 1; }
    folder=$(mktemp -d)
    cp "$apk" "$folder/spiel-einfach.apk"
    python3 - "$code" "$name" "$folder" <<'INFO'
import hashlib, json, pathlib, sys
code, name, folder = int(sys.argv[1]), sys.argv[2], pathlib.Path(sys.argv[3])
apk = (folder / "spiel-einfach.apk").read_bytes()
news = json.loads(pathlib.Path("app/src/main/assets/neuigkeiten.json").read_text())
(folder / "update.json").write_text(json.dumps({"versionCode": code, "versionName": name, "size": len(apk),
    "sha256": hashlib.sha256(apk).hexdigest(), "news": news}, ensure_ascii=False))
(folder / "notes.md").write_text("".join(f"- {change}\n" for change in news[0]["changes"]))
INFO
    # Erst als Entwurf, damit kein Handy eine halb hochgeladene Version findet.
    gh release create "v$name" --repo "$repository" --target "$commit" --title "Version $name" \
        --notes-file "$folder/notes.md" --draft "$folder/spiel-einfach.apk" "$folder/update.json"
    gh release edit "v$name" --repo "$repository" --draft=false --latest
fi
