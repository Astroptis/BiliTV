package com.astroptis.bilitv.api;

import android.content.Context;
import com.astroptis.bilitv.net.ProgressStore;
import java.util.Collection;
import java.util.LinkedHashSet;

/**
 * 刷流时排除「已经出现过 / 已经看过」的视频。
 *
 * 服务端推荐会重复（同一批热门视频反复出现），只靠队列内去重不够：
 * 应用重启后队列清空，同样的视频又会被推上来。这里保留一份进程内已见集合，
 * 并把本地有播放进度的视频视为「看过的」直接排除。
 */
public final class SeenVideos {
    /** 记住最近多少条，防止长期占用内存。 */
    private static final int MAX = 800;
    /** 本地进度超过这个秒数就认为看过。 */
    private static final long WATCHED_MS = 60 * 1000L;

    private static final LinkedHashSet<String> SEEN = new LinkedHashSet<>();
    private static ProgressStore progress;

    public static void init(Context ctx) {
        if (ctx == null) return;
        progress = ProgressStore.of(ctx);
    }

    public static synchronized boolean seen(String bvid) {
        return bvid != null && SEEN.contains(bvid);
    }

    public static synchronized void mark(String bvid) {
        if (bvid == null || bvid.isEmpty()) return;
        SEEN.remove(bvid);          // 重新插入，保持「最近使用」顺序
        SEEN.add(bvid);
        while (SEEN.size() > MAX) {
            java.util.Iterator<String> it = SEEN.iterator();
            if (!it.hasNext()) break;
            it.next();
            it.remove();
        }
    }

    public static void markAll(Collection<FeedCard> cards) {
        if (cards == null) return;
        for (FeedCard c : cards) {
            if (c != null) mark(c.bvid);
        }
    }

    /** 本地有较多播放进度，视为看过。 */
    public static boolean watchedLocally(String bvid) {
        if (progress == null || bvid == null || bvid.isEmpty()) return false;
        return progress.restore(bvid, 0L) >= WATCHED_MS;
    }

    /** 该视频是否应该被跳过（已见过或看过）。 */
    public static boolean skip(String bvid) {
        return seen(bvid) || watchedLocally(bvid);
    }

    /** 仅供单测：清空状态。 */
    static synchronized void resetForTest() {
        SEEN.clear();
        progress = null;
    }

    private SeenVideos() {}
}
