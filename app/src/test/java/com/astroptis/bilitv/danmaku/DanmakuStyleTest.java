package com.astroptis.bilitv.danmaku;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** 弹幕颜色归一化与模式判断（渲染样式相关的纯逻辑）。 */
public class DanmakuStyleTest {

    @Test public void keepsExplicitColor() {
        assertEquals(0xFFFF0000, DanmakuStyle.normalizeColor(0xFF0000));
        assertEquals(0xFF3366FF, DanmakuStyle.normalizeColor(0x3366FF));
    }

    /** B 站部分弹幕用 0 / 纯黑表示白色。 */
    @Test public void zeroAndBlackBecomeWhite() {
        assertEquals(0xFFFFFFFF, DanmakuStyle.normalizeColor(0));
        assertEquals(0xFFFFFFFF, DanmakuStyle.normalizeColor(0xFF000000));
    }

    @Test public void fixedModes() {
        assertFalse(DanmakuStyle.isFixedMode(1));
        assertFalse(DanmakuStyle.isFixedMode(2));
        assertFalse(DanmakuStyle.isFixedMode(3));
        assertTrue(DanmakuStyle.isFixedMode(4));
        assertTrue(DanmakuStyle.isFixedMode(5));
    }
}
