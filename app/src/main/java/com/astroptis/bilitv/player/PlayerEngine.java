package com.astroptis.bilitv.player;

import android.content.Context;
import android.view.SurfaceView;
import com.astroptis.bilitv.api.StreamSource;
import com.astroptis.bilitv.net.ErrorClassifier;
import com.google.android.exoplayer2.ExoPlaybackException;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.source.MediaSource;

public final class PlayerEngine {
    public interface Listener {
        void onReady();
        void onEnded();
        void onPlaybackError(ErrorClassifier.Kind kind, boolean renderer);
        /** 带「掉出直播窗口」标记的版本，直播页用它可以自动重试同一条流。 */
        default void onPlaybackError(ErrorClassifier.Kind kind, boolean renderer,
                                     boolean behindLiveWindow) {
            onPlaybackError(kind, renderer);
        }
        void onVideoSize(int width, int height);
    }

    private final Context appCtx;
    private final boolean liveMode;
    private final com.astroptis.bilitv.playback.GainAudioProcessor gainProcessor =
            new com.astroptis.bilitv.playback.GainAudioProcessor();
    private ExoPlayer player;
    private Listener listener;
    private boolean prepared;

    public PlayerEngine(Context app) { this(app, false); }

    /**
     * @param live 直播模式：分片短、窗口小，缓冲参数按直播调（点播沿用原参数）
     */
    public PlayerEngine(Context app, boolean live) {
        this.appCtx = app.getApplicationContext();
        this.liveMode = live;
    }

    public void setListener(Listener l) { this.listener = l; }

    public void attach(SurfaceView surface) {
        ensure().setVideoSurfaceView(surface);
    }

    public void prepare(StreamSource s) {
        ExoPlayer p = ensure();
        MediaSource ms = StreamPreparer.buildMediaSource(appCtx, s);
        p.setMediaSource(ms);
        p.prepare();
        p.setPlayWhenReady(true);
        prepared = true;
        applyGain();
    }

    public void prepareHls(String url) {
        ExoPlayer p = ensure();
        p.setMediaSource(StreamPreparer.buildHls(appCtx, url));
        p.prepare();
        p.setPlayWhenReady(true);
        prepared = true;
        applyGain();
    }

    /** 直播地址可能是 m3u8（HLS）或 flv（http_stream），按地址自动选择。 */
    public void prepareLive(String url) {
        if (url != null && url.contains(".flv")) {
            ExoPlayer p = ensure();
            p.setMediaSource(StreamPreparer.buildLiveFlv(appCtx, url));
            p.prepare();
            p.setPlayWhenReady(true);
            prepared = true;
            applyGain();
            return;
        }
        prepareHls(url);
    }

    /**
     * 渲染器工厂：插音频增益处理器 + 按设置选解码方式。
     * 解码方式只能在建 player 时生效，所以改完设置需要重新打开视频。
     */
    private com.google.android.exoplayer2.RenderersFactory buildRenderersFactory() {
        com.astroptis.bilitv.playback.GainRenderersFactory f =
                new com.astroptis.bilitv.playback.GainRenderersFactory(appCtx, gainProcessor);
        f.setMediaCodecSelector(com.astroptis.bilitv.playback.DecodeMode.selector(appCtx));
        // 硬解失败时自动换下一个解码器，而不是直接报错黑屏
        f.setEnableDecoderFallback(true);
        android.util.Log.i("BiliTV", "decode mode="
                + com.astroptis.bilitv.playback.DecodeMode.level(appCtx) + " ("
                + com.astroptis.bilitv.playback.DecodeMode.label(appCtx) + ")");
        return f;
    }

