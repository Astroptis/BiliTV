package com.astroptis.bilitv.ui.player;

import android.os.Bundle;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.fragment.app.Fragment;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.DanmakuApi;
import com.astroptis.bilitv.api.FallbackChain;
import com.astroptis.bilitv.api.FeedApi;
import com.astroptis.bilitv.api.FeedCard;
import com.astroptis.bilitv.api.FeedQueueHolder;
import com.astroptis.bilitv.api.InteractionApi;
import com.astroptis.bilitv.api.PlayUrlApi;
import com.astroptis.bilitv.api.StreamSource;
import com.astroptis.bilitv.api.TaskOutcome;
import com.astroptis.bilitv.api.TaskRepository;
import com.astroptis.bilitv.api.WatchHeartbeatApi;
import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.ErrorClassifier;
import com.astroptis.bilitv.net.ProgressStore;
import com.astroptis.bilitv.player.PlayerEngine;
import com.astroptis.bilitv.store.Account;
import com.astroptis.bilitv.store.TokenStore;
import com.astroptis.bilitv.danmaku.DanmakuItem;
import com.astroptis.bilitv.danmaku.DanmakuSettings;
import com.astroptis.bilitv.danmaku.DanmakuView;
import com.astroptis.bilitv.playback.HardDecodeStore;
import com.astroptis.bilitv.playback.PlaybackSettings;
import com.astroptis.bilitv.ui.MainActivity;
import com.astroptis.bilitv.ui.input.RemoteInputDialog;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PlayerFragment extends Fragment {
    private static final String ARG_BVID = "bvid";
    private static final String ARG_AID = "aid";
    private static final String ARG_CID = "cid";
    private static final String ARG_TITLE = "title";
    private static final String ARG_PIC = "pic";
    private static final String ARG_OWNER = "owner";
    private static final String ARG_OWNER_MID = "owner_mid";
    private static final String ARG_OWNER_FACE = "owner_face";
    private static final String ARG_SWIPE = "swipe";
    private static final String ARG_EP = "ep_id";
    private static final String ARG_SEASON = "season_id";
    private static final String MSG_RETRY_LIMIT = "播放重试次数已达上限";

    private final Handler handler = new Handler();
    private FeedCard card;
    private PlayerEngine engine;
    private PlayerControls controls;
    private PlayUrlApi playUrlApi;
    private ProgressStore progress;
    private FallbackChain chain = new FallbackChain();
    private RetryPolicy retryPolicy = new RetryPolicy();
    private ExecutorService io;
    private ExecutorService dmIo;
    private ExecutorService actionIo;
    private boolean stopped;
    private boolean resolving;
    private boolean playing;
    private volatile boolean paused;
    private boolean forceFresh;
    private boolean preparedOnce;
    private android.os.PowerManager.WakeLock wakeLock;
    private volatile boolean liked;
    private com.astroptis.bilitv.player.VideoContainer videoFrame;
    private DanmakuView danmakuView;
    private DanmakuSettings danmakuSettings;
    private long danmakuCid;
    private boolean danmakuLoaded;
    private int danmakuGen;
    private PlaybackSettings playbackSettings;
    private View errorCard;
    private TextView errorTitle;
    private java.util.List<com.astroptis.bilitv.api.PlayUrlApi.Part> parts;
    private String partsBvid;
    private int partsGen;
    private long lastRemoteReportMs;
    private boolean swipeMode;
    private String lastApiError;
    private long bangumiSeasonId;
    private int followAttribute = -1;
    private java.util.List<com.astroptis.bilitv.api.BangumiApi.Episode> episodes;
    private boolean ended;
    /** 当前视频是否已收藏（按钮文案与切换用）。 */
    private boolean favorited;
    private boolean coined;
    private boolean addedToView;
    /** 屏幕中上方的操作反馈文本。 */
    private TextView osdView;
    /** 取流/缓冲提示（避免黑屏无反馈）。 */
    private View loadingView;
    private TextView loadingText;
    /** 加载中的顶部信息条（标题 + UP主 / 播放量 / 时长）。 */
    private View loadingHeader;
    private TextView loadingHeaderTitle;
    private TextView loadingHeaderMeta;
    /** 开始切换/准备的时间，用于输出切换耗时。 */
    private long preparedAtMs;
    /** 已经因为登录态失效重试过的 generation（避免死循环）。 */
    private int sessionRetryGen = -1;
    private int generation;
    private int resolveGen = -1;
    private boolean feedFetching;
    private int pendingSwitchDir;
    private FeedApi feedApi;

    private final Runnable heartbeat = new Runnable() {
        @Override public void run() {
            if (engine != null && playing && card != null) {
                progress.save(progressKey(), engine.positionMs());
                long now = System.currentTimeMillis();
                if (now - lastRemoteReportMs > 15000) {
                    lastRemoteReportMs = now;
                    reportWatch();
                }
            }
            handler.postDelayed(this, 5000);
        }
    };

    private void reportWatch() {
        final FeedCard c = card;
        if (c == null) return;
        final long playedSec = engine == null ? 0 : engine.positionMs() / 1000;
        final long aid = c.aid;
        final String bvid = c.bvid;
        final long cid = c.cid;
        final long epId = c.epId;
        final long seasonId = bangumiSeasonId;
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    Account a = TokenStore.get(requireContext());
                    if (a == null) return;
                    if (epId > 0) {
                        WatchHeartbeatApi.reportBangumi(aid, cid, epId, seasonId,
                                a.mid, playedSec);
                    } else {
                        WatchHeartbeatApi.report(aid, bvid, cid, a.mid, playedSec);
                    }
                } catch (Exception ignored) {
                }
            }
        });
    }
    private final Runnable refreshOsd = new Runnable() {
        @Override public void run() {
            if (controls != null && controls.isVisible() && engine != null) {
                controls.update(engine.positionMs(), engine.durationMs(), engine.bufferedMs());
                controls.setClock(nowClockText());
            }
            handler.postDelayed(this, 500);
        }
    };
    private final Runnable prefetchNext = new Runnable() {
        @Override public void run() {
            if (stopped || card == null || io == null) return;
            final com.astroptis.bilitv.api.FeedQueue q = FeedQueueHolder.get();
            q.seekTo(card.bvid);
            final FeedCard next = q.peek(1);
            if (next == null) {
                if ("feed".equals(FeedQueueHolder.getSource())) {
                    final int before = q.size();
                    refillFeed(new Runnable() {
                        @Override public void run() {
                            if (!stopped && q.size() > before) {
                                handler.postDelayed(prefetchNext, 5000);
                            }
                        }
                    });
                }
                return;
            }
            if (HardDecodeStore.isForce480For(card == null ? null : card.bvid)) return;
            // 上一条 + 后面两条一起预取：连续上下切换时也能命中缓存，不用现场拉流
            final FeedCard prev = q.peek(-1);
            if (prev != null && q.cachedStream(prev, FallbackChain.Level.DASH.name()) == null) {
                prefetchCard(prev);
            }
            final FeedCard next2 = q.peek(2);
            if (next2 != null && q.cachedStream(next2, FallbackChain.Level.DASH.name()) == null) {
                prefetchCard(next2);
            }
            if (q.cachedStream(next, FallbackChain.Level.DASH.name()) != null) return;
            prefetchCard(next);
        }
    };

    /** 预取某条视频的流地址；顺便把 cid/aid 回写到卡片，切换时省掉一次 view 请求。 */
    private void prefetchCard(final FeedCard target) {
        final int qn = playbackSettings == null ? 80 : playbackSettings.qn();
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    long cid;
                    long epId = target.epId;
                    long aid = target.aid;
                    if (target.epId > 0) {
                        PlayUrlApi.BangumiRef ref = playUrlApi.resolveBangumi(target.epId);
                        cid = ref.cid;
                        epId = ref.epId;
                        aid = ref.aid;
                        if (target.aid <= 0) target.aid = aid;
                    } else {
                        cid = target.cid > 0 ? target.cid : playUrlApi.ensureCid(target.bvid);
                        if (target.cid <= 0) target.cid = cid;   // 回写，切换时不再请求 view
                    }
                    StreamSource s = epId > 0
                            ? playUrlApi.fetchBangumi(epId, aid, cid, qn,
                                    FallbackChain.Level.DASH)
                            : playUrlApi.fetch(target.bvid, cid, qn,
                                    FallbackChain.Level.DASH);
                    cache(target, s, FallbackChain.Level.DASH.name());
                } catch (Exception ignored) {
                }
            }
        });
    }

    /**
     * 拉取下一页推荐流并去重追加；同一时刻只允许一个补页请求。
     * 每次都用轮转的 fresh_idx 换一批，并过滤掉已见过/已看过的视频；
     * 若这一批全被过滤掉就继续取下一批（最多 3 次），避免「刷不出新视频」。
     */
    private boolean refillFeed(final Runnable after) {
        if (feedFetching) return false;
        feedFetching = true;
        io.execute(new Runnable() {
            @Override public void run() {
                final java.util.List<FeedCard> picked = new java.util.ArrayList<>();
                int lastIdx = FeedQueueHolder.getFeedPage();
                for (int attempt = 0; attempt < 3 && picked.isEmpty(); attempt++) {
                    int freshIdx = com.astroptis.bilitv.api.FeedRotation.nextFreshIdx();
                    lastIdx = freshIdx;
                    java.util.List<FeedCard> batch;
                    try {
                        batch = feedApi.fetchPage(freshIdx,
                                com.astroptis.bilitv.api.FeedRotation.brush());
                    } catch (Exception e) {
                        break;
                    }
                    if (batch == null || batch.isEmpty()) break;
                    for (FeedCard c : batch) {
                        if (c == null || c.bvid == null) continue;
                        if (com.astroptis.bilitv.api.SeenVideos.skip(c.bvid)) continue;
                        if (FeedQueueHolder.get().indexOf(c.bvid) >= 0) continue;
                        picked.add(c);
                    }
                }
                final int feedIdx = lastIdx;
                android.util.Log.i("BiliTV", "feed refill fresh_idx=" + feedIdx
                        + " brush=" + com.astroptis.bilitv.api.FeedRotation.brush()
                        + " picked=" + picked.size());
                handler.post(new Runnable() {
                    @Override public void run() {
                        feedFetching = false;
                        if (stopped) return;
                        if (!picked.isEmpty()) {
                            com.astroptis.bilitv.api.SeenVideos.markAll(picked);
                            FeedQueueHolder.get().offerPageDedup(picked);
                            FeedQueueHolder.setFeedPage(feedIdx);
                        }
                        if (paused) {
                            pendingSwitchDir = 0;
                            return;
                        }
                        if (pendingSwitchDir != 0) {
                            int d = pendingSwitchDir;
                            pendingSwitchDir = 0;
                            doSwitch(d);
                        } else if (after != null) {
                            after.run();
                        }
                    }
                });
            }
        });
        return true;
    }

    private final Runnable danmakuTick = new Runnable() {
        @Override public void run() {
            if (danmakuView != null && engine != null) {
                danmakuView.setTimeMs(engine.positionMs());
            }
            handler.postDelayed(this, 60);
        }
    };

    public static PlayerFragment newInstance(FeedCard c) {
        return newInstance(c, false);
    }

    public static PlayerFragment newInstance(FeedCard c, boolean swipe) {
        PlayerFragment f = new PlayerFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_AID, c.aid);
        b.putString(ARG_BVID, c.bvid);
        b.putLong(ARG_CID, c.cid);
        b.putString(ARG_TITLE, c.title);
        b.putString(ARG_PIC, c.pic);
        b.putString(ARG_OWNER, c.ownerName);
        b.putLong(ARG_OWNER_MID, c.ownerMid);
        b.putString(ARG_OWNER_FACE, c.ownerFace);
        b.putBoolean(ARG_SWIPE, swipe);
        b.putLong(ARG_EP, c.epId);
        b.putLong(ARG_SEASON, c.seasonId);
        f.setArguments(b);
        f.card = c;
        return f;
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        preparedAtMs = System.currentTimeMillis();
        Bundle a = getArguments();
        swipeMode = a != null && a.getBoolean(ARG_SWIPE, false);
        if (card == null) {
            card = new FeedCard();
            if (a != null) {
                card.aid = a.getLong(ARG_AID, 0);
                card.bvid = a.getString(ARG_BVID, "");
                card.cid = a.getLong(ARG_CID, 0);
                card.title = a.getString(ARG_TITLE, "");
                card.pic = a.getString(ARG_PIC, "");
                card.ownerName = a.getString(ARG_OWNER, "");
                card.ownerMid = a.getLong(ARG_OWNER_MID, 0);
                card.ownerFace = a.getString(ARG_OWNER_FACE, "");
                card.epId = a.getLong(ARG_EP, 0);
                card.seasonId = a.getLong(ARG_SEASON, 0);
            }
        }
    }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        stopped = false;
        resolving = false;
        forceFresh = false;
        danmakuLoaded = false;
        danmakuCid = 0;
        danmakuGen++;
        episodes = null;
        bangumiSeasonId = 0;
        partsBvid = null;
        parts = null;
        partsGen++;
        liked = false;
        ended = false;
        feedFetching = false;
        pendingSwitchDir = 0;
        View v = inf.inflate(R.layout.fragment_player, parent, false);
        if (swipeMode) {
            // 首页进入：播放页使用独立推荐刷流，不与首页列表共用队列
            FeedQueueHolder.setSource("feed");
            FeedQueueHolder.get().reset();
            FeedQueueHolder.get().offerPageDedup(
                    java.util.Collections.singletonList(card));
            // 当前这条已看过，避免补流时又被推回来
            com.astroptis.bilitv.api.SeenVideos.mark(card.bvid);
        } else {
            FeedQueueHolder.setSource("list");
            FeedQueueHolder.get().seekTo(card.bvid);
        }
        engine = new PlayerEngine(requireContext());
        engine.setListener(engineListener);
        engine.attach((SurfaceView) v.findViewById(R.id.player_surface));
        videoFrame = v.findViewById(R.id.video_frame);

        playUrlApi = new PlayUrlApi(ApiClient.get());
        feedApi = new FeedApi(ApiClient.get());
        progress = ProgressStore.of(requireContext());
        io = Executors.newSingleThreadExecutor();
        dmIo = Executors.newSingleThreadExecutor();
        actionIo = Executors.newSingleThreadExecutor();
        danmakuView = v.findViewById(R.id.danmaku_view);
        danmakuSettings = DanmakuSettings.of(requireContext());
        danmakuView.setSettings(danmakuSettings);
        danmakuView.setVisibility(danmakuSettings.enabled() ? View.VISIBLE : View.GONE);
        handler.post(danmakuTick);
        playbackSettings = PlaybackSettings.of(requireContext());
        if (HardDecodeStore.isForce480For(card == null ? null : card.bvid)) {
            chain.forceLevel(FallbackChain.Level.HTML5_480);
        }
        errorCard = v.findViewById(R.id.error_card);
        osdView = v.findViewById(R.id.player_osd);
        loadingView = v.findViewById(R.id.player_loading);
        loadingText = v.findViewById(R.id.player_loading_text);
        loadingHeader = v.findViewById(R.id.loading_header);
        loadingHeaderTitle = v.findViewById(R.id.loading_title);
        loadingHeaderMeta = v.findViewById(R.id.loading_meta);
        errorTitle = v.findViewById(R.id.error_title);
        v.findViewById(R.id.error_retry).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { retryPlayback(); }
        });
        v.findViewById(R.id.error_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { exitPlayer(); }
        });

        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        v.requestFocus();
        v.setOnKeyListener(keyListener);
        controls = new PlayerControls(v, controlsActions);

        handler.post(heartbeat);
        handler.postDelayed(refreshOsd, 500);
        return v;
    }

    @Override public void onResume() {
        super.onResume();
        paused = false;
        acquireWakeLock();
        resolveAndPlay();
    }

    @Override public void onPause() {
        super.onPause();
        paused = true;
        pendingSwitchDir = 0;
        if (controls != null) controls.hide();
        releaseWakeLock();
        playing = false;
        if (engine != null && card != null) {
            if (!ended) {
                progress.save(progressKey(), engine.positionMs());
                if (engine.positionMs() > 3000) reportWatch();
            }
            engine.stop();
        }
    }

    @Override public void onDestroyView() {
        stopped = true;
        generation++;
        handler.removeCallbacksAndMessages(null);
        releaseWakeLock();
        if (engine != null) engine.release();
        if (io != null) io.shutdown();
        if (dmIo != null) dmIo.shutdown();
        if (actionIo != null) actionIo.shutdown();
        super.onDestroyView();
    }

    /** 播放页上下键切视频：-1 上一条，+1 下一条。 */
    private void switchTo(final int dir) {
        if (stopped || engine == null || progress == null || io == null) return;
        final com.astroptis.bilitv.api.FeedQueue q = FeedQueueHolder.get();
        q.seekTo(card.bvid);
        if (dir > 0 && q.peek(1) == null && "feed".equals(FeedQueueHolder.getSource())) {
            if (feedFetching) {
                pendingSwitchDir = dir;
                return;
            }
            final int gen = generation;
            refillFeed(new Runnable() {
                @Override public void run() {
                    if (stopped || gen != generation) return;
                    doSwitch(dir);
                }
            });
            return;
        }
        doSwitch(dir);
    }

    private void doSwitch(int dir) {
        if (stopped || engine == null || progress == null) return;
        com.astroptis.bilitv.api.FeedQueue q = FeedQueueHolder.get();
        q.seekTo(card.bvid);
        boolean moved = dir > 0 ? q.next() : q.prev();
        if (!moved) {
            toast(dir > 0 ? "已经是最后一条了" : "已经是第一条了");
            return;
        }
        if (!ended) progress.save(progressKey(), engine.positionMs());
        engine.stop();
        handler.removeCallbacks(prefetchNext);
        if (danmakuView != null) danmakuView.clear();
        danmakuLoaded = false;
        danmakuCid = 0;
        danmakuGen++;
        episodes = null;
        bangumiSeasonId = 0;
        partsBvid = null;
        parts = null;
        partsGen++;
        liked = false;
        favorited = false;
        coined = false;
        addedToView = false;
        ended = false;
        pendingSwitchDir = 0;
        generation++;
        card = q.current();
        preparedAtMs = System.currentTimeMillis();
        followAttribute = -1;
        chain = new FallbackChain();
        if (HardDecodeStore.isForce480For(card == null ? null : card.bvid)) {
            chain.forceLevel(FallbackChain.Level.HTML5_480);
        }
        retryPolicy = new RetryPolicy();
        preparedOnce = false;
        forceFresh = false;
        if (isControlsVisible()) showControls();
        showLoading("正在切换…");
        armWatchdog();
        resolveAndPlay();
    }

    private void schedulePrefetch() {
        handler.removeCallbacks(prefetchNext);
        // 原来等 5 秒才预取，用户前几条快速上下切换时全都命中不了缓存（要现场拉流，卡好几秒）。
        // 改成 600ms 后立刻预取，并同时预取上一条。
        handler.postDelayed(prefetchNext, 600);
    }

    private void loadDanmaku(final long cid) {
        if (danmakuLoaded && danmakuCid == cid) return;
        danmakuCid = cid;
        danmakuLoaded = true;
        final int gen = ++danmakuGen;
        dmIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    List<DanmakuItem> items = DanmakuApi.fetch(cid);
                    // 不做重复合并：所有弹幕按原样式（颜色/滚动·顶部·底部）直接显示
                    final List<com.astroptis.bilitv.danmaku.DanmakuView.Item> prepared =
                            new java.util.ArrayList<>(items.size());
                    for (DanmakuItem it : items) {
                        prepared.add(new com.astroptis.bilitv.danmaku.DanmakuView.Item(
                                it.timeMs, it.text, it.mode, it.color));
                    }
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (stopped || danmakuView == null) return;
                            if (gen != danmakuGen || danmakuCid != cid) return;
                            danmakuView.setItems(prepared);
                        }
                    });
                } catch (Exception ignored) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != danmakuGen) return;
                            danmakuCid = 0;
                            danmakuLoaded = false;
                        }
                    });
                }
            }
        });
    }

    private void sendDanmaku() {
        if (!ensureLogin("发送弹幕")) return;
        final long cid = card.cid;
        final String bvid = card.bvid;
        final long atMs = engine == null ? 0 : engine.positionMs();
        RemoteInputDialog.newInstance("发送弹幕", "",
                new RemoteInputDialog.OnSubmit() {
                    @Override public void onSubmit(final String text) {
                        if (text.isEmpty()) return;
                        actionIo.execute(new Runnable() {
                            @Override public void run() {
                                try {
                                    long sendCid = cid;
                                    if (sendCid <= 0) {
                                        sendCid = card.epId > 0
                                                ? playUrlApi.ensureBangumiCid(card.epId)
                                                : playUrlApi.ensureCid(bvid);
                                    }
                                    if (sendCid <= 0) {
                                        toast("弹幕发送失败：无法获取 cid");
                                        return;
                                    }
                                    TaskOutcome o = DanmakuApi.send(sendCid, bvid, text, atMs, 1);
                                    toast("弹幕：" + TaskRepository.describe(o));
                                    if (o.isSuccessLike()) {
                                        handler.post(new Runnable() {
                                            @Override public void run() {
                                                if (danmakuView != null && engine != null) {
                                                    danmakuView.addLocal(text, engine.positionMs());
                                                }
                                            }
                                        });
                                    }
                                } catch (Exception e) {
                                    toast("弹幕发送失败：" + e.getMessage());
                                }
                            }
                        });
                    }
                }).show(getChildFragmentManager(), "dm-input");
    }

    private void toggleDanmaku() {
        if (danmakuSettings == null) return;
        boolean on = !danmakuSettings.enabled();
        danmakuSettings.setEnabled(on);
        if (danmakuView != null) {
            danmakuView.setVisibility(on ? View.VISIBLE : View.GONE);
        }
        toast(on ? "弹幕已开启" : "弹幕已关闭");
        refreshInteractionLabels();
    }

    private void loadParts(final String bvid) {
        if (bvid.equals(partsBvid) && parts != null) return;
        partsBvid = bvid;
        final int gen = ++partsGen;
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    final java.util.List<com.astroptis.bilitv.api.PlayUrlApi.Part> list =
                            playUrlApi.pages(bvid);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (stopped) return;
                            if (gen != partsGen || !bvid.equals(card.bvid)) return;
                            parts = list;
                        }
                    });
                } catch (Exception ignored) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen == partsGen) partsBvid = null;
                        }
                    });
                }
            }
        });
    }

    private void loadEpisodes(final long seasonId) {
        if (seasonId <= 0 || episodes != null) return;
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    final java.util.List<com.astroptis.bilitv.api.BangumiApi.Episode> list =
                            com.astroptis.bilitv.api.BangumiApi.season(seasonId).episodes;
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (!stopped && bangumiSeasonId == seasonId) episodes = list;
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void showEpisodes() {
        if (episodes == null || episodes.isEmpty()) {
            // 还没加载好就先取一次，取到后直接弹选集
            if (bangumiSeasonId > 0) {
                toast("正在加载选集…");
                loadEpisodesAndShow(bangumiSeasonId);
            } else {
                toast("选集加载中，请稍后再试");
            }
            return;
        }
        String[] titles = new String[episodes.size()];
        for (int i = 0; i < episodes.size(); i++) {
            com.astroptis.bilitv.api.BangumiApi.Episode ep = episodes.get(i);
            titles[i] = ep.title == null || ep.title.isEmpty()
                    ? "第 " + (i + 1) + " 话" : ep.title;
        }
        new android.app.AlertDialog.Builder(requireContext())
                .setTitle("选集")
                .setItems(titles, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        switchEpisode(episodes.get(which), which + 1);
                    }
                })
                .show();
    }

    private void switchEpisode(com.astroptis.bilitv.api.BangumiApi.Episode ep, int index) {
        if (ep == null || ep.epId <= 0 || engine == null) return;
        engine.stop();
        progress.clear(progressKey());
        card.epId = ep.epId;
        card.cid = ep.cid;
        card.aid = ep.aid;
        if (ep.title != null && !ep.title.isEmpty()) card.title = ep.title;
        chain = new FallbackChain();
        if (HardDecodeStore.isForce480For(card == null ? null : card.bvid)) {
            chain.forceLevel(FallbackChain.Level.HTML5_480);
        }
        retryPolicy = new RetryPolicy();
        preparedOnce = false;
        forceFresh = true;
        resolving = false;
        danmakuLoaded = false;
        danmakuCid = 0;
        danmakuGen++;
        generation++;
        if (danmakuView != null) danmakuView.clear();
        if (controls != null) controls.show(card, 0, 0, qualityLabel(), playing);
        resolveAndPlay();
        toast("切换到第 " + index + " 话");
    }

    /** 需要选集但还没加载过：现取一次再弹框。 */
    private void loadEpisodesAndShow(final long seasonId) {
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    final java.util.List<com.astroptis.bilitv.api.BangumiApi.Episode> list =
                            com.astroptis.bilitv.api.BangumiApi.season(seasonId).episodes;
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (stopped || getView() == null) return;
                            episodes = list;
                            showEpisodes();
                        }
                    });
                } catch (final Exception e) {
                    toast("选集加载失败：" + e.getMessage());
                }
            }
        });
    }

    private void showParts() {
        if (parts == null || parts.size() <= 1) {
            toast("单 P 视频，无分 P");
            return;
        }
        String[] titles = new String[parts.size()];
        for (int i = 0; i < parts.size(); i++) {
            titles[i] = "P" + parts.get(i).page + "  " + parts.get(i).title;
        }
        new android.app.AlertDialog.Builder(requireContext())
                .setTitle("选择分 P")
                .setItems(titles, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        switchPart(parts.get(which));
                    }
                })
                .show();
    }

    private void switchPart(com.astroptis.bilitv.api.PlayUrlApi.Part part) {
        if (part == null || engine == null) return;
        engine.stop();
        progress.clear(progressKey());
        card.cid = part.cid;
        chain = new FallbackChain();
        if (HardDecodeStore.isForce480For(card == null ? null : card.bvid)) {
            chain.forceLevel(FallbackChain.Level.HTML5_480);
        }
        retryPolicy = new RetryPolicy();
        preparedOnce = false;
        forceFresh = true;
        generation++;
        liked = false;
        ended = false;
        danmakuLoaded = false;
        danmakuCid = 0;
        danmakuGen++;
        episodes = null;
        bangumiSeasonId = 0;
        partsBvid = null;
        parts = null;
        partsGen++;
        pendingSwitchDir = 0;
        if (danmakuView != null) danmakuView.clear();
        resolveAndPlay();
        toast("切换到 P" + part.page);
    }

    private final PlayerControls.Actions controlsActions = new PlayerControls.Actions() {
        @Override public void onPlayPause() {
            if (playing) pausePlayback();
            else resumePlayback();
        }
        @Override public void onSeekBack() {
            seekBy(-10000);
            if (controls != null && engine != null) {
                controls.update(engine.positionMs(), engine.durationMs());
            }
        }
        @Override public void onSeekForward() {
            seekBy(10000);
            if (controls != null && engine != null) {
                controls.update(engine.positionMs(), engine.durationMs());
            }
        }
        @Override public void onLike() { toggleLike(); }
        @Override public void onCoin() { showCoinDialog(); }
        @Override public void onFavorite() { favorite(); }
        @Override public void onShare() {
            hideControls();
            ((MainActivity) requireActivity()).openShare(card);
        }
        @Override public void onComment() {
            hideControls();
            ((MainActivity) requireActivity()).openComments(card);
        }
        @Override public void onToggleDanmaku() { toggleDanmaku(); }
        @Override public void onSendDanmaku() { sendDanmaku(); }
        @Override public void onQuality() { changeQuality(); }
        @Override public void onVolume() {
            // 夜间模式开着时，这个按钮先负责「退出夜间模式」，避免以为按钮失灵
            if (com.astroptis.bilitv.playback.AudioGain.nightOn(requireContext())) {
                com.astroptis.bilitv.playback.AudioGain.setNightLevel(requireContext(), 0);
                if (engine != null) engine.applyGain();
                if (controls != null) {
                    controls.setVolumeLabel(com.astroptis.bilitv.playback.AudioGain
                            .label(requireContext()));
                }
                toast("已退出夜间模式");
                return;
            }
            int idx = com.astroptis.bilitv.playback.AudioGain.cycle(requireContext());
            if (engine != null) engine.applyGain();
            String label = com.astroptis.bilitv.playback.AudioGain.label(requireContext());
            if (controls != null) controls.setVolumeLabel(label);
            toast("音量：" + label);
        }
        @Override public void onToView() { addToView(); }
        @Override public void onEpisodes() { showEpisodes(); }
        @Override public void onFollow() { toggleFollow(); }
        @Override public void onOpenUp() {
            if (card.ownerMid <= 0) { toast("无法获取 UP 主信息"); return; }
            ((MainActivity) requireActivity()).openUserVideos(card.ownerMid, card.ownerName);
        }
    };

    /** 音量按钮文案：夜间模式优先显示，否则显示增益档位。 */
    private String volumeLabelText() {
        if (com.astroptis.bilitv.playback.AudioGain.nightOn(requireContext())) {
            return "夜间 " + com.astroptis.bilitv.playback.AudioGain.nightLabel(
                    com.astroptis.bilitv.playback.AudioGain.nightLevel(requireContext()));
        }
        return com.astroptis.bilitv.playback.AudioGain.label(requireContext());
    }

    private void showControls() {
        if (controls == null) return;
        controls.show(card, engine == null ? 0 : engine.positionMs(),
                engine == null ? 0 : engine.durationMs(), qualityLabel(), playing);
        controls.setVolumeLabel(volumeLabelText());
        controls.setClock(nowClockText());
        refreshInteractionLabels();
        loadFollowState();
    }

    private void hideControls() {
        if (controls != null) controls.hide();
        if (getView() != null) getView().requestFocus();
    }

    private boolean isControlsVisible() {
        return controls != null && controls.isVisible();
    }

    private String qualityLabel() {
        if (HardDecodeStore.isForce480For(card == null ? null : card.bvid)) return "480P(硬解降级)";
        return playbackSettings == null ? "1080P" : playbackSettings.qnLabel();
    }

    /** 把 qn 数值转成可读的清晰度名。 */
    static String qnLabel(int qn) {
        switch (qn) {
            case 120: return "4K";
            case 116: return "1080P60";
            case 112: return "1080P+";
            case 80: return "1080P";
            case 74: return "720P60";
            case 64: return "720P";
            case 32: return "480P";
            case 16: return "360P";
            default: return qn + "P";
        }
    }

    private void resumePlayback() {
        hideControls();
        if (engine != null) {
            long pos = engine.positionMs();
            long dur = engine.durationMs();
            if (dur > 0 && pos >= dur - 1000) {
                engine.seekTo(0);
                ended = false;
            }
            engine.resume();
        }
        playing = true;
    }

    private void pausePlayback() {
        if (engine != null) engine.pause();
        playing = false;
        showControls();
        if (controls != null) controls.setPlaying(false);
    }

    /** 切换清晰度：按设置循环 qn 并重新拉流。 */
    private void changeQuality() {
        if (playbackSettings == null) return;
        playbackSettings.cycleQn();
        chain = new FallbackChain();
        if (HardDecodeStore.isForce480For(card == null ? null : card.bvid)) {
            chain.forceLevel(FallbackChain.Level.HTML5_480);
        }
        retryPolicy = new RetryPolicy();
        preparedOnce = false;
        forceFresh = true;
        resolving = false;
        generation++;
        if (controls != null) controls.setQuality(qualityLabel());
        toast("清晰度：" + playbackSettings.qnLabel());
        resolveAndPlay();
    }

    private void showCoinDialog() {
        if (!ensureLogin("投币")) return;
        new android.app.AlertDialog.Builder(requireContext())
                .setTitle("投币")
                .setItems(new String[]{"投 1 币", "投 2 币"},
                        new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int which) {
                                coin(which + 1);
                            }
                        })
                .show();
    }

    private void toggleFollow() {
        if (!ensureLogin("关注")) return;
        final long mid = card.ownerMid;
        if (mid <= 0) {
            toast("无法获取 UP 主信息");
            return;
        }
        final boolean target = !com.astroptis.bilitv.api.RelationApi.isFollowing(followAttribute);
        final String bvid = card.bvid;
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    TaskOutcome o = com.astroptis.bilitv.api.FollowApi.modify(mid, target);
                    if (o.isSuccessLike() && bvid.equals(card.bvid)) {
                        followAttribute = target ? 2 : 0;
                        handler.post(new Runnable() {
                            @Override public void run() {
                                if (controls != null && card.ownerMid == mid) {
                                    controls.setFollowText(
                                            com.astroptis.bilitv.api.RelationApi.label(followAttribute));
                                }
                            }
                        });
                    }
                    toast(o.isSuccessLike()
                            ? (target ? "已关注" : "已取消关注")
                            : actionText("已关注", "已经关注过了", o));
                } catch (Exception e) {
                    toast("关注失败：" + e.getMessage());
                }
            }
        });
    }

    private void loadFollowState() {
        final long mid = card == null ? 0 : card.ownerMid;
        if (mid <= 0 || TokenStore.get(requireContext()) == null) {
            if (controls != null) controls.setFollowText("关注");
            return;
        }
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    final int attr = com.astroptis.bilitv.api.RelationApi.attribute(mid);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (card != null && card.ownerMid == mid) {
                                followAttribute = attr;
                                if (controls != null && controls.isVisible()) {
                                    controls.setFollowText(
                                            com.astroptis.bilitv.api.RelationApi.label(attr));
                                }
                            }
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        });
    }

    private String progressKey() {
        FeedCard c = card;
        if (c == null) return "";
        return c.epId > 0 ? "ep" + c.epId : c.bvid;
    }

    private boolean ensureLogin(String action) {
        if (TokenStore.get(requireContext()) != null) return true;
        ((MainActivity) requireActivity()).requireLogin(action);
        return false;
    }

    /**
     * 交互结果文案。注意不要用 TaskRepository.describe()：
     * 那是任务中心的措辞（「领取成功」），点赞/投币用它会显得莫名其妙。
     */
    private static String actionText(String okText, String alreadyText, TaskOutcome o) {
        switch (o.kind) {
            case OK: return okText;
            case ALREADY: return alreadyText;
            case NOT_LOGGED_IN: return "请先登录";
            case RISK: return "操作太频繁，稍后再试";
            default:
                String m = o.message == null || o.message.trim().isEmpty() ? "未知错误" : o.message;
                return "失败：" + m;
        }
    }

    private static String nowClockText() {
        return new java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                .format(new java.util.Date());
    }

    /** 把按钮状态文字刷新到控件上（每次操作成功/切换视频后调用）。 */
    private void refreshInteractionLabels() {
        if (controls == null) return;
        // 按钮上同时显示状态和数量（数量未知时只显示状态）
        controls.setLikeText(withCount(liked ? "已点赞" : "点赞", card.likeCount));
        controls.setFavText(withCount(favorited ? "已收藏" : "收藏", card.favCount));
        controls.setCoinText(withCount(coined ? "已投币" : "投币", card.coinCount));
        controls.setShareText(withCount("分享", card.shareCount));
        controls.setCommentText(withCount("评论", card.replyCount));
        controls.setToViewText(addedToView ? "已加入" : "稍后再看");
        boolean dmOn = danmakuSettings == null || danmakuSettings.enabled();
        controls.setDanmakuText(dmOn ? "弹幕开" : "弹幕关");
        String sig = card.likeCount + "/" + card.coinCount + "/" + card.favCount
                + "/" + card.shareCount + "/" + card.replyCount;
        if (!sig.equals(lastLabelSig)) {
            lastLabelSig = sig;
            android.util.Log.i("BiliTV", "interaction counts like=" + card.likeCount
                    + " coin=" + card.coinCount + " fav=" + card.favCount
                    + " share=" + card.shareCount + " reply=" + card.replyCount);
        }
    }

    /** 「点赞 1.2万」这种：数量未知（0）时只返回动作文字。 */
    private static String withCount(String label, long count) {
        return count > 0 ? label + " " + fmtCount(count) : label;
    }

    private String lastLabelSig = "";

    private void toggleLike() {
        if (card.epId > 0) { toast("番剧暂不支持点赞"); return; }
        if (!ensureLogin("点赞")) return;
        final String bvid = card.bvid;
        final boolean target = !liked;
        toast(target ? "正在点赞…" : "正在取消点赞…");
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    long aid = card.aid;
                    if (aid <= 0) aid = playUrlApi.ensureAid(bvid);
                    if (aid <= 0) { toast("无法获取视频 ID，点赞失败"); return; }
                    TaskOutcome o = InteractionApi.like(aid, target);
                    final boolean ok = o.isSuccessLike();
                    if (ok && bvid.equals(card.bvid)) liked = target;
                    final String msg = ok
                            ? (target ? "已点赞" : "已取消点赞")
                            : actionText("已点赞", "已经点过赞了", o);
                    android.util.Log.i("BiliTV", "like aid=" + aid + " target=" + target
                            + " -> " + o.kind + " " + o.message);
                    if (ok) handler.post(new Runnable() {
                        @Override public void run() { refreshInteractionLabels(); }
                    });
                    toast(msg);
                } catch (Exception e) {
                    toast("点赞失败：" + e.getMessage());
                }
            }
        });
    }

    private void coin(final int multiply) {
        if (card.epId > 0) { toast("番剧暂不支持投币"); return; }
        if (!ensureLogin("投币")) return;
        final String bvid = card.bvid;
        toast("正在投币…");
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    TaskOutcome o = InteractionApi.coin(bvid, multiply, true);
                    final boolean ok = o.isSuccessLike();
                    if (ok && bvid.equals(card.bvid)) coined = true;
                    final String msg = ok
                            ? ("已投 " + multiply + " 币")
                            : actionText("已投币", "这个视频已经投过币了", o);
                    android.util.Log.i("BiliTV", "coin bvid=" + bvid + " mult=" + multiply
                            + " -> " + o.kind + " " + o.message);
                    if (ok) handler.post(new Runnable() {
                        @Override public void run() { refreshInteractionLabels(); }
                    });
                    toast(msg);
                } catch (Exception e) {
                    toast("投币失败：" + e.getMessage());
                }
            }
        });
    }

    /** 收藏：先拉收藏夹列表，弹出选择框（含「已收藏」标记），选中后再收藏/取消。 */
    private void favorite() {
        if (card.epId > 0) { toast("番剧暂不支持收藏"); return; }
        if (!ensureLogin("收藏")) return;
        toast("正在读取收藏夹…");
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    Account a = TokenStore.get(requireContext());
                    final long mid = a == null ? 0 : a.mid;
                    long aid = card.aid;
                    if (aid <= 0) aid = playUrlApi.ensureAid(card.bvid);   // 刷流卡片常常没有 aid
                    if (aid <= 0) { toast("无法获取视频 ID，收藏失败"); return; }
                    final long videoAid = aid;
                    final java.util.List<InteractionApi.Folder> folders =
                            InteractionApi.folders(mid, videoAid);
                    if (folders == null || folders.isEmpty()) { toast("没有可用收藏夹"); return; }
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() == null) return;
                            showFolderPicker(folders, videoAid);
                        }
                    });
                } catch (Exception e) {
                    toast("读取收藏夹失败：" + e.getMessage());
                }
            }
        });
    }

    /** 收藏夹选择框：遥控器上下选，OK 确认，BACK 取消。 */
    private void showFolderPicker(final java.util.List<InteractionApi.Folder> folders,
                                  final long aid) {
        final String[] labels = new String[folders.size()];
        for (int i = 0; i < folders.size(); i++) {
            InteractionApi.Folder f = folders.get(i);
            labels[i] = f.title + "（" + f.count + "）" + (f.contains ? "  ✓已收藏" : "");
        }
        new android.app.AlertDialog.Builder(requireContext())
                .setTitle("选择收藏夹")
                .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        InteractionApi.Folder f = folders.get(which);
                        applyFavorite(aid, f.id, !f.contains);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 在指定收藏夹里收藏（或从那里取消）。 */
    private void applyFavorite(final long aid, final long folder, final boolean wantFav) {
        toast(wantFav ? "正在收藏…" : "正在取消收藏…");
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    TaskOutcome o = wantFav
                            ? InteractionApi.favorite(aid, folder)
                            : InteractionApi.unfavorite(aid, folder);
                    final boolean ok = o.isSuccessLike();
                    if (ok) favorited = wantFav;
                    final String msg = ok
                            ? (wantFav ? "已收藏" : "已取消收藏")
                            : actionText("已收藏", "已经在收藏夹里了", o);
                    android.util.Log.i("BiliTV", "favorite aid=" + aid + " folder=" + folder
                            + " want=" + wantFav + " -> kind=" + o.kind + " msg=" + o.message);
                    if (ok) {
                        handler.post(new Runnable() {
                            @Override public void run() {
                                if (controls != null) {
                                    controls.setFavText(withCount(
                                            favorited ? "已收藏" : "收藏", card.favCount));
                                }
                            }
                        });
                    }
                    toast(msg);
                } catch (Exception e) {
                    toast("收藏失败：" + e.getMessage());
                }
            }
        });
    }

    private void addToView() {
        if (card.epId > 0) { toast("番剧暂不支持稍后再看"); return; }
        if (!ensureLogin("稍后再看")) return;
        final String bvid = card.bvid;
        final boolean wantAdd = !addedToView;
        toast(wantAdd ? "正在添加…" : "正在移除…");
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    long aid = card.aid;
                    if (aid <= 0) aid = playUrlApi.ensureAid(bvid);
                    if (aid <= 0) { toast("无法获取视频 ID"); return; }
                    TaskOutcome o = wantAdd
                            ? InteractionApi.addToView(aid)
                            : InteractionApi.removeFromView(aid);
                    final boolean ok = o.isSuccessLike();
                    if (ok && bvid.equals(card.bvid)) addedToView = wantAdd;
                    final String msg = ok
                            ? (wantAdd ? "已加入稍后再看" : "已从稍后再看移除")
                            : actionText(wantAdd ? "已加入稍后再看" : "已移除",
                                    wantAdd ? "已经在稍后再看里了" : "本来就未加入", o);
                    android.util.Log.i("BiliTV", "toview aid=" + aid + " add=" + wantAdd
                            + " -> " + o.kind + " " + o.message);
                    if (ok) handler.post(new Runnable() {
                        @Override public void run() { refreshInteractionLabels(); }
                    });
                    toast(msg);
                } catch (Exception e) {
                    toast("操作失败：" + e.getMessage());
                }
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void acquireWakeLock() {
        if (wakeLock == null && getContext() != null) {
            android.os.PowerManager pm = (android.os.PowerManager)
                    getContext().getSystemService(android.content.Context.POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(
                        android.os.PowerManager.SCREEN_DIM_WAKE_LOCK, "bilitv:player");
                wakeLock.setReferenceCounted(false);
            }
        }
        if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire();
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
    }

    private void resolveAndPlay() {
        if (stopped || io == null) return;
        if (resolving && resolveGen == generation) return;
        if (!preparedOnce) {
            retryPolicy.reset();
            preparedOnce = true;
        }
        resolving = true;
        if (preparedAtMs <= 0) preparedAtMs = System.currentTimeMillis();
        // 立即给出「加载中」反馈，避免黑屏；同时起看门狗防止无限等待
        showLoading("正在加载…");
        fetchCountsAsync(card);
        armWatchdog();
        final boolean bypassCache = forceFresh;
        forceFresh = false;
        final FeedCard c = card;
        final String level = chain.current().name();
        final int gen = generation;
        final int qn = playbackSettings == null ? 80 : playbackSettings.qn();
        resolveGen = gen;
        if (engine != null) engine.stop();
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    if (gen != generation || c != card) return;
                    final long savedMs = progress.restore(c.epId > 0 ? "ep" + c.epId : c.bvid, null);
                    final boolean bangumi = c.epId > 0;
                    long playCid;
                    long playEpId = c.epId;
                    long playAid = c.aid;
                    long playSeasonId = c.seasonId;
                    if (bangumi) {
                        // 历史里的 id 可能是 ep_id 或 season_id，统一解析为真实 ep/cid/aid
                        PlayUrlApi.BangumiRef ref = playUrlApi.resolveBangumi(c.epId);
                        playCid = ref.cid;
                        playEpId = ref.epId;
                        playAid = ref.aid;
                        if (ref.seasonId > 0) playSeasonId = ref.seasonId;
                    } else {
                        playCid = c.cid > 0 ? c.cid : playUrlApi.ensureCid(c.bvid);
                    }
                    final long cid = playCid;
                    final long epId = playEpId;
                    final long aid = playAid;
                    final long seasonId = playSeasonId;
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (stopped || gen != generation || c != card) return;
                            loadDanmaku(cid);
                            if (!bangumi) loadParts(c.bvid);
                            else { bangumiSeasonId = seasonId; loadEpisodes(seasonId); }
                        }
                    });
                    StreamSource source = null;
                    if (!bypassCache) {
                        String hit = FeedQueueHolder.get().cachedStream(c, level);
                        if (hit != null) source = parseCached(hit);
                    }
                    final boolean cacheHit = source != null;
                    if (source == null) source = fetchFresh(c.bvid, epId, aid, cid, level, qn, c, gen);
                    android.util.Log.i("BiliTV", "switch resolve bvid=" + c.bvid
                            + " cacheHit=" + cacheHit
                            + " cost=" + (System.currentTimeMillis() - preparedAtMs) + "ms");
                    final StreamSource fs = source;
                    // 只有「片源本身有更高清、却没给我们」才算受限；
                    // 老视频最高就 480P 时不该提示（之前会误报，用户以为登录失效）。
                    if (fs != null && fs.qn > 0 && fs.qn <= 32 && qn > 32
                            && fs.maxQn > fs.qn) {
                        handler.post(new Runnable() {
                            @Override public void run() {
                                toast("画质受限：当前 " + qnLabel(fs.qn)
                                        + "（该视频最高 " + qnLabel(fs.maxQn) + "）");
                            }
                        });
                    }
                    final long seekTo = savedMs;
                    if (gen != generation || c != card) return;
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (stopped || engine == null) return;
                            if (gen != generation || c != card) return;
                            if (paused) {
                                resolving = false;
                                hideLoading();
                                return;
                            }
                            if (card.cid <= 0) card.cid = cid;
                            if (card.epId > 0) {
                                card.epId = epId;
                                if (card.aid <= 0) card.aid = aid;
                            }
                            engine.prepare(fs);
                            if (seekTo > 0) engine.seekTo(seekTo);
                            if (isControlsVisible()) engine.pause();
                            resolving = false;
                        }
                    });
                } catch (final Exception e) {
                    final String msg = e.getMessage() == null ? "" : e.getMessage();
                    // access_key / cookie 过期：先同步续期一次，成功就直接重试（每个视频只试一次）
                    boolean refreshed = false;
                    if (sessionRetryGen != gen
                            && (msg.contains("-101") || msg.contains("-658")
                            || msg.contains("not login"))) {
                        sessionRetryGen = gen;
                        if (getContext() != null) {
                            refreshed = com.astroptis.bilitv.net.SessionRefresh
                                    .refreshNow(requireContext());
                        }
                    }
                    final boolean retryWithNewToken = refreshed;
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (stopped) return;
                            if (gen != generation || c != card) return;
                            resolving = false;
                            if (retryWithNewToken) {
                                toast("登录态已续期，正在重试…");
                                forceFresh = true;
                                resolveAndPlay();
                                return;
                            }
                            FeedQueueHolder.get().clearStream(c);
                            lastApiError = msg;
                            handleFailure("所有清晰度均失败：" + msg, false);
                        }
                    });
                }
            }
        });
    }

    private StreamSource fetchFresh(String bvid, long epId, long aid, long cid,
                                    String level, int qn, FeedCard c, int gen) throws Exception {
        StreamSource s;
        if (epId > 0) {
            s = playUrlApi.fetchBangumi(epId, aid, cid, qn,
                    FallbackChain.Level.valueOf(level));
        } else {
            s = playUrlApi.fetch(bvid, cid, qn, FallbackChain.Level.valueOf(level));
        }
        if (gen == generation && c == card) {
            chain.onSuccess();
            cache(c, s, chain.current().name());
        }
        return s;
    }

    private void handleFailure(String exhaustedMessage, boolean renderer) {
        if (stopped) return;
        if (renderer) {
            HardDecodeStore.markFailed(card == null ? null : card.bvid);
            chain.onRendererFailure();
            retryPolicy.onRendererFailure();
            forceFresh = true;
            if (!retryPolicy.canRetry()) {
                showErrorCard(MSG_RETRY_LIMIT);
                return;
            }
            resolveAndPlay();
            return;
        }
        chain.onSourceFailure();
        retryPolicy.onSourceFailure();
        if (chain.exhausted() || chain.isTerminal()) {
            showErrorCard(exhaustedMessage);
            return;
        }
        if (!retryPolicy.canRetry()) {
            showErrorCard(MSG_RETRY_LIMIT);
            return;
        }
        resolveAndPlay();
    }

    private void showLoading(String text) {
        if (loadingView == null) return;
        if (loadingText != null) loadingText.setText(text);
        loadingView.setVisibility(View.VISIBLE);
        showLoadingHeader();
    }

    /** 加载中在顶部显示标题与 UP主/播放量/时长，开始播放后隐藏。 */
    private void showLoadingHeader() {
        if (loadingHeader == null || card == null) return;
        if (loadingHeaderTitle != null) {
            loadingHeaderTitle.setText(card.title == null ? "" : card.title);
        }
        if (loadingHeaderMeta != null) {
            loadingHeaderMeta.setText(buildLoadingMeta());
        }
        loadingHeader.setVisibility(View.VISIBLE);
    }

    private String buildLoadingMeta() {
        StringBuilder sb = new StringBuilder();
        if (card.ownerName != null && !card.ownerName.isEmpty()) {
            sb.append(card.ownerName);
        }
        if (card.viewCount > 0) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append(fmtCount(card.viewCount)).append("播放");
        }
        if (card.danmakuCount > 0) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append(fmtCount(card.danmakuCount)).append("弹幕");
        }
        if (card.duration > 0) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append(String.format(java.util.Locale.US, "%d:%02d",
                    card.duration / 60, card.duration % 60));
        }
        return sb.toString();
    }

    /** 1.2万 / 3.4亿 这类中文计数。 */
    static String fmtCount(long n) {
        if (n >= 100000000L) {
            return String.format(java.util.Locale.US, "%.1f亿", n / 100000000.0);
        }
        if (n >= 10000L) {
            return String.format(java.util.Locale.US, "%.1f万", n / 10000.0);
        }
        return String.valueOf(n);
    }

    /** 后台补取播放量/弹幕数，拿到后刷新顶部信息条。 */
    private void fetchCountsAsync(final FeedCard c) {
        if (c == null || c.bvid == null || c.epId > 0) return;
        if (c.viewCount > 0 && c.danmakuCount > 0 && c.likeCount > 0) return;
        actionIo.execute(new Runnable() {
            @Override public void run() {
                try {
                    PlayUrlApi.ViewInfo info = playUrlApi.viewInfo(c.bvid);
                    if (info.views > 0) c.viewCount = info.views;
                    if (info.danmaku > 0) c.danmakuCount = info.danmaku;
                    if (info.like > 0) c.likeCount = info.like;
                    if (info.coin > 0) c.coinCount = info.coin;
                    if (info.favorite > 0) c.favCount = info.favorite;
                    if (info.share > 0) c.shareCount = info.share;
                    if (info.reply > 0) c.replyCount = info.reply;
                    if (c.aid <= 0 && info.aid > 0) c.aid = info.aid;
                    if (c.cid <= 0 && info.cid > 0) c.cid = info.cid;
                    if (c.duration <= 0 && info.duration > 0) c.duration = info.duration;
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (stopped || c != card) return;
                            if (loadingHeader != null
                                    && loadingHeader.getVisibility() == View.VISIBLE
                                    && loadingHeaderMeta != null) {
                                loadingHeaderMeta.setText(buildLoadingMeta());
                            }
                            // 统计到手后刷新按钮上的数量（点赞 1.2万 / 收藏 3456 …）
                            refreshInteractionLabels();
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void hideLoading() {
        if (loadingView != null) loadingView.setVisibility(View.GONE);
        if (loadingHeader != null) loadingHeader.setVisibility(View.GONE);
        handler.removeCallbacks(loadWatchdog);
    }

    /**
     * 加载看门狗：取流/缓冲超过 15 秒还没有画面就主动降级或提示重试，
     * 避免一直黑屏（原来只会等 ExoPlayer 自己的超时，最长十几秒且没有反馈）。
     */
    private final Runnable loadWatchdog = new Runnable() {
        @Override public void run() {
            if (stopped || playing) return;
            if (paused) return;
            if (errorCard != null && errorCard.getVisibility() == View.VISIBLE) return;
            android.util.Log.i("BiliTV", "load watchdog fired bvid="
                    + (card == null ? "" : card.bvid));
            handleFailure("加载超时（网络较慢）", false);
        }
    };

    private void armWatchdog() {
        handler.removeCallbacks(loadWatchdog);
        handler.postDelayed(loadWatchdog, 15000);
    }

    private void showErrorCard(String message) {
        hideLoading();
        playing = false;
        if (errorCard == null) {
            toast(message);
            exitPlayer();
            return;
        }
        if (errorTitle != null) errorTitle.setText(message);
        errorCard.setVisibility(View.VISIBLE);
        errorCard.requestFocus();
        View retry = errorCard.findViewById(R.id.error_retry);
        if (retry != null) retry.requestFocus();
    }

    private void retryPlayback() {
        if (errorCard != null) errorCard.setVisibility(View.GONE);
        chain = new FallbackChain();
        if (HardDecodeStore.isForce480For(card == null ? null : card.bvid)) {
            chain.forceLevel(FallbackChain.Level.HTML5_480);
        }
        retryPolicy = new RetryPolicy();
        preparedOnce = false;
        forceFresh = true;
        generation++;
        liked = false;
        danmakuLoaded = false;
        danmakuCid = 0;
        danmakuGen++;
        partsBvid = null;
        parts = null;
        partsGen++;
        pendingSwitchDir = 0;
        if (getView() != null) getView().requestFocus();
        resolveAndPlay();
    }

    private static StreamSource parseCached(String blob) {
        try {
            String[] parts = blob.split("\\|", -1);
            StreamSource s = new StreamSource();
            s.kind = StreamSource.Kind.valueOf(parts[0]);
            if (s.kind == StreamSource.Kind.DASH) {
                s.videoUrl = parts[1];
                s.audioUrl = parts.length > 2 && !parts[2].isEmpty() ? parts[2] : null;
            } else {
                s.url = parts[1];
                s.backupUrl = parts.length > 2 && !parts[2].isEmpty() ? parts[2] : null;
            }
            return s;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void cache(FeedCard c, StreamSource s, String level) {
        String blob = s.kind == StreamSource.Kind.DASH
                ? "DASH|" + s.videoUrl + "|" + (s.audioUrl == null ? "" : s.audioUrl)
                : "PROGRESSIVE|" + s.url + "|" + (s.backupUrl == null ? "" : s.backupUrl);
        FeedQueueHolder.get().cacheStream(c, blob, level);
    }

    private final PlayerEngine.Listener engineListener = new PlayerEngine.Listener() {
        @Override public void onReady() {
            retryPolicy.onReady();
            playing = engine != null && engine.isPlaying();
            hideLoading();
            if (preparedAtMs > 0) {
                android.util.Log.i("BiliTV", "switch ready bvid=" + (card == null ? "" : card.bvid)
                        + " after=" + (System.currentTimeMillis() - preparedAtMs) + "ms");
                preparedAtMs = 0;
            }
            if (isControlsVisible()) showControls();
            schedulePrefetch();
        }
        @Override public void onEnded() {
            playing = false;
            ended = true;
            progress.clear(progressKey());
            if (parts != null) {
                for (int i = 0; i + 1 < parts.size(); i++) {
                    if (parts.get(i).cid == card.cid) {
                        switchPart(parts.get(i + 1));
                        return;
                    }
                }
            }
            com.astroptis.bilitv.api.FeedQueue q = FeedQueueHolder.get();
            q.seekTo(card.bvid);
            if (q.peek(1) == null && !"feed".equals(FeedQueueHolder.getSource())) {
                toast("已播完 · BACK 返回列表");
                return;
            }
            switchTo(1);
        }
        @Override public void onPlaybackError(ErrorClassifier.Kind kind, boolean renderer) {
            playing = false;
            FeedQueueHolder.get().clearStream(card);
            String reason = lastApiError != null && !lastApiError.isEmpty()
                    ? lastApiError : "播放器解码/网络错误";
            handleFailure("播放失败：" + reason, renderer);
        }
        @Override public void onVideoSize(int width, int height) {
            if (videoFrame != null && width > 0 && height > 0) {
                videoFrame.setAspectRatio((float) width / (float) height);
            }
        }
    };

    private final View.OnKeyListener keyListener = new View.OnKeyListener() {
        @Override public boolean onKey(View v, int keyCode, KeyEvent event) {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (errorCard != null && errorCard.getVisibility() == View.VISIBLE) {
                if (keyCode == KeyEvent.KEYCODE_BACK) {
                    exitPlayer();
                    return true;
                }
                return false;
            }
            if (isControlsVisible()) return handleControlsKey(keyCode);
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    pausePlayback();
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    switchTo(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    switchTo(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    seekBy(-10000);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    seekBy(10000);
                    return true;
                case KeyEvent.KEYCODE_BACK:
                    exitPlayer();
                    return true;
                case KeyEvent.KEYCODE_MENU:
                    pausePlayback();
                    return true;
                default:
                    return false;
            }
        }
    };

    /** 控件可见时：左右切换按钮，OK 执行，上/BACK/MENU 继续播放。 */
    private boolean handleControlsKey(int keyCode) {
        View focused = getView() == null ? null : getView().findFocus();
        boolean topBar = focused != null
                && (focused.getId() == R.id.ctrl_upname || focused.getId() == R.id.ctrl_follow);
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (topBar) {
                    resumePlayback();
                } else {
                    View up = controls.upTarget();
                    if (up != null) up.requestFocus();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (topBar) {
                    View first = controls.firstButton();
                    if (first != null) first.requestFocus();
                    return true;
                }
                return false;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_MENU:
                resumePlayback();
                return true;
            default:
                return false;
        }
    }

    private void seekBy(long delta) {
        if (engine == null) return;
        long target = Math.max(0, engine.positionMs() + delta);
        if (target < engine.durationMs() - 1000) ended = false;
        engine.seekTo(target);
        if (controls != null) controls.update(target, engine.durationMs());
    }

    private void exitPlayer() {
        if (!isAdded()) return;
        androidx.fragment.app.FragmentManager fm =
                requireActivity().getSupportFragmentManager();
        android.util.Log.i("BiliTV", "exitPlayer backstack=" + fm.getBackStackEntryCount());
        // 必须走 MainActivity.closeImmersive()：它会在 pop 之前设好侧栏抑制窗口，
        // 否则 pop 后系统自动聚焦侧栏第一项会被当成主动切页，直接跳到「推荐」
        ((MainActivity) requireActivity()).closeImmersive();
    }

    private void toast(final String s) {
        handler.post(new Runnable() {
            @Override public void run() {
                if (stopped) return;
                // 优先用屏幕中上方的 OSD：底部 Toast 会被控制条盖住，看起来像「点了没反应」
                if (osdView != null) {
                    osdView.setText(s);
                    osdView.setVisibility(android.view.View.VISIBLE);
                    handler.removeCallbacks(hideOsd);
                    handler.postDelayed(hideOsd, 2200);
                    return;
                }
                if (getContext() != null) {
                    Toast.makeText(getContext(), s, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private final Runnable hideOsd = new Runnable() {
        @Override public void run() {
            if (osdView != null) osdView.setVisibility(android.view.View.GONE);
        }
    };
}
