package io.github.greenjoshi.spieleinfach.ui;

import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.stream.Collectors;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.repository.GameRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LabelRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LookupRepository;
import io.github.greenjoshi.spieleinfach.data.repository.PhotoRepository;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.LabelWithCount;
import io.github.greenjoshi.spieleinfach.domain.Shelf;

@HiltViewModel
public class EditGameViewModel extends ViewModel {
    private final GameRepository games;
    private final LabelRepository labelRepository;
    private final LiveData<List<LabelWithCount>> labels;
    /** Gewählte Tags und Listen; null, bis sie geladen sind. */
    private final MutableLiveData<Set<String>> selected = new MutableLiveData<>();
    private final MutableLiveData<Set<Category>> categories = new MutableLiveData<>(Set.of());
    private final MutableLiveData<String> cover = new MutableLiveData<>();
    private final MutableLiveData<Boolean> photoFailed = new MutableLiveData<>(false);
    private final PhotoRepository photos;
    private final ExecutorService executor;
    private final LookupRepository lookup;
    private boolean isNew;
    private boolean loading;
    /** Neues Spiel, dessen Fach noch niemand von Hand gewählt hat. */
    private boolean suggesting;

    @Inject
    public EditGameViewModel(GameRepository games, LabelRepository labelRepository, PhotoRepository photos,
                             LookupRepository lookup, ExecutorService executor) {
        this.lookup = lookup;
        this.photos = photos;
        this.executor = executor;
        this.games = games;
        this.labelRepository = labelRepository;
        labels = labelRepository.observeAll();
    }

    void load(Game game, boolean isNew) {
        if (!loading) {
            suggesting = isNew;
            this.isNew = isNew;
            loading = true;
            cover.setValue(game.coverUrl);
            categories.setValue(new TreeSet<>(Category.parse(game.categories)));
            labelRepository.loadLabelIds(game.id, ids -> {
                selected.setValue(ids);
                suggestShelf();
            });
        }
    }

    LiveData<String> getCover() {
        return cover;
    }

    LiveData<Boolean> getPhotoFailed() {
        return photoFailed;
    }

    void photoFailureShown() {
        photoFailed.setValue(false);
    }

    Uri cameraTarget() {
        return photos.cameraTarget();
    }

    void usePhoto(Uri photo) {
        executor.execute(() -> {
            String encoded = photos.encode(photo);
            if (encoded != null) {
                cover.postValue(encoded);
            } else {
                photoFailed.postValue(true);
            }
        });
    }

    void removeCover() {
        cover.setValue(null);
    }

    LiveData<List<LabelWithCount>> getLabels() {
        return labels;
    }

    LiveData<Set<Category>> getCategories() {
        return categories;
    }

    void select(Category category, boolean isSelected) {
        Set<Category> changed = new TreeSet<>(categories.getValue());
        if (isSelected ? changed.add(category) : changed.remove(category)) {
            categories.setValue(changed);
            suggestShelf();
        }
    }

    LiveData<Set<String>> getSelected() {
        return selected;
    }

    /** Wählt bei neuen Spielen das Fach passend zu den Kategorien vor. */
    void suggestShelf() {
        if (!suggesting || labels.getValue() == null || selected.getValue() == null) {
            return;
        }
        Set<String> shelves = shelfIds();
        String suggested = Shelf.suggest(categories.getValue(), shelves);
        Set<String> changed = new HashSet<>(selected.getValue());
        changed.removeAll(shelves);
        if (suggested != null) {
            changed.add(suggested);
        }
        if (!changed.equals(selected.getValue())) {
            selected.setValue(changed);
        }
    }

    private Set<String> shelfIds() {
        return labels.getValue().stream().map(entry -> entry.label)
                .filter(label -> label.kind == Label.Kind.SHELF).map(label -> label.id).collect(Collectors.toSet());
    }

    void select(Label.Kind kind, String labelId, boolean isSelected) {
        Set<String> changed = new HashSet<>(selected.getValue());
        if (kind == Label.Kind.SHELF) {
            // Die Chips melden auch, was beim Neuaufbau verschwindet; nur eine echte Änderung zählt.
            if (changed.contains(labelId) != isSelected) {
                suggesting = false;
            }
            if (isSelected) {
                changed.removeAll(shelfIds());
            }
        }
        if (isSelected ? changed.add(labelId) : changed.remove(labelId)) {
            selected.setValue(changed);
        }
    }

    void createAndSelect(Label.Kind kind, String name) {
        labelRepository.create(kind, name, id -> select(kind, id, true));
    }

    void save(Game game) {
        game.coverUrl = cover.getValue();
        @Nullable Set<String> labelIds = selected.getValue();
        games.save(game, labelIds);
        String ean = game.ean;
        Integer bggId = game.bggId;
        if (isNew && ean != null && bggId != null) {
            executor.execute(() -> lookup.confirmBarcode(ean, bggId));
        }
    }
}
