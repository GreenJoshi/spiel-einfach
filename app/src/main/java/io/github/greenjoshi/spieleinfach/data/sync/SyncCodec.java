package io.github.greenjoshi.spieleinfach.data.sync;

import androidx.annotation.Nullable;

import com.google.gson.ExclusionStrategy;
import com.google.gson.FieldAttributes;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameLabel;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.Loan;
import io.github.greenjoshi.spieleinfach.domain.Person;
import io.github.greenjoshi.spieleinfach.domain.Play;

/** Übersetzt zwischen Tabellen, JSON und Server. Was vom Server kommt, gilt als ungeprüft. */
final class SyncCodec {
    private static final int MAX_ID = 100;
    private static final int MAX_NAME = 300;
    private static final int MAX_NOTES = 5000;
    private static final int MAX_DESCRIPTION = 20_000;
    private static final Pattern BGG_PAGE = Pattern.compile(Pattern.quote(Game.BGG) + "[1-9][0-9]{0,8}");
    private static final int MAX_PHOTO = 150_000;
    private static final Pattern PHOTO_DATA = Pattern.compile("[A-Za-z0-9+/]++={0,2}");
    private static final int MAX_NUMBER = 100_000;
    /** 1.1.2100; spätere Zeiten sind Unsinn und würden jede echte Änderung verdrängen. */
    private static final long MAX_TIME = 4_102_444_800_000L;
    /** Die ID steht schon im Umschlag, "reminded" gilt nur auf diesem Handy. */
    private static final Set<String> LOCAL_FIELDS = Set.of("Game.id", "Label.id", "Loan.gameId", "Loan.reminded",
            "Person.id", "Play.id");
    private static final Gson GSON = new GsonBuilder().setExclusionStrategies(new ExclusionStrategy() {
        @Override
        public boolean shouldSkipField(FieldAttributes field) {
            return LOCAL_FIELDS.contains(field.getDeclaringClass().getSimpleName() + "." + field.getName());
        }

        @Override
        public boolean shouldSkipClass(Class<?> type) {
            return false;
        }
    }).create();

    /** bgg, gameUpc: Der Server fragt diese Dienste für die Handys ab. invites: Er kennt Einladungen. */
    record Response(String library, long revision, List<SyncRecord> changes, boolean bgg,
                    boolean gameUpc, boolean invites) {
    }

    private SyncCodec() {
    }

    static String toJson(Object row) {
        return GSON.toJson(row);
    }

    static String linkId(GameLabel link) {
        return link.gameId + ":" + link.labelId;
    }

    /** Vergleicht den Inhalt, nicht den Text: Die Reihenfolge der Felder darf sich ändern. */
    static boolean sameData(@Nullable String a, @Nullable String b) {
        return a == null || b == null ? a == b
                : a.equals(b) || JsonParser.parseString(a).equals(JsonParser.parseString(b));
    }

    static String request(long since, List<SyncRecord> pending) {
        JsonArray changes = new JsonArray();
        for (SyncRecord record : pending) {
            changes.add(change(record));
        }
        JsonObject request = new JsonObject();
        request.addProperty("since", since);
        request.add("changes", changes);
        return request.toString();
    }

    static JsonObject change(SyncRecord record) {
        JsonObject change = new JsonObject();
        change.addProperty("type", record.type.name());
        change.addProperty("id", record.id);
        change.addProperty("updatedAt", record.updatedAt);
        change.addProperty("deleted", record.data == null);
        if (record.data != null) {
            change.add("data", JsonParser.parseString(record.data));
        }
        return change;
    }

