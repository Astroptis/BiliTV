package com.astroptis.bilitv.ui.home;

import org.junit.Test;
import static org.junit.Assert.*;

public class FocusKeeperTest {
    @Test
    public void restoresRememberedPositionAfterRefresh() {
        FocusKeeper fk = new FocusKeeper(10);
        fk.remember(5);
        fk.setSize(10);
        fk.onAdapterDataChanged();
        assertEquals(5, fk.restore());
    }

    @Test
    public void clampsWhenPositionBeyondNewSize() {
        FocusKeeper fk = new FocusKeeper(10);
        fk.remember(9);
        fk.setSize(3);
        fk.onAdapterDataChanged();
        assertEquals(2, fk.restore());
    }

    @Test
    public void clampsToZeroForEmptyList() {
        FocusKeeper fk = new FocusKeeper(10);
        fk.remember(4);
        fk.setSize(0);
        fk.onAdapterDataChanged();
        assertEquals(0, fk.restore());
    }
}
