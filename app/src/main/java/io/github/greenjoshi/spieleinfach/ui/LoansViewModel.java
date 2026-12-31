package io.github.greenjoshi.spieleinfach.ui;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.repository.LoanRepository;
import io.github.greenjoshi.spieleinfach.domain.Loan;
import io.github.greenjoshi.spieleinfach.domain.LoanWithGame;

@HiltViewModel
public class LoansViewModel extends ViewModel {
    private final LoanRepository repository;
    private final LiveData<List<LoanWithGame>> loans;

    @Inject
    public LoansViewModel(LoanRepository repository) {
        this.repository = repository;
        loans = repository.observeAll();
    }

    LiveData<List<LoanWithGame>> getLoans() {
        return loans;
    }

    void takeBack(Loan loan) {
        repository.takeBack(loan.gameId);
    }

    void undo(Loan loan) {
        repository.lend(loan);
    }
}
