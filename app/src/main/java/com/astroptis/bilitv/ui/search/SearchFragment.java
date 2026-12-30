package com.astroptis.bilitv.ui.search;

import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.BangumiApi;
import com.astroptis.bilitv.api.FeedCard;
import com.astroptis.bilitv.api.FeedQueueHolder;
import com.astroptis.bilitv.api.SearchApi;
import com.astroptis.bilitv.api.SearchHistory;
import com.astroptis.bilitv.ui.MainActivity;
import com.astroptis.bilitv.ui.focus.ListFocus;
import com.astroptis.bilitv.ui.input.SystemInputDialog;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 分类搜索：视频 / UP主 / 番剧 / 影视，含搜索历史。 */
public class SearchFragment extends Fragment {
    private enum Category { VIDEO, USER, BANGUMI, FILM }

    private final Handler handler = new Handler();
    private ExecutorService io;
    private SearchAdapter adapter;
    private TextView status;
    private TextView keywordView;
    private LinearLayout historyRow;
    private TextView[] catViews;
    private String keyword = "";
    private Category category = Category.VIDEO;
    private int page = 1;
    private int generation;
    private boolean loading;
    private boolean end;
    private RecyclerView listView;
    private int scrollPos;

    public static SearchFragment newInstance() { return new SearchFragment(); }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_search, parent, false);
        status = v.findViewById(R.id.search_status);
        keywordView = v.findViewById(R.id.search_keyword);
        historyRow = v.findViewById(R.id.search_history_row);
        catViews = new TextView[]{
                v.findViewById(R.id.cat_video),
                v.findViewById(R.id.cat_user),
                v.findViewById(R.id.cat_bangumi),
                v.findViewById(R.id.cat_film)
        };
        RecyclerView list = v.findViewById(R.id.search_results);
        listView = list;
        loading = false;
        list.setLayoutManager(new GridLayoutManager(getContext(), 3));
        ListFocus.prepare(list);
        if (adapter == null) adapter = new SearchAdapter();
        list.setAdapter(adapter);
        adapter.setListener(new SearchAdapter.Listener() {
            @Override public void onVideo(FeedCard card) {
                FeedQueueHolder.setSource("list");
                FeedQueueHolder.get().reset();
                FeedQueueHolder.get().offerPage(
                        java.util.Collections.singletonList(card));
                ((MainActivity) requireActivity()).openPlayer(card, false);
            }
            @Override public void onMedia(SearchApi.Media media) {
                openMedia(media);
            }
            @Override public void onUser(SearchApi.User user) {
                ((MainActivity) requireActivity()).openUserVideos(user.mid, user.uname);
            }
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                GridLayoutManager lm = (GridLayoutManager) rv.getLayoutManager();
                scrollPos = ListFocus.firstVisible(rv);
                if (lm.findLastVisibleItemPosition() >= adapter.count() - 3) loadMore();
            }
        });
        keywordView.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { askKeyword(); }
        });
        catViews[0].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { switchCategory(Category.VIDEO); }
        });
        catViews[1].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { switchCategory(Category.USER); }
        });
        catViews[2].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { switchCategory(Category.BANGUMI); }
        });
        catViews[3].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { switchCategory(Category.FILM); }
        });
        io = Executors.newSingleThreadExecutor();
        selectCategory(category);
        renderHistory();
        if (((MainActivity) requireActivity()).skipContentFocus()) {
            // 用户正在操作左侧导航栏，不抢焦点
        } else if (adapter.count() > 0) {
            // 从播放页/UP 主页返回：焦点回到刚才那张卡片，而不是搜索框
            ListFocus.restore(list, scrollPos, adapter.count(), false);
        } else {
            keywordView.requestFocus();
        }
        return v;
    }

    private void renderHistory() {
        if (historyRow == null || getContext() == null) return;
        historyRow.removeAllViews();
        List<String> history = SearchHistory.get(requireContext());
        if (history.isEmpty()) {
            historyRow.setVisibility(View.GONE);
            return;
        }
        historyRow.setVisibility(View.VISIBLE);
        for (final String kw : history) {
            TextView chip = new TextView(requireContext());
            chip.setText(kw);
            chip.setTextColor(0xFFFFFFFF);
            chip.setTextSize(15);
            chip.setBackgroundResource(R.drawable.capsule_bg);
            chip.setFocusable(true);
            chip.setFocusableInTouchMode(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = 12;
            chip.setLayoutParams(lp);
            chip.setPadding(24, 10, 24, 10);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) {
                    keyword = kw;
                    keywordView.setText(kw);
                    reload();
                }
            });
            historyRow.addView(chip);
        }
        TextView clear = new TextView(requireContext());
        clear.setText("清空");
        clear.setTextColor(0xFF888888);
        clear.setTextSize(15);
        clear.setFocusable(true);
        clear.setFocusableInTouchMode(true);
        clear.setPadding(24, 10, 24, 10);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                SearchHistory.clear(requireContext());
                renderHistory();
            }
        });
        historyRow.addView(clear);
    }

    private void askKeyword() {
        SystemInputDialog.show(requireContext(), "搜索关键词", keyword,
                new SystemInputDialog.OnSubmit() {
                    @Override public void onSubmit(String text) {
                        keyword = text;
                        keywordView.setText(text);
                        reload();
                    }
                });
    }

    private void switchCategory(Category c) {
        if (category == c) return;
        category = c;
        selectCategory(c);
        reload();
    }

    private void selectCategory(Category c) {
        Category[] order = {Category.VIDEO, Category.USER, Category.BANGUMI, Category.FILM};
        for (int i = 0; i < order.length; i++) {
            catViews[i].setSelected(order[i] == c);
        }
    }

    private void reload() {
        generation++;
        adapter.clear();
        page = 1;
        end = false;
        loading = false;
        scrollPos = 0;
        if (!keyword.isEmpty()) loadMore();
    }

    private void loadMore() {
        if (loading || end || io == null || keyword.isEmpty()) return;
        loading = true;
        status.setFocusable(false);
        status.setOnClickListener(null);
        status.setText("搜索中…");
        final int gen = generation;
        final int requestPage = page;
        final Category cat = category;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final List<?> items = fetch(cat, requestPage);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation || getView() == null) return;
                            loading = false;
                            if (items.isEmpty()) {
                                end = true;
                                status.setText(adapter.count() == 0 ? "没有结果" : "已加载全部");
                                return;
                            }
                            page = requestPage + 1;
                            if (requestPage == 1) {
                                SearchHistory.add(requireContext(), keyword);
                                renderHistory();
                            }
                            adapter.append(items);
                            status.setText("");
                            if (requestPage == 1
                                    && !((MainActivity) requireActivity()).skipContentFocus()) {
                                ListFocus.focusItem(listView, 0);
                            }
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation) return;
                            loading = false;
                            if (getView() == null) return;
                            status.setText("搜索失败：" + e.getMessage() + "（按 OK 重试）");
                            status.setFocusable(true);
                            status.setFocusableInTouchMode(true);
                            status.setOnClickListener(new View.OnClickListener() {
                                @Override public void onClick(View v) { loadMore(); }
                            });
                            if (adapter.count() == 0) status.requestFocus();
                        }
                    });
                }
            }
        });
    }

    private List<?> fetch(Category cat, int p) throws Exception {
        switch (cat) {
            case USER:
                return SearchApi.searchUsers(keyword, p);
            case BANGUMI:
                return SearchApi.searchMedia(keyword, p, true);
            case FILM:
                return SearchApi.searchMedia(keyword, p, false);
            default:
                return SearchApi.search(keyword, p);
        }
    }

    private void openMedia(final SearchApi.Media media) {
        status.setText("正在获取剧集…");
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final BangumiApi.Episode ep = BangumiApi.firstEpisode(media.seasonId);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() == null) return;
                            FeedCard card = new FeedCard();
                            card.epId = ep.epId;
                            card.cid = ep.cid;
                            card.aid = ep.aid;
                            card.seasonId = media.seasonId;
                            card.title = media.title;
                            card.pic = media.cover;
                            card.duration = (int) ep.duration;
                            FeedQueueHolder.setSource("list");
                            FeedQueueHolder.get().reset();
                            FeedQueueHolder.get().offerPage(
                                    java.util.Collections.singletonList(card));
                            ((MainActivity) requireActivity()).openPlayer(card, false);
                            status.setText("");
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() != null) status.setText("打开失败：" + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    @Override public void onDestroyView() {
        handler.removeCallbacksAndMessages(null);
        if (io != null) io.shutdown();
        super.onDestroyView();
    }
}
