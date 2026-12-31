package io.github.greenjoshi.spieleinfach.ui;

import android.content.Context;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.data.sync.SyncSettings;
import io.github.greenjoshi.spieleinfach.databinding.FragmentSyncBinding;

/** Verbindung zum Familienserver einrichten, prüfen und trennen. */
@AndroidEntryPoint
public class SyncFragment extends Fragment {
    private SyncViewModel viewModel;

    public SyncFragment() {
        super(R.layout.fragment_sync);
    }

    static String describe(Context context, SyncSettings.Status status) {
        if (!status.connected()) {
            return context.getString(R.string.sync_off);
        }
        if (status.running()) {
            return context.getString(R.string.sync_running);
        }
        if (status.error() != null) {
            return status.error();
        }
        return status.lastSync() == 0 ? context.getString(R.string.sync_waiting)
                : context.getString(R.string.sync_last, DateFormat.getDateTimeInstance(DateFormat.MEDIUM,
                DateFormat.SHORT, Locale.GERMANY).format(new Date(status.lastSync())));
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FragmentSyncBinding binding = FragmentSyncBinding.bind(view);
        viewModel = new ViewModelProvider(this).get(SyncViewModel.class);
        viewModel.getStatus().observe(getViewLifecycleOwner(), status -> show(binding, status));
        binding.connect.setOnClickListener(v -> {
            boolean accepted = viewModel.connect(binding.address.getText().toString(),
                    binding.key.getText().toString());
            binding.keyLayout.setError(accepted ? null : getString(R.string.sync_invalid));
            if (accepted) {
                binding.key.setText("");
            }
        });
        binding.syncNow.setOnClickListener(v -> viewModel.syncNow());
        binding.disconnect.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.disconnect_question)
                .setMessage(R.string.disconnect_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.disconnect, (dialog, which) -> viewModel.disconnect())
                .show());
    }

    private void show(FragmentSyncBinding binding, SyncSettings.Status status) {
        binding.setup.setVisibility(status.connected() ? View.GONE : View.VISIBLE);
        binding.connected.setVisibility(status.connected() ? View.VISIBLE : View.GONE);
        binding.server.setText(status.address());
        binding.status.setText(describe(requireContext(), status));
        binding.syncNow.setEnabled(!status.running());
    }
}
