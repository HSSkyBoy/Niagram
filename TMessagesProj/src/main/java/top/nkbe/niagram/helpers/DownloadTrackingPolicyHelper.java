package top.nkbe.niagram.helpers;

/**
 * Pure JVM-testable policy rules for Downloads list tracking (#163):
 * - Excludes auxiliary HLS manifests and storyboard metadata documents from download tracking.
 * - Matches primary and playable alt_documents belonging to a message.
 * - Resolves promotion from recent downloads to active downloads and fallback video downloads on viewer exit.
 */
public final class DownloadTrackingPolicyHelper {

    public static final String MIME_HLS_MANIFEST = "application/x-mpegurl";
    public static final String MIME_STORYBOARD = "application/x-tgstoryboard";
    public static final String MIME_STORYBOARD_MAP = "application/x-tgstoryboardmap";

    private DownloadTrackingPolicyHelper() {
    }

    public static boolean isAuxiliaryVideoDocumentMime(String mimeType) {
        if (mimeType == null) {
            return false;
        }
        return MIME_HLS_MANIFEST.equalsIgnoreCase(mimeType)
                || MIME_STORYBOARD.equalsIgnoreCase(mimeType)
                || MIME_STORYBOARD_MAP.equalsIgnoreCase(mimeType);
    }

    public static boolean isDocumentBelongingToMessage(
            long docId,
            long primaryDocId,
            long[] altDocIds,
            String mimeType) {
        if (docId == 0L || isAuxiliaryVideoDocumentMime(mimeType)) {
            return false;
        }
        if (primaryDocId != 0L && docId == primaryDocId) {
            return true;
        }
        if (altDocIds != null) {
            for (long altDocId : altDocIds) {
                if (altDocId == docId) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean shouldPromoteRecentToDownloading(
            boolean inDownloadingFiles,
            boolean inRecentFiles,
            boolean isActivelyLoading) {
        return !inDownloadingFiles && inRecentFiles && isActivelyLoading;
    }

    public static boolean shouldAddToDownloading(
            boolean inDownloadingFiles,
            boolean inRecentFiles,
            boolean isActivelyLoading) {
        return !inDownloadingFiles && (!inRecentFiles || isActivelyLoading);
    }

    public static int selectTrackedDocumentIndex(
            boolean primaryLoading,
            boolean[] altLoading,
            boolean primaryExists,
            boolean[] altExists) {
        if (primaryLoading) {
            return -1;
        }
        if (altLoading != null) {
            for (int i = 0; i < altLoading.length; i++) {
                if (altLoading[i]) {
                    return i;
                }
            }
        }
        if (primaryExists) {
            return -1;
        }
        if (altExists != null) {
            for (int i = 0; i < altExists.length; i++) {
                if (altExists[i]) {
                    return i;
                }
            }
        }
        return -1;
    }

    public static boolean shouldStartFallbackDownloadOnViewerExit(
            boolean putInDownloadsStore,
            boolean isVideo,
            boolean mediaExists,
            boolean attachPathExists,
            boolean anyPlayableLoading,
            boolean anyPlayableCached,
            boolean wasStreaming,
            boolean hasTargetDocument) {
        return putInDownloadsStore
                && isVideo
                && !mediaExists
                && !attachPathExists
                && !anyPlayableLoading
                && !anyPlayableCached
                && wasStreaming
                && hasTargetDocument;
    }
}
