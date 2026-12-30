package com.astroptis.bilitv.danmaku;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class DanmakuSettingsTest {
    static class Mem implements DanmakuSettings.Prefs {
        final Map<String, Object> m = new HashMap<>();
        @Override public boolean getBool(String k, boolean d) {
            return m.containsKey(k) ? (Boolean) m.get(k) : d;
        }
        @Override public void putBool(String k, boolean v) { m.put(k, v); }
        @Override public int getInt(String k, int d) {
            return m.containsKey(k) ? (Integer) m.get(k) : d;
        }
        @Override public void putInt(String k, int v) { m.put(k, v); }
        @Override public void putFloat(String k, float v) { m.put(k, v); }
        @Override public float getFloat(String k, float d) {
            return m.containsKey(k) ? (Float) m.get(k) : d;
        }
    }

    @Test
    public void defaultsAreConservative() {
        DanmakuSettings s = new DanmakuSettings(new Mem());
        assertTrue(s.enabled());
        assertEquals(100, s.maxCount());
        assertEquals(0.5f, s.areaRatio(), 0.001f);
    }

    @Test
    public void persistsChanges() {
        Mem mem = new Mem();
        DanmakuSettings s = new DanmakuSettings(mem);
        s.setEnabled(false);
        s.setMaxCount(50);
        s.setAreaRatio(0.25f);
        DanmakuSettings again = new DanmakuSettings(mem);
        assertFalse(again.enabled());
        assertEquals(50, again.maxCount());
        assertEquals(0.25f, again.areaRatio(), 0.001f);
    }

    /** 数量档位循环：100→50→200→300→不限制→100。 */
    @Test
    public void cyclesMaxCountThroughAllOptions() {
        DanmakuSettings s = new DanmakuSettings(new Mem());
        assertEquals(50, s.cycleMaxCount());
        assertEquals(200, s.cycleMaxCount());
        assertEquals(300, s.cycleMaxCount());
        assertEquals(0, s.cycleMaxCount());
        assertEquals(100, s.cycleMaxCount());
    }

    /** 区域档位循环：半屏→1/4→3/4→全屏→半屏。 */
    @Test
    public void cyclesAreaRatioThroughAllOptions() {
        DanmakuSettings s = new DanmakuSettings(new Mem());
        assertEquals(0.25f, s.cycleAreaRatio(), 0.001f);
        assertEquals(0.75f, s.cycleAreaRatio(), 0.001f);
        assertEquals(1.0f, s.cycleAreaRatio(), 0.001f);
        assertEquals(0.5f, s.cycleAreaRatio(), 0.001f);
    }

    @Test
    public void labelsAreReadable() {
        assertEquals("不限制", DanmakuSettings.maxLabel(0));
        assertEquals("100", DanmakuSettings.maxLabel(100));
        assertEquals("半屏", DanmakuSettings.areaLabel(0.5f));
        assertEquals("全屏", DanmakuSettings.areaLabel(1.0f));
    }
}
