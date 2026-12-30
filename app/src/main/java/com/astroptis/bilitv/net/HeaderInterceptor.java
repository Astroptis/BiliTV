package com.astroptis.bilitv.net;

import com.astroptis.bilitv.net.sign.AppSigner;
import com.astroptis.bilitv.net.sign.WbiSigner;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

public final class HeaderInterceptor implements Interceptor {
    public static final String UA =
            "Mozilla/5.0 BiliDroid/8.0.0 (bilibili android) mobi_app/android_hd build/2001100";
    /** 直播接口用浏览器 UA + buvid3 cookie，否则 web 平台接口常返回 -352 风控。 */
    private static final String WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
    public static final String MARK_APP_SIGN = "X-App-Sign";
    public static final String MARK_WBI = "X-Wbi-Key";
    /** 标记该请求按「网页端直播接口」发送头信息。 */
    public static final String MARK_LIVE_WEB = "X-Live-Web";
    /** 标记该请求「不要注入 app 公共参数」（风控回退重试用）。 */
    public static final String MARK_NO_APP_PARAMS = "X-No-App-Params";
    /**
     * 标记该请求用 **TV appkey** 签名。
     * access_key 与 appkey 必须配套：TV 扫码登录得到的 access_key 只能用 TV appkey 签，
     * 用通用 appkey 签会被当成匿名（表现为 480P / nav 未登录）。
     */
    public static final String MARK_APP_SIGN_TV = "X-App-Sign-TV";

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request req = chain.request();
        HttpUrl url = req.url();
        boolean liveWeb = req.header(MARK_LIVE_WEB) != null;

        Request.Builder b = req.newBuilder()
                .header("Buvid", DeviceIds.buvid())
                .header("x-bili-trace-id", DeviceIds.uuid().replace("-", ""));

        if (liveWeb) {
            b.removeHeader(MARK_LIVE_WEB);
            b.header("User-Agent", WEB_UA);
            b.header("Origin", "https://live.bilibili.com");
            if (req.header("Referer") == null) {
                b.header("Referer", "https://live.bilibili.com/");
            }
            StringBuilder cookie = new StringBuilder("buvid3=")
                    .append(DeviceIds.buvid()).append("infoc");
            if (!Session.sessdata().isEmpty()) {
                cookie.append("; SESSDATA=").append(Session.sessdata())
                        .append("; bili_jct=").append(Session.csrf());
            }
            b.header("Cookie", cookie.toString());
        } else {
            b.header("User-Agent", UA);
            b.header("Referer", "https://www.bilibili.com/");
            if (req.header("Cookie") == null && !Session.sessdata().isEmpty()) {
                b.header("Cookie", "SESSDATA=" + Session.sessdata()
                        + "; bili_jct=" + Session.csrf());
            }
        }

        // App 风格公共参数：只加在「非 WBI」的 api.bilibili.com 请求上。
        // WBI 接口（首页/搜索/动态）本来就是官方 Web 客户端签名，不需要也不应混入这些参数，
        // 否则会干扰 w_rid 计算。其余接口（历史/收藏/稍后再看/关注/互动/评论）带上
        // access_key + app 标识后，服务端按官方 App 流量处理，-352 风控概率明显降低。
        boolean wbi = req.header(MARK_WBI) != null;
        boolean appSign = req.header(MARK_APP_SIGN) != null;
        boolean tvSign = req.header(MARK_APP_SIGN_TV) != null;
        final HttpUrl originalUrl = url;
        boolean injected = false;
        if (!wbi && url.host().endsWith("api.bilibili.com")
                && req.header(MARK_NO_APP_PARAMS) == null) {
            HttpUrl.Builder ub = url.newBuilder();
            Map<String, String> params = queryOf(url);
            if (!Session.accessToken().isEmpty() && !params.containsKey("access_key")) {
                ub.addQueryParameter("access_key", Session.accessToken());
            }
            if (!params.containsKey("mobi_app")) ub.addQueryParameter("mobi_app", "android");
            if (!params.containsKey("platform")) ub.addQueryParameter("platform", "android");
            if (!params.containsKey("build")) ub.addQueryParameter("build", "2001100");
            if (!params.containsKey("c_locale")) ub.addQueryParameter("c_locale", "zh_CN");
            if (!params.containsKey("s_locale")) ub.addQueryParameter("s_locale", "zh_CN");
            url = ub.build();
            b.url(url);
            injected = true;
            // 带了 access_key 就必须配套 appkey 签名，否则服务端视为「非法 app 请求」
            // （表现为 nav 判未登录、任务接口 -663/6007000、经验读成 0）
            if (!Session.accessToken().isEmpty()) tvSign = true;
        }
        b.removeHeader(MARK_NO_APP_PARAMS);

        if (appSign) {
            b.removeHeader(MARK_APP_SIGN);
            Map<String, String> params = queryOf(url);
            Map<String, String> signedParams = AppSigner.sign(
                    params, SignKeys.APPKEY, SignKeys.APPSEC);
            b.url(rebuild(url, signedParams));
        } else if (tvSign) {
            b.removeHeader(MARK_APP_SIGN_TV);
            Map<String, String> params = queryOf(url);
            params.remove("appkey");
            params.remove("sign");
            // access_key 由 TV 扫码登录下发，必须配 TV appkey 签名
            if (!params.containsKey("ts")) {
                params.put("ts", String.valueOf(System.currentTimeMillis() / 1000));
            }
            Map<String, String> signedParams = AppSigner.sign(
                    params, SignKeys.TV_APPKEY, SignKeys.TV_APPSEC);
            b.url(rebuild(url, signedParams));
        } else if (wbi) {
            b.removeHeader(MARK_WBI);
            String mixin = WbiKeyCache.getMixinKeySync();
            if (!mixin.isEmpty()) {
                Map<String, String> params = queryOf(url);
                long wts = System.currentTimeMillis() / 1000;
                Map<String, String> signed = WbiSigner.sign(
                        params, String.valueOf(wts), mixin);
                b.url(rebuild(url, signed));
            }
        }

        Response resp = chain.proceed(b.build());
        // 带了 app 参数却被判风控/参数错误：退回纯 web 请求重试一次
        if (injected && isRiskRejected(resp)) {
            android.util.Log.i("BiliTV", "app-params rejected, retry as web: " + originalUrl);
            resp.close();
            Request retry = b.url(originalUrl)
                    .header(MARK_NO_APP_PARAMS, "1")
                    .build();
            return chain.proceed(retry);
        }
        return resp;
    }

    /** 服务端返回的风控/参数类错误码。 */
    private static boolean isRiskRejected(Response resp) {
        try {
            if (!resp.isSuccessful()) return false;
            String body = resp.peekBody(2048).string();
            return body.contains("\"code\":-352") || body.contains("\"code\":-412")
                    || body.contains("\"code\":-401") || body.contains("\"code\":-400")
                    || body.contains("\"code\":-3,");
        } catch (Exception e) {
            return false;
        }
    }

    private static Map<String, String> queryOf(HttpUrl url) {
        Map<String, String> params = new HashMap<>();
        for (String name : url.queryParameterNames()) {
            params.put(name, url.queryParameter(name));
        }
        return params;
    }

    private static HttpUrl rebuild(HttpUrl url, Map<String, String> signed) {
        HttpUrl.Builder ub = url.newBuilder().query(null);
        for (Map.Entry<String, String> e : signed.entrySet()) {
            ub.addQueryParameter(e.getKey(), e.getValue());
        }
        return ub.build();
    }
}
