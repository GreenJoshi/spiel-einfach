package io.github.greenjoshi.spieleinfach.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

public class RecommenderTest {
    private final Game catan = game("Catan", 3, 4, "4", 120, 10, 2.3, false);
    private final Game pandemie = game("Pandemie", 2, 4, "4", 45, 8, 2.4, true);
    private final Game dobble = game("Dobble", 2, 8, null, 15, 6, 1.0, false);
    private final Game azul = game("Azul", 2, 4, "2", 45, 8, 1.8, false);
    private final Game adult = game("Ab achtzehn", 4, 20, "8+", 30, null, 1.2, false);
    private final Game unknown = game("Unbekannt", null, null, null, null, null, null, false);
    private final Recommender recommender = new Recommender(
            List.of(catan, pandemie, dobble, azul, adult, unknown),
            Map.of(adult.id, Set.of("ü 18"), catan.id, Set.of("party")), new PlayHistory(List.of(), List.of()), Set.of(), Set.of(),
            CategoryWish.NONE);

    @Test
    public void withoutAnswersEverythingIsPossible() {
        assertEquals(6, recommender.suggest(Map.of(), 1).size());
    }

    @Test
    public void idealPlayerCountComesFirstAndUnknownLast() {
        List<Recommender.Suggestion> found = recommender.suggest(Map.of(Question.PLAYERS, 2), 1);
        assertEquals("Azul", found.get(0).game().title);
        assertEquals(List.of("Ideal mit 2"), found.get(0).reasons());
        assertEquals("Unbekannt", found.get(3).game().title);
        assertEquals(List.of("Spielerzahl bitte prüfen: Angabe fehlt"), found.get(3).reasons());
        assertEquals(Set.of("Azul", "Dobble", "Pandemie", "Unbekannt"), titles(Map.of(Question.PLAYERS, 2)));
    }

    @Test
    public void adultGamesNeverShowUpWithMinors() {
        for (int age : new int[]{4, 8, 16}) {
            assertFalse(titles(Map.of(Question.AGE, age)).contains("Ab achtzehn"));
        }
        assertTrue(titles(Map.of(Question.AGE, 18)).contains("Ab achtzehn"));
        assertEquals(List.of("Nur für Erwachsene"), recommender.suggest(Map.of(), 1).stream()
                .filter(suggestion -> suggestion.game() == adult).findFirst().orElseThrow().reasons());
    }

    @Test
    public void cleverKidsSeeGamesUpToFourYearsAhead() {
        assertEquals(Set.of("Dobble", "Pandemie", "Azul"), Set.copyOf(clever(Map.of(Question.AGE, 4))));
        assertEquals(List.of("Catan"), clever(Map.of(Question.AGE, 8)));
        assertEquals(List.of("Pandemie"), clever(Map.of(Question.AGE, 6, Question.MOOD, Question.TOGETHER)));
        assertTrue(clever(Map.of()).isEmpty());
        assertTrue(clever(Map.of(Question.AGE, 18)).isEmpty());
    }

    @Test
    public void cleverKidsNeverSeeAdultGames() {
        Game marked = game("Markiert", 2, 4, null, 30, 16, 1.0, false);
        Game rated = game("Ab 18", 2, 4, null, 30, 18, 1.0, false);
        Recommender strict = new Recommender(List.of(marked, rated), Map.of(marked.id, Set.of("Ü18")),
                new PlayHistory(List.of(), List.of()), Set.of(), Set.of(), CategoryWish.NONE);
        for (int age : new int[]{12, 14, 16}) {
            assertTrue(strict.suggestForCleverKids(Map.of(Question.AGE, age), 1).isEmpty());
        }
    }

    @Test
    public void smallChildrensGamesAreNotForAdults() {
        Game orchard = game("Obstgarten", 1, 4, null, 10, 3, 1.0, false);
        Recommender family = new Recommender(List.of(orchard, dobble, azul), Map.of(),
                new PlayHistory(List.of(), List.of()), Set.of(), Set.of(orchard.id), CategoryWish.NONE);
        assertEquals(List.of("Azul", "Dobble"), family.suggest(Map.of(Question.AGE, 18), 1).stream()
                .map(found -> found.game().title).sorted().collect(Collectors.toList()));
        for (long seed = 0; seed < 20; seed++) {
            assertEquals("Obstgarten", family.suggest(Map.of(), seed).get(2).game().title);
            assertEquals("Obstgarten", family.suggest(Map.of(Question.AGE, 12), seed).get(2).game().title);
            assertEquals("Obstgarten", family.suggest(Map.of(Question.AGE, 8), seed).get(0).game().title);
        }
    }

    @Test
    public void favoritesOnlyBreakTies() {
        Recommender withFavorite = new Recommender(List.of(catan, pandemie, dobble, azul), Map.of(),
                new PlayHistory(List.of(), List.of()), Set.of(), Set.of(dobble.id), CategoryWish.NONE);
        for (long seed = 0; seed < 20; seed++) {
            assertEquals("Dobble", withFavorite.suggest(Map.of(), seed).get(0).game().title);
            List<Recommender.Suggestion> forTwo = withFavorite.suggest(Map.of(Question.PLAYERS, 2), seed);
            assertEquals("Azul", forTwo.get(0).game().title);
            assertEquals("Dobble", forTwo.get(1).game().title);
        }
    }

