package com.astroptis.bilitv.api;

import org.junit.Test;
import static org.junit.Assert.*;

public class FeedQueueHolderTest {
    @Test
    public void claimNextFeedPageIsMonotonic() {
        FeedQueueHolder.setFeedPage(0);
        assertEquals(1, FeedQueueHolder.claimNextFeedPage());
        assertEquals(2, FeedQueueHolder.claimNextFeedPage());
        assertEquals(2, FeedQueueHolder.getFeedPage());

        FeedQueueHolder.setFeedPage(7);
        assertEquals(8, FeedQueueHolder.claimNextFeedPage());
    }
}
