package com.astroptis.bilitv.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import org.junit.Test;
import static org.junit.Assert.*;

public class FeedApiParseTest {
    static String fixture(String name) throws Exception {
        try (InputStream in = FeedApiParseTest.class.getResourceAsStream("/fixtures/" + name)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), Charset.forName("UTF-8"));
        }
    }

    @Test
    public void parsesRealFeedItem() throws Exception {
        JsonObject root = JsonParser.parseString(fixture("feed_page1.json")).getAsJsonObject();
        JsonObject item = root.getAsJsonObject("data")
                .getAsJsonArray("item").get(0).getAsJsonObject();
        FeedCard c = FeedApi.parseItem(item);
        assertNotNull(c);
        assertTrue(c.bvid.startsWith("BV"));
        assertTrue(c.title.length() > 0);
        assertTrue(c.pic.startsWith("http"));
        assertTrue(c.cid > 0);
    }

    @Test
    public void skipsNonVideoItems() {
        JsonObject live = new JsonObject();
        live.addProperty("goto", "live");
        live.addProperty("bvid", "");
        assertNull(FeedApi.parseItem(live));
    }
}
