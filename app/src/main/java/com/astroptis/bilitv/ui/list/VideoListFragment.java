package com.astroptis.bilitv.ui.list;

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
import com.astroptis.bilitv.api.FeedCard;
import com.astroptis.bilitv.api.FeedQueueHolder;
import com.astroptis.bilitv.api.InteractionApi;
import com.astroptis.bilitv.api.SearchApi;
import com.astroptis.bilitv.api.VideoListApi;
import com.astroptis.bilitv.store.Account;
import com.astroptis.bilitv.store.TokenStore;
import com.astroptis.bilitv.ui.MainActivity;
import com.astroptis.bilitv.ui.focus.ListFocus;
import com.astroptis.bilitv.ui.home.FeedAdapter;
import com.astroptis.bilitv.ui.input.RemoteInputDialog;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 通用视频列表：搜索 / 历史 / 收藏 / 稍后再看。 */
public class VideoListFragment extends Fragment {
    public enum Mode { SEARCH, HISTORY, FAV, TOVIEW }

    private static final String ARG_MODE = "mode";
    private static final String ARG_KEYWORD = "keyword";

    private final Handler handler = new Handler();
    private ExecutorService io;
    private FeedAdapter adapter;
    private TextView title;
    private TextView status;
    private TextView searchButton;
    private Mode mode;
    private String keyword = "";
    private int page = 1;
    private boolean loading;
    private boolean end;
    private int generation;
    private int inFlightGen = -1;
    private long favFolder;
    private RecyclerView listView;
    private int scrollPos;

    public static VideoListFragment newInstance(Mode mode, String keyword) {
        VideoListFragment f = new VideoListFragment();
        Bundle b = new Bundle();
        b.putString(ARG_MODE, mode.name());
        b.putString(ARG_KEYWORD, keyword == null ? "" : keyword);
        f.setArguments(b);
        return f;
    }

