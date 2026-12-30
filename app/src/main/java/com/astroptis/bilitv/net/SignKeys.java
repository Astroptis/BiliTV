package com.astroptis.bilitv.net;

import com.astroptis.bilitv.BuildConfig;

/**
 * APP 签名用到的 appkey / appsec。
 *
 * 这些值属于第三方客户端凭据，**不随仓库分发**：由构建时从
 * `local.properties`（已 .gitignore）或 Gradle `-P` 参数注入到 BuildConfig。
 * 未配置时为空字符串，App 仍可构建运行，但需要 App 签名的接口会失败。
 *
 * local.properties 里对应的键：
 * <pre>
 * bili.appkey=...
 * bili.appsec=...
 * bili.tv.appkey=...
 * bili.tv.appsec=...
 * bili.hd.appkey=...
 * bili.hd.appsec=...
 * </pre>
 */
public final class SignKeys {
    public static final String APPKEY = BuildConfig.BILI_APPKEY;
    public static final String APPSEC = BuildConfig.BILI_APPSEC;
    public static final String TV_APPKEY = BuildConfig.BILI_TV_APPKEY;
    public static final String TV_APPSEC = BuildConfig.BILI_TV_APPSEC;
    public static final String HD_APPKEY = BuildConfig.BILI_HD_APPKEY;
    public static final String HD_APPSEC = BuildConfig.BILI_HD_APPSEC;

    private SignKeys() {}
}
