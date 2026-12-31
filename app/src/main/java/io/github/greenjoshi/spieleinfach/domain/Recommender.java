package io.github.greenjoshi.spieleinfach.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Wählt passende Spiele nach festen Regeln aus; arbeitet nur mit den eigenen Daten. */
public final class Recommender {
    private static final Pattern PLAYER_COUNTS = Pattern.compile("(\\d{1,3})(?:\\s*[-–]\\s*(\\d{1,3}))?");
    private static final int CLEVER_KIDS_YEARS = 4;
    private static final int BEST_PLAYERS_SCORE = 3;
    private static final int USES_TIME_SCORE = 1;
    private static final int UNKNOWN_SCORE = -4;
    private static final int TOO_CHILDISH_SCORE = -2;
    /** Schwerer als alle anderen Punkte zusammen, damit solche Spiele hinter den passenden stehen. */
    private static final int TOO_LONG_SCORE = -20;
    /** So viel länger gilt noch als knapp daneben, höchstens aber die Hälfte der gewünschten Zeit. */
    private static final int MAX_EXTRA_MINUTES = 30;
    /** Ab diesem Alter der jüngsten Person rücken Kleinkinderspiele nach hinten. */
    private static final int OUTGROWN_AGE = 10;

    /** Ein Vorschlag mit Gründen und fehlenden Angaben; known = die Lösung kennt schon jemand aus der Runde. */
    public record Suggestion(Game game, List<String> reasons, int score, boolean known, boolean favorite) {
    }

    private final List<Game> games;
    private final Map<String, Set<String>> tagsByGame;
    private final PlayHistory history;
    private final Set<String> group;
    private final Set<String> favorites;
    private final CategoryWish categories;

    /**
     * tagsByGame enthält je Spiel-ID die Namen seiner Tags, group die IDs der Mitspielenden (leer = offen),
     * favorites die IDs der Lieblingsspiele.
     */
    public Recommender(List<Game> games, Map<String, Set<String>> tagsByGame, PlayHistory history,
                       Set<String> group, Set<String> favorites, CategoryWish categories) {
        this.games = games;
        this.tagsByGame = tagsByGame;
        this.history = history;
        this.group = group;
        this.favorites = favorites;
        this.categories = categories;
    }

    /**
     * Für pfiffige Kinder: passt zu allen Antworten, ist aber laut Schachtel erst für bis zu vier Jahre
     * ältere Kinder. Leer ohne Altersangabe und unter Erwachsenen.
     */
    public List<Suggestion> suggestForCleverKids(Map<Question, Integer> answers, long seed) {
        Integer youngest = answers.get(Question.AGE);
        if (youngest == null || youngest >= Question.ADULT_AGE) {
            return List.of();
        }
        Map<Question, Integer> older = new EnumMap<>(answers);
        older.put(Question.AGE, Math.min(youngest + CLEVER_KIDS_YEARS, Question.ADULT_AGE - 1));
        return suggest(older, seed).stream()
                .filter(suggestion -> suggestion.game().minAge != null && suggestion.game().minAge > youngest)
                .collect(Collectors.toList());
    }

    /**
     * Beste zuerst, bei gleicher Punktzahl Favoriten vorn, schon Bekannte am Ende. seed mischt den Rest,
     * damit nicht immer dieselben vorne stehen.
     */
    public List<Suggestion> suggest(Map<Question, Integer> answers, long seed) {
        List<Game> shuffled = new ArrayList<>(games);
        Collections.shuffle(shuffled, new Random(seed));
        List<Suggestion> suggestions = new ArrayList<>();
        for (Game game : shuffled) {
            Suggestion suggestion = rate(game, answers);
            if (suggestion != null) {
                suggestions.add(suggestion);
            }
        }
        suggestions.sort(Comparator.comparing(Suggestion::known)
                .thenComparing(Comparator.comparingInt(Suggestion::score).reversed())
                .thenComparing(Comparator.comparing(Suggestion::favorite).reversed()));
        return suggestions;
    }

