package io.github.greenjoshi.spieleinfach.ui;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.local.SortPreferences;
import io.github.greenjoshi.spieleinfach.data.repository.GameRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LabelRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LoanRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LookupRepository;
import io.github.greenjoshi.spieleinfach.data.repository.PlayRepository;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.CollectionQuery;
import io.github.greenjoshi.spieleinfach.domain.DetailField;
import io.github.greenjoshi.spieleinfach.domain.FilterField;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameLabel;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.LabelWithCount;
import io.github.greenjoshi.spieleinfach.domain.OnceGroup;
import io.github.greenjoshi.spieleinfach.domain.PlayHistory;
import io.github.greenjoshi.spieleinfach.domain.SortField;

/** Zeigt die ganze Sammlung oder, mit ARG_LABEL_ID, nur eine Liste, einen Tag oder eine automatische Liste. */
@HiltViewModel
public class CollectionViewModel extends ViewModel {
    static final String ARG_LABEL_ID = "labelId";
    /** Stehen anstelle einer Label-ID für die automatischen Listen; echte IDs sind UUIDs. */
    static final String FAVORITES = "favorites";
    static final String GIVEN_AWAY = "given-away";
    static final String INCOMPLETE = "incomplete";
    static final String ONCE_PREFIX = "once-";

    private final GameRepository repository;
    private final LabelRepository labelRepository;
    private final SortPreferences sortPreferences;
    @Nullable private final String scopeId;
    @Nullable private final OnceGroup onceGroup;
    private final MutableLiveData<CollectionQuery> query;
    private final LiveData<List<Game>> allGames;
    private final LiveData<List<LabelWithCount>> labels;
    private final LiveData<Map<String, String>> borrowers;
    private final LiveData<Set<String>> favorites;
    private final LiveData<PlayHistory> history;
    private final MediatorLiveData<CollectionQuery.Result> result = new MediatorLiveData<>();
    /** Statt einer Label-ID im Filter: Spiele ohne Standort. */
    static final String NO_SHELF = "no-shelf";
    @Nullable private List<GameLabel> links;
    @Nullable private Map<String, Set<String>> labelsByGame;
    @Nullable private Set<String> pickerSelection;
    /** Durch langes Drücken markierte Spiele; leer = normaler Betrieb. */
    private final MutableLiveData<Set<String>> marked = new MutableLiveData<>(Set.of());
    /** Was die markierten Spiele bekommen (true) oder verlieren (false): Kategorien und Label-IDs. */
    private final Map<Object, Boolean> assignment = new HashMap<>();
    private final MutableLiveData<String> labelCreated = new MutableLiveData<>();

    @Inject
    public CollectionViewModel(GameRepository repository, LabelRepository labelRepository, LookupRepository lookup,
                               LoanRepository loans, PlayRepository plays, SortPreferences sortPreferences,
                               ExecutorService executor, SavedStateHandle state) {
        this.repository = repository;
        this.labelRepository = labelRepository;
        this.sortPreferences = sortPreferences;
        scopeId = state.get(ARG_LABEL_ID);
        onceGroup = scopeId != null && scopeId.startsWith(ONCE_PREFIX)
                ? OnceGroup.valueOf(scopeId.substring(ONCE_PREFIX.length())) : null;
        if (scopeId == null) {
            executor.execute(lookup::completeSavedGames);
            labelRepository.createDefaultShelves();
        }
        query = new MutableLiveData<>(CollectionQuery.all(sortPreferences.load()));
        allGames = GIVEN_AWAY.equals(scopeId) ? repository.observeGivenAway() : repository.observeAll();
        labels = labelRepository.observeAll();
        borrowers = Transformations.map(loans.observeAll(), entries -> entries.stream()
                .collect(Collectors.toMap(entry -> entry.loan.gameId, entry -> entry.loan.borrower)));
        favorites = Transformations.map(repository.observeFavorites(), HashSet::new);
        history = plays.observeHistory();
        if (isFavorites()) {
            result.addSource(favorites, ids -> update());
        }
        result.addSource(allGames, games -> update());
        result.addSource(query, current -> update());
        result.addSource(labels, entries -> update());
        result.addSource(labelRepository.observeLinks(), current -> {
            links = current;
            update();
        });
    }

