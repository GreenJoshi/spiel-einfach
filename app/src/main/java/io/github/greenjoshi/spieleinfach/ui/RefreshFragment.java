package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.data.repository.LookupRepository;
import io.github.greenjoshi.spieleinfach.databinding.FragmentRefreshBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemCompareBinding;
import io.github.greenjoshi.spieleinfach.domain.DetailField;
import io.github.greenjoshi.spieleinfach.domain.Game;

/** Vergleicht gespeicherte und neu abgerufene Angaben, für ein Spiel oder nacheinander für alle. */
@AndroidEntryPoint
public class RefreshFragment extends Fragment {
    private FragmentRefreshBinding binding;
    private RefreshViewModel viewModel;
    /** Beim nächsten Spiel beginnt die Seite wieder oben. */
    private int shownPosition;

    public RefreshFragment() {
        super(R.layout.fragment_refresh);
    }

    static Bundle args(Game game) {
        Bundle args = new Bundle();
        args.putString(RefreshViewModel.ARG_GAME_ID, game.id);
        return args;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding = FragmentRefreshBinding.bind(view);
        viewModel = new ViewModelProvider(this).get(RefreshViewModel.class);
        binding.skip.setOnClickListener(v -> {
            viewModel.skip();
            closeIfSingle();
        });
        binding.apply.setOnClickListener(v -> {
            viewModel.apply();
            closeIfSingle();
        });
        binding.chooseAll.setOnClickListener(v -> viewModel.chooseAll(!viewModel.isAllNewChosen()));
        binding.finish.setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
        binding.retry.setOnClickListener(v -> viewModel.search());
        viewModel.getState().observe(getViewLifecycleOwner(), this::show);
    }

    private void closeIfSingle() {
        if (viewModel.isSingleGame()) {
            NavHostFragment.findNavController(this).popBackStack();
        }
    }

    private void show(RefreshViewModel.State state) {
        LookupRepository.Update update = state.current();
        binding.progress.setVisibility(state.searching() ? View.VISIBLE : View.INVISIBLE);
        binding.scroll.setVisibility(update == null ? View.GONE : View.VISIBLE);
        binding.buttons.setVisibility(update == null ? View.GONE : View.VISIBLE);
        binding.result.setVisibility(update == null ? View.VISIBLE : View.GONE);
        if (update == null) {
            showResult(state);
        } else {
            showUpdate(state, update);
        }
    }

    private void showResult(RefreshViewModel.State state) {
        String text = state.searching() ? getString(R.string.refresh_searching, viewModel.source())
                : state.error() != null ? state.error()
                : state.found() == 0 ? getString(R.string.refresh_nothing, viewModel.source())
                : getResources().getQuantityString(R.plurals.refresh_done, state.changed(), state.changed());
        binding.resultText.setText(text);
        binding.retry.setVisibility(!state.searching() && state.error() != null ? View.VISIBLE : View.GONE);
        binding.finish.setVisibility(!state.searching() && state.error() == null ? View.VISIBLE : View.GONE);
    }

    private void showUpdate(RefreshViewModel.State state, LookupRepository.Update update) {
        Game current = update.current();
        binding.position.setVisibility(viewModel.isSingleGame() ? View.GONE : View.VISIBLE);
        binding.position.setText(getString(state.searching() ? R.string.refresh_position_searching
                : R.string.refresh_position, state.position(), state.found()));
        binding.source.setText(getString(R.string.refresh_source, viewModel.source()));
        binding.title.setText(current.title);
        Covers.load(binding.cover, current.coverUrl != null ? current.coverUrl : update.found().coverUrl, current.id);
        binding.matched.setVisibility(update.matched() == null ? View.GONE : View.VISIBLE);
        binding.matched.setText(update.matched() == null ? null
                : getString(R.string.refresh_matched, update.matched()));

        List<DetailField> differences = RefreshViewModel.differences(update);
        binding.chooseAll.setVisibility(differences.size() > 1 ? View.VISIBLE : View.GONE);
        binding.chooseAll.setText(viewModel.isAllNewChosen() ? R.string.choose_all_old : R.string.choose_all_new);
        binding.fields.removeAllViews();
        for (DetailField field : differences) {
            ItemCompareBinding row = ItemCompareBinding.inflate(getLayoutInflater(), binding.fields, true);
            String old = field.describe(current);
            row.label.setText(field.label);
            row.oldValue.setText(old.isEmpty() ? getString(R.string.value_missing) : old);
            row.newValue.setText(field.describe(update.found()));
            row.oldCard.setChecked(!viewModel.isNewChosen(field));
            row.newCard.setChecked(viewModel.isNewChosen(field));
            row.oldCard.setOnClickListener(v -> viewModel.choose(field, false));
            row.newCard.setOnClickListener(v -> viewModel.choose(field, true));
        }
        if (shownPosition != state.position()) {
            shownPosition = state.position();
            binding.scroll.scrollTo(0, 0);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
