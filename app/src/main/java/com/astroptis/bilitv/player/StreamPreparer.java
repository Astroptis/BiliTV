package com.astroptis.bilitv.player;

import android.content.Context;
import android.net.Uri;
import com.astroptis.bilitv.api.StreamSource;
import com.astroptis.bilitv.net.HeaderInterceptor;
import com.google.android.exoplayer2.extractor.DefaultExtractorsFactory;
import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.source.MediaSource;
import com.google.android.exoplayer2.source.MergingMediaSource;
import com.google.android.exoplayer2.source.ProgressiveMediaSource;
import com.google.android.exoplayer2.source.hls.HlsMediaSource;
import com.google.android.exoplayer2.upstream.DefaultDataSource;
import com.google.android.exoplayer2.upstream.DefaultHttpDataSource;

public final class StreamPreparer {
    /** 部分 CDN（番剧/直播）会拒绝 BiliDroid UA，媒体下载统一使用浏览器 UA。 */
    private static final String MEDIA_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    public static boolean needsMerging(StreamSource s) {
        return s.kind == StreamSource.Kind.DASH;
    }

    public static boolean hasAudio(StreamSource s) {
        return s.audioUrl != null && !s.audioUrl.isEmpty();
    }

    public static MediaSource buildMediaSource(Context ctx, StreamSource s) {
        java.util.Map<String, String> headers = new java.util.HashMap<>();
        headers.put("Referer", s.referer == null || s.referer.isEmpty()
                ? "https://www.bilibili.com/" : s.referer);
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(MEDIA_UA)
                .setConnectTimeoutMs(8000).setAllowCrossProtocolRedirects(true)
                .setReadTimeoutMs(12000)
                .setDefaultRequestProperties(headers);
        DefaultDataSource.Factory ds = new DefaultDataSource.Factory(ctx, http);
        DefaultExtractorsFactory ef = new DefaultExtractorsFactory();

        if (!needsMerging(s)) {
            return new ProgressiveMediaSource.Factory(ds, ef)
                    .createMediaSource(MediaItem.fromUri(Uri.parse(s.url)));
        }
        MediaSource video = new ProgressiveMediaSource.Factory(ds, ef)
                .createMediaSource(MediaItem.fromUri(Uri.parse(s.videoUrl)));
        if (!hasAudio(s)) return video;
        MediaSource audio = new ProgressiveMediaSource.Factory(ds, ef)
                .createMediaSource(MediaItem.fromUri(Uri.parse(s.audioUrl)));
        return new MergingMediaSource(video, audio);
    }

    /** 直播 HLS（m3u8）。 */
    public static MediaSource buildHls(Context ctx, String url) {
        java.util.Map<String, String> headers = new java.util.HashMap<>();
        headers.put("Referer", "https://live.bilibili.com/");
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(MEDIA_UA)
                .setConnectTimeoutMs(8000).setAllowCrossProtocolRedirects(true)
                .setReadTimeoutMs(12000)
                .setDefaultRequestProperties(headers);
        DefaultDataSource.Factory ds = new DefaultDataSource.Factory(ctx, http);
        // 注：ExoPlayer 2.19 的 HlsMediaSource.Factory 没有 setLivePresentationDelayMs，
        // 直播掉窗问题改由「ts 优先 + 掉窗后重新准备同一条流」来兜底（见 LivePlayerFragment）。
        return new HlsMediaSource.Factory(ds)
                .createMediaSource(MediaItem.fromUri(Uri.parse(url)));
    }

    /** 直播 FLV 兜底（部分房间 HLS 不通，但 http_stream/flv 可用）。 */
    public static MediaSource buildLiveFlv(Context ctx, String url) {
        java.util.Map<String, String> headers = new java.util.HashMap<>();
        headers.put("Referer", "https://live.bilibili.com/");
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(MEDIA_UA)
                .setConnectTimeoutMs(8000).setAllowCrossProtocolRedirects(true)
                .setReadTimeoutMs(12000)
                .setDefaultRequestProperties(headers);
        DefaultDataSource.Factory ds = new DefaultDataSource.Factory(ctx, http);
        return new ProgressiveMediaSource.Factory(ds, new DefaultExtractorsFactory())
                .createMediaSource(MediaItem.fromUri(Uri.parse(url)));
    }

    private StreamPreparer() {}
}
