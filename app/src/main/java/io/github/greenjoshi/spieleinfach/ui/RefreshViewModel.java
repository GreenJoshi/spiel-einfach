package io.github.greenjoshi.spieleinfach.ui;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.remote.LookupException;
import io.github.greenjoshi.spieleinfach.data.repository.GameRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LookupRepository;
import io.github.greenjoshi.spieleinfach.domain.DetailField;

/** Sucht neue Angaben und legt sie Spiel für Spiel zur Entscheidung vor. Läuft auf dem Haupt-Thread. */
@HiltViewModel
public class RefreshViewModel extends ViewModel {
    static final String ARG_GAME_ID = "gameId";

    /** current ist null, solange es nichts zu entscheiden gibt; found zählt alle bisherigen Funde. */
    record State(@Nullable LookupRepository.Update current, int position, int found, boolean searching,
                 @Nullable String error, int changed) {
    }

    private final LookupRepository lookup;
    private final GameRepository games;
    private final ExecutorService executor;
    private final Handler main = new Handler(Looper.getMainLooper());
    @Nullable private final String gameId;
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final List<LookupRepository.Update> updates = new ArrayList<>();
    private final Set<DetailField> chosen = EnumSet.noneOf(DetailField.class);
    private int position;
    private int changed;
    private boolean searching;
    @Nullable private String error;
    private volatile boolean cleared;

    @Inject
    public RefreshViewModel(LookupRepository lookup, GameRepository games, ExecutorService executor,
                            SavedStateHandle saved) {
        this.lookup = lookup;
        this.games = games;
        this.executor = executor;
        gameId = saved.get(ARG_GAME_ID);
        search();
    }

    LiveData<State> getState() {
        return state;
    }

    boolean isSingleGame() {
        return gameId != null;
    }

    String source() {
        return lookup.detailsSource();
    }

    /** Beginnt von vorn; schon Übernommenes taucht dabei nicht wieder auf. */
    void search() {
        updates.clear();
        position = 0;
        error = null;
        searching = true;
        publish();
        executor.execute(() -> {
            String problem = null;
            try {
                lookup.findUpdates(gameId, update -> main.post(() -> add(update)), () -> cleared);
            } catch (LookupException e) {
                problem = e.getMessage();
            }
            String message = problem;
            main.post(() -> {
                searching = false;
                error = message;
                publish();
            });
        });
    }

    private void add(LookupRepository.Update update) {
        updates.add(update);
        if (position == updates.size() - 1) {
            preselect();
        }
        publish();
    }

    /** Lücken füllen ist unstrittig; wo es schon etwas gibt, bleibt es ohne ausdrückliche Wahl dabei. */
    private void preselect() {
        chosen.clear();
        if (position < updates.size()) {
            LookupRepository.Update update = updates.get(position);
            differences(update).stream().filter(field -> field.describe(update.current()).isEmpty())
                    .forEach(chosen::add);
        }
    }

    static List<DetailField> differences(LookupRepository.Update update) {
        return DetailField.differences(update.current(), update.found());
    }

    boolean isNewChosen(DetailField field) {
        return chosen.contains(field);
    }

    void choose(DetailField field, boolean useNew) {
        if (useNew ? chosen.add(field) : chosen.remove(field)) {
            publish();
        }
    }

    boolean isAllNewChosen() {
        return chosen.containsAll(differences(updates.get(position)));
    }

    void chooseAll(boolean useNew) {
        chosen.clear();
        if (useNew) {
            chosen.addAll(differences(updates.get(position)));
        }
        publish();
    }

    void apply() {
        LookupRepository.Update update = updates.get(position);
        Set<DetailField> fields = Set.copyOf(chosen);
        if (!fields.isEmpty() || update.matched() != null) {
            games.change(update.current().id, game -> {
                fields.forEach(field -> field.copy(update.found(), game));
                if (update.matched() != null) {
                    game.bggId = update.found().bggId;
                }
            });
            changed++;
        }
        skip();
    }

    void skip() {
        position++;
        preselect();
        publish();
    }

    private void publish() {
        state.setValue(new State(position < updates.size() ? updates.get(position) : null,
                position + 1, updates.size(), searching, error, changed));
    }

    @Override
    protected void onCleared() {
        cleared = true;
        main.removeCallbacksAndMessages(null);
    }
}
