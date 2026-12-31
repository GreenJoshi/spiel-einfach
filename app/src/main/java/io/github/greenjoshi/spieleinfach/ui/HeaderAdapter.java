package io.github.greenjoshi.spieleinfach.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import io.github.greenjoshi.spieleinfach.databinding.ItemHeaderBinding;

/** Eine Überschrift über einem Abschnitt der Spieleliste; verschwindet, wenn text leer ist. */
class HeaderAdapter extends RecyclerView.Adapter<HeaderAdapter.Holder> {
    static final int VIEW_TYPE = 1;
    private final String hint;
    private String text = "";

    HeaderAdapter() {
        this("");
    }

    /** hint steht klein unter der Überschrift. */
    HeaderAdapter(String hint) {
        this.hint = hint;
    }

    void setText(String changed) {
        if (changed.equals(text)) {
            return;
        }
        boolean wasShown = getItemCount() > 0;
        text = changed;
        if (!wasShown) {
            notifyItemInserted(0);
        } else if (text.isEmpty()) {
            notifyItemRemoved(0);
        } else {
            notifyItemChanged(0);
        }
    }

    @Override
    public int getItemCount() {
        return text.isEmpty() ? 0 : 1;
    }

    @Override
    public int getItemViewType(int position) {
        return VIEW_TYPE;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemHeaderBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.binding.title.setText(text);
        holder.binding.hint.setText(hint);
        holder.binding.hint.setVisibility(hint.isEmpty() ? View.GONE : View.VISIBLE);
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemHeaderBinding binding;

        Holder(ItemHeaderBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
