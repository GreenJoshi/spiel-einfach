#!/bin/sh
# Sichert die Bibliothek und holt alle Sicherheitsupdates für die Container. Läuft wöchentlich, siehe Anleitung.
set -eu
cd "$(dirname "$0")"
docker compose exec -T sync python server.py backup
# Mit eigenem Proxy läuft kein Caddy; dann bleibt er auch jetzt aus.
services=$(docker compose ps --services)
docker compose pull --quiet --ignore-buildable $services
docker compose build --quiet --pull sync
docker compose up -d --wait $services
