package com.astroptis.bilitv.api;

import org.junit.Test;
import static org.junit.Assert.*;

public class FallbackChainTest {
    @Test
    public void sourceFailureStepsDownOneLevel() {
        FallbackChain f = new FallbackChain();
        assertEquals(FallbackChain.Level.DASH, f.current());
        f.onSourceFailure();
        assertEquals(FallbackChain.Level.FNVAL1_MP4, f.current());
        f.onSourceFailure();
        assertEquals(FallbackChain.Level.HTML5_MP4, f.current());
        f.onSourceFailure();
        assertEquals(FallbackChain.Level.HTML5_480, f.current());
        f.onSourceFailure();
        assertTrue(f.exhausted());
    }

    @Test
    public void rendererFailureStepsDownInsteadOfJumpingTo480() {
        FallbackChain f = new FallbackChain();
        f.onRendererFailure();
        assertEquals("先退到渐进 MP4，而不是直接 480P",
                FallbackChain.Level.FNVAL1_MP4, f.current());
        f.onRendererFailure();
        assertEquals(FallbackChain.Level.HTML5_MP4, f.current());
        f.onRendererFailure();
        assertEquals(FallbackChain.Level.HTML5_480, f.current());
    }

    @Test
    public void successKeepsCurrentLevel() {
        FallbackChain f = new FallbackChain();
        f.onSourceFailure();
        f.onSuccess();
        assertEquals(FallbackChain.Level.FNVAL1_MP4, f.current());
        f.onSourceFailure();
        assertEquals("后续失败仍继续降级", FallbackChain.Level.HTML5_MP4, f.current());
    }

    @Test
    public void forceLevelOverridesAndCanExhaust() {
        FallbackChain f = new FallbackChain();
        f.forceLevel(FallbackChain.Level.HTML5_480);
        assertEquals(FallbackChain.Level.HTML5_480, f.current());
        assertFalse(f.exhausted());
        f.onSourceFailure();
        assertTrue(f.exhausted());
    }

    @Test
    public void rendererFromMidChainOnlyStepsOnce() {
        FallbackChain f = new FallbackChain();
        f.onSourceFailure();
        f.onSourceFailure();
        assertEquals(FallbackChain.Level.HTML5_MP4, f.current());
        f.onRendererFailure();
        assertEquals(FallbackChain.Level.HTML5_480, f.current());
    }

    @Test
    public void rendererFailureIsTerminalOnlyAtBottom() {
        FallbackChain f = new FallbackChain();
        assertFalse(f.isTerminal());
        f.onRendererFailure();
        assertFalse("中间档还能继续往下试", f.isTerminal());
        f.onRendererFailure();
        f.onRendererFailure();
        assertTrue("落到 480P 才算终止", f.isTerminal());
        assertFalse("保持既有 exhausted 语义", f.exhausted());
    }
}
