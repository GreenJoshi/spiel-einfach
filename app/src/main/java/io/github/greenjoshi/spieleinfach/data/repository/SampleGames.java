package io.github.greenjoshi.spieleinfach.data.repository;

import androidx.annotation.Nullable;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.stream.Collectors;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.local.AppDatabase;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.Label;

/**
 * Beispielspiele zum Ausprobieren. Sie sind an ihrer ID erkennbar und haben weder Barcode noch
 * BGG-Nummer, kommen also echten Spielen nie in die Quere.
 */
@Singleton
public class SampleGames {
    private static final String ID_PREFIX = "sample-";
    private final AppDatabase database;
    private final ExecutorService executor;

    private record Sample(String title, int minPlayers, int maxPlayers, @Nullable String bestPlayers,
                          int minMinutes, int maxMinutes, int minAge, double complexity, boolean cooperative,
                          List<String> tags, List<Category> categories, @Nullable Boolean playOnce) {
        Sample(String title, int minPlayers, int maxPlayers, @Nullable String bestPlayers, int minMinutes,
               int maxMinutes, int minAge, double complexity, boolean cooperative, List<String> tags,
               List<Category> categories) {
            this(title, minPlayers, maxPlayers, bestPlayers, minMinutes, maxMinutes, minAge, complexity,
                    cooperative, tags, categories, null);
        }
    }

    private static final List<Sample> SAMPLES = List.of(
            new Sample("Azul", 2, 4, "2", 30, 45, 8, 1.8, false, List.of(),
                    List.of(Category.TILES, Category.STRATEGY)),
            new Sample("Carcassonne", 2, 5, "2", 30, 45, 7, 1.9, false, List.of(),
                    List.of(Category.TILES, Category.STRATEGY)),
            new Sample("Catan", 3, 4, "4", 60, 120, 10, 2.3, false, List.of(),
                    List.of(Category.BOARD, Category.STRATEGY)),
            new Sample("Codenames", 4, 8, "6, 8", 15, 15, 10, 1.3, false, List.of("Party"),
                    List.of(Category.PARTY, Category.WORDS)),
            new Sample("Die Crew", 3, 5, "4", 20, 20, 10, 2.0, true, List.of(),
                    List.of(Category.CARDS, Category.TRICK_TAKING, Category.LOGIC)),
            new Sample("Dobble", 2, 8, null, 15, 15, 6, 1.0, false, List.of("Party"),
                    List.of(Category.REACTION)),
            new Sample("Erster Obstgarten", 1, 4, null, 10, 10, 2, 1.0, true, List.of(),
                    List.of(Category.BOARD, Category.CHILDREN)),
            new Sample("Flügelschlag", 1, 5, "3", 40, 70, 10, 2.5, false, List.of(),
                    List.of(Category.BOARD, Category.STRATEGY)),
            new Sample("Just One", 3, 7, "6, 7", 20, 20, 8, 1.0, true, List.of("Party"),
                    List.of(Category.PARTY, Category.WORDS)),
            new Sample("Kampf gegen das Spießertum", 4, 20, "8+", 30, 90, 18, 1.2, false, List.of("Party", "Ü18"),
                    List.of(Category.PARTY, Category.CARDS)),
            new Sample("Pandemie", 2, 4, "4", 45, 45, 8, 2.4, true, List.of(),
                    List.of(Category.BOARD, Category.STRATEGY)),
            new Sample("Terraforming Mars", 1, 5, "3", 120, 120, 12, 3.3, false, List.of(),
                    List.of(Category.BOARD, Category.STRATEGY)),
            new Sample("Zug um Zug: Europa", 2, 5, "4", 30, 60, 8, 1.9, false, List.of(),
                    List.of(Category.BOARD, Category.STRATEGY)),
            // Neue am Ende: Die Nummer gehört zur ID.
            new Sample("EXIT: Die verlassene Hütte", 1, 4, null, 45, 90, 12, 2.6, true, List.of(),
                    List.of(Category.ESCAPE, Category.LOGIC)),
            new Sample("Escape Room: Das Spiel", 3, 5, "4", 60, 60, 16, 2.4, true, List.of(),
                    List.of(Category.ESCAPE, Category.LOGIC)),
            new Sample("Unlock! Escape Adventures", 1, 6, "2, 3", 45, 75, 10, 2.1, true, List.of(),
                    List.of(Category.CARDS, Category.ESCAPE, Category.LOGIC)),
            new Sample("Hidden Games Tatort: Klein-Borstelheim", 1, 6, "2, 3", 90, 150, 14, 2.3, true, List.of(),
                    List.of(Category.CRIME, Category.LOGIC)),
            new Sample("MicroMacro: Crime City", 1, 4, "2", 15, 45, 12, 1.1, true, List.of(),
                    List.of(Category.CRIME)),
            new Sample("Sherlock Holmes Criminal-Cabinet", 1, 8, "2, 3", 60, 120, 14, 2.7, true, List.of(),
                    List.of(Category.CRIME, Category.LOGIC)),
            // Jede Runde anders, deshalb trotz der Kategorie beliebig oft spielbar.
            new Sample("Cluedo", 3, 6, "4, 5", 45, 60, 8, 1.6, false, List.of(),
                    List.of(Category.BOARD, Category.CRIME), false));

    @Inject
    public SampleGames(AppDatabase database, ExecutorService executor) {
        this.database = database;
        this.executor = executor;
    }

    public static boolean isSample(Game game) {
        return game.id.startsWith(ID_PREFIX);
    }

    public void add() {
        executor.execute(() -> database.runInTransaction(() -> {
            for (int i = 0; i < SAMPLES.size(); i++) {
                Sample sample = SAMPLES.get(i);
                Game game = toGame(ID_PREFIX + i, sample);
                database.gameDao().save(game);
                database.labelDao().setLabelsOfGame(game.id, sample.tags().stream().map(this::tagId).collect(Collectors.toList()));
            }
        }));
    }

    public void remove() {
        executor.execute(() -> database.gameDao().deleteByIdPrefix(ID_PREFIX));
    }

    private String tagId(String name) {
        Label tag = new Label();
        tag.name = name;
        return database.labelDao().createOrFind(tag);
    }

    private static Game toGame(String id, Sample sample) {
        Game game = new Game();
        game.id = id;
        game.title = sample.title();
        game.minPlayers = sample.minPlayers();
        game.maxPlayers = sample.maxPlayers();
        game.bestPlayers = sample.bestPlayers();
        game.minMinutes = sample.minMinutes();
        game.maxMinutes = sample.maxMinutes();
        game.minAge = sample.minAge();
        game.complexity = sample.complexity();
        game.cooperative = sample.cooperative();
        game.categories = Category.format(sample.categories());
        game.playOnce = sample.playOnce();
        return game;
    }
}
