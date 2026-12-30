package com.astroptis.bilitv.ui.comment;

import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.CommentApi;
import com.astroptis.bilitv.api.TaskOutcome;
import com.astroptis.bilitv.api.TaskRepository;
import com.astroptis.bilitv.ui.input.RemoteInputDialog;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CommentFragment extends Fragment {
    private static final String ARG_AID = "aid";
    private static final String ARG_TITLE = "title";
    private static final String ARG_ROOT = "root";
    private static final String ARG_ROOT_UNAME = "root_uname";
    private static final String ARG_ROOT_MSG = "root_msg";
    private static final String ARG_ROOT_LIKE = "root_like";
    private static final String ARG_ROOT_TIME = "root_time";

    private final Handler handler = new Handler();
    private ExecutorService io;
    private CommentAdapter adapter;
    private TextView status;
    private long aid;
    private String nextOffset = "";
    private boolean loading;
    private boolean end;
    private int generation;
    private int inFlightGen = -1;
    /** 楼中楼模式：主楼评论 rpid（0 表示普通评论列表）。 */
    private long rootRpid;
    /** 楼中楼分页页码（从 1 开始）。 */
    private int pageNo = 1;

    public static CommentFragment newInstance(long aid, String title) {
        CommentFragment f = new CommentFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_AID, aid);
        b.putString(ARG_TITLE, title);
        f.setArguments(b);
        return f;
    }

    /** 楼中楼：查看某条评论下的回复（顶部显示这条评论本身，下面是子评论）。 */
    public static CommentFragment newRepliesInstance(long oid, String title,
                                                    CommentApi.Comment root) {
        CommentFragment f = new CommentFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_AID, oid);
        b.putString(ARG_TITLE, title);
        b.putLong(ARG_ROOT, root == null ? 0 : root.rpid);
        b.putString(ARG_ROOT_UNAME, root == null ? "" : root.uname);
        b.putString(ARG_ROOT_MSG, root == null ? "" : root.message);
        b.putInt(ARG_ROOT_LIKE, root == null ? 0 : root.like);
        b.putLong(ARG_ROOT_TIME, root == null ? 0 : root.ctime);
        f.setArguments(b);
        return f;
    }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_comments, parent, false);
        Bundle args = getArguments();
        aid = args == null ? 0 : args.getLong(ARG_AID, 0);
        rootRpid = args == null ? 0 : args.getLong(ARG_ROOT, 0);
        String videoTitle = args == null ? "" : args.getString(ARG_TITLE, "");
        String rootUname = args == null ? "" : args.getString(ARG_ROOT_UNAME, "");
        String rootMsg = args == null ? "" : args.getString(ARG_ROOT_MSG, "");
        int rootLike = args == null ? 0 : args.getInt(ARG_ROOT_LIKE, 0);
        long rootTime = args == null ? 0 : args.getLong(ARG_ROOT_TIME, 0);
        TextView title = v.findViewById(R.id.comment_title);
        title.setText(rootRpid > 0
                ? "回复 · " + rootUname
                : "评论 · " + videoTitle);
        status = v.findViewById(R.id.comment_status);

        RecyclerView list = v.findViewById(R.id.comment_list);
        list.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new CommentAdapter();
        adapter.setOnOpenReplies(new CommentAdapter.OnOpenReplies() {
            @Override public void open(CommentApi.Comment comment) {
                if (rootRpid > 0) {
                    // 已经在楼中楼里：不再往下钻一层，直接回复这条子评论
                    replyTo(comment);
                    return;
                }
                if (!(getActivity() instanceof com.astroptis.bilitv.ui.MainActivity)) return;
                ((com.astroptis.bilitv.ui.MainActivity) getActivity())
                        .openReplies(aid, comment, videoTitle);
            }
        });
        list.setAdapter(adapter);
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
                if (lm.findLastVisibleItemPosition() >= adapter.count() - 3) loadMore();
            }
        });

        io = Executors.newSingleThreadExecutor();
        TextView post = v.findViewById(R.id.comment_post);
        if (rootRpid > 0) {
            post.setText("回复这条评论");
            // 顶部固定显示被点开的评论
            View rootCard = v.findViewById(R.id.comment_root_card);
            rootCard.setVisibility(View.VISIBLE);
            ((TextView) v.findViewById(R.id.comment_root_uname)).setText(rootUname);
            ((TextView) v.findViewById(R.id.comment_root_text)).setText(rootMsg);
            ((TextView) v.findViewById(R.id.comment_root_meta))
                    .setText(fmtTime(rootTime) + "  ·  赞 " + rootLike);
        }
        post.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { postComment(); }
        });
        loadMore();
        return v;
    }

    private static String fmtTime(long seconds) {
        if (seconds <= 0) return "";
        return new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US)
                .format(new java.util.Date(seconds * 1000L));
    }

    private void loadMore() {
        if (loading || end || io == null) return;
        loading = true;
        status.setText(rootRpid > 0 ? "加载回复中…" : "加载评论中…");
        final int gen = generation;
        inFlightGen = gen;
        final String offset = nextOffset;
        final int pn = pageNo;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final CommentApi.Page page = rootRpid > 0
                            ? CommentApi.replies(aid, rootRpid, pn)
                            : CommentApi.list(aid, offset);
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
                            adapter.append(page.comments);
                            if (rootRpid > 0) {
                                pageNo = pn + 1;
                                end = page.end || page.comments.isEmpty();
                                status.setText(adapter.count() == 0
                                        ? "还没有回复"
                                        : (end ? "共 " + page.total + " 条回复"
                                                : "已加载 " + adapter.count() + " / " + page.total));
                            } else {
                                nextOffset = page.nextOffset;
                                end = nextOffset == null || nextOffset.isEmpty();
                                status.setText(adapter.count() == 0
                                        ? "还没有评论，按「发布评论」抢沙发"
                                        : (end ? "已加载全部评论" : ""));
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
                            if (getView() != null) {
                                status.setText((rootRpid > 0 ? "回复加载失败：" : "评论加载失败：")
                                        + e.getMessage());
                            }
                        }
                    });
                }
            }
        });
    }

    private void postComment() {
        if (!ensureLogin()) return;
        askInput(rootRpid > 0 ? "回复这条评论" : "发布评论", rootRpid);
    }

    /** 楼中楼里选中某条子评论：直接回复这个人（parent 指向它）。 */
    private void replyTo(CommentApi.Comment target) {
        if (target == null) return;
        if (!ensureLogin()) return;
        askInput("回复 @" + target.uname, target.rpid);
    }

    private boolean ensureLogin() {
        if (com.astroptis.bilitv.store.TokenStore.get(requireContext()) == null) {
            toast("游客模式，登录后才能评论");
            ((com.astroptis.bilitv.ui.MainActivity) requireActivity()).openLogin();
            return false;
        }
        return true;
    }

    private void askInput(String dialogTitle, final long parentRpid) {
        // 用系统输入法（和搜索一致），不要再用内置遥控器键盘
        com.astroptis.bilitv.ui.input.SystemInputDialog.show(requireContext(), dialogTitle, "",
                new com.astroptis.bilitv.ui.input.SystemInputDialog.OnSubmit() {
                    @Override public void onSubmit(String text) {
                        if (text == null || text.trim().isEmpty()) {
                            toast("内容不能为空");
                            return;
                        }
                        sendText(text.trim(), parentRpid);
                    }
                });
    }

    private void sendText(final String text, final long parentRpid) {
        status.setText("发送中…");
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final TaskOutcome o = rootRpid > 0
                            ? CommentApi.addReply(aid, rootRpid, parentRpid, text)
                            : CommentApi.add(aid, text);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() == null) return;
                            toast("评论：" + TaskRepository.describe(o));
                            if (o.isSuccessLike()) {
                                generation++;
                                adapter.clear();
                                loading = false;
                                end = false;
                                nextOffset = "";
                                pageNo = 1;     // 楼中楼重新从第一页拉
                                loadMore();
                            } else {
                                status.setText("发送失败：" + o.message);
                            }
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() != null) status.setText("发送失败：" + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    private void toast(final String s) {
        if (getContext() != null) Toast.makeText(getContext(), s, Toast.LENGTH_SHORT).show();
    }

    @Override public void onDestroyView() {
        generation++;
        handler.removeCallbacksAndMessages(null);
        if (io != null) io.shutdown();
        super.onDestroyView();
    }
}
