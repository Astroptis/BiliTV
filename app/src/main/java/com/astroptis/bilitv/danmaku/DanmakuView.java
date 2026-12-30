package com.astroptis.bilitv.danmaku;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/**
 * 轻量弹幕渲染：滚动 / 顶部 / 底部三种模式 + 颜色 + 轨道分配 + 数量上限 + 显示区域。
 * 由播放页每 ~50ms 调用 setTimeMs(播放进度)。
 *
 * 性能注意（老盒子容易掉帧）：
 * - 不用 LAYER_TYPE_SOFTWARE（软件层会让每帧绘制变慢几十倍）
 * - 每条弹幕的文本/宽度/颜色在生成时算好并缓存，绘制时不再做字符串拼接与 measureText
 * - 不在 onDraw 里做 parseColor 之类的解析
 */
public class DanmakuView extends View {
    private static final long SCROLL_MS = 8000L;
    private static final long FIXED_MS = 4000L;
    private static final long LANE_GAP_MS = 1200L;

    private static final int MODE_BOTTOM = 4;
    private static final int MODE_TOP = 5;

    /** 一条待显示的弹幕（已带样式）。 */
    public static final class Item {
        public final long timeMs;
        public final String text;
        /** 1~3 滚动、4 底部、5 顶部。 */
        public final int mode;
        public final int color;

        public Item(long timeMs, String text, int mode, int color) {
            this.timeMs = timeMs;
            this.text = text;
            this.mode = mode;
            this.color = DanmakuStyle.normalizeColor(color);
        }
    }

    private static final class Active {
        long startMs;
        int lane;
        int mode;
        int color;
        float width;
        String text;
        boolean fixed;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Item> items = new ArrayList<>();
    private final List<Active> active = new ArrayList<>();
    private DanmakuSettings settings;
    private int pointer;
    private long timeMs;
    private long lastTimeMs;
    private long[] laneFreeAt = new long[0];
    private long[] fixedTopFreeAt = new long[0];
    private long[] fixedBottomFreeAt = new long[0];

    public DanmakuView(Context c) { super(c); init(); }
    public DanmakuView(Context c, AttributeSet a) { super(c, a); init(); }
    public DanmakuView(Context c, AttributeSet a, int s) { super(c, a, s); init(); }

    private void init() {
        paint.setColor(Color.WHITE);
        paint.setTextSize(28f);
        paint.setFakeBoldText(true);
        paint.setStyle(Paint.Style.FILL);
        // 描边代替 shadowLayer：老设备上 shadow 每帧都要模糊一遍，很慢
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(4f);
        stroke.setColor(0xC0000000);
        stroke.setTextSize(28f);
        stroke.setFakeBoldText(true);
    }

    public void setSettings(DanmakuSettings s) {
        this.settings = s;
        invalidate();
    }

    public void setItems(List<Item> list) {
        items.clear();
        if (list != null) items.addAll(list);
        active.clear();
        pointer = 0;
        lastTimeMs = 0;
        timeMs = 0;
        java.util.Arrays.fill(laneFreeAt, 0L);
        java.util.Arrays.fill(fixedTopFreeAt, 0L);
        java.util.Arrays.fill(fixedBottomFreeAt, 0L);
        invalidate();
    }

    /** 立即上屏一条自己发送的弹幕（白色滚动）。 */
    public void addLocal(String text, long atMs) {
        items.add(new Item(atMs, text, 1, 0xFFFFFFFF));
        sortItems();
        invalidate();
    }

    /**
     * 直播弹幕：按服务端给的颜色上屏。
     * 直播是「来一条显示一条」，所以这里不做整表重排，直接追加。
     */
    public void addLive(String text, int color, long atMs) {
        items.add(new Item(atMs, text, 1, color));
        sortItems();
        invalidate();
    }

    /** 直播长时间运行后清掉过老的条目，避免 items 无限增长（会越来越卡）。 */
    public void trimOlderThan(long cutoffMs) {
        int remove = 0;
        while (remove < items.size() && items.get(remove).timeMs < cutoffMs) remove++;
        if (remove <= 0) return;
        items.subList(0, remove).clear();
        pointer = Math.max(0, pointer - remove);
    }

    private void sortItems() {
        java.util.Collections.sort(items, new java.util.Comparator<Item>() {
            @Override public int compare(Item a, Item b) {
                return Long.compare(a.timeMs, b.timeMs);
            }
        });
    }

