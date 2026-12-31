package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.function.Consumer;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.FragmentSourcesBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemAccessBinding;

/** Zeigt, woher die Spieldaten kommen, und nimmt die Zugangsdaten entgegen. */
@AndroidEntryPoint
public class SourcesFragment extends Fragment {
    public SourcesFragment() {
        super(R.layout.fragment_sources);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FragmentSourcesBinding binding = FragmentSourcesBinding.bind(view);
        SourcesViewModel viewModel = new ViewModelProvider(this).get(SourcesViewModel.class);
        viewModel.getBgg().observe(getViewLifecycleOwner(), access -> {
            binding.intro.setText(access.byServer() ? R.string.sources_by_server
                    : access.configured() ? R.string.sources_with_bgg : R.string.sources_without_bgg);
            show(binding.bgg, access);
        });
        viewModel.getGameUpc().observe(getViewLifecycleOwner(), access -> {
            binding.barcodeIntro.setText(access.byServer() ? R.string.barcodes_by_server
                    : access.configured() ? R.string.barcodes_with_key : R.string.barcodes_test);
            show(binding.gameUpc, access);
        });
        setUp(binding.bgg, R.string.token, viewModel::saveToken, R.string.token_remove,
                R.string.token_remove_question, R.string.token_remove_message, viewModel::removeToken);
        setUp(binding.gameUpc, R.string.game_upc_key, viewModel::saveGameUpcKey, R.string.key_remove,
                R.string.key_remove_question, R.string.key_remove_message, viewModel::removeGameUpcKey);
    }

    private static void show(ItemAccessBinding row, SourcesViewModel.Access access) {
        row.setup.setVisibility(access.configured() ? View.GONE : View.VISIBLE);
        row.remove.setVisibility(access.removable() ? View.VISIBLE : View.GONE);
        row.tokenLayout.setError(access.error());
        row.save.setEnabled(!access.checking());
        row.save.setText(access.checking() ? R.string.token_checking : R.string.token_save);
        if (access.configured()) {
            row.token.setText("");
        }
    }

    private void setUp(ItemAccessBinding row, @StringRes int hint, Consumer<String> save, @StringRes int remove,
                       @StringRes int question, @StringRes int message, Runnable onRemove) {
        row.tokenLayout.setHint(hint);
        row.save.setOnClickListener(v -> save.accept(String.valueOf(row.token.getText())));
        row.remove.setText(remove);
        row.remove.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(question)
                .setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.remove, (dialog, which) -> onRemove.run())
                .show());
    }
}
