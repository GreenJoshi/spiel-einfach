package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.FragmentLabelsBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemSettingBinding;
import io.github.greenjoshi.spieleinfach.domain.Game;

/** Spiele, die mehrfach in der Sammlung stehen; Antippen fragt, ob sie zusammengehören. */
@AndroidEntryPoint
public class DuplicatesFragment extends Fragment {
    private DuplicatesViewModel viewModel;

    public DuplicatesFragment() {
        super(R.layout.fragment_labels);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FragmentLabelsBinding binding = FragmentLabelsBinding.bind(view);
        viewModel = new ViewModelProvider(this).get(DuplicatesViewModel.class);
        binding.add.setVisibility(View.GONE);
        binding.empty.setText(R.string.duplicates_empty);
        viewModel.getDuplicates().observe(getViewLifecycleOwner(), groups -> show(binding, groups));
        viewModel.getMessage().observe(getViewLifecycleOwner(), event -> {
            Integer text = event.take();
            if (text != null) {
                Snackbar.make(view, text, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void show(FragmentLabelsBinding binding, List<List<Game>> groups) {
        binding.rows.removeAllViews();
        for (List<Game> group : groups) {
            ItemSettingBinding row = ItemSettingBinding.inflate(getLayoutInflater(), binding.rows, true);
            row.icon.setImageResource(R.drawable.ic_dice);
            row.title.setText(group.get(0).title);
            row.summary.setText(getString(R.string.duplicates_times, group.size()));
            row.getRoot().setOnClickListener(v -> ask(group));
        }
        binding.empty.setVisibility(groups.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void ask(List<Game> group) {
        StringBuilder text = new StringBuilder();
        for (Game game : group) {
            text.append("• ").append(getString(R.string.duplicates_entry, game.title,
                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(game.addedAt)))).append('\n');
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.duplicates_question)
                .setMessage(text.append('\n').append(getString(R.string.duplicates_message)))
                .setNeutralButton(R.string.cancel, null)
                .setNegativeButton(R.string.duplicates_keep, (dialog, which) -> viewModel.keepAll(group))
                .setPositiveButton(R.string.duplicates_merge, (dialog, which) -> viewModel.merge(group))
                .show();
    }
}