    private void update() {
        List<Game> games = allGames.getValue();
        if (games == null || links == null || labels.getValue() == null || isFavorites() && favorites.getValue() == null) {
            return;
        }
        labelsByGame = group(links);
        Map<String, String> shelves = LabelWithCount.shelves(labels.getValue(), links);
        for (Game game : games) {
            if (!shelves.containsKey(game.id)) {
                labelsByGame.computeIfAbsent(game.id, id -> new HashSet<>()).add(NO_SHELF);
            }
        }
        Set<String> existing = games.stream().map(game -> game.id).collect(Collectors.toSet());
        if (!existing.containsAll(marked.getValue())) {
            Set<String> left = new HashSet<>(marked.getValue());
            left.retainAll(existing);
            marked.setValue(left);
        }
        if (scopeId != null) {
            games = games.stream().filter(this::isInScope).collect(Collectors.toList());
        }
        result.setValue(currentQuery().apply(games, labelsByGame, shelves));
    }

    boolean showsIncomplete() {
        return INCOMPLETE.equals(scopeId);
    }

    private boolean isInScope(Game game) {
        if (onceGroup != null) {
            return onceGroup.contains(game);
        }
        if (showsIncomplete()) {
            return DetailField.isIncomplete(game);
        }
        return isFavorites() ? favorites.getValue().contains(game.id)
                : GIVEN_AWAY.equals(scopeId) || hasLabel(game.id);
    }

    private boolean hasLabel(String gameId) {
        return labelsByGame.getOrDefault(gameId, Set.of()).contains(scopeId);
    }

    private static Map<String, Set<String>> group(List<GameLabel> links) {
        Map<String, Set<String>> grouped = new HashMap<>();
        for (GameLabel link : links) {
            grouped.computeIfAbsent(link.gameId, id -> new HashSet<>()).add(link.labelId);
        }
        return grouped;
    }

    LiveData<CollectionQuery> getQuery() {
        return query;
    }

    LiveData<CollectionQuery.Result> getResult() {
        return result;
    }

    LiveData<List<LabelWithCount>> getLabels() {
        return labels;
    }

    /** Name je verliehenem Spiel, nach Spiel-ID. */
    LiveData<Map<String, String>> getBorrowers() {
        return borrowers;
    }

    LiveData<PlayHistory> getHistory() {
        return history;
    }

    LiveData<Set<String>> getFavorites() {
        return favorites;
    }

    void setFavorite(String gameId, boolean favorite) {
        repository.setFavorite(gameId, favorite);
    }

    /** Die gezeigte Liste oder der gezeigte Tag; null, sobald gelöscht. */
    LiveData<Label> getScope() {
        return Transformations.map(labels, entries -> entries.stream().map(entry -> entry.label)
                .filter(label -> label.id.equals(scopeId)).findFirst().orElse(null));
    }

    /** Eine eigene Liste oder ein eigener Tag, also änderbar. */
    boolean hasLabelScope() {
        return hasScope() && !isFavorites() && !GIVEN_AWAY.equals(scopeId) && !INCOMPLETE.equals(scopeId)
                && onceGroup == null;
    }

    /** Nach "noch offen" und "gespielt" aufgeteilt. */
    boolean isDividedByStatus() {
        return onceGroup != null;
    }

    boolean hasScope() {
        return scopeId != null;
    }

    boolean isFavorites() {
        return FAVORITES.equals(scopeId);
    }

    CollectionQuery currentQuery() {
        return query.getValue();
    }

    LiveData<Set<String>> getMarked() {
        return marked;
    }

    boolean isMarking() {
        return !marked.getValue().isEmpty();
    }

    void toggleMark(String gameId) {
        Set<String> changed = new HashSet<>(marked.getValue());
        if (!changed.remove(gameId)) {
            changed.add(gameId);
        }
        marked.setValue(changed);
    }

    /** Nimmt alle gerade angezeigten dazu, also zum Beispiel alle gefilterten. */
    void markShown() {
        Set<String> changed = new HashSet<>(marked.getValue());
        result.getValue().games().forEach(game -> changed.add(game.id));
        marked.setValue(changed);
    }

    void clearMarks() {
        marked.setValue(Set.of());
    }

    void startAssigning() {
        assignment.clear();
    }

    @Nullable
    Boolean getAssignment(Object target) {
        return assignment.get(target);
    }

    /** Unverändert, zuweisen, entfernen und wieder von vorn. */
    void nextAssignment(Object target) {
        Boolean current = assignment.remove(target);
        if (!Boolean.FALSE.equals(current)) {
            if (current == null && shelfIds().contains(target)) {
                dropOtherShelves(); // Alle markierten kommen in dasselbe Fach.
            }
            assignment.put(target, current == null);
        }
    }

