package com.astroptis.bilitv.ui.share;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.ImApi;
import java.util.ArrayList;
import java.util.List;

public final class FriendAdapter extends RecyclerView.Adapter<FriendAdapter.VH> {
    public interface OnPick { void pick(ImApi.Friend friend); }

    private final List<ImApi.Friend> data = new ArrayList<>();
    private OnPick onPick;

    public void setOnPick(OnPick l) { this.onPick = l; }

    public void submit(List<ImApi.Friend> page) {
        data.clear();
        data.addAll(page);
        notifyDataSetChanged();
    }

    public void append(List<ImApi.Friend> page) {
        int start = data.size();
        data.addAll(page);
        notifyItemRangeInserted(start, page.size());
    }

    public int count() { return data.size(); }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_friend, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull VH h, int position) {
        final ImApi.Friend f = data.get(position);
        h.name.setText(f.uname);
        h.itemView.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (onPick != null) onPick.pick(f);
            }
        });
    }

    @Override public int getItemCount() { return data.size(); }

    static final class VH extends RecyclerView.ViewHolder {
        final TextView name;
        VH(View v) {
            super(v);
            name = v.findViewById(R.id.friend_name);
        }
    }
}
