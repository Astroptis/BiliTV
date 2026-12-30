package com.astroptis.bilitv.ui.follow;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.FollowingApi;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import java.util.ArrayList;
import java.util.List;

public final class FollowingAdapter extends RecyclerView.Adapter<FollowingAdapter.VH> {
    public interface OnOpen { void open(FollowingApi.User user); }

    private final List<FollowingApi.User> data = new ArrayList<>();
    private OnOpen onOpen;

    public void setOnOpen(OnOpen l) { this.onOpen = l; }

    public void clear() {
        data.clear();
        notifyDataSetChanged();
    }

    public void append(List<FollowingApi.User> page) {
        int start = data.size();
        data.addAll(page);
        notifyItemRangeInserted(start, page.size());
    }

    public int count() { return data.size(); }

    public FollowingApi.User item(int position) {
        return (position >= 0 && position < data.size()) ? data.get(position) : null;
    }

    /**
     * 全局重排：正在直播的排前面，其余保持原有顺序（稳定）。
     *
     * 用 notifyItemMoved 而不是 notifyDataSetChanged：后者会让遥控器焦点跳回第一项，
     * 而翻到第二页时用户正停在列表中间，跳走会很难受。
     */
    public void sortLiveFirst() {
        java.util.List<FollowingApi.User> sorted = new ArrayList<>(data);
        java.util.Collections.sort(sorted, new java.util.Comparator<FollowingApi.User>() {
            @Override public int compare(FollowingApi.User a, FollowingApi.User b) {
                if (a.live == b.live) return 0;
                return a.live ? -1 : 1;
            }
        });
        for (int target = 0; target < sorted.size(); target++) {
            FollowingApi.User want = sorted.get(target);
            int from = identityIndexOf(want);
            if (from > target) {
                data.remove(from);
                data.add(target, want);
                notifyItemMoved(from, target);
            }
        }
    }

    /** 按对象引用找位置（同一个人可能重名，不能按 mid 之外的东西匹配）。 */
    private int identityIndexOf(FollowingApi.User want) {
        for (int i = 0; i < data.size(); i++) {
            if (data.get(i) == want) return i;
        }
        return -1;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        final VH h = new VH(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_follow, parent, false));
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
        FollowingApi.User u = data.get(position);
        h.name.setText(u.name);
        h.live.setText(u.live ? "● 直播中 · " + u.liveTitle : "未开播");
        if (u.face != null && !u.face.isEmpty()) {
            Glide.with(h.avatar).load(u.face).centerCrop().dontAnimate()
                    .diskCacheStrategy(DiskCacheStrategy.DATA).into(h.avatar);
        }
        float s = h.itemView.hasFocus() ? 1.04f : 1f;
        h.itemView.setScaleX(s);
        h.itemView.setScaleY(s);
    }

    @Override public int getItemCount() { return data.size(); }

    static final class VH extends RecyclerView.ViewHolder {
        final ImageView avatar;
        final TextView name;
        final TextView live;
        VH(View v) {
            super(v);
            avatar = v.findViewById(R.id.follow_avatar);
            name = v.findViewById(R.id.follow_name);
            live = v.findViewById(R.id.follow_live);
        }
    }
}
