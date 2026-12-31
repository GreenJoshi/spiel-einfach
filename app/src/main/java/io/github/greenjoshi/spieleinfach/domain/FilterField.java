package io.github.greenjoshi.spieleinfach.domain;

import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

/** Ein Filter mit seinen Auswahlmöglichkeiten und der Regel, wann ein Spiel passt. */
public enum FilterField {
    PLAYERS("Wie viele spielen mit?",
            List.of(new Option(1, "1", "1 Person"), option(2), option(3), option(4), option(5), option(6),
                    option(7), new Option(8, "8+", "8+ Personen")),
            FilterField::matchPlayers),
    DURATION("Wie viel Zeit habt ihr?",
            List.of(new Option(30, "30 Min.", "bis 30 Min."), new Option(60, "1 Std.", "bis 1 Std."),
                    new Option(90, "1½ Std.", "bis 1½ Std."), new Option(120, "2 Std.", "bis 2 Std.")),
            (game, minutes) -> atMost(game.maxMinutes != null ? game.maxMinutes : game.minMinutes, minutes)),
    AGE("Wie alt ist die jüngste Person?",
            List.of(age(4), age(6), age(8), age(10), age(12), age(14), age(16)),
            (game, age) -> atMost(game.minAge, age)),
    COMPLEXITY("Anspruch",
            List.of(new Option(1, "Leicht", "Leicht"), new Option(2, "Mittel", "Mittel"),
                    new Option(3, "Schwer", "Schwer")),
            (game, level) -> game.complexity == null ? Match.UNKNOWN : Match.of(level(game.complexity) == level)),
    COOPERATIVE("Spielart",
            List.of(new Option(1, "Kooperativ", "Kooperativ"), new Option(0, "Kompetitiv", "Kompetitiv")),
            (game, value) -> Match.of(game.cooperative == (value == 1))),
    CATEGORY("Kategorie", Arrays.stream(Category.values())
            .map(category -> new Option(category.ordinal(), category.label, category.label))
            .collect(Collectors.toList()), FilterField::matchCategory);

    /** label steht in der Auswahl, activeLabel auf dem Chip des gesetzten Filters. */
    public record Option(int value, String label, String activeLabel) {
    }

    public enum Match {
        YES, NO, UNKNOWN;

        static Match of(boolean matches) {
            return matches ? YES : NO;
        }
    }

    public final String label;
    public final List<Option> options;
    private final BiFunction<Game, Integer, Match> rule;

    FilterField(String label, List<Option> options, BiFunction<Game, Integer, Match> rule) {
        this.label = label;
        this.options = options;
        this.rule = rule;
    }

    public Match match(Game game, int value) {
        return rule.apply(game, value);
    }

    private static Match matchPlayers(Game game, int players) {
        Integer min = game.minPlayers != null ? game.minPlayers : game.maxPlayers;
        Integer max = game.maxPlayers != null ? game.maxPlayers : game.minPlayers;
        if (min == null) {
            return Match.UNKNOWN;
        }
        // 8 steht für "8 oder mehr".
        return Match.of(max >= players && (min <= players || players == 8));
    }

    private static Match matchCategory(Game game, int category) {
        return game.categories == null ? Match.UNKNOWN
                : Match.of(Category.parse(game.categories).contains(Category.values()[category]));
    }

    private static Match atMost(Integer actual, int limit) {
        return actual == null ? Match.UNKNOWN : Match.of(actual <= limit);
    }

    private static int level(double complexity) {
        return complexity < 2 ? 1 : complexity < 3 ? 2 : 3;
    }

    private static Option option(int players) {
        return new Option(players, String.valueOf(players), players + " Personen");
    }

    private static Option age(int years) {
        return new Option(years, String.valueOf(years), "ab " + years + " J.");
    }
}
