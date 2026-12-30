package com.astroptis.bilitv.net.sign;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class WbiSignerTest {
    @Test
    public void tabHas64UniqueIndicesInRange() {
        int[] tab = WbiSigner.MIXIN_KEY_ENC_TAB;
        assertEquals(64, tab.length);
        boolean[] seen = new boolean[64];
        for (int n : tab) {
            assertTrue("range: " + n, n >= 0 && n < 64);
            assertFalse("dup: " + n, seen[n]);
            seen[n] = true;
        }
    }

    @Test
    public void officialMixinKeyVector() {
        assertEquals("ea1db124af3c7062474693fa704f4ff8",
                WbiSigner.getMixinKey(
                        "7cd084941338484aae1ad9425b84077c",
                        "4932caff0ff746eab6f01bf08b70ac45"));
    }

    @Test
    public void wRidVectorForDocExampleParams() {
        Map<String, String> params = new HashMap<>();
        params.put("foo", "1");
        params.put("bar", "2");
        params.put("baz", "3");
        Map<String, String> signed = WbiSigner.sign(params, "1702204169",
                "ea1db124af3c7062474693fa704f4ff8");
        assertEquals("1702204169", signed.get("wts"));
        assertEquals("e0ed91b768b58beb346ad3116de6ab68", signed.get("w_rid"));
        assertEquals(5, signed.size());
    }

    @Test
    public void filtersIllegalKeyChars() {
        Map<String, String> params = new HashMap<>();
        params.put("a!b", "x y");
        Map<String, String> signed = WbiSigner.sign(params, "1702204169",
                "ea1db124af3c7062474693fa704f4ff8");
        assertFalse(signed.containsKey("a!b"));
        assertTrue(signed.containsKey("ab"));
        assertEquals("x y", signed.get("ab"));
    }

    @Test
    public void deterministicForFixedWts() {
        Map<String, String> p1 = new HashMap<>();
        p1.put("a", "1");
        Map<String, String> p2 = new HashMap<>();
        p2.put("a", "1");
        assertEquals(
                WbiSigner.sign(p1, "1702204169", "k").get("w_rid"),
                WbiSigner.sign(p2, "1702204169", "k").get("w_rid"));
    }

    @Test
    public void percentEncodeUsesRfc3986() {
        assertEquals("x%20y", WbiSigner.percentEncode("x y"));
        assertEquals("a-b_c.d~e", WbiSigner.percentEncode("a-b_c.d~e"));
        assertEquals("%E4%B8%AD", WbiSigner.percentEncode("中"));
    }
}
