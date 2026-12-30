package com.astroptis.bilitv.playback;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** 软解解码器识别（纯静态逻辑，不依赖 Context / 真机）。 */
public class DecodeModeTest {

    @Test public void googleSoftwareDecodersAreRecognised() {
        assertTrue(DecodeMode.isSoftwareName("OMX.google.h264.decoder"));
        assertTrue(DecodeMode.isSoftwareName("OMX.google.hevc.decoder"));
        assertTrue(DecodeMode.isSoftwareName("c2.android.avc.decoder"));
        assertTrue(DecodeMode.isSoftwareName("OMX.Google.VP8.Decoder"));
    }

    @Test public void hardwareDecodersAreRejected() {
        assertFalse(DecodeMode.isSoftwareName("OMX.hisi.video.decoder.avc"));
        assertFalse(DecodeMode.isSoftwareName("OMX.MTK.VIDEO.DECODER.AVC"));
        assertFalse(DecodeMode.isSoftwareName("OMX.amlogic.avc.decoder.awesome"));
        assertFalse(DecodeMode.isSoftwareName("c2.qti.avc.decoder"));
    }

    @Test public void nullIsNotSoftware() {
        assertFalse(DecodeMode.isSoftwareName(null));
    }
}
