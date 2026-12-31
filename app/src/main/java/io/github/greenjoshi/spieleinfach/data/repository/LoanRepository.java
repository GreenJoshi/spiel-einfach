package io.github.greenjoshi.spieleinfach.data.repository;

import androidx.lifecycle.LiveData;

import java.util.List;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.local.LoanDao;
import io.github.greenjoshi.spieleinfach.domain.Loan;
import io.github.greenjoshi.spieleinfach.domain.LoanWithGame;
import io.github.greenjoshi.spieleinfach.reminder.LoanReminders;

@Singleton
public class LoanRepository {
    private final LoanDao dao;
    private final LoanReminders reminders;
    private final ExecutorService executor;

    @Inject
    public LoanRepository(LoanDao dao, LoanReminders reminders, ExecutorService executor) {
        this.dao = dao;
        this.reminders = reminders;
        this.executor = executor;
    }

    public LiveData<List<LoanWithGame>> observeAll() {
        return dao.observeAll();
    }

    /** Liefert null, solange das Spiel nicht verliehen ist. */
    public LiveData<Loan> observe(String gameId) {
        return dao.observe(gameId);
    }

    public LiveData<List<String>> observeFriends() {
        return dao.observeFriends();
    }

    public void lend(Loan loan) {
        executor.execute(() -> {
            dao.lend(loan);
            reminders.dismiss(loan.gameId);
            reminders.planNext();
        });
    }

    public void takeBack(String gameId) {
        executor.execute(() -> {
            dao.delete(gameId);
            reminders.dismiss(gameId);
            reminders.planNext();
        });
    }

    public void forgetFriends(List<String> names) {
        executor.execute(() -> dao.forget(names));
    }

    /** Beim App-Start: stellt die Planung auch nach einer Wiederherstellung aus der Sicherung her. */
    public void planReminders() {
        executor.execute(reminders::planNext);
    }
}
