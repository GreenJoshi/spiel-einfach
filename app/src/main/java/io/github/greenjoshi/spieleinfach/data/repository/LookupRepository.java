package io.github.greenjoshi.spieleinfach.data.repository;

import android.util.Log;

import androidx.annotation.Nullable;

import java.text.DateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.local.GameDao;
import io.github.greenjoshi.spieleinfach.data.local.OneTimeTasks;
import io.github.greenjoshi.spieleinfach.data.local.PlayDao;
import io.github.greenjoshi.spieleinfach.data.remote.BggClient;
import io.github.greenjoshi.spieleinfach.data.remote.GameUpcClient;
import io.github.greenjoshi.spieleinfach.data.remote.LookupException;
import io.github.greenjoshi.spieleinfach.data.remote.WikidataClient;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.ChildrensGames;
import io.github.greenjoshi.spieleinfach.domain.DetailField;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameCandidate;
import io.github.greenjoshi.spieleinfach.domain.PlayHistory;
import io.github.greenjoshi.spieleinfach.domain.TitleHints;

/** Bündelt die Datenquellen. Alle Methoden blockieren und gehören in einen Hintergrund-Thread. */
@Singleton
public class LookupRepository {
    /** Rücksicht auf die BGG-Server bei vielen Spielen hintereinander. */
    private static final long PAUSE_BETWEEN_REQUESTS_MS = 2000;
    private static final long SHORT_PAUSE_MS = 500;
    private final GameUpcClient gameUpc;
    private final BggClient bgg;
    private final WikidataClient wikidata;
    private final GameDao dao;
    private final PlayDao plays;
    private final OneTimeTasks tasks;

    /** Vorausgefülltes Spiel; hint erklärt, falls Angaben fehlen. */
    public record Draft(Game game, @Nullable String hint) {
    }

    @Inject
    public LookupRepository(GameUpcClient gameUpc, BggClient bgg, WikidataClient wikidata,
                            GameDao dao, PlayDao plays, OneTimeTasks tasks) {
        this.tasks = tasks;
        this.gameUpc = gameUpc;
        this.bgg = bgg;
        this.wikidata = wikidata;
        this.dao = dao;
        this.plays = plays;
    }

