package io.github.greenjoshi.spieleinfach.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class CollectionQueryTest {
    private final Game catan = game("Catan", 3, 4, 120, 10, 2.3, false, 1);
    private final Game pandemie = game("Pandemie", 2, 4, 45, 8, 2.4, true, 2);
    private final Game aepfel = game("Äpfel", 2, 10, 20, 6, 1.0, false, 3);
    private final Game unknown = game("Unbekannt", null, null, null, null, null, false, 4);
    private final List<Game> all = List.of(unknown, catan, pandemie, aepfel);
    private final Map<String, Set<String>> labels = Map.of(
            catan.id, Set.of("klassiker"), pandemie.id, Set.of("klassiker", "silvester"));
    private final Map<String, String> shelves = Map.of(catan.id, "Wörter", pandemie.id, "Exit");
    private final CollectionQuery query = CollectionQuery.all(SortField.TITLE);

    @Test
    public void sortsTitlesInGermanOrder() {
        assertEquals(List.of("Äpfel", "Catan", "Pandemie", "Unbekannt"), titles(query));
    }

    @Test
    public void unknownValuesComeLast() {
        assertEquals(List.of("Äpfel", "Pandemie", "Catan", "Unbekannt"), titles(query.withSort(SortField.DURATION)));
        assertEquals(List.of("Äpfel", "Catan", "Pandemie", "Unbekannt"), titles(query.withSort(SortField.COMPLEXITY)));
        assertEquals(List.of("Unbekannt", "Äpfel", "Pandemie", "Catan"), titles(query.withSort(SortField.ADDED)));
    }

    @Test
    public void filtersByPlayers() {
        assertEquals(List.of("Äpfel", "Pandemie"), titles(query.withFilter(FilterField.PLAYERS, 2)));
        assertEquals(List.of("Äpfel"), titles(query.withFilter(FilterField.PLAYERS, 8)));
    }

    @Test
    public void combinesFiltersAndText() {
        CollectionQuery filtered = query.withFilter(FilterField.PLAYERS, 4).withFilter(FilterField.DURATION, 60)
                .withFilter(FilterField.AGE, 8);
        assertEquals(List.of("Äpfel", "Pandemie"), titles(filtered));
        assertEquals(List.of("Pandemie"), titles(filtered.withFilter(FilterField.COOPERATIVE, 1)));
        assertEquals(List.of("Äpfel"), titles(filtered.withFilter(FilterField.COOPERATIVE, 0)));
        assertEquals(List.of("Pandemie"), titles(filtered.withFilter(FilterField.COMPLEXITY, 2)));
        assertEquals(List.of("Äpfel"), titles(filtered.withText(" ÄPF")));
    }

    @Test
    public void countsOnlyGamesHiddenForMissingData() {
        assertEquals(1, query.withFilter(FilterField.AGE, 6).apply(all, labels, shelves).hiddenUnknown());
        assertEquals(0, query.withFilter(FilterField.AGE, 6).withFilter(FilterField.COOPERATIVE, 1)
                .apply(all, labels, shelves).hiddenUnknown());
        assertEquals(0, query.apply(all, labels, shelves).hiddenUnknown());
    }

    @Test
    public void gameNeedsAllChosenTags() {
        CollectionQuery classics = query.withTag("klassiker", true);
        assertEquals(List.of("Catan", "Pandemie"), titles(classics));
        assertEquals(List.of("Pandemie"), titles(classics.withTag("silvester", true)));
        assertEquals(2, classics.withTag("silvester", true).filterCount());
        assertEquals(4, titles(classics.withTag("klassiker", false)).size());
        assertEquals(4, titles(classics.withoutFilters()).size());
    }

    @Test
    public void removingFilterRestoresAll() {
        assertEquals(4, titles(query.withFilter(FilterField.AGE, 6).withFilter(FilterField.AGE, null)).size());
    }

    private List<String> titles(CollectionQuery q) {
        return q.apply(all, labels, shelves).games().stream().map(game -> game.title).collect(Collectors.toList());
    }

    @Test
    public void sortsByShelfAndPutsGamesWithoutOneLast() {
        assertEquals(List.of("Pandemie", "Catan", "Äpfel", "Unbekannt"), titles(query.withSort(SortField.SHELF)));
    }

    private static Game game(String title, Integer minPlayers, Integer maxPlayers, Integer minutes, Integer age,
                             Double complexity, boolean cooperative, long addedAt) {
        Game game = new Game();
        game.title = title;
        game.minPlayers = minPlayers;
        game.maxPlayers = maxPlayers;
        game.maxMinutes = minutes;
        game.minAge = age;
        game.complexity = complexity;
        game.cooperative = cooperative;
        game.addedAt = addedAt;
        return game;
    }
}
