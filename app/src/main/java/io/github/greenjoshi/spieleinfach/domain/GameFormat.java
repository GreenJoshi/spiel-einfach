package io.github.greenjoshi.spieleinfach.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Baut die kurzen Infotexte eines Spiels aus einzelnen Bausteinen. */
public final class GameFormat {
    private GameFormat() {
    }

    public static String summary(Game game) {
        List<String> parts = new ArrayList<>();
        addIfPresent(parts, players(game), " Pers.");
        addIfPresent(parts, minutes(game), " Min.");
        if (game.minAge != null) {
            parts.add("ab " + game.minAge);
        }
        // Geschützte Leerzeichen: umbrochen wird nur zwischen den Angaben, nicht in "ab 8".
        return parts.stream().map(part -> part.replace(' ', '\u00A0')).collect(Collectors.joining(" · "));
    }

    public enum FactKind {PLAYERS, DURATION, AGE, COMPLEXITY}

    /** Eine Kachel der Spielseite: große Angabe und kleine Erklärung. */
    public record Fact(FactKind kind, String value, String label) {
    }

    /** Nur bekannte Angaben, in fester Reihenfolge. */
    public static List<Fact> facts(Game game) {
        List<Fact> facts = new ArrayList<>();
        String players = players(game);
        if (!players.isEmpty()) {
            facts.add(new Fact(FactKind.PLAYERS, players, (players.equals("1") ? "Person" : "Personen")
                    + (game.bestPlayers == null ? "" : ", ideal " + game.bestPlayers)));
        }
        String minutes = minutes(game);
        if (!minutes.isEmpty()) {
            facts.add(new Fact(FactKind.DURATION, minutes, "Minuten"));
        }
        if (game.minAge != null) {
            facts.add(new Fact(FactKind.AGE, "ab " + game.minAge, "Jahre"));
        }
        if (game.complexity != null) {
            String level = FilterField.COMPLEXITY.options.stream()
                    .filter(option -> FilterField.COMPLEXITY.match(game, option.value()) == FilterField.Match.YES)
                    .findFirst().map(FilterField.Option::label).orElse("");
            facts.add(new Fact(FactKind.COMPLEXITY, level,
                    String.format(Locale.GERMAN, "Anspruch %.1f von 5", game.complexity)));
        }
        return facts;
    }

    /** Leer, wenn unbekannt. */
    public static String players(Game game) {
        return range(game.minPlayers, game.maxPlayers);
    }

    /** Leer, wenn unbekannt. */
    public static String minutes(Game game) {
        return range(game.minMinutes, game.maxMinutes);
    }

    static String range(Integer min, Integer max) {
        if (min == null && max == null) {
            return "";
        }
        if (min == null || max == null || min.equals(max)) {
            return String.valueOf(min != null ? min : max);
        }
        return min + "–" + max;
    }

    private static void addIfPresent(List<String> parts, String value, String unit) {
        if (!value.isEmpty()) {
            parts.add(value + unit);
        }
    }
}
