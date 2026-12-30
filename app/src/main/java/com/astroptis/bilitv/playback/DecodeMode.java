package com.astroptis.bilitv.playback;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.android.exoplayer2.mediacodec.MediaCodecInfo;
import com.google.android.exoplayer2.mediacodec.MediaCodecSelector;
import java.util.ArrayList;
import java.util.List;

/**
 * 解码方式：自动 / 优先硬解 / 强制软解。
 *
 * 老盒子上的硬解器（尤其海思/晨星方案）对高码率、HEVC、10bit 兼容性很差，
 * 表现是绿屏、花屏、黑屏有声、或直接解不出来；软解兼容性最好但吃 CPU。
 * 这里给一个开关，让用户按片源自己选。
 *
 * 实现方式：给 ExoPlayer 换一个 {@link MediaCodecSelector}。
 * 「强制软解」= 只保留名字以 OMX.google. / c2.android. 开头的解码器（Google 的软件实现）；
 * 如果一个都没有，退回默认选择，避免完全播不出来。
 */
public final class DecodeMode {
    private static final String PREF = "decode_mode";
    private static final String KEY = "mode";
    private static final String[] LABELS = {"自动", "优先硬解", "强制软解"};

    public static int level(Context ctx) {
        int idx = prefs(ctx).getInt(KEY, 0);
        return (idx < 0 || idx >= LABELS.length) ? 0 : idx;
    }

    public static void setLevel(Context ctx, int idx) {
        if (idx < 0 || idx >= LABELS.length) return;
        prefs(ctx).edit().putInt(KEY, idx).apply();
    }

    public static int cycle(Context ctx) {
        int next = (level(ctx) + 1) % LABELS.length;
        setLevel(ctx, next);
        return next;
    }

    public static String label(Context ctx) {
        return LABELS[level(ctx)];
    }

    /** 当前设置对应的解码器选择器。 */
    public static MediaCodecSelector selector(Context ctx) {
        return level(ctx) == 2 ? SOFTWARE_ONLY : MediaCodecSelector.DEFAULT;
    }

    /** 名字是 Google 的软件解码器（OMX.google.* / c2.android.*）。 */
    public static boolean isSoftwareName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase();
        return n.startsWith("omx.google.") || n.startsWith("c2.android.");
    }

    private static final MediaCodecSelector SOFTWARE_ONLY = new MediaCodecSelector() {
        @Override public List<MediaCodecInfo> getDecoderInfos(String mimeType,
                                                             boolean requiresSecureDecoder,
                                                             boolean requiresTunnelingDecoder)
                throws com.google.android.exoplayer2.mediacodec.MediaCodecUtil.DecoderQueryException {
            List<MediaCodecInfo> all = MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType, requiresSecureDecoder, requiresTunnelingDecoder);
            List<MediaCodecInfo> soft = new ArrayList<>();
            for (MediaCodecInfo info : all) {
                if (isSoftwareName(info.name)) soft.add(info);
            }
            if (soft.isEmpty()) {
                android.util.Log.i("BiliTV", "decode soft none for " + mimeType
                        + ", fallback to default (" + (all.isEmpty() ? "none" : all.get(0).name) + ")");
                return all;
            }
            android.util.Log.i("BiliTV", "decode soft pick " + mimeType + " -> " + soft.get(0).name);
            return soft;
        }
    };

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private DecodeMode() {}
}
