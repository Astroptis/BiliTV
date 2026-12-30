package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.HeaderInterceptor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 首页推荐流。原计划的 x/v2/feed/index 已下线（404），
 * 改用 Web 端 WBI 推荐接口 x/web-interface/wbi/index/top/feed/rcmd（匿名可用）。
 */
public class FeedApi {
    private static final String ENDPOINT =
            "https://api.bilibili.com/x/web-interface/wbi/index/top/feed/rcmd";

    private final OkHttpClient client;
    private final String sessionId;

    public FeedApi(OkHttpClient client) {
        this.client = client;
        this.sessionId = java.util.UUID.randomUUID().toString().replace("-", "");
    }

    public List<FeedCard> fetchPage(int page) throws IOException {
        return fetchPage(page, 0);
    }

    /**
     * 取一页推荐。
     *
     * @param freshIdx 「换一批」游标：每前进一格服务端换一批，固定为 1 会一直返回同一批头部视频
     * @param brush    换一换次数（网页端点一次「换一换」加一），配合 fresh_idx 提高新鲜度
     */
    public List<FeedCard> fetchPage(int freshIdx, int brush) throws IOException {
        HttpUrl url = HttpUrl.parse(ENDPOINT).newBuilder()
                .addQueryParameter("ps", "20")
                .addQueryParameter("fresh_type", "4")
                .addQueryParameter("fresh_idx", String.valueOf(freshIdx))
                .addQueryParameter("fresh_idx_1h", String.valueOf(freshIdx))
                .addQueryParameter("brush", String.valueOf(brush))
                .addQueryParameter("homepage_ver", "1")
                .addQueryParameter("video_news_num", "0")
                .addQueryParameter("last_y", "0")
                .addQueryParameter("last_y_refer", "0")
                .addQueryParameter("session_id", sessionId)
                .addQueryParameter("web_location", "1430650")
                .build();
        Request req = new Request.Builder().url(url)
                .header(HeaderInterceptor.MARK_WBI, "1")
                .build();
        String body;
        try (Response resp = client.newCall(req).execute()) {
            if (!resp.isSuccessful()) {
                throw new IOException("feed HTTP " + resp.code());
            }
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        if (root.get("code").getAsInt() != 0) {
            int code = root.get("code").getAsInt();
            String message = root.has("message") ? root.get("message").getAsString() : "";
            System.out.println("[PROBE] feed code=" + code + " msg=" + message);
            throw new IOException("feed code=" + code + " msg=" + message);
        }
        JsonArray items = root.getAsJsonObject("data").getAsJsonArray("item");
        List<FeedCard> out = new ArrayList<>();
        for (JsonElement el : items) {
            FeedCard c = parseItem(el.getAsJsonObject());
            if (c != null) out.add(c);
        }
        return out;
    }

    /** 只接受视频稿件（goto=av 且 bvid 合法），其它类型返回 null。 */
    static FeedCard parseItem(JsonObject it) {
        try {
            if (!it.has("goto") || !"av".equals(it.get("goto").getAsString())) return null;
            String bvid = it.has("bvid") ? it.get("bvid").getAsString() : "";
            if (!bvid.startsWith("BV")) return null;
            FeedCard c = new FeedCard();
            c.bvid = bvid;
            c.aid = it.has("id") ? it.get("id").getAsLong() : 0;
            c.cid = it.has("cid") ? it.get("cid").getAsLong() : 0;
            c.title = it.has("title") ? it.get("title").getAsString() : "";
            c.pic = it.has("pic") ? it.get("pic").getAsString() : "";
            if (it.has("owner") && it.get("owner").isJsonObject()) {
                JsonObject o = it.getAsJsonObject("owner");
                c.ownerName = o.has("name") ? o.get("name").getAsString() : "";
                c.ownerFace = o.has("face") ? o.get("face").getAsString() : "";
                c.ownerMid = o.has("mid") ? o.get("mid").getAsLong() : 0;
            }
            c.duration = it.has("duration") ? it.get("duration").getAsInt() : 0;
            return c;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
