package io.github.greenjoshi.spieleinfach.ui;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.repository.GameRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LabelRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LoanRepository;
import io.github.greenjoshi.spieleinfach.data.repository.PlayRepository;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.Loan;
import io.github.greenjoshi.spieleinfach.domain.Play;
import io.github.greenjoshi.spieleinfach.domain.PlayHistory;

@HiltViewModel
public class GameViewModel extends ViewModel {
    static final String ARG_GAME_ID = "gameId";
    private final GameRepository games;
    private final LoanRepository loans;
    private final LiveData<Game> game;
    private final LiveData<List<Label>> labels;
    private final LiveData<Loan> loan;
    private final LiveData<List<String>> friends;
    private final PlayRepository plays;
    private final LiveData<PlayHistory> history;

    @Inject
    public GameViewModel(GameRepository games, LabelRepository labelRepository, LoanRepository loans,
                         PlayRepository plays, SavedStateHandle state) {
        this.games = games;
        this.loans = loans;
        String id = state.get(ARG_GAME_ID);
        game = games.observe(id);
        labels = labelRepository.observeLabelsOf(id);
        loan = loans.observe(id);
        friends = loans.observeFriends();
        this.plays = plays;
        history = plays.observeHistory();
    }

    /** Liefert null, sobald das Spiel gelöscht ist. */
    LiveData<Game> getGame() {
        return game;
    }

    LiveData<List<Label>> getLabels() {
        return labels;
    }

    /** Liefert null, solange das Spiel nicht verliehen ist. */
    LiveData<Loan> getLoan() {
        return loan;
    }

    LiveData<List<String>> getFriends() {
        return friends;
    }

    LiveData<PlayHistory> getHistory() {
        return history;
    }

    void save(Play play) {
        plays.save(play);
    }

    void delete(Play play) {
        plays.delete(play);
    }

    void addPerson(String name) {
        plays.addPerson(name);
    }

    /** Ein weitergegebenes Spiel ist nicht mehr verliehen. */
    void giveAway(Game given) {
        loans.takeBack(given.id);
        games.setGivenAway(given.id, true);
    }

    void undoGiveAway(Game given, @Nullable Loan previous) {
        games.setGivenAway(given.id, false);
        if (previous != null) {
            loans.lend(previous);
        }
    }

    void lend(Loan newLoan) {
        loans.lend(newLoan);
    }

    void takeBack(Loan returned) {
        loans.takeBack(returned.gameId);
    }

    void delete(Game deleted) {
        games.delete(deleted);
    }
}
