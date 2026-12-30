package com.astroptis.bilitv.api;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class FeedQueueTest {
    private static FeedCard card(String bvid) {
        FeedCard c = new FeedCard();
        c.bvid = bvid;
        return c;
    }

    private static List<FeedCard> page(String... ids) {
        List<FeedCard> out = new ArrayList<>();
        for (String id : ids) out.add(card(id));
        return out;
    }

    @Test
    public void walksForwardAndBackward() {
        FeedQueue q = new FeedQueue();
        q.offerPage(page("a", "b", "c"));
        assertEquals("a", q.current().bvid);
        assertTrue(q.next());
        assertEquals("b", q.current().bvid);
        assertTrue(q.prev());
        assertEquals("a", q.current().bvid);
        assertFalse("到头不回绕", q.prev());
        assertEquals(0, q.position());
    }

    @Test
    public void signalsNeedMoreNearEnd() {
        FeedQueue q = new FeedQueue();
        q.offerPage(page("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11"));
        assertFalse(q.needMore());
        q.next();
        q.next();
        assertTrue("位置 2（剩 9 条 ≤10）触发", q.needMore());
    }

    @Test
    public void appendsPagesAndKeepsPosition() {
        FeedQueue q = new FeedQueue();
        q.offerPage(page("a", "b"));
        q.next();
        q.offerPage(page("c", "d"));
        assertEquals("b", q.current().bvid);
        assertEquals(4, q.size());
        assertTrue(q.next());
        assertEquals("c", q.current().bvid);
    }

    @Test
    public void seeksToBvidAndPeeksNeighbours() {
        FeedQueue q = new FeedQueue();
        q.offerPage(page("a", "b", "c"));
        assertTrue(q.seekTo("b"));
        assertEquals(1, q.position());
        assertEquals("a", q.peek(-1).bvid);
        assertEquals("c", q.peek(1).bvid);
        assertNull(q.peek(2));
        assertFalse(q.seekTo("zzz"));
    }

    @Test
    public void indexOfDoesNotMovePosition() {
        FeedQueue q = new FeedQueue();
        q.offerPage(page("a", "b", "c"));
        q.seekTo("b");
        assertEquals(2, q.indexOf("c"));
        assertEquals(1, q.position());
        assertEquals(-1, q.indexOf("zzz"));
        assertEquals(-1, q.indexOf(null));
    }

    @Test
    public void offerPageDedupSkipsExistingAndPreservesOrder() {
        FeedQueue q = new FeedQueue();
        q.offerPage(page("a", "b"));
        q.offerPageDedup(page("b", "c", "c", "d"));
        assertEquals(4, q.size());
        assertEquals(0, q.indexOf("a"));
        assertEquals(1, q.indexOf("b"));
        assertEquals(2, q.indexOf("c"));
        assertEquals(3, q.indexOf("d"));
    }

    @Test
    public void streamCacheReuseWithinWindow() {
        FeedQueue q = new FeedQueue();
        q.offerPage(page("a"));
        FeedCard a = q.current();
        q.cacheStream(a, "https://m4s-1", "DASH");
        assertEquals("https://m4s-1", q.cachedStream(a, "DASH"));
        q.cacheStream(a, "https://m4s-2", "DASH");
        assertEquals("https://m4s-2", q.cachedStream(a, "DASH"));
        a.streamCachedAt = System.currentTimeMillis() - 101 * 60 * 1000L;
        assertNull(q.cachedStream(a, "DASH"));
    }

    @Test
    public void streamCacheIsLevelAware() {
        FeedQueue q = new FeedQueue();
        q.offerPage(page("a"));
        FeedCard a = q.current();
        q.cacheStream(a, "https://dash", "DASH");
        assertEquals("https://dash", q.cachedStream(a, "DASH"));
        assertNull("回退级别不得复用旧级别缓存", q.cachedStream(a, "HTML5_480"));
        assertEquals("旧两参重载仍可读任意级别", "https://dash", q.cachedStream(a));
    }

    @Test
    public void clearingStreamForcesFreshFetch() {
        FeedQueue q = new FeedQueue();
        q.offerPage(page("a"));
        FeedCard a = q.current();
        q.cacheStream(a, "https://dash", "DASH");
        q.clearStream(a);
        assertNull(q.cachedStream(a, "DASH"));
        assertNull(a.streamUrl);
    }
}
