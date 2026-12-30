package com.astroptis.bilitv.ui.dynamic;

import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.fragment.app.Fragment;
import com.astroptis.bilitv.R;
import com.bumptech.glide.Glide;
import java.util.ArrayList;
import java.util.List;

/** 文字动态阅读页：正文 + 全部配图。 */
public class DynamicDetailFragment extends Fragment {
    private static final String ARG_AUTHOR = "author";
    private static final String ARG_TITLE = "title";
    private static final String ARG_TEXT = "text";
    private static final String ARG_IMAGES = "images";

    public static DynamicDetailFragment newInstance(String author, String title,
                                                    String text, List<String> images) {
        DynamicDetailFragment f = new DynamicDetailFragment();
        Bundle b = new Bundle();
        b.putString(ARG_AUTHOR, author);
        b.putString(ARG_TITLE, title);
        b.putString(ARG_TEXT, text);
        b.putStringArrayList(ARG_IMAGES, images == null
                ? new ArrayList<String>() : new ArrayList<>(images));
        f.setArguments(b);
        return f;
    }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_dynamic_detail, parent, false);
        Bundle a = getArguments();
        String author = a == null ? "" : a.getString(ARG_AUTHOR, "");
        String title = a == null ? "" : a.getString(ARG_TITLE, "");
        String text = a == null ? "" : a.getString(ARG_TEXT, "");
        ArrayList<String> images = a == null ? null : a.getStringArrayList(ARG_IMAGES);

        ((TextView) v.findViewById(R.id.detail_author)).setText(author);
        TextView tvTitle = v.findViewById(R.id.detail_title);
        tvTitle.setText(title == null ? "" : title);
        tvTitle.setVisibility(title == null || title.isEmpty() ? View.GONE : View.VISIBLE);
        TextView tvText = v.findViewById(R.id.detail_text);
        tvText.setText(text == null ? "" : text);
        tvText.setVisibility(text == null || text.isEmpty() ? View.GONE : View.VISIBLE);

        LinearLayout container = v.findViewById(R.id.detail_images);
        if (images != null) {
            for (String url : images) {
                if (url == null || url.isEmpty()) continue;
                ImageView iv = new ImageView(requireContext());
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.topMargin = 12;
                iv.setLayoutParams(lp);
                iv.setAdjustViewBounds(true);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                Glide.with(iv).load(url).fitCenter().into(iv);
                container.addView(iv);
            }
        }
        setupScroll(v);
        return v;
    }

    /** 遥控器上下键滚动正文：ScrollView 自己不会处理方向键，必须手动滚。 */
    private void setupScroll(View root) {
        final ScrollView scroll = root.findViewById(R.id.detail_scroll);
        if (scroll == null) return;
        final int step = (int) (90 * getResources().getDisplayMetrics().density);
        scroll.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View view, int keyCode, KeyEvent event) {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    scroll.smoothScrollBy(0, step);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                    scroll.smoothScrollBy(0, -step);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_PAGE_DOWN) {
                    scroll.smoothScrollBy(0, scroll.getHeight() * 3 / 4);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_PAGE_UP) {
                    scroll.smoothScrollBy(0, -scroll.getHeight() * 3 / 4);
                    return true;
                }
                return false;
            }
        });
        scroll.post(new Runnable() {
            @Override public void run() { scroll.requestFocus(); }
        });
    }
}
