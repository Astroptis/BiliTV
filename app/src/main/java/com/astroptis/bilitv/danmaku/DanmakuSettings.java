package com.astroptis.bilitv.danmaku;

import android.content.Context;
import android.content.SharedPreferences;

/** 弹幕设置：开关、数量上限、显示区域比例。 */
public final class DanmakuSettings {
    public interface Prefs {
        boolean getBool(String k, boolean d);
        void putBool(String k, boolean v);
        int getInt(String k, int d);
        void putInt(String k, int v);
        void putFloat(String k, float v);
        float getFloat(String k, float d);
    }

    private static final String KEY_ENABLED = "dm_enabled";
    private static final String KEY_MAX = "dm_max";
    private static final String KEY_AREA = "dm_area";

    /** 可选的弹幕数量上限（0 = 不限制）。 */
    public static final int[] MAX_OPTIONS = {100, 50, 200, 300, 0};
    /** 可选的显示区域（屏幕高度的比例）。 */
    public static final float[] AREA_OPTIONS = {0.5f, 0.25f, 0.75f, 1.0f};

    private final Prefs prefs;

    public DanmakuSettings(Prefs prefs) { this.prefs = prefs; }

    public static DanmakuSettings of(Context ctx) {
        final SharedPreferences sp =
                ctx.getSharedPreferences("danmaku", Context.MODE_PRIVATE);
        return new DanmakuSettings(new Prefs() {
            @Override public boolean getBool(String k, boolean d) { return sp.getBoolean(k, d); }
            @Override public void putBool(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }
            @Override public int getInt(String k, int d) { return sp.getInt(k, d); }
            @Override public void putInt(String k, int v) { sp.edit().putInt(k, v).apply(); }
            @Override public void putFloat(String k, float v) { sp.edit().putFloat(k, v).apply(); }
            @Override public float getFloat(String k, float d) { return sp.getFloat(k, d); }
        });
    }

    public boolean enabled() { return prefs.getBool(KEY_ENABLED, true); }
    public void setEnabled(boolean v) { prefs.putBool(KEY_ENABLED, v); }

    /** 0 表示不限制。 */
    public int maxCount() { return prefs.getInt(KEY_MAX, 100); }
    public void setMaxCount(int v) { prefs.putInt(KEY_MAX, v); }

    /** 切到下一个数量档位，返回新值。 */
    public int cycleMaxCount() {
        int cur = maxCount();
        int idx = 0;
        for (int i = 0; i < MAX_OPTIONS.length; i++) {
            if (MAX_OPTIONS[i] == cur) { idx = i; break; }
        }
        int next = MAX_OPTIONS[(idx + 1) % MAX_OPTIONS.length];
        setMaxCount(next);
        return next;
    }

    public static String maxLabel(int max) {
        return max <= 0 ? "不限制" : String.valueOf(max);
    }

    /** 0.25 ~ 1.0（占屏幕高度的比例）。 */
    public float areaRatio() { return prefs.getFloat(KEY_AREA, 0.5f); }
    public void setAreaRatio(float v) { prefs.putFloat(KEY_AREA, v); }

    /** 切到下一个显示区域档位，返回新值。 */
    public float cycleAreaRatio() {
        float cur = areaRatio();
        int idx = 0;
        for (int i = 0; i < AREA_OPTIONS.length; i++) {
            if (Math.abs(AREA_OPTIONS[i] - cur) < 0.01f) { idx = i; break; }
        }
        float next = AREA_OPTIONS[(idx + 1) % AREA_OPTIONS.length];
        setAreaRatio(next);
        return next;
    }

    public static String areaLabel(float a) {
        if (a <= 0.25f) return "1/4 屏";
        if (a <= 0.5f) return "半屏";
        if (a <= 0.75f) return "3/4 屏";
        return "全屏";
    }
}