    @Test
    public void slightlyLongerGamesComeLast() {
        Game atLimit = game("Eine Stunde", 2, 4, null, 60, 8, 2.0, false);
        Game longer = game("Knapp drüber", 2, 4, "2", 90, 8, 2.0, false);
        Game tooLong = game("Zu lang", 2, 4, "2", 91, 8, 2.0, false);
        Recommender evening = new Recommender(List.of(tooLong, longer, unknown, atLimit), Map.of(),
                new PlayHistory(List.of(), List.of()), Set.of(), Set.of(longer.id), CategoryWish.NONE);
        for (long seed = 0; seed < 20; seed++) {
            List<Recommender.Suggestion> found = evening.suggest(
                    Map.of(Question.DURATION, 60, Question.PLAYERS, 2), seed);
            assertEquals(List.of("Eine Stunde", "Unbekannt", "Knapp drüber"),
                    found.stream().map(suggestion -> suggestion.game().title).collect(Collectors.toList()));
            assertEquals("Dauert etwas länger: 90 Min.", found.get(2).reasons().get(1));
        }
    }

    private Set<String> wish(Set<Category> wanted, Set<Category> excluded) {
        Game chess = game("Schach", 2, 2, null, 30, 8, 3.0, false);
        chess.categories = "BOARD,STRATEGY";
        Game crew = game("Crew", 3, 5, null, 20, 10, 2.0, true);
        crew.categories = "CARDS,TRICK_TAKING";
        Game quiz = game("Quiz", 2, 8, null, 30, 10, 1.0, false);
        quiz.categories = "CARDS,QUIZ,STRATEGY";
        return new Recommender(List.of(chess, crew, quiz, unknown), Map.of(), new PlayHistory(List.of(), List.of()),
                Set.of(), Set.of(), new CategoryWish(wanted, excluded)).suggest(Map.of(), 1).stream()
                .map(found -> found.game().title).collect(Collectors.toSet());
    }

    @Test
    public void categoriesCanBeWantedAndExcluded() {
        assertEquals(Set.of("Crew", "Unbekannt"), wish(Set.of(), Set.of(Category.STRATEGY)));
        assertEquals(Set.of("Crew", "Quiz", "Unbekannt"),
                wish(Set.of(Category.TRICK_TAKING, Category.QUIZ), Set.of()));
        assertEquals(Set.of("Crew", "Unbekannt"), wish(Set.of(Category.CARDS), Set.of(Category.STRATEGY)));
        assertEquals(4, wish(Set.of(), Set.of()).size());
    }

    private List<String> clever(Map<Question, Integer> answers) {
        return recommender.suggestForCleverKids(answers, 1).stream().map(found -> found.game().title)
                .collect(Collectors.toList());
    }

    @Test
    public void moods() {
        assertEquals(Set.of("Ab achtzehn", "Azul", "Dobble", "Unbekannt"), titles(Map.of(Question.MOOD, Question.EASY)));
        assertEquals(Set.of("Catan", "Pandemie", "Unbekannt"), titles(Map.of(Question.MOOD, Question.TRICKY)));
        assertEquals(Set.of("Pandemie"), titles(Map.of(Question.MOOD, Question.TOGETHER)));
        // Catan nur wegen des eigenen Tags.
        assertEquals(Set.of("Ab achtzehn", "Catan", "Dobble", "Unbekannt"),
                titles(Map.of(Question.MOOD, Question.PARTY)));
    }

    @Test
    public void namesTheAnswerThatBlocks() {
        Map<Question, Integer> answers = Map.of(Question.PLAYERS, 5, Question.MOOD, Question.TOGETHER);
        assertTrue(recommender.suggest(answers, 1).isEmpty());
        assertEquals(Map.of(Question.PLAYERS, 1, Question.MOOD, 3), recommender.alternatives(answers));
    }

    @Test
    public void understandsIdealPlayerCounts() {
        Game game = new Game();
        game.bestPlayers = "2, 4–6";
        assertTrue(Recommender.isBestWith(game, 5));
        assertFalse(Recommender.isBestWith(game, 3));
        game.bestPlayers = "10+";
        assertTrue(Recommender.isBestWith(game, 8));
        game.bestPlayers = "viele";
        assertFalse(Recommender.isBestWith(game, 8));
    }

    @Test
    public void sameSeedKeepsTheOrder() {
        assertEquals(recommender.suggest(Map.of(), 7), recommender.suggest(Map.of(), 7));
    }

    private Set<String> titles(Map<Question, Integer> answers) {
        return recommender.suggest(answers, 1).stream().map(suggestion -> suggestion.game().title)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static Game game(String title, Integer minPlayers, Integer maxPlayers, String best, Integer minutes,
                             Integer age, Double complexity, boolean cooperative) {
        Game game = new Game();
        game.title = title;
        game.minPlayers = minPlayers;
        game.maxPlayers = maxPlayers;
        game.bestPlayers = best;
        game.maxMinutes = minutes;
        game.minAge = age;
        game.complexity = complexity;
        game.cooperative = cooperative;
        return game;
    }
}
