package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.Session;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/** 每日任务相关接口（web 域，依赖拦截器注入的 Cookie + csrf 参数）。 */
public final class TaskApi {
    private static final String MARK_TV_SIGN =
            com.astroptis.bilitv.net.HeaderInterceptor.MARK_APP_SIGN_TV;
    public static final class ExpStatus {
        public boolean login;
        public boolean watch;
        public boolean share;
        public int coin;
    }

    public static final class NavInfo {
        public int level;
        public long currentExp;
        public long nextExp;
        public String uname;
    }

    public static TaskOutcome expReward(ExpStatus out) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/member/web/exp/reward").newBuilder().build();
        JsonObject root = getJson(url);
        TaskOutcome o = toOutcome(root);
        if (o.kind == TaskOutcome.Kind.OK && root.has("data") && root.get("data").isJsonObject()) {
            JsonObject d = root.getAsJsonObject("data");
            out.login = d.has("login") && d.get("login").getAsBoolean();
            out.watch = d.has("watch") && d.get("watch").getAsBoolean();
            out.share = d.has("share") && d.get("share").getAsBoolean();
            out.coin = d.has("coin") ? d.get("coin").getAsInt() : 0;
        }
        return o;
    }

    /** 登录态是否仍然有效（纯 cookie 判定，不带 access_key 以免被它顶掉）。 */
    public static boolean checkLogin() throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/web-interface/nav")
                .newBuilder().build();
        Request req = new Request.Builder().url(url)
                .header(com.astroptis.bilitv.net.HeaderInterceptor.MARK_NO_APP_PARAMS, "1")
                .build();
        JsonObject root;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            root = JsonParser.parseString(resp.body().string()).getAsJsonObject();
        }
        if (root.get("code").getAsInt() != 0) return false;
        JsonObject d = root.getAsJsonObject("data");
        return d != null && d.has("isLogin") && d.get("isLogin").getAsBoolean();
    }

    public static NavInfo nav() throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/web-interface/nav").newBuilder().build();
        JsonObject root = getJson(url);
        NavInfo info = new NavInfo();
        if (root.get("code").getAsInt() != 0) return info;
        JsonObject d = root.getAsJsonObject("data");
        info.uname = d.has("uname") ? d.get("uname").getAsString() : "";
        if (d.has("level_info") && d.get("level_info").isJsonObject()) {
            JsonObject l = d.getAsJsonObject("level_info");
            info.level = l.has("current_level") ? l.get("current_level").getAsInt() : 0;
            info.currentExp = l.has("current_exp") ? l.get("current_exp").getAsLong() : 0;
            info.nextExp = l.has("next_exp") ? l.get("next_exp").getAsLong() : 0;
        }
        return info;
    }

    /**
     * 大会员每日经验。这类「会员权益」接口要求 app 身份：
     * 只用 cookie 会返回 235007（当前非有效大会员），必须 TV appkey 签名 + access_key。
     */
    public static TaskOutcome vipExperience() throws IOException {
        return appThenWeb("https://api.bilibili.com/x/vip/experience/add",
                new HashMap<String, String>());
    }

    /** 大积分签到。纯 cookie 会返回 -663 鉴权失败，同样需要 app 签名。 */
    public static TaskOutcome pgcSign() throws IOException {
        String url = "https://api.bilibili.com/pgc/activity/score/task/sign";
        // 该活动接口在不同端上方法不一致：先试 GET（带签名），再试 POST，最后纯 cookie
        TaskOutcome o = toOutcome(getSigned(url));
        android.util.Log.i("BiliTV", "pgcSign GET -> " + o.code + " " + o.message);
        if (o.isSuccessLike()) return o;
        o = toOutcome(postForm(url, new HashMap<String, String>(), MARK_TV_SIGN));
        android.util.Log.i("BiliTV", "pgcSign POST(signed) -> " + o.code + " " + o.message);
        if (o.isSuccessLike()) return o;
        o = toOutcome(postForm(url, new HashMap<String, String>()));
        android.util.Log.i("BiliTV", "pgcSign POST(web) -> " + o.code + " " + o.message);
        return o;
    }

    /** 带 TV 签名头的 GET。 */
    private static JsonObject getSigned(String url) throws IOException {
        Request req = new Request.Builder().url(url).get()
                .header(MARK_TV_SIGN, "1")
                .build();
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            return parseLenient(resp.body().string(), url);
        }
    }

    /** 先按 TV appkey 签名请求；若被判鉴权/风控失败，再退回纯 cookie 试一次。 */
    private static TaskOutcome appThenWeb(String url, Map<String, String> params)
            throws IOException {
        TaskOutcome first = toOutcome(postForm(url, params, MARK_TV_SIGN));
        if (first.isSuccessLike()) return first;
        boolean retry = first.message != null
                && (first.message.contains("鉴权") || first.message.contains("大会员")
                || first.code == -663 || first.code == -352 || first.code == -101);
        if (!retry) return first;
        android.util.Log.i("BiliTV", "app-signed failed (" + first.code + "), retry as web");
        return toOutcome(postForm(url, params));
    }

    /**
     * 直播签到：走直播域接口，必须带直播域头（浏览器 UA + buvid3 + Origin），
     * 且它是 GET；原来用 POST 会被返回非 JSON（直接解析异常）。
     */
    public static TaskOutcome liveSign() throws IOException {
        HttpUrl url = HttpUrl.parse(
                "https://api.live.bilibili.com/xlive/web-ucenter/v1/sign/DoSign").newBuilder().build();
        Request req = new Request.Builder().url(url).get()
                .header(com.astroptis.bilitv.net.HeaderInterceptor.MARK_LIVE_WEB, "1")
                .build();
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            return toOutcome(parseLenient(resp.body().string(), "liveSign"));
        }
    }

    public static TaskOutcome shareAdd(long aid, String bvid) throws IOException {
        Map<String, String> p = new HashMap<>();
        p.put("aid", String.valueOf(aid));
        p.put("bvid", bvid);
        return toOutcome(postForm(
                "https://api.bilibili.com/x/web-interface/share/add", p));
    }

    public static TaskOutcome coinAdd(String bvid, int multiply, boolean selectLike)
            throws IOException {
        Map<String, String> p = new HashMap<>();
        p.put("bvid", bvid);
        p.put("multiply", String.valueOf(multiply));
        p.put("select_like", selectLike ? "1" : "0");
        return toOutcome(postForm("https://api.bilibili.com/x/web-interface/coin/add", p));
    }

    private static JsonObject getJson(HttpUrl url) throws IOException {
        Request req = new Request.Builder().url(url).get().build();
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            String body = resp.body().string();
            return JsonParser.parseString(body).getAsJsonObject();
        }
    }

    private static JsonObject postForm(String url, Map<String, String> extra) throws IOException {
        return postForm(url, extra, null);
    }

    /** marker 非空时给请求加对应头（例如 TV appkey 签名）。 */
    private static JsonObject postForm(String url, Map<String, String> extra, String marker)
            throws IOException {
        FormBody.Builder fb = new FormBody.Builder();
        fb.add("csrf", Session.csrf() == null ? "" : Session.csrf());
        for (Map.Entry<String, String> e : extra.entrySet()) {
            fb.add(e.getKey(), e.getValue());
        }
        Request.Builder rb = new Request.Builder().url(url).post(fb.build());
        if (marker != null) rb.header(marker, "1");
        try (Response resp = ApiClient.get().newCall(rb.build()).execute()) {
            return parseLenient(resp.body().string(), url);
        }
    }

    /** 容错解析：部分接口会返回带前缀/非 JSON 的内容，不能直接抛 JsonSyntaxException。 */
    private static JsonObject parseLenient(String body, String tag) {
        String text = body == null ? "" : body.trim();
        if (!text.isEmpty() && text.charAt(0) == '\u001f') text = text.substring(1);
        try {
            com.google.gson.stream.JsonReader reader =
                    new com.google.gson.stream.JsonReader(new java.io.StringReader(text));
            reader.setLenient(true);
            return new com.google.gson.JsonParser().parse(reader).getAsJsonObject();
        } catch (Exception e) {
            JsonObject o = new JsonObject();
            o.addProperty("code", -1);
            String snippet = text.length() > 60 ? text.substring(0, 60) : text;
            o.addProperty("message", "非 JSON 响应：" + snippet);
            android.util.Log.i("BiliTV", "task parse fail " + tag + " body=" + snippet);
            return o;
        }
    }

    private static TaskOutcome toOutcome(JsonObject root) {
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        String msg = root.has("message") ? root.get("message").getAsString() : "";
        android.util.Log.i("BiliTV", "task api code=" + code + " msg=" + msg);
        return TaskOutcome.of(code, msg);
    }

    private TaskApi() {}
}
