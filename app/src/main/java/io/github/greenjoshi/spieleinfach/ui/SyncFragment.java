package io.github.greenjoshi.spieleinfach.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.mlkit.common.MlKitException;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.data.sync.Invite;
import io.github.greenjoshi.spieleinfach.data.sync.Invites;
import io.github.greenjoshi.spieleinfach.data.sync.SyncSettings;
import io.github.greenjoshi.spieleinfach.databinding.DialogGuestLinkBinding;
import io.github.greenjoshi.spieleinfach.databinding.DialogNameBinding;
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
        binding.scanInvite.setOnClickListener(v -> scanInvite());
        binding.pasteInvite.setOnClickListener(v -> askToJoin(clipboard()));
        binding.invite.setOnClickListener(v -> askForName());
        viewModel.isBusy().observe(getViewLifecycleOwner(), busy -> {
            binding.scanInvite.setEnabled(!busy);
            binding.pasteInvite.setEnabled(!busy);
            binding.connect.setEnabled(!busy);
            binding.invite.setEnabled(!busy);
        });
        viewModel.getCreated().observe(getViewLifecycleOwner(), event -> {
            Invite invite = event.take();
            if (invite != null) {
                showInvite(invite);
            }
        });
        viewModel.getError().observe(getViewLifecycleOwner(), event -> {
            String error = event.take();
            if (error != null) {
                Snackbar.make(view, error, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void show(FragmentSyncBinding binding, SyncSettings.Status status) {
        binding.setup.setVisibility(status.connected() ? View.GONE : View.VISIBLE);
        binding.connected.setVisibility(status.connected() ? View.VISIBLE : View.GONE);
        binding.server.setText(status.address());
        binding.status.setText(describe(requireContext(), status));
        binding.syncNow.setEnabled(!status.running());
        binding.invite.setVisibility(viewModel.canInvite() ? View.VISIBLE : View.GONE);
    }

    private void askForName() {
        DialogNameBinding binding = DialogNameBinding.inflate(getLayoutInflater());
        binding.getRoot().setHint(getString(R.string.invite_name));
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.invite)
                .setView(binding.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.create, (d, which) ->
                        viewModel.invite(binding.name.getText().toString().trim()))
                .create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
        View create = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        create.setEnabled(false);
        binding.name.addTextChangedListener(new SimpleTextWatcher(text ->
                create.setEnabled(!text.toString().trim().isEmpty())));
        binding.name.requestFocus();
    }

    private void showInvite(Invite invite) {
        DialogGuestLinkBinding binding = DialogGuestLinkBinding.inflate(getLayoutInflater());
        binding.code.setImageBitmap(QrCode.draw(invite.url()));
        binding.code.setContentDescription(getString(R.string.invite_code));
        binding.validity.setText(getString(R.string.invite_hint, DateFormat.getDateTimeInstance(DateFormat.MEDIUM,
                DateFormat.SHORT, Locale.GERMANY).format(new Date(invite.expiresAt()))));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(invite.name())
                .setView(binding.getRoot())
                .setNeutralButton(R.string.close, null)
                .setNegativeButton(R.string.withdraw, (d, which) -> viewModel.withdraw(invite))
                .setPositiveButton(R.string.share, (d, which) -> startActivity(Intent.createChooser(
                        new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                                getString(R.string.invite_text, invite.url())), null)))
                .show();
    }

    private void scanInvite() {
        GmsBarcodeScanning.getClient(requireContext(), new GmsBarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()).startScan()
                .addOnSuccessListener(code -> {
                    if (getView() != null) {
                        askToJoin(code.getRawValue());
                    }
                })
                .addOnFailureListener(e -> {
                    // Auch wer den Scanner nur schließt, landet hier; das ist keine Meldung wert.
                    int code = e instanceof MlKitException ? ((MlKitException) e).getErrorCode() : MlKitException.UNKNOWN;
                    if (getView() != null && (code == MlKitException.CODE_SCANNER_UNAVAILABLE
                            || code == MlKitException.CODE_SCANNER_CAMERA_PERMISSION_NOT_GRANTED)) {
                        Snackbar.make(getView(), R.string.invite_no_scanner, Snackbar.LENGTH_LONG).show();
                    }
                });
    }

    @Nullable
    private String clipboard() {
        ClipData clip = requireContext().getSystemService(ClipboardManager.class).getPrimaryClip();
        CharSequence text = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText();
        return text == null ? null : text.toString();
    }

    /** Zeigt erst die Adresse: Mit einer fremden Einladung gingen die eigenen Spiele an einen fremden Server. */
    private void askToJoin(@Nullable String text) {
        Invites.Target target = Invites.parse(text);
        if (target == null) {
            Snackbar.make(requireView(), R.string.invite_unknown, Snackbar.LENGTH_LONG).show();
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.join_question)
                .setMessage(getString(R.string.join_message, target.host()))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.connect, (dialog, which) -> viewModel.join(target))
                .show();
    }
}
