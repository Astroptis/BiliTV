package com.astroptis.bilitv.ui.player;

import org.junit.Test;
import static org.junit.Assert.*;

public class RetryPolicyTest {
    @Test
    public void readyDoesNotResetRetryBudget() {
        RetryPolicy p = new RetryPolicy();
        for (int i = 0; i < 4; i++) p.onSourceFailure();
        p.onReady();
        assertTrue("已用 4 次预算仍允许第 4 次重试", p.canRetry());
        p.onSourceFailure();
        assertFalse("READY 后仍保持重试计数", p.canRetry());
        assertEquals(5, p.autoRetries());
    }

    @Test
    public void rendererRetriesAreBoundedToThree() {
        RetryPolicy p = new RetryPolicy();
        // 逐级降档：DASH → 渐进MP4 → HTML5 MP4 → 480P，需要 3 次渲染重试才走完
        for (int i = 0; i < 3; i++) {
            p.onRendererFailure();
            assertTrue("第 " + (i + 1) + " 次渲染失败后仍可重试", p.canRetry());
        }
        p.onRendererFailure();
        assertFalse("渲染失败最多重试 3 次", p.canRetry());
        assertEquals(4, p.rendererRetries());
    }

    @Test
    public void sourceRetriesAreBoundedToFour() {
        RetryPolicy p = new RetryPolicy();
        for (int i = 0; i < 4; i++) p.onSourceFailure();
        assertTrue("允许第 4 次源重试", p.canRetry());
        p.onSourceFailure();
        assertFalse(p.canRetry());
        assertEquals(5, p.autoRetries());
    }

    @Test
    public void newVideoResetsBothBudgets() {
        RetryPolicy p = new RetryPolicy();
        for (int i = 0; i < 4; i++) p.onRendererFailure();
        assertFalse(p.canRetry());
        p.reset();
        assertTrue(p.canRetry());
        assertEquals(0, p.autoRetries());
        assertEquals(0, p.rendererRetries());
    }
}
