package io.github.greenjoshi.spieleinfach.domain;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Angaben, die sich mit neu abgerufenen vergleichen und einzeln übernehmen lassen. */
public enum DetailField {
    PLAYERS("Spielerzahl", GameFormat::players, (to, from) -> {
        to.minPlayers = from.minPlayers;
        to.maxPlayers = from.maxPlayers;
    }),
    BEST_PLAYERS("Ideal zu", game -> game.bestPlayers == null ? "" : game.bestPlayers,
            (to, from) -> to.bestPlayers = from.bestPlayers),
    DURATION("Dauer in Minuten", GameFormat::minutes, (to, from) -> {
        to.minMinutes = from.minMinutes;
        to.maxMinutes = from.maxMinutes;
    }),
    AGE("Alter", game -> game.minAge == null ? "" : "ab " + game.minAge, (to, from) -> to.minAge = from.minAge),
    COMPLEXITY("Anspruch", game -> game.complexity == null ? ""
            : String.format(Locale.GERMAN, "%.1f von 5", game.complexity), (to, from) -> to.complexity = from.complexity),
    /** Ein fehlender Hinweis bedeutet nicht "gegeneinander", darum wird nur "Kooperativ" vorgeschlagen. */
    COOPERATIVE("Spielart", game -> game.cooperative ? "Kooperativ" : "", (to, from) -> to.cooperative = true),
    CATEGORIES("Kategorien", Category::describe, (to, from) -> to.categories = from.categories),
    DESCRIPTION("Beschreibung", game -> game.description == null ? ""
            : game.hasBggDescription() ? "Text von BoardGameGeek (englisch)" : game.description, (to, from) -> {
        to.description = from.description;
        to.descriptionUrl = from.descriptionUrl;
    }),
    /** Bilder unterscheiden sich je nach Ausgabe fast immer, deshalb nur als Ergänzung. */
    COVER("Bild", game -> game.coverUrl == null ? "" : "vorhanden", (to, from) -> to.coverUrl = from.coverUrl);

    private static final List<DetailField> BASICS = List.of(PLAYERS, DURATION, AGE, CATEGORIES);
    public final String label;
    private final Function<Game, String> text;
    private final BiConsumer<Game, Game> copy;

    DetailField(String label, Function<Game, String> text, BiConsumer<Game, Game> copy) {
        this.label = label;
        this.text = text;
        this.copy = copy;
    }

    /** Leer, wenn unbekannt. */
    public String describe(Game game) {
        return text.apply(game);
    }

    public void copy(Game from, Game to) {
        copy.accept(to, from);
    }

    /**
     * Felder, zu denen found etwas anderes sagt; was found nicht weiß, zählt nicht. Der englische Text von BGG
     * ersetzt keine vorhandene Beschreibung.
     */
    public static List<DetailField> differences(Game current, Game found) {
        return Arrays.stream(values()).filter(field -> !field.describe(found).isEmpty()
                && !field.describe(found).equals(field.describe(current))
                && !(field == DESCRIPTION && found.hasBggDescription() && current.description != null)).collect(Collectors.toList());
    }

    /**
     * Ergänzt fehlende Eckdaten und die Beschreibung aus einer zweiten Quelle; Bekanntes bleibt, nur ein deutscher
     * Text geht dem englischen von BGG vor.
     */
    public static void fillGaps(Game game, Game other) {
        Stream.concat(BASICS.stream(), Stream.of(DESCRIPTION))
                .filter(field -> (field.describe(game).isEmpty()
                        || field == DESCRIPTION && game.hasBggDescription() && !other.hasBggDescription()) && !field.describe(other).isEmpty())
                .forEach(field -> field.copy(other, game));
    }

    /** Fehlt Spielerzahl, Dauer, Alter oder Kategorie? */
    public static boolean isIncomplete(Game game) {
        return !describeMissing(game).isEmpty();
    }

    /** Zum Beispiel "Dauer, Alter"; leer, wenn alle Eckdaten bekannt sind. */
    public static String describeMissing(Game game) {
        return BASICS.stream().filter(field -> field.describe(game).isEmpty())
                .map(field -> field == DURATION ? "Dauer" : field.label).collect(Collectors.joining(", "));
    }
}
