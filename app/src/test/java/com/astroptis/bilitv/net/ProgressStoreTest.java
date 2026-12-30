package com.astroptis.bilitv.net;

import org.junit.Test;
import static org.junit.Assert.*;

public class ProgressStoreTest {
    private ProgressStore store() {
        return new ProgressStore(new MemoryPrefs());
    }

    static class MemoryPrefs implements ProgressStore.Prefs {
        final java.util.Map<String, String> map = new java.util.HashMap<>();
        @Override public void put(String k, String v) { map.put(k, v); }
        @Override public String get(String k, String d) {
            return map.containsKey(k) ? map.get(k) : d;
        }
        @Override public void remove(String k) { map.remove(k); }
    }

    @Test
    public void savesAndRestoresPosition() {
        ProgressStore s = store();
        assertEquals(0, s.restore("BV1x", null));
        s.save("BV1x", 45000);
        assertEquals(45000, s.restore("BV1x", null));
    }

    @Test
    public void clearsOnEnd() {
        ProgressStore s = store();
        s.save("BV1x", 45000);
        s.clear("BV1x");
        assertEquals(0, s.restore("BV1x", null));
    }

    @Test
    public void ignoresGarbageAndNegative() {
        ProgressStore s = store();
        s.save("BV1x", -1);
        assertEquals(0, s.restore("BV1x", null));
        s.clear("BV1x");
        assertEquals(0, s.restore("BV1x", null));
    }
}
