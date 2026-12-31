package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.FragmentCollectionBinding;
import io.github.greenjoshi.spieleinfach.domain.CollectionQuery;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.LabelWithCount;
import io.github.greenjoshi.spieleinfach.domain.OnceGroup;
import io.github.greenjoshi.spieleinfach.domain.PlayHistory;
import io.github.greenjoshi.spieleinfach.domain.SortField;

@AndroidEntryPoint
public class CollectionFragment extends Fragment {
    private static final int MIN_CARD_WIDTH_DP = 160;
    private static final String FILTER_SHEET = "filter";
    private static final String PICKER = "picker";
    private static final String ASSIGN_SHEET = "assign";

    private record Section(HeaderAdapter header, GameAdapter games) {
    }

    private final Map<PlayHistory.Status, Section> sections = new EnumMap<>(PlayHistory.Status.class);
    private FragmentCollectionBinding binding;
    private CollectionViewModel viewModel;
    /** Nach einer neuen Auswahl beginnt die Liste wieder oben. */
    @Nullable private CollectionQuery shownQuery;

    public CollectionFragment() {
        super(R.layout.fragment_collection);
    }

    static Bundle args(Label label) {
        return args(label.id, label.name);
    }

    static Bundle favoritesArgs(String title) {
        return args(CollectionViewModel.FAVORITES, title);
    }

    static Bundle givenAwayArgs(String title) {
        return args(CollectionViewModel.GIVEN_AWAY, title);
    }

    static Bundle incompleteArgs(String title) {
        return args(CollectionViewModel.INCOMPLETE, title);
    }

    static Bundle args(OnceGroup group) {
        return args(CollectionViewModel.ONCE_PREFIX + group.name(), group.label);
    }

