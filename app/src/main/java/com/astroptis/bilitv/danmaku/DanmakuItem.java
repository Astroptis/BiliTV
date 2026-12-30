package com.astroptis.bilitv.danmaku;

public final class DanmakuItem {
    public final long timeMs;
    public final int mode;
    public final int color;
    public final String text;

    public DanmakuItem(long timeMs, int mode, int color, String text) {
        this.timeMs = timeMs;
        this.mode = mode;
        this.color = color;
        this.text = text;
    }
}
