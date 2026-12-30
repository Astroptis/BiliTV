package com.astroptis.bilitv.playback;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.audio.AudioProcessor;
import com.google.android.exoplayer2.audio.AudioProcessor.AudioFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * PCM16 音量处理器：支持固定增益与「自动响度平衡」。
 *
 * 背景：不同视频源的电平差异很大（有的录得响、有的很轻），B 站网页与官方客户端做过响度平衡，
 * 本地播放没有，于是表现为「有的视频声音大、有的小」。
 *
 * 自动平衡的做法：每积累约 0.5 秒采样算一次 RMS，和目标电平比较，
 * 只往上补（最多 2.5 倍）、不往下压，并用平滑避免忽大忽小。
 *
 * 注意：不能用 player.setVolume() 放大，ExoPlayer 会把它限制在 0~1。
 */
public final class GainAudioProcessor implements AudioProcessor {
    public static final int MODE_STANDARD = 0;
    public static final int MODE_AUTO = 1;
    public static final int MODE_BOOST = 2;
    public static final int MODE_STRONG = 3;

    /** 目标 RMS（约 -18 dBFS）。 */
    private static final double TARGET_RMS = 0.12;
    private static final float MAX_AUTO_GAIN = 2.5f;

    private volatile int mode = MODE_STANDARD;
    private int sampleRate;
    private int channelCount;
    private boolean active = true;
    private boolean inputEnded;

    private double accSq;
    private long accSamples;
    private float autoGain = 1f;

    private ByteBuffer workBuffer = EMPTY_BUFFER;
    private ByteBuffer outputBuffer = EMPTY_BUFFER;
    private byte[] temp = new byte[0];

    public void setMode(int mode) {
        this.mode = mode;
        if (mode != MODE_AUTO) autoGain = 1f;
    }

    public int mode() { return mode; }

    /** 当前生效的增益倍率（调试/日志用）。 */
    public float effectiveGain() {
        switch (mode) {
            case MODE_BOOST: return 1.5f;
            case MODE_STRONG: return 2.0f;
            case MODE_AUTO: return autoGain;
            default: return 1f;
        }
    }

    @Override public AudioFormat configure(AudioFormat inputFormat)
            throws UnhandledAudioFormatException {
        // 只处理 16bit PCM（AAC/MP3 解码后都是它），其它格式原样透传
        active = inputFormat.encoding == C.ENCODING_PCM_16BIT;
        sampleRate = inputFormat.sampleRate;
        channelCount = inputFormat.channelCount;
        accSq = 0;
        accSamples = 0;
        autoGain = 1f;
        return inputFormat;
    }

    @Override public boolean isActive() { return active; }

    @Override public void queueInput(ByteBuffer inputBuffer) {
        int size = inputBuffer.remaining();
        if (size <= 0) return;
        if (temp.length < size) temp = new byte[size];
        inputBuffer.get(temp, 0, size);

        int frames = size / 2;
        if (mode == MODE_AUTO) measure(size, frames);
        float g = effectiveGain();
        if (Math.abs(g - 1f) > 0.001f) scale(size, g);

        if (workBuffer.capacity() < size) {
            workBuffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
        }
        workBuffer.clear();
        workBuffer.put(temp, 0, size);
        workBuffer.flip();
        outputBuffer = workBuffer;
    }

    /** 累加平方和，每约 0.5 秒更新一次自动增益。 */
    private void measure(int size, int frames) {
        for (int i = 0; i + 1 < size; i += 2) {
            short sample = (short) ((temp[i] & 0xFF) | (temp[i + 1] << 8));
            accSq += (double) sample * sample;
        }
        accSamples += frames;
        int channels = Math.max(1, channelCount);
        int rate = sampleRate > 0 ? sampleRate : 44100;
        long window = (long) (rate * 0.5) * channels;
        if (accSamples < window) return;

        double rms = Math.sqrt(accSq / accSamples) / 32768.0;
        accSq = 0;
        accSamples = 0;
        if (rms < 1e-4) return;                       // 静音段落不动
        float target = (float) (TARGET_RMS / rms);
        if (target < 1f) target = 1f;                 // 已经够响就不压
        if (target > MAX_AUTO_GAIN) target = MAX_AUTO_GAIN;
        autoGain += (target - autoGain) * 0.5f;       // 平滑过渡
        if (Math.abs(autoGain - 1f) < 0.02f) autoGain = 1f;
    }

    private void scale(int size, float g) {
        for (int i = 0; i + 1 < size; i += 2) {
            short sample = (short) ((temp[i] & 0xFF) | (temp[i + 1] << 8));
            int scaled = (int) (sample * g);
            if (scaled > 32767) scaled = 32767;
            else if (scaled < -32768) scaled = -32768;
            temp[i] = (byte) (scaled & 0xFF);
            temp[i + 1] = (byte) ((scaled >> 8) & 0xFF);
        }
    }

    @Override public void queueEndOfStream() { inputEnded = true; }

    @Override public ByteBuffer getOutput() {
        ByteBuffer out = outputBuffer;
        outputBuffer = EMPTY_BUFFER;
        return out;
    }

    @Override public boolean isEnded() { return inputEnded && outputBuffer == EMPTY_BUFFER; }

    @Override public void flush() {
        outputBuffer = EMPTY_BUFFER;
        inputEnded = false;
        accSq = 0;
        accSamples = 0;
    }

    @Override public void reset() {
        flush();
        workBuffer = EMPTY_BUFFER;
        temp = new byte[0];
        autoGain = 1f;
    }
}
