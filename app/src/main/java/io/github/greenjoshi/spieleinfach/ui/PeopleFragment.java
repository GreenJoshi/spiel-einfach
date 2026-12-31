package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.FragmentLabelsBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemLabelBinding;
import io.github.greenjoshi.spieleinfach.domain.Person;

/** Die Namen der Familie; Antippen bietet Umbenennen und Löschen an. */
@AndroidEntryPoint
public class PeopleFragment extends Fragment {
    private PeopleViewModel viewModel;

    public PeopleFragment() {
        super(R.layout.fragment_labels);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FragmentLabelsBinding binding = FragmentLabelsBinding.bind(view);
        viewModel = new ViewModelProvider(this).get(PeopleViewModel.class);
        binding.empty.setText(R.string.family_empty);
        binding.add.setText(R.string.new_person);
        binding.add.setOnClickListener(v ->
                LabelDialogs.askName(requireContext(), R.string.new_person, "", viewModel::add));
        viewModel.getPeople().observe(getViewLifecycleOwner(), people -> show(binding, people));
    }

    private void show(FragmentLabelsBinding binding, List<Person> people) {
        binding.rows.removeAllViews();
        for (Person person : people) {
            ItemLabelBinding row = ItemLabelBinding.inflate(getLayoutInflater(), binding.rows, true);
            row.icon.setImageResource(R.drawable.ic_person);
            row.name.setText(person.name);
            row.getRoot().setOnClickListener(v -> showMenu(v, person));
        }
        binding.empty.setVisibility(people.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showMenu(View anchor, Person person) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor, Gravity.END);
        menu.inflate(R.menu.label);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.rename) {
                LabelDialogs.askName(requireContext(), R.string.rename, person.name, name -> rename(person, name));
            } else {
                confirmDelete(person);
            }
            return true;
        });
        menu.show();
    }

    private void rename(Person person, String name) {
        viewModel.rename(person, name, renamed -> {
            if (!renamed && getView() != null) {
                Snackbar.make(getView(), R.string.name_taken, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void confirmDelete(Person person) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.delete_question, person.name))
                .setMessage(R.string.delete_person_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> viewModel.delete(person))
                .show();
    }
}
