package com.astroptis.bilitv.net;

import android.content.Context;
import com.astroptis.bilitv.api.AuthApi;
import com.astroptis.bilitv.store.Account;
import com.astroptis.bilitv.store.TokenStore;

/** 启动时后台续期 access_key；refresh_token 失效则清空凭据回到登录页。 */
public final class SessionRefresh {
    public static void refreshAsync(final Context ctx) {
        new Thread(new Runnable() {
            @Override public void run() {
                Account a = TokenStore.get(ctx);
                if (a == null || a.refreshToken == null || a.refreshToken.isEmpty()) return;
                final String startedToken = a.accessToken;
                try {
                    AuthApi.PollResult r = new AuthApi(ApiClient.get()).refresh(a);
                    if (r.state == AuthApi.PollState.SUCCESS && r.account != null) {
                        Account current = TokenStore.get(ctx);
                        if (current == null || !sameToken(startedToken, current.accessToken)) {
                            // 续期期间用户已退出或重新登录，丢弃旧结果
                            return;
                        }
                        TokenStore.save(ctx, r.account);
                    } else if (r.state == AuthApi.PollState.CANCELED) {
                        Account current = TokenStore.get(ctx);
                        if (current != null && sameToken(startedToken, current.accessToken)) {
                            // refresh_token 失效不等于 cookie 失效：只丢掉 access_key，
                            // 保留 SESSDATA/bili_jct，让所有请求回落到纯 cookie 认证。
                            // （带失效的 access_key 时服务端会按未登录处理，反而把 cookie 顶掉）
                            current.accessToken = "";
                            current.refreshToken = "";
                            TokenStore.save(ctx, current);
                            android.util.Log.i("BiliTV", "refresh_token dead, access_key dropped"
                                    + " (cookie kept)");
                        }
                    }
                } catch (Exception ignored) {
                    // 网络异常时保留旧凭据，下次启动再试
                }
            }
        }, "session-refresh").start();
    }

    /**
     * 同步续期一次（供接口返回 -101 时纠错用）。
     * 返回 true 表示拿到了新的 access_key，可以重试请求。
     */
    public static boolean refreshNow(Context ctx) {
        Account a = TokenStore.get(ctx);
        if (a == null || a.refreshToken == null || a.refreshToken.isEmpty()) return false;
        final String startedToken = a.accessToken;
        try {
            AuthApi.PollResult r = new AuthApi(ApiClient.get()).refresh(a);
            if (r.state == AuthApi.PollState.SUCCESS && r.account != null) {
                Account current = TokenStore.get(ctx);
                if (current == null || !sameToken(startedToken, current.accessToken)) return false;
                TokenStore.save(ctx, r.account);
                android.util.Log.i("BiliTV", "access_key refreshed ok");
                return true;
            }
            if (r.state == AuthApi.PollState.CANCELED) {
                // 只丢 access_key/refresh_token，保留 cookie。
                // 绝不能 clear 整个账号：cookie 可能还有效，清掉等于强制登出。
                Account cur = TokenStore.get(ctx);
                if (cur != null) {
                    cur.accessToken = "";
                    cur.refreshToken = "";
                    TokenStore.save(ctx, cur);
                }
                android.util.Log.i("BiliTV", "refresh_token invalid, access_key dropped"
                        + " (cookie kept, need re-login if cookie dead)");
            }
        } catch (Exception e) {
            android.util.Log.i("BiliTV", "refresh failed: " + e.getMessage());
        }
        return false;
    }

    private static boolean sameToken(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    private SessionRefresh() {}
}