    /** Für den Blick aufs Handy im Laden: Haben wir das, und kennen wir es schon? */
    public String describeOwned(Game game) {
        String text = game.givenAwayAt == null ? "Habt ihr schon." : "Hattet ihr schon, weitergegeben am "
                + DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.GERMANY).format(new Date(game.givenAwayAt)) + ".";
        if (!game.isPlayedOnce()) {
            return text;
        }
        String played = new PlayHistory(plays.playsOf(game.id), plays.people()).describe(game);
        return text + " " + (played.isEmpty() ? "Noch nicht gespielt" : played) + ".";
    }

    @Nullable
    public Game findOwned(String ean) {
        return dao.findByEan(ean);
    }

    public List<GameCandidate> findByEan(String ean) throws LookupException {
        return gameUpc.findByEan(ean);
    }

    /** Nur zur Beschleunigung, darum ohne Fehlermeldung. */
    public void warmUpBarcodes() {
        try {
            gameUpc.warmUp();
        } catch (LookupException e) {
            Log.i("LookupRepository", "Nicht geweckt: " + e.getMessage());
        }
    }

    /** Meldet GameUPC, welches Spiel zu dem gescannten Barcode gehört. Klappt es nicht, stört das niemanden. */
    public void confirmBarcode(String ean, int bggId) {
        try {
            gameUpc.confirm(ean, bggId);
        } catch (LookupException e) {
            Log.w("LookupRepository", "Nicht zurückgemeldet: " + e.getMessage());
        }
    }

    public boolean canSearchByTitle() {
        return bgg.isConfigured();
    }

    public List<GameCandidate> findByTitle(String title) throws LookupException {
        if (!bgg.isConfigured()) {
            throw new LookupException("Die Titelsuche braucht den BoardGameGeek-Token (Einstellungen, Datenquellen). "
                    + "Mit Barcode geht es schon.");
        }
        return bgg.search(title);
    }

    /**
     * Ergänzt fehlende Eckdaten von BGG. Jedes Spiel wird nur einmal abgefragt, und nach einem Fehler geht es
     * beim nächsten Start weiter.
     */
    public void completeSavedGames() {
        tasks.run("childrensGames", this::markChildrensGames);
        if (!bgg.isConfigured()) {
            return;
        }
        tasks.run("bggDescriptions", dao::askAgainForDescriptions);
        List<Integer> open = dao.findUnchecked(true).stream().map(game -> game.bggId).distinct()
                .collect(Collectors.toList());
        try {
            for (int start = 0; start < open.size(); start += BggClient.MAX_IDS_PER_REQUEST) {
                if (start > 0) {
                    Thread.sleep(PAUSE_BETWEEN_REQUESTS_MS);
                }
                List<Integer> batch = open.subList(start,
                        Math.min(start + BggClient.MAX_IDS_PER_REQUEST, open.size()));
                for (Game details : bgg.details(batch)) {
                    fillGaps(details);
                }
                dao.markChecked(batch, System.currentTimeMillis());
            }
        } catch (LookupException e) {
            Log.w("LookupRepository", "Nachladen abgebrochen: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Die Kategorie kam erst später dazu; schon erfasste Spiele sollen sie auch bekommen. */
    private void markChildrensGames() {
        List<Game> games = dao.findOwn();
        for (Game game : games) {
            Set<Category> categories = new TreeSet<>(Category.parse(game.categories));
            if (ChildrensGames.matches(game, false) && categories.add(Category.CHILDREN)) {
                dao.setCategories(game.id, Category.format(categories));
            }
        }
    }

    private void fillGaps(Game details) {
        dao.fillGaps(details.bggId, details.minPlayers, details.maxPlayers, details.bestPlayers,
                details.minMinutes, details.maxMinutes, details.minAge, details.complexity,
                details.categories, details.cooperative, details.description, details.descriptionUrl);
    }

    public String detailsSource() {
        return bgg.isConfigured() ? "BoardGameGeek und Wikidata" : "Wikidata";
    }

    /** Mit Token zuerst BoardGameGeek, alles Weitere füllt nur die Lücken. Schlüssel: BGG-Nummer. */
    private Map<Integer, Game> details(List<Integer> bggIds) throws LookupException {
        return complete(bgg.isConfigured() ? byBggId(bgg.details(bggIds)) : new HashMap<>(), bggIds);
    }

    /** Ergänzt aus Wikidata, von dort kommen auch die deutschen Beschreibungen. */
    private Map<Integer, Game> complete(Map<Integer, Game> found, List<Integer> bggIds) throws LookupException {
        try {
            for (int start = 0; start < bggIds.size(); start += WikidataClient.MAX_IDS_PER_REQUEST) {
                merge(found, wikidata.details(bggIds.subList(start,
                        Math.min(start + WikidataClient.MAX_IDS_PER_REQUEST, bggIds.size()))));
            }
        } catch (LookupException e) {
            if (found.isEmpty()) {
                throw e;
            }
            Log.w("LookupRepository", "Ohne Ergänzung: " + e.getMessage());
        }
        return found;
    }

    private static void merge(Map<Integer, Game> found, List<Game> extras) {
        byBggId(extras).forEach((id, extra) -> {
            Game known = found.putIfAbsent(id, extra);
            if (known != null) {
                DetailField.fillGaps(known, extra);
            }
        });
    }

    private static Map<Integer, Game> byBggId(List<Game> games) {
        Map<Integer, Game> byId = new HashMap<>();
        games.forEach(game -> byId.putIfAbsent(game.bggId, game));
        return byId;
    }

    /** Neue Angaben zu einem Spiel. matched = so heißt der Treffer, wenn die Zuordnung noch unsicher ist. */
    public record Update(Game current, Game found, @Nullable String matched) {
    }

    /**
     * Sucht Neues zu einem Spiel oder, mit gameId null, zu allen. Jeder Fund geht einzeln an onFound;
     * cancelled bricht zwischen zwei Anfragen ab.
     */
    public void findUpdates(@Nullable String gameId, Consumer<Update> onFound, BooleanSupplier cancelled)
            throws LookupException {
        List<Game> games = gameId == null ? dao.findOwn()
                : Stream.of(dao.find(gameId)).filter(Objects::nonNull).collect(Collectors.toList());
        List<Game> known = games.stream().filter(game -> game.bggId != null).collect(Collectors.toList());
        int size = bgg.isConfigured() ? BggClient.MAX_IDS_PER_REQUEST : WikidataClient.MAX_IDS_PER_REQUEST;
        for (int start = 0; start < known.size() && !cancelled.getAsBoolean(); start += size) {
            if (start > 0) {
                pause();
            }
            List<Game> batch = known.subList(start, Math.min(start + size, known.size()));
            Map<Integer, Game> details = details(batch.stream().map(game -> game.bggId).distinct()
                    .collect(Collectors.toList()));
            for (Game game : batch) {
                Game found = details.getOrDefault(game.bggId, new Game());
                TitleHints.apply(found, game.title);
                report(new Update(game, found, null), onFound);
            }
        }
        boolean first = known.isEmpty();
        for (Game game : games) {
            if (game.bggId != null || cancelled.getAsBoolean()) {
                continue;
            }
            if (!first) {
                pause();
            }
            first = false;
            report(match(game), onFound);
        }
    }

    /** Von Hand eingetragen: Der Barcode-Dienst kennt neue Codes oft erst nach einiger Zeit. */
    private Update match(Game game) throws LookupException {
        List<GameCandidate> candidates = game.ean != null ? gameUpc.findByEan(game.ean) : List.of();
        if (candidates.isEmpty() && bgg.isConfigured()) {
            candidates = bgg.search(game.title);
        }
        Game found = new Game();
        if (candidates.isEmpty()) {
            TitleHints.apply(found, game.title);
            return new Update(game, found, null);
        }
        GameCandidate best = candidates.get(0);
        found = details(List.of(best.bggId())).getOrDefault(best.bggId(), found);
        TitleHints.apply(found, game.title, best.name());
        found.bggId = best.bggId();
        found.coverUrl = best.coverUrl() != null ? best.coverUrl() : found.coverUrl;
        return new Update(game, found, best.name());
    }

    private static void report(Update update, Consumer<Update> onFound) {
        if (update.current().coverUrl != null) {
            update.found().coverUrl = null;
        }
        if (update.matched() != null || !DetailField.differences(update.current(), update.found()).isEmpty()) {
            onFound.accept(update);
        }
    }

    /** Rücksicht auf die kostenlosen Dienste. */
    private void pause() throws LookupException {
        try {
            Thread.sleep(bgg.isConfigured() ? PAUSE_BETWEEN_REQUESTS_MS : SHORT_PAUSE_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LookupException("Abgebrochen.");
        }
    }

    /** Ersatz, wenn BoardGameGeek gerade nicht antwortet; ohne Ergebnis ein leeres Spiel. */
    private Game withoutBgg(int bggId) {
        try {
            return complete(new HashMap<>(), List.of(bggId)).getOrDefault(bggId, new Game());
        } catch (LookupException e) {
            return new Game();
        }
    }

    public Draft createDraft(GameCandidate candidate, @Nullable String ean) {
        if (ean != null) {
            gameUpc.chooseEdition(ean, candidate.editionId());
        }
        Game game = new Game();
        String hint;
        try {
            game = details(List.of(candidate.bggId())).getOrDefault(candidate.bggId(), game);
            hint = game.bggId == null ? "Zu diesem Spiel gibt es noch keine Angaben. Du kannst sie eintragen oder "
                    + "später aktualisieren." : bgg.isConfigured() ? null
                    : "Bitte die Angaben kurz mit der Schachtel vergleichen.";
            if (bgg.isConfigured()) {
                game.detailsCheckedAt = System.currentTimeMillis();
            }
        } catch (LookupException e) {
            hint = e.getMessage() + "\nDu kannst trotzdem speichern und die Angaben später aktualisieren.";
            if (bgg.isConfigured()) {
                game = withoutBgg(candidate.bggId());
            }
        }
        TitleHints.apply(game, candidate.name());
        game.bggId = candidate.bggId();
        game.title = candidate.name();
        game.ean = ean;
        if (candidate.coverUrl() != null) {
            game.coverUrl = candidate.coverUrl();
        }
        // Mit anderem Barcode, etwa in einer Neuauflage; ob es dasselbe ist, entscheidet der Mensch.
        Game owned = dao.findByBggId(candidate.bggId());
        if (owned != null) {
            hint = "„" + owned.title + "“: " + describeOwned(owned) + (hint == null ? "" : "\n" + hint);
        }
        return new Draft(game, hint);
    }
}
