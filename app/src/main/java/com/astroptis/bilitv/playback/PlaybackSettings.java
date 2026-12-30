package com.astroptis.bilitv.playback;

import android.content.Context;
import android.content.SharedPreferences;

/** 播放偏好：清晰度 qn（80=1080P，64=720P，32=480P，16=360P）。 */
public final class PlaybackSettings {
    public interface Prefs {
        int getInt(String k, int d);
        void putInt(String k, int v);
    }

    private static final String KEY_QN = "preferred_qn";

    private final Prefs prefs;

    public PlaybackSettings(Prefs prefs) { this.prefs = prefs; }

    public static PlaybackSettings of(Context ctx) {
        final SharedPreferences sp =
                ctx.getSharedPreferences("playback", Context.MODE_PRIVATE);
        return new PlaybackSettings(new Prefs() {
            @Override public int getInt(String k, int d) { return sp.getInt(k, d); }
            @Override public void putInt(String k, int v) { sp.edit().putInt(k, v).apply(); }
        });
    }

    public int qn() { return prefs.getInt(KEY_QN, 80); }
    public void setQn(int qn) { prefs.putInt(KEY_QN, qn); }

    public String qnLabel() {
        switch (qn()) {
            case 16: return "360P";
            case 32: return "480P";
            case 64: return "720P";
            default: return "1080P";
        }
    }

    public void cycleQn() {
        int q = qn();
        if (q == 80) setQn(64);
        else if (q == 64) setQn(32);
        else if (q == 32) setQn(16);
        else setQn(80);
    }
}
