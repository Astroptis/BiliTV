package com.astroptis.bilitv.ui.home;

import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.FallbackChain;
import com.astroptis.bilitv.api.PlayUrlApi;
import com.astroptis.bilitv.api.PopularApi;
import com.astroptis.bilitv.api.StreamSource;
import com.astroptis.bilitv.playback.PlaybackSettings;
import com.astroptis.bilitv.api.FeedCard;
import com.astroptis.bilitv.api.FeedQueueHolder;
import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.ui.MainActivity;
import com.astroptis.bilitv.ui.MenuRefreshable;
import com.astroptis.bilitv.ui.focus.ListFocus;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import okhttp3.OkHttpClient;

public class HomeFragment extends Fragment implements MenuRefreshable {
    private static final int MAX_CONSECUTIVE_FAILURES = 3;

    private final Handler handler = new Handler();
    private final Runnable preloadRunnable = new Runnable() {
        @Override public void run() {
            final FeedCard c = pendingPreload;
            if (c == null || stopped || io == null || c.epId > 0) return;
            if (FeedQueueHolder.get().cachedStream(c, "DASH") != null) return;
            final int qn = playbackSettings == null ? 80 : playbackSettings.qn();
            io.execute(new Runnable() {
                @Override public void run() {
                    try {
                        long cid = c.cid > 0 ? c.cid : preloadApi.ensureCid(c.bvid);
                        StreamSource s = preloadApi.fetch(c.bvid, cid, qn,
                                FallbackChain.Level.DASH);
                        String blob = "DASH|" + s.videoUrl + "|"
                                + (s.audioUrl == null ? "" : s.audioUrl);
                        FeedQueueHolder.get().cacheStream(c, blob, "DASH");
                    } catch (Exception ignored) {
                    }
                }
            });
        }
    };
    private ExecutorService io;
    private PopularApi api;
    private OkHttpClient client;
    private FeedAdapter adapter;
    private FocusKeeper focusKeeper;
    private TextView status;
    /** 右上角时钟（替代原来的刷新按钮）。 */
    private TextView clock;
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            if (clock == null || stopped) return;
            clock.setText(new java.text.SimpleDateFormat("HH:mm",
                    java.util.Locale.getDefault()).format(new java.util.Date()));
            handler.postDelayed(this, 20000);
        }
    };
    private int nextPage = 1;
    private int generation;
    private int consecutiveFailures;
    private boolean loading;
    private boolean stopped;
    private boolean noMore;
    private int refreshCycle = 1;
    private static java.util.List<FeedCard> sCache;
    private static int sNextPage = 1;
    private static int sRefreshCycle = 1;
    private static int sScrollPos;
    private PlayUrlApi preloadApi;
    private PlaybackSettings playbackSettings;
    private FeedCard pendingPreload;

    public static HomeFragment newInstance() { return new HomeFragment(); }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        stopped = false;
        loading = false;
        noMore = false;
        generation++;
        View v = inf.inflate(R.layout.fragment_home, parent, false);
        status = v.findViewById(R.id.feed_status);
        RecyclerView list = v.findViewById(R.id.feed_list);
        list.setLayoutManager(new GridLayoutManager(getContext(), 3));
        ListFocus.prepare(list);

        if (adapter == null) {
            adapter = new FeedAdapter();
            focusKeeper = new FocusKeeper(0);
            list.setAdapter(adapter);
        } else {
            list.setAdapter(adapter);
            focusKeeper.setSize(adapter.count());
        }
        // 提前把下一屏的封面解进内存缓存
        ListFocus.attachCoverPrefetch(list, adapter);

        adapter.setOnOpen(new FeedAdapter.OnOpen() {
            @Override public void open(FeedCard card) {
                ((MainActivity) requireActivity()).openPlayer(card, true);
            }
        });
        clock = v.findViewById(R.id.home_clock);
        startClock();
        adapter.setOnFocusCard(new FeedAdapter.OnFocusCard() {
            @Override public void onFocus(FeedCard card) {
                pendingPreload = card;
                handler.removeCallbacks(preloadRunnable);
                handler.postDelayed(preloadRunnable, 900);
            }
        });
        client = ApiClient.get();
        preloadApi = new PlayUrlApi(client);
        playbackSettings = PlaybackSettings.of(requireContext());

        io = Executors.newSingleThreadExecutor();

        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                GridLayoutManager lm = (GridLayoutManager) rv.getLayoutManager();
                int last = lm.findLastVisibleItemPosition();
                focusKeeper.remember(lm.findFirstVisibleItemPosition());
                sScrollPos = lm.findFirstVisibleItemPosition();
                if (adapter.count() > 0 && last >= adapter.count() - 3) loadMore();
            }
        });

        // 菜单键由 MainActivity 统一分发（MenuRefreshable），
        // 这里不再让页面根布局可聚焦，否则按右键会停在整页而不是第一张卡片
        v.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View view, int keyCode, android.view.KeyEvent event) {
                if (event.getAction() == android.view.KeyEvent.ACTION_DOWN
                        && keyCode == android.view.KeyEvent.KEYCODE_MENU) {
                    refresh();
                    return true;
                }
                return false;
            }
        });

        if (adapter.count() == 0 && sCache != null && !sCache.isEmpty()) {
            // 切回首页：恢复上次内容与分页，不重新加载
            nextPage = sNextPage;
            refreshCycle = sRefreshCycle;
            adapter.submit(new java.util.ArrayList<>(sCache));
            focusKeeper.setSize(adapter.count());
            focusKeeper.remember(Math.min(sScrollPos, adapter.count() - 1));
            status.setVisibility(View.GONE);
            list.scrollToPosition(Math.min(sScrollPos, adapter.count() - 1));
            restoreFocus();
            runDailyHeartbeat();
        } else if (adapter.count() == 0) {
            loadInitial();
        } else {
            status.setVisibility(View.GONE);
            restoreFocus();
            runDailyHeartbeat();
        }
        return v;
    }

    @Override public void onResume() {
        super.onResume();
    }

    private void startClock() {
        handler.removeCallbacks(clockTick);
        clockTick.run();
    }

    /** 菜单键/刷新按钮：换一批推荐内容（轮换 popular 分页，避免每次都看到同样的内容）。 */
    public void refreshFromMenu() { refresh(); }

    @Override public void onMenuRefresh() { refresh(); }

    private void refresh() {
        if (loading) return;
        generation++;
        adapter.clear();
        sCache = null;
        // 刷新后从头开始浏览，否则焦点会留在旧的第 N 张卡片所在的越界位置
        if (focusKeeper != null) focusKeeper.remember(0);
        refreshCycle = refreshCycle >= 20 ? 1 : refreshCycle + 1;
        nextPage = refreshCycle;
        noMore = false;
        consecutiveFailures = 0;
        status.setText("刷新中…");
        status.setVisibility(View.VISIBLE);
        loadInitial();
    }

    private void loadInitial() {
        if (loading || stopped || (adapter != null && adapter.count() > 0)) return;
        final int gen = generation;
        final int page = nextPage;
        loading = true;
        status.setText("加载中…");
        status.setOnClickListener(null);
        status.setVisibility(View.VISIBLE);
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final List<FeedCard> cards = fetchFeed(page);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation || stopped || getView() == null) return;
                            loading = false;
                            if (cards == null || cards.isEmpty()) {
                                showFailure(new IllegalStateException("推荐流为空"));
                                return;
                            }
                            nextPage = page + 1;
                            consecutiveFailures = 0;
                            noMore = false;
                            adapter.submit(cards);
                            sCache = new java.util.ArrayList<>(cards);
                            sNextPage = nextPage;
                            sRefreshCycle = refreshCycle;
                            sScrollPos = 0;
                            focusKeeper.setSize(adapter.count());
                            focusKeeper.onAdapterDataChanged();
                            status.setVisibility(View.GONE);
                            restoreFocus();
                            runDailyHeartbeat();
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation || stopped || getView() == null) return;
                            loading = false;
                            showFailure(e);
                        }
                    });
                }
            }
        });
    }

    /**
     * 首页推荐流：优先用**个性化推荐**（网页首页那条 rcmd），拿不到再退回热门。
     *
     * 之前首页直接用 `x/web-interface/popular`（全站热门），内容固定、跟你看过什么无关，
     * 表现就是「老是那批视频」。rcmd 会参考账号兴趣，并且配合 fresh_idx/brush 每页都换。
     */
    private List<FeedCard> fetchFeed(int page) throws Exception {
        try {
            com.astroptis.bilitv.api.FeedApi feed =
                    new com.astroptis.bilitv.api.FeedApi(com.astroptis.bilitv.net.ApiClient.get());
            List<FeedCard> cards = feed.fetchPage(page, 0);
            if (cards != null && !cards.isEmpty()) {
                android.util.Log.i("BiliTV", "home feed source=rcmd page=" + page
                        + " count=" + cards.size());
                return cards;
            }
            android.util.Log.i("BiliTV", "home feed rcmd empty page=" + page + ", fallback popular");
        } catch (Exception e) {
            android.util.Log.i("BiliTV", "home feed rcmd failed page=" + page + ": "
                    + e.getMessage() + ", fallback popular");
        }
        List<FeedCard> fallback = PopularApi.page(page);
        android.util.Log.i("BiliTV", "home feed source=popular page=" + page
                + " count=" + (fallback == null ? 0 : fallback.size()));
        return fallback;
    }

    private void loadMore() {
        if (loading || stopped || noMore || adapter == null || adapter.count() == 0) return;
        final int gen = generation;
        final int page = nextPage;
        loading = true;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final List<FeedCard> cards = fetchFeed(page);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation || stopped || getView() == null) return;
                            loading = false;
                            if (cards == null || cards.isEmpty()) {
                                noMore = true;
                                return;
                            }
                            nextPage = page + 1;
                            consecutiveFailures = 0;
                            adapter.append(cards);
                            if (sCache != null) sCache.addAll(cards);
                            focusKeeper.setSize(adapter.count());
                            maybeLoadMore();
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation || stopped || getView() == null) return;
                            loading = false;
                            consecutiveFailures++;
                            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) noMore = true;
                        }
                    });
                }
            }
        });
    }

    private void maybeLoadMore() {
        final View v = getView();
        if (v == null) return;
        final RecyclerView list = v.findViewById(R.id.feed_list);
        list.post(new Runnable() {
            @Override public void run() {
                if (stopped || loading || noMore || adapter == null || adapter.count() == 0) {
                    return;
                }
                GridLayoutManager lm = (GridLayoutManager) list.getLayoutManager();
                if (lm == null) return;
                if (lm.findLastVisibleItemPosition() >= adapter.count() - 3) loadMore();
            }
        });
    }

    private void showFailure(Exception e) {
        if (status == null) return;
        status.setText("加载失败：" + e.getMessage() + "，按 OK 重试");
        status.setVisibility(View.VISIBLE);
        status.setFocusable(true);
        status.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { loadInitial(); }
        });
    }

    private void runDailyHeartbeat() {
        if (!isAdded()) return;
        final com.astroptis.bilitv.store.Account account =
                com.astroptis.bilitv.store.TokenStore.get(requireContext());
        if (account == null) return;
        final com.astroptis.bilitv.task.Heartbeat.DayPrefs prefs =
                com.astroptis.bilitv.task.Heartbeat.prefs(requireContext());
        final String today = com.astroptis.bilitv.task.Heartbeat.today();
        if (!com.astroptis.bilitv.task.Heartbeat.shouldRun(prefs, today)) return;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    com.astroptis.bilitv.task.Heartbeat.runOnce(client, account.sessdata);
                    com.astroptis.bilitv.task.Heartbeat.markRun(prefs, today);
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void restoreFocus() {
        final View v = getView();
        if (v == null) return;
        final RecyclerView list = v.findViewById(R.id.feed_list);
        final int pos = focusKeeper.restore();
        list.post(new Runnable() {
            @Override public void run() {
                if (stopped || getView() == null) return;
                list.scrollToPosition(pos);
                if (((MainActivity) requireActivity()).skipContentFocus()) return;
                RecyclerView.ViewHolder vh = list.findViewHolderForAdapterPosition(pos);
                if (vh != null && vh.itemView.isFocusable()) {
                    vh.itemView.requestFocus();
                    return;
                }
                com.astroptis.bilitv.ui.focus.ListFocus.focusItem(list, pos);
            }
        });
    }

    @Override public void onDestroyView() {
        generation++;
        stopped = true;
        handler.removeCallbacks(preloadRunnable);
        handler.removeCallbacksAndMessages(null);
        if (io != null) {
            io.shutdown();
            io = null;
        }
        status = null;
        clock = null;
        super.onDestroyView();
    }
}
