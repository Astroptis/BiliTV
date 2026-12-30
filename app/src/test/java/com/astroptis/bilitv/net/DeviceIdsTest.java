package com.astroptis.bilitv.net;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class DeviceIdsTest {
    private static final class MemStore implements DeviceIds.Store {
        String value;
        @Override public String get() { return value; }
        @Override public void put(String v) { value = v; }
    }

    @Test
    public void persistentStoreSurvivesSimulatedRestart() {
        MemStore store = new MemStore();
        DeviceIds.resetForTest();
        DeviceIds.init(store);
        String first = DeviceIds.buvid();
        assertEquals(first, store.value);

        DeviceIds.resetForTest();
        DeviceIds.init(store);
        assertEquals("同一存储重启后 buvid 不变", first, DeviceIds.buvid());

        DeviceIds.resetForTest();
        DeviceIds.init(new MemStore());
        assertNotEquals("不同存储生成不同 buvid", first, DeviceIds.buvid());
        DeviceIds.resetForTest();
    }

    @Test
    public void buvidFormat37UpperWithXyPrefix() {
        String b = DeviceIds.buvid();
        assertEquals(37, b.length());
        assertTrue(b, b.startsWith("XY"));
        assertTrue(b, b.matches("[A-Z0-9]+"));
        assertEquals("同一进程内稳定", b, DeviceIds.buvid());
    }

    @Test
    public void xorMidIsDeterministicAndDependsOnMid() {
        byte[] a1 = DeviceIds.xorMid(12345678L);
        byte[] a2 = DeviceIds.xorMid(12345678L);
        byte[] b = DeviceIds.xorMid(12345679L);
        assertArrayEquals(a1, a2);
        assertFalse(Arrays.equals(a1, b));
        assertEquals(String.valueOf(12345678L).length(), a1.length);
    }

    @Test
    public void uuidIsStandardForm() {
        assertTrue(DeviceIds.uuid().matches(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"));
    }
}
