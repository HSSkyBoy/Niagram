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

    public static void resetDefaults() {
        NyaConfig.INSTANCE.getChatHeaderCompactCapsule().setConfigBool(DEFAULT_COMPACT_CAPSULE);
        NyaConfig.INSTANCE.getChatHeaderAvatarPosition().setConfigInt(DEFAULT_AVATAR_POSITION);
        NyaConfig.INSTANCE.getChatHeaderCenterTitle().setConfigBool(DEFAULT_CENTER_TITLE);
        NyaConfig.INSTANCE.getChatHeaderHideCapsuleBg().setConfigBool(DEFAULT_HIDE_CAPSULE_BG);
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
}
