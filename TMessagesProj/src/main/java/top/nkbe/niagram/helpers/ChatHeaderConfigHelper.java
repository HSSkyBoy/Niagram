package top.nkbe.niagram.helpers;

import top.nkbe.niagram.config.NyaConfig;

/**
 * Centralizes iOS floating capsule chat header options, pure layout math, and resets.
 */
public final class ChatHeaderConfigHelper {
    public static final int AVATAR_LEFT = 0;
    public static final int AVATAR_RIGHT = 1;
    public static final int AVATAR_HIDDEN = 2;

    public static final boolean DEFAULT_COMPACT_CAPSULE = false;
    public static final int DEFAULT_AVATAR_POSITION = AVATAR_LEFT;
    public static final boolean DEFAULT_CENTER_TITLE = false;
    public static final boolean DEFAULT_HIDE_CAPSULE_BG = false;
    public static final boolean DEFAULT_HIDE_TOPIC_ICON = false;

    public static final class CenteredTitleMigration {
        public final boolean centerActionBarTitle;
        public final int centerActionBarTitleType;
        public final boolean chatHeaderCenterTitle;

        public CenteredTitleMigration(boolean centerActionBarTitle, int centerActionBarTitleType, boolean chatHeaderCenterTitle) {
            this.centerActionBarTitle = centerActionBarTitle;
            this.centerActionBarTitleType = centerActionBarTitleType;
            this.chatHeaderCenterTitle = chatHeaderCenterTitle;
        }
    }

    public static final class HeaderLayout {
        public final int avatarLeft;
        public final int titleLeft;
        public final int subtitleLeft;
        public final int textRegionLeft;
        public final int textRegionWidth;

        public HeaderLayout(int avatarLeft, int titleLeft, int subtitleLeft, int textRegionLeft, int textRegionWidth) {
            this.avatarLeft = avatarLeft;
            this.titleLeft = titleLeft;
            this.subtitleLeft = subtitleLeft;
            this.textRegionLeft = textRegionLeft;
            this.textRegionWidth = textRegionWidth;
        }
    }

    private ChatHeaderConfigHelper() {
    }

    public static int clampAvatarPosition(int position) {
        return Math.max(AVATAR_LEFT, Math.min(AVATAR_HIDDEN, position));
    }

    public static boolean isCompactCapsule() {
        return NyaConfig.INSTANCE.getChatHeaderCompactCapsule().Bool();
    }

    public static int getAvatarPosition() {
        return clampAvatarPosition(NyaConfig.INSTANCE.getChatHeaderAvatarPosition().Int());
    }

    public static boolean isCenterTitle() {
        return NyaConfig.INSTANCE.getChatHeaderCenterTitle().Bool();
    }

    public static boolean isHideCapsuleBg() {
        return NyaConfig.INSTANCE.getChatHeaderHideCapsuleBg().Bool();
    }

    public static boolean isHideTopicIcon() {
        return NyaConfig.INSTANCE.getChatHeaderHideTopicIcon().Bool();
    }

    public static boolean isHideAvatarArrowBadge() {
        return NyaConfig.INSTANCE.getHideAvatarArrowBadge().Bool();
    }

    public static void resetDefaults() {
        NyaConfig.INSTANCE.getChatHeaderCompactCapsule().setConfigBool(DEFAULT_COMPACT_CAPSULE);
        NyaConfig.INSTANCE.getChatHeaderAvatarPosition().setConfigInt(DEFAULT_AVATAR_POSITION);
        NyaConfig.INSTANCE.getChatHeaderCenterTitle().setConfigBool(DEFAULT_CENTER_TITLE);
        NyaConfig.INSTANCE.getChatHeaderHideCapsuleBg().setConfigBool(DEFAULT_HIDE_CAPSULE_BG);
        NyaConfig.INSTANCE.getChatHeaderHideTopicIcon().setConfigBool(DEFAULT_HIDE_TOPIC_ICON);
    }

    public static boolean shouldUseForumGlassRadius(
            boolean isForum,
            boolean actionBarCentered,
            boolean customHeaderMode,
            boolean compactCapsule,
            boolean centerTitle,
            int avatarPosition,
            boolean hasVisibleAvatar) {
        if (!isForum || actionBarCentered) {
            return false;
        }
        if (!customHeaderMode) {
            return true;
        }
        return !compactCapsule
                && !centerTitle
                && clampAvatarPosition(avatarPosition) == AVATAR_LEFT
                && hasVisibleAvatar;
    }

    public static boolean shouldShowCommunityBadge(
            boolean hasLinkedCommunity,
            boolean avatarImageIsHidden,
            boolean isCentered,
            boolean hasVisibleAvatar,
            boolean hideAvatarArrowBadge) {
        return hasLinkedCommunity
                && !avatarImageIsHidden
                && !isCentered
                && hasVisibleAvatar
                && !hideAvatarArrowBadge;
    }

    public static boolean shouldShowTopicIcon(
            boolean isTopicOrBotForum,
            boolean customHeaderMode,
            int avatarPosition,
            boolean avatarHiddenByAction,
            boolean hideTopicIcon) {
        if (!isTopicOrBotForum || hideTopicIcon) {
            return false;
        }
        if (!customHeaderMode) {
            return true;
        }
        return clampAvatarPosition(avatarPosition) != AVATAR_HIDDEN && !avatarHiddenByAction;
    }

