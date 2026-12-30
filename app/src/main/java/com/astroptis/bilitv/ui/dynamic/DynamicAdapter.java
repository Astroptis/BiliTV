package com.astroptis.bilitv.ui.dynamic;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.DynamicApi;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import java.util.ArrayList;
import java.util.List;

public final class DynamicAdapter extends RecyclerView.Adapter<DynamicAdapter.VH>
        implements com.astroptis.bilitv.ui.focus.ListFocus.CoverSource {
    public interface OnOpen { void open(DynamicApi.Item item); }

    private final List<DynamicApi.Item> data = new ArrayList<>();
    private OnOpen onOpen;

    public void setOnOpen(OnOpen l) { this.onOpen = l; }

    public void clear() {
        data.clear();
        notifyDataSetChanged();
    }

    public void append(List<DynamicApi.Item> page) {
        int start = data.size();
        data.addAll(page);
        notifyItemRangeInserted(start, page.size());
    }

    public int count() { return data.size(); }

    @Override public String coverAt(int position) {
        if (position < 0 || position >= data.size()) return null;
        DynamicApi.Item it = data.get(position);
        String c = it.cover;
        if ((c == null || c.isEmpty()) && it.isLive()) c = it.liveCover;
        return c;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        final VH h = new VH(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_dynamic, parent, false));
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
        DynamicApi.Item it = data.get(position);
        h.author.setText(it.author == null ? "" : it.author);
        String text = it.text;
        if (text == null || text.isEmpty()) text = it.title;
        if (text == null || text.isEmpty()) text = it.liveTitle;
        h.text.setText(text == null ? "" : text);
        h.meta.setText(typeLabel(it));
        String cover = it.cover;
        if ((cover == null || cover.isEmpty()) && it.isLive()) cover = it.liveCover;
        if (cover != null && !cover.isEmpty()) {
            h.cover.setVisibility(View.VISIBLE);
            Glide.with(h.cover).load(cover).centerCrop().dontAnimate()
                    .diskCacheStrategy(DiskCacheStrategy.DATA).into(h.cover);
        } else {
            h.cover.setVisibility(View.GONE);
        }
    }

    private static String typeLabel(DynamicApi.Item it) {
        if (it.isLive()) return "● 直播中 · 进入直播 · "
                + (it.liveUname == null ? "" : it.liveUname);
        if (it.isVideo()) return "视频 · " + (it.title == null ? "" : it.title);
        return "文字动态";
    }

    @Override public int getItemCount() { return data.size(); }

    static final class VH extends RecyclerView.ViewHolder {
        final TextView author;
        final TextView text;
        final TextView meta;
        final ImageView cover;
        VH(View v) {
            super(v);
            author = v.findViewById(R.id.dyn_author);
            text = v.findViewById(R.id.dyn_text);
            meta = v.findViewById(R.id.dyn_meta);
            cover = v.findViewById(R.id.dyn_cover);
        }
    }
}
