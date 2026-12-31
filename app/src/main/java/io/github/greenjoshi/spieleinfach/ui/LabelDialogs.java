package io.github.greenjoshi.spieleinfach.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.WindowManager;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.function.Consumer;

import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.DialogNameBinding;
import io.github.greenjoshi.spieleinfach.domain.Label;

final class LabelDialogs {
    private LabelDialogs() {
    }

    @StringRes
    static int newTitle(Label.Kind kind) {
        return switch (kind) {
            case LIST -> R.string.new_list;
            case TAG -> R.string.new_tag;
            case SHELF -> R.string.new_shelf;
        };
    }

    @DrawableRes
    static int icon(Label.Kind kind) {
        return switch (kind) {
            case LIST -> R.drawable.ic_list;
            case TAG -> R.drawable.ic_label;
            case SHELF -> R.drawable.ic_shelf;
        };
    }

    /** Fragt nach einem Namen; "Speichern" ist erst mit einer Eingabe möglich. */
    static void askName(Context context, @StringRes int title, String current, Consumer<String> onName) {
        DialogNameBinding binding = DialogNameBinding.inflate(LayoutInflater.from(context));
        binding.name.setText(current);
        binding.name.setSelection(current.length());
        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setView(binding.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, which) ->
                        onName.accept(binding.name.getText().toString().trim()))
                .create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
        Runnable validate = () -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setEnabled(!binding.name.getText().toString().trim().isEmpty());
        binding.name.addTextChangedListener(new SimpleTextWatcher(text -> validate.run()));
        validate.run();
        binding.name.requestFocus();
    }
}
