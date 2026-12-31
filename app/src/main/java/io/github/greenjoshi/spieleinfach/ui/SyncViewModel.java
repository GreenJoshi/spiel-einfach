package io.github.greenjoshi.spieleinfach.ui;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.sync.SyncRepository;
import io.github.greenjoshi.spieleinfach.data.sync.SyncSettings;

@HiltViewModel
public class SyncViewModel extends ViewModel {
    private final SyncRepository repository;
    private final SyncSettings settings;

    @Inject
    public SyncViewModel(SyncRepository repository, SyncSettings settings) {
        this.repository = repository;
        this.settings = settings;
    }

    LiveData<SyncSettings.Status> getStatus() {
        return settings.getStatus();
    }

    /** Liefert false, wenn Adresse oder Schlüssel nicht brauchbar sind. */
    boolean connect(String address, String key) {
        return repository.connect(address, key);
    }

    void syncNow() {
        repository.syncNow();
    }

    void disconnect() {
        repository.disconnect();
    }
}
