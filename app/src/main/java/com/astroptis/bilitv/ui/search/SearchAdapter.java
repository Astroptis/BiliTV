package com.astroptis.bilitv.ui.search;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.FeedCard;
import com.astroptis.bilitv.api.SearchApi;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 混合搜索结果：视频/番剧卡片 + UP 主卡片。 */
public final class SearchAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    public interface Listener {
        void onVideo(FeedCard card);
        void onMedia(SearchApi.Media media);
        void onUser(SearchApi.User user);
    }

    private static final int TYPE_CARD = 0;
    private static final int TYPE_USER = 1;

    private final List<Object> data = new ArrayList<>();
    private Listener listener;

    public void setListener(Listener l) { this.listener = l; }

    public void clear() {
        data.clear();
        notifyDataSetChanged();
    }

    public void append(List<?> page) {
        int start = data.size();
        data.addAll(page);
        notifyItemRangeInserted(start, page.size());
    }

    public int count() { return data.size(); }

    @Override public int getItemViewType(int position) {
        return data.get(position) instanceof SearchApi.User ? TYPE_USER : TYPE_CARD;
    }

    @NonNull @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        final RecyclerView.ViewHolder holder = viewType == TYPE_USER
                ? new UserVH(inf.inflate(R.layout.item_user, parent, false))
                : new CardVH(inf.inflate(R.layout.item_feed_card, parent, false));
        // 监听器只挂一次：滚动时反复 new 监听器会制造大量垃圾对象
        holder.itemView.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                v.setScaleX(hasFocus ? 1.04f : 1f);
                v.setScaleY(hasFocus ? 1.04f : 1f);
            }
        });
        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int pos = holder.getAdapterPosition();
                if (pos < 0 || pos >= data.size() || listener == null) return;
                Object o = data.get(pos);
                if (o instanceof SearchApi.User) listener.onUser((SearchApi.User) o);
                else if (o instanceof FeedCard) listener.onVideo((FeedCard) o);
                else if (o instanceof SearchApi.Media) listener.onMedia((SearchApi.Media) o);
            }
        });
        return holder;
    }

    @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object item = data.get(position);
        if (holder instanceof UserVH) {
            SearchApi.User u = (SearchApi.User) item;
            UserVH h = (UserVH) holder;
            h.name.setText(u.uname);
            h.sign.setText(u.sign + "  ·  投稿 " + u.videos);
            if (u.face != null && !u.face.isEmpty()) {
                Glide.with(h.avatar).load(u.face).centerCrop().dontAnimate()
                        .diskCacheStrategy(DiskCacheStrategy.DATA).into(h.avatar);
            }
            float s = h.itemView.hasFocus() ? 1.04f : 1f;
            h.itemView.setScaleX(s);
            h.itemView.setScaleY(s);
        } else {
            CardVH h = (CardVH) holder;
            String title;
            String cover;
            String meta;
            if (item instanceof FeedCard) {
                FeedCard c = (FeedCard) item;
                title = c.title;
                cover = c.pic;
                meta = (c.ownerName == null ? "" : c.ownerName)
                        + (c.duration > 0 ? String.format(Locale.US, "  ·  %d:%02d",
                        c.duration / 60, c.duration % 60) : "");
            } else {
                SearchApi.Media m = (SearchApi.Media) item;
                title = m.title;
                cover = m.cover;
                meta = m.typeName;
            }
            h.title.setText(title);
            h.meta.setText(meta);
            if (cover != null && !cover.isEmpty()) {
                Glide.with(h.cover).load(cover).centerCrop().dontAnimate()
                        .diskCacheStrategy(DiskCacheStrategy.DATA).into(h.cover);
            }
            float s = h.itemView.hasFocus() ? 1.04f : 1f;
            h.itemView.setScaleX(s);
            h.itemView.setScaleY(s);
        }
    }

    @Override public int getItemCount() { return data.size(); }

    static final class CardVH extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView title;
        final TextView meta;
        CardVH(View v) {
            super(v);
            cover = v.findViewById(R.id.card_cover);
            title = v.findViewById(R.id.card_title);
            meta = v.findViewById(R.id.card_meta);
        }
    }

    static final class UserVH extends RecyclerView.ViewHolder {
        final ImageView avatar;
        final TextView name;
        final TextView sign;
        UserVH(View v) {
            super(v);
            avatar = v.findViewById(R.id.user_avatar);
            name = v.findViewById(R.id.user_name);
            sign = v.findViewById(R.id.user_sign);
        }
    }
}
