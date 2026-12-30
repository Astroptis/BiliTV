package com.astroptis.bilitv.ui.comment;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.CommentApi;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class CommentAdapter extends RecyclerView.Adapter<CommentAdapter.VH> {

    /** 选中一条有回复的评论（按确认键触发）。 */
    public interface OnOpenReplies {
        void open(CommentApi.Comment comment);
    }

    private final List<CommentApi.Comment> data = new ArrayList<>();
    private OnOpenReplies onOpenReplies;

    public void setOnOpenReplies(OnOpenReplies l) { this.onOpenReplies = l; }

    public void append(List<CommentApi.Comment> page) {
        int start = data.size();
        data.addAll(page);
        notifyItemRangeInserted(start, page.size());
    }

    public void clear() {
        data.clear();
        notifyDataSetChanged();
    }

    public int count() { return data.size(); }

    public CommentApi.Comment item(int position) {
        return (position >= 0 && position < data.size()) ? data.get(position) : null;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_comment, parent, false);
        final VH h = new VH(v);
        // 监听器只挂一次，避免滚动时反复创建对象
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                CommentApi.Comment c = item(h.getAdapterPosition());
                // 所有评论都可以点开：有回复就看回复，没回复也能进去回复它
                if (c != null && onOpenReplies != null) onOpenReplies.open(c);
            }
        });
        return h;
    }

    @Override public void onBindViewHolder(@NonNull VH h, int position) {
        CommentApi.Comment c = data.get(position);
        h.uname.setText(c.uname);
        h.text.setText(c.message);
        h.meta.setText(fmt(c.ctime) + "  ·  赞 " + c.like);
        if (c.rcount > 0) {
            h.replies.setText("共 " + c.rcount + " 条回复 ›");
            h.replies.setVisibility(View.VISIBLE);
        } else {
            h.replies.setVisibility(View.GONE);
        }
    }

    private static String fmt(long seconds) {
        if (seconds <= 0) return "";
        return new SimpleDateFormat("MM-dd HH:mm", Locale.US)
                .format(new Date(seconds * 1000L));
    }

    @Override public int getItemCount() { return data.size(); }

    static final class VH extends RecyclerView.ViewHolder {
        final TextView uname;
        final TextView text;
        final TextView meta;
        final TextView replies;
        VH(View v) {
            super(v);
            uname = v.findViewById(R.id.comment_uname);
            text = v.findViewById(R.id.comment_text);
            meta = v.findViewById(R.id.comment_meta);
            replies = v.findViewById(R.id.comment_replies);
        }
    }
}
