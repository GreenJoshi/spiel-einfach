package io.github.greenjoshi.spieleinfach.ui;

import android.content.ActivityNotFoundException;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.os.BundleCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.FragmentEditGameBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemFilterFieldBinding;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.LabelWithCount;

@AndroidEntryPoint
public class EditGameFragment extends Fragment {
    private static final String ARG_GAME = "game";
    private static final String ARG_NEW = "new";
    private static final String ARG_HINT = "hint";
    private static final String CATEGORY_SHEET = "categories";

    private FragmentEditGameBinding binding;
    private EditGameViewModel viewModel;
    /** Was die gewählten Kategorien für "Nur einmal spielbar" bedeuten. */
    private boolean playedOnceByCategory;

    // Beides ohne eigene Berechtigung: Die Kamera-App und die Fotoauswahl geben nur das eine Bild heraus.
    private final ActivityResultLauncher<Uri> camera = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), taken -> {
                if (taken) {
                    editing().usePhoto(editing().cameraTarget());
                }
            });
    private final ActivityResultLauncher<PickVisualMediaRequest> gallery = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), photo -> {
                if (photo != null) {
                    editing().usePhoto(photo);
                }
            });

    public EditGameFragment() {
        super(R.layout.fragment_edit_game);
    }

    static Bundle args(Game game, boolean isNew, @Nullable String hint) {
        Bundle args = new Bundle();
        args.putSerializable(ARG_GAME, game);
        args.putBoolean(ARG_NEW, isNew);
        args.putString(ARG_HINT, hint);
        return args;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding = FragmentEditGameBinding.bind(view);
        viewModel = new ViewModelProvider(this).get(EditGameViewModel.class);
        Game game = BundleCompat.getSerializable(requireArguments(), ARG_GAME, Game.class);
        MaterialToolbar toolbar = requireActivity().findViewById(R.id.toolbar);
        toolbar.setTitle(requireArguments().getBoolean(ARG_NEW) ? R.string.new_game : R.string.edit);
        String hint = requireArguments().getString(ARG_HINT);

        binding.hint.setText(hint);
        binding.hint.setVisibility(hint == null ? View.GONE : View.VISIBLE);
        if (savedInstanceState == null) {
            show(game);
        }
        viewModel.load(game, requireArguments().getBoolean(ARG_NEW));
        viewModel.getCover().observe(getViewLifecycleOwner(), url -> Covers.load(binding.cover, url, game.id));
        viewModel.getPhotoFailed().observe(getViewLifecycleOwner(), failed -> {
            if (failed) {
                viewModel.photoFailureShown();
                Snackbar.make(binding.getRoot(), R.string.photo_failed, Snackbar.LENGTH_LONG).show();
            }
        });
        binding.changeCover.setOnClickListener(v -> changeCover());
        playedOnceByCategory = Category.isPlayedOnce(viewModel.getCategories().getValue());
        setUpCategories();
        // Nach dem Scannen gleich fragen, wenn die Kategorie nicht bekannt ist.
        if (savedInstanceState == null && requireArguments().getBoolean(ARG_NEW) && !game.title.isEmpty()
                && viewModel.getCategories().getValue().isEmpty()) {
            chooseCategories();
        }
        setUpLabels(binding.shelf, Label.Kind.SHELF, R.string.shelf);
        setUpLabels(binding.tags, Label.Kind.TAG, R.string.tags);
        setUpLabels(binding.lists, Label.Kind.LIST, R.string.lists);
        binding.save.setOnClickListener(v -> {
            if (save(game)) {
                goBack();
            }
        });
        binding.saveAndScan.setVisibility(requireArguments().getBoolean(ARG_NEW) ? View.VISIBLE : View.GONE);
        binding.saveAndScan.setOnClickListener(v -> {
            if (save(game)) {
                scanNext();
            }
        });
    }

    /** Auch schon nutzbar, bevor nach der Rückkehr aus der Kamera die Oberfläche wieder steht. */
    private EditGameViewModel editing() {
        return new ViewModelProvider(this).get(EditGameViewModel.class);
    }

    private void changeCover() {
        List<Integer> actions = viewModel.getCover().getValue() == null
                ? List.of(R.string.take_photo, R.string.pick_photo)
                : List.of(R.string.take_photo, R.string.pick_photo, R.string.remove_cover);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.change_cover)
                .setItems(actions.stream().map(this::getString).toArray(String[]::new), (dialog, which) -> {
                    try {
                        switch (which) {
                            case 0 -> camera.launch(viewModel.cameraTarget());
                            case 1 -> gallery.launch(new PickVisualMediaRequest.Builder().setMediaType(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
                            default -> viewModel.removeCover();
                        }
                    } catch (ActivityNotFoundException e) {
                        Snackbar.make(binding.getRoot(), R.string.no_camera, Snackbar.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    /** Zeigt nur die gewählten; die ganze Auswahl steht in einem eigenen Fenster. */
    private void setUpCategories() {
        binding.categories.label.setText(R.string.categories);
        viewModel.getCategories().observe(getViewLifecycleOwner(), chosen -> {
            // Folgt den Kategorien, solange nichts Abweichendes eingestellt ist.
            boolean byCategory = Category.isPlayedOnce(chosen);
            if (binding.playOnce.isChecked() == playedOnceByCategory) {
                binding.playOnce.setChecked(byCategory);
            }
            playedOnceByCategory = byCategory;
            ViewGroup chips = binding.categories.options;
            chips.removeAllViews();
            for (Category category : chosen) {
                Chip chip = (Chip) getLayoutInflater().inflate(R.layout.chip_active_filter, chips, false);
                chip.setText(category.label);
                chip.setCloseIconContentDescription(getString(R.string.remove));
                chip.setOnCloseIconClickListener(v -> viewModel.select(category, false));
                chips.addView(chip);
            }
            Chip choose = (Chip) getLayoutInflater().inflate(R.layout.chip_new_label, chips, false);
            choose.setText(R.string.choose);
            choose.setOnClickListener(v -> chooseCategories());
            chips.addView(choose);
        });
    }

    private void chooseCategories() {
        if (getChildFragmentManager().findFragmentByTag(CATEGORY_SHEET) == null) {
            CategorySheetFragment.create(text(binding.title)).show(getChildFragmentManager(), CATEGORY_SHEET);
        }
    }

    private void setUpLabels(ItemFilterFieldBinding row, Label.Kind kind, @StringRes int title) {
        row.label.setText(title);
        row.options.setSingleSelection(false);
        viewModel.getLabels().observe(getViewLifecycleOwner(), labels -> {
            viewModel.suggestShelf();
            showLabels(row, kind);
        });
        viewModel.getSelected().observe(getViewLifecycleOwner(), selected -> showLabels(row, kind));
    }

    private void showLabels(ItemFilterFieldBinding row, Label.Kind kind) {
        List<LabelWithCount> labels = viewModel.getLabels().getValue();
        Set<String> selected = viewModel.getSelected().getValue();
        if (labels == null || selected == null) {
            return;
        }
        row.options.removeAllViews();
        for (LabelWithCount entry : labels) {
            if (entry.label.kind == kind) {
                Chips.addOption(row.options, entry.label.name, entry.label.id, selected.contains(entry.label.id))
                        .setOnCheckedChangeListener((chip, checked) -> chip.post(() ->
                                viewModel.select(kind, entry.label.id, checked)));
            }
        }
        View add = getLayoutInflater().inflate(R.layout.chip_new_label, row.options, false);
        ((Chip) add).setText(LabelDialogs.newTitle(kind));
        add.setOnClickListener(v -> LabelDialogs.askName(requireContext(), LabelDialogs.newTitle(kind), "",
                name -> viewModel.createAndSelect(kind, name)));
        row.options.addView(add);
    }

    private void show(Game game) {
        binding.title.setText(game.title);
        set(binding.minPlayers, game.minPlayers);
        set(binding.maxPlayers, game.maxPlayers);
        set(binding.bestPlayers, game.bestPlayers);
        set(binding.minMinutes, game.minMinutes);
        set(binding.maxMinutes, game.maxMinutes);
        set(binding.minAge, game.minAge);
        set(binding.complexity, game.complexity == null ? null
                : String.format(Locale.GERMAN, "%.1f", game.complexity));
        binding.cooperative.setChecked(game.cooperative);
        binding.playOnce.setChecked(game.isPlayedOnce());
        set(binding.ean, game.ean);
        if (game.hasBggDescription()) {
            // Der Text von BGG bleibt, wie er ist; wer einen eigenen schreibt, ersetzt ihn.
            binding.descriptionLayout.setHelperText(getString(R.string.replaces_bgg_description));
        } else {
            set(binding.description, game.description);
        }
        set(binding.notes, game.notes);
    }

    /** false, wenn eine Eingabe fehlt oder nicht stimmt. */
    private boolean save(Game game) {
        String title = text(binding.title);
        Double complexity = decimal(binding.complexity);
        boolean complexityValid = text(binding.complexity) == null
                || complexity != null && complexity >= 1 && complexity <= 5;
        binding.titleLayout.setError(title == null ? getString(R.string.title_required) : null);
        binding.complexityLayout.setError(complexityValid ? null : getString(R.string.complexity_range));
        if (title == null || !complexityValid) {
            return false;
        }
        game.title = title;
        game.minPlayers = number(binding.minPlayers);
        game.maxPlayers = number(binding.maxPlayers);
        game.bestPlayers = text(binding.bestPlayers);
        game.minMinutes = number(binding.minMinutes);
        game.maxMinutes = number(binding.maxMinutes);
        game.minAge = number(binding.minAge);
        game.complexity = complexity;
        game.categories = Category.format(viewModel.getCategories().getValue());
        game.cooperative = binding.cooperative.isChecked();
        boolean playOnce = binding.playOnce.isChecked();
        game.playOnce = playOnce == playedOnceByCategory ? null : Boolean.valueOf(playOnce);
        game.ean = text(binding.ean);
        String description = text(binding.description);
        if (description != null || !game.hasBggDescription()) {
            if (description == null || game.hasBggDescription()) {
                game.descriptionUrl = null; // Auch leicht geänderter Text stammt sonst weiter aus der Wikipedia.
            }
            game.description = description;
        }
        game.notes = text(binding.notes);
        viewModel.save(game);
        return true;
    }

    /** Für viele Spiele nacheinander: Die Suchseite öffnet gleich wieder den Scanner. */
    private void scanNext() {
        NavController navController = NavHostFragment.findNavController(this);
        navController.popBackStack();
        navController.getCurrentBackStackEntry().getSavedStateHandle().set(AddGameFragment.SCAN_NEXT, true);
    }

    /** Ein neues Spiel führt zurück zur Übersicht, ein bearbeitetes zu seiner Spielseite. */
    private void goBack() {
        NavController navController = NavHostFragment.findNavController(this);
        if (!requireArguments().getBoolean(ARG_NEW)
                || !navController.popBackStack(R.id.addGameFragment, true)) {
            navController.popBackStack();
        }
    }

    private static void set(EditText field, @Nullable Object value) {
        field.setText(value == null ? "" : value.toString());
    }

    @Nullable
    private static String text(EditText field) {
        String text = field.getText().toString().trim();
        return text.isEmpty() ? null : text;
    }

    /** Die Felder lassen nur wenige Ziffern zu, ein Überlauf ist damit ausgeschlossen. */
    @Nullable
    private static Integer number(EditText field) {
        String text = text(field);
        return text == null ? null : Integer.valueOf(text);
    }

    @Nullable
    private static Double decimal(EditText field) {
        String text = text(field);
        try {
            return text == null ? null : Double.valueOf(text.replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
