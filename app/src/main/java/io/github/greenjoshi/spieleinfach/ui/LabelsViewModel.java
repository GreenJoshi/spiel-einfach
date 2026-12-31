package io.github.greenjoshi.spieleinfach.ui;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.repository.GameRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LabelRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LoanRepository;
import io.github.greenjoshi.spieleinfach.data.repository.PlayRepository;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.LabelWithCount;
import io.github.greenjoshi.spieleinfach.domain.OnceGroup;
import io.github.greenjoshi.spieleinfach.domain.PlayHistory;

@HiltViewModel
public class LabelsViewModel extends ViewModel {
    private final LabelRepository repository;
    private final LiveData<List<LabelWithCount>> labels;
    private final LiveData<Integer> loanCount;
    private final LiveData<Integer> favoriteCount;
    private final LiveData<Integer> givenAwayCount;
    private final MediatorLiveData<Map<OnceGroup, Progress>> progress = new MediatorLiveData<>();

    /** Wie viele Spiele einer Gruppe schon alle kennen. */
    record Progress(int played, int total) {
    }

    @Inject
    public LabelsViewModel(LabelRepository repository, LoanRepository loans, GameRepository games,
                           PlayRepository plays) {
        this.repository = repository;
        labels = repository.observeAll();
        loanCount = Transformations.map(loans.observeAll(), List::size);
        favoriteCount = Transformations.map(games.observeFavorites(), List::size);
        givenAwayCount = Transformations.map(games.observeGivenAway(), List::size);
        LiveData<List<Game>> allGames = games.observeAll();
        LiveData<PlayHistory> history = plays.observeHistory();
        Runnable update = () -> {
            if (allGames.getValue() != null && history.getValue() != null) {
                progress.setValue(count(allGames.getValue(), history.getValue()));
            }
        };
        progress.addSource(allGames, value -> update.run());
        progress.addSource(history, value -> update.run());
    }

    LiveData<List<LabelWithCount>> getLabels() {
        return labels;
    }

    LiveData<Integer> getLoanCount() {
        return loanCount;
    }

    private static Map<OnceGroup, Progress> count(List<Game> games, PlayHistory history) {
        Map<OnceGroup, Progress> counts = new EnumMap<>(OnceGroup.class);
        for (OnceGroup group : OnceGroup.values()) {
            List<Game> members = games.stream().filter(group::contains).collect(Collectors.toList());
            if (!members.isEmpty()) {
                counts.put(group, new Progress((int) members.stream()
                        .filter(game -> history.status(game) == PlayHistory.Status.ALL).count(), members.size()));
            }
        }
        return counts;
    }

    /** Nur Gruppen, zu denen es Spiele gibt. */
    LiveData<Map<OnceGroup, Progress>> getProgress() {
        return progress;
    }

    LiveData<Integer> getGivenAwayCount() {
        return givenAwayCount;
    }

    LiveData<Integer> getFavoriteCount() {
        return favoriteCount;
    }

    void create(Label.Kind kind, String name) {
        repository.create(kind, name, id -> {
        });
    }
}
