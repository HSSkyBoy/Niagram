package top.nkbe.niagram.helpers;

/**
 * Pure state helpers for link-preview search behavior when DisableLinkPreviewByDefault or
 * per-chat link preview overrides are configured.
 */
public final class LinkPreviewStateHelper {

    public static final int STATUS_UNSUPPORTED = 0;
    public static final int STATUS_ENABLED = 1;
    public static final int STATUS_DISABLED = 2;

    private LinkPreviewStateHelper() {
    }

    /**
     * Resolves whether link preview lookup should be enabled by default for composer resets,
     * paste events, or cleared input.
     */
    public static boolean shouldEnableWebPageSearchByDefault(int disableLinkPreviewStatus, boolean disableLinkPreviewByDefault) {
        if (disableLinkPreviewStatus == STATUS_DISABLED) {
            return false;
        }
        if (disableLinkPreviewStatus == STATUS_ENABLED) {
            return true;
        }
        return !disableLinkPreviewByDefault;
    }

    /**
     * Resolves whether editing an existing message should search for link previews.
     * Existing non-manual webpages keep their preview behavior; otherwise respects the default state.
     */
    public static boolean shouldSearchWebPagesOnEdit(
        boolean hasExistingNonEmptyWebPage,
        boolean manualWebPageRemoved,
        boolean isTextOrEmojiMessage,
        int disableLinkPreviewStatus,
        boolean disableLinkPreviewByDefault
    ) {
        if (!isTextOrEmojiMessage) {
            return false;
        }
        if (hasExistingNonEmptyWebPage) {
            return !manualWebPageRemoved;
        }
        return shouldEnableWebPageSearchByDefault(disableLinkPreviewStatus, disableLinkPreviewByDefault);
    }

    /**
     * Resolves whether applying a saved draft should enable link preview lookup.
     */
    public static boolean shouldSearchWebPagesFromDraft(
        boolean draftNoWebpage,
        int disableLinkPreviewStatus,
        boolean disableLinkPreviewByDefault
    ) {
        if (!shouldEnableWebPageSearchByDefault(disableLinkPreviewStatus, disableLinkPreviewByDefault)) {
            return false;
        }
        return !draftNoWebpage;
    }
}
