package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.snackbar.Snackbar;

import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.FragmentLoansBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemLoanBinding;
import io.github.greenjoshi.spieleinfach.domain.LoanWithGame;

/** Wer hat gerade welches Spiel? Am längsten verliehene zuerst. */
@AndroidEntryPoint
public class LoansFragment extends Fragment {
    private LoansViewModel viewModel;

    public LoansFragment() {
        super(R.layout.fragment_loans);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FragmentLoansBinding binding = FragmentLoansBinding.bind(view);
        viewModel = new ViewModelProvider(this).get(LoansViewModel.class);
        viewModel.getLoans().observe(getViewLifecycleOwner(), loans -> show(binding, loans));
    }

    private void show(FragmentLoansBinding binding, List<LoanWithGame> loans) {
        binding.rows.removeAllViews();
        for (LoanWithGame entry : loans) {
            ItemLoanBinding row = ItemLoanBinding.inflate(getLayoutInflater(), binding.rows, true);
            LoanViews.showDetails(row, entry.loan, entry.game.title, entry.loan.borrower + " · ");
            row.getRoot().setOnClickListener(v -> NavHostFragment.findNavController(this)
                    .navigate(R.id.gameFragment, GameFragment.args(entry.game, null)));
            Covers.tintIcon(row.icon, entry.game.id);
            row.returned.setOnClickListener(v -> {
                viewModel.takeBack(entry.loan);
                Snackbar.make(binding.getRoot(), R.string.returned_done, Snackbar.LENGTH_LONG)
                        .setAction(R.string.undo, undo -> viewModel.undo(entry.loan)).show();
            });
        }
        binding.empty.setVisibility(loans.isEmpty() ? View.VISIBLE : View.GONE);
    }
}
