package com.astroptis.bilitv.api;

/** 任务接口返回归一化：0 成功、69198/71000 视为已完成、-101 未登录、风控码单独标记。 */
public final class TaskOutcome {
    public enum Kind { OK, ALREADY, NOT_LOGGED_IN, RISK, ERROR }

    public final Kind kind;
    public final String message;
    /** 服务端原始 code（便于上层决定是否回退/重试）。 */
    public final int code;

    public TaskOutcome(Kind kind, String message) {
        this(kind, message, 0);
    }

    public TaskOutcome(Kind kind, String message, int code) {
        this.kind = kind;
        this.message = message;
        this.code = code;
    }

    public boolean isSuccessLike() {
        return kind == Kind.OK || kind == Kind.ALREADY;
    }

    public static Kind classify(int code) {
        switch (code) {
            case 0: return Kind.OK;
            case 69198: case 71000: return Kind.ALREADY;
            case -101: return Kind.NOT_LOGGED_IN;
            case -412: case -352: case -361: return Kind.RISK;
            default: return Kind.ERROR;
        }
    }

    public static TaskOutcome of(int code, String message) {
        return new TaskOutcome(classify(code), message, code);
    }
}
