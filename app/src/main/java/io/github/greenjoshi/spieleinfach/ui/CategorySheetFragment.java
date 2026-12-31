package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.Set;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.ItemFilterFieldBinding;
import io.github.greenjoshi.spieleinfach.databinding.SheetCategoriesBinding;
import io.github.greenjoshi.spieleinfach.domain.Category;

/** Alle Kategorien zum Antippen; jede Auswahl gilt sofort im Formular darunter. */
@AndroidEntryPoint
public class CategorySheetFragment extends BottomSheetDialogFragment {
    private static final String ARG_TITLE = "title";

    static CategorySheetFragment create(@Nullable String title) {
        CategorySheetFragment sheet = new CategorySheetFragment();
        Bundle args = new Bundle();
        args.putString(ARG_TITLE, title);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        SheetCategoriesBinding binding = SheetCategoriesBinding.inflate(inflater, container, false);
        EditGameViewModel viewModel = new ViewModelProvider(requireParentFragment()).get(EditGameViewModel.class);
        String title = requireArguments().getString(ARG_TITLE);
        binding.title.setText(title);
        binding.title.setVisibility(title == null ? View.GONE : View.VISIBLE);
        addGroup(inflater, binding.groups, R.string.category_kind, true, viewModel);
        addGroup(inflater, binding.groups, R.string.category_trait, false, viewModel);
        binding.done.setOnClickListener(v -> dismiss());
        return binding.getRoot();
    }

    private void addGroup(LayoutInflater inflater, ViewGroup parent, @StringRes int label, boolean kinds,
                          EditGameViewModel viewModel) {
        Set<Category> chosen = viewModel.getCategories().getValue();
        ItemFilterFieldBinding row = ItemFilterFieldBinding.inflate(inflater, parent, true);
        row.label.setText(label);
        row.options.setSingleSelection(false);
        for (Category category : Category.values()) {
            if (category.isKind() == kinds) {
                Chips.addOption(row.options, category.label, category, chosen != null && chosen.contains(category))
                        .setOnCheckedChangeListener((chip, checked) -> viewModel.select(category, checked));
            }
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        BottomSheetBehavior<?> behavior = ((BottomSheetDialog) requireDialog()).getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
    }
}
