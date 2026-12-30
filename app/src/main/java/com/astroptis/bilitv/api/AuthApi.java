package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.SignKeys;
import com.astroptis.bilitv.net.sign.AppSigner;
import com.astroptis.bilitv.store.Account;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import okhttp3.FormBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * TV 端扫码登录。
 * auth_code 与 poll 均使用 TV appkey 做 APP 签名；
 * poll 业务码：0 成功、86038 二维码过期、86090 已扫码待确认、86101 未扫码。
 */
public class AuthApi {
    private static final String AUTH_CODE_URL =
            "https://passport.bilibili.com/x/passport-tv-login/qrcode/auth_code";
    private static final String POLL_URL =
            "https://passport.bilibili.com/x/passport-tv-login/qrcode/poll";

    public static class QrSession {
        public final String code;
        public final String url;
        public QrSession(String code, String url) { this.code = code; this.url = url; }
    }

    public enum PollState { WAITING, SUCCESS, CANCELED, ERROR }

    public static class PollResult {
        public final PollState state;
        public final Account account;
        public PollResult(PollState s, Account a) { state = s; account = a; }
    }

    private final OkHttpClient client;

    public AuthApi(OkHttpClient client) { this.client = client; }

    public QrSession createQr() throws IOException {
        JsonObject data = postSigned(AUTH_CODE_URL, new HashMap<String, String>());
        String code = data.has("auth_code") ? data.get("auth_code").getAsString() : "";
        String url = data.has("url") ? data.get("url").getAsString() : "";
        if (code.isEmpty() || url.isEmpty()) {
            throw new IOException("auth_code response missing fields");
        }
        return new QrSession(code, url);
    }

    public PollResult poll(QrSession session) throws IOException {
        Map<String, String> params = new HashMap<>();
        params.put("auth_code", session.code);
        String body = postRaw(POLL_URL, params);
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        if (code == 0) {
            return new PollResult(PollState.SUCCESS, toAccount(root.getAsJsonObject("data")));
        }
        if (code == 86038) return new PollResult(PollState.CANCELED, null);
        if (code == 86090 || code == 86101) return new PollResult(PollState.WAITING, null);
        System.out.println("[PROBE] poll code=" + code
                + " msg=" + message(root));
        return new PollResult(PollState.ERROR, null);
    }

    private static String message(JsonObject root) {
        return root.has("message") ? root.get("message").getAsString() : "";
    }

    /** access_key 续期；成功返回新凭据，refresh_token 失效返回 CANCELED。 */
    public PollResult refresh(Account old) throws IOException {
        Map<String, String> params = new HashMap<>();
        params.put("access_key", old.accessToken);
        params.put("refresh_token", old.refreshToken);
        String body = postRaw("https://passport.bilibili.com/api/v3/oauth2/refresh_token", params);
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        if (code == 0) {
            Account a = toAccount(root.getAsJsonObject("data"));
            if (a.accessToken == null || a.accessToken.isEmpty()) a.accessToken = old.accessToken;
            if (a.refreshToken == null || a.refreshToken.isEmpty()) a.refreshToken = old.refreshToken;
            if (a.mid == 0) a.mid = old.mid;
            if (a.sessdata == null || a.sessdata.isEmpty()) a.sessdata = old.sessdata;
            if (a.csrf == null || a.csrf.isEmpty()) a.csrf = old.csrf;
            return new PollResult(PollState.SUCCESS, a);
        }
        if (code == -101 || code == -400 || code == -3) {
            return new PollResult(PollState.CANCELED, null);
        }
        return new PollResult(PollState.ERROR, null);
    }

    private static Account toAccount(JsonObject data) {
        Account a = new Account();
        if (data == null) return a;
        JsonObject token = data;
        if (data.has("token_info") && data.get("token_info").isJsonObject()) {
            token = data.getAsJsonObject("token_info");
        }
        a.accessToken = str(token, "access_token");
        a.refreshToken = str(token, "refresh_token");
        a.mid = token.has("mid") && !token.get("mid").isJsonNull()
                ? token.get("mid").getAsLong() : 0;
        JsonObject cookieHolder = null;
        if (data.has("cookie_info") && data.get("cookie_info").isJsonObject()) {
            cookieHolder = data.getAsJsonObject("cookie_info");
        } else if (token.has("cookie_info") && token.get("cookie_info").isJsonObject()) {
            cookieHolder = token.getAsJsonObject("cookie_info");
        }
        if (cookieHolder != null && cookieHolder.has("cookies")
                && cookieHolder.get("cookies").isJsonArray()) {
            JsonArray cookies = cookieHolder.getAsJsonArray("cookies");
            for (int i = 0; i < cookies.size(); i++) {
                JsonObject c = cookies.get(i).getAsJsonObject();
                String name = c.get("name").getAsString();
                String value = c.get("value").getAsString();
                if ("SESSDATA".equals(name)) a.sessdata = value;
                if ("bili_jct".equals(name)) a.csrf = value;
            }
        }
        return a;
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    private JsonObject postSigned(String url, Map<String, String> extra) throws IOException {
        String body = postRaw(url, extra);
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        if (root.get("code").getAsInt() != 0) {
            int code = root.get("code").getAsInt();
            String message = message(root);
            System.out.println("[PROBE] tv-login code=" + code + " msg=" + message);
            throw new IOException("tv-login code=" + code + " msg=" + message);
        }
        return root.getAsJsonObject("data");
    }

    private String postRaw(String url, Map<String, String> extra) throws IOException {
        Map<String, String> params = new HashMap<>(extra);
        params.put("appkey", SignKeys.TV_APPKEY);
        params.put("local_id", "0");
        params.put("ts", String.valueOf(System.currentTimeMillis() / 1000));
        Map<String, String> signed = AppSigner.sign(
                params, SignKeys.TV_APPKEY, SignKeys.TV_APPSEC);
        FormBody.Builder fb = new FormBody.Builder();
        for (Map.Entry<String, String> e : signed.entrySet()) {
            fb.add(e.getKey(), e.getValue());
        }
        Request req = new Request.Builder().url(url).post(fb.build()).build();
        try (Response resp = client.newCall(req).execute()) {
            if (!resp.isSuccessful()) {
                throw new IOException("tv-login HTTP " + resp.code());
            }
            return resp.body().string();
        }
    }
}
