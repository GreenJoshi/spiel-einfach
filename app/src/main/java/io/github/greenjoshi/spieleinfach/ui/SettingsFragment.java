package io.github.greenjoshi.spieleinfach.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.BuildConfig;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.data.sync.BackupRepository;
import io.github.greenjoshi.spieleinfach.data.update.News;
import io.github.greenjoshi.spieleinfach.databinding.FragmentSettingsBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemSettingBinding;

@AndroidEntryPoint
public class SettingsFragment extends Fragment {
    private SettingsViewModel viewModel;
    @Nullable private AlertDialog importDialog;
    private final ActivityResultLauncher<String> chooseTarget = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"), file -> {
                if (file != null) {
                    viewModel.exportTo(file);
                }
            });
    private final ActivityResultLauncher<String[]> chooseBackup = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), file -> {
                if (file != null) {
                    viewModel.readBackup(file);
                }
            });

    public SettingsFragment() {
        super(R.layout.fragment_settings);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FragmentSettingsBinding binding = FragmentSettingsBinding.bind(view);
        viewModel = new ViewModelProvider(this).get(SettingsViewModel.class);
        show(binding.sync, R.drawable.ic_group, R.string.shared_library, R.string.sync_off,
                () -> NavHostFragment.findNavController(this).navigate(R.id.syncFragment));
        show(binding.guests, R.drawable.ic_group, R.string.guest_links, R.string.guest_links_setting,
                () -> NavHostFragment.findNavController(this).navigate(R.id.guestsFragment));
        viewModel.getSyncStatus().observe(getViewLifecycleOwner(), status -> {
            binding.sync.summary.setText(SyncFragment.describe(requireContext(), status));
            binding.guests.getRoot().setVisibility(status.connected() ? View.VISIBLE : View.GONE);
        });
        show(binding.refresh, R.drawable.ic_refresh, R.string.refresh_details, R.string.refresh_setting,
                () -> NavHostFragment.findNavController(this).navigate(R.id.refreshFragment));
        show(binding.incomplete, R.drawable.ic_list, R.string.incomplete, R.string.incomplete,
                () -> NavHostFragment.findNavController(this).navigate(R.id.labelGamesFragment,
                        CollectionFragment.incompleteArgs(getString(R.string.incomplete))));
        viewModel.getIncompleteCount().observe(getViewLifecycleOwner(), count -> {
            binding.incomplete.getRoot().setVisibility(count == 0 ? View.GONE : View.VISIBLE);
            binding.incomplete.summary.setText(getResources().getQuantityString(R.plurals.game_count, count, count));
        });
        show(binding.duplicates, R.drawable.ic_dice, R.string.duplicates, R.string.duplicates,
                () -> NavHostFragment.findNavController(this).navigate(R.id.duplicatesFragment));
        viewModel.getDuplicateCount().observe(getViewLifecycleOwner(), count -> {
            binding.duplicates.getRoot().setVisibility(count == 0 ? View.GONE : View.VISIBLE);
            binding.duplicates.summary.setText(getResources().getQuantityString(R.plurals.game_count, count, count));
        });
        show(binding.sources, R.drawable.ic_search, R.string.sources, R.string.sources_setting,
                () -> NavHostFragment.findNavController(this).navigate(R.id.sourcesFragment));
        show(binding.shelves, R.drawable.ic_shelf, R.string.shelves, R.string.shelves_setting,
                () -> NavHostFragment.findNavController(this).navigate(R.id.shelvesFragment));
        show(binding.tags, R.drawable.ic_label, R.string.tags, R.string.tags_setting,
                () -> NavHostFragment.findNavController(this).navigate(R.id.tagsFragment));
        show(binding.family, R.drawable.ic_group, R.string.family, R.string.family_setting,
                () -> NavHostFragment.findNavController(this).navigate(R.id.peopleFragment));
        viewModel.getFriends().observe(getViewLifecycleOwner(), friends -> {
            binding.friends.getRoot().setVisibility(friends.isEmpty() ? View.GONE : View.VISIBLE);
            show(binding.friends, R.drawable.ic_person, R.string.friends, R.string.friends_setting,
                    () -> chooseFriendsToForget(friends));
        });
        setUpBackup(binding);
        setUpUpdate(binding);
        viewModel.hasSamples().observe(getViewLifecycleOwner(), present -> {
            if (present) {
                show(binding.samples, R.drawable.ic_dice, R.string.remove_samples, R.string.remove_samples_setting,
                        this::confirmRemoveSamples);
            } else {
                show(binding.samples, R.drawable.ic_dice, R.string.add_samples, R.string.add_samples_setting,
                        viewModel::addSamples);
            }
        });
    }

    private void setUpUpdate(FragmentSettingsBinding binding) {
        binding.version.setText(getString(R.string.version_news, BuildConfig.VERSION_NAME));
        binding.version.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.news)
                .setMessage(viewModel.getInstalledNews())
                .setPositiveButton(R.string.close, null)
                .setNeutralButton(R.string.update_check, (dialog, which) -> viewModel.checkForUpdate())
                .show());
        binding.updateInstall.setOnClickListener(v -> viewModel.downloadUpdate());
        viewModel.getUpdate().observe(getViewLifecycleOwner(), update -> {
            binding.updateCard.setVisibility(update == null ? View.GONE : View.VISIBLE);
            if (update != null) {
                binding.updateTitle.setText(getString(R.string.update_available, update.versionName()));
                String news = News.describe(News.parse(update.news(), BuildConfig.VERSION_CODE));
                binding.updateNews.setText(news);
                binding.updateNews.setVisibility(news.isEmpty() ? View.GONE : View.VISIBLE);
            }
        });
        viewModel.isDownloading().observe(getViewLifecycleOwner(), loading -> {
            // Ausgegraut wäre die Schrift auf Gelb kaum lesbar; doppeltes Antippen fängt das ViewModel ab.
            binding.updateInstall.setText(loading ? R.string.update_loading : R.string.update_install);
        });
        viewModel.getUpdateReady().observe(getViewLifecycleOwner(), event -> {
            Uri file = event.take();
            if (file != null) {
                install(binding, file);
            }
        });
        viewModel.getUpdateFailed().observe(getViewLifecycleOwner(), event -> {
            String error = event.take();
            if (error != null) {
                Snackbar.make(binding.getRoot(), error, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    /** Android fragt nach und prüft die Unterschrift. */
    private void install(FragmentSettingsBinding binding, Uri file) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(file, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (ActivityNotFoundException e) {
            Snackbar.make(binding.getRoot(), R.string.update_blocked, Snackbar.LENGTH_LONG).show();
        }
    }

    private void setUpBackup(FragmentSettingsBinding binding) {
        show(binding.exportLibrary, R.drawable.ic_save, R.string.export_library, R.string.export_setting,
                () -> open(binding, chooseTarget, "spiel-einfach-" + LocalDate.now() + ".json"));
        // Dateimanager melden JSON unterschiedlich; geprüft wird der Inhalt.
        show(binding.importLibrary, R.drawable.ic_restore, R.string.import_library, R.string.import_setting,
                () -> open(binding, chooseBackup, new String[]{"*/*"}));
        viewModel.getMessage().observe(getViewLifecycleOwner(), event -> {
            Integer text = event.take();
            if (text != null) {
                Snackbar.make(binding.getRoot(), text, Snackbar.LENGTH_LONG).show();
            }
        });
        viewModel.getPreview().observe(getViewLifecycleOwner(), preview -> {
            if (preview != null) {
                confirmImport(preview);
            }
        });
    }

    private <T> void open(FragmentSettingsBinding binding, ActivityResultLauncher<T> chooser, T input) {
        try {
            chooser.launch(input);
        } catch (ActivityNotFoundException e) {
            Snackbar.make(binding.getRoot(), R.string.no_file_app, Snackbar.LENGTH_LONG).show();
        }
    }

    private void confirmImport(BackupRepository.Preview preview) {
        int games = preview.games();
        String message = getString(R.string.import_message);
        if (preview.unusable() > 0) {
            message += "\n\n" + getResources().getQuantityString(R.plurals.import_unusable,
                    preview.unusable(), preview.unusable());
        }
        importDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(games == 0 ? getString(R.string.import_labels_question)
                        : getResources().getQuantityString(R.plurals.import_question, games, games))
                .setMessage(message)
                .setNegativeButton(R.string.cancel, (dialog, which) -> viewModel.dropBackup())
                .setPositiveButton(R.string.add, (dialog, which) -> viewModel.addBackup(preview))
                .setOnCancelListener(dialog -> viewModel.dropBackup())
                .show();
    }

    /** Ohne Rückmeldung ans ViewModel: Nach dem Drehen erscheint die Frage wieder. */
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (importDialog != null) {
            importDialog.dismiss();
            importDialog = null;
        }
    }

    private void show(ItemSettingBinding row, @DrawableRes int icon, @StringRes int title, @StringRes int summary,
                      Runnable onClick) {
        row.icon.setImageResource(icon);
        row.title.setText(title);
        row.summary.setText(summary);
        row.getRoot().setOnClickListener(v -> onClick.run());
    }

    private void chooseFriendsToForget(List<String> friends) {
        Set<String> chosen = new HashSet<>();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.forget_friends)
                .setMultiChoiceItems(friends.toArray(new String[0]), null, (dialog, which, checked) -> {
                    if (checked) {
                        chosen.add(friends.get(which));
                    } else {
                        chosen.remove(friends.get(which));
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        viewModel.forgetFriends(new ArrayList<>(chosen)))
                .show();
    }

    private void confirmRemoveSamples() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.remove_samples_question)
                .setMessage(R.string.remove_samples_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.remove, (dialog, which) -> viewModel.removeSamples())
                .show();
    }
}
