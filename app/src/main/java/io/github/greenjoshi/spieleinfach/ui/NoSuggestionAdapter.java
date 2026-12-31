package io.github.greenjoshi.spieleinfach.ui;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.function.Consumer;

import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.ItemNoSuggestionBinding;
import io.github.greenjoshi.spieleinfach.domain.Question;

/** Steht anstelle der Vorschläge, wenn nichts passt, und nennt die Angabe, an der es liegt. */
class NoSuggestionAdapter extends RecyclerView.Adapter<NoSuggestionAdapter.Holder> {
    private final Consumer<Question> onDrop;
    private final Runnable onDropCategories;
    private PlayViewModel.State state;

    NoSuggestionAdapter(Consumer<Question> onDrop, Runnable onDropCategories) {
        this.onDrop = onDrop;
        this.onDropCategories = onDropCategories;
    }

    void show(PlayViewModel.State changed) {
        int before = getItemCount();
        state = changed;
        int now = getItemCount();
        if (before == 1 && now == 1) {
            notifyItemChanged(0);
        } else if (now == 1) {
            notifyItemInserted(0);
        } else if (before == 1) {
            notifyItemRemoved(0);
        }
    }

    @Override
    public int getItemCount() {
        return state != null && state.suggestions().isEmpty() ? 1 : 0;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemNoSuggestionBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ViewGroup buttons = holder.binding.alternatives;
        holder.binding.text.setText(state.collectionEmpty() ? R.string.play_collection_empty
                : state.alternatives().isEmpty() && state.withoutCategories() == 0 ? R.string.no_suggestion : R.string.no_suggestion_drop_one);
        buttons.removeAllViews();
        state.alternatives().forEach((question, count) ->
                addButton(buttons, question.shortLabel, count, () -> onDrop.accept(question)));
        if (state.withoutCategories() > 0) {
            addButton(buttons, buttons.getContext().getString(R.string.categories), state.withoutCategories(),
                    onDropCategories);
        }
    }

    private static void addButton(ViewGroup buttons, String answer, int count, Runnable onClick) {
        MaterialButton button = (MaterialButton) LayoutInflater.from(buttons.getContext())
                .inflate(R.layout.button_alternative, buttons, false);
        button.setText(buttons.getContext().getString(R.string.without_answer, answer,
                buttons.getResources().getQuantityString(R.plurals.game_count, count, count)));
        button.setOnClickListener(v -> onClick.run());
        buttons.addView(button);
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemNoSuggestionBinding binding;

        Holder(ItemNoSuggestionBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
