package com.astroptis.bilitv.api;

import java.util.ArrayList;
import java.util.List;

/** 任务中心聚合：读取状态 + 一键领取，逐项返回结果。 */
public final class TaskRepository {
    public static final class Item {
        public final String name;
        public final TaskOutcome outcome;
        public Item(String name, TaskOutcome outcome) {
            this.name = name;
            this.outcome = outcome;
        }
    }

    public static final class Summary {
        public TaskApi.NavInfo nav = new TaskApi.NavInfo();
        public TaskApi.ExpStatus exp = new TaskApi.ExpStatus();
        public String loadError;
        public final List<Item> items = new ArrayList<>();
    }

    public Summary load() {
        Summary s = new Summary();
        try {
            s.nav = TaskApi.nav();
        } catch (Exception e) {
            s.loadError = "等级信息获取失败";
        }
        try {
            TaskApi.ExpStatus exp = new TaskApi.ExpStatus();
            TaskOutcome o = TaskApi.expReward(exp);
            s.exp = exp;
            if (o.kind == TaskOutcome.Kind.NOT_LOGGED_IN) {
                s.loadError = "未登录";
            }
        } catch (Exception e) {
            if (s.loadError == null) s.loadError = "任务状态获取失败";
        }
        return s;
    }

    /**
     * 一键领取：只剩「大会员每日经验」。
     * 实测（2026-11-15）：直播签到返回「签到活动已下线」；大积分签到 GET 405、
     * TV 签名 POST 6007000 请求错误、纯 cookie -663 鉴权失败，均无法修复，故移除。
     */
    public List<Item> claimAll() {
        List<Item> out = new ArrayList<>();
        out.add(item("大会员每日经验", new Call() {
            @Override public TaskOutcome run() throws Exception { return TaskApi.vipExperience(); }
        }));
        return out;
    }

    private static Item item(String name, Call c) {
        TaskOutcome o = safe(c);
        android.util.Log.i("BiliTV", "claim " + name + " -> " + o.kind + " " + o.message);
        return new Item(name, o);
    }

    private interface Call {
        TaskOutcome run() throws Exception;
    }

    private static TaskOutcome safe(Call c) {
        try {
            return c.run();
        } catch (Exception e) {
            return new TaskOutcome(TaskOutcome.Kind.ERROR,
                    e.getMessage() == null ? "网络错误" : e.getMessage());
        }
    }

    public static String describe(TaskOutcome o) {
        switch (o.kind) {
            case OK: return "领取成功";
            case ALREADY: return "今日已完成";
            case NOT_LOGGED_IN: return "未登录";
            case RISK: return "触发风控，稍后再试";
            default: return "失败：" + o.message;
        }
    }
}
