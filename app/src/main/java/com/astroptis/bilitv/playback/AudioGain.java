package com.astroptis.bilitv.playback;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 音量模式：标准 / 自动平衡 / 增强 / 强力。
 *
 * 不同视频的源音频电平差异很大（录制、混音不同），本应用没有做响度归一化，
 * 所以「有的视频声音大、有的小」。默认提供「自动平衡」：对偏轻的音频自动补偿，
 * 偏响的保持不动（详见 {@link GainAudioProcessor}）。
 */
public final class AudioGain {
    private static final String PREF = "audio_gain";
    private static final String KEY = "mode";
    private static final String KEY_NIGHT = "night";
    private static final String[] LABELS = {"标准", "自动平衡", "增强 +50%", "强力 +100%"};

    /** 夜间超低音量档位（线性增益，约每档 -6dB）。 */
    private static final float[] NIGHT_FACTORS = {
            1f,      // 关闭
            0.25f,   // -12dB
            0.125f,  // -18dB
            0.063f,  // -24dB
            0.032f,  // -30dB
            0.016f   // -36dB
    };
    private static final String[] NIGHT_LABELS = {
            "关闭", "-12dB", "-18dB", "-24dB", "-30dB", "-36dB"
    };

    public static int nightLevel(Context ctx) {
        int idx = prefs(ctx).getInt(KEY_NIGHT, 0);
        return (idx < 0 || idx >= NIGHT_FACTORS.length) ? 0 : idx;
    }

    public static boolean nightOn(Context ctx) { return nightLevel(ctx) > 0; }

    /** 夜间模式的线性音量（1.0 = 原始）。 */
    public static float nightFactor(int level) {
        if (level <= 0 || level >= NIGHT_FACTORS.length) return 1f;
        return NIGHT_FACTORS[level];
    }

    public static String nightLabel(int level) {
        if (level < 0 || level >= NIGHT_LABELS.length) return NIGHT_LABELS[0];
        return NIGHT_LABELS[level];
    }

    public static int cycleNight(Context ctx) {
        int next = (nightLevel(ctx) + 1) % NIGHT_FACTORS.length;
        prefs(ctx).edit().putInt(KEY_NIGHT, next).apply();
        return next;
    }

    public static void setNightLevel(Context ctx, int level) {
        if (level < 0 || level >= NIGHT_FACTORS.length) return;
        prefs(ctx).edit().putInt(KEY_NIGHT, level).apply();
    }

    public static int level(Context ctx) {
        // 默认「自动平衡」：直接解决有的视频声音偏小的问题
        int idx = prefs(ctx).getInt(KEY, 1);
        return (idx < 0 || idx >= LABELS.length) ? 1 : idx;
    }

    public static void setLevel(Context ctx, int idx) {
        if (idx < 0 || idx >= LABELS.length) return;
        prefs(ctx).edit().putInt(KEY, idx).apply();
    }

    /** 切到下一档，返回新档位。 */
    public static int cycle(Context ctx) {
        int next = (level(ctx) + 1) % LABELS.length;
        setLevel(ctx, next);
        return next;
    }

    public static String label(Context ctx) {
        return LABELS[level(ctx)];
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private AudioGain() {}
}
