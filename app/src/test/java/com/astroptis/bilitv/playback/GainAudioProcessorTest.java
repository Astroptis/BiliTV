package com.astroptis.bilitv.playback;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.audio.AudioProcessor.AudioFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Before;
import org.junit.Test;

public class GainAudioProcessorTest {
    private GainAudioProcessor processor;

    @Before public void setUp() throws Exception {
        processor = new GainAudioProcessor();
        processor.configure(new AudioFormat(48000, 2, C.ENCODING_PCM_16BIT));
    }

    private static ByteBuffer pcm(short[] samples) {
        ByteBuffer b = ByteBuffer.allocateDirect(samples.length * 2)
                .order(ByteOrder.nativeOrder());
        for (short s : samples) b.putShort(s);
        b.flip();
        return b;
    }

    private static short[] samplesOf(ByteBuffer out, int count) {
        short[] out2 = new short[count];
        ByteBuffer dup = out.duplicate().order(ByteOrder.nativeOrder());
        for (int i = 0; i < count && dup.remaining() >= 2; i++) out2[i] = dup.getShort();
        return out2;
    }

    /** 标准模式不改动数据。 */
    @Test public void standardModeIsPassthrough() {
        processor.setMode(GainAudioProcessor.MODE_STANDARD);
        short[] in = {1000, -1000, 500, -500};
        processor.queueInput(pcm(in));
        ByteBuffer out = processor.getOutput();
        short[] got = samplesOf(out, 4);
        assertEquals(1000, got[0]);
        assertEquals(-1000, got[1]);
        assertEquals(500, got[2]);
        assertEquals(-500, got[3]);
    }

    /** 强力模式放大 2 倍。 */
    @Test public void strongModeDoubles() {
        processor.setMode(GainAudioProcessor.MODE_STRONG);
        processor.queueInput(pcm(new short[]{1000, -1000}));
        short[] got = samplesOf(processor.getOutput(), 2);
        assertEquals(2000, got[0]);
        assertEquals(-2000, got[1]);
    }

    /** 放大不能溢出（要削顶而不是回绕）。 */
    @Test public void strongModeClips() {
        processor.setMode(GainAudioProcessor.MODE_STRONG);
        processor.queueInput(pcm(new short[]{30000, -30000}));
        short[] got = samplesOf(processor.getOutput(), 2);
        assertEquals(32767, got[0]);
        assertEquals(-32768, got[1]);
    }

    /** 自动平衡：安静的音频会被抬起来。 */
    @Test public void autoModeBoostsQuietAudio() {
        processor.setMode(GainAudioProcessor.MODE_AUTO);
        // 约 2 秒、幅度很小的信号
        int frames = 48000 * 2;
        ByteBuffer buf = ByteBuffer.allocateDirect(frames * 2).order(ByteOrder.nativeOrder());
        for (int i = 0; i < frames; i++) buf.putShort((short) 300);
        buf.flip();
        processor.queueInput(buf);
        processor.getOutput();
        assertTrue("quiet audio should be boosted, gain=" + processor.effectiveGain(),
                processor.effectiveGain() > 1.2f);
    }

    /** 自动平衡：已经很响的音频不额外放大。 */
    @Test public void autoModeLeavesLoudAudioAlone() {
        processor.setMode(GainAudioProcessor.MODE_AUTO);
        int frames = 48000 * 2;
        ByteBuffer buf = ByteBuffer.allocateDirect(frames * 2).order(ByteOrder.nativeOrder());
        for (int i = 0; i < frames; i++) buf.putShort((short) 12000);
        buf.flip();
        processor.queueInput(buf);
        processor.getOutput();
        assertEquals(1.0f, processor.effectiveGain(), 0.02f);
    }
}
