package io.github.greenjoshi.spieleinfach.ui;

import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;

import java.util.List;
import java.util.function.Consumer;

import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.domain.FilterField;

final class Chips {
    private Chips() {
    }

    /** Fügt einen auswählbaren Chip hinzu; sein Zustand kommt immer vom ViewModel, nicht aus dem View-Zustand. */
    static Chip addOption(ViewGroup parent, String text, Object tag, boolean checked) {
        Chip chip = (Chip) LayoutInflater.from(parent.getContext())
                .inflate(R.layout.chip_filter_option, parent, false);
        chip.setId(View.generateViewId());
        chip.setSaveEnabled(false);
        chip.setText(text);
        chip.setTag(tag);
        chip.setChecked(checked);
        parent.addView(chip);
        return chip;
    }

    /** true = gewünscht (blau), false = ausgeschlossen (rot und durchgestrichen), null = egal. */
    static void showWish(Chip chip, @Nullable Boolean wish) {
        boolean excluded = Boolean.FALSE.equals(wish);
        chip.setChecked(Boolean.TRUE.equals(wish));
        chip.setPaintFlags(excluded ? chip.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG
                : chip.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        if (excluded) {
            chip.setChipBackgroundColor(ColorStateList.valueOf(
                    MaterialColors.getColor(chip, com.google.android.material.R.attr.colorErrorContainer)));
            chip.setTextColor(
                    MaterialColors.getColor(chip, com.google.android.material.R.attr.colorOnErrorContainer));
        } else {
            chip.setChipBackgroundColorResource(R.color.option_background);
            chip.setTextColor(AppCompatResources.getColorStateList(chip.getContext(), R.color.option_text));
        }
        chip.setContentDescription(excluded
                ? chip.getContext().getString(R.string.category_excluded, chip.getText()) : null);
    }

    /** Zeigt Antworten, von denen höchstens eine gilt; onChange bekommt null, wenn keine gewählt ist. */
    static void showOptions(ChipGroup group, List<FilterField.Option> options, @Nullable Integer selected,
                            Consumer<Integer> onChange) {
        for (FilterField.Option option : options) {
            addOption(group, option.label(), option.value(), selected != null && selected == option.value());
        }
        group.setOnCheckedStateChangeListener((view, checkedIds) -> onChange.accept(
                checkedIds.isEmpty() ? null : (Integer) view.findViewById(checkedIds.get(0)).getTag()));
    }
}
