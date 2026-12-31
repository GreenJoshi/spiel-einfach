package io.github.greenjoshi.spieleinfach.data.remote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.greenjoshi.spieleinfach.domain.GameCandidate;

final class GameUpcParser {
    /** Der Dienst füllt immer auf 15 Treffer auf; darunter ist es fast nie das richtige Spiel. */
    private static final int MIN_CONFIDENCE = 10;
    private static final int MAX_UNLIKELY = 3;

    /** "German first edition" oder "Deutsche Ausgabe 2015" beschreibt die Ausgabe und ist kein Titel. */
    private static final Pattern DESCRIBES_EDITION = Pattern.compile(
            "(?=.*(edition|printing|version|auflage|ausgabe))"
                    + "(?=.*\\b(german|deutsche?|english|multilingual|first|second|third|[12]\\d{3}|\\d+(st|nd|rd|th|\\.))(\\W|$))",
            Pattern.CASE_INSENSITIVE);

    private GameUpcParser() {
    }

    static List<GameCandidate> parse(String json) throws LookupException {
        try {
            List<GameCandidate> likely = new ArrayList<>();
            List<GameCandidate> others = new ArrayList<>();
            for (JsonElement element : array(JsonParser.parseString(json).getAsJsonObject(), "bgg_info")) {
                JsonObject game = element.getAsJsonObject();
                boolean unlikely = game.has("confidence") && confidence(game) < MIN_CONFIDENCE;
                (unlikely ? others : likely).add(toCandidate(game));
            }
            return likely.isEmpty() ? others.subList(0, Math.min(MAX_UNLIKELY, others.size())) : likely;
        } catch (RuntimeException e) {
            throw new LookupException("Die Antwort von GameUPC war nicht lesbar.");
        }
    }

    /** Bestätigt heißt: Andere haben die Zuordnung schon geprüft. */
    static boolean isVerified(String json) {
        return "verified".equals(text(JsonParser.parseString(json).getAsJsonObject(), "bgg_info_status"));
    }

    private static GameCandidate toCandidate(JsonObject game) {
        int id = game.get("id").getAsInt();
        String original = text(game, "name");
        boolean editionVerified = "verified".equals(text(game, "version_status"));
        // Beste zuerst; ist die Ausgabe schon bestätigt, zählt sie in jeder Sprache.
        List<JsonObject> versions = new ArrayList<>();
        for (JsonElement element : array(game, "versions")) {
            JsonObject version = element.getAsJsonObject();
            if (editionVerified || "German".equals(text(version, "language"))) {
                versions.add(version);
            }
        }
        versions.sort(Comparator.comparingInt(GameUpcParser::confidence).thenComparingInt(GameUpcParser::year)
                .reversed());
        JsonObject best = versions.isEmpty() ? new JsonObject() : versions.get(0);
        JsonObject images = text(best, "image_url") != null ? best : game;
        List<GameCandidate> editions = editionVerified || versions.size() < 2 ? List.of() : versions.stream()
                .sorted(Comparator.comparingInt(GameUpcParser::year).reversed())
                .map(version -> toEdition(id, original, version)).collect(Collectors.toList());
        return new GameCandidate(id, localizedName(original, text(best, "name")), text(game, "published"),
                httpsOrNull(text(images, "image_url")), httpsOrNull(text(images, "thumbnail_url")), null, editions);
    }

    private static GameCandidate toEdition(int bggId, String original, JsonObject version) {
        String name = text(version, "name");
        String inBrackets = inBrackets(original, name);
        String details = Stream.of(year(version) == 0 ? null : String.valueOf(year(version)),
                        inBrackets != null && DESCRIBES_EDITION.matcher(inBrackets).find() ? inBrackets : null)
                .filter(Objects::nonNull).collect(Collectors.joining(" · "));
        return new GameCandidate(bggId, localizedName(original, name), details.isEmpty() ? null : details,
                httpsOrNull(text(version, "image_url")), httpsOrNull(text(version, "thumbnail_url")),
                version.get("version_id").getAsInt(), List.of());
    }

    /** Versionen heißen "Catan (Catan: Das Spiel)"; gebraucht wird der Teil in der Klammer. */
    static String localizedName(String original, String versionName) {
        String inBrackets = inBrackets(original, versionName);
        return inBrackets == null || DESCRIBES_EDITION.matcher(inBrackets).find() ? original : inBrackets;
    }

    private static String inBrackets(String original, String versionName) {
        String prefix = original + " (";
        return versionName != null && versionName.startsWith(prefix) && versionName.endsWith(")")
                ? versionName.substring(prefix.length(), versionName.length() - 1) : null;
    }

    private static int year(JsonObject version) {
        String year = text(version, "published");
        return year != null && year.matches("[12]\\d{3}") ? Integer.parseInt(year) : 0;
    }

    static String httpsOrNull(String url) {
        return url != null && url.startsWith("https://") ? url : null;
    }

    private static int confidence(JsonObject object) {
        return object.has("confidence") ? object.get("confidence").getAsInt() : 0;
    }

    private static JsonArray array(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }

    private static String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() || value.getAsString().isEmpty() ? null : value.getAsString();
    }
}
