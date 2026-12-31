package io.github.greenjoshi.spieleinfach.ui;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.data.repository.DuplicateRepository;
import io.github.greenjoshi.spieleinfach.domain.Game;

@HiltViewModel
public class DuplicatesViewModel extends ViewModel {
    private final DuplicateRepository repository;
    private final MutableLiveData<Event<Integer>> message = new MutableLiveData<>();

    @Inject
    public DuplicatesViewModel(DuplicateRepository repository) {
        this.repository = repository;
    }

    LiveData<List<List<Game>>> getDuplicates() {
        return repository.getDuplicates();
    }

    LiveData<Event<Integer>> getMessage() {
        return message;
    }

    void merge(List<Game> group) {
        repository.merge(group, merged -> message.postValue(
                new Event<>(merged ? R.string.duplicates_merged : R.string.duplicates_lent)));
    }

    void keepAll(List<Game> group) {
        repository.keepAll(group);
    }
}
