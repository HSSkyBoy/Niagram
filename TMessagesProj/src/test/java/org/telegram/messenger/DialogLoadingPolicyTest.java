package org.telegram.messenger;

import static org.junit.Assert.*;
import org.junit.Test;

public class DialogLoadingPolicyTest {
    @Test public void initialCacheStartsServerSyncAfterReset() {
        assertTrue(DialogLoadingPolicy.shouldPrefetch(true, false, true, 0, 0, 0));
        assertFalse(DialogLoadingPolicy.shouldPrefetch(true, false, true, 100, 0, 0));
        assertFalse(DialogLoadingPolicy.shouldPrefetch(true, false, false, 0, 0, 0));
    }

    @Test public void normalPrefetchStillStopsAtLimitAndEnd() {
        assertTrue(DialogLoadingPolicy.shouldPrefetch(false, false, false, 0, 100, 81));
        assertFalse(DialogLoadingPolicy.shouldPrefetch(false, false, false, 0, 400, 81));
        assertFalse(DialogLoadingPolicy.shouldPrefetch(false, false, false, 0, 100, Integer.MAX_VALUE));
        assertFalse(DialogLoadingPolicy.shouldPrefetch(false, false, false, 0, 0, -1));
        assertFalse(DialogLoadingPolicy.shouldPrefetch(false, true, false, 0, 0, 0));
        assertFalse(DialogLoadingPolicy.shouldPrefetch(true, false, true, 0, 100, 81));
    }

    @Test public void noLayoutPositionsAreNotVisibleRows() {
        assertEquals(0, DialogLoadingPolicy.visibleCount(-1, -1));
        assertEquals(0, DialogLoadingPolicy.visibleCount(-1, 2));
        assertEquals(3, DialogLoadingPolicy.visibleCount(0, 2));
        assertTrue(DialogLoadingPolicy.needsNextPage(0, -1, 0, false, false));
        assertTrue(DialogLoadingPolicy.needsNextPage(0, -1, 0, true, false));
        assertFalse(DialogLoadingPolicy.needsNextPage(0, -1, 0, true, true));
        assertFalse(DialogLoadingPolicy.needsNextPage(0, -1, 118, false, false));
    }

    @Test public void shortListsFetchWithoutManualFilterSwitch() {
        assertTrue(DialogLoadingPolicy.needsNextPage(3, 2, 3, false, false));
        assertTrue(DialogLoadingPolicy.needsNextPage(7, 95, 100, true, false));
        assertFalse(DialogLoadingPolicy.needsNextPage(7, 6, 100, false, false));
        assertFalse(DialogLoadingPolicy.needsNextPage(3, 2, 3, true, true));
    }

    @Test public void messageIdsAreNotGlobalCursorIdentities() {
        assertTrue(DialogLoadingPolicy.sameCursor(9, 100, 0, 0, 10, 9, 100, 0, 0, 10));
        assertFalse(DialogLoadingPolicy.sameCursor(9, 100, 0, 0, 10, 9, 100, 0, 0, 11));
        assertFalse(DialogLoadingPolicy.sameCursor(9, 100, 0, 0, 10, 9, 100, 10, 0, 0));
        assertFalse(DialogLoadingPolicy.sameCursor(9, 100, 0, 0, 10, 9, 99, 0, 0, 10));
    }
}
