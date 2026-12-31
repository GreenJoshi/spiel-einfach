package io.github.greenjoshi.spieleinfach.ui;

import android.app.Dialog;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.Set;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.domain.Game;

/** Wählt aus der ganzen Sammlung aus, welche Spiele zur Liste oder zum Tag gehören. */
@AndroidEntryPoint
public class GamePickerFragment extends DialogFragment {
    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        CollectionViewModel viewModel = new ViewModelProvider(requireParentFragment()).get(CollectionViewModel.class);
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.choose_games)
                .setNegativeButton(R.string.cancel, null);
        Set<String> selection = viewModel.getPickerSelection();
        if (selection == null) {
            // Nach einem Neustart durch das System ist die Auswahl weg; dann nur schließen.
            setShowsDialog(false);
            dismissAllowingStateLoss();
            return builder.create();
        }
        List<Game> games = viewModel.allGamesByTitle();
        String[] titles = games.stream().map(game -> game.title).toArray(String[]::new);
        boolean[] checked = new boolean[titles.length];
        for (int i = 0; i < checked.length; i++) {
            checked[i] = selection.contains(games.get(i).id);
        }
        return builder
                .setMultiChoiceItems(titles, checked, (dialog, which, isChecked) -> {
                    if (isChecked) {
                        selection.add(games.get(which).id);
                    } else {
                        selection.remove(games.get(which).id);
                    }
                })
                .setPositiveButton(R.string.save, (dialog, which) -> viewModel.savePickerSelection())
                .create();
    }
}
