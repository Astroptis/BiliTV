package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.HeaderInterceptor;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/** UP 主投稿列表：优先 WBI 空间接口，失败回退旧空间接口。 */
public final class SpaceApi {
    public static List<FeedCard> userVideos(long mid, int page) throws IOException {
        return userVideos(mid, page, "pubdate");
    }

    public static List<FeedCard> userVideos(long mid, int page, String order)
            throws IOException {
        IOException first;
        try {
            return fetch(mid, page, order, true);
        } catch (IOException e) {
            first = e;
        }
        try {
            return fetch(mid, page, order, false);
        } catch (IOException e) {
            android.util.Log.w("BiliTV", "space failed mid=" + mid + " wbi=" + first.getMessage()
                    + " legacy=" + e.getMessage());
            throw e;
        }
    }

    private static List<FeedCard> fetch(long mid, int page, String order, boolean wbi)
            throws IOException {
        String base = wbi
                ? "https://api.bilibili.com/x/space/wbi/arc/search"
                : "https://api.bilibili.com/x/space/arc/search";
        HttpUrl url = HttpUrl.parse(base).newBuilder()
                .addQueryParameter("mid", String.valueOf(mid))
                .addQueryParameter("pn", String.valueOf(page))
                .addQueryParameter("ps", "20")
                .addQueryParameter("order", order)
                .addQueryParameter("platform", "web")
                .addQueryParameter("dm_img_list", "[]")
                .addQueryParameter("dm_img_str", "V2ViR0wgMS4wIChPcGVuR0wgRVMgMi4wIENocm9taXVtKQ")
                .addQueryParameter("dm_cover_img_str", "QU5HTEUgKEludGVsLCBJbnRlbChSKSBVSEQgR3JhcGhpY3MgNjMwKQ")
                .addQueryParameter("dm_img_inter", "{\"ds\":[],\"wh\":[0,0,0],\"of\":[0,0,0]}")
                .build();
        Request.Builder rb = new Request.Builder().url(url)
                .header("Referer", "https://space.bilibili.com/" + mid);
        if (wbi) rb.header(HeaderInterceptor.MARK_WBI, "1");
        String body;
        try (Response resp = ApiClient.get().newCall(rb.build()).execute()) {
            body = resp.body().string();
        }
        JsonObject root;
        try {
            root = JsonParser.parseString(body).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IOException("UP 主投稿接口返回异常");
        }
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        if (code != 0) {
            throw new IOException("space code=" + code
                    + " " + (root.has("message") ? root.get("message").getAsString() : ""));
        }
        List<FeedCard> out = new ArrayList<>();
        JsonObject data = root.getAsJsonObject("data");
        if (data == null || !data.has("list") || !data.get("list").isJsonObject()) return out;
        JsonObject list = data.getAsJsonObject("list");
        if (!list.has("vlist") || !list.get("vlist").isJsonArray()) return out;
        JsonArray arr = list.getAsJsonArray("vlist");
        for (int i = 0; i < arr.size(); i++) {
            JsonObject o = arr.get(i).getAsJsonObject();
            String bvid = o.has("bvid") ? o.get("bvid").getAsString() : "";
            if (!bvid.startsWith("BV")) continue;
            FeedCard c = new FeedCard();
            c.bvid = bvid;
            c.aid = o.has("aid") ? o.get("aid").getAsLong() : 0;
            c.title = o.has("title") ? o.get("title").getAsString() : "";
            c.pic = o.has("pic") ? SearchApi.normalizeUrl(o.get("pic").getAsString()) : "";
            c.ownerName = o.has("author") ? o.get("author").getAsString() : "";
            c.ownerMid = mid;
            c.duration = SearchApi.parseDuration(
                    o.has("length") ? o.get("length").getAsString() : "");
            out.add(c);
        }
        return out;
    }

    private SpaceApi() {}
}
