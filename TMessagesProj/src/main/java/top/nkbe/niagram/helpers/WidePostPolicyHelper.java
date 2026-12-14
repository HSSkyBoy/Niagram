package top.nkbe.niagram.helpers;

/**
 * Pure JVM-testable eligibility rules and horizontal geometry calculations for wide channel posts.
 */
public final class WidePostPolicyHelper {

    public static final int BUBBLE_HORIZONTAL_MARGIN_DP = 9;
    public static final int SIDE_BUTTON_EXTRA_DP = 40;
    public static final int BUBBLE_TEXT_HORIZONTAL_PADDING_DP = 31;
    public static final int MEDIA_BUBBLE_OUTER_INSET_DP = 9;
    public static final int MEDIA_BUBBLE_INNER_INSET_DP = 17;

    public static final int MIN_BUBBLE_WIDTH_DP = 120;
    public static final int MIN_TEXT_WIDTH_DP = 80;
    public static final int MIN_MEDIA_WIDTH_DP = 100;

    public static final int ALBUM_AVATAR_UNITS = 108;
    public static final int MIN_ALBUM_SPAN = 700;
    public static final int MAX_ALBUM_SPAN = 985;

    // Must match MessageObject constants without coupling pure helper to Android framework classes.
    public static final int MESSAGE_TYPE_PHONE_CALL = 16;
    public static final int MESSAGE_TYPE_STORY = 23;
    public static final int MESSAGE_TYPE_JOINED_CHANNEL = 27;

    private WidePostPolicyHelper() {
    }

    /**
     * Converts dp to pixels using the same ceiling rounding rule as AndroidUtilities.dp().
     */
    public static int dp(float valueDp, float density) {
        if (valueDp <= 0f || density <= 0f) {
            return 0;
        }
        return (int) Math.ceil(density * valueDp);
    }

    /**
     * Returns whether a message should stretch horizontally as a wide channel post.
     */
    public static boolean isWidePostEligible(
            boolean featureEnabled,
            boolean compactMode,
            boolean outOwner,
            boolean sponsored,
            boolean sendPreview,
            boolean repostPreview,
            boolean preview,
            boolean saved,
            boolean repliesChat,
            boolean broadcastChannelPost,
            boolean shouldDrawWithoutBackground,
            boolean anyKindOfSticker,
            boolean dice,
            boolean serviceMessage,
            int messageType
    ) {
        if (!featureEnabled || compactMode || outOwner) {
            return false;
        }
        if (sponsored || sendPreview || repostPreview || preview || saved || repliesChat) {
            return false;
        }
        if (!broadcastChannelPost) {
            return false;
        }
        if (shouldDrawWithoutBackground || anyKindOfSticker || dice || serviceMessage) {
            return false;
        }
        return messageType != MESSAGE_TYPE_JOINED_CHANNEL
                && messageType != MESSAGE_TYPE_STORY
                && messageType != MESSAGE_TYPE_PHONE_CALL;
    }

    /**
     * Resolves right-side margin in dp outside the bubble, reserving space when a floating side
     * button (share / forward / go-to) is drawn so it never clips off the screen edge.
     */
    public static int resolveRightReserveDp(boolean hasRightSideButton) {
        return hasRightSideButton
                ? (BUBBLE_HORIZONTAL_MARGIN_DP + SIDE_BUTTON_EXTRA_DP)
                : BUBBLE_HORIZONTAL_MARGIN_DP;
    }

    /**
     * Computes the target backgroundWidth in pixels for an incoming wide channel post.
     */
    public static int computeTargetBackgroundWidth(
            int containerWidthPx,
            int leftReservePx,
            boolean hasRightSideButton,
            boolean mediaBackground,
            float density
    ) {
        int safeLeft = Math.max(0, leftReservePx);
        int rightReservePx = dp(resolveRightReserveDp(hasRightSideButton), density);
        int mediaOuterInset = mediaBackground ? dp(MEDIA_BUBBLE_OUTER_INSET_DP, density) : 0;
        int minWidth = dp(MIN_BUBBLE_WIDTH_DP, density);
        int available = containerWidthPx - safeLeft - rightReservePx - mediaOuterInset;
        return Math.max(minWidth, available);
    }

    /**
     * Computes maximum text wrapping width (matching MessageObject#getMaxMessageTextWidth)
     * so full-width text plus extra bubble padding lands flush inside target backgroundWidth.
     */
    public static int computeMaxTextWidth(
            int containerWidthPx,
            int leftReservePx,
            boolean hasRightSideButton,
            int extraTextXPx,
            float density
    ) {
        int targetBgWidth = computeTargetBackgroundWidth(
                containerWidthPx, leftReservePx, hasRightSideButton, false, density);
        int paddingPx = dp(BUBBLE_TEXT_HORIZONTAL_PADDING_DP, density) + Math.max(0, extraTextXPx) * 2;
        int minTextWidth = dp(MIN_TEXT_WIDTH_DP, density);
        return Math.max(minTextWidth, targetBgWidth - paddingPx);
    }

    /**
     * Computes maximum photo/video width so standalone wide channel media aligns within the same
     * right margin as text bubbles without touching the floating side button.
     */
    public static int computeMaxMediaWidth(
            int containerWidthPx,
            int leftReservePx,
            boolean hasRightSideButton,
            float density
    ) {
        int targetBgWidth = computeTargetBackgroundWidth(
                containerWidthPx, leftReservePx, hasRightSideButton, false, density);
        int insetPx = dp(MEDIA_BUBBLE_INNER_INSET_DP, density);
        int minMediaWidth = dp(MIN_MEDIA_WIDTH_DP, density);
        return Math.max(minMediaWidth, targetBgWidth - insetPx);
    }

    /**
     * Computes GroupedMessages maxSizeWidth in [700, 985] out of 1000 grid span units so channel
     * media albums expand cleanly to the horizontal edge (or beside the side share button).
     */
    public static int computeAlbumMaxSpan(
            int containerWidthPx,
            boolean hasRightSideButton,
            boolean drawAvatar,
            float density
    ) {
        if (containerWidthPx <= 0) {
            return MAX_ALBUM_SPAN;
        }
        int rightReservePx = dp(resolveRightReserveDp(hasRightSideButton), density);
        int availablePx = Math.max(1, containerWidthPx - rightReservePx);
        int rawSpan = Math.round(availablePx * 1000f / containerWidthPx);
        if (drawAvatar) {
            rawSpan -= ALBUM_AVATAR_UNITS;
        }
        return Math.max(MIN_ALBUM_SPAN, Math.min(MAX_ALBUM_SPAN, rawSpan));
    }
}
