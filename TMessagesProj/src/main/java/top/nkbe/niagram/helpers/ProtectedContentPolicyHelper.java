package top.nkbe.niagram.helpers;

/**
 * Pure JVM-testable policy rules for honoring the "Allow Copying Protected Content"
 * setting when saving, downloading, or opening files and media from noforwards chats or messages.
 */
public final class ProtectedContentPolicyHelper {

    private ProtectedContentPolicyHelper() {
    }

    /**
     * Returns whether a noforwards restriction should block local copy/save/open actions.
     */
    public static boolean shouldBlockNoForwards(boolean isNoForwards, boolean allowCopyProtectedContent) {
        return isNoForwards && !allowCopyProtectedContent;
    }

    /**
     * Returns whether a selected message in chat action mode can be saved to Downloads or Music.
     * View-once round videos and view-once voice messages remain excluded from batch save.
     */
    public static boolean canSaveSelectedMessage(
            boolean isPeerNoForwards,
            boolean isMessageNoForwards,
            boolean isRoundOnce,
            boolean isVoiceOnce,
            boolean allowCopyProtectedContent) {
        if (isRoundOnce || isVoiceOnce) {
            return false;
        }
        return !shouldBlockNoForwards(isPeerNoForwards || isMessageNoForwards, allowCopyProtectedContent);
    }

    /**
     * Returns whether a rich-message document or audio block can expose its save-to-downloads option.
     * Scheduled messages and paid media remain restricted.
     */
    public static boolean canSaveRichDocument(
            boolean hasMessageOwner,
            boolean isScheduledMode,
            boolean isPeerNoForwards,
            boolean isMessageNoForwards,
            boolean isPaidMedia,
            boolean allowCopyProtectedContent) {
        if (!hasMessageOwner || isScheduledMode || isPaidMedia) {
            return false;
        }
        return !shouldBlockNoForwards(isPeerNoForwards || isMessageNoForwards, allowCopyProtectedContent);
    }

    /**
     * Returns whether a downloaded document in the Downloads tab must be forced into
     * PhotoViewer instead of opening externally via openDocument().
     */
    public static boolean shouldForceOpenInPhotoViewer(
            boolean canPreviewDocument,
            boolean isMessageNoForwards,
            boolean isChatNoForwards,
            boolean allowCopyProtectedContent) {
        return canPreviewDocument
                || shouldBlockNoForwards(isMessageNoForwards || isChatNoForwards, allowCopyProtectedContent);
    }
}
