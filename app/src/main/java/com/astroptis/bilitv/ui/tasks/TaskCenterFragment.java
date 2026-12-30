package com.astroptis.bilitv.ui.tasks;

import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.fragment.app.Fragment;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.TaskApi;
import com.astroptis.bilitv.api.TaskOutcome;
import com.astroptis.bilitv.api.TaskRepository;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TaskCenterFragment extends Fragment {
    private final Handler handler = new Handler();
    private final TaskRepository repo = new TaskRepository();
    private ExecutorService io;
    private TextView header;
    private TextView claim;
    private LinearLayout rows;
    private boolean busy;

    public static TaskCenterFragment newInstance() { return new TaskCenterFragment(); }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_tasks, parent, false);
        header = v.findViewById(R.id.task_header);
        claim = v.findViewById(R.id.task_claim);
        rows = v.findViewById(R.id.task_rows);
        io = Executors.newSingleThreadExecutor();
        claim.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { claimAll(); }
        });
        if (!((com.astroptis.bilitv.ui.MainActivity) requireActivity()).skipContentFocus()) {
            claim.requestFocus();
        }
        load();
        return v;
    }

    private void load() {
        io.execute(new Runnable() {
            @Override public void run() {
                final TaskRepository.Summary s = repo.load();
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (getView() == null) return;
                        renderSummary(s);
                    }
                });
            }
        });
    }

    private void renderSummary(TaskRepository.Summary s) {
        rows.removeAllViews();
        if (s.loadError != null) {
            header.setText("任务中心 · " + s.loadError);
        } else {
            header.setText("任务中心 · " + s.nav.uname + "  Lv." + s.nav.level
                    + "  " + s.nav.currentExp + "/" + s.nav.nextExp);
        }
        // 只保留大会员经验领取；观看/分享/投币这些经验入口已按需求移除
        addRow("大会员每日经验", "按下方按钮领取");
    }

    private void claimAll() {
        if (busy) return;
        busy = true;
        claim.setText("领取中…");
        io.execute(new Runnable() {
            @Override public void run() {
                final List<TaskRepository.Item> items = repo.claimAll();
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (getView() == null) return;
                        busy = false;
                        claim.setText("领取大会员经验");
                        rows.removeAllViews();
                        int ok = 0;
                        for (TaskRepository.Item it : items) {
                            String status = TaskRepository.describe(it.outcome);
                            if (it.outcome.isSuccessLike()) ok++;
                            addRow(it.name, status);
                        }
                        Toast.makeText(requireContext(),
                                "领取完成：" + ok + "/" + items.size() + " 项成功",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void addRow(String name, String status) {
        TextView tv = new TextView(requireContext());
        tv.setText(name + "：" + status);
        tv.setTextColor(0xFFCCCCCC);
        tv.setTextSize(20);
        tv.setGravity(Gravity.START);
        tv.setPadding(8, 14, 8, 14);
        rows.addView(tv);
    }

    @Override public void onDestroyView() {
        handler.removeCallbacksAndMessages(null);
        if (io != null) io.shutdown();
        super.onDestroyView();
    }
}
