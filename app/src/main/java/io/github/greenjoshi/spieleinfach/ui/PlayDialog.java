package io.github.greenjoshi.spieleinfach.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.chip.Chip;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointBackward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.DialogPlayBinding;
import io.github.greenjoshi.spieleinfach.domain.Person;
import io.github.greenjoshi.spieleinfach.domain.Play;

/** Fragt, wer ein Spiel wann gespielt hat. Datum und Notiz sind freiwillig. */
final class PlayDialog {
    private final Fragment owner;
    private final DialogPlayBinding binding;
    private final Consumer<String> onNewPerson;
    private final List<Chip> names = new ArrayList<>();
    private AlertDialog dialog;
    @Nullable private Long playedOn;

    private PlayDialog(Fragment owner, Consumer<String> onNewPerson) {
        this.owner = owner;
        this.onNewPerson = onNewPerson;
        binding = DialogPlayBinding.inflate(LayoutInflater.from(owner.requireContext()));
    }

    /** current null trägt eine neue Runde ein; onNewPerson bekommt Namen, die neu zur Familie kommen. */
    static void show(Fragment owner, String gameId, @Nullable Play current, List<Person> family,
                     Consumer<String> onNewPerson, Consumer<Play> onSave, Consumer<Play> onDelete) {
        PlayDialog form = new PlayDialog(owner, onNewPerson);
        form.fill(current, family);
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(owner.requireContext())
                .setTitle(current == null ? R.string.add_play : R.string.change_play)
                .setView(form.binding.getRoot())
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, which) -> onSave.accept(form.read(gameId, current)));
        if (current != null) {
            builder.setNeutralButton(R.string.delete, (d, which) -> onDelete.accept(current));
        }
        form.dialog = builder.show();
        form.validate();
    }

    static String date(long epochDay) {
        return LocalDate.ofEpochDay(epochDay)
                .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.GERMANY));
    }

    private void fill(@Nullable Play current, List<Person> family) {
        Map<String, String> all = new LinkedHashMap<>();
        family.forEach(person -> all.put(person.id, person.name));
        List<String> chosen = current == null ? List.of() : current.playerNames();
        chosen.forEach(name -> all.putIfAbsent(Person.idOf(name), name));

        binding.players.label.setText(R.string.who_played);
        binding.players.options.setSingleSelection(false);
        ViewGroup chips = binding.players.options;
        if (family.size() > 1) {
            Chip everyone = addAction(chips, R.layout.chip_filter_option, R.string.everyone);
            everyone.setCheckable(false); // Ein Knopf, der alle Namen auswählt
            everyone.setOnClickListener(v -> names.forEach(chip -> chip.setChecked(true)));
        }
        Chip add = addAction(chips, R.layout.chip_new_label, R.string.new_person);
        add.setOnClickListener(v -> LabelDialogs.askName(owner.requireContext(), R.string.new_person, "", name -> {
            onNewPerson.accept(name);
            addName(name, true);
            validate();
        }));
        all.forEach((id, name) -> addName(name, chosen.stream().anyMatch(other -> Person.idOf(other).equals(id))));

        setDate(current == null ? Long.valueOf(LocalDate.now().toEpochDay()) : current.playedOn);
        binding.date.setOnClickListener(v -> chooseDate());
        binding.dateLayout.setEndIconOnClickListener(v -> setDate(null));
        binding.note.setText(current == null ? null : current.note);
    }

    private static Chip addAction(ViewGroup chips, int layout, int text) {
        Context context = chips.getContext();
        Chip chip = (Chip) LayoutInflater.from(context).inflate(layout, chips, false);
        chip.setText(text);
        chips.addView(chip);
        return chip;
    }

    /** Ein schon gezeigter Name wird nur ausgewählt; neue kommen vor den Knopf zum Hinzufügen. */
    private void addName(String name, boolean checked) {
        for (Chip chip : names) {
            if (Person.idOf(chip.getText().toString()).equals(Person.idOf(name))) {
                chip.setChecked(true);
                return;
            }
        }
        ViewGroup chips = binding.players.options;
        View add = chips.getChildAt(chips.getChildCount() - 1);
        chips.removeView(add);
        Chip chip = Chips.addOption(chips, name, name, checked);
        chip.setOnCheckedChangeListener((view, isChecked) -> validate());
        names.add(chip);
        chips.addView(add);
    }

    /** Ohne eingetragene Familie darf offen bleiben, wer dabei war. */
    private void validate() {
        if (dialog != null) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setEnabled(names.isEmpty() || names.stream().anyMatch(Chip::isChecked));
        }
    }

    private void setDate(@Nullable Long epochDay) {
        playedOn = epochDay;
        binding.date.setText(epochDay == null ? owner.getString(R.string.play_date_unknown) : date(epochDay));
        binding.dateLayout.setEndIconVisible(epochDay != null);
    }

    /** Der Kalender rechnet in Millisekunden nach UTC. */
    private void chooseDate() {
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.play_date)
                .setSelection(playedOn == null ? MaterialDatePicker.todayInUtcMilliseconds()
                        : Long.valueOf(TimeUnit.DAYS.toMillis(playedOn)))
                .setCalendarConstraints(new CalendarConstraints.Builder()
                        .setValidator(DateValidatorPointBackward.now()).build())
                .build();
        picker.addOnPositiveButtonClickListener(millis -> setDate(TimeUnit.MILLISECONDS.toDays(millis)));
        picker.show(owner.getChildFragmentManager(), "date");
    }

    private Play read(String gameId, @Nullable Play current) {
        Play play = new Play();
        if (current != null) {
            play.id = current.id;
        }
        play.gameId = gameId;
        List<String> chosen = new ArrayList<>();
        names.stream().filter(Chip::isChecked).forEach(chip -> chosen.add(chip.getText().toString()));
        play.players = Play.format(chosen);
        play.playedOn = playedOn;
        String note = binding.note.getText().toString().trim();
        play.note = note.isEmpty() ? null : note;
        return play;
    }
}
