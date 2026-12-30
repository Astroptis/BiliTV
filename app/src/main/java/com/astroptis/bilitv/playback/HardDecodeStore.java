package com.astroptis.bilitv.playback;

import android.content.Context;

/**
 * 硬解失败记录。
 *
 * 旧实现是**全局持久**开关：只要某个视频触发一次 renderer 错误，就把 `force_480_mp4`
 * 写进 SharedPreferences，之后**所有视频**都优先走 480P MP4，而且重启也不恢复
 * —— 表现就是「一次降级，后面全是 480P」。
 *
 * 现在改成**按视频、仅本次运行有效**：
 * - 只把失败过的那个 bvid 记进内存集合，切到别的视频仍然先试 1080P；
 * - 不写磁盘，重启后重新尝试（真解不了会再次自动降级，代价只有一次）；
 * - `clearAll` 顺便清掉历史遗留的持久化标记，让老用户立刻恢复高清。
 */
public final class HardDecodeStore {
    private static final String KEY_FORCE_480 = "force_480_mp4";

    private static final java.util.Set<String> FAILED =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /** 这个视频是否已经因为硬解失败而降级（只有失败过的那个视频返回 true）。 */
    public static boolean isForce480For(String bvid) {
        return bvid != null && !bvid.isEmpty() && FAILED.contains(bvid);
    }

    public static void markFailed(String bvid) {
        if (bvid != null && !bvid.isEmpty()) FAILED.add(bvid);
    }

    public static int failedCount() {
        return FAILED.size();
    }

    /** 清空内存记录 + 删除历史遗留的持久化降级标记。 */
    public static void clearAll(Context ctx) {
        FAILED.clear();
        if (ctx != null) {
            ctx.getApplicationContext().getSharedPreferences("hwd", Context.MODE_PRIVATE)
                    .edit().remove(KEY_FORCE_480).apply();
        }
    }

    /** @deprecated 全局降级已废弃，永远返回 false。请用 {@link #isForce480For(String)}。 */
    @Deprecated
    public static boolean isForce480(Context ctx) {
        return false;
    }

    /** @deprecated 不再持久化，调用无效果。 */
    @Deprecated
    public static void setForce480(Context ctx, boolean v) {
    }
}
