package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/** 番剧/影视：季度信息、剧集列表与首集。 */
public final class BangumiApi {
    public static final class Episode {
        public long epId;
        public long cid;
        public long aid;
        public String title;
        public double duration;
    }

    public static final class Season {
        public long seasonId;
        public String title;
        public String cover;
        public String typeName;
        public final java.util.List<Episode> episodes = new java.util.ArrayList<>();
    }

    public static Season season(long seasonId) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/pgc/view/web/season")
                .newBuilder()
                .addQueryParameter("season_id", String.valueOf(seasonId))
                .build();
        Request req = new Request.Builder().url(url)
                .header("Referer", "https://www.bilibili.com/")
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        if (code != 0) {
            throw new IOException("season code=" + code
                    + " " + (root.has("message") ? root.get("message").getAsString() : ""));
        }
        JsonObject data = root.has("result") && root.get("result").isJsonObject()
                ? root.getAsJsonObject("result")
                : (root.has("data") && root.get("data").isJsonObject()
                        ? root.getAsJsonObject("data") : null);
        if (data == null) throw new IOException("番剧信息为空");
        Season s = new Season();
        s.seasonId = seasonId;
        s.title = data.has("title") ? data.get("title").getAsString() : "";
        s.cover = data.has("cover") ? data.get("cover").getAsString() : "";
        if (data.has("episodes") && data.get("episodes").isJsonArray()) {
            JsonArray eps = data.getAsJsonArray("episodes");
            for (int i = 0; i < eps.size(); i++) {
                JsonObject o = eps.get(i).getAsJsonObject();
                Episode e = new Episode();
                e.epId = o.has("id") ? o.get("id").getAsLong() : 0;
                e.cid = o.has("cid") ? o.get("cid").getAsLong() : 0;
                e.aid = o.has("aid") ? o.get("aid").getAsLong() : 0;
                if (o.has("share_copy")) e.title = o.get("share_copy").getAsString();
                else if (o.has("long_title")) e.title = o.get("long_title").getAsString();
                else e.title = o.has("title") ? o.get("title").getAsString() : "";
                e.duration = o.has("duration") ? o.get("duration").getAsDouble() / 1000d : 0;
                if (e.epId > 0) s.episodes.add(e);
            }
        }
        return s;
    }

    /** 取季度的第一集（用于搜索/收藏点击后直接播放）。 */
    public static Episode firstEpisode(long seasonId) throws IOException {
        Season s = season(seasonId);
        if (s.episodes.isEmpty()) throw new IOException("该番剧暂无可用剧集");
        return s.episodes.get(0);
    }

    private BangumiApi() {}
}
