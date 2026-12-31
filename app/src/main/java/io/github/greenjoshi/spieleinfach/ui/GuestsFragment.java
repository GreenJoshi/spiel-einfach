package io.github.greenjoshi.spieleinfach.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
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
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.data.sync.GuestLink;
import io.github.greenjoshi.spieleinfach.databinding.DialogGuestBinding;
import io.github.greenjoshi.spieleinfach.databinding.DialogGuestLinkBinding;
import io.github.greenjoshi.spieleinfach.databinding.FragmentLabelsBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemSettingBinding;

/** Links, mit denen Freunde die Spiele im Browser ansehen; Antippen zeigt QR-Code, Teilen und Sperren. */
@AndroidEntryPoint
public class GuestsFragment extends Fragment {
    private static final int QR_SIZE = 720;
    private GuestsViewModel viewModel;

    public GuestsFragment() {
        super(R.layout.fragment_labels);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FragmentLabelsBinding binding = FragmentLabelsBinding.bind(view);
        viewModel = new ViewModelProvider(this).get(GuestsViewModel.class);
        binding.add.setText(R.string.new_guest_link);
        binding.add.setOnClickListener(v -> askForLink());
        viewModel.getLinks().observe(getViewLifecycleOwner(), links -> show(binding, links));
        viewModel.isLoading().observe(getViewLifecycleOwner(), loading -> {
            binding.add.setEnabled(!loading);
            if (viewModel.getLinks().getValue() == null) {
                binding.empty.setText(loading ? R.string.guest_links_loading : R.string.guest_links_failed);
                binding.empty.setVisibility(View.VISIBLE);
            }
        });
        viewModel.getCreated().observe(getViewLifecycleOwner(), event -> {
            GuestLink link = event.take();
            if (link != null) {
                showLink(link);
            }
        });
        viewModel.getError().observe(getViewLifecycleOwner(), event -> {
            String error = event.take();
            if (error != null) {
                Snackbar.make(view, error, Snackbar.LENGTH_LONG).setAnchorView(binding.add).show();
            }
        });
    }

    private void show(FragmentLabelsBinding binding, List<GuestLink> links) {
        binding.rows.removeAllViews();
        for (GuestLink link : links) {
            ItemSettingBinding row = ItemSettingBinding.inflate(getLayoutInflater(), binding.rows, true);
            row.icon.setImageResource(R.drawable.ic_group);
            row.title.setText(link.name());
            row.summary.setText(validity(link));
            row.getRoot().setOnClickListener(v -> showLink(link));
        }
        binding.empty.setText(R.string.guest_links_empty);
        binding.empty.setVisibility(links.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private String validity(GuestLink link) {
        return getString(link.isExpired() ? R.string.guest_link_expired : R.string.guest_link_valid,
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(link.expiresAt())));
    }

    private void askForLink() {
        DialogGuestBinding binding = DialogGuestBinding.inflate(getLayoutInflater());
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.new_guest_link)
                .setView(binding.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.create, null)
                .create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
        View create = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        create.setEnabled(false);
        binding.name.addTextChangedListener(new SimpleTextWatcher(text -> {
            create.setEnabled(!text.toString().trim().isEmpty());
            binding.nameLayout.setError(null);
        }));
        create.setOnClickListener(v -> {
            String name = binding.name.getText().toString().trim();
            if (viewModel.isTaken(name)) {
                binding.nameLayout.setError(getString(R.string.name_taken));
                return;
            }
            int chosen = binding.duration.getCheckedChipId();
            viewModel.add(name, chosen == R.id.week ? 7 : chosen == R.id.year ? 365 : 30);
            dialog.dismiss();
        });
        binding.name.requestFocus();
    }

    private void showLink(GuestLink link) {
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(link.name())
                .setNegativeButton(link.isExpired() ? R.string.delete : R.string.lock, (d, which) -> confirmRemove(link))
                .setNeutralButton(R.string.close, null);
        if (link.isExpired()) {
            dialog.setMessage(validity(link));
        } else if (link.url() == null) {
            dialog.setMessage(getString(R.string.guest_link_elsewhere, validity(link)));
        } else {
            DialogGuestLinkBinding binding = DialogGuestLinkBinding.inflate(getLayoutInflater());
            binding.code.setImageBitmap(qrCode(link.url()));
            binding.validity.setText(getString(R.string.guest_link_hint, validity(link)));
            dialog.setView(binding.getRoot()).setPositiveButton(R.string.share, (d, which) -> share(link.url()));
        }
        dialog.show();
    }

    private void share(String url) {
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, getString(R.string.guest_link_text, url)), null));
    }

    private void confirmRemove(GuestLink link) {
        if (link.isExpired()) {
            viewModel.remove(link);
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.lock_question, link.name()))
                .setMessage(R.string.lock_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.lock, (d, which) -> viewModel.remove(link))
                .show();
    }

    /** Immer schwarz auf weiß, sonst lesen ihn manche Kameras im dunklen Design nicht. */
    private static Bitmap qrCode(String text) {
        try {
            BitMatrix code = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, QR_SIZE, QR_SIZE);
            int[] pixels = new int[QR_SIZE * QR_SIZE];
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = code.get(i % QR_SIZE, i / QR_SIZE) ? Color.BLACK : Color.WHITE;
            }
            return Bitmap.createBitmap(pixels, QR_SIZE, QR_SIZE, Bitmap.Config.RGB_565);
        } catch (WriterException e) {
            throw new IllegalStateException(e); // So lang wird keine Adresse.
        }
    }
}
