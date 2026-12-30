package com.astroptis.bilitv.api;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 推荐流的「换一批」游标。
 *
 * 原实现每次进播放页都从 fresh_idx=1 请求，服务端返回的永远是同一批头部视频，
 * 与队列去重后看起来就像「老推看过的」。
 * 这里把 fresh_idx / brush 持久化，每次取流都往前推一格，轮转到上限后回到 1 并增加 brush。
 */
public final class FeedRotation {
    private static final String PREF = "feed_rotation";
    private static final String KEY_IDX = "fresh_idx";
    private static final String KEY_BRUSH = "brush";
    /** fresh_idx 上限：超过后回到 1，同时 brush+1（相当于在网页上多点几次「换一换」）。 */
    private static final int MAX_IDX = 30;

    private static SharedPreferences prefs;
    private static int freshIdx;
    private static int brush;

    public static synchronized void init(Context ctx) {
        if (ctx == null) return;
        prefs = ctx.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE);
        freshIdx = prefs.getInt(KEY_IDX, 0);
        brush = prefs.getInt(KEY_BRUSH, 0);
    }

    /** 取下一次的 fresh_idx（每次调用前进一格）。 */
    public static synchronized int nextFreshIdx() {
        freshIdx++;
        if (freshIdx > MAX_IDX) {
            freshIdx = 1;
            brush = (brush + 1) % 100;
            persist(KEY_BRUSH, brush);
        }
        persist(KEY_IDX, freshIdx);
        return freshIdx;
    }

    public static synchronized int brush() {
        return brush;
    }

    private static void persist(String key, int value) {
        if (prefs == null) return;
        prefs.edit().putInt(key, value).apply();
    }

    /** 仅供单测：清空状态。 */
    static synchronized void resetForTest() {
        prefs = null;
        freshIdx = 0;
        brush = 0;
    }

    private FeedRotation() {}
}
