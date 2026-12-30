package com.astroptis.bilitv.ui.dynamic;

import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.DynamicApi;
import com.astroptis.bilitv.api.FeedCard;
import com.astroptis.bilitv.api.FeedQueueHolder;
import com.astroptis.bilitv.ui.MainActivity;
import com.astroptis.bilitv.ui.MenuRefreshable;
import com.astroptis.bilitv.ui.focus.ListFocus;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DynamicFragment extends Fragment implements MenuRefreshable {
    private final Handler handler = new Handler();
    private ExecutorService io;
    private DynamicAdapter adapter;
    private TextView status;
    private int page = 1;
    private boolean loading;
    private boolean end;
    private RecyclerView listView;
    private int scrollPos;
    private int generation;

    public static DynamicFragment newInstance() { return new DynamicFragment(); }

    @Override public void onMenuRefresh() {
        if (loading) return;
        adapter.clear();
        page = 1;
        end = false;
        scrollPos = 0;
        loading = false;
        loadMore();
    }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_dynamic, parent, false);
        loading = false;
        generation++;
        status = v.findViewById(R.id.dyn_status);
        RecyclerView list = v.findViewById(R.id.dyn_list);
        listView = list;
        list.setLayoutManager(new LinearLayoutManager(getContext()));
        ListFocus.prepare(list);
        if (adapter == null) adapter = new DynamicAdapter();
        list.setAdapter(adapter);
        ListFocus.attachCoverPrefetch(list, adapter);
        adapter.setOnOpen(new DynamicAdapter.OnOpen() {
            @Override public void open(DynamicApi.Item item) {
                if (item.isLive()) {
                    ((MainActivity) requireActivity())
                            .openLivePlayer(item.roomId, item.liveTitle);
                } else if (item.isVideo()) {
                    FeedCard c = new FeedCard();
                    c.bvid = item.bvid;
                    c.title = item.title;
                    c.pic = item.cover;
                    c.ownerName = item.author;
                    FeedQueueHolder.setSource("list");
                    FeedQueueHolder.get().reset();
                    FeedQueueHolder.get().offerPage(
                            java.util.Collections.singletonList(c));
                    ((MainActivity) requireActivity()).openPlayer(c, false);
                } else {
                    ((MainActivity) requireActivity()).openDynamicDetail(item);
                }
            }
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
                scrollPos = ListFocus.firstVisible(rv);
                if (lm.findLastVisibleItemPosition() >= adapter.count() - 3) loadMore();
            }
        });
        io = Executors.newSingleThreadExecutor();
        if (adapter.count() == 0) {
            loadMore();
        } else {
            // 从动态详情/直播间返回：保留列表，焦点回到原来那条动态
            ListFocus.restore(list, scrollPos, adapter.count(),
                    ((MainActivity) requireActivity()).skipContentFocus());
        }
        return v;
    }

    private void loadMore() {
        if (loading || end || io == null) return;
        loading = true;
        status.setFocusable(false);
        status.setOnClickListener(null);
        status.setText("加载动态中…");
        final int requestPage = page;
        final int gen = generation;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final List<DynamicApi.Item> items = DynamicApi.page(requestPage);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation) return;
                            loading = false;
                            if (getView() == null) return;
                            if (items.isEmpty()) {
                                end = true;
                                status.setText(adapter.count() == 0
                                        ? "没有动态（需登录且关注了 UP 主）" : "已加载全部");
                                return;
                            }
                            page = requestPage + 1;
                            adapter.append(items);
                            status.setText("");
                            if (requestPage == 1) {
                                scrollPos = 0;
                                if (!((MainActivity) requireActivity()).skipContentFocus()) {
                                    ListFocus.focusItem(listView, 0);
                                }
                            }
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation) return;
                            loading = false;
                            if (getView() == null) return;
                            status.setText("动态加载失败：" + e.getMessage() + "（按 OK 重试）");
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

    @Override public void onDestroyView() {
        generation++;
        handler.removeCallbacksAndMessages(null);
        if (io != null) io.shutdown();
        super.onDestroyView();
    }
}
