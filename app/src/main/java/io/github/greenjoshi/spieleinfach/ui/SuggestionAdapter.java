package io.github.greenjoshi.spieleinfach.ui;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Map;
import java.util.function.Consumer;

import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.ItemSuggestionBinding;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameFormat;
import io.github.greenjoshi.spieleinfach.domain.Recommender;

/** Vorschläge mit Begründung. */
class SuggestionAdapter extends ListAdapter<Recommender.Suggestion, SuggestionAdapter.Holder> {
    private static final float KNOWN_TEXT_ALPHA = 0.7f;
    private final boolean outlined;
    private final Consumer<Game> onClick;
    /** Name des Fachs je Spiel-ID. */
    private Map<String, String> shelves = Map.of();

    /** outlined = nur umrandet, damit auf einen Blick klar ist: passt nicht ganz. */
    SuggestionAdapter(boolean outlined, Consumer<Game> onClick) {
        super(new DiffUtil.ItemCallback<>() {
            @Override
            public boolean areItemsTheSame(@NonNull Recommender.Suggestion a, @NonNull Recommender.Suggestion b) {
                return a.game().id.equals(b.game().id);
            }

            @Override
            public boolean areContentsTheSame(@NonNull Recommender.Suggestion a, @NonNull Recommender.Suggestion b) {
                return a.equals(b);
            }
        });
        this.outlined = outlined;
        this.onClick = onClick;
    }

    void setShelves(Map<String, String> changed) {
        if (!changed.equals(shelves)) {
            shelves = changed;
            notifyItemRangeChanged(0, getItemCount(), shelves);
        }
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Holder holder = new Holder(ItemSuggestionBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        if (outlined) {
            holder.binding.getRoot().setCardBackgroundColor(Color.TRANSPARENT);
            holder.binding.getRoot().setStrokeWidth(
                    parent.getResources().getDimensionPixelSize(R.dimen.outline));
        }
        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Recommender.Suggestion suggestion = getItem(position);
        Game game = suggestion.game();
        ItemSuggestionBinding card = holder.binding;
        String categories = Category.describe(game);
        String reasons = String.join("\n", suggestion.reasons());
        card.title.setText(game.title);
        card.favorite.setVisibility(suggestion.favorite() ? View.VISIBLE : View.GONE);
        card.categories.setText(categories);
        card.categories.setVisibility(categories.isEmpty() ? View.GONE : View.VISIBLE);
        String shelf = shelves.get(game.id);
        card.shelf.setText(shelf == null ? null : card.shelf.getContext().getString(R.string.stands_in, shelf));
        card.shelf.setVisibility(shelf == null ? View.GONE : View.VISIBLE);
        card.reasons.setText(reasons.isEmpty() ? GameFormat.summary(game) : reasons);
        Covers.load(card.cover, game.coverUrl, game.id);
        // Der Text bleibt etwas kräftiger als das Bild, damit er lesbar ist.
        card.cover.setAlpha(suggestion.known() ? Covers.KNOWN_ALPHA : 1f);
        card.title.setAlpha(suggestion.known() ? KNOWN_TEXT_ALPHA : 1f);
        card.categories.setAlpha(suggestion.known() ? KNOWN_TEXT_ALPHA : 1f);
        card.getRoot().setOnClickListener(v -> onClick.accept(game));
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemSuggestionBinding binding;

        Holder(ItemSuggestionBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
