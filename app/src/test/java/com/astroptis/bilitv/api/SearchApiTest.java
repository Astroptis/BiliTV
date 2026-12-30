package com.astroptis.bilitv.api;

import org.junit.Test;
import static org.junit.Assert.*;

public class SearchApiTest {
    @Test public void stripsHtmlTags() {
        assertEquals("视频标题", SearchApi.stripTags("<em class=\"keyword\">视频</em>标题"));
        assertEquals("a&b", SearchApi.stripTags("a&amp;b"));
    }

    @Test public void normalizesProtocolRelativeUrl() {
        assertEquals("https://i0.hdslb.com/x.jpg",
                SearchApi.normalizeUrl("//i0.hdslb.com/x.jpg"));
        assertEquals("http://a/b.jpg", SearchApi.normalizeUrl("http://a/b.jpg"));
    }

    @Test public void parsesDurations() {
        assertEquals(754, SearchApi.parseDuration("12:34"));
        assertEquals(3723, SearchApi.parseDuration("1:02:03"));
        assertEquals(95, SearchApi.parseDuration("95"));
        assertEquals(0, SearchApi.parseDuration(""));
        assertEquals(0, SearchApi.parseDuration("bad"));
    }
}
