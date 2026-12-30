package com.astroptis.bilitv.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import org.junit.Before;
import org.junit.Test;

public class FeedRotationTest {
    @Before public void setUp() { FeedRotation.resetForTest(); }

    @Test public void freshIdxIncrements() {
        assertEquals(1, FeedRotation.nextFreshIdx());
        assertEquals(2, FeedRotation.nextFreshIdx());
        assertEquals(3, FeedRotation.nextFreshIdx());
        assertEquals(0, FeedRotation.brush());
    }

    @Test public void freshIdxWrapsAndBumpsBrush() {
        for (int i = 0; i < 30; i++) FeedRotation.nextFreshIdx();
        assertEquals(1, FeedRotation.nextFreshIdx());
        assertEquals(1, FeedRotation.brush());
    }

    @Test public void seenVideosSkipsMarkedOnes() {
        SeenVideos.resetForTest();
        assertFalse(SeenVideos.skip("BV1xx"));
        SeenVideos.mark("BV1xx");
        assertTrue(SeenVideos.seen("BV1xx"));
        assertTrue(SeenVideos.skip("BV1xx"));
        assertFalse(SeenVideos.skip("BV1yy"));
    }

    @Test public void markAllMarksEveryCard() {
        SeenVideos.resetForTest();
        FeedCard a = new FeedCard();
        a.bvid = "BV1aa";
        FeedCard b = new FeedCard();
        b.bvid = "BV1bb";
        SeenVideos.markAll(Arrays.asList(a, b));
        assertTrue(SeenVideos.skip("BV1aa"));
        assertTrue(SeenVideos.skip("BV1bb"));
    }

    @Test public void watchedLocallyIsFalseWithoutProgress() {
        SeenVideos.resetForTest();
        assertFalse(SeenVideos.watchedLocally("BV1zz"));
        assertFalse(SeenVideos.skip("BV1zz"));
    }
}
