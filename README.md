# BiliTV

面向 **Android 4.1 ~ 4.4（API 16 ~ 19）老电视盒子** 的哔哩哔哩第三方电视客户端，纯 Java + ExoPlayer 2.19.1，全程遥控器操作。

> 本项目与哔哩哔哩（bilibili）官方无关，仅供学习与个人研究使用。所有内容与接口归原权利人所有，请遵守相应服务条款，不要将此项目用于商业用途。

## 功能

**账号**
- 云视听小电视（TV 端）扫码登录，`access_key` / `refresh_token` 自动续期；凭据以 AES 加密保存在本机
- 游客模式（登录页选择「下次一定」）：可浏览推荐、搜索、播放、看弹幕，不能互动

**首页与浏览**
- 左侧常驻导航栏：推荐 / 动态 / 关注 / 直播 / 搜索 / 历史 / 收藏 / 稍后再看 / 任务 / 设置，焦点移入即切换
- 首页个性化推荐（`x/web-interface/wbi/index/top/feed/rcmd`），失败自动回退全站热门；包菜单键换一批
- 三列圆角卡片（16:9 封面、时长角标、焦点粉色描边）；封面按卡片尺寸解码并做节流预取
- 关注列表：每页加载后全局重排，直播中的主播置顶；无直播状态的接口按 cookie / app 签名 / WBI 依次回退
- 搜索（视频 / UP 主 / 番剧 / 影视）与搜索历史，使用系统输入法

**播放**
- 上下键切换上一条 / 下一条视频，播完自动连播；播前预取相邻视频流地址
- 取流优先 App 端（TV appkey 签名 + access_key），失败回退 Web cookie；DASH(H.264) → 渐进 MP4 → HTML5 → 480P 逐级降档
- 硬解失败只对当前视频降档（不写盘、不影响其他视频），设置里可切换 自动 / 优先硬解 / 强制软解
- 竖屏视频等比居中显示；暂停时显示标题栏、UP 主、选集（番剧）、进度条与胶囊按钮
- 点赞 / 投币 / 收藏 / 分享 / 评论 / 稍后再看按钮显示互动数量；收藏时可选择收藏夹
- 音量模式：标准 / 自动平衡（默认）/ 增强 +50% / 强力 +100%；另提供夜间超低音量六档（-12 ~ -36 dB）
- 加载中显示标题、UP 主、播放量等信息；15 秒无画面自动降级或提示

**弹幕**
- 视频弹幕：滚动 / 顶部 / 底部，彩色，支持数量上限与显示区域设置（去掉合并显示）
- 直播弹幕：WebSocket 长连接（zlib 解包 + 心跳），菜单键发弹幕

**评论**
- 评论列表、楼中楼回复查看（顶部显示原评论）、回复评论与子评论；使用系统输入法
- 有回复的评论卡片底部标注「共 N 条回复」

**任务**
- 仅保留「大会员每日经验」领取

## 兼容性

| 项 | 值 |
|---|---|
| minSdk | 16（Android 4.1） |
| targetSdk / compileSdk | 28 / 34 |
| 语言 | Java 11 源码级别（无 Kotlin / RxJava / Room） |
| 播放器 | ExoPlayer 2.19.1 |
| 主要依赖 | OkHttp 3.12.13、Gson 2.10.1、Glide 4.12.0、AndroidX AppCompat/RecyclerView/Fragment、zxing 3.4.1 |

## 构建

环境：JDK 21、Android SDK（platform `android-34`、build-tools 34+）。Gradle Wrapper 8.14 已包含在仓库中。

```powershell
.\gradlew.bat test assembleDebug --no-daemon
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

### 需要自行配置的凭据

B 站客户端签名所用的 appkey / appsec **不随仓库分发**。请在本目录创建 `local.properties`（已被 `.gitignore` 忽略）：

```properties
sdk.dir=/path/to/android-sdk
bili.appkey=你的通用appkey
bili.appsec=你的通用appsec
bili.tv.appkey=你的TV appkey
bili.tv.appsec=你的TV appsec
bili.hd.appkey=你的HD appkey
bili.hd.appsec=你的HD appsec
```

也可以通过 Gradle 参数 `-Pbili.appkey=...` 等传入。不配置时项目仍可构建，但需要 App 签名的接口（取流、任务等）会失败。

## 目录结构

```
app/src/main/java/com/astroptis/bilitv/
  api/        B 站接口封装（推荐流、取流、番剧、搜索、评论、关注、直播、任务…）
  net/        OkHttp 客户端、请求头拦截、签名（App / TV / WBI）、会话续期、凭据存储
  playback/   音量增益、夜间模式、解码方式、播放偏好
  player/     ExoPlayer 封装
  danmaku/    弹幕视图、解析、设置、直播弹幕长连接
  ui/         各页面（首页、播放、搜索、关注、直播、评论、设置、任务…）
  store/      账号等本地存储
  task/       每日心跳
```

## 测试

```powershell
.\gradlew.bat test --no-daemon
```

包含签名、回退链、重试策略、弹幕、音量、解码器识别等 JVM 单元测试。

## 已知限制

- Android 4.4 盒子性能有限，列表滚动和 1080P 硬解可能受设备解码器能力限制
- 直播清晰度最高 1080P，超过解码器能力的档位会自动降级
- Web 私信接口不支持视频卡片，分享以链接形式发送
- 部分任务/活动已下线或需更高权限，已按可用情况裁剪

## 许可证

本项目基于 [GNU General Public License v3.0](LICENSE) 发布。
