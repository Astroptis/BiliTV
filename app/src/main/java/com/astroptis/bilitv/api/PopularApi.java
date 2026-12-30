package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 首页「热门」列表，与播放页刷流（rcmd）使用不同数据源，
 * 避免首页列表与上下键连播队列互相污染。
 */
public final class PopularApi {
    public static List<FeedCard> page(int pn) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/web-interface/popular")
                .newBuilder()
                .addQueryParameter("pn", String.valueOf(pn))
                .addQueryParameter("ps", "20")
                .build();
        Request req = new Request.Builder().url(url)
                .header("Referer", "https://www.bilibili.com/")
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.get("code").getAsInt();
        if (code != 0) {
            throw new IOException("popular code=" + code
                    + " msg=" + (root.has("message") ? root.get("message") : ""));
        }
        List<FeedCard> out = new ArrayList<>();
        JsonObject data = root.getAsJsonObject("data");
        if (data == null || !data.has("list") || !data.get("list").isJsonArray()) return out;
        JsonArray list = data.getAsJsonArray("list");
        for (int i = 0; i < list.size(); i++) {
            JsonObject o = list.get(i).getAsJsonObject();
            String bvid = o.has("bvid") ? o.get("bvid").getAsString() : "";
            if (!bvid.startsWith("BV")) continue;
            FeedCard c = new FeedCard();
            c.bvid = bvid;
            c.aid = o.has("aid") ? o.get("aid").getAsLong() : 0;
            c.cid = o.has("cid") ? o.get("cid").getAsLong() : 0;
            c.title = o.has("title") ? o.get("title").getAsString() : "";
            c.pic = o.has("pic") ? o.get("pic").getAsString() : "";
            c.duration = o.has("duration") ? o.get("duration").getAsInt() : 0;
            if (o.has("owner") && o.get("owner").isJsonObject()) {
                JsonObject owner = o.getAsJsonObject("owner");
                c.ownerName = owner.has("name") ? owner.get("name").getAsString() : "";
                c.ownerMid = owner.has("mid") ? owner.get("mid").getAsLong() : 0;
                c.ownerFace = owner.has("face") ? owner.get("face").getAsString() : "";
            }
            out.add(c);
        }
        return out;
    }

    private PopularApi() {}
}
