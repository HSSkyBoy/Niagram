package top.nkbe.niagram.helpers;

/**
 * Pure media list indexing and pagination helpers for PhotoViewer when messages
 * are skipped by spoiler, group, or AyuFilter rules.
 */
public final class PhotoViewerMediaFilterHelper {

    private PhotoViewerMediaFilterHelper() {
    }

    /**
     * Resolves the index of the target message inside the loaded media list.
     *
     * @param dialogIds        dialog IDs aligned with {@code messageIds}
     * @param messageIds       message IDs in display order
     * @param targetDialogId   dialog ID of the initially opened message
     * @param targetMessageId  message ID of the initially opened message
     * @param preferDialogMatch true when merged dialogs are active and IDs may collide across dialogs
     * @return matched index or {@code -1} if absent
     */
    public static int findMessageIndex(
            long[] dialogIds,
            int[] messageIds,
            long targetDialogId,
            int targetMessageId,
            boolean preferDialogMatch) {
        if (messageIds == null || messageIds.length == 0) {
            return -1;
        }
        int idMatchIndex = -1;
        for (int i = 0; i < messageIds.length; i++) {
            if (messageIds[i] != targetMessageId) {
                continue;
            }
            if (preferDialogMatch && dialogIds != null && i < dialogIds.length) {
                if (dialogIds[i] == targetDialogId) {
                    return i;
                }
                if (idMatchIndex == -1) {
                    idMatchIndex = i;
                }
            } else {
                return i;
            }
        }
        return idMatchIndex;
    }

    /**
     * Prevents pagination max_id from falling back to {@code 0} when every message
     * in the current batch was filtered out.
     */
    public static int resolveFallbackMaxId(int currentMaxId, boolean tempListEmpty, int batchTailMessageId) {
        if (!tempListEmpty || batchTailMessageId == 0) {
            return currentMaxId;
        }
        return batchTailMessageId;
    }

    /**
     * Computes the target index in the filtered media array without mutating the
     * original index while iterating.
     */
    public static int resolveOpeningIndex(int originalIndex, boolean[] keepFlags) {
        if (keepFlags == null || keepFlags.length == 0 || originalIndex < 0) {
            return originalIndex;
        }
        int limit = Math.min(originalIndex, keepFlags.length);
        int keptBeforeOrAt = 0;
        for (int i = 0; i < limit; i++) {
            if (keepFlags[i]) {
                keptBeforeOrAt++;
            }
        }
        if (originalIndex < keepFlags.length) {
            return keptBeforeOrAt;
        }
        return Math.max(0, keptBeforeOrAt - 1);
    }
}