    /** Einzelne unbrauchbare Einträge werden übergangen, damit sie nicht den ganzen Abgleich blockieren. */
    static Response parseResponse(String json) throws JsonParseException {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            String library = root.get("library").getAsString();
            long revision = root.get("revision").getAsLong();
            if (library.isEmpty() || library.length() > MAX_ID || revision < 0) {
                throw new JsonParseException("Ungültiger Bestand");
            }
            List<SyncRecord> changes = new ArrayList<>();
            for (JsonElement element : root.getAsJsonArray("changes")) {
                SyncRecord record = parseRecord(element);
                if (record != null) {
                    changes.add(record);
                }
            }
            return new Response(library, revision, changes, isTrue(root.get("bgg")), isTrue(root.get("gameupc")),
                    isTrue(root.get("invites")));
        } catch (IllegalStateException | NullPointerException | NumberFormatException
                 | UnsupportedOperationException | ClassCastException e) {
            throw new JsonParseException(e);
        }
    }

    private static boolean isTrue(@Nullable JsonElement element) {
        return element != null && element.getAsBoolean();
    }

    /** Prüft einen Eintrag; null = unbrauchbar. */
    @Nullable
    static SyncRecord parseRecord(JsonElement element) {
        try {
            JsonObject change = element.getAsJsonObject();
            SyncRecord.Type type = SyncRecord.Type.valueOf(change.get("type").getAsString());
            String id = change.get("id").getAsString();
            long updatedAt = change.get("updatedAt").getAsLong();
            if (id.isEmpty() || id.length() > MAX_ID || updatedAt < 0 || updatedAt > MAX_TIME) {
                return null;
            }
            if (change.get("deleted").getAsBoolean()) {
                return SyncRecord.of(type, id, null, updatedAt, false);
            }
            Object row = parseRow(type, id, change.getAsJsonObject("data").toString());
            return row == null ? null : SyncRecord.of(type, id, toJson(row), updatedAt, false);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Liefert null, wenn Pflichtangaben fehlen. */
    @Nullable
    private static Object parseRow(SyncRecord.Type type, String id, String data) {
        return switch (type) {
            case game -> {
                Game game = game(id, data);
                yield isName(game.title) ? game : null;
            }
            case label -> {
                Label label = label(id, data);
                yield label.kind != null && isName(label.name) ? label : null;
            }
            case gameLabel -> {
                GameLabel link = link(data);
                yield link.gameId != null && link.labelId != null && linkId(link).equals(id) ? link : null;
            }
            case loan -> {
                Loan loan = loan(id, data);
                yield isName(loan.borrower) && isTime(loan.lentAt) ? loan : null;
            }
            case person -> {
                Person person = person(data);
                yield !person.id.isEmpty() && person.name.length() <= Person.MAX_NAME && person.id.equals(id)
                        ? person : null;
            }
            case play -> {
                Play play = play(id, data);
                yield play.gameId != null && !play.gameId.isEmpty() && play.gameId.length() <= MAX_ID ? play : null;
            }
        };
    }

    static Game game(String id, String data) {
        Game game = GSON.fromJson(data, Game.class);
        game.id = id;
        game.minPlayers = limit(game.minPlayers);
        game.maxPlayers = limit(game.maxPlayers);
        game.minMinutes = limit(game.minMinutes);
        game.maxMinutes = limit(game.maxMinutes);
        game.minAge = limit(game.minAge);
        game.bggId = game.bggId != null && game.bggId > 0 ? game.bggId : null;
        game.complexity = game.complexity != null && game.complexity >= 1 && game.complexity <= 5
                ? game.complexity : null;
        game.ean = game.ean != null && game.ean.matches("\\d{8,14}") ? game.ean : null;
        game.categories = Category.format(Category.parse(game.categories));
        game.bestPlayers = limit(game.bestPlayers, MAX_NAME);
        game.notes = limit(game.notes, MAX_NOTES);
        game.description = limit(game.description, MAX_DESCRIPTION);
        // Wird im Browser geöffnet, also nur Seiten der Wikipedia und Spiele bei BGG.
        game.descriptionUrl = game.description != null && game.descriptionUrl != null
                && (game.descriptionUrl.startsWith(Game.WIKIPEDIA) || BGG_PAGE.matcher(game.descriptionUrl).matches()) ? limit(game.descriptionUrl, 1000) : null;
        game.coverUrl = cover(game.coverUrl);
        game.addedAt = isTime(game.addedAt) ? game.addedAt : 0;
        game.givenAwayAt = game.givenAwayAt != null && isTime(game.givenAwayAt) ? game.givenAwayAt : null;
        return game;
    }

    /** Nur Bilder aus dem Netz und eigene Fotos, nie Dateien oder Inhalte anderer Apps auf dem Handy. */
    @Nullable
    private static String cover(@Nullable String url) {
        if (url != null && url.startsWith(Game.PHOTO)) {
            return url.length() <= MAX_PHOTO && PHOTO_DATA.matcher(url).region(Game.PHOTO.length(), url.length())
                    .matches() ? url : null;
        }
        return url != null && url.startsWith("https://") ? limit(url, 1000) : null;
    }

    static Label label(String id, String data) {
        Label label = GSON.fromJson(data, Label.class);
        label.id = id;
        return label;
    }

    static GameLabel link(String data) {
        return GSON.fromJson(data, GameLabel.class);
    }

    /** Erinnern soll nur das Handy, auf dem der Verleih eingetragen wurde; hier gilt er als erledigt. */
    static Loan loan(String gameId, String data) {
        Loan loan = GSON.fromJson(data, Loan.class);
        loan.gameId = gameId;
        loan.remindAt = loan.remindAt != null && isTime(loan.remindAt) ? loan.remindAt : null;
        loan.reminded = true;
        return loan;
    }

    /** Baut die Person aus ihrem Namen neu auf, damit ID und Name immer zusammenpassen. */
    static Person person(String data) {
        return Person.of(GSON.fromJson(data, Person.class).name);
    }

    static Play play(String id, String data) {
        Play play = GSON.fromJson(data, Play.class);
        play.id = id;
        play.players = Play.format(Play.parse(play.players));
        play.playedOn = play.playedOn != null && play.playedOn >= 0
                && play.playedOn <= TimeUnit.MILLISECONDS.toDays(MAX_TIME) ? play.playedOn : null;
        play.note = limit(play.note, MAX_NAME);
        return play;
    }

    private static boolean isName(@Nullable String text) {
        return text != null && !text.trim().isEmpty() && text.length() <= MAX_NAME;
    }

    private static boolean isTime(long time) {
        return time >= 0 && time <= MAX_TIME;
    }

    @Nullable
    private static Integer limit(@Nullable Integer number) {
        return number != null && number >= 0 && number <= MAX_NUMBER ? number : null;
    }

    @Nullable
    private static String limit(@Nullable String text, int length) {
        return text != null && text.length() <= length ? text : null;
    }
}
