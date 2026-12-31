package io.github.greenjoshi.spieleinfach.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.databinding.ItemCandidateBinding;
import io.github.greenjoshi.spieleinfach.domain.GameCandidate;

class CandidateAdapter extends RecyclerView.Adapter<CandidateAdapter.Holder> {
    private final Consumer<GameCandidate> onClick;
    private List<GameCandidate> items = List.of();

    CandidateAdapter(Consumer<GameCandidate> onClick) {
        this.onClick = onClick;
    }

    void submit(List<GameCandidate> candidates) {
        items = candidates;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemCandidateBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        GameCandidate candidate = items.get(position);
        holder.binding.name.setText(candidate.name());
        // Das Jahr ist das der ersten Ausgabe; ohne den Zusatz sähe ein neues Spiel veraltet aus.
        String editions = candidate.editions().isEmpty() ? null : holder.itemView.getContext()
                .getString(R.string.german_editions, candidate.editions().size());
        String details = Stream.of(candidate.year(), editions).filter(Objects::nonNull)
                .collect(Collectors.joining(" · "));
        holder.binding.year.setText(details);
        holder.binding.year.setVisibility(details.isEmpty() ? View.GONE : View.VISIBLE);
        Covers.load(holder.binding.cover, candidate.thumbnailUrl() != null ? candidate.thumbnailUrl()
                : candidate.coverUrl(), candidate.name());
        holder.itemView.setOnClickListener(v -> onClick.accept(candidate));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemCandidateBinding binding;

        Holder(ItemCandidateBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
