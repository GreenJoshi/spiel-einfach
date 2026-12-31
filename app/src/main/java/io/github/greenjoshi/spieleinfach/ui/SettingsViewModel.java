package io.github.greenjoshi.spieleinfach.ui;

import android.net.Uri;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.data.repository.DuplicateRepository;
import io.github.greenjoshi.spieleinfach.data.repository.GameRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LoanRepository;
import io.github.greenjoshi.spieleinfach.data.repository.SampleGames;
import io.github.greenjoshi.spieleinfach.data.update.UpdateRepository;
import io.github.greenjoshi.spieleinfach.data.update.AppUpdate;
import io.github.greenjoshi.spieleinfach.data.sync.BackupRepository;
import io.github.greenjoshi.spieleinfach.data.sync.SyncSettings;
import io.github.greenjoshi.spieleinfach.domain.DetailField;

@HiltViewModel
public class SettingsViewModel extends ViewModel {
    private final SampleGames samples;
    private final LiveData<Boolean> hasSamples;
    private final LiveData<Integer> incompleteCount;
    private final LiveData<Integer> duplicateCount;
    private final LoanRepository loans;
    private final LiveData<List<String>> friends;
    private final LiveData<SyncSettings.Status> syncStatus;

    private final BackupRepository backups;
    private final UpdateRepository updates;
    private final MutableLiveData<Boolean> downloading = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Uri>> updateReady = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> updateFailed = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> message = new MutableLiveData<>();
    private final MutableLiveData<BackupRepository.Preview> preview = new MutableLiveData<>();

    @Inject
    public SettingsViewModel(GameRepository games, SampleGames samples, LoanRepository loans,
                             SyncSettings syncSettings, BackupRepository backups, UpdateRepository updates,
                             DuplicateRepository duplicates) {
        duplicateCount = Transformations.map(duplicates.getDuplicates(), List::size);
        this.updates = updates;
        this.backups = backups;
        syncStatus = syncSettings.getStatus();
        this.samples = samples;
        this.loans = loans;
        friends = loans.observeFriends();
        hasSamples = Transformations.map(games.observeAll(), all -> all.stream().anyMatch(SampleGames::isSample));
        incompleteCount = Transformations.map(games.observeAll(),
                all -> (int) all.stream().filter(DetailField::isIncomplete).count());
    }

    /** Eine neuere App-Version; null, wenn es keine gibt. */
    LiveData<AppUpdate> getUpdate() {
        return updates.getAvailable();
    }

    void checkForUpdate() {
        updates.check(found -> {
            if (!found) {
                message.postValue(new Event<>(R.string.update_none));
            }
        }, error -> updateFailed.postValue(new Event<>(error)));
    }

    String getInstalledNews() {
        return updates.installedNews();
    }

    LiveData<Boolean> isDownloading() {
        return downloading;
    }

    LiveData<Event<Uri>> getUpdateReady() {
        return updateReady;
    }

    LiveData<Event<String>> getUpdateFailed() {
        return updateFailed;
    }

    void downloadUpdate() {
        AppUpdate update = updates.getAvailable().getValue();
        if (update == null || downloading.getValue()) {
            return;
        }
        downloading.setValue(true);
        updates.download(update, file -> {
            downloading.postValue(false);
            updateReady.postValue(new Event<>(file));
        }, error -> {
            downloading.postValue(false);
            updateFailed.postValue(new Event<>(error));
        });
    }

    LiveData<Event<Integer>> getMessage() {
        return message;
    }

    /** Eine gelesene Sicherung, die auf Bestätigung wartet; sonst null. */
    LiveData<BackupRepository.Preview> getPreview() {
        return preview;
    }

    void exportTo(Uri file) {
        backups.export(file, written -> message.postValue(
                new Event<>(written ? R.string.export_done : R.string.export_failed)));
    }

    void readBackup(Uri file) {
        backups.read(file, found -> {
            if (found == null) {
                message.postValue(new Event<>(R.string.import_unreadable));
            } else if (found.isEmpty()) {
                message.postValue(new Event<>(found.unusable() > 0
                        ? R.string.import_nothing_usable : R.string.import_nothing_new));
            } else {
                preview.postValue(found);
            }
        });
    }

    void addBackup(BackupRepository.Preview chosen) {
        preview.setValue(null);
        backups.add(chosen, () -> message.postValue(new Event<>(R.string.import_done)));
    }

    void dropBackup() {
        preview.setValue(null);
    }

    /** So vielen Spielen fehlen Eckdaten. */
    LiveData<Integer> getIncompleteCount() {
        return incompleteCount;
    }

    LiveData<Integer> getDuplicateCount() {
        return duplicateCount;
    }

    LiveData<Boolean> hasSamples() {
        return hasSamples;
    }

    LiveData<SyncSettings.Status> getSyncStatus() {
        return syncStatus;
    }

    LiveData<List<String>> getFriends() {
        return friends;
    }

    void forgetFriends(List<String> names) {
        loans.forgetFriends(names);
    }

    void addSamples() {
        samples.add();
    }

    void removeSamples() {
        samples.remove();
    }
}