    private static Bundle args(String id, String title) {
        Bundle args = new Bundle();
        args.putString(CollectionViewModel.ARG_LABEL_ID, id);
        args.putString("title", title);
        return args;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding = FragmentCollectionBinding.bind(view);
        viewModel = new ViewModelProvider(this).get(CollectionViewModel.class);
        shownQuery = viewModel.currentQuery();

        int columns = Math.max(2, getResources().getConfiguration().screenWidthDp / MIN_CARD_WIDTH_DP);
        setUpGames(columns);

        // Der Knopf macht beim Lesen Platz und kommt beim Zurückscrollen wieder.
        binding.games.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView list, int dx, int dy) {
                if (dy > 0) {
                    binding.add.shrink();
                } else if (dy < 0) {
                    binding.add.extend();
                }
            }
        });

        viewModel.getQuery().observe(getViewLifecycleOwner(), this::showQuery);
        viewModel.getLabels().observe(getViewLifecycleOwner(), labels -> {
            viewModel.dropDeletedTags(labels);
            showQuery(viewModel.currentQuery());
        });
        viewModel.getResult().observe(getViewLifecycleOwner(), this::showResult);
        viewModel.getFavorites().observe(getViewLifecycleOwner(),
                ids -> sections.values().forEach(section -> section.games().setFavorites(ids)));
        viewModel.getBorrowers().observe(getViewLifecycleOwner(),
                names -> sections.values().forEach(section -> section.games().setBorrowers(names)));
        viewModel.getHistory().observe(getViewLifecycleOwner(), history -> {
            sections.values().forEach(section -> section.games().setHistory(history));
            if (viewModel.isDividedByStatus() && viewModel.getResult().getValue() != null) {
                showGames(viewModel.getResult().getValue().games(), false);
            }
        });

        binding.search.addTextChangedListener(new SimpleTextWatcher(viewModel::setText));
        binding.sort.setOnClickListener(this::showSortMenu);
        binding.filter.setOnClickListener(v -> {
            if (getChildFragmentManager().findFragmentByTag(FILTER_SHEET) == null) {
                new FilterSheetFragment().show(getChildFragmentManager(), FILTER_SHEET);
            }
        });
        if (viewModel.hasLabelScope()) {
            setUpScope();
        } else if (viewModel.hasScope()) {
            // Automatische Listen lassen sich nicht von Hand füllen, umbenennen oder löschen.
            binding.add.setVisibility(View.GONE);
        } else {
            binding.add.setOnClickListener(v -> NavHostFragment.findNavController(this)
                    .navigate(R.id.addGameFragment));
        }
        setUpMarking();
    }

    /** Ein Abschnitt je Spielstand oder ein einziger ohne Überschrift. */
    private void setUpGames(int columns) {
        sections.clear();
        ConcatAdapter all = new ConcatAdapter(new ConcatAdapter.Config.Builder().setIsolateViewTypes(false).build());
        for (PlayHistory.Status status : viewModel.isDividedByStatus() ? PlayHistory.Status.values()
                : new PlayHistory.Status[]{PlayHistory.Status.OPEN}) {
            Section section = new Section(new HeaderAdapter(), new GameAdapter(viewModel.showsIncomplete(), 
                    this::clicked, game -> viewModel.toggleMark(game.id),
                    (game, favorite) -> viewModel.setFavorite(game.id, favorite)));
            sections.put(status, section);
            all.addAdapter(section.header());
            all.addAdapter(section.games());
        }
        GridLayoutManager grid = new GridLayoutManager(requireContext(), columns);
        grid.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return all.getItemViewType(position) == HeaderAdapter.VIEW_TYPE ? columns : 1;
            }
        });
        binding.games.setLayoutManager(grid);
        binding.games.setAdapter(all);
    }

    private void clicked(Game game) {
        if (viewModel.isMarking()) {
            viewModel.toggleMark(game.id);
        } else {
            NavHostFragment.findNavController(this).navigate(R.id.gameFragment, GameFragment.args(game, null));
        }
    }

    /** Beim Markieren ersetzt eine Leiste am unteren Rand den Knopf zum Hinzufügen. */
    private void setUpMarking() {
        boolean hasAdd = binding.add.getVisibility() == View.VISIBLE;
        OnBackPressedCallback back = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                viewModel.clearMarks();
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), back);
        viewModel.getMarked().observe(getViewLifecycleOwner(), marked -> {
            sections.values().forEach(section -> section.games().setMarked(marked));
            back.setEnabled(!marked.isEmpty());
            binding.marking.setVisibility(marked.isEmpty() ? View.GONE : View.VISIBLE);
            binding.markedCount.setText(getString(R.string.marked_count, marked.size()));
            binding.add.setVisibility(hasAdd && marked.isEmpty() ? View.VISIBLE : View.GONE);
            // Die Leiste ist höher als der Knopf; auch die letzte Reihe soll darüber erreichbar sein.
            binding.games.setPadding(binding.games.getPaddingLeft(), binding.games.getPaddingTop(),
                    binding.games.getPaddingRight(), getResources().getDimensionPixelSize(
                            marked.isEmpty() ? R.dimen.list_end : R.dimen.list_end_marking));
        });
        binding.markAll.setOnClickListener(v -> viewModel.markShown());
        binding.markNone.setOnClickListener(v -> viewModel.clearMarks());
        binding.assign.setOnClickListener(v -> {
            if (getChildFragmentManager().findFragmentByTag(ASSIGN_SHEET) == null) {
                viewModel.startAssigning();
                new AssignSheetFragment().show(getChildFragmentManager(), ASSIGN_SHEET);
            }
        });
        binding.deleteMarked.setOnClickListener(v -> {
            int count = viewModel.getMarked().getValue().size();
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(getResources().getQuantityString(R.plurals.delete_marked_question, count, count))
                    .setMessage(R.string.delete_marked_message)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.delete, (dialog, which) -> viewModel.deleteMarked())
                    .show();
        });
    }

    void showAssigned(int count) {
        if (count > 0) {
            Snackbar.make(binding.getRoot(), getResources().getQuantityString(R.plurals.games_changed, count, count),
                    Snackbar.LENGTH_SHORT).show();
        }
    }

    private void showGames(List<Game> games, boolean scrollToTop) {
        PlayHistory history = viewModel.getHistory().getValue();
        if (viewModel.isDividedByStatus() && history == null) {
            return; // Kommt gleich mit den gespielten Runden noch einmal.
        }
        sections.forEach((status, section) -> {
            List<Game> shown = !viewModel.isDividedByStatus() ? games : games.stream()
                    .filter(game -> history.status(game) == status).collect(Collectors.toList());
            section.header().setText(!viewModel.isDividedByStatus() || shown.isEmpty() ? ""
                    : status.label + " (" + shown.size() + ")");
            section.games().submitList(shown, () -> {
                if (scrollToTop && binding != null) {
                    binding.games.scrollToPosition(0);
                }
            });
        });
    }

    /** Eine Liste oder ein Tag: Titel, Umbenennen, Löschen und Spiele auswählen. */
    private void setUpScope() {
        MaterialToolbar toolbar = requireActivity().findViewById(R.id.toolbar);
        viewModel.getScope().observe(getViewLifecycleOwner(), label -> {
            if (label != null) {
                toolbar.setTitle(label.name);
            }
        });
        toolbar.addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
                inflater.inflate(R.menu.label, menu);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                if (item.getItemId() == R.id.rename) {
                    LabelDialogs.askName(requireContext(), R.string.rename, toolbar.getTitle().toString(),
                            CollectionFragment.this::rename);
                } else if (item.getItemId() == R.id.delete_label) {
                    confirmDelete(toolbar.getTitle());
                } else {
                    return false;
                }
                return true;
            }
        }, getViewLifecycleOwner());
        binding.add.setText(R.string.choose_games);
        binding.add.setOnClickListener(v -> {
            if (getChildFragmentManager().findFragmentByTag(PICKER) == null && viewModel.startPicking()) {
                new GamePickerFragment().show(getChildFragmentManager(), PICKER);
            }
        });
    }

    private void rename(String name) {
        viewModel.renameScope(name, renamed -> {
            if (!renamed && binding != null) {
                Snackbar.make(binding.getRoot(), R.string.name_taken, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void confirmDelete(CharSequence name) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.delete_question, name))
                .setMessage(R.string.delete_label_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    viewModel.deleteScope();
                    NavHostFragment.findNavController(this).popBackStack();
                })
                .show();
    }

    private void showResult(CollectionQuery.Result result) {
        CollectionQuery query = viewModel.currentQuery();
        boolean scrollToTop = !query.equals(shownQuery);
        shownQuery = query;
        showGames(result.games(), scrollToTop);
        boolean unfiltered = query.text().trim().isEmpty() && query.filterCount() == 0;
        binding.empty.setVisibility(result.games().isEmpty() ? View.VISIBLE : View.GONE);
        binding.empty.setText(!unfiltered ? R.string.nothing_found
                : viewModel.isFavorites() ? R.string.favorites_empty
                : viewModel.hasLabelScope() ? R.string.label_empty
                : viewModel.hasScope() ? R.string.nothing_here : R.string.collection_empty);
        int hidden = result.hiddenUnknown();
        int shown = result.games().size();
        String count = shown == result.total()
                ? getResources().getQuantityString(R.plurals.game_count, shown, shown)
                : getString(R.string.game_count_filtered, shown, result.total());
        binding.count.setVisibility(result.total() > 0 ? View.VISIBLE : View.GONE);
        binding.count.setText(hidden == 0 ? count : count + "\n"
                + getResources().getQuantityString(R.plurals.hidden_unknown, hidden, hidden));
    }

    private void showQuery(CollectionQuery query) {
        int count = query.filterCount();
        binding.sort.setText(query.sort().label);
        binding.sort.setContentDescription(getString(R.string.sort_by) + ": " + query.sort().label);
        binding.filter.setText(count == 0 ? getString(R.string.filter) : getString(R.string.filter_count, count));
        binding.activeFilters.removeAllViews();
        query.filters().forEach((field, value) -> field.options.stream()
                .filter(option -> option.value() == value).findFirst()
                .ifPresent(option -> addActiveFilter(option.activeLabel(), () -> viewModel.setFilter(field, null))));
        if (query.tags().contains(CollectionViewModel.NO_SHELF)) {
            addActiveFilter(getString(R.string.no_shelf),
                    () -> viewModel.setTagFilter(CollectionViewModel.NO_SHELF, false));
        }
        List<LabelWithCount> labels = viewModel.getLabels().getValue();
        if (labels != null) {
            labels.stream().map(entry -> entry.label).filter(label -> query.tags().contains(label.id))
                    .forEach(tag -> addActiveFilter(tag.name, () -> viewModel.setTagFilter(tag.id, false)));
        }
    }

    private void addActiveFilter(String text, Runnable onRemove) {
        Chip chip = (Chip) LayoutInflater.from(requireContext())
                .inflate(R.layout.chip_active_filter, binding.activeFilters, false);
        chip.setText(text);
        chip.setCloseIconContentDescription(getString(R.string.remove_filter));
        chip.setOnCloseIconClickListener(v -> onRemove.run());
        chip.setOnClickListener(v -> binding.filter.performClick());
        binding.activeFilters.addView(chip);
    }

    private void showSortMenu(View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        for (SortField field : SortField.values()) {
            menu.getMenu().add(1, field.ordinal(), field.ordinal(), field.label)
                    .setChecked(field == viewModel.currentQuery().sort());
        }
        menu.getMenu().setGroupCheckable(1, true, true);
        menu.setOnMenuItemClickListener(item -> {
            viewModel.setSort(SortField.values()[item.getItemId()]);
            return true;
        });
        menu.show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
