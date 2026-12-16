package top.nkbe.niagram.helpers;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PhotoViewerMediaFilterHelperTest {

    @Test
    public void findMessageIndex_opennedFromChatWithFilteredItemsBeforeAndAfterTarget() {
        // Simulates arr (newest -> oldest) prepended into imagesArrTemp (oldest -> newest),
        // where earlier/later messages in the batch were skipped by AyuFilter or sensitive filter.
        long[] dialogIds = {-1001L, -1001L, -1001L};
        int[] messageIds = {95, 102, 110};

        assertEquals(0, PhotoViewerMediaFilterHelper.findMessageIndex(dialogIds, messageIds, -1001L, 95, false));
        assertEquals(1, PhotoViewerMediaFilterHelper.findMessageIndex(dialogIds, messageIds, -1001L, 102, false));
        assertEquals(2, PhotoViewerMediaFilterHelper.findMessageIndex(dialogIds, messageIds, -1001L, 110, false));
        assertEquals(-1, PhotoViewerMediaFilterHelper.findMessageIndex(dialogIds, messageIds, -1001L, 999, false));
    }

    @Test
    public void findMessageIndex_multiPageSharedMedia_returnsGlobalIndexAcrossPages() {
        // Page 1 (newest): 200, 190; Page 2 (older): 180, 170
        long[] dialogIds = {10L, 10L, 10L, 10L};
        int[] messageIds = {200, 190, 180, 170};

        assertEquals(2, PhotoViewerMediaFilterHelper.findMessageIndex(dialogIds, messageIds, 10L, 180, false));
        assertEquals(3, PhotoViewerMediaFilterHelper.findMessageIndex(dialogIds, messageIds, 10L, 170, false));
    }

    @Test
    public void findMessageIndex_preferDialogMatchDisambiguatesMergedDialogIds() {
        long[] dialogIds = {100L, 200L};
        int[] messageIds = {42, 42};

        assertEquals(1, PhotoViewerMediaFilterHelper.findMessageIndex(dialogIds, messageIds, 200L, 42, true));
        assertEquals(0, PhotoViewerMediaFilterHelper.findMessageIndex(dialogIds, messageIds, 100L, 42, true));
        // Falls back cleanly if target dialog differs unexpectedly
        assertEquals(0, PhotoViewerMediaFilterHelper.findMessageIndex(dialogIds, messageIds, 300L, 42, true));
    }

    @Test
    public void resolveFallbackMaxId_usesBatchTailWhenBatchWasCompletelyFiltered() {
        assertEquals(50, PhotoViewerMediaFilterHelper.resolveFallbackMaxId(0, true, 50));
        assertEquals(88, PhotoViewerMediaFilterHelper.resolveFallbackMaxId(88, false, 50));
        assertEquals(0, PhotoViewerMediaFilterHelper.resolveFallbackMaxId(0, true, 0));
    }

    @Test
    public void resolveOpeningIndex_shiftsCorrectlyWithoutMutatingLoopIndex() {
        // Original list has 6 messages; user tapped index 4 (the 5th message),
        // while messages 1 and 2 are filtered out. Final index should be 2.
        boolean[] keep = {true, false, false, true, true, false};
        assertEquals(2, PhotoViewerMediaFilterHelper.resolveOpeningIndex(4, keep));

        // Original list has all prior items filtered out -> index becomes 0.
        boolean[] keepOnlyTarget = {false, false, false, true};
        assertEquals(0, PhotoViewerMediaFilterHelper.resolveOpeningIndex(3, keepOnlyTarget));
    }

    @Test
    public void resolvePrependedTargetIndex_preservesCurrentMediaAfterPrepend() {
        long[] dialogIds = {-10L, -10L, -10L, -10L};
        int[] messageIds = {90, 91, 101, 102};

        assertEquals(3, PhotoViewerMediaFilterHelper.resolvePrependedTargetIndex(
                1, 2, dialogIds, messageIds, -10L, 102, false));
        assertEquals(3, PhotoViewerMediaFilterHelper.resolvePrependedTargetIndex(
                -1, 2, dialogIds, messageIds, -10L, 102, false));

        long[] mergedDialogs = {1L, 2L, 1L, 2L};
        int[] mergedIds = {50, 50, 102, 102};
        assertEquals(3, PhotoViewerMediaFilterHelper.resolvePrependedTargetIndex(
                0, 2, mergedDialogs, mergedIds, 2L, 102, true));
    }
}