    /**
     * Migrates legacy CenterActionBarTitleType == 3 (ChatsOnly) once into ChatHeaderCenterTitle
     * while clamping general centered-title mode to non-chat options (0..2).
     */
    public static CenteredTitleMigration resolveLegacyCenteredTitleMigration(
            boolean legacyCenterEnabled,
            int legacyCenterType,
            boolean hasSavedChatHeaderCenterTitle,
            boolean currentChatHeaderCenterTitle) {
        if (legacyCenterType == 3) {
            boolean nextHeaderCenter = (!hasSavedChatHeaderCenterTitle && legacyCenterEnabled)
                    || currentChatHeaderCenterTitle;
            return new CenteredTitleMigration(false, 0, nextHeaderCenter);
        }
        int clampedType = (legacyCenterType >= 0 && legacyCenterType <= 2) ? legacyCenterType : (legacyCenterEnabled ? 1 : 0);
        boolean nextEnabled = legacyCenterEnabled && clampedType != 0;
        return new CenteredTitleMigration(nextEnabled, nextEnabled ? clampedType : 0, currentChatHeaderCenterTitle);
    }

    public static int computeCompactBoxWidth(int visualWidthPx, boolean hasAvatar, int minWithAvatarPx, int minNoAvatarPx, int maxAvailablePx) {
        int minWidth = hasAvatar ? minWithAvatarPx : minNoAvatarPx;
        return Math.max(0, Math.min(maxAvailablePx, Math.max(visualWidthPx, minWidth)));
    }

    public static HeaderLayout computeHeaderLayout(
            int boxLeft,
            int boxWidth,
            int avatarWidth,
            int avatarGap,
            int textEdgePadding,
            int titleWidth,
            int subtitleWidth,
            int avatarPosition,
            boolean hasAvatar,
            boolean centerTitle) {
        int clampedPos = clampAvatarPosition(avatarPosition);
        int avatarLeft;
        int textRegionLeft;
        int textRegionRight;
        if (hasAvatar && clampedPos == AVATAR_LEFT) {
            avatarLeft = boxLeft;
            textRegionLeft = boxLeft + avatarWidth + avatarGap;
            textRegionRight = boxLeft + boxWidth - textEdgePadding;
        } else if (hasAvatar && clampedPos == AVATAR_RIGHT) {
            avatarLeft = boxLeft + boxWidth - avatarWidth;
            textRegionLeft = boxLeft + textEdgePadding;
            textRegionRight = avatarLeft - avatarGap;
        } else {
            avatarLeft = boxLeft;
            textRegionLeft = boxLeft + textEdgePadding;
            textRegionRight = boxLeft + boxWidth - textEdgePadding;
        }
        int textRegionWidth = Math.max(0, textRegionRight - textRegionLeft);
        int titleLeft;
        int subtitleLeft;
        if (centerTitle) {
            titleLeft = textRegionLeft + Math.max(0, (textRegionWidth - titleWidth) / 2);
            subtitleLeft = textRegionLeft + Math.max(0, (textRegionWidth - subtitleWidth) / 2);
        } else {
            titleLeft = textRegionLeft;
            subtitleLeft = textRegionLeft;
        }
        return new HeaderLayout(avatarLeft, titleLeft, subtitleLeft, textRegionLeft, textRegionWidth);
    }

    public static int computeCenteredPillLeft(
            int containerWidth,
            int leftBound,
            int rightBound,
            int pillWidth,
            boolean preferScreenCenter) {
        final int safeRight = Math.max(leftBound, rightBound);
        final int available = safeRight - leftBound;
        final int clampedWidth = Math.min(Math.max(0, pillWidth), available);
        if (!preferScreenCenter || containerWidth <= 0) {
            return leftBound + (available - clampedWidth) / 2;
        }
        final int idealLeft = (containerWidth - clampedWidth) / 2;
        return Math.max(leftBound, Math.min(idealLeft, safeRight - clampedWidth));
    }

    /**
     * Adjusts centered title/subtitle horizontal placement to align with the full parent
     * screen center when the non-compact container has asymmetric left/right margins.
     */
    public static HeaderLayout computeScreenCenteredHeaderLayout(
            int boxLeft,
            int boxWidth,
            int avatarWidth,
            int avatarGap,
            int textEdgePadding,
            int titleWidth,
            int subtitleWidth,
            int avatarPosition,
            boolean hasAvatar,
            boolean centerTitle,
            int containerLeftOffset,
            int parentWidth) {
        HeaderLayout base = computeHeaderLayout(
                boxLeft, boxWidth, avatarWidth, avatarGap, textEdgePadding,
                titleWidth, subtitleWidth, avatarPosition, hasAvatar, centerTitle);
        if (!centerTitle || parentWidth <= 0 || base.textRegionWidth <= 0) {
            return base;
        }
        int screenTextLeft = containerLeftOffset + base.textRegionLeft;
        int screenTextRight = screenTextLeft + base.textRegionWidth;
        int screenCenter = parentWidth / 2;
        int leftSpan = screenCenter - screenTextLeft;
        int rightSpan = screenTextRight - screenCenter;
        int halfSpan = Math.min(leftSpan, rightSpan);
        if (halfSpan <= 0) {
            return base;
        }
        int centeredRegionLeft = base.textRegionLeft + (leftSpan - halfSpan);
        int centeredRegionWidth = halfSpan * 2;
        int titleLeft = titleWidth <= centeredRegionWidth
                ? centeredRegionLeft + (centeredRegionWidth - titleWidth) / 2
                : base.titleLeft;
        int subtitleLeft = subtitleWidth <= centeredRegionWidth
                ? centeredRegionLeft + (centeredRegionWidth - subtitleWidth) / 2
                : base.subtitleLeft;
        return new HeaderLayout(base.avatarLeft, titleLeft, subtitleLeft, base.textRegionLeft, base.textRegionWidth);
    }
}