    /**
     * 应用音量设置：
     * - 夜间超低音量开启时，用 player 音量做衰减（0~1 范围内，最稳），并关掉增益补偿；
     * - 否则恢复 1.0，交给 GainAudioProcessor 做增强/自动平衡。
     */
    private int lastNightLevel = -1;
    public void applyGain() {
        int night = com.astroptis.bilitv.playback.AudioGain.nightLevel(appCtx);
        if (night > 0) {
            float vol = com.astroptis.bilitv.playback.AudioGain.nightFactor(night);
            if (player != null) player.setVolume(vol);
            gainProcessor.setMode(com.astroptis.bilitv.playback.GainAudioProcessor.MODE_STANDARD);
            if (night != lastNightLevel) {
                lastNightLevel = night;
                android.util.Log.i("BiliTV", "audio night mode level=" + night + " volume=" + vol);
            }
        } else {
            if (player != null) player.setVolume(1f);
            gainProcessor.setMode(com.astroptis.bilitv.playback.AudioGain.level(appCtx));
        }
    }

    public void stop() { prepared = false; if (player != null) player.stop(); }
    public void pause() { if (player != null) player.setPlayWhenReady(false); }
    public void resume() { if (player != null) player.setPlayWhenReady(true); }
    public void release() { prepared = false; if (player != null) { player.release(); player = null; } }
    public boolean isPrepared() { return prepared && player != null; }
    public boolean isPlaying() { return player != null && player.isPlaying(); }
    public long positionMs() { return player == null ? 0 : player.getCurrentPosition(); }
    /** 已缓冲位置（用于进度条显示缓冲段）。 */
    public long bufferedMs() { return player == null ? 0 : player.getBufferedPosition(); }
    public long durationMs() { return player == null ? 0 : player.getDuration(); }
    public void seekTo(long ms) { if (player != null) player.seekTo(ms); }

    /** 是否因为「直播分片窗口已经滚过去」而失败（重新准备同一条流即可恢复）。 */
    private static boolean isBehindLiveWindow(Throwable t) {
        Throwable cur = t;
        int guard = 0;
        while (cur != null && guard++ < 8) {
            if (cur instanceof com.google.android.exoplayer2.source.BehindLiveWindowException) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private ExoPlayer ensure() {
        if (player == null) {
            com.google.android.exoplayer2.DefaultLoadControl loadControl =
                    liveMode
                    // 直播：多缓一点、重新缓冲后等久一点，避免每秒反复 READY↔BUFFERING
                    ? new com.google.android.exoplayer2.DefaultLoadControl.Builder()
                            .setBufferDurationsMs(4000, 12000, 1500, 2500)
                            .build()
                    : new com.google.android.exoplayer2.DefaultLoadControl.Builder()
                            // 起播阈值调低：切换视频时更快出画面（原来要等 500ms 缓冲）
                            .setBufferDurationsMs(2500, 20000, 250, 500)
                            .build();
            player = new ExoPlayer.Builder(appCtx)
                    .setLoadControl(loadControl)
                    .setRenderersFactory(buildRenderersFactory())
                    .build();
            applyGain();
            player.addListener(new Player.Listener() {
                @Override public void onPlaybackStateChanged(int state) {
                    if (listener == null) return;
                    if (state == Player.STATE_READY) {
                        // 音频通道就绪后再应用一次增益，避免 prepare 时还没生效
                        applyGain();
                        listener.onReady();
                    }
                    if (state == Player.STATE_ENDED) listener.onEnded();
                }
                @Override public void onVideoSizeChanged(com.google.android.exoplayer2.video.VideoSize size) {
                    if (listener != null && size.width > 0 && size.height > 0) {
                        listener.onVideoSize(size.width, size.height);
                    }
                }
                @Override public void onPlayerError(PlaybackException error) {
                    if (listener == null) return;
                    boolean renderer = error instanceof ExoPlaybackException
                            && ((ExoPlaybackException) error).type
                                    == ExoPlaybackException.TYPE_RENDERER;
                    listener.onPlaybackError(
                            renderer ? ErrorClassifier.Kind.SERVER_ERROR
                                     : ErrorClassifier.Kind.NETWORK,
                            renderer,
                            isBehindLiveWindow(error));
                }
            });
        }
        return player;
    }
}
