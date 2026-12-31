package io.github.greenjoshi.spieleinfach.data.repository;

import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.local.PlayDao;
import io.github.greenjoshi.spieleinfach.domain.Person;
import io.github.greenjoshi.spieleinfach.domain.Play;
import io.github.greenjoshi.spieleinfach.domain.PlayHistory;

/** Gespielte Runden und die Namen der Familie. Rückmeldungen kommen im Hauptthread an. */
@Singleton
public class PlayRepository {
    private final PlayDao dao;
    private final ExecutorService executor;
    private final Handler mainThread = new Handler(Looper.getMainLooper());

    @Inject
    public PlayRepository(PlayDao dao, ExecutorService executor) {
        this.dao = dao;
        this.executor = executor;
    }

    public LiveData<List<Person>> observePeople() {
        return dao.observePeople();
    }

    public LiveData<PlayHistory> observeHistory() {
        MediatorLiveData<PlayHistory> history = new MediatorLiveData<>();
        LiveData<List<Play>> plays = dao.observePlays();
        LiveData<List<Person>> people = dao.observePeople();
        Runnable update = () -> {
            if (plays.getValue() != null && people.getValue() != null) {
                history.setValue(new PlayHistory(plays.getValue(), people.getValue()));
            }
        };
        history.addSource(plays, value -> update.run());
        history.addSource(people, value -> update.run());
        return history;
    }

    public void save(Play play) {
        executor.execute(() -> dao.save(play));
    }

    public void delete(Play play) {
        executor.execute(() -> dao.deletePlay(play.id));
    }

    public void addPerson(String name) {
        executor.execute(() -> dao.add(Person.of(name)));
    }

    /** onDone bekommt false, wenn es den Namen schon gibt. */
    public void renamePerson(Person old, String name, Consumer<Boolean> onDone) {
        executor.execute(() -> {
            boolean renamed = dao.rename(old, Person.of(name));
            mainThread.post(() -> onDone.accept(renamed));
        });
    }

    public void deletePerson(Person person) {
        executor.execute(() -> dao.deletePerson(person.id));
    }
}
