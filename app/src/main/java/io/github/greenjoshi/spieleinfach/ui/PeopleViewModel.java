package io.github.greenjoshi.spieleinfach.ui;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;
import java.util.function.Consumer;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.repository.PlayRepository;
import io.github.greenjoshi.spieleinfach.domain.Person;

@HiltViewModel
public class PeopleViewModel extends ViewModel {
    private final PlayRepository repository;
    private final LiveData<List<Person>> people;

    @Inject
    public PeopleViewModel(PlayRepository repository) {
        this.repository = repository;
        people = repository.observePeople();
    }

    LiveData<List<Person>> getPeople() {
        return people;
    }

    void add(String name) {
        repository.addPerson(name);
    }

    /** onDone bekommt false, wenn es den Namen schon gibt. */
    void rename(Person person, String name, Consumer<Boolean> onDone) {
        repository.renamePerson(person, name, onDone);
    }

    void delete(Person person) {
        repository.deletePerson(person);
    }
}
