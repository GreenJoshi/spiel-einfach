package io.github.greenjoshi.spieleinfach.ui;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.GridLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.FragmentGameBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemFactBinding;
import io.github.greenjoshi.spieleinfach.databinding.ItemLoanBinding;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.DetailField;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameFormat;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.Loan;
import io.github.greenjoshi.spieleinfach.domain.Play;
import io.github.greenjoshi.spieleinfach.domain.PlayHistory;
import io.github.greenjoshi.spieleinfach.reminder.LoanReminders;

/** Zeigt ein Spiel an. Bearbeiten und Löschen liegen im Menü, Verleihen geht direkt. */
@AndroidEntryPoint
public class GameFragment extends Fragment {
    private static final String ARG_HINT = "hint";
    private static final int DESCRIPTION_LINES = 6;
    /** Mehr Zeichen nimmt Google Übersetzer nicht auf einmal an. */
    private static final int MAX_TRANSLATED = 5000;
    private static final String TRANSLATOR = "com.google.android.apps.translate";

    private FragmentGameBinding binding;
    private GameViewModel viewModel;
    private boolean descriptionOpen;
    private final ActivityResultLauncher<String> askNotifications = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted && binding != null) {
                    Snackbar.make(binding.getRoot(), R.string.no_notifications, Snackbar.LENGTH_LONG).show();
                }
            });

    public GameFragment() {
        super(R.layout.fragment_game);
    }

    static Bundle args(Game game, @Nullable String hint) {
        Bundle args = new Bundle();
        args.putString(GameViewModel.ARG_GAME_ID, game.id);
        args.putString(ARG_HINT, hint);
        return args;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding = FragmentGameBinding.bind(view);
        viewModel = new ViewModelProvider(this).get(GameViewModel.class);
        String hint = requireArguments().getString(ARG_HINT);
        binding.hint.setText(hint);
        binding.hint.setVisibility(hint == null ? View.GONE : View.VISIBLE);

        viewModel.getGame().observe(getViewLifecycleOwner(), game -> {
            if (game == null) {
                NavHostFragment.findNavController(this).popBackStack();
            } else {
                show(game);
            }
        });
        viewModel.getLabels().observe(getViewLifecycleOwner(), this::showLabels);
        viewModel.getHistory().observe(getViewLifecycleOwner(), history -> showPlays());
        viewModel.getLoan().observe(getViewLifecycleOwner(), this::showLoan);
        // Beobachten, damit die Vorschläge beim Öffnen des Dialogs geladen sind.
        viewModel.getFriends().observe(getViewLifecycleOwner(), friends -> {
        });
        binding.loan.getRoot().setOnClickListener(v -> askLoan());
        binding.loan.returned.setOnClickListener(v -> takeBack());
        setUpMenu();
    }

    private void setUpMenu() {
        MaterialToolbar toolbar = requireActivity().findViewById(R.id.toolbar);
        toolbar.addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
                inflater.inflate(R.menu.game, menu);
            }

            @Override
            public void onPrepareMenu(@NonNull Menu menu) {
                Game game = viewModel.getGame().getValue();
                menu.findItem(R.id.give_away).setTitle(game != null && game.givenAwayAt != null
                        ? R.string.take_back_given : R.string.give_away);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                Game game = viewModel.getGame().getValue();
                if (game != null && item.getItemId() == R.id.edit_game) {
                    edit(game);
                } else if (game != null && item.getItemId() == R.id.refresh_game) {
                    NavHostFragment.findNavController(GameFragment.this)
                            .navigate(R.id.refreshFragment, RefreshFragment.args(game));
                } else if (game != null && item.getItemId() == R.id.give_away) {
                    changeGivenAway(game);
                } else if (game != null && item.getItemId() == R.id.delete_game) {
                    confirmDelete(game);
                } else {
                    return false;
                }
                return true;
            }
        }, getViewLifecycleOwner());
    }

    private void edit(Game game) {
        NavHostFragment.findNavController(this)
                .navigate(R.id.editGameFragment, EditGameFragment.args(game, false, null));
    }

    private void show(Game game) {
        GradientDrawable background = Covers.background(requireContext(), game.id);
        background.setCornerRadius(binding.coverCard.getRadius());
        binding.coverCard.setBackground(background);
        Covers.tintIcon(binding.loan.icon, game.id);
        Covers.loadWithoutBackground(binding.cover, game.coverUrl, game.id);
        binding.title.setText(game.title);
        String categories = Category.describe(game);
        binding.categories.setText(categories);
        binding.categories.setVisibility(categories.isEmpty() ? View.GONE : View.VISIBLE);
        binding.cooperative.setVisibility(game.cooperative ? View.VISIBLE : View.GONE);

        boolean gone = game.givenAwayAt != null;
        binding.givenAway.setVisibility(gone ? View.VISIBLE : View.GONE);
        binding.givenAway.setText(gone ? getString(R.string.given_away_on, LoanViews.date(game.givenAwayAt)) : null);
        binding.loanCard.setVisibility(gone ? View.GONE : View.VISIBLE);
        requireActivity().<MaterialToolbar>findViewById(R.id.toolbar).invalidateMenu();
        showPlays();

        List<GameFormat.Fact> facts = GameFormat.facts(game);
        binding.facts.removeAllViews();
        facts.forEach(fact -> addFact(fact, game.id));
        String missing = DetailField.describeMissing(game);
        binding.missing.setVisibility(missing.isEmpty() || gone ? View.GONE : View.VISIBLE);
        binding.missing.setText(getString(R.string.missing, missing));
        binding.missing.setOnClickListener(v -> edit(game));

        showDescription();
        binding.descriptionSource.setVisibility(game.descriptionUrl == null ? View.GONE : View.VISIBLE);
        binding.descriptionSource.setOnClickListener(v -> openPage(game.descriptionUrl));
        binding.notesCard.setVisibility(game.notes == null ? View.GONE : View.VISIBLE);
        binding.notes.setText(game.notes);
        binding.bggCredit.setVisibility(game.bggId == null ? View.GONE : View.VISIBLE);
        binding.bggCredit.setOnClickListener(v ->
                openPage(Game.BGG + game.bggId));
    }

    /** Texte von BGG sind englisch und lassen sich auf Wunsch übersetzen. */
    private void showDescription() {
        Game game = viewModel.getGame().getValue();
        if (game == null) {
            return;
        }
        binding.descriptionCard.setVisibility(game.description == null ? View.GONE : View.VISIBLE);
        binding.description.setText(game.description);
        binding.descriptionSource.setText(game.hasBggDescription() ? R.string.description_bgg
                : R.string.description_source);
        binding.descriptionTranslate.setVisibility(game.hasBggDescription() ? View.VISIBLE : View.GONE);
        binding.descriptionTranslate.setOnClickListener(v -> translate(game.description));
        // Erst nach dem Umbruch steht fest, ob etwas fehlt.
        binding.description.post(() -> {
            if (binding != null && binding.description.getLayout() != null) {
                boolean cut = binding.description.getLineCount() > DESCRIPTION_LINES;
                binding.descriptionMore.setVisibility(cut && !descriptionOpen ? View.VISIBLE : View.GONE);
            }
        });
        binding.description.setMaxLines(descriptionOpen ? Integer.MAX_VALUE : DESCRIPTION_LINES);
        binding.descriptionMore.setOnClickListener(v -> {
            descriptionOpen = true;
            showDescription();
        });
    }

    /** Nur bei Spielen, die man nur einmal spielen kann: die bisherigen Runden und ein Eintrag für eine neue. */
    private void showPlays() {
        Game game = viewModel.getGame().getValue();
        PlayHistory history = viewModel.getHistory().getValue();
        if (game == null || history == null) {
            return;
        }
        binding.playsCard.setVisibility(game.isPlayedOnce() ? View.VISIBLE : View.GONE);
        binding.plays.removeAllViews();
        for (Play play : history.plays(game)) {
            List<String> names = play.playerNames();
            String details = Stream.of(play.playedOn == null ? null : PlayDialog.date(play.playedOn), play.note)
                    .filter(Objects::nonNull).collect(Collectors.joining(" · "));
            addPlayRow(game, names.isEmpty() ? getString(R.string.played)
                    : getString(R.string.played_by, String.join(", ", names)), details, R.drawable.ic_check, play);
        }
        if (history.status(game) != PlayHistory.Status.ALL) {
            boolean first = history.plays(game).isEmpty();
            addPlayRow(game, getString(first ? R.string.mark_played : R.string.add_play),
                    getString(first ? R.string.mark_played_hint : R.string.add_play_hint),
                    first ? R.drawable.ic_check : R.drawable.ic_add, null);
        }
    }

    private void addPlayRow(Game game, String title, String summary, @DrawableRes int icon, @Nullable Play play) {
        ItemLoanBinding row = ItemLoanBinding.inflate(getLayoutInflater(), binding.plays, true);
        row.icon.setImageResource(icon);
        Covers.tintIcon(row.icon, game.id);
        row.title.setText(title);
        row.summary.setText(summary);
        row.summary.setVisibility(summary.isEmpty() ? View.GONE : View.VISIBLE);
        row.getRoot().setOnClickListener(v -> PlayDialog.show(this, game.id, play,
                viewModel.getHistory().getValue().family(), viewModel::addPerson, viewModel::save, this::deletePlay));
    }

    private void deletePlay(Play play) {
        viewModel.delete(play);
        Snackbar.make(binding.getRoot(), R.string.play_deleted, Snackbar.LENGTH_LONG)
                .setAction(R.string.undo, undo -> viewModel.save(play)).show();
    }

    private void changeGivenAway(Game game) {
        // Der Hinweis vom Hinzufügen ("Habt ihr schon") stimmt danach nicht mehr.
        requireArguments().remove(ARG_HINT);
        binding.hint.setVisibility(View.GONE);
        if (game.givenAwayAt != null) {
            viewModel.undoGiveAway(game, null);
            return;
        }
        Loan loan = viewModel.getLoan().getValue();
        viewModel.giveAway(game);
        Snackbar.make(binding.getRoot(), R.string.given_away_done, Snackbar.LENGTH_LONG)
                .setAction(R.string.undo, undo -> viewModel.undoGiveAway(game, loan)).show();
    }

    private void addFact(GameFormat.Fact fact, String gameId) {
        ItemFactBinding tile = ItemFactBinding.inflate(getLayoutInflater(), binding.facts, false);
        tile.icon.setImageResource(icon(fact.kind()));
        Covers.tintIcon(tile.icon, gameId);
        tile.value.setText(fact.value());
        tile.label.setText(fact.label());
        GridLayout.LayoutParams params = (GridLayout.LayoutParams) tile.getRoot().getLayoutParams();
        params.width = 0;
        params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL, 1f);
        params.rowSpec = GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL);
        binding.facts.addView(tile.getRoot(), params);
    }

    @DrawableRes
    private static int icon(GameFormat.FactKind kind) {
        return switch (kind) {
            case PLAYERS -> R.drawable.ic_group;
            case DURATION -> R.drawable.ic_time;
            case AGE -> R.drawable.ic_cake;
            case COMPLEXITY -> R.drawable.ic_level;
        };
    }

    private void showLabels(List<Label> labels) {
        binding.labels.removeAllViews();
        binding.shelf.setVisibility(View.GONE);
        for (Label label : labels) {
            if (label.kind == Label.Kind.SHELF) {
                binding.shelf.setText(getString(R.string.stands_in, label.name));
                binding.shelf.setVisibility(View.VISIBLE);
                binding.shelf.setOnClickListener(v -> open(label));
                continue;
            }
            Chip chip = (Chip) getLayoutInflater().inflate(R.layout.chip_label, binding.labels, false);
            chip.setText(label.name);
            chip.setChipIconResource(LabelDialogs.icon(label.kind));
            chip.setOnClickListener(v -> open(label));
            binding.labels.addView(chip);
        }
        binding.labels.setVisibility(binding.labels.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    private void open(Label label) {
        NavHostFragment.findNavController(this).navigate(R.id.labelGamesFragment, CollectionFragment.args(label));
    }

    private void showLoan(@Nullable Loan loan) {
        if (loan != null) {
            LoanViews.showDetails(binding.loan, loan, getString(R.string.lent_to, loan.borrower), "");
            return;
        }
        binding.loan.title.setText(R.string.lend);
        binding.loan.summary.setText(R.string.lend_hint);
        binding.loan.summary.setTextColor(MaterialColors.getColor(binding.loan.summary,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        binding.loan.returned.setVisibility(View.GONE);
    }

    private void askLoan() {
        List<String> friends = viewModel.getFriends().getValue();
        LoanViews.askLoan(requireContext(), requireArguments().getString(GameViewModel.ARG_GAME_ID),
                viewModel.getLoan().getValue(), friends == null ? List.of() : friends, chosen -> {
                    viewModel.lend(chosen);
                    if (chosen.remindAt != null && !LoanReminders.mayNotify(requireContext())) {
                        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS);
                    }
                });
    }

    private void takeBack() {
        Loan returned = viewModel.getLoan().getValue();
        if (returned != null) {
            viewModel.takeBack(returned);
            Snackbar.make(binding.getRoot(), R.string.returned_done, Snackbar.LENGTH_LONG)
                    .setAction(R.string.undo, undo -> viewModel.lend(returned)).show();
        }
    }

    private void confirmDelete(Game game) {
        Loan loan = viewModel.getLoan().getValue();
        String message = getString(R.string.delete_final);
        if (loan != null) {
            message = getString(R.string.delete_lent, loan.borrower) + "\n\n" + message;
        }
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.delete_question, game.title))
                .setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete_forever, (d, which) -> viewModel.delete(game))
                .show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setTextColor(MaterialColors.getColor(binding.getRoot(), androidx.appcompat.R.attr.colorError));
    }

    /** Zeigt den Text in der App Google Übersetzer oder, falls sie fehlt, auf deren Seite im Browser. */
    private void translate(String description) {
        String text = description.substring(0, Math.min(description.length(), MAX_TRANSLATED));
        // Über einen Link öffnet sich die App zwar auch, übernimmt den Text aber nicht.
        Intent process = new Intent(Intent.ACTION_PROCESS_TEXT).putExtra(Intent.EXTRA_PROCESS_TEXT, text)
                .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true);
        Intent send = new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, text);
        for (Intent intent : List.of(process, send)) {
            try {
                startActivity(intent.setType("text/plain").setPackage(TRANSLATOR));
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                // Dann der nächste Weg.
            }
        }
        openPage("https://translate.google.com/?sl=en&tl=de&op=translate&text=" + Uri.encode(text));
    }

    private void openPage(String page) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(page)));
        } catch (ActivityNotFoundException e) {
            Snackbar.make(binding.getRoot(), R.string.no_browser, Snackbar.LENGTH_LONG).show();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
