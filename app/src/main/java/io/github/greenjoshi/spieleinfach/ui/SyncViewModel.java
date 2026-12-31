package io.github.greenjoshi.spieleinfach.ui;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.sync.Invite;
import io.github.greenjoshi.spieleinfach.data.sync.Invites;
import io.github.greenjoshi.spieleinfach.data.sync.SyncRepository;
import io.github.greenjoshi.spieleinfach.data.sync.SyncSettings;

@HiltViewModel
public class SyncViewModel extends ViewModel {
    private final SyncRepository repository;
    private final SyncSettings settings;
    private final Invites invites;
    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Invite>> created = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> error = new MutableLiveData<>();

    @Inject
    public SyncViewModel(SyncRepository repository, SyncSettings settings, Invites invites) {
        this.repository = repository;
        this.settings = settings;
        this.invites = invites;
    }

    /** Eine Einladung wird gerade angelegt oder angenommen. */
    LiveData<Boolean> isBusy() {
        return busy;
    }

    LiveData<Event<Invite>> getCreated() {
        return created;
    }

    LiveData<Event<String>> getError() {
        return error;
    }

    /** Ältere Familienserver kennen keine Einladungen. */
    boolean canInvite() {
        return settings.offersInvites();
    }

    void invite(String name) {
        busy.setValue(true);
        invites.create(name, invite -> {
            busy.postValue(false);
            created.postValue(new Event<>(invite));
        }, this::fail);
    }

    void withdraw(Invite invite) {
        busy.setValue(true);
        invites.withdraw(invite, () -> busy.postValue(false), this::fail);
    }

    void join(Invites.Target target) {
        busy.setValue(true);
        invites.join(target, () -> busy.postValue(false), this::fail);
    }

    private void fail(String message) {
        busy.postValue(false);
        error.postValue(new Event<>(message));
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
