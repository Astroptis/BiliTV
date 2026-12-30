package com.astroptis.bilitv.ui.player;

/** 播放自动重试预算。READY 不重置；仅在换片或用户主动播放时 reset。 */
final class RetryPolicy {
    static final int MAX_AUTO_RETRIES = 4;
    static final int MAX_RENDERER_RETRIES = 3;

    private int autoRetries;
    private int rendererRetries;

    void reset() {
        autoRetries = 0;
        rendererRetries = 0;
    }

    /** 成功 READY 不能清空重试预算，否则渲染失败会无限循环。 */
    void onReady() { }

    void onSourceFailure() {
        autoRetries++;
    }

    /** 渲染失败同时消耗总预算与独立的渲染重试预算。 */
    void onRendererFailure() {
        autoRetries++;
        rendererRetries++;
    }

    /**
     * 计数器记录失败次数：允许 MAX_AUTO_RETRIES 次源重试、
     * MAX_RENDERER_RETRIES 次渲染重试，因此第 MAX+1 次失败后返回 false。
     */
    boolean canRetry() {
        return autoRetries <= MAX_AUTO_RETRIES
                && rendererRetries <= MAX_RENDERER_RETRIES;
    }

    int autoRetries() { return autoRetries; }
    int rendererRetries() { return rendererRetries; }
}
