package io.github.greenjoshi.spieleinfach.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.text.DateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.DialogLendBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemLoanBinding;
import io.github.greenjoshi.spieleinfach.domain.Loan;

/** Anzeige und Eingabe eines Verleihs, gemeinsam für Spielseite und Übersicht. */
final class LoanViews {
    private LoanViews() {
    }

    static void showDetails(ItemLoanBinding row, Loan loan, String title, String prefix) {
        Context context = row.getRoot().getContext();
        boolean due = loan.isDue(System.currentTimeMillis());
        String text = prefix + context.getString(R.string.lent_since, date(loan.lentAt));
        if (loan.remindAt != null) {
            text += "\n" + context.getString(due ? R.string.due_since : R.string.reminder_on, date(loan.remindAt));
        }
        row.title.setText(title);
        row.summary.setText(text);
        row.summary.setTextColor(MaterialColors.getColor(row.summary, due
                ? androidx.appcompat.R.attr.colorError : com.google.android.material.R.attr.colorOnSurfaceVariant));
        row.returned.setVisibility(View.VISIBLE);
    }

    /** Neu verleihen (current null) oder einen Verleih ändern. */
    static void askLoan(Context context, String gameId, @Nullable Loan current, List<String> friends,
                        Consumer<Loan> onLoan) {
        LocalDate today = LocalDate.now();
        ZoneId zone = ZoneId.systemDefault();
        DialogLendBinding binding = DialogLendBinding.inflate(LayoutInflater.from(context));
        binding.name.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, friends));
        if (friends.isEmpty()) {
            binding.nameLayout.setEndIconMode(TextInputLayout.END_ICON_NONE);
        }
        Integer days = current == null ? Integer.valueOf(Loan.DEFAULT_REMINDER_DAYS)
                : current.reminderDaysLeft(today, zone);
        binding.name.setText(current == null ? "" : current.borrower, false);
        binding.days.setText(days == null ? "" : String.valueOf(days));
        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(current == null ? R.string.lend : R.string.change_loan)
                .setView(binding.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, which) -> {
                    Loan loan = new Loan();
                    loan.gameId = gameId;
                    loan.borrower = binding.name.getText().toString().trim();
                    loan.lentAt = current == null ? System.currentTimeMillis() : current.lentAt;
                    // Das Feld lässt nur drei Ziffern zu.
                    String chosen = binding.days.getText().toString();
                    loan.remindIn(chosen.isEmpty() ? null : Integer.valueOf(chosen), today, zone);
                    onLoan.accept(loan);
                })
                .show();
        Runnable validate = () -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setEnabled(!binding.name.getText().toString().trim().isEmpty());
        binding.name.addTextChangedListener(new SimpleTextWatcher(text -> validate.run()));
        validate.run();
    }

    static String date(long time) {
        return DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.GERMANY).format(new Date(time));
    }
}
