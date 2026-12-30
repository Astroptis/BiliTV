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

/** 动态时间线（需登录）。 */
public final class DynamicApi {
    public static final class Item {
        public String id;
        public String type;
        public String author;
        public String face;
        public String text;
        public String bvid;
        public String title;
        public String cover;
        public long roomId;
        public String liveTitle;
        public String liveCover;
        public String liveUname;
        public final java.util.List<String> images = new java.util.ArrayList<>();

        public boolean isVideo() { return bvid != null && bvid.startsWith("BV"); }
        public boolean isLive() { return roomId > 0; }

        public String fullText() {
            if (text != null && !text.isEmpty()) return text;
            if (title != null && !title.isEmpty()) return title;
            return liveTitle == null ? "" : liveTitle;
        }
    }

    public static List<Item> page(int page) throws IOException {
        HttpUrl url = HttpUrl.parse(
                        "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/all")
                .newBuilder()
                .addQueryParameter("type", "all")
                .addQueryParameter("page", String.valueOf(page))
                .addQueryParameter("features", "itemOpusStyle,opusBigCover")
                .build();
        Request req = new Request.Builder().url(url)
                .header("Referer", "https://t.bilibili.com/")
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.get("code").getAsInt();
        if (code != 0) {
            throw new IOException("dynamic code=" + code
                    + " msg=" + (root.has("message") ? root.get("message") : ""));
        }
        List<Item> out = new ArrayList<>();
        JsonObject data = root.getAsJsonObject("data");
        if (data == null || !data.has("items") || !data.get("items").isJsonArray()) return out;
        JsonArray items = data.getAsJsonArray("items");
        for (int i = 0; i < items.size(); i++) {
            Item it = parse(items.get(i).getAsJsonObject());
            if (it != null) out.add(it);
        }
        return out;
    }

    public static final class SpacePage {
        public final List<Item> items = new ArrayList<>();
        public String offset = "";
        public boolean hasMore;
    }

    /** UP 主空间动态。 */
    public static SpacePage space(long mid, String offset) throws IOException {
        HttpUrl url = HttpUrl.parse(
                        "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/space")
                .newBuilder()
                .addQueryParameter("host_mid", String.valueOf(mid))
                .addQueryParameter("offset", offset == null ? "" : offset)
                .addQueryParameter("features", "itemOpusStyle,opusBigCover")
                .addQueryParameter("dm_img_list", "[]")
                .addQueryParameter("dm_img_str", "V2ViR0wgMS4wIChPcGVuR0wgRVMgMi4wIENocm9taXVtKQ")
                .addQueryParameter("dm_cover_img_str", "QU5HTEUgKEludGVsLCBJbnRlbChSKSBVSEQgR3JhcGhpY3MgNjMwKQ")
                .addQueryParameter("dm_img_inter", "{\"ds\":[],\"wh\":[0,0,0],\"of\":[0,0,0]}")
                .build();
        Request req = new Request.Builder().url(url)
                .header(com.astroptis.bilitv.net.HeaderInterceptor.MARK_WBI, "1")
                .header("Referer", "https://space.bilibili.com/" + mid)
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.get("code").getAsInt();
        if (code != 0) {
            android.util.Log.w("BiliTV", "space dynamic mid=" + mid + " code=" + code
                    + " body=" + body.substring(0, Math.min(200, body.length())));
            throw new IOException("space dynamic code=" + code
                    + " msg=" + (root.has("message") ? root.get("message") : ""));
        }
        SpacePage page = new SpacePage();
        JsonObject data = root.getAsJsonObject("data");
        if (data == null) return page;
        if (data.has("items") && data.get("items").isJsonArray()) {
            JsonArray arr = data.getAsJsonArray("items");
            for (int i = 0; i < arr.size(); i++) {
                Item it = parse(arr.get(i).getAsJsonObject());
                if (it != null) page.items.add(it);
            }
        }
        page.offset = data.has("offset") ? data.get("offset").getAsString() : "";
        page.hasMore = data.has("has_more") && data.get("has_more").getAsBoolean();
        return page;
    }

