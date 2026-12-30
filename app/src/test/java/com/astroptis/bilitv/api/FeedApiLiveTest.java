package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.HeaderInterceptor;
import java.util.List;
import okhttp3.OkHttpClient;
import org.junit.Test;
import static org.junit.Assert.*;

public class FeedApiLiveTest {
    @Test
    public void fetchesPage1WithRealBvids() throws Exception {
        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(new HeaderInterceptor())
                .build();
        List<FeedCard> cards = new FeedApi(client).fetchPage(1);
        System.out.println("[PROBE] feed size=" + cards.size());
        for (int i = 0; i < Math.min(3, cards.size()); i++) {
            System.out.println("[PROBE] card[" + i + "] bvid=" + cards.get(i).bvid
                    + " cid=" + cards.get(i).cid + " title=" + cards.get(i).title);
        }
        assertFalse("推荐流非空", cards.isEmpty());
        assertTrue(cards.get(0).bvid.startsWith("BV"));
    }
}
