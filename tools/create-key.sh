#!/usr/bin/env bash
# Erzeugt einmalig den eigenen App-Schlüssel und trägt ihn in keystore.properties ein (beides nie ins Git).
#
#   tools/create-key.sh
#
# Danach beide Dateien und das Passwort an zwei sicheren Orten aufbewahren, nicht auf dem Server.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."

key="$HOME/.android/spiel-einfach.jks"
properties=keystore.properties
for file in "$key" "$properties"; do
    [[ ! -e "$file" ]] || { echo "$file gibt es schon, es wurde nichts geändert." >&2; exit 1; }
done

read -rsp "Neues Passwort (mindestens 16 Zeichen, unsichtbar): " KEY_PASSWORD; echo
# Diese Zeichen kommen ohne Umwandlung durch alle beteiligten Programme.
[[ "$KEY_PASSWORD" =~ ^[A-Za-z0-9._+=@%,:-]{16,}$ ]] \
    || { echo "Bitte mindestens 16 Zeichen, nur Buchstaben ohne Umlaute, Ziffern und . _ + = @ % , : -" >&2; exit 1; }
read -rsp "Passwort wiederholen: " repeated; echo
[[ "$KEY_PASSWORD" == "$repeated" ]] || { echo "Die Passwörter sind verschieden." >&2; exit 1; }
export KEY_PASSWORD

mkdir -p "$(dirname "$key")"
keytool -genkeypair -keystore "$key" -storetype PKCS12 -alias spiel-einfach -keyalg RSA -keysize 4096 \
    -validity 36500 -dname "CN=Spiel einfach" -storepass:env KEY_PASSWORD -keypass:env KEY_PASSWORD
printf 'storeFile=%s\nstorePassword=%s\nkeyAlias=spiel-einfach\nkeyPassword=%s\n' \
    "$key" "$KEY_PASSWORD" "$KEY_PASSWORD" > "$properties"

echo "Fertig. Bitte jetzt sichern:"
echo "  $key"
echo "  das Passwort (Passwortmanager)"
