package com.astroptis.bilitv.task;

import org.junit.Test;
import static org.junit.Assert.*;

public class HeartbeatTest {
    static class MemPrefs implements Heartbeat.DayPrefs {
        final java.util.Map<String, String> m = new java.util.HashMap<>();
        @Override public String get(String k, String d) {
            return m.containsKey(k) ? m.get(k) : d;
        }
        @Override public void put(String k, String v) { m.put(k, v); }
    }

    @Test
    public void beatsOncePerDay() {
        MemPrefs p = new MemPrefs();
        assertTrue(Heartbeat.shouldRun(p, "2026-10-25"));
        Heartbeat.markRun(p, "2026-10-25");
        assertFalse("同一天不重复", Heartbeat.shouldRun(p, "2026-10-25"));
        assertTrue("次日重新执行", Heartbeat.shouldRun(p, "2026-10-26"));
    }

    @Test
    public void missingValueRuns() {
        assertTrue(Heartbeat.shouldRun(new MemPrefs(), "2026-10-25"));
    }
}
