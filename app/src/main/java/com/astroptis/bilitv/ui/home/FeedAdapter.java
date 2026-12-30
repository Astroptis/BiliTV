package com.astroptis.bilitv.ui.home;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.FeedCard;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class FeedAdapter extends RecyclerView.Adapter<FeedAdapter.VH>
        implements com.astroptis.bilitv.ui.focus.ListFocus.CoverSource {
    public interface OnOpen { void open(FeedCard card); }

    public interface OnFocusCard { void onFocus(FeedCard card); }

    private final List<FeedCard> data = new ArrayList<>();
    private OnOpen onOpen;
    private OnFocusCard onFocusCard;
    /** 封面解码尺寸（按卡片大小解码，避免按原图解码拖慢滚动）。 */
    private int coverW;
    private int coverH;

    public int coverWidth() { return coverW; }
    public int coverHeight() { return coverH; }

    @Override public String coverAt(int position) {
        FeedCard c = item(position);
        return c == null ? null : c.pic;
    }

    public void setOnOpen(OnOpen l) { this.onOpen = l; }

    public void setOnFocusCard(OnFocusCard l) { this.onFocusCard = l; }

    public void clear() {
        data.clear();
        notifyDataSetChanged();
    }

    public void submit(List<FeedCard> page) {
        data.clear();
        data.addAll(page);
        notifyDataSetChanged();
    }

    public void append(List<FeedCard> page) {
        int start = data.size();
        data.addAll(page);
        notifyItemRangeInserted(start, page.size());
    }

    /** 取某个位置的卡片（越界返回 null）。 */
    public FeedCard item(int position) {
        return (position >= 0 && position < data.size()) ? data.get(position) : null;
    }

    /** 移除某个位置（用于「稍后再看」里删除条目）。 */
    public void removeAt(int position) {
        if (position < 0 || position >= data.size()) return;
        data.remove(position);
        notifyItemRemoved(position);
    }

    public int count() { return data.size(); }

    public List<FeedCard> snapshot() { return new ArrayList<>(data); }

    public FeedCard at(int pos) {
        return (pos >= 0 && pos < data.size()) ? data.get(pos) : null;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_feed_card, parent, false);
        if (coverW <= 0) {
            float d = parent.getContext().getResources().getDisplayMetrics().density;
            coverW = Math.max(1, (int) (330 * d));
            // 16:9，与 AspectImageView 的显示比例一致，centerCrop 不再纵向溢出
            coverH = Math.max(1, Math.round(coverW * 9f / 16f));
        }
        final VH h = new VH(v);
        // 监听器只在创建时挂一次：每次 bind 都 new 监听器会在滚动时产生大量垃圾对象，
        // 老盒子（Dalvik + 小内存）会因此频繁 GC，表现为上下滚动一卡一卡。
        v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View view, boolean hasFocus) {
                // 焦点缩放直接设置、不做动画：卡片多、遥控器连续按键时动画会明显掉帧
                view.setScaleX(hasFocus ? FOCUS_SCALE : 1f);
                view.setScaleY(hasFocus ? FOCUS_SCALE : 1f);
                if (hasFocus && onFocusCard != null) {
                    FeedCard c = cardAt(h);
                    if (c != null) onFocusCard.onFocus(c);
                }
            }
        });
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                FeedCard c = cardAt(h);
                if (c != null && onOpen != null) onOpen.open(c);
            }
        });
        return h;
    }

    private FeedCard cardAt(VH h) {
        int pos = h.getAdapterPosition();
        return (pos >= 0 && pos < data.size()) ? data.get(pos) : null;
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        FeedCard c = data.get(position);
        h.title.setText(c.title);
        h.meta.setText(formatMeta(c));
        // 时长做成封面右上角角标（B 方案），没有时长就隐藏
        if (c.duration > 0) {
            h.duration.setText(formatDuration(c.duration));
            h.duration.setVisibility(View.VISIBLE);
        } else {
            h.duration.setVisibility(View.GONE);
        }
        // dontAnimate：滚动时不要每张图都跑过渡动画；override 按卡片尺寸解码（不按原图解码）
        // 同一个控件已经加载过同一张封面就不再重新请求（回收复用时会重复解码，白耗 CPU）
        String pic = c.pic == null ? "" : c.pic;
        if (!pic.equals(h.cover.getTag())) {
            Glide.with(h.cover).load(pic).centerCrop().dontAnimate()
                    .override(coverW > 0 ? coverW : 330, coverH > 0 ? coverH : 186)
                    .diskCacheStrategy(DiskCacheStrategy.DATA)
                    .into(h.cover);
            h.cover.setTag(pic);
        }
        // 焦点状态在复用时可能残留，按当前是否有焦点恢复缩放
        float s = h.itemView.hasFocus() ? FOCUS_SCALE : 1f;
        h.itemView.setScaleX(s);
        h.itemView.setScaleY(s);
    }

    /** 卡片聚焦时的放大倍数（比之前的 1.04 略小，避免相邻卡片边缘互相压到）。 */
    static final float FOCUS_SCALE = 1.03f;

    /** 时长角标：mm:ss，超过 1 小时用 h:mm:ss。 */
    static String formatDuration(int seconds) {
        if (seconds <= 0) return "";
        if (seconds >= 3600) {
            return String.format(Locale.US, "%d:%02d:%02d",
                    seconds / 3600, (seconds % 3600) / 60, seconds % 60);
        }
        return String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60);
    }

    /** 次要信息：UP 主 · 播放量。 */
    static String formatMeta(FeedCard c) {
        String up = c.ownerName == null ? "" : c.ownerName;
        if (c.viewCount > 0) {
            return up + "  ·  " + formatCount(c.viewCount) + "播放";
        }
        return up;
    }

    /** 播放量缩写：1234 → 1234，12345 → 1.2万，123456789 → 1.2亿。 */
    static String formatCount(long n) {
        if (n < 10000) return String.valueOf(n);
        if (n < 100000000L) {
            double w = n / 10000.0;
            return String.format(Locale.US, w >= 100 ? "%.0f万" : "%.1f万", w);
        }
        double y = n / 100000000.0;
        return String.format(Locale.US, y >= 100 ? "%.0f亿" : "%.1f亿", y);
    }

    @Override public int getItemCount() { return data.size(); }

    static final class VH extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView title;
        final TextView meta;
        final TextView duration;
        VH(View v) {
            super(v);
            cover = v.findViewById(R.id.card_cover);
            title = v.findViewById(R.id.card_title);
            meta = v.findViewById(R.id.card_meta);
            duration = v.findViewById(R.id.card_duration);
        }
    }
}