    /** Welche einzelne Angabe man weglassen könnte und wie viele Spiele dann passen. */
    public Map<Question, Integer> alternatives(Map<Question, Integer> answers) {
        Map<Question, Integer> counts = new EnumMap<>(Question.class);
        for (Question question : answers.keySet()) {
            Map<Question, Integer> fewer = new EnumMap<>(answers);
            fewer.remove(question);
            int count = suggest(fewer, 0).size();
            if (count > 0) {
                counts.put(question, count);
            }
        }
        return counts;
    }

    /** Liefert null, wenn das Spiel einer Antwort widerspricht. */
    private Suggestion rate(Game game, Map<Question, Integer> answers) {
        FilterField.Match category = categories.match(game);
        if (category == FilterField.Match.NO) {
            return null;
        }
        Set<String> tags = tagsByGame.getOrDefault(game.id, Set.of());
        List<String> reasons = new ArrayList<>();
        int score = 0;
        if (category == FilterField.Match.UNKNOWN) {
            score += UNKNOWN_SCORE;
            reasons.add("Kategorie bitte prüfen: Angabe fehlt");
        }
        for (Question question : Question.values()) {
            Integer value = answers.get(question);
            if (value == null) {
                continue;
            }
            switch (question.match(game, tags, value)) {
                case NO -> {
                    if (question != Question.DURATION || !isSlightlyLonger(game, value)) {
                        return null;
                    }
                    score += TOO_LONG_SCORE;
                    reasons.add("Dauert etwas länger: " + GameFormat.minutes(game) + " Min.");
                }
                case UNKNOWN -> {
                    score += UNKNOWN_SCORE;
                    reasons.add(question.shortLabel + " bitte prüfen: Angabe fehlt");
                }
                case YES -> {
                    if (question == Question.PLAYERS && isBestWith(game, value)) {
                        score += BEST_PLAYERS_SCORE;
                    }
                    if (question == Question.DURATION && longest(game) * 2 >= value) {
                        score += USES_TIME_SCORE;
                    }
                    String reason = reason(question, game, value);
                    if (reason != null) {
                        reasons.add(reason);
                    }
                }
            }
        }
        Integer youngest = answers.get(Question.AGE);
        if (Question.isForSmallChildren(game) && (youngest == null || youngest >= OUTGROWN_AGE)) {
            score += TOO_CHILDISH_SCORE;
        }
        if (Question.isAdultsOnly(game, tags)) {
            reasons.add("Nur für Erwachsene");
        }
        String played = history.describe(game);
        if (!played.isEmpty()) {
            reasons.add(0, played);
        }
        return new Suggestion(game, List.copyOf(reasons), score, history.isKnownTo(game, group),
                favorites.contains(game.id));
    }

    private static String reason(Question question, Game game, int value) {
        return switch (question) {
            case PLAYERS -> isBestWith(game, value) ? "Ideal mit " + (value == 8 ? "8 oder mehr" : value)
                    : "Für " + GameFormat.range(game.minPlayers, game.maxPlayers) + " Personen";
            case DURATION -> "Passt in eure Zeit: " + GameFormat.range(game.minMinutes, game.maxMinutes) + " Min.";
            case AGE -> game.minAge == null || value >= Question.ADULT_AGE ? null : "Ab " + game.minAge + " Jahren";
            case MOOD -> switch (value) {
                case Question.EASY -> "Schnell gelernt";
                case Question.TRICKY -> "Etwas zum Grübeln";
                case Question.TOGETHER -> "Ihr spielt gemeinsam";
                default -> "Gut für eine Party";
            };
        };
    }

    private static boolean isSlightlyLonger(Game game, int minutes) {
        return longest(game) <= minutes + Math.min(minutes / 2, MAX_EXTRA_MINUTES);
    }

    private static int longest(Game game) {
        return game.maxMinutes != null ? game.maxMinutes : game.minMinutes;
    }

    /** Versteht "3, 4", "3-5" und "8+"; 8 steht für "8 oder mehr". */
    static boolean isBestWith(Game game, int players) {
        if (game.bestPlayers == null) {
            return false;
        }
        Matcher matcher = PLAYER_COUNTS.matcher(game.bestPlayers);
        while (matcher.find()) {
            int from = Integer.parseInt(matcher.group(1));
            int to = matcher.group(2) == null ? from : Integer.parseInt(matcher.group(2));
            if (from <= players && players <= to || players == 8 && to >= 8) {
                return true;
            }
        }
        return false;
    }
}
