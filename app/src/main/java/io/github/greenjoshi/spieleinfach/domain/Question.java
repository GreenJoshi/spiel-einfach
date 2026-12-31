package io.github.greenjoshi.spieleinfach.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Die Fragen vor einer Empfehlung. Jede darf offen bleiben. */
public enum Question {
    PLAYERS("Spielerzahl", FilterField.PLAYERS.label, FilterField.PLAYERS.options,
            (game, tags, players) -> FilterField.PLAYERS.match(game, players)),
    DURATION("Zeit", FilterField.DURATION.label, FilterField.DURATION.options,
            (game, tags, minutes) -> FilterField.DURATION.match(game, minutes)),
    AGE("Alter", FilterField.AGE.label, withAdults(FilterField.AGE.options), Question::matchAge),
    MOOD("Stimmung", "Worauf habt ihr Lust?",
            List.of(mood(Question.EASY, "Locker"), mood(Question.TRICKY, "Knifflig"),
                    mood(Question.TOGETHER, "Kooperativ"), mood(Question.PARTY, "Party")),
            Question::matchMood);

    static final int EASY = 1;
    static final int TRICKY = 2;
    static final int TOGETHER = 3;
    static final int PARTY = 4;
    static final int ADULT_AGE = 18;
    private static final int SCHOOL_AGE = 6;
    /** Eigene Tags mit fester Bedeutung, ohne Leerzeichen und in Großbuchstaben. */
    private static final String PARTY_TAG = "PARTY";
    private static final Set<String> ADULT_TAGS = Set.of("Ü18", "18+", "AB18", "FSK18");
    private static final int PARTY_PLAYERS = 6;
    private static final int PARTY_MINUTES = 45;

    private interface Rule {
        FilterField.Match match(Game game, Set<String> tags, int value);
    }

    public final String shortLabel;
    public final String label;
    public final List<FilterField.Option> options;
    private final Rule rule;

    Question(String shortLabel, String label, List<FilterField.Option> options, Rule rule) {
        this.shortLabel = shortLabel;
        this.label = label;
        this.options = options;
        this.rule = rule;
    }

    /** tags sind die Namen der Tags des Spiels. */
    public FilterField.Match match(Game game, Set<String> tags, int value) {
        return rule.match(game, tags, value);
    }

    /** Laut Schachtel schon vor dem Schulalter spielbar und für Ältere meist langweilig. */
    static boolean isForSmallChildren(Game game) {
        return game.minAge != null && game.minAge < SCHOOL_AGE;
    }

    static boolean isAdultsOnly(Game game, Set<String> tags) {
        return game.minAge != null && game.minAge >= ADULT_AGE
                || tags.stream().map(Question::normalize).anyMatch(ADULT_TAGS::contains);
    }

    private static FilterField.Match matchAge(Game game, Set<String> tags, int youngest) {
        if (youngest >= ADULT_AGE) {
            return FilterField.Match.of(!isForSmallChildren(game));
        }
        return isAdultsOnly(game, tags) ? FilterField.Match.NO : FilterField.AGE.match(game, youngest);
    }

    private static FilterField.Match matchMood(Game game, Set<String> tags, int mood) {
        if (mood == TOGETHER) {
            return FilterField.COOPERATIVE.match(game, 1);
        }
        if (mood == PARTY && tags.stream().map(Question::normalize).anyMatch(PARTY_TAG::equals)) {
            return FilterField.Match.YES;
        }
        if (mood == PARTY && (game.maxPlayers != null && game.maxPlayers < PARTY_PLAYERS
                || game.maxMinutes != null && game.maxMinutes > PARTY_MINUTES)) {
            return FilterField.Match.NO;
        }
        FilterField.Match easy = FilterField.COMPLEXITY.match(game, 1);
        if (mood == PARTY && easy == FilterField.Match.YES && (game.maxPlayers == null || game.maxMinutes == null)) {
            return FilterField.Match.UNKNOWN;
        }
        if (mood == TRICKY && easy != FilterField.Match.UNKNOWN) {
            return FilterField.Match.of(easy == FilterField.Match.NO);
        }
        return easy;
    }

    private static String normalize(String tag) {
        return tag.replaceAll("\\s", "").toUpperCase(Locale.GERMAN);
    }

    private static FilterField.Option mood(int value, String label) {
        return new FilterField.Option(value, label, label);
    }

    private static List<FilterField.Option> withAdults(List<FilterField.Option> ages) {
        List<FilterField.Option> all = new ArrayList<>(ages);
        all.add(new FilterField.Option(18, "18+", "alle erwachsen"));
        return List.copyOf(all);
    }
}
