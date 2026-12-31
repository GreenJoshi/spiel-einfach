package io.github.greenjoshi.spieleinfach.ui;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.ItemGameBinding;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.DetailField;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameFormat;
import io.github.greenjoshi.spieleinfach.domain.PlayHistory;

class GameAdapter extends ListAdapter<Game, GameAdapter.Holder> {
    private final boolean showsMissing;
    private final Consumer<Game> onClick;
    private final BiConsumer<Game, Boolean> onFavorite;
    private final Consumer<Game> onLongClick;
    private Set<String> favorites = Set.of();
    private Set<String> marked = Set.of();
    /** Wer hat welches Spiel, nach Spiel-ID. */
    private Map<String, String> borrowers = Map.of();
    private PlayHistory history = new PlayHistory(List.of(), List.of());

    GameAdapter(boolean showsMissing, Consumer<Game> onClick, Consumer<Game> onLongClick, BiConsumer<Game, Boolean> onFavorite) {
        super(new DiffUtil.ItemCallback<>() {
            @Override
            public boolean areItemsTheSame(@NonNull Game a, @NonNull Game b) {
                return a.id.equals(b.id);
            }

            @SuppressLint("DiffUtilEquals")
            @Override
            public boolean areContentsTheSame(@NonNull Game a, @NonNull Game b) {
                // Die Klickaktion reicht das ganze Spiel weiter, daher zählt jede Änderung.
                return a == b;
            }
        });
        this.showsMissing = showsMissing;
        this.onClick = onClick;
        this.onLongClick = onLongClick;
        this.onFavorite = onFavorite;
    }

    void setBorrowers(Map<String, String> changed) {
        if (!changed.equals(borrowers)) {
            borrowers = changed;
            notifyItemRangeChanged(0, getItemCount());
        }
    }

    void setFavorites(Set<String> changed) {
        if (!changed.equals(favorites)) {
            favorites = changed;
            // Mit Zusatzangabe tauscht die Liste nur den Inhalt aus, statt alle Kacheln überzublenden.
            notifyItemRangeChanged(0, getItemCount(), favorites);
        }
    }

    void setMarked(Set<String> changed) {
        if (!changed.equals(marked)) {
            marked = changed;
            notifyItemRangeChanged(0, getItemCount(), marked);
        }
    }

    void setHistory(PlayHistory changed) {
        history = changed;
        notifyItemRangeChanged(0, getItemCount(), history);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemGameBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Game game = getItem(position);
        String summary = GameFormat.summary(game);
        holder.binding.title.setText(game.title);
        showInfo(holder.binding.categories, Category.describe(game), "");
        holder.binding.summary.setContentDescription(summary);
        showInfo(holder.binding.players, GameFormat.players(game), "");
        showInfo(holder.binding.minutes, GameFormat.minutes(game), " Min.");
        holder.binding.summary.setVisibility(summary.isEmpty() ? View.GONE : View.VISIBLE);
        String borrower = borrowers.get(game.id);
        holder.binding.lent.setVisibility(borrower == null ? View.GONE : View.VISIBLE);
        holder.binding.lent.setText(borrower == null ? null
                : holder.itemView.getContext().getString(R.string.lent_badge, borrower));
        PlayHistory.Status status = history.status(game);
        boolean allKnow = status == PlayHistory.Status.ALL;
        holder.binding.playedByAll.setVisibility(allKnow ? View.VISIBLE : View.GONE);
        holder.binding.cover.setAlpha(allKnow ? Covers.KNOWN_ALPHA : 1f);
        showInfo(holder.binding.played, status == PlayHistory.Status.PARTLY ? history.describe(game) : "", "");
        String missing = showsMissing ? DetailField.describeMissing(game) : "";
        holder.binding.missing.setVisibility(missing.isEmpty() ? View.GONE : View.VISIBLE);
        holder.binding.missing.setText(holder.itemView.getContext().getString(R.string.missing, missing));
        boolean favorite = favorites.contains(game.id);
        ImageButton star = holder.binding.favorite;
        star.setSelected(favorite);
        star.setContentDescription(star.getContext().getString(
                favorite ? R.string.remove_favorite : R.string.add_favorite, game.title));
        star.setOnClickListener(v -> onFavorite.accept(game, !favorite));
        star.setVisibility(marked.isEmpty() ? View.VISIBLE : View.GONE);
        MaterialCardView card = holder.binding.getRoot();
        boolean isMarked = marked.contains(game.id);
        card.setCheckable(!marked.isEmpty());
        card.setChecked(isMarked);
        card.setStrokeWidth(isMarked ? card.getResources().getDimensionPixelSize(R.dimen.marked_stroke) : 0);
        Covers.load(holder.binding.cover, game.coverUrl, game.id);
        holder.itemView.setOnClickListener(v -> onClick.accept(game));
        holder.itemView.setOnLongClickListener(v -> {
            onLongClick.accept(game);
            return true;
        });
    }

    private static void showInfo(TextView view, String value, String unit) {
        view.setVisibility(value.isEmpty() ? View.GONE : View.VISIBLE);
        view.setText(value + unit);
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemGameBinding binding;

        Holder(ItemGameBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
