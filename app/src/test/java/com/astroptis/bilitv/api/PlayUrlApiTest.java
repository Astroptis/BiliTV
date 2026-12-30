package com.astroptis.bilitv.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlayUrlApiTest {
    @Test
    public void prefersAacAudioEvenWithLowerBandwidth() {
        JsonObject dash = JsonParser.parseString("{"
                + "\"audio\":["
                + "{\"id\":30280,\"bandwidth\":999,\"codecs\":\"ec-3\"},"
                + "{\"id\":30216,\"bandwidth\":100,\"codecs\":\"mp4a.40.2\"}"
                + "]}").getAsJsonObject();
        JsonObject picked = PlayUrlApi.pickTopAudio(dash);
        assertEquals(30216, picked.get("id").getAsInt());
    }

    @Test
    public void fallsBackToHighestBandwidthWithoutAac() {
        JsonObject dash = JsonParser.parseString("{"
                + "\"audio\":["
                + "{\"id\":1,\"bandwidth\":10,\"codecs\":\"ec-3\"},"
                + "{\"id\":2,\"bandwidth\":20,\"codecs\":\"opus\"}"
                + "]}").getAsJsonObject();
        JsonObject picked = PlayUrlApi.pickTopAudio(dash);
        assertEquals(2, picked.get("id").getAsInt());
    }
}
