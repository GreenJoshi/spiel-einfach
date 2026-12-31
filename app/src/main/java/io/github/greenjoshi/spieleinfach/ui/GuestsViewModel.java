package io.github.greenjoshi.spieleinfach.ui;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.sync.GuestLink;
import io.github.greenjoshi.spieleinfach.data.sync.GuestLinks;

@HiltViewModel
public class GuestsViewModel extends ViewModel {
    private final GuestLinks repository;
    private final MutableLiveData<List<GuestLink>> links = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Event<GuestLink>> created = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> error = new MutableLiveData<>();

    @Inject
    public GuestsViewModel(GuestLinks repository) {
        this.repository = repository;
        load();
    }

    /** null, solange die Liste noch nicht geladen werden konnte. */
    LiveData<List<GuestLink>> getLinks() {
        return links;
    }

    LiveData<Boolean> isLoading() {
        return loading;
    }

    LiveData<Event<GuestLink>> getCreated() {
        return created;
    }

    LiveData<Event<String>> getError() {
        return error;
    }

    void load() {
        loading.setValue(true);
        repository.load(this::show, this::fail);
    }

    /** Abgelaufene Namen vergibt der Server neu. */
    boolean isTaken(String name) {
        List<GuestLink> known = links.getValue();
        return known != null && known.stream().anyMatch(link -> link.name().equals(name) && !link.isExpired());
    }

    void add(String name, int days) {
        loading.setValue(true);
        repository.add(name, days, link -> {
            created.postValue(new Event<>(link));
            repository.load(this::show, this::fail);
        }, this::fail);
    }

    void remove(GuestLink link) {
        loading.setValue(true);
        repository.remove(link.name(), () -> repository.load(this::show, this::fail), this::fail);
    }

    private void show(List<GuestLink> loaded) {
        links.postValue(loaded);
        loading.postValue(false);
    }

    private void fail(String message) {
        loading.postValue(false);
        error.postValue(new Event<>(message));
    }
}