    void createLabelToAssign(Label.Kind kind, String name) {
        labelRepository.create(kind, name, id -> {
            if (kind == Label.Kind.SHELF) {
                dropOtherShelves();
            }
            assignment.put(id, true);
            labelCreated.setValue(id);
        });
    }

    private void dropOtherShelves() {
        Set<String> shelves = shelfIds();
        assignment.entrySet().removeIf(entry -> entry.getValue() && shelves.contains(entry.getKey()));
    }

    LiveData<String> getLabelCreated() {
        return labelCreated;
    }

    /** Liefert, wie viele Spiele betroffen sind; 0, wenn nichts gewählt war. */
    int assign() {
        int count = assignment.isEmpty() ? 0 : marked.getValue().size();
        if (count > 0) {
            repository.assign(marked.getValue(), chosen(Category.class, true), chosen(Category.class, false),
                    chosen(String.class, true), chosen(String.class, false));
        }
        clearMarks();
        return count;
    }

    private <T> Set<T> chosen(Class<T> type, boolean added) {
        return assignment.entrySet().stream().filter(entry -> entry.getValue() == added).map(Map.Entry::getKey)
                .filter(type::isInstance).map(type::cast).collect(Collectors.toSet());
    }

    void deleteMarked() {
        repository.delete(marked.getValue());
        clearMarks();
    }

    void setText(String text) {
        if (!text.equals(currentQuery().text())) {
            query.setValue(currentQuery().withText(text));
        }
    }

    void setSort(SortField field) {
        sortPreferences.save(field);
        query.setValue(currentQuery().withSort(field));
    }

    void setFilter(FilterField field, @Nullable Integer value) {
        query.setValue(currentQuery().withFilter(field, value));
    }

    /** Von den vielen Kategorien nur die, die in der Sammlung vorkommen oder gerade gewählt sind. */
    List<FilterField.Option> usefulOptions(FilterField field) {
        List<Game> games = allGames.getValue();
        if (field != FilterField.CATEGORY || games == null) {
            return field.options;
        }
        Integer chosen = currentQuery().filters().get(field);
        return field.options.stream().filter(option -> chosen != null && chosen == option.value()
                || games.stream().anyMatch(game -> field.match(game, option.value()) == FilterField.Match.YES))
                .collect(Collectors.toList());
    }

    void setTagFilter(String tagId, boolean active) {
        query.setValue(currentQuery().withTag(tagId, active));
    }

    /** Ein Spiel steht nur in einem Fach, deshalb löst eine neue Wahl die alte ab. */
    void setShelfFilter(String shelfId, boolean active) {
        CollectionQuery changed = currentQuery().withTag(NO_SHELF, false);
        for (String id : shelfIds()) {
            changed = changed.withTag(id, false);
        }
        query.setValue(changed.withTag(shelfId, active));
    }

    private Set<String> shelfIds() {
        return labels.getValue() == null ? Set.of() : labels.getValue().stream().map(entry -> entry.label)
                .filter(label -> label.kind == Label.Kind.SHELF).map(label -> label.id).collect(Collectors.toSet());
    }

    /** Ein gelöschter Tag darf nicht unsichtbar weiterfiltern. */
    void dropDeletedTags(List<LabelWithCount> existing) {
        Set<String> ids = existing.stream().map(entry -> entry.label.id).collect(Collectors.toSet());
        for (String tagId : currentQuery().tags()) {
            if (!ids.contains(tagId) && !tagId.equals(NO_SHELF)) {
                setTagFilter(tagId, false);
            }
        }
    }

    void clearFilters() {
        query.setValue(currentQuery().withoutFilters());
    }

    void renameScope(String name, Consumer<Boolean> onDone) {
        labelRepository.rename(scopeId, name, onDone);
    }

    void deleteScope() {
        labelRepository.delete(scopeId);
    }

    /** Merkt sich die Auswahl hier, damit sie das Drehen des Geräts übersteht. */
    boolean startPicking() {
        if (labelsByGame == null || allGames.getValue() == null) {
            return false;
        }
        pickerSelection = labelsByGame.keySet().stream().filter(this::hasLabel)
                .collect(Collectors.toCollection(HashSet::new));
        return true;
    }

    @Nullable
    Set<String> getPickerSelection() {
        return pickerSelection;
    }

    List<Game> allGamesByTitle() {
        List<Game> games = new ArrayList<>(allGames.getValue());
        games.sort(SortField.TITLE.comparator);
        return games;
    }

    void savePickerSelection() {
        labelRepository.setGames(scopeId, new HashSet<>(pickerSelection));
    }
}
