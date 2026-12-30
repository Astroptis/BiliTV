package com.astroptis.bilitv.api;

public final class FallbackChain {
    public enum Level { DASH, FNVAL1_MP4, HTML5_MP4, HTML5_480 }

    private static final Level[] ORDER = Level.values();
    private Level current = Level.DASH;
    private boolean exhausted;
    private boolean terminal;

    public synchronized Level current() { return current; }
    public synchronized boolean exhausted() { return exhausted; }
    public synchronized boolean isTerminal() { return terminal; }

    public synchronized void onSourceFailure() {
        int i = current.ordinal() + 1;
        if (i >= ORDER.length) exhausted = true;
        else current = ORDER[i];
    }

    public synchronized void forceLevel(Level level) {
        current = level;
        exhausted = false;
    }

    /**
     * 渲染/解码失败：**逐级**降，而不是直接跳到 480P。
     *
     * 老盒子硬解 1080P DASH 经常解不了（HEVC 或高 profile），但渐进式 MP4（AVC）
     * 往往还能放。所以顺序是 DASH → 渐进 MP4 → HTML5 MP4 → 480P MP4，
     * 只有全部失败才落到最低档。
     */
    public synchronized void onRendererFailure() {
        switch (current) {
            case DASH:
                current = Level.FNVAL1_MP4;
                break;
            case FNVAL1_MP4:
                current = Level.HTML5_MP4;
                break;
            default:
                current = Level.HTML5_480;
                terminal = true;
                break;
        }
    }

    public synchronized void onSuccess() { /* 冻结当前级别（语义标记） */ }
}
