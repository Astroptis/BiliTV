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

/** 视频搜索（WBI）。 */
public final class SearchApi {
    public static List<FeedCard> search(String keyword, int page) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/web-interface/wbi/search/type")
                .newBuilder()
                .addQueryParameter("search_type", "video")
                .addQueryParameter("keyword", keyword)
                .addQueryParameter("page", String.valueOf(page))
                .addQueryParameter("page_size", "20")
                .build();
        Request req = new Request.Builder().url(url)
                .header(HeaderInterceptor.MARK_WBI, "1")
                .header("Referer", "https://search.bilibili.com/")
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.get("code").getAsInt();
        if (code != 0) {
            throw new IOException("search code=" + code
                    + " msg=" + (root.has("message") ? root.get("message") : ""));
        }
        List<FeedCard> out = new ArrayList<>();
        JsonObject data = root.getAsJsonObject("data");
        if (data == null || !data.has("result") || !data.get("result").isJsonArray()) return out;
        JsonArray arr = data.getAsJsonArray("result");
        for (int i = 0; i < arr.size(); i++) {
            JsonObject o = arr.get(i).getAsJsonObject();
            String bvid = o.has("bvid") ? o.get("bvid").getAsString() : "";
            if (!bvid.startsWith("BV")) continue;
            FeedCard c = new FeedCard();
            c.bvid = bvid;
            c.aid = o.has("aid") ? o.get("aid").getAsLong() : 0;
            c.title = o.has("title") ? stripTags(o.get("title").getAsString()) : "";
            c.pic = o.has("pic") ? normalizeUrl(o.get("pic").getAsString()) : "";
            c.ownerName = o.has("author") ? stripTags(o.get("author").getAsString()) : "";
            c.duration = parseDuration(o.has("duration") ? o.get("duration").getAsString() : "");
            out.add(c);
        }
        return out;
    }

    static String stripTags(String s) {
        if (s == null) return "";
        return s.replaceAll("<[^>]+>", "").replace("&amp;", "&").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">");
    }

    static String normalizeUrl(String u) {
        if (u == null) return "";
        return u.startsWith("//") ? "https:" + u : u;
    }

    /** "12:34" 或 "1:02:03" → 秒。 */
    static int parseDuration(String d) {
        if (d == null || d.isEmpty()) return 0;
        String[] parts = d.split(":");
        try {
            if (parts.length == 2) {
                return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
            }
            if (parts.length == 3) {
                return Integer.parseInt(parts[0]) * 3600
                        + Integer.parseInt(parts[1]) * 60 + Integer.parseInt(parts[2]);
            }
            return Integer.parseInt(d);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static final class User {
        public long mid;
        public String uname;
        public String face;
        public String sign;
        public int videos;
    }

    public static final class Media {
        public long seasonId;
        public String title;
        public String cover;
        public String typeName;
    }

    /** UP 主搜索。 */
    public static List<User> searchUsers(String keyword, int page) throws IOException {
        JsonObject data = searchData(keyword, "bili_user", page);
        List<User> out = new ArrayList<>();
        if (data == null || !data.has("result") || !data.get("result").isJsonArray()) return out;
        JsonArray arr = data.getAsJsonArray("result");
        for (int i = 0; i < arr.size(); i++) {
            JsonObject o = arr.get(i).getAsJsonObject();
            User u = new User();
            u.mid = o.has("mid") ? o.get("mid").getAsLong() : 0;
            u.uname = o.has("uname") ? stripTags(o.get("uname").getAsString()) : "";
            u.face = o.has("upic") ? normalizeUrl(o.get("upic").getAsString()) : "";
            u.sign = o.has("usign") ? stripTags(o.get("usign").getAsString()) : "";
            u.videos = o.has("videos") ? o.get("videos").getAsInt() : 0;
            if (u.mid > 0) out.add(u);
        }
        return out;
    }

    /** 番剧/影视搜索（bangumi=true 番剧，false 影视）。 */
    public static List<Media> searchMedia(String keyword, int page, boolean bangumi)
            throws IOException {
        JsonObject data = searchData(keyword, bangumi ? "media_bangumi" : "media_ft", page);
        List<Media> out = new ArrayList<>();
        if (data == null || !data.has("result") || !data.get("result").isJsonArray()) return out;
        JsonArray arr = data.getAsJsonArray("result");
        for (int i = 0; i < arr.size(); i++) {
            JsonObject o = arr.get(i).getAsJsonObject();
            Media m = new Media();
            m.seasonId = o.has("season_id") ? o.get("season_id").getAsLong() : 0;
            m.title = o.has("title") ? stripTags(o.get("title").getAsString()) : "";
            m.cover = o.has("cover") ? normalizeUrl(o.get("cover").getAsString()) : "";
            m.typeName = o.has("season_type_name")
                    ? o.get("season_type_name").getAsString()
                    : (o.has("type_name") ? o.get("type_name").getAsString() : "");
            if (m.seasonId > 0) out.add(m);
        }
        return out;
    }

    private static JsonObject searchData(String keyword, String type, int page)
            throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/web-interface/wbi/search/type")
                .newBuilder()
                .addQueryParameter("search_type", type)
                .addQueryParameter("keyword", keyword)
                .addQueryParameter("page", String.valueOf(page))
                .addQueryParameter("page_size", "20")
                .build();
        Request req = new Request.Builder().url(url)
                .header(HeaderInterceptor.MARK_WBI, "1")
                .header("Referer", "https://search.bilibili.com/")
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.get("code").getAsInt();
        if (code != 0) {
            throw new IOException("search code=" + code
                    + " msg=" + (root.has("message") ? root.get("message") : ""));
        }
        return root.getAsJsonObject("data");
    }

    private SearchApi() {}
}
