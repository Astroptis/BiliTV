package com.astroptis.bilitv.playback;

import android.content.Context;
import com.google.android.exoplayer2.DefaultRenderersFactory;
import com.google.android.exoplayer2.audio.AudioProcessor;
import com.google.android.exoplayer2.audio.AudioSink;
import com.google.android.exoplayer2.audio.DefaultAudioSink;

/**
 * 把 {@link GainAudioProcessor} 插进音频输出链路。
 * ExoPlayer 没有公开的「直接塞处理器」入口，只能替换 RenderersFactory 的 AudioSink。
 */
public final class GainRenderersFactory extends DefaultRenderersFactory {
    private final GainAudioProcessor processor;

    public GainRenderersFactory(Context ctx, GainAudioProcessor processor) {
        super(ctx);
        this.processor = processor;
    }

    @Override protected AudioSink buildAudioSink(Context context, boolean enableFloatOutput,
                                                boolean enableAudioTrackPlaybackParams,
                                                boolean enableOffload) {
        return new DefaultAudioSink.Builder(context)
                .setAudioProcessors(new AudioProcessor[]{processor})
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setOffloadMode(DefaultAudioSink.OFFLOAD_MODE_DISABLED)
                .build();
    }
}
