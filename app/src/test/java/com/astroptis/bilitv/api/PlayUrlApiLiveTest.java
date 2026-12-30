package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.HeaderInterceptor;
import okhttp3.OkHttpClient;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlayUrlApiLiveTest {
    private static final String BV = "BV1GJ411x7h7";

    private OkHttpClient client() {
        return new OkHttpClient.Builder()
                .addInterceptor(new HeaderInterceptor())
                .build();
    }

    @Test
    public void resolvesCidAndDashStream() throws Exception {
        PlayUrlApi api = new PlayUrlApi(client());
        long cid = api.ensureCid(BV);
        System.out.println("[PROBE] cid=" + cid);
        assertTrue(cid > 0);
        StreamSource s = api.fetch(BV, cid, 80, FallbackChain.Level.DASH);
        System.out.println("[PROBE] dash kind=" + s.kind + " qn=" + s.qn
                + " video=" + s.videoUrl.substring(0, Math.min(80, s.videoUrl.length()))
                + " audio=" + (s.audioUrl == null ? "null" : "present"));
        assertEquals(StreamSource.Kind.DASH, s.kind);
        assertTrue(s.videoUrl.startsWith("http"));
    }

    @Test
    public void html5Mp4FallbackWorks() throws Exception {
        PlayUrlApi api = new PlayUrlApi(client());
        long cid = api.ensureCid(BV);
        StreamSource s = api.fetch(BV, cid, 32, FallbackChain.Level.HTML5_480);
        System.out.println("[PROBE] mp4 kind=" + s.kind + " qn=" + s.qn
                + " url=" + s.url.substring(0, Math.min(80, s.url.length())));
        assertEquals(StreamSource.Kind.PROGRESSIVE, s.kind);
        assertTrue(s.url.startsWith("http"));
    }
}