    private static Item parse(JsonObject o) {
        try {
            Item it = new Item();
            it.id = o.has("id_str") ? o.get("id_str").getAsString() : "";
            it.type = o.has("type") ? o.get("type").getAsString() : "";
            JsonObject modules = o.getAsJsonObject("modules");
            if (modules == null) return null;
            if (modules.has("module_author")) {
                JsonObject a = modules.getAsJsonObject("module_author");
                it.author = a.has("name") ? a.get("name").getAsString() : "";
                it.face = a.has("face") ? a.get("face").getAsString() : "";
            }
            if (modules.has("module_dynamic")) {
                JsonObject d = modules.getAsJsonObject("module_dynamic");
                if (d.has("desc") && d.get("desc").isJsonObject()
                        && d.getAsJsonObject("desc").has("text")) {
                    it.text = d.getAsJsonObject("desc").get("text").getAsString();
                }
                if (d.has("major") && d.get("major").isJsonObject()) {
                    JsonObject major = d.getAsJsonObject("major");
                    if (major.has("archive") && major.get("archive").isJsonObject()) {
                        JsonObject ar = major.getAsJsonObject("archive");
                        it.bvid = ar.has("bvid") ? ar.get("bvid").getAsString() : "";
                        it.title = ar.has("title") ? ar.get("title").getAsString() : "";
                        it.cover = ar.has("cover") ? ar.get("cover").getAsString() : "";
                    }
                    if (major.has("draw") && major.get("draw").isJsonObject()) {
                        JsonObject draw = major.getAsJsonObject("draw");
                        if (draw.has("items") && draw.get("items").isJsonArray()) {
                            JsonArray imgs = draw.getAsJsonArray("items");
                            for (int k = 0; k < imgs.size(); k++) {
                                JsonObject img = imgs.get(k).getAsJsonObject();
                                if (img.has("src")) {
                                    String src = img.get("src").getAsString();
                                    if (!src.isEmpty()) it.images.add(src);
                                }
                            }
                            if (!it.images.isEmpty()) it.cover = it.images.get(0);
                        }
                    }
                    if (major.has("live_rcmd") && major.get("live_rcmd").isJsonObject()) {
                        JsonObject lr = major.getAsJsonObject("live_rcmd");
                        String content = lr.has("content") ? lr.get("content").getAsString() : "";
                        parseLive(it, content);
                    }
                    if (major.has("opus") && major.get("opus").isJsonObject()) {
                        JsonObject opus = major.getAsJsonObject("opus");
                        if (opus.has("title") && (it.title == null || it.title.isEmpty())) {
                            it.title = opus.get("title").getAsString();
                        }
                        if (opus.has("pics") && opus.get("pics").isJsonArray()) {
                            JsonArray pics = opus.getAsJsonArray("pics");
                            for (int k = 0; k < pics.size(); k++) {
                                JsonObject pic = pics.get(k).getAsJsonObject();
                                if (pic.has("url")) {
                                    String u = pic.get("url").getAsString();
                                    if (!u.isEmpty()) it.images.add(u);
                                }
                            }
                            if (!it.images.isEmpty() && (it.cover == null || it.cover.isEmpty())) {
                                it.cover = it.images.get(0);
                            }
                        }
                        if ((it.text == null || it.text.isEmpty())
                                && opus.has("summary") && opus.get("summary").isJsonObject()) {
                            JsonObject sum = opus.getAsJsonObject("summary");
                            if (sum.has("text")) it.text = sum.get("text").getAsString();
                        }
                    }
                }
            }
            return it;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void parseLive(Item it, String content) {
        try {
            JsonObject c = JsonParser.parseString(content).getAsJsonObject();
            if (!c.has("live_play_info")) return;
            JsonObject p = c.getAsJsonObject("live_play_info");
            it.roomId = p.has("room_id") ? p.get("room_id").getAsLong() : 0;
            it.liveTitle = p.has("title") ? p.get("title").getAsString() : "";
            it.liveCover = p.has("cover") ? p.get("cover").getAsString() : "";
            it.liveUname = p.has("uname") ? p.get("uname").getAsString() : "";
        } catch (RuntimeException ignored) {
        }
    }

    private DynamicApi() {}
}
