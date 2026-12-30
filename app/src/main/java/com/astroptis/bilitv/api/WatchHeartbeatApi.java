package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.Session;
import java.io.IOException;
import okhttp3.FormBody;
import okhttp3.Request;
import okhttp3.Response;

/** 观看心跳：驱动每日观看经验与站内观看历史。 */
public final class WatchHeartbeatApi {
    public static void report(long aid, String bvid, long cid, long mid,
                              long playedSeconds) throws IOException {
        FormBody body = new FormBody.Builder()
                .add("aid", String.valueOf(aid))
                .add("bvid", bvid)
                .add("cid", String.valueOf(cid))
                .add("mid", String.valueOf(mid))
                .add("played_time", String.valueOf(Math.max(0, playedSeconds)))
                .add("realtime", String.valueOf(Math.max(0, playedSeconds)))
                .add("type", "3")
                .add("dt", "2")
                .add("csrf", Session.csrf() == null ? "" : Session.csrf())
                .build();
        Request req = new Request.Builder()
                .url("https://api.bilibili.com/x/click-interface/web/heartbeat")
                .post(body).build();
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            resp.body().string();
        }
    }

    /** 番剧观看进度：type=4 / sub_type=1，带 epid 与 sid，写入番剧历史。 */
    public static void reportBangumi(long aid, long cid, long epId, long seasonId,
                                     long mid, long playedSeconds) throws IOException {
        FormBody body = new FormBody.Builder()
                .add("aid", String.valueOf(aid))
                .add("cid", String.valueOf(cid))
                .add("epid", String.valueOf(epId))
                .add("sid", String.valueOf(seasonId))
                .add("mid", String.valueOf(mid))
                .add("played_time", String.valueOf(Math.max(0, playedSeconds)))
                .add("realtime", String.valueOf(Math.max(0, playedSeconds)))
                .add("type", "4")
                .add("sub_type", "1")
                .add("csrf", Session.csrf() == null ? "" : Session.csrf())
                .build();
        Request req = new Request.Builder()
                .url("https://api.bilibili.com/x/click-interface/web/heartbeat")
                .post(body).build();
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            resp.body().string();
        }
    }

    private WatchHeartbeatApi() {}
}
