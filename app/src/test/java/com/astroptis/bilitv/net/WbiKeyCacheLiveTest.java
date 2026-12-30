package com.astroptis.bilitv.net;

import org.junit.Test;
import static org.junit.Assert.*;

public class WbiKeyCacheLiveTest {
    @Test
    public void fetchesMixinKeyFromNav() {
        String key = WbiKeyCache.getMixinKeySync();
        System.out.println("[PROBE] mixin_key=" + key);
        assertEquals(32, key.length());
    }
}
