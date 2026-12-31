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

import java.util.EnumMap;
import java.util.Map;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.ItemFilterFieldBinding;
import io.github.greenjoshi.spieleinfach.databinding.SheetCategoriesBinding;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.LabelWithCount;

/** Gibt allen markierten Spielen Standort, Kategorien, Tags und Listen oder nimmt sie ihnen; gilt erst nach "Übernehmen". */
@AndroidEntryPoint
public class AssignSheetFragment extends BottomSheetDialogFragment {
    private CollectionViewModel viewModel;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        SheetCategoriesBinding binding = SheetCategoriesBinding.inflate(inflater, container, false);
        viewModel = new ViewModelProvider(requireParentFragment()).get(CollectionViewModel.class);
        binding.title.setText(R.string.assign_hint);
        Map<Label.Kind, ItemFilterFieldBinding> rows = new EnumMap<>(Label.Kind.class);
        rows.put(Label.Kind.SHELF, addRow(inflater, binding.groups, getString(R.string.shelf)));
        rows.put(Label.Kind.TAG, addRow(inflater, binding.groups, getString(R.string.tags)));
        rows.put(Label.Kind.LIST, addRow(inflater, binding.groups, getString(R.string.lists)));
        ItemFilterFieldBinding categories = addRow(inflater, binding.groups, getString(R.string.categories));
        for (Category category : Category.values()) {
            addChip(categories, category.label, category);
        }
        viewModel.getLabels().observe(getViewLifecycleOwner(), labels -> showLabels(inflater, rows));
        viewModel.getLabelCreated().observe(getViewLifecycleOwner(), id -> showLabels(inflater, rows));
        binding.done.setText(R.string.apply);
        binding.done.setOnClickListener(v -> {
            ((CollectionFragment) requireParentFragment()).showAssigned(viewModel.assign());
            dismiss();
        });
        return binding.getRoot();
    }

    private static ItemFilterFieldBinding addRow(LayoutInflater inflater, ViewGroup parent, String label) {
        ItemFilterFieldBinding row = ItemFilterFieldBinding.inflate(inflater, parent, true);
        row.label.setText(label);
        row.options.setSingleSelection(false);
        return row;
    }

    private void showLabels(LayoutInflater inflater, Map<Label.Kind, ItemFilterFieldBinding> rows) {
        if (viewModel.getLabels().getValue() == null) {
            return;
        }
        rows.forEach((kind, row) -> {
            row.options.removeAllViews();
            for (LabelWithCount entry : viewModel.getLabels().getValue()) {
                if (entry.label.kind == kind) {
                    addChip(row, entry.label.name, entry.label.id);
                }
            }
            Chip add = (Chip) inflater.inflate(R.layout.chip_new_label, row.options, false);
            add.setText(LabelDialogs.newTitle(kind));
            add.setOnClickListener(v -> LabelDialogs.askName(requireContext(), LabelDialogs.newTitle(kind), "",
                    name -> viewModel.createLabelToAssign(kind, name)));
            row.options.addView(add);
        });
    }

    private void addChip(ItemFilterFieldBinding row, String text, Object target) {
        Chip chip = Chips.addOption(row.options, text, target, false);
        Chips.showWish(chip, viewModel.getAssignment(target));
        chip.setOnClickListener(v -> {
            viewModel.nextAssignment(target);
            // Die Wahl eines Fachs hebt die eines anderen auf.
            for (int i = 0; i < row.options.getChildCount(); i++) {
                Chip other = (Chip) row.options.getChildAt(i);
                if (other.getTag() != null) {
                    Chips.showWish(other, viewModel.getAssignment(other.getTag()));
                }
            }
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        BottomSheetBehavior<?> behavior = ((BottomSheetDialog) requireDialog()).getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
    }
}
