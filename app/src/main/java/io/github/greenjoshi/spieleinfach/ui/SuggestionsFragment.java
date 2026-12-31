package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.FragmentSuggestionsBinding;
import io.github.greenjoshi.spieleinfach.domain.Game;

/** Alle passenden Spiele, die besten oben, darunter abgesetzt die für pfiffige Kinder. */
@AndroidEntryPoint
public class SuggestionsFragment extends Fragment {
    private FragmentSuggestionsBinding binding;
    private boolean scrollToTop;

    public SuggestionsFragment() {
        super(R.layout.fragment_suggestions);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding = FragmentSuggestionsBinding.bind(view);
        PlayViewModel viewModel = new ViewModelProvider(requireActivity()).get(PlayViewModel.class);
        NoSuggestionAdapter none = new NoSuggestionAdapter(viewModel::drop, viewModel::dropCategories);
        SuggestionAdapter suggestions = new SuggestionAdapter(false, this::open);
        // Nach dem Zurückkehren von einem Spiel bleibt die Stelle in der Liste erhalten. Nur hier: Ein leerer
        // Abschnitt mit dieser Einstellung hielte die ganze Liste auf.
        suggestions.setStateRestorationPolicy(RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY);
        HeaderAdapter cleverHeader = new HeaderAdapter(getString(R.string.clever_kids_hint));
        SuggestionAdapter cleverKids = new SuggestionAdapter(true, this::open);
        binding.list.setAdapter(new ConcatAdapter(none, suggestions, cleverHeader, cleverKids));

        viewModel.getState().observe(getViewLifecycleOwner(), state -> {
            int count = state.suggestions().size();
            int clever = state.cleverKids().size();
            none.show(state);
            suggestions.setShelves(state.shelves());
            cleverKids.setShelves(state.shelves());
            suggestions.submitList(state.suggestions(), this::scrollIfAsked);
            cleverHeader.setText(clever == 0 ? "" : getString(R.string.clever_kids));
            cleverKids.submitList(state.cleverKids());
            binding.count.setText(getResources().getQuantityString(R.plurals.suggestion_count, count, count));
            binding.count.setVisibility(count == 0 ? View.INVISIBLE : View.VISIBLE);
            // In einer langen Liste stünden sie sonst unbemerkt ganz unten.
            binding.toCleverKids.setVisibility(clever == 0 || count == 0 ? View.GONE : View.VISIBLE);
            binding.top.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
            binding.reset.setVisibility(viewModel.hasAnswers() ? View.VISIBLE : View.GONE);
            binding.shuffle.setVisibility(count > 1 ? View.VISIBLE : View.GONE);
        });
        binding.toCleverKids.setOnClickListener(v -> ((LinearLayoutManager) binding.list.getLayoutManager())
                .scrollToPositionWithOffset(suggestions.getItemCount(), 0));
        binding.reset.setOnClickListener(v -> {
            viewModel.reset();
            NavHostFragment.findNavController(this).popBackStack();
        });
        binding.shuffle.setOnClickListener(v -> {
            scrollToTop = true;
            viewModel.start();
        });
    }

    private void scrollIfAsked() {
        if (scrollToTop && binding != null) {
            scrollToTop = false;
            binding.list.scrollToPosition(0);
        }
    }

    private void open(Game game) {
        NavHostFragment.findNavController(this).navigate(R.id.gameFragment, GameFragment.args(game, null));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
