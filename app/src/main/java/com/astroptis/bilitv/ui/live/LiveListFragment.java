package com.astroptis.bilitv.ui.live;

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
import com.astroptis.bilitv.api.LiveApi;
import com.astroptis.bilitv.ui.MainActivity;
import com.astroptis.bilitv.ui.MenuRefreshable;
import com.astroptis.bilitv.ui.focus.ListFocus;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LiveListFragment extends Fragment implements MenuRefreshable {
    private final Handler handler = new Handler();
    private ExecutorService io;
    private LiveAdapter adapter;
    private TextView status;
    private int page = 1;
    private boolean loading;
    private boolean end;
    private RecyclerView listView;
    private int scrollPos;
    private int generation;

    public static LiveListFragment newInstance() { return new LiveListFragment(); }

    @Override public void onMenuRefresh() { refresh(); }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_live, parent, false);
        loading = false;
        generation++;
        status = v.findViewById(R.id.live_status);
        RecyclerView list = v.findViewById(R.id.live_list);
        this.listView = list;
        list.setLayoutManager(new GridLayoutManager(getContext(), 3));
        ListFocus.prepare(list);
        if (adapter == null) adapter = new LiveAdapter();
        list.setAdapter(adapter);
        ListFocus.attachCoverPrefetch(list, adapter);
        adapter.setOnOpen(new LiveAdapter.OnOpen() {
            @Override public void open(LiveApi.Room room) {
                ((MainActivity) requireActivity()).openLivePlayer(room.roomId, room.title);
            }
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                GridLayoutManager lm = (GridLayoutManager) rv.getLayoutManager();
                scrollPos = ListFocus.firstVisible(rv);
                if (lm.findLastVisibleItemPosition() >= adapter.count() - 3) loadMore();
            }
        });
        io = Executors.newSingleThreadExecutor();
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
        if (adapter.count() == 0) {
            loadMore();
        } else {
            // 从直播间返回：保留列表，焦点回到原来那个直播间
            ListFocus.restore(list, scrollPos, adapter.count(),
                    ((MainActivity) requireActivity()).skipContentFocus());
        }
        return v;
    }

    /** 菜单键刷新直播列表。 */
    private void refresh() {
        if (loading) return;
        adapter.clear();
        page = 1;
        end = false;
        scrollPos = 0;
        loadMore();
    }

    private void loadMore() {
        if (loading || end || io == null) return;
        loading = true;
        status.setFocusable(false);
        status.setOnClickListener(null);
        status.setText("加载直播中…");
        final int requestPage = page;
        final int gen = generation;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final List<LiveApi.Room> rooms = LiveApi.recommend(requestPage);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation) return;
                            loading = false;
                            if (getView() == null) return;
                            if (rooms.isEmpty()) {
                                end = true;
                                status.setText(adapter.count() == 0 ? "暂无直播推荐" : "已加载全部");
                                return;
                            }
                            page = requestPage + 1;
                            adapter.append(rooms);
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
                            status.setText("直播加载失败：" + e.getMessage() + "（按 OK 重试）");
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