    /** 当前列表模式（供侧栏高亮使用）。 */
    public Mode mode() { return mode; }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_list, parent, false);
        Bundle a = getArguments();
        mode = Mode.valueOf(a == null ? "SEARCH" : a.getString(ARG_MODE, "SEARCH"));
        keyword = a == null ? "" : a.getString(ARG_KEYWORD, "");
        title = v.findViewById(R.id.list_title);
        status = v.findViewById(R.id.list_status);
        searchButton = v.findViewById(R.id.list_search);
        title.setText(titleOf());

        RecyclerView list = v.findViewById(R.id.list_items);
        listView = list;
        loading = false;
        list.setLayoutManager(new GridLayoutManager(getContext(), 3));
        ListFocus.prepare(list);
        if (adapter == null) adapter = new FeedAdapter();
        list.setAdapter(adapter);
        ListFocus.attachCoverPrefetch(list, adapter);
        adapter.setOnOpen(new FeedAdapter.OnOpen() {
            @Override public void open(FeedCard card) {
                android.util.Log.i("BiliTV", "list open bvid=" + card.bvid + " ep=" + card.epId
                        + " aid=" + card.aid + " title=" + card.title);
                FeedQueueHolder.get().seekTo(card.bvid);
                ((MainActivity) requireActivity()).openPlayer(card);
            }
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                GridLayoutManager lm = (GridLayoutManager) rv.getLayoutManager();
                scrollPos = ListFocus.firstVisible(rv);
                if (lm.findLastVisibleItemPosition() >= adapter.count() - 3) loadMore();
            }
        });

        searchButton.setVisibility(mode == Mode.SEARCH ? View.VISIBLE : View.GONE);
        searchButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { askKeyword(); }
        });

        io = Executors.newSingleThreadExecutor();
        if (adapter.count() > 0) {
            // 从播放页返回：保留原列表与位置，焦点回到刚才那张卡片
            status.setVisibility(View.GONE);
            ListFocus.restore(list, scrollPos, adapter.count(),
                    ((MainActivity) requireActivity()).skipContentFocus());
        } else if (mode == Mode.SEARCH && keyword.isEmpty()) {
            askKeyword();
        } else {
            loadMore();
        }
        return v;
    }

    private String titleOf() {
        switch (mode) {
            case HISTORY: return "观看历史";
            case FAV: return "我的收藏";
            case TOVIEW: return "稍后再看 · 菜单键移除选中";
            default: return keyword.isEmpty() ? "搜索" : "搜索 · " + keyword;
        }
    }

    /** 稍后再看：用菜单键把当前聚焦的条目移除。返回 true 表示已处理。 */
    public boolean removeFocusedFromToView() {
        if (mode != Mode.TOVIEW || listView == null || io == null || adapter == null) return false;
        android.view.View focused = listView.findFocus();
        if (focused == null) return false;
        RecyclerView.ViewHolder vh = listView.findContainingViewHolder(focused);
        if (vh == null) return false;
        final int pos = vh.getAdapterPosition();
        final FeedCard card = adapter.item(pos);
        if (card == null) return false;
        status.setText("正在移除…");
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    long aid = card.aid;
                    if (aid <= 0) {
                        aid = new com.astroptis.bilitv.api.PlayUrlApi(
                                com.astroptis.bilitv.net.ApiClient.get()).ensureAid(card.bvid);
                    }
                    final com.astroptis.bilitv.api.TaskOutcome o =
                            aid <= 0 ? null : InteractionApi.removeFromView(aid);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() == null) return;
                            if (o != null && o.isSuccessLike()) {
                                adapter.removeAt(pos);
                                android.util.Log.i("BiliTV", "toview removed pos=" + pos
                                        + " remain=" + adapter.count());
                                status.setText(adapter.count() == 0 ? "稍后再看已清空" : "已移除");
                            } else {
                                status.setText("移除失败："
                                        + (o == null ? "无法获取视频 ID" : o.message));
                            }
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() != null) status.setText("移除失败：" + e.getMessage());
                        }
                    });
                }
            }
        });
        return true;
    }

    private void askKeyword() {
        com.astroptis.bilitv.ui.input.SystemInputDialog.show(
                requireContext(), "搜索关键词", keyword,
                new com.astroptis.bilitv.ui.input.SystemInputDialog.OnSubmit() {
                    @Override public void onSubmit(String text) {
                        keyword = text;
                        page = 1;
                        end = false;
                        generation++;
                        scrollPos = 0;
                        adapter.clear();
                        loading = false;
                        if (title != null) title.setText(titleOf());
                        loadMore();
                    }
                });
    }

    private void loadMore() {
        if (loading || end || io == null) return;
        if (mode == Mode.SEARCH && keyword.isEmpty()) return;
        if (page == 1) generation++;
        loading = true;
        status.setFocusable(false);
        status.setOnClickListener(null);
        status.setText("加载中…");
        final int gen = generation;
        inFlightGen = gen;
        final int requestPage = page;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final List<FeedCard> cards = fetch(requestPage);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation) {
                                if (inFlightGen == gen) loading = false;
                                return;
                            }
                            if (getView() == null) {
                                loading = false;
                                return;
                            }
                            loading = false;
                            if (cards.isEmpty()) {
                                end = true;
                                status.setText(adapter.count() == 0 ? "没有结果" : "已加载全部");
                                return;
                            }
                            page = requestPage + 1;
                            if (requestPage == 1) {
                                adapter.submit(cards);
                                FeedQueueHolder.setSource("list");
                                FeedQueueHolder.get().reset();
                                FeedQueueHolder.get().offerPage(cards);
                                status.setText("");
                                scrollPos = 0;
                                if (!((MainActivity) requireActivity()).skipContentFocus()) {
                                    ListFocus.focusItem(listView, 0);
                                }
                            } else {
                                adapter.append(cards);
                                FeedQueueHolder.get().offerPage(cards);
                                status.setText("");
                            }
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation) {
                                if (inFlightGen == gen) loading = false;
                                return;
                            }
                            loading = false;
                            if (getView() == null) return;
                            if (mode == Mode.SEARCH && keyword.isEmpty()) return;
                            status.setText("加载失败：" + e.getMessage() + "（按 OK 重试）");
                            status.setFocusable(true);
                            status.setFocusableInTouchMode(true);
                            status.setOnClickListener(new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    end = false;
                                    loadMore();
                                }
                            });
                            if (adapter.count() == 0) status.requestFocus();
                        }
                    });
                }
            }
        });
    }

    private List<FeedCard> fetch(int requestPage) throws Exception {
        switch (mode) {
            case HISTORY:
                return VideoListApi.history(requestPage);
            case TOVIEW:
                return VideoListApi.toView(requestPage);
            case FAV:
                if (favFolder == 0) {
                    Account a = TokenStore.get(requireContext());
                    long mid = a == null ? 0 : a.mid;
                    favFolder = InteractionApi.defaultFavFolder(mid);
                    if (favFolder == 0) throw new IllegalStateException("没有收藏夹");
                }
                return VideoListApi.favorites(favFolder, requestPage);
            default:
                return SearchApi.search(keyword, requestPage);
        }
    }

    @Override public void onDestroyView() {
        generation++;
        handler.removeCallbacksAndMessages(null);
        if (io != null) io.shutdown();
        super.onDestroyView();
    }
}
