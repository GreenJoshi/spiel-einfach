package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.chip.Chip;

import java.util.List;
import java.util.Set;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.FragmentPlayBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemFilterFieldBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemQuestionBinding;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.Person;
import io.github.greenjoshi.spieleinfach.domain.Question;

/** Stellt die Fragen aus {@link Question}; alle dürfen offen bleiben. */
@AndroidEntryPoint
public class PlayFragment extends Fragment {
    public PlayFragment() {
        super(R.layout.fragment_play);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FragmentPlayBinding binding = FragmentPlayBinding.bind(view);
        PlayViewModel viewModel = new ViewModelProvider(requireActivity()).get(PlayViewModel.class);
        LiveData<List<Person>> family = viewModel.getFamily();
        LiveData<Set<Category>> categories = viewModel.getCategories();
        Runnable show = () -> {
            if (family.getValue() != null && categories.getValue() != null) {
                showQuestions(binding, viewModel, family.getValue(), categories.getValue());
            }
        };
        family.observe(getViewLifecycleOwner(), people -> show.run());
        categories.observe(getViewLifecycleOwner(), found -> show.run());
        binding.reset.setOnClickListener(v -> {
            viewModel.reset();
            show.run();
        });
        binding.suggest.setOnClickListener(v -> {
            viewModel.start();
            NavHostFragment.findNavController(this).navigate(R.id.suggestionsFragment);
        });
    }

    private void showQuestions(FragmentPlayBinding binding, PlayViewModel viewModel, List<Person> family,
                               Set<Category> categories) {
        binding.questions.removeAllViews();
        for (Question question : Question.values()) {
            ItemFilterFieldBinding row = ItemQuestionBinding.inflate(getLayoutInflater(), binding.questions, true).field;
            row.label.setText(question.label);
            Chips.showOptions(row.options, question.options, viewModel.getAnswer(question), value -> {
                viewModel.answer(question, value);
                showReset(binding, viewModel);
            });
        }
        if (!categories.isEmpty()) {
            askCategories(binding, viewModel, categories);
        }
        if (!family.isEmpty()) {
            askWhoPlays(binding, viewModel, family);
        }
        showReset(binding, viewModel);
    }

    private void askCategories(FragmentPlayBinding binding, PlayViewModel viewModel, Set<Category> categories) {
        ItemFilterFieldBinding row = ItemQuestionBinding.inflate(getLayoutInflater(), binding.questions, true).field;
        row.label.setText(R.string.categories);
        row.hint.setText(R.string.category_wish_hint);
        row.hint.setVisibility(View.VISIBLE);
        row.options.setSingleSelection(false);
        for (Category category : categories) {
            Chip chip = Chips.addOption(row.options, category.label, category, false);
            Chips.showWish(chip, viewModel.getWish(category));
            chip.setOnClickListener(v -> {
                viewModel.nextWish(category);
                Chips.showWish(chip, viewModel.getWish(category));
                showReset(binding, viewModel);
            });
        }
    }

    /** Entscheidet, welche Escape- und Krimispiele die Runde schon kennt. */
    private void askWhoPlays(FragmentPlayBinding binding, PlayViewModel viewModel, List<Person> family) {
        ItemFilterFieldBinding row = ItemQuestionBinding.inflate(getLayoutInflater(), binding.questions, true).field;
        row.label.setText(R.string.who_plays);
        row.options.setSingleSelection(false);
        for (Person person : family) {
            Chips.addOption(row.options, person.name, person.id, viewModel.isPlaying(person))
                    .setOnCheckedChangeListener((chip, checked) -> {
                        viewModel.setPlaying(person, checked);
                        showReset(binding, viewModel);
                    });
        }
    }

    private void showReset(FragmentPlayBinding binding, PlayViewModel viewModel) {
        binding.reset.setVisibility(viewModel.hasAnswers() ? View.VISIBLE : View.GONE);
    }
}
