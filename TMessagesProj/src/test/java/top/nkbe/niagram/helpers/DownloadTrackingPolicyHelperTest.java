package top.nkbe.niagram.helpers;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DownloadTrackingPolicyHelperTest {

    @Test
    public void isAuxiliaryVideoDocumentMime_identifiesManifestAndStoryboards() {
        assertTrue(DownloadTrackingPolicyHelper.isAuxiliaryVideoDocumentMime("application/x-mpegurl"));
        assertTrue(DownloadTrackingPolicyHelper.isAuxiliaryVideoDocumentMime("APPLICATION/X-MPEGURL"));
        assertTrue(DownloadTrackingPolicyHelper.isAuxiliaryVideoDocumentMime("application/x-tgstoryboard"));
        assertTrue(DownloadTrackingPolicyHelper.isAuxiliaryVideoDocumentMime("application/x-tgstoryboardmap"));

        assertFalse(DownloadTrackingPolicyHelper.isAuxiliaryVideoDocumentMime(null));
        assertFalse(DownloadTrackingPolicyHelper.isAuxiliaryVideoDocumentMime(""));
        assertFalse(DownloadTrackingPolicyHelper.isAuxiliaryVideoDocumentMime("video/mp4"));
        assertFalse(DownloadTrackingPolicyHelper.isAuxiliaryVideoDocumentMime("application/pdf"));
    }

    @Test
    public void isDocumentBelongingToMessage_matchesPrimaryAndAltExcludesAuxiliary() {
        long[] alts = new long[]{200L, 300L};

        assertTrue(DownloadTrackingPolicyHelper.isDocumentBelongingToMessage(100L, 100L, alts, "video/mp4"));
        assertTrue(DownloadTrackingPolicyHelper.isDocumentBelongingToMessage(200L, 100L, alts, "video/mp4"));
        assertTrue(DownloadTrackingPolicyHelper.isDocumentBelongingToMessage(300L, 100L, alts, null));

        // Auxiliary mime must be rejected even if ID happens to match
        assertFalse(DownloadTrackingPolicyHelper.isDocumentBelongingToMessage(100L, 100L, alts, "application/x-mpegurl"));
        assertFalse(DownloadTrackingPolicyHelper.isDocumentBelongingToMessage(200L, 100L, alts, "application/x-tgstoryboard"));
        assertFalse(DownloadTrackingPolicyHelper.isDocumentBelongingToMessage(300L, 100L, alts, "application/x-tgstoryboardmap"));

        // Zero ID or unrelated document
        assertFalse(DownloadTrackingPolicyHelper.isDocumentBelongingToMessage(0L, 0L, alts, "video/mp4"));
        assertFalse(DownloadTrackingPolicyHelper.isDocumentBelongingToMessage(999L, 100L, alts, "video/mp4"));
        assertFalse(DownloadTrackingPolicyHelper.isDocumentBelongingToMessage(100L, 0L, null, "video/mp4"));
    }

    @Test
    public void promotionAndAdditionPolicy_handlesRecentAndActiveStates() {
        // Fresh download (not in downloading, not in recent)
        assertFalse(DownloadTrackingPolicyHelper.shouldPromoteRecentToDownloading(false, false, true));
        assertTrue(DownloadTrackingPolicyHelper.shouldAddToDownloading(false, false, true));
        assertTrue(DownloadTrackingPolicyHelper.shouldAddToDownloading(false, false, false));

        // Already in downloadingFiles -> do nothing
        assertFalse(DownloadTrackingPolicyHelper.shouldPromoteRecentToDownloading(true, false, true));
        assertFalse(DownloadTrackingPolicyHelper.shouldPromoteRecentToDownloading(true, true, true));
        assertFalse(DownloadTrackingPolicyHelper.shouldAddToDownloading(true, false, true));
        assertFalse(DownloadTrackingPolicyHelper.shouldAddToDownloading(true, true, true));

        // In recentDownloadingFiles and actively re-downloading -> promote & add
        assertTrue(DownloadTrackingPolicyHelper.shouldPromoteRecentToDownloading(false, true, true));
        assertTrue(DownloadTrackingPolicyHelper.shouldAddToDownloading(false, true, true));

        // In recentDownloadingFiles and NOT actively loading -> keep in recent
        assertFalse(DownloadTrackingPolicyHelper.shouldPromoteRecentToDownloading(false, true, false));
        assertFalse(DownloadTrackingPolicyHelper.shouldAddToDownloading(false, true, false));
    }

    @Test
    public void selectTrackedDocumentIndex_prefersActiveLoadingThenCachedVariant() {
        // Primary loading takes priority -> -1
        assertEquals(-1, DownloadTrackingPolicyHelper.selectTrackedDocumentIndex(
                true, new boolean[]{true, true}, false, new boolean[]{true, true}));

        // Otherwise first actively loading alt -> index 1
        assertEquals(1, DownloadTrackingPolicyHelper.selectTrackedDocumentIndex(
                false, new boolean[]{false, true, true}, true, new boolean[]{true, false, false}));

        // If none loading and primary exists -> -1
        assertEquals(-1, DownloadTrackingPolicyHelper.selectTrackedDocumentIndex(
                false, new boolean[]{false, false}, true, new boolean[]{true, true}));

        // If none loading and primary doesn't exist, pick first cached alt -> index 1
        assertEquals(1, DownloadTrackingPolicyHelper.selectTrackedDocumentIndex(
                false, new boolean[]{false, false}, false, new boolean[]{false, true}));

        // Fallback -> -1
        assertEquals(-1, DownloadTrackingPolicyHelper.selectTrackedDocumentIndex(
                false, null, false, null));
    }

    @Test
    public void shouldStartFallbackDownloadOnViewerExit_validatesAllGuards() {
        assertTrue(DownloadTrackingPolicyHelper.shouldStartFallbackDownloadOnViewerExit(
                true, true, false, false, false, false, true, true));

        // User cancelled or not opted into downloads store
        assertFalse(DownloadTrackingPolicyHelper.shouldStartFallbackDownloadOnViewerExit(
                false, true, false, false, false, false, true, true));

        // Not a video
        assertFalse(DownloadTrackingPolicyHelper.shouldStartFallbackDownloadOnViewerExit(
                true, false, false, false, false, false, true, true));

        // Already exists or attachPath exists
        assertFalse(DownloadTrackingPolicyHelper.shouldStartFallbackDownloadOnViewerExit(
                true, true, true, false, false, false, true, true));
        assertFalse(DownloadTrackingPolicyHelper.shouldStartFallbackDownloadOnViewerExit(
                true, true, false, true, false, false, true, true));

        // Playable already loading or cached
        assertFalse(DownloadTrackingPolicyHelper.shouldStartFallbackDownloadOnViewerExit(
                true, true, false, false, true, false, true, true));
        assertFalse(DownloadTrackingPolicyHelper.shouldStartFallbackDownloadOnViewerExit(
                true, true, false, false, false, true, true, true));

        // Not streaming or no target document
        assertFalse(DownloadTrackingPolicyHelper.shouldStartFallbackDownloadOnViewerExit(
                true, true, false, false, false, false, false, true));
        assertFalse(DownloadTrackingPolicyHelper.shouldStartFallbackDownloadOnViewerExit(
                true, true, false, false, false, false, true, false));
    }
}
