package io.github.greenjoshi.spieleinfach.ui;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.remote.LookupException;
import io.github.greenjoshi.spieleinfach.data.repository.LookupRepository;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameCandidate;

@HiltViewModel
public class AddGameViewModel extends ViewModel {
    record State(boolean loading, List<GameCandidate> candidates, @Nullable String message) {
    }

    /** Einmaliges Ziel: das Formular mit diesem Spiel öffnen. */
    record OpenGame(Game game, boolean isNew, @Nullable String hint) {
    }

    private final LookupRepository lookup;
    private final ExecutorService executor;
    private final MutableLiveData<State> state = new MutableLiveData<>(new State(false, List.of(), null));
    private final MutableLiveData<OpenGame> openGame = new MutableLiveData<>();
    /** Zuletzt gescannt; bleibt bei der Titelsuche erhalten, wenn der Barcode nichts brachte. */
    @Nullable private volatile String lastEan;
    private boolean scanOnOpen = true;

    @Inject
    public AddGameViewModel(LookupRepository lookup, ExecutorService executor) {
        this.lookup = lookup;
        this.executor = executor;
    }

    LiveData<State> getState() {
        return state;
    }

    LiveData<OpenGame> getOpenGame() {
        return openGame;
    }

    void gameOpened() {
        openGame.setValue(null);
    }

    /** Beim ersten Öffnen der Seite startet gleich der Scanner. */
    boolean takeScanOnOpen() {
        boolean scan = scanOnOpen;
        scanOnOpen = false;
        return scan;
    }

    void scannerOpened() {
        executor.execute(lookup::warmUpBarcodes);
    }

    /** Vergisst die letzte Suche. */
    void clear() {
        lastEan = null;
        state.setValue(new State(false, List.of(), null));
    }

    @Nullable
    String getLastEan() {
        return lastEan;
    }

    /** Sucht nach Barcode (8 bis 14 Ziffern) oder Titel. */
    void search(String input) {
        String text = input.trim();
        if (text.isEmpty() || state.getValue().loading()) {
            return;
        }
        String digits = text.replaceAll("[\\s-]", "");
        String ean = digits.matches("\\d{8,14}") ? digits : null;
        if (ean != null) {
            lastEan = ean;
        }
        boolean keepsEan = ean == null && lastEan != null;
        state.setValue(new State(true, List.of(), null));
        executor.execute(() -> {
            try {
                Game owned = ean == null ? null : lookup.findOwned(ean);
                if (owned != null) {
                    lastEan = null;
                    openGame.postValue(new OpenGame(owned, false, lookup.describeOwned(owned)));
                    state.postValue(new State(false, List.of(), null));
                    return;
                }
                List<GameCandidate> found = ean == null ? lookup.findByTitle(text) : lookup.findByEan(ean);
                state.postValue(new State(false, found, message(found.isEmpty(), ean != null, keepsEan)));
            } catch (LookupException e) {
                state.postValue(new State(false, List.of(), e.getMessage()));
            }
        });
    }

    @Nullable
    private String message(boolean nothingFound, boolean byEan, boolean keepsEan) {
        if (byEan && lookup.canSearchByTitle()) {
            return nothingFound ? "Barcode unbekannt. Gib unten den Titel ein, der Barcode wird mitgespeichert."
                    : "Nicht dabei? Gib unten den Titel ein.";
        }
        if (nothingFound) {
            return "Nichts gefunden. Du kannst das Spiel selbst eintragen.";
        }
        return keepsEan ? "Der gescannte Barcode wird mitgespeichert." : null;
    }

    void choose(GameCandidate candidate) {
        State current = state.getValue();
        if (current.loading()) {
            return;
        }
        String ean = lastEan;
        state.setValue(new State(true, current.candidates(), null));
        executor.execute(() -> {
            LookupRepository.Draft draft = lookup.createDraft(candidate, ean);
            openGame.postValue(new OpenGame(draft.game(), true, draft.hint()));
            state.postValue(new State(false, current.candidates(), null));
        });
    }
}
