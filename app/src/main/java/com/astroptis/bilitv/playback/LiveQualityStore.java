package com.astroptis.bilitv.playback;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 记住直播上次播放成功的清晰度。
 * 这台盒子的 AVC 解码器未必能吃 1080P High profile，失败一次降级后记住，
 * 下次进直播间直接用它，不用再等一次失败重试。
 */
public final class LiveQualityStore {
    private static final String PREF = "live_quality";
    private static final String KEY = "qn";
    /** 400=蓝光(1080P) 250=超清(720P) 150=高清(480P) 80=流畅(360P) */
    public static final int DEFAULT_QN = 400;

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static int qn(Context ctx) {
        int qn = prefs(ctx).getInt(KEY, DEFAULT_QN);
        return qn > 0 ? qn : DEFAULT_QN;
    }

    public static void setQn(Context ctx, int qn) {
        if (qn <= 0) return;
        prefs(ctx).edit().putInt(KEY, qn).apply();
    }

    /**
     * 只在「更低」时更新：设备解码能力是固定的，一旦确认 1080P 播不了，
     * 就固定用 720P，避免每次进直播间都先失败一次。
     */
    public static void lower(Context ctx, int qn) {
        if (qn <= 0) return;
        if (qn < qn(ctx)) setQn(ctx, qn);
    }

    private LiveQualityStore() {}
}
