package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.HeaderInterceptor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class PlayUrlApi {
    private static final String VIEW_URL = "https://api.bilibili.com/x/web-interface/view";
    /** App 端取流（appkey 签名 + access_key）。 */
    private static final String APP_PLAY_URL = "https://api.bilibili.com/x/player/playurl";
    private static final String PLAY_URL = "https://api.bilibili.com/x/player/wbi/playurl";

    private final OkHttpClient client;

    public PlayUrlApi(OkHttpClient client) { this.client = client; }

    /** GET x/web-interface/view → data.cid（bvid → cid）。 */
    public long ensureCid(String bvid) throws IOException {
        HttpUrl url = HttpUrl.parse(VIEW_URL).newBuilder()
                .addQueryParameter("bvid", bvid).build();
        String body;
        try (Response resp = client.newCall(new Request.Builder().url(url)
                .header("Referer", "https://www.bilibili.com/")
                .build()).execute()) {
            if (!resp.isSuccessful()) {
                throw new IOException("view HTTP " + resp.code());
            }
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        if (root.get("code").getAsInt() != 0) {
            int code = root.get("code").getAsInt();
            System.out.println("[PROBE] view code=" + code);
            throw new IOException("view code=" + code);
        }
        return root.getAsJsonObject("data").get("cid").getAsLong();
    }

    /** GET x/web-interface/view → data.aid（bvid → aid）；拿不到返回 0。 */
    public long ensureAid(String bvid) throws IOException {
        HttpUrl url = HttpUrl.parse(VIEW_URL).newBuilder()
                .addQueryParameter("bvid", bvid).build();
        try (Response resp = client.newCall(new Request.Builder().url(url)
                .header("Referer", "https://www.bilibili.com/")
                .build()).execute()) {
            if (!resp.isSuccessful()) return 0;
            JsonObject root = JsonParser.parseString(resp.body().string()).getAsJsonObject();
            if (root.get("code").getAsInt() != 0) return 0;
            JsonObject data = root.getAsJsonObject("data");
            return data != null && data.has("aid") ? data.get("aid").getAsLong() : 0;
        }
    }

    /** 视频基础信息（cid/aid/播放量/弹幕数），用于播放前展示与取流。 */
    public static final class ViewInfo {
        public long cid;
        public long aid;
        public long views;
        public long danmaku;
        public long like;
        public long coin;
        public long favorite;
        public long share;
        public long reply;
        public String title;
        public String ownerName;
        public int duration;
    }

    /** GET x/web-interface/view，取 cid/aid 与播放量等统计。 */
    public ViewInfo viewInfo(String bvid) throws IOException {
        HttpUrl url = HttpUrl.parse(VIEW_URL).newBuilder()
                .addQueryParameter("bvid", bvid).build();
        String body;
        try (Response resp = client.newCall(new Request.Builder().url(url)
                .header("Referer", "https://www.bilibili.com/")
                .build()).execute()) {
            if (!resp.isSuccessful()) throw new IOException("view HTTP " + resp.code());
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        if (root.get("code").getAsInt() != 0) {
            throw new IOException("view code=" + root.get("code").getAsInt());
        }
        JsonObject data = root.getAsJsonObject("data");
        ViewInfo info = new ViewInfo();
        if (data == null) return info;
        info.cid = data.has("cid") ? data.get("cid").getAsLong() : 0;
        info.aid = data.has("aid") ? data.get("aid").getAsLong() : 0;
        info.title = data.has("title") ? data.get("title").getAsString() : "";
        info.duration = data.has("duration") ? data.get("duration").getAsInt() : 0;
        if (data.has("owner") && data.get("owner").isJsonObject()) {
            JsonObject o = data.getAsJsonObject("owner");
            info.ownerName = o.has("name") ? o.get("name").getAsString() : "";
        }
        if (data.has("stat") && data.get("stat").isJsonObject()) {
            JsonObject s = data.getAsJsonObject("stat");
            info.views = s.has("view") ? s.get("view").getAsLong() : 0;
            info.danmaku = s.has("danmaku") ? s.get("danmaku").getAsLong() : 0;
            info.like = s.has("like") ? s.get("like").getAsLong() : 0;
            info.coin = s.has("coin") ? s.get("coin").getAsLong() : 0;
            info.favorite = s.has("favorite") ? s.get("favorite").getAsLong() : 0;
            info.share = s.has("share") ? s.get("share").getAsLong() : 0;
            info.reply = s.has("reply") ? s.get("reply").getAsLong() : 0;
        }
        return info;
    }

    public static final class Part {        public long cid;
        public int page;
        public String title;
    }

    /** 分 P 列表（单 P 视频返回 1 条）。 */
    public java.util.List<Part> pages(String bvid) throws IOException {
        HttpUrl url = HttpUrl.parse(VIEW_URL).newBuilder()
                .addQueryParameter("bvid", bvid).build();
        String body = client.newCall(new Request.Builder().url(url)
                .header("Referer", "https://www.bilibili.com/")
                .build()).execute().body().string();
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        java.util.List<Part> out = new java.util.ArrayList<>();
        if (root.get("code").getAsInt() != 0) return out;
        JsonObject data = root.getAsJsonObject("data");
        if (!data.has("pages") || !data.get("pages").isJsonArray()) return out;
        JsonArray pages = data.getAsJsonArray("pages");
        for (JsonElement el : pages) {
            JsonObject o = el.getAsJsonObject();
            Part p = new Part();
            p.cid = o.has("cid") ? o.get("cid").getAsLong() : 0;
            p.page = o.has("page") ? o.get("page").getAsInt() : 0;
            p.title = o.has("part") ? o.get("part").getAsString() : "";
            out.add(p);
        }
        return out;
    }

    public static final class BangumiRef {
        public long epId;
        public long cid;
        public long aid;
        public long seasonId;
    }

    private static final java.util.Map<Long, BangumiRef> BANGUMI_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 兼容历史/动态里的 id：可能是 ep_id，也可能是 season_id。
     * 先按 ep_id 查季度，失败再按 season_id 查，返回真实 epId 与 cid。
     */
    public BangumiRef resolveBangumi(long id) throws IOException {
        BangumiRef cached = BANGUMI_CACHE.get(id);
        if (cached != null) return cached;
        IOException last;
        try {
            BangumiRef ref = seasonLookup("ep_id", id, true);
            BANGUMI_CACHE.put(id, ref);
            return ref;
        } catch (IOException e) {
            last = e;
        }
        try {
            BangumiRef ref = seasonLookup("season_id", id, false);
            BANGUMI_CACHE.put(id, ref);
            return ref;
        } catch (IOException e) {
            last = e;
        }
        // 有些历史记录里存的是 aid：从 view 的 redirect_url 解析 ep_id
        try {
            long ep = epFromView(id);
            if (ep > 0) {
                BangumiRef ref = seasonLookup("ep_id", ep, true);
                BANGUMI_CACHE.put(id, ref);
                return ref;
            }
        } catch (IOException e) {
            last = e;
        }
        android.util.Log.w("BiliTV", "resolveBangumi failed id=" + id
                + " last=" + last.getMessage());
        throw last;
    }

    /** x/web-interface/view?aid= 的 redirect_url 形如 .../bangumi/play/ep32374。 */
    private long epFromView(long aid) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/web-interface/view")
                .newBuilder().addQueryParameter("aid", String.valueOf(aid)).build();
        String body = client.newCall(new Request.Builder().url(url)
                .header("Referer", "https://www.bilibili.com/")
                .build()).execute().body().string();
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        if (!root.has("code") || root.get("code").getAsInt() != 0) return 0;
        JsonObject data = root.getAsJsonObject("data");
        if (data == null) return 0;
        String redirect = data.has("redirect_url") ? data.get("redirect_url").getAsString() : "";
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("ep(\\d+)").matcher(redirect);
        if (m.find()) return Long.parseLong(m.group(1));
        return 0;
    }

    public long ensureBangumiCid(long epId) throws IOException {
        return resolveBangumi(epId).cid;
    }

    private BangumiRef seasonLookup(String key, long value, boolean matchId)
            throws IOException {
        HttpUrl url = HttpUrl.parse("https://pgc.bilibili.com".isEmpty()
                        ? "https://api.bilibili.com/pgc/view/web/season"
                        : "https://api.bilibili.com/pgc/view/web/season")
                .newBuilder()
                .addQueryParameter(key, String.valueOf(value))
                .build();
        String body = client.newCall(new Request.Builder().url(url)
                .header("Referer", "https://www.bilibili.com/")
                .build()).execute().body().string();
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        if (code != 0) {
            android.util.Log.w("BiliTV", "season?" + key + "=" + value + " code=" + code
                    + " body=" + body.substring(0, Math.min(200, body.length())));
            throw new IOException("番剧信息获取失败 code=" + code
                    + " " + (root.has("message") ? root.get("message").getAsString() : ""));
        }
        JsonObject data = root.has("result") && root.get("result").isJsonObject()
                ? root.getAsJsonObject("result")
                : (root.has("data") && root.get("data").isJsonObject()
                        ? root.getAsJsonObject("data") : null);
        if (data == null) throw new IOException("番剧信息为空");
        long seasonId = data.has("season_id") ? data.get("season_id").getAsLong() : 0;
        if (!data.has("episodes") || !data.get("episodes").isJsonArray()) {
            throw new IOException("番剧分集信息为空");
        }
        JsonArray eps = data.getAsJsonArray("episodes");
        BangumiRef first = null;
        for (int i = 0; i < eps.size(); i++) {
            JsonObject e = eps.get(i).getAsJsonObject();
            long cid = e.has("cid") ? e.get("cid").getAsLong() : 0;
            long epId = e.has("id") ? e.get("id").getAsLong() : 0;
            if (cid <= 0 || epId <= 0) continue;
            BangumiRef ref = new BangumiRef();
            ref.epId = epId;
            ref.cid = cid;
            ref.aid = e.has("aid") ? e.get("aid").getAsLong() : 0;
            ref.seasonId = seasonId;
            if (first == null) first = ref;
            if (matchId && epId == value) return ref;
        }
        if (!matchId && first != null) return first;
        if (first != null) return first;
        throw new IOException("番剧分集信息为空");
    }

    /** 番剧取流：pgc/player/web/playurl，支持 DASH 与 MP4 回退。 */
    public StreamSource fetchBangumi(long epId, long aid, long cid, int qn,
                                     FallbackChain.Level level) throws IOException {
        boolean dash = level == FallbackChain.Level.DASH;
        HttpUrl.Builder ub = HttpUrl.parse(
                        "https://api.bilibili.com/pgc/player/web/playurl")
                .newBuilder()
                .addQueryParameter("ep_id", String.valueOf(epId))
                .addQueryParameter("cid", String.valueOf(cid))
                .addQueryParameter("qn", String.valueOf(qn))
                .addQueryParameter("fnval", dash ? "4048" : "1")
                .addQueryParameter("fnver", "0")
                .addQueryParameter("fourk", "1");
        if (aid > 0) ub.addQueryParameter("avid", String.valueOf(aid));
        addAccessKey(ub);
        String body = get(ub.build());
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.get("code").getAsInt();
        if (code != 0) {
            android.util.Log.w("BiliTV", "pgc playurl ep=" + epId + " cid=" + cid
                    + " code=" + code + " body=" + body.substring(0, Math.min(240, body.length())));
            String msg = root.has("message") ? root.get("message").getAsString() : "";
            if (code == -10403) throw new IOException("该集需要大会员");
            throw new IOException("番剧取流失败 code=" + code + " " + msg);
        }
        JsonObject data = root.has("result") && root.get("result").isJsonObject()
                ? root.getAsJsonObject("result")
                : (root.has("data") && root.get("data").isJsonObject()
                        ? root.getAsJsonObject("data") : null);
        if (data == null) throw new IOException("番剧播放信息为空");
        StreamSource s;
        if (dash && data.has("dash") && !data.get("dash").isJsonNull()) {
            s = parseDash(data, qn);
        } else {
            s = parseDurl(data, qn);
        }
        s.referer = "https://www.bilibili.com/bangumi/play/ep" + epId;
        android.util.Log.i("BiliTV", "pgc playurl ok ep=" + epId + " aid=" + aid
                + " cid=" + cid + " level=" + level + " kind=" + s.kind);
        return s;
    }

    public StreamSource fetch(String bvid, long cid, int qn, FallbackChain.Level level)
            throws IOException {
        switch (level) {
            case DASH: return fetchDash(bvid, cid, qn);
            case FNVAL1_MP4: return fetchMp4(bvid, cid, qn, false);
            case HTML5_MP4: return fetchMp4(bvid, cid, qn, true);
            case HTML5_480:
            default: return fetchMp4(bvid, cid, 32, true);
        }
    }

    /**
     * App 端取流：appkey+sign 签名、access_key 鉴权。
     * 实测匿名也比 Web 端好（App 匿名 720P，Web 匿名 480P）；带有效 access_key 可得 1080P。
     */
    private StreamSource fetchDashApp(String bvid, long cid, int qn) throws IOException {
        HttpUrl.Builder ub = HttpUrl.parse(APP_PLAY_URL).newBuilder()
                .addQueryParameter("bvid", bvid)
                .addQueryParameter("cid", String.valueOf(cid))
                .addQueryParameter("qn", String.valueOf(qn))
                .addQueryParameter("fnval", "16")
                .addQueryParameter("fnver", "0")
                .addQueryParameter("fourk", "1")
                .addQueryParameter("mobi_app", "android_tv_yst")
                .addQueryParameter("platform", "android");
        addAccessKey(ub);
        Request req = new Request.Builder().url(ub.build())
                // access_key 来自 TV 扫码登录，必须用 TV appkey 签名，否则等于匿名
                .header(com.astroptis.bilitv.net.HeaderInterceptor.MARK_APP_SIGN_TV, "1")
                .build();
        String body;
        try (Response resp = client.newCall(req).execute()) {
            if (!resp.isSuccessful()) throw new IOException("app playurl HTTP " + resp.code());
            body = resp.body().string();
        }
        StreamSource s = parseDash(dataOf(body), qn);
        android.util.Log.i("BiliTV", "app(TV) playurl requestQn=" + qn + " -> id=" + s.qn);
        return s;
    }

    private StreamSource fetchDash(String bvid, long cid, int qn) throws IOException {
        // 1) App(TV) 签名 + access_key
        StreamSource app = null;
        try {
            app = fetchDashApp(bvid, cid, qn);
            if (app.qn > 32 || qn <= 32) return app;
        } catch (Exception e) {
            android.util.Log.i("BiliTV", "app(TV) playurl failed: " + e.getMessage());
        }
        // 2) Web 纯 cookie
        StreamSource web = null;
        try {
            HttpUrl.Builder byCookie = basePlayUrl(bvid, cid, qn, "16");
            web = parseDash(dataOf(get(byCookie.build())), qn);
        } catch (Exception e) {
            android.util.Log.i("BiliTV", "web playurl failed: " + e.getMessage());
        }
        if (app == null && web == null) throw new IOException("取流失败（App/Web 均不可用）");
        if (app == null) return web;
        if (web == null) return app;
        if (web.qn > app.qn) {
            android.util.Log.i("BiliTV", "web playurl better " + app.qn + " -> " + web.qn);
            return web;
        }
        return app;
    }

    private static HttpUrl.Builder basePlayUrl(String bvid, long cid, int qn, String fnval) {
        return HttpUrl.parse(PLAY_URL).newBuilder()
                .addQueryParameter("bvid", bvid)
                .addQueryParameter("cid", String.valueOf(cid))
                .addQueryParameter("qn", String.valueOf(qn))
                .addQueryParameter("fnval", fnval)
                .addQueryParameter("fnver", "0")
                .addQueryParameter("fourk", "1");
    }

    private static StreamSource parseDash(JsonObject data, int qn) throws IOException {
        JsonObject dash = data.has("dash") ? data.getAsJsonObject("dash") : null;
        if (dash == null) throw new IOException("no dash field");
        JsonObject video = pickAvcVideo(dash, qn);
        if (video == null) throw new IOException("no avc video track");
        JsonObject audio = pickTopAudio(dash);

        StreamSource s = new StreamSource();
        s.kind = StreamSource.Kind.DASH;
        s.videoUrl = firstOf(video, "baseUrl", "base_url");
        s.audioUrl = audio == null ? null : firstOf(audio, "baseUrl", "base_url");
        s.qn = video.has("id") ? video.get("id").getAsInt() : qn;
        s.maxQn = maxQualityOf(data, s.qn);
        android.util.Log.i("BiliTV", "dash pick requestQn=" + qn + " -> id=" + s.qn
                + " " + (video.has("width") ? video.get("width").getAsInt() : 0) + "x"
                + (video.has("height") ? video.get("height").getAsInt() : 0)
                + " codecid=" + (video.has("codecid") ? video.get("codecid").getAsInt() : -1)
                + " maxQn=" + s.maxQn);
        return s;
    }

    /**
     * 片源可提供的最高清晰度：优先 accept_quality[0]，否则取 dash 里所有视频轨的 id 最大值。
     * 用它区分「真受限（有更高清但没给）」和「片源本身最高就这么清」。
     */
    private static int maxQualityOf(JsonObject data, int fallback) {
        try {
            if (data.has("accept_quality") && data.get("accept_quality").isJsonArray()) {
                JsonArray aq = data.getAsJsonArray("accept_quality");
                if (aq.size() > 0) return aq.get(0).getAsInt();
            }
            if (data.has("dash") && data.getAsJsonObject("dash").has("video")) {
                int max = 0;
                JsonArray vs = data.getAsJsonObject("dash").getAsJsonArray("video");
                for (int i = 0; i < vs.size(); i++) {
                    JsonObject v = vs.get(i).getAsJsonObject();
                    if (v.has("id")) max = Math.max(max, v.get("id").getAsInt());
                }
                if (max > 0) return max;
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private StreamSource fetchMp4(String bvid, long cid, int qn, boolean html5)
            throws IOException {
        HttpUrl.Builder ub = HttpUrl.parse(PLAY_URL).newBuilder()
                .addQueryParameter("bvid", bvid)
                .addQueryParameter("cid", String.valueOf(cid))
                .addQueryParameter("qn", String.valueOf(qn))
                .addQueryParameter("fnval", "1")
                .addQueryParameter("fnver", "0")
                .addQueryParameter("fourk", "1");
        if (html5) {
            ub.addQueryParameter("platform", "html5")
              .addQueryParameter("high_quality", "1");
        }
        addAccessKey(ub);
        JsonObject data = dataOf(get(ub.build()));
        return parseDurl(data, qn);
    }

    private static StreamSource parseDurl(JsonObject data, int qn) throws IOException {
        JsonArray durl = data.has("durl") ? data.getAsJsonArray("durl") : null;
        if (durl == null || durl.size() == 0) throw new IOException("no durl");
        JsonObject d0 = durl.get(0).getAsJsonObject();

        StreamSource s = new StreamSource();
        s.kind = StreamSource.Kind.PROGRESSIVE;
        s.url = d0.get("url").getAsString();
        if (d0.has("backup_url") && d0.get("backup_url").isJsonArray()
                && d0.getAsJsonArray("backup_url").size() > 0) {
            s.backupUrl = d0.getAsJsonArray("backup_url").get(0).getAsString();
        }
        s.qn = data.has("quality") ? data.get("quality").getAsInt() : qn;
        return s;
    }

    /** 登录态附带 access_key，否则匿名最高仅 480P。 */
    private static void addAccessKey(HttpUrl.Builder ub) {
        String token = com.astroptis.bilitv.net.Session.accessToken();
        if (token != null && !token.isEmpty()) {
            ub.addQueryParameter("access_key", token);
        }
    }

    /** 只收 H.264(codecid=7)，优先取 id ≤ qn 的最高清晰度。包内可见供测试复用。 */
    static JsonObject pickAvcVideo(JsonObject dash, int qn) {
        if (!dash.has("video")) return null;
        JsonObject best = null;
        int bestId = -1;
        JsonObject fallback = null;
        int fallbackId = Integer.MAX_VALUE;
        for (JsonElement el : dash.getAsJsonArray("video")) {
            JsonObject v = el.getAsJsonObject();
            if (!v.has("codecid") || v.get("codecid").getAsInt() != 7) continue;
            int id = v.has("id") ? v.get("id").getAsInt() : 0;
            if (id <= qn && id > bestId) {
                bestId = id;
                best = v;
            }
            if (id < fallbackId) {
                fallbackId = id;
                fallback = v;
            }
        }
        return best != null ? best : fallback;
    }

    static JsonObject pickAvcVideo(JsonObject dash) {
        return pickAvcVideo(dash, 80);
    }

    static JsonObject pickTopAudio(JsonObject dash) {
        if (!dash.has("audio")) return null;
        JsonObject bestAac = null;
        int bestAacBw = -1;
        JsonObject best = null;
        int bestBw = -1;
        for (JsonElement el : dash.getAsJsonArray("audio")) {
            JsonObject a = el.getAsJsonObject();
            int bw = a.has("bandwidth") ? a.get("bandwidth").getAsInt() : 0;
            if (bw > bestBw) { bestBw = bw; best = a; }
            String codecs = a.has("codecs") ? a.get("codecs").getAsString() : "";
            String mime = a.has("mime_type") ? a.get("mime_type").getAsString() : "";
            if ((codecs.contains("mp4a") || mime.contains("mp4a"))
                    && bw > bestAacBw) {
                bestAacBw = bw;
                bestAac = a;
            }
        }
        return bestAac != null ? bestAac : best;
    }

    private String get(HttpUrl url) throws IOException {
        Request req = new Request.Builder().url(url)
                .header(HeaderInterceptor.MARK_WBI, "1")
                .header("Referer", "https://www.bilibili.com/")
                .build();
        try (Response resp = client.newCall(req).execute()) {
            if (!resp.isSuccessful()) {
                throw new IOException("playurl HTTP " + resp.code());
            }
            return resp.body().string();
        }
    }

    private static JsonObject dataOf(String body) throws IOException {
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        if (root.get("code").getAsInt() != 0) {
            int code = root.get("code").getAsInt();
            String message = root.has("message") ? root.get("message").getAsString() : "";
            System.out.println("[PROBE] playurl code=" + code + " msg=" + message);
            throw new IOException("playurl code=" + code + " msg=" + message);
        }
        return root.getAsJsonObject("data");
    }

    private static String firstOf(JsonObject o, String... keys) {
        for (String k : keys) {
            if (o.has(k)) return o.get(k).getAsString();
        }
        throw new IllegalStateException("missing url field");
    }
}
