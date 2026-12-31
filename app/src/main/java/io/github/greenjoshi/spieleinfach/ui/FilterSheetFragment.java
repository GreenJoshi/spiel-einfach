package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;

import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.ItemFilterFieldBinding;
import io.github.greenjoshi.spieleinfach.databinding.SheetFilterBinding;
import io.github.greenjoshi.spieleinfach.domain.FilterField;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.LabelWithCount;

/** Baut die Filterauswahl aus {@link FilterField} auf; jede Auswahl wirkt sofort auf die Sammlung. */
@AndroidEntryPoint
public class FilterSheetFragment extends BottomSheetDialogFragment {
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        SheetFilterBinding binding = SheetFilterBinding.inflate(inflater, container, false);
        CollectionViewModel viewModel = new ViewModelProvider(requireParentFragment()).get(CollectionViewModel.class);
        for (FilterField field : FilterField.values()) {
            addField(inflater, binding.fields, field, viewModel);
        }
        addShelves(inflater, binding.fields, viewModel);
        addTags(inflater, binding.fields, viewModel);
        binding.reset.setOnClickListener(v -> {
            viewModel.clearFilters();
            dismiss();
        });
        binding.done.setOnClickListener(v -> dismiss());
        return binding.getRoot();
    }

    @Override
    public void onStart() {
        super.onStart();
        BottomSheetBehavior<?> behavior = ((BottomSheetDialog) requireDialog()).getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
    }

    private void addField(LayoutInflater inflater, ViewGroup parent, FilterField field,
                          CollectionViewModel viewModel) {
        List<FilterField.Option> options = viewModel.usefulOptions(field);
        if (options.isEmpty()) {
            return;
        }
        ItemFilterFieldBinding row = ItemFilterFieldBinding.inflate(inflater, parent, true);
        row.label.setText(field.label);
        Chips.showOptions(row.options, options, viewModel.currentQuery().filters().get(field),
                value -> viewModel.setFilter(field, value));
    }

    private void addShelves(LayoutInflater inflater, ViewGroup parent, CollectionViewModel viewModel) {
        ItemFilterFieldBinding row = ItemFilterFieldBinding.inflate(inflater, parent, true);
        row.label.setText(R.string.shelf);
        viewModel.getLabels().observe(this, labels -> {
            row.options.removeAllViews();
            labels.stream().filter(entry -> entry.label.kind == Label.Kind.SHELF).forEach(entry ->
                    addShelf(row, entry.label.name, entry.label.id, viewModel));
            row.getRoot().setVisibility(row.options.getChildCount() == 0 ? View.GONE : View.VISIBLE);
            addShelf(row, getString(R.string.no_shelf), CollectionViewModel.NO_SHELF, viewModel);
        });
    }

    private static void addShelf(ItemFilterFieldBinding row, String name, String id, CollectionViewModel viewModel) {
        Chip chip = Chips.addOption(row.options, name, id, viewModel.currentQuery().tags().contains(id));
        chip.setOnClickListener(v -> viewModel.setShelfFilter(id, chip.isChecked()));
    }

    private void addTags(LayoutInflater inflater, ViewGroup parent, CollectionViewModel viewModel) {
        ItemFilterFieldBinding row = ItemFilterFieldBinding.inflate(inflater, parent, true);
        row.label.setText(R.string.tags);
        row.options.setSingleSelection(false);
        viewModel.getLabels().observe(this, labels -> {
            row.options.removeAllViews();
            for (LabelWithCount entry : labels) {
                if (entry.label.kind == Label.Kind.TAG) {
                    Chips.addOption(row.options, entry.label.name, entry.label.id,
                                    viewModel.currentQuery().tags().contains(entry.label.id))
                            .setOnCheckedChangeListener((chip, checked) ->
                                    viewModel.setTagFilter(entry.label.id, checked));
                }
            }
            row.getRoot().setVisibility(row.options.getChildCount() == 0 ? View.GONE : View.VISIBLE);
        });
    }
}
