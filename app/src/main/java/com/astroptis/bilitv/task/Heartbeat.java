package com.astroptis.bilitv.task;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 每日经验心跳。M1 只做"每天一次"的去重与一次真实请求：
 * GET x/member/web/exp/reward（携带 SESSDATA），失败不影响主流程。
 */
public final class Heartbeat {
    public interface DayPrefs {
        String get(String k, String d);
        void put(String k, String v);
    }

    private static final String KEY_LAST_RUN = "last_heartbeat_date";
    private static final String URL =
            "https://api.bilibili.com/x/member/web/exp/reward";

    public static boolean shouldRun(DayPrefs p, String today) {
        return !today.equals(p.get(KEY_LAST_RUN, ""));
    }

    public static void markRun(DayPrefs p, String today) {
        p.put(KEY_LAST_RUN, today);
    }

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    public static DayPrefs prefs(final Context ctx) {
        final SharedPreferences sp =
                ctx.getSharedPreferences("heartbeat", Context.MODE_PRIVATE);
        return new DayPrefs() {
            @Override public String get(String k, String d) {
                return sp.getString(k, d);
            }
            @Override public void put(String k, String v) {
                sp.edit().putString(k, v).apply();
            }
        };
    }

    public static boolean runOnce(OkHttpClient client, String sessdata) throws IOException {
        Request req = new Request.Builder()
                .url(URL)
                .header("Cookie", "SESSDATA=" + (sessdata == null ? "" : sessdata))
                .build();
        try (Response resp = client.newCall(req).execute()) {
            if (!resp.isSuccessful()) return false;
            String body = resp.body().string();
            return body.contains("\"code\":0");
        }
    }

    private Heartbeat() {}
}
