package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.FragmentLabelsBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemLabelBinding;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.LabelWithCount;

/** Übersicht aller Listen, Tags oder Fächer, je nach Argument "kind"; Antippen zeigt die Spiele darin. */
@AndroidEntryPoint
public class LabelsFragment extends Fragment {
    private static final String ARG_KIND = "kind";

    public LabelsFragment() {
        super(R.layout.fragment_labels);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FragmentLabelsBinding binding = FragmentLabelsBinding.bind(view);
        LabelsViewModel viewModel = new ViewModelProvider(this).get(LabelsViewModel.class);
        Label.Kind kind = Label.Kind.valueOf(requireArguments().getString(ARG_KIND));
        binding.empty.setText(switch (kind) {
            case LIST -> R.string.lists_empty;
            case TAG -> R.string.tags_empty;
            case SHELF -> R.string.shelves_empty;
        });
        binding.add.setText(LabelDialogs.newTitle(kind));
        binding.add.setOnClickListener(v -> LabelDialogs.askName(requireContext(), LabelDialogs.newTitle(kind), "",
                name -> viewModel.create(kind, name)));
        Observer<Object> update = value -> showRows(binding, kind, viewModel);
        viewModel.getLabels().observe(getViewLifecycleOwner(), update);
        if (kind == Label.Kind.LIST) {
            viewModel.getFavoriteCount().observe(getViewLifecycleOwner(), update);
            viewModel.getLoanCount().observe(getViewLifecycleOwner(), update);
            viewModel.getProgress().observe(getViewLifecycleOwner(), update);
            viewModel.getGivenAwayCount().observe(getViewLifecycleOwner(), update);
        }
    }

    /** Automatische Listen stehen oben, sobald etwas darin ist; "Weitergegeben" ganz unten. */
    private void showRows(FragmentLabelsBinding binding, Label.Kind kind, LabelsViewModel viewModel) {
        List<LabelWithCount> labels = viewModel.getLabels().getValue();
        if (labels == null) {
            return;
        }
        binding.rows.removeAllViews();
        addAutomatic(binding, R.string.favorites, viewModel.getFavoriteCount(), R.drawable.ic_favorites,
                R.id.labelGamesFragment, CollectionFragment.favoritesArgs(getString(R.string.favorites)));
        addAutomatic(binding, R.string.lent_games, viewModel.getLoanCount(), R.drawable.ic_person,
                R.id.loansFragment, null);
        if (viewModel.getProgress().getValue() != null) {
            viewModel.getProgress().getValue().forEach((group, progress) -> addRow(binding, group.label,
                    getString(R.string.played_count, progress.played(), progress.total()), R.drawable.ic_key,
                    R.id.labelGamesFragment, CollectionFragment.args(group)));
        }
        for (LabelWithCount entry : labels) {
            if (entry.label.kind == kind) {
                addRow(binding, entry.label.name, gameCount(entry.gameCount),
                        LabelDialogs.icon(kind), R.id.labelGamesFragment,
                        CollectionFragment.args(entry.label));
            }
        }
        addAutomatic(binding, R.string.given_away, viewModel.getGivenAwayCount(), R.drawable.ic_given_away,
                R.id.labelGamesFragment, CollectionFragment.givenAwayArgs(getString(R.string.given_away)));
        binding.empty.setVisibility(binding.rows.getChildCount() == 0 ? View.VISIBLE : View.GONE);
    }

    /** Auf den Seiten der Tags und Fächer wird count nicht beobachtet und bleibt deshalb null. */
    private void addAutomatic(FragmentLabelsBinding binding, @StringRes int name, LiveData<Integer> count,
                              @DrawableRes int icon, @IdRes int target, @Nullable Bundle args) {
        if (count.getValue() != null && count.getValue() > 0) {
            addRow(binding, getString(name), gameCount(count.getValue()), icon, target, args);
        }
    }

    private String gameCount(int count) {
        return getResources().getQuantityString(R.plurals.game_count, count, count);
    }

    private void addRow(FragmentLabelsBinding binding, String name, String count, @DrawableRes int icon,
                        @IdRes int target, @Nullable Bundle args) {
        ItemLabelBinding row = ItemLabelBinding.inflate(getLayoutInflater(), binding.rows, true);
        row.icon.setImageResource(icon);
        row.name.setText(name);
        row.count.setText(count);
        row.getRoot().setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(target, args));
    }
}
