package com.astroptis.bilitv.api;

import java.util.ArrayList;
import java.util.List;

/** 推荐流预取队列：线性前进/后退、余量翻页信号、流地址 100 分钟缓存。 */
public final class FeedQueue {
    private static final long STREAM_TTL_MS = 100 * 60 * 1000L;
    private static final int PREFETCH_THRESHOLD = 10;

    private final List<FeedCard> items = new ArrayList<>();
    private int position;

    public synchronized void reset() {
        items.clear();
        position = 0;
    }

    public synchronized void offerPage(List<FeedCard> page) {
        items.addAll(page);
    }

    /** 追加一页，跳过队列中已存在的 bvid（含本页内重复），保持原顺序。 */
    public synchronized void offerPageDedup(List<FeedCard> page) {
        if (page == null) return;
        for (FeedCard c : page) {
            if (c == null || c.bvid == null) continue;
            if (indexOf(c.bvid) >= 0) continue;
            items.add(c);
        }
    }

    public synchronized FeedCard current() {
        return items.isEmpty() ? null : items.get(position);
    }

    public synchronized boolean next() {
        if (position >= items.size() - 1) return false;
        position++;
        return true;
    }

    public synchronized boolean prev() {
        if (position <= 0) return false;
        position--;
        return true;
    }

    /** 仅供既有单测使用；首页分页已改为基于 RecyclerView 可见位置。 */
    public synchronized boolean needMore() {
        return items.size() - position <= PREFETCH_THRESHOLD;
    }

    public synchronized void cacheStream(FeedCard c, String url) {
        cacheStream(c, url, null);
    }

    public synchronized void cacheStream(FeedCard c, String url, String levelName) {
        c.streamUrl = url;
        c.streamLevel = levelName;
        c.streamCachedAt = System.currentTimeMillis();
    }

    public synchronized String cachedStream(FeedCard c) {
        return cachedStream(c, null);
    }

    public synchronized String cachedStream(FeedCard c, String expectedLevel) {
        if (c.streamUrl == null) return null;
        if (expectedLevel != null && !expectedLevel.equals(c.streamLevel)) return null;
        if (System.currentTimeMillis() - c.streamCachedAt > STREAM_TTL_MS) {
            clearStream(c);
            return null;
        }
        return c.streamUrl;
    }

    public synchronized void clearStream(FeedCard c) {
        c.streamUrl = null;
        c.streamLevel = null;
        c.streamCachedAt = 0;
    }

    public synchronized int size() { return items.size(); }
    public synchronized int position() { return position; }

    /** 定位到指定 bvid；找不到返回 false。 */
    public synchronized boolean seekTo(String bvid) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).bvid != null && items.get(i).bvid.equals(bvid)) {
                position = i;
                return true;
            }
        }
        return false;
    }

    /** 仅查询下标，不改变当前位置；找不到返回 -1。 */
    public synchronized int indexOf(String bvid) {
        if (bvid == null) return -1;
        for (int i = 0; i < items.size(); i++) {
            if (bvid.equals(items.get(i).bvid)) return i;
        }
        return -1;
    }

    public synchronized FeedCard peek(int offset) {
        int i = position + offset;
        return (i >= 0 && i < items.size()) ? items.get(i) : null;
    }
}
