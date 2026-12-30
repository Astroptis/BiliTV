package com.astroptis.bilitv.playback;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** 夜间超低音量的档位换算（纯静态逻辑，不依赖 Context）。 */
public class AudioGainNightTest {

    @Test public void nightFactorsAreDescending() {
        assertEquals(1.0f, AudioGain.nightFactor(0), 0.001f);    // 关闭
        assertEquals(0.25f, AudioGain.nightFactor(1), 0.001f);   // -12dB
        assertEquals(0.125f, AudioGain.nightFactor(2), 0.001f);  // -18dB
        assertEquals(0.063f, AudioGain.nightFactor(3), 0.001f);  // -24dB
        assertEquals(0.032f, AudioGain.nightFactor(4), 0.001f);  // -30dB
        assertEquals(0.016f, AudioGain.nightFactor(5), 0.001f);  // -36dB
    }

    @Test public void outOfRangeFallsBackToUnity() {
        assertEquals(1.0f, AudioGain.nightFactor(-1), 0.001f);
        assertEquals(1.0f, AudioGain.nightFactor(99), 0.001f);
    }

    @Test public void labelsAreReadable() {
        assertEquals("关闭", AudioGain.nightLabel(0));
        assertEquals("-12dB", AudioGain.nightLabel(1));
        assertEquals("-36dB", AudioGain.nightLabel(5));
        assertEquals("关闭", AudioGain.nightLabel(7));
    }

    /** 档位越多越小，且都在 0~1 之间（不能放大）。 */
    @Test public void everyLevelStaysWithinUnity() {
        for (int i = 0; i <= 5; i++) {
            float f = AudioGain.nightFactor(i);
            assertTrue("level " + i + " = " + f, f > 0f && f <= 1f);
        }
    }
}
