package com.astroptis.bilitv.ui.live;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.LiveApi;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import java.util.ArrayList;
import java.util.List;

public final class LiveAdapter extends RecyclerView.Adapter<LiveAdapter.VH>
        implements com.astroptis.bilitv.ui.focus.ListFocus.CoverSource {
    public interface OnOpen { void open(LiveApi.Room room); }

    private final List<LiveApi.Room> data = new ArrayList<>();
    private OnOpen onOpen;

    public void setOnOpen(OnOpen l) { this.onOpen = l; }

    public void clear() {
        data.clear();
        notifyDataSetChanged();
    }

    public void append(List<LiveApi.Room> page) {
        int start = data.size();
        data.addAll(page);
        notifyItemRangeInserted(start, page.size());
    }

    public int count() { return data.size(); }

    @Override public String coverAt(int position) {
        if (position < 0 || position >= data.size()) return null;
        return data.get(position).cover;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        final VH h = new VH(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_live, parent, false));
        // 监听器只挂一次，避免滚动时反复分配对象
        h.itemView.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                v.setScaleX(hasFocus ? 1.04f : 1f);
                v.setScaleY(hasFocus ? 1.04f : 1f);
            }
        });
        h.itemView.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int pos = h.getAdapterPosition();
                if (onOpen != null && pos >= 0 && pos < data.size()) {
                    onOpen.open(data.get(pos));
                }
            }
        });
        return h;
    }

    @Override public void onBindViewHolder(@NonNull VH h, int position) {
        LiveApi.Room r = data.get(position);
        h.title.setText(r.title);
        h.uname.setText(r.uname);
        if (r.cover != null && !r.cover.isEmpty()) {
            h.cover.setVisibility(View.VISIBLE);
            Glide.with(h.cover).load(r.cover).centerCrop().dontAnimate()
                    .override(340, 150)
                    .diskCacheStrategy(DiskCacheStrategy.DATA).into(h.cover);
        } else {
            h.cover.setVisibility(View.GONE);
        }
        float s = h.itemView.hasFocus() ? 1.04f : 1f;
        h.itemView.setScaleX(s);
        h.itemView.setScaleY(s);
    }

    @Override public int getItemCount() { return data.size(); }

    static final class VH extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView uname;
        final ImageView cover;
        VH(View v) {
            super(v);
            title = v.findViewById(R.id.live_item_title);
            uname = v.findViewById(R.id.live_item_uname);
            cover = v.findViewById(R.id.live_item_cover);
        }
    }
}
