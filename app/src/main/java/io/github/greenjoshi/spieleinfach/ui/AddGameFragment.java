package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.mlkit.common.MlKitException;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.FragmentAddGameBinding;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameCandidate;

@AndroidEntryPoint
public class AddGameFragment extends Fragment {
    static final String SCAN_NEXT = "scanNext";
    private FragmentAddGameBinding binding;
    private AddGameViewModel viewModel;
    @Nullable private AlertDialog editionDialog;

    public AddGameFragment() {
        super(R.layout.fragment_add_game);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding = FragmentAddGameBinding.bind(view);
        viewModel = new ViewModelProvider(this).get(AddGameViewModel.class);

        CandidateAdapter adapter = new CandidateAdapter(this::choose);
        binding.results.setAdapter(adapter);
        binding.scan.setOnClickListener(v -> scan());
        binding.manual.setOnClickListener(v -> openEmptyForm());
        binding.queryLayout.setEndIconOnClickListener(v -> search());
        binding.query.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                search();
                return true;
            }
            return false;
        });

        if (viewModel.takeScanOnOpen() && savedInstanceState == null) {
            scan();
        }
        viewModel.getState().observe(getViewLifecycleOwner(), state -> {
            binding.progress.setVisibility(state.loading() ? View.VISIBLE : View.INVISIBLE);
            adapter.submit(state.candidates());
            binding.message.setText(state.message());
            binding.message.setVisibility(state.message() == null ? View.GONE : View.VISIBLE);
        });
        viewModel.getOpenGame().observe(getViewLifecycleOwner(), target -> {
            if (target != null) {
                viewModel.gameOpened();
                open(target.game(), target.isNew(), target.hint());
            }
        });
        SavedStateHandle state = NavHostFragment.findNavController(this).getCurrentBackStackEntry()
                .getSavedStateHandle();
        state.<Boolean>getLiveData(SCAN_NEXT).observe(getViewLifecycleOwner(), next -> {
            if (Boolean.TRUE.equals(next)) {
                state.set(SCAN_NEXT, false);
                viewModel.clear();
                binding.query.setText(null);
                scan();
            }
        });
    }

    /** Gibt es mehrere deutsche Ausgaben, entscheidet der Blick auf die Schachtel. */
    private void choose(GameCandidate candidate) {
        if (candidate.editions().isEmpty()) {
            viewModel.choose(candidate);
            return;
        }
        RecyclerView list = new RecyclerView(requireContext());
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        CandidateAdapter adapter = new CandidateAdapter(edition -> {
            editionDialog.dismiss();
            viewModel.choose(edition);
        });
        adapter.submit(candidate.editions());
        list.setAdapter(adapter);
        editionDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.which_edition)
                .setView(list)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.other_edition, (dialog, which) -> viewModel.choose(candidate))
                .show();
    }

    private void search() {
        ViewCompat.getWindowInsetsController(binding.query).hide(WindowInsetsCompat.Type.ime());
        viewModel.search(String.valueOf(binding.query.getText()));
    }

    /** Der Scanner der Play-Dienste braucht keine eigene Kamera-Berechtigung. */
    private void scan() {
        viewModel.scannerOpened();
        GmsBarcodeScannerOptions options = new GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A)
                .enableAutoZoom()
                .build();
        GmsBarcodeScanning.getClient(requireContext(), options).startScan()
                .addOnSuccessListener(barcode -> {
                    if (binding != null && barcode.getRawValue() != null) {
                        binding.query.setText(null); // Frei für den Titel, falls der Barcode nichts bringt
                        viewModel.search(barcode.getRawValue());
                    }
                })
                .addOnFailureListener(e -> {
                    // Auch wer den Scanner nur schließt, landet hier; das ist keine Meldung wert.
                    int code = e instanceof MlKitException ? ((MlKitException) e).getErrorCode() : MlKitException.UNKNOWN;
                    if (binding != null && (code == MlKitException.CODE_SCANNER_UNAVAILABLE
                            || code == MlKitException.CODE_SCANNER_CAMERA_PERMISSION_NOT_GRANTED)) {
                        Snackbar.make(binding.getRoot(), R.string.scanner_unavailable, Snackbar.LENGTH_LONG)
                                .setAnchorView(binding.queryLayout).show();
                    }
                });
    }

    private void openEmptyForm() {
        Game game = new Game();
        game.ean = viewModel.getLastEan();
        open(game, true, null);
    }

    private void open(Game game, boolean isNew, @Nullable String hint) {
        NavController navController = NavHostFragment.findNavController(this);
        if (isNew) {
            navController.navigate(R.id.editGameFragment, EditGameFragment.args(game, true, hint));
        } else {
            navController.navigate(R.id.gameFragment, GameFragment.args(game, hint));
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (editionDialog != null) {
            editionDialog.dismiss();
            editionDialog = null;
        }
        binding = null;
    }
}