    public void setTimeMs(long now) {
        if (settings != null && !settings.enabled()) {
            if (!active.isEmpty()) {
                active.clear();
                invalidate();
            }
            timeMs = now;
            lastTimeMs = now;
            return;
        }
        if (now < lastTimeMs - 1000) {
            // 用户拖动进度：重建当前时间附近的弹幕
            active.clear();
            pointer = 0;
            java.util.Arrays.fill(laneFreeAt, 0L);
            java.util.Arrays.fill(fixedTopFreeAt, 0L);
            java.util.Arrays.fill(fixedBottomFreeAt, 0L);
            while (pointer < items.size() && items.get(pointer).timeMs < now - SCROLL_MS) {
                pointer++;
            }
        }
        timeMs = now;
        lastTimeMs = now;

        int max = settings == null ? 100 : settings.maxCount();
        while (pointer < items.size() && items.get(pointer).timeMs <= now) {
            if (max <= 0 || active.size() < max) spawn(items.get(pointer), now);
            pointer++;
        }

        for (int i = active.size() - 1; i >= 0; i--) {
            Active a = active.get(i);
            long life = a.fixed ? FIXED_MS : SCROLL_MS;
            if (now - a.startMs > life) active.remove(i);
        }
        invalidate();
    }

    private void spawn(Item item, long now) {
        if (getWidth() == 0 || getHeight() == 0) return;
        Active a = new Active();
        a.startMs = item.timeMs;
        a.mode = item.mode;
        a.color = item.color;
        a.text = item.text;
        a.width = paint.measureText(item.text);
        a.fixed = DanmakuStyle.isFixedMode(a.mode);
        if (a.fixed) {
            if (!spawnFixed(a, now)) return;
        } else {
            a.lane = pickScrollLane(now);
            if (a.lane < 0) return;
            laneFreeAt[a.lane] = now + LANE_GAP_MS;
        }
        active.add(a);
    }

    /** 滚动弹幕：找一条已经空出来的轨道。 */
    private int pickScrollLane(long now) {
        int lanes = laneCount();
        if (lanes <= 0) return -1;
        ensureLanes(lanes);
        for (int i = 0; i < lanes; i++) {
            if (laneFreeAt[i] <= now) return i;
        }
        return -1;
    }

    /** 顶部/底部弹幕：各自占一行，避免覆盖。 */
    private boolean spawnFixed(Active a, long now) {
        int lanes = laneCount();
        if (lanes <= 0) return false;
        ensureLanes(lanes);
        boolean top = a.mode == MODE_TOP;
        long[] arr = top ? fixedTopFreeAt : fixedBottomFreeAt;
        if (arr.length != lanes) arr = new long[lanes];
        if (top) fixedTopFreeAt = arr; else fixedBottomFreeAt = arr;
        for (int i = 0; i < lanes; i++) {
            if (arr[i] <= now) {
                arr[i] = now + 800L;
                a.lane = i;
                return true;
            }
        }
        return false;
    }

    private int laneCount() {
        float ratio = settings == null ? 0.5f : settings.areaRatio();
        int laneHeight = (int) (paint.getTextSize() * 1.5f);
        if (laneHeight <= 0) return 0;
        int lanes = (int) (getHeight() * ratio / laneHeight);
        return Math.max(1, Math.min(lanes, 24));
    }

    private void ensureLanes(int lanes) {
        if (laneFreeAt.length != lanes) laneFreeAt = new long[lanes];
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (settings != null && !settings.enabled()) return;
        int w = getWidth();
        int h = getHeight();
        float laneHeight = paint.getTextSize() * 1.5f;
        for (int i = 0, n = active.size(); i < n; i++) {
            Active a = active.get(i);
            long elapsed = timeMs - a.startMs;
            if (elapsed < 0) continue;
            float y;
            float x;
            if (a.fixed) {
                x = (w - a.width) / 2f;
                if (a.mode == MODE_TOP) {
                    y = laneHeight * (a.lane + 1) - paint.getTextSize() * 0.3f;
                } else {
                    y = h - laneHeight * a.lane - paint.getTextSize() * 0.4f;
                }
            } else {
                float progress = (float) elapsed / SCROLL_MS;
                x = w - progress * (w + a.width);
                y = laneHeight * (a.lane + 1) - paint.getTextSize() * 0.3f;
            }
            paint.setColor(a.color);
            stroke.setColor(a.color == 0xFFFFFFFF ? 0xC0000000 : 0xFF000000);
            canvas.drawText(a.text, x, y, stroke);
            canvas.drawText(a.text, x, y, paint);
        }
    }

    public void clear() {
        active.clear();
        items.clear();
        pointer = 0;
        java.util.Arrays.fill(laneFreeAt, 0L);
        java.util.Arrays.fill(fixedTopFreeAt, 0L);
        java.util.Arrays.fill(fixedBottomFreeAt, 0L);
        invalidate();
    }
}
