package io.github.greenjoshi.spieleinfach.ui;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.repository.GameRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LabelRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LoanRepository;
import io.github.greenjoshi.spieleinfach.data.repository.PlayRepository;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.CategoryWish;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameLabel;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.LabelWithCount;
import io.github.greenjoshi.spieleinfach.domain.LoanWithGame;
import io.github.greenjoshi.spieleinfach.domain.Person;
import io.github.greenjoshi.spieleinfach.domain.PlayHistory;
import io.github.greenjoshi.spieleinfach.domain.Question;
import io.github.greenjoshi.spieleinfach.domain.Recommender;

/** Antworten und Vorschläge; gehört zur Activity, weil Fragen und Vorschläge zwei Seiten sind. */
@HiltViewModel
public class PlayViewModel extends ViewModel {
    /** Alle passenden Spiele, beste zuerst; alternatives und withoutCategories sind nur gefüllt, wenn keines passt. */
    record State(boolean collectionEmpty, List<Recommender.Suggestion> suggestions,
                 List<Recommender.Suggestion> cleverKids, Map<Question, Integer> alternatives,
                 int withoutCategories, Map<String, String> shelves) {
    }

    private final Map<Question, Integer> answers = new EnumMap<>(Question.class);
    private final LiveData<List<Game>> games;
    private final LiveData<List<LabelWithCount>> labels;
    private final LiveData<List<GameLabel>> links;
    private final LiveData<List<LoanWithGame>> loans;
    private final LiveData<PlayHistory> history;
    private final LiveData<List<String>> favorites;
    /** IDs der Mitspielenden; leer = offen. */
    private final Set<String> group = new HashSet<>();
    private final Set<Category> wanted = EnumSet.noneOf(Category.class);
    private final Set<Category> excluded = EnumSet.noneOf(Category.class);
    private final MediatorLiveData<State> state = new MediatorLiveData<>();
    private long seed;

    @Inject
    public PlayViewModel(GameRepository gameRepository, LabelRepository labelRepository, LoanRepository loanRepository,
                         PlayRepository playRepository) {
        games = gameRepository.observeAll();
        labels = labelRepository.observeAll();
        links = labelRepository.observeLinks();
        loans = loanRepository.observeAll();
        history = playRepository.observeHistory();
        favorites = gameRepository.observeFavorites();
        state.addSource(favorites, value -> update());
        state.addSource(history, value -> update());
        state.addSource(games, value -> update());
        state.addSource(labels, value -> update());
        state.addSource(links, value -> update());
        state.addSource(loans, value -> update());
        start();
    }

    LiveData<State> getState() {
        return state;
    }

    @Nullable
    Integer getAnswer(Question question) {
        return answers.get(question);
    }

    /** value null lässt die Frage offen. */
    void answer(Question question, @Nullable Integer value) {
        if (value == null) {
            answers.remove(question);
        } else {
            answers.put(question, value);
        }
    }

    /** Nur beobachten, wo die Namen gebraucht werden. */
    LiveData<List<Person>> getFamily() {
        return Transformations.map(history, PlayHistory::family);
    }

    boolean isPlaying(Person person) {
        return group.contains(person.id);
    }

    void setPlaying(Person person, boolean playing) {
        if (playing) {
            group.add(person.id);
        } else {
            group.remove(person.id);
        }
    }

    /** Nur Kategorien, die in der Sammlung vorkommen. */
    LiveData<Set<Category>> getCategories() {
        return Transformations.distinctUntilChanged(Transformations.map(games, PlayViewModel::categoriesOf));
    }

    /** true = gewünscht, false = ausgeschlossen, null = egal. */
    @Nullable
    Boolean getWish(Category category) {
        return wanted.contains(category) ? Boolean.TRUE : excluded.contains(category) ? Boolean.FALSE : null;
    }

    /** Egal, gewünscht, ausgeschlossen und wieder von vorn. */
    void nextWish(Category category) {
        if (wanted.remove(category)) {
            excluded.add(category);
        } else if (!excluded.remove(category)) {
            wanted.add(category);
        }
    }

    void dropCategories() {
        wanted.clear();
        excluded.clear();
        start();
    }

    boolean hasAnswers() {
        return !answers.isEmpty() || !group.isEmpty() || !wanted.isEmpty() || !excluded.isEmpty();
    }

    void reset() {
        answers.clear();
        group.clear();
        dropCategories();
    }

    /** Neue Runde: mischt gleich gute Spiele neu. */
    void start() {
        seed = System.nanoTime();
        update();
    }

    void drop(Question question) {
        answer(question, null);
        start();
    }

    private void update() {
        if (games.getValue() == null || labels.getValue() == null || links.getValue() == null
                || loans.getValue() == null || history.getValue() == null
                || favorites.getValue() == null) {
            return;
        }
        group.retainAll(history.getValue().family().stream().map(person -> person.id).collect(Collectors.toSet()));
        Set<Category> available = categoriesOf(games.getValue());
        wanted.retainAll(available);
        excluded.retainAll(available);
        CategoryWish wish = new CategoryWish(Set.copyOf(wanted), Set.copyOf(excluded));
        Recommender recommender = recommender(wish);
        List<Recommender.Suggestion> all = recommender.suggest(answers, seed);
        state.setValue(new State(games.getValue().isEmpty(), all, recommender.suggestForCleverKids(answers, seed),
                all.isEmpty() ? recommender.alternatives(answers) : Map.of(),
                all.isEmpty() && !wish.equals(CategoryWish.NONE)
                        ? recommender(CategoryWish.NONE).suggest(answers, seed).size() : 0,
                LabelWithCount.shelves(labels.getValue(), links.getValue())));
    }

    private Recommender recommender(CategoryWish wish) {
        return new Recommender(gamesAtHome(), tagsByGame(), history.getValue(), Set.copyOf(group),
                Set.copyOf(favorites.getValue()), wish);
    }

    private static Set<Category> categoriesOf(List<Game> games) {
        Set<Category> categories = EnumSet.noneOf(Category.class);
        games.forEach(game -> categories.addAll(Category.parse(game.categories)));
        return categories;
    }

    private List<Game> gamesAtHome() {
        Set<String> lent = loans.getValue().stream().map(entry -> entry.loan.gameId).collect(Collectors.toSet());
        return games.getValue().stream().filter(game -> !lent.contains(game.id)).collect(Collectors.toList());
    }

    private Map<String, Set<String>> tagsByGame() {
        Map<String, String> tagNames = new HashMap<>();
        for (LabelWithCount entry : labels.getValue()) {
            if (entry.label.kind == Label.Kind.TAG) {
                tagNames.put(entry.label.id, entry.label.name);
            }
        }
        Map<String, Set<String>> tags = new HashMap<>();
        for (GameLabel link : links.getValue()) {
            String name = tagNames.get(link.labelId);
            if (name != null) {
                tags.computeIfAbsent(link.gameId, id -> new HashSet<>()).add(name);
            }
        }
        return tags;
    }
}
