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

/** 直播推荐列表与 HLS 播放地址。 */
public final class LiveApi {
    public static final class RoomInfo {
        public boolean live;
        public long roomId;
        public String title;
    }

    /** 按 UP mid 查直播间状态。 */
    public static RoomInfo roomByMid(long mid) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.live.bilibili.com/room/v1/Room/getRoomInfoOld")
                .newBuilder().addQueryParameter("mid", String.valueOf(mid)).build();
        Request req = new Request.Builder().url(url)
                .header(HeaderInterceptor.MARK_LIVE_WEB, "1")
                .header("Referer", "https://live.bilibili.com/")
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        RoomInfo info = new RoomInfo();
        if (root.get("code").getAsInt() != 0) return info;
        JsonObject d = root.getAsJsonObject("data");
        if (d == null) return info;
        info.live = d.has("liveStatus") && d.get("liveStatus").getAsInt() == 1;
        info.roomId = d.has("roomid") ? d.get("roomid").getAsLong() : 0;
        info.title = d.has("title") ? d.get("title").getAsString() : "";
        return info;
    }

    public static final class Room {
        public long roomId;
        public String title;
        public String uname;
        public String cover;
    }

    public static List<Room> recommend(int page) throws IOException {
        HttpUrl url = HttpUrl.parse(
                        "https://api.live.bilibili.com/room/v1/room/get_user_recommend")
                .newBuilder()
                .addQueryParameter("page", String.valueOf(page))
                .addQueryParameter("page_size", "20")
                .build();
        Request req = new Request.Builder().url(url)
                .header(HeaderInterceptor.MARK_LIVE_WEB, "1")
                .header("Referer", "https://live.bilibili.com/")
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.get("code").getAsInt();
        if (code != 0) {
            throw new IOException("live list code=" + code);
        }
        List<Room> out = new ArrayList<>();
        if (!root.has("data") || !root.get("data").isJsonArray()) return out;
        JsonArray arr = root.getAsJsonArray("data");
        for (int i = 0; i < arr.size(); i++) {
            JsonObject o = arr.get(i).getAsJsonObject();
            Room r = new Room();
            r.roomId = o.has("roomid") ? o.get("roomid").getAsLong() : 0;
            r.title = o.has("title") ? o.get("title").getAsString() : "";
            r.uname = o.has("uname") ? o.get("uname").getAsString() : "";
            if (o.has("cover")) r.cover = o.get("cover").getAsString();
            else if (o.has("user_cover")) r.cover = o.get("user_cover").getAsString();
            if (r.roomId > 0) out.add(r);
        }
        return out;
    }

    /**
     * 取直播地址（按可靠性排序的候选列表）。
     *
     * @param startQn 起始清晰度：400=蓝光(1080P)、250=超清(720P)、150=高清(480P)、80=流畅(360P)。
     *                不要用 10000(原画)：部分直播间原画是 2K/4K，老盒子解码器上限 1080P，
     *                会直接 NO_EXCEEDS_CAPABILITIES 失败。
     */
    public static java.util.List<String> playUrls(long roomId, int startQn) throws IOException {
        IOException last = null;
        String[] platforms = {"web", "h5"};
        for (String platform : platforms) {
            for (int qn : qnsFrom(startQn)) {
                try {
                    java.util.List<String> urls = fetchPlayUrls(roomId, platform, qn);
                    if (!urls.isEmpty()) {
                        android.util.Log.i("BiliTV", "live playurl room=" + roomId
                                + " platform=" + platform + " qn=" + qn
                                + " candidates=" + urls.size());
                        return urls;
                    }
                    last = new IOException("未找到可用的直播流（platform=" + platform
                            + " qn=" + qn + "）");
                } catch (TerminalLiveException te) {
                    throw new IOException(te.getMessage());
                } catch (IOException e) {
                    android.util.Log.i("BiliTV", "live playurl fail room=" + roomId
                            + " platform=" + platform + " qn=" + qn + " : " + e.getMessage());
                    last = e;
                }
            }
        }
        throw last != null ? last : new IOException("未找到可用的直播流");
    }

    /** 从 startQn 开始、由高到低的清晰度序列。 */
    private static int[] qnsFrom(int startQn) {
        int[] all = {400, 250, 150, 80};
        java.util.List<Integer> out = new java.util.ArrayList<>();
        for (int q : all) if (q <= startQn) out.add(q);
        if (out.isEmpty()) out.add(80);
        int[] arr = new int[out.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = out.get(i);
        return arr;
    }

    /** 默认 1080P 起。 */
    public static java.util.List<String> playUrls(long roomId) throws IOException {
        return playUrls(roomId, 400);
    }

    /** 只要一条最可靠的地址。 */
    public static String playUrl(long roomId) throws IOException {
        java.util.List<String> urls = playUrls(roomId, 400);
        return urls.isEmpty() ? "" : urls.get(0);
    }

    /** 主播未开播等无需重试的错误。 */
    private static final class TerminalLiveException extends IOException {
        TerminalLiveException(String msg) { super(msg); }
    }

    private static java.util.List<String> fetchPlayUrls(long roomId, String platform, int qn)
            throws IOException {
        HttpUrl url = HttpUrl.parse(
                        "https://api.live.bilibili.com/xlive/web-room/v2/index/getRoomPlayInfo")
                .newBuilder()
                .addQueryParameter("room_id", String.valueOf(roomId))
                .addQueryParameter("protocol", "0,1")
                .addQueryParameter("format", "0,1,2")
                .addQueryParameter("codec", "0,1")
                .addQueryParameter("qn", String.valueOf(qn))
                .addQueryParameter("platform", platform)
                .addQueryParameter("ptype", "8")
                .build();
        Request req = new Request.Builder().url(url)
                .header(HeaderInterceptor.MARK_LIVE_WEB, "1")
                .header("Referer", "https://live.bilibili.com/" + roomId)
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        if (code != 0) {
            throw new IOException("直播信息获取失败 code=" + code
                    + "（platform=" + platform + " qn=" + qn + "）"
                    + (root.has("message") ? " " + root.get("message").getAsString() : ""));
        }
        JsonObject data = root.getAsJsonObject("data");
        if (data == null) throw new IOException("直播信息为空");
        if (data.has("live_status") && data.get("live_status").getAsInt() != 1) {
            throw new TerminalLiveException("主播未开播");
        }
        if (!data.has("playurl_info") || data.get("playurl_info").isJsonNull()) {
            throw new IOException("无播放信息（可能已下播或为付费/加密直播）");
        }
        JsonObject playurl = data.getAsJsonObject("playurl_info")
                .getAsJsonObject("playurl");
        if (playurl == null || !playurl.has("stream")) {
            return java.util.Collections.emptyList();
        }
        return rankedUrls(playurl.getAsJsonArray("stream"));
    }

    /**
     * 把所有候选按可靠性排序：HLS+fmp4+avc &gt; HLS+ts+avc &gt; FLV+avc &gt; HEVC 流（垫底，
     * 老盒子解不了 HEVC，只作为最后尝试）。同一房间不同 CDN 的地址也会一起返回，便于逐个重试。
     */
    private static java.util.List<String> rankedUrls(JsonArray streams) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (streams == null) return out;
        java.util.List<int[]> scores = new java.util.ArrayList<>();
        java.util.List<String> urls = new java.util.ArrayList<>();
        for (int i = 0; i < streams.size(); i++) {
            JsonObject s = streams.get(i).getAsJsonObject();
            String protocol = s.has("protocol_name") ? s.get("protocol_name").getAsString() : "";
            int protocolScore;
            if ("http_hls".equals(protocol)) protocolScore = 100;
            else if ("http_stream".equals(protocol)) protocolScore = 50;   // FLV 兜底
            else continue;
            JsonArray formats = s.getAsJsonArray("format");
            if (formats == null) continue;
            for (int j = 0; j < formats.size(); j++) {
                JsonObject f = formats.get(j).getAsJsonObject();
                String formatName = f.has("format_name") ? f.get("format_name").getAsString() : "";
                // 直播优先 ts：fmp4 分片常见 1 秒、窗口仅 8 秒，老盒子容易掉出窗口；
                // ts 分片更长，起播更稳。
                int formatScore = "ts".equals(formatName) ? 30
                        : "fmp4".equals(formatName) ? 20
                        : "flv".equals(formatName) ? 10 : 0;
                JsonArray codecs = f.getAsJsonArray("codec");
                if (codecs == null) continue;
                for (int c = 0; c < codecs.size(); c++) {
                    JsonObject codec = codecs.get(c).getAsJsonObject();
                    String codecName = codec.has("codec_name")
                            ? codec.get("codec_name").getAsString() : "";
                    // avc 优先；hevc 排最后（不是直接丢弃，个别房间只有 hevc）
                    int codecScore = "avc".equals(codecName) ? 10
                            : "hevc".equals(codecName) ? 1 : 5;
                    String base = codec.has("base_url") ? codec.get("base_url").getAsString() : "";
                    if (base.isEmpty()) continue;
                    JsonArray infos = codec.getAsJsonArray("url_info");
                    if (infos == null) continue;
                    for (int k = 0; k < infos.size(); k++) {
                        JsonObject info = infos.get(k).getAsJsonObject();
                        String host = info.has("host") ? info.get("host").getAsString() : "";
                        String extra = info.has("extra") ? info.get("extra").getAsString() : "";
                        if (host.isEmpty()) continue;
                        String url = join(host, base, extra);
                        if (urls.contains(url)) continue;
                        urls.add(url);
                        scores.add(new int[]{protocolScore + formatScore + codecScore});
                    }
                }
            }
        }
        // 按分数从高到低取，保持稳定排序
        java.util.List<Integer> order = new java.util.ArrayList<>();
        for (int i = 0; i < urls.size(); i++) order.add(i);
        java.util.Collections.sort(order, new java.util.Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                return scores.get(b)[0] - scores.get(a)[0];
            }
        });
        for (int i = 0; i < order.size(); i++) out.add(urls.get(order.get(i)));
        return out;
    }

    private static String join(String host, String base, String extra) {
        StringBuilder sb = new StringBuilder(host).append(base);
        if (!extra.isEmpty()) {
            if (base.contains("?")) {
                if (!base.endsWith("?") && !base.endsWith("&")) sb.append('&');
            } else {
                sb.append('?');
            }
            sb.append(extra);
        }
        return sb.toString();
    }

    private LiveApi() {}
}
