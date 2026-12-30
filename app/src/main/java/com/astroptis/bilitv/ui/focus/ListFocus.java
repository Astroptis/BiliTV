package com.astroptis.bilitv.ui.focus;

import android.view.View;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * 电视端列表的焦点/位置恢复。
 * 从播放页、UP 主页、动态详情等页面返回时，把滚动位置和焦点放回原来那张卡片，
 * 而不是让焦点掉回左侧导航栏或无处可去。
 */
public final class ListFocus {
    private ListFocus() { }

    /**
     * 让列表容器本身不可聚焦：否则焦点会停在 RecyclerView 上，
     * 表现为“进页面后按 OK 没反应，要再按一次方向键才能选中卡片”。
     */
    public static void prepare(RecyclerView list) {
        if (list == null) return;
        list.setFocusable(false);
        // 电视端翻页类滚动：关掉条目增删动画、固定尺寸、加大视图缓存，
        // 否则每次追加/回收都会跑动画与重新测量，老盒子上滚动明显卡顿。
        list.setHasFixedSize(true);
        list.setItemAnimator(null);
        list.setItemViewCacheSize(8);
    }

    /** 提供封面地址的适配器（用于滚动预加载）。 */
    public interface CoverSource {
        int count();
        /** 返回该位置的封面 URL，没有返回 null。 */
        String coverAt(int position);
    }

    /** 已预取过的 URL，避免重复排队（上限 400 条）。 */
    private static final java.util.LinkedHashSet<String> PREFETCHED = new java.util.LinkedHashSet<>();
    /** 预取节流：连续滚动时不要每个 onScrolled 都批量解码。 */
    private static long lastPrefetchMs;

    /**
     * 挂上「滚动预加载封面」：在可见范围后面预取下一屏的封面，滚到那一屏时直接命中内存缓存。
     *
     * 之前一次预取「前 6 行 + 后 14 行」（20 张）且每次 onScrolled 都触发，
     * 老盒子上反而因为后台集中解码把当前屏卡住 —— 现在节流到 250ms 且只往后看 6 行。
     */
    public static void attachCoverPrefetch(final RecyclerView list, final CoverSource source) {
        if (list == null) return;
        float d = list.getResources().getDisplayMetrics().density;
        int w = Math.max(1, (int) (330 * d));
        int h = Math.max(1, Math.round(w * 9f / 16f));
        attachCoverPrefetch(list, source, w, h);
    }

    public static void attachCoverPrefetch(final RecyclerView list, final CoverSource source,
                                           final int widthPx, final int heightPx) {
        if (list == null || source == null) return;
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                long now = android.os.SystemClock.uptimeMillis();
                if (now - lastPrefetchMs < 250) return;
                lastPrefetchMs = now;
                prefetchCovers(rv, source, widthPx, heightPx);
            }
        });
        list.post(new Runnable() {
            @Override public void run() { prefetchCovers(list, source, widthPx, heightPx); }
        });
    }

    private static void prefetchCovers(RecyclerView list, CoverSource source,
                                       int widthPx, int heightPx) {
        RecyclerView.LayoutManager lm = list.getLayoutManager();
        if (lm == null || widthPx <= 0 || heightPx <= 0) return;
        int first;
        int last;
        if (lm instanceof GridLayoutManager) {
            first = ((GridLayoutManager) lm).findFirstVisibleItemPosition();
            last = ((GridLayoutManager) lm).findLastVisibleItemPosition();
        } else if (lm instanceof LinearLayoutManager) {
            first = ((LinearLayoutManager) lm).findFirstVisibleItemPosition();
            last = ((LinearLayoutManager) lm).findLastVisibleItemPosition();
        } else {
            return;
        }
        if (first == RecyclerView.NO_POSITION) return;
        android.content.Context ctx = list.getContext();
        if (ctx == null) return;
        int from = Math.max(0, first - 0);
        int to = Math.min(source.count() - 1, last + 6);
        int queued = 0;
        for (int i = from; i <= to; i++) {
            String url = source.coverAt(i);
            if (url == null || url.isEmpty()) continue;
            if (!PREFETCHED.add(url)) continue;
            while (PREFETCHED.size() > 400) {
                java.util.Iterator<String> it = PREFETCHED.iterator();
                if (!it.hasNext()) break;
                it.next();
                it.remove();
            }
            try {
                com.bumptech.glide.Glide.with(ctx).load(url)
                        .override(widthPx, heightPx)
                        .centerCrop()
                        .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.DATA)
                        .preload();
                queued++;
            } catch (Exception ignored) {
            }
        }
        if (queued > 0) {
            android.util.Log.i("BiliTV", "prefetch covers queued=" + queued
                    + " range=" + from + ".." + to + " cache=" + PREFETCHED.size());
        }
    }

    /** 当前屏幕第一项位置（无法取到时返回 0）。 */    public static int firstVisible(RecyclerView list) {
        if (list == null) return 0;
        RecyclerView.LayoutManager lm = list.getLayoutManager();
        int pos = RecyclerView.NO_POSITION;
        if (lm instanceof GridLayoutManager) {
            pos = ((GridLayoutManager) lm).findFirstVisibleItemPosition();
        } else if (lm instanceof LinearLayoutManager) {
            pos = ((LinearLayoutManager) lm).findFirstVisibleItemPosition();
        }
        return pos < 0 ? 0 : pos;
    }

    /**
     * 恢复滚动位置与焦点。
     *
     * @param navFocused 焦点当前在左侧导航栏时不要抢焦点（用户正在操作导航栏）
     */
    public static void restore(final RecyclerView list, final int pos, final int count,
                               final boolean navFocused) {
        if (list == null || count <= 0) return;
        final int target = (pos < 0 || pos >= count) ? 0 : pos;
        list.post(new Runnable() {
            @Override public void run() {
                RecyclerView.Adapter<?> a = list.getAdapter();
                if (a == null || a.getItemCount() == 0) return;
                list.scrollToPosition(target);
                if (navFocused) return;
                focusItem(list, target);
            }
        });
    }

    /**
     * 布局完成后再聚焦指定项，避免拿不到 ViewHolder。
     * 不聚焦 RecyclerView 自身：那样焦点会停在列表容器上，按 OK 没有任何反应。
     * 卡片还没布局出来时重试几次。
     */
    public static void focusItem(final RecyclerView list, final int pos) {
        focusItem(list, pos, 0);
    }

    private static void focusItem(final RecyclerView list, final int pos, final int attempt) {
        if (list == null) return;
        list.postDelayed(new Runnable() {
            @Override public void run() {
                if (list.getAdapter() == null) return;
                RecyclerView.ViewHolder vh = list.findViewHolderForAdapterPosition(pos);
                if (vh != null) {
                    View item = vh.itemView;
                    if (item.isShown() && item.isFocusable()) {
                        item.requestFocus();
                        return;
                    }
                }
                if (attempt < 4) focusItem(list, pos, attempt + 1);
            }
        }, attempt == 0 ? 0 : 150);
    }
}
