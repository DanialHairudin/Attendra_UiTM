package com.attendra.uitm.map;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.attendra.uitm.R;

import java.util.ArrayList;
import java.util.List;

/** The list of place suggestions under the search box. */
// Based on: Android docs "Create dynamic lists with RecyclerView" (Adapter + ViewHolder) - https://developer.android.com/develop/ui/views/layout/recyclerview
public class PlaceSuggestionAdapter extends RecyclerView.Adapter<PlaceSuggestionAdapter.VH> {

    public interface OnPick { void onPick(PlaceResult place); }

    private final List<PlaceResult> items = new ArrayList<>();
    private final OnPick onPick;

    public PlaceSuggestionAdapter(OnPick onPick) { this.onPick = onPick; }

    /** Replaces the whole list (every search returns new results), so a full refresh is right. */
    @SuppressLint("NotifyDataSetChanged")
    public void submit(List<PlaceResult> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_place_suggestion, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        PlaceResult p = items.get(position);
        h.title.setText(p.title);
        h.subtitle.setText(p.subtitle);
        if (p.subtitle.isEmpty()) {
            h.subtitle.setVisibility(View.GONE);
        } else {
            h.subtitle.setVisibility(View.VISIBLE);
        }
        h.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onPick.onPick(p);
            }
        });
    }

    @Override public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        final TextView title, subtitle;
        VH(View v) {
            super(v);
            title = v.findViewById(R.id.tvPlaceTitle);
            subtitle = v.findViewById(R.id.tvPlaceSubtitle);
        }
    }
}
