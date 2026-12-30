package com.astroptis.bilitv.player;

import com.astroptis.bilitv.api.StreamSource;
import org.junit.Test;
import static org.junit.Assert.*;

public class StreamPreparerTest {
    @Test
    public void dashNeedsMerging() {
        StreamSource s = new StreamSource();
        s.kind = StreamSource.Kind.DASH;
        s.videoUrl = "http://v/m4s";
        s.audioUrl = "http://a/m4s";
        assertTrue(StreamPreparer.needsMerging(s));
        assertTrue(StreamPreparer.hasAudio(s));
    }

    @Test
    public void progressiveDoesNotMerge() {
        StreamSource s = new StreamSource();
        s.kind = StreamSource.Kind.PROGRESSIVE;
        s.url = "http://x.mp4";
        assertFalse(StreamPreparer.needsMerging(s));
    }

    @Test
    public void dashWithoutAudioFlagged() {
        StreamSource s = new StreamSource();
        s.kind = StreamSource.Kind.DASH;
        s.videoUrl = "http://v/m4s";
        s.audioUrl = null;
        assertTrue(StreamPreparer.needsMerging(s));
        assertFalse(StreamPreparer.hasAudio(s));
    }
}
