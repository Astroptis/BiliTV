package com.astroptis.bilitv.danmaku;

/** 弹幕样式小工具（纯逻辑，便于单测）。 */
public final class DanmakuStyle {
    /** B 站部分弹幕用 0 或纯黑表示白色，这里统一归一化。 */
    public static int normalizeColor(int color) {
        if (color == 0 || color == 0xFF000000) return 0xFFFFFFFF;
        return color | 0xFF000000;
    }

    public static boolean isFixedMode(int mode) {
        return mode == 4 || mode == 5;
    }

    private DanmakuStyle() {}
}
