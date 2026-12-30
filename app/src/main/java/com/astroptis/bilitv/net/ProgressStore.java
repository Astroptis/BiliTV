package com.astroptis.bilitv.net;

import android.content.Context;
import android.content.SharedPreferences;

/** 视频进度存储：SharedPreferences 封装为可注入 Prefs，JVM 测试用内存实现。 */
public final class ProgressStore {
    public interface Prefs {
        void put(String k, String v);
        String get(String k, String d);
        void remove(String k);
    }

    private final Prefs prefs;

    public ProgressStore(Prefs prefs) { this.prefs = prefs; }

    public static ProgressStore of(Context ctx) {
        final SharedPreferences sp =
                ctx.getSharedPreferences("progress", Context.MODE_PRIVATE);
        return new ProgressStore(new Prefs() {
            @Override public void put(String k, String v) {
                sp.edit().putString(k, v).apply();
            }
            @Override public String get(String k, String d) {
                return sp.getString(k, d);
            }
            @Override public void remove(String k) {
                sp.edit().remove(k).apply();
            }
        });
    }

    public void save(String bvid, long positionMs) {
        if (positionMs <= 0) return;
        prefs.put(bvid, String.valueOf(positionMs));
    }

    public long restore(String bvid, Long fallback) {
        try {
            long v = Long.parseLong(prefs.get(bvid, "0"));
            return v > 0 ? v : (fallback == null ? 0 : fallback);
        } catch (NumberFormatException e) {
            return fallback == null ? 0 : fallback;
        }
    }

    public void clear(String bvid) {
        prefs.remove(bvid);
    }
}
