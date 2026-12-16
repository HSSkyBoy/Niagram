package top.nkbe.niagram.helpers;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ChatHeaderConfigHelperTest {

    @Test
    public void clampAvatarPosition_boundsOutOfRangeValues() {
        assertEquals(ChatHeaderConfigHelper.AVATAR_LEFT, ChatHeaderConfigHelper.clampAvatarPosition(-5));
        assertEquals(ChatHeaderConfigHelper.AVATAR_LEFT, ChatHeaderConfigHelper.clampAvatarPosition(0));
        assertEquals(ChatHeaderConfigHelper.AVATAR_RIGHT, ChatHeaderConfigHelper.clampAvatarPosition(1));
        assertEquals(ChatHeaderConfigHelper.AVATAR_HIDDEN, ChatHeaderConfigHelper.clampAvatarPosition(2));
        assertEquals(ChatHeaderConfigHelper.AVATAR_HIDDEN, ChatHeaderConfigHelper.clampAvatarPosition(99));
    }

    @Test
    public void computeCompactBoxWidth_respectsMinimumsAndMaximum() {
        assertEquals(148, ChatHeaderConfigHelper.computeCompactBoxWidth(90, true, 148, 96, 400));
        assertEquals(96, ChatHeaderConfigHelper.computeCompactBoxWidth(60, false, 148, 96, 400));
        assertEquals(250, ChatHeaderConfigHelper.computeCompactBoxWidth(250, true, 148, 96, 400));
        assertEquals(320, ChatHeaderConfigHelper.computeCompactBoxWidth(450, true, 148, 96, 320));
        assertEquals(0, ChatHeaderConfigHelper.computeCompactBoxWidth(200, true, 148, 96, -10));
    }

    @Test
    public void computeHeaderLayout_avatarLeft_leftAndCentered() {
        ChatHeaderConfigHelper.HeaderLayout leftAligned = ChatHeaderConfigHelper.computeHeaderLayout(
                10, 300, 40, 8, 8, 120, 80, ChatHeaderConfigHelper.AVATAR_LEFT, true, false);
        assertEquals(10, leftAligned.avatarLeft);
        assertEquals(58, leftAligned.textRegionLeft);
        assertEquals(244, leftAligned.textRegionWidth); // (10 + 300 - 8) - 58 = 244
        assertEquals(58, leftAligned.titleLeft);
        assertEquals(58, leftAligned.subtitleLeft);

        ChatHeaderConfigHelper.HeaderLayout centered = ChatHeaderConfigHelper.computeHeaderLayout(
                10, 300, 40, 8, 8, 120, 80, ChatHeaderConfigHelper.AVATAR_LEFT, true, true);
        assertEquals(10, centered.avatarLeft);
        assertEquals(58 + (244 - 120) / 2, centered.titleLeft);
        assertEquals(58 + (244 - 80) / 2, centered.subtitleLeft);
    }

    @Test
    public void computeHeaderLayout_avatarRight_leftAndCentered() {
        ChatHeaderConfigHelper.HeaderLayout leftAligned = ChatHeaderConfigHelper.computeHeaderLayout(
                10, 300, 40, 8, 8, 120, 80, ChatHeaderConfigHelper.AVATAR_RIGHT, true, false);
        assertEquals(270, leftAligned.avatarLeft); // 10 + 300 - 40
        assertEquals(18, leftAligned.textRegionLeft); // 10 + 8
        assertEquals(244, leftAligned.textRegionWidth); // (270 - 8) - 18 = 244
        assertEquals(18, leftAligned.titleLeft);
        assertEquals(18, leftAligned.subtitleLeft);

        ChatHeaderConfigHelper.HeaderLayout centered = ChatHeaderConfigHelper.computeHeaderLayout(
                10, 300, 40, 8, 8, 120, 80, ChatHeaderConfigHelper.AVATAR_RIGHT, true, true);
        assertEquals(270, centered.avatarLeft);
        assertEquals(18 + (244 - 120) / 2, centered.titleLeft);
        assertEquals(18 + (244 - 80) / 2, centered.subtitleLeft);
    }

    @Test
    public void computeHeaderLayout_avatarHidden_leftAndCentered_andOverflowClamp() {
        ChatHeaderConfigHelper.HeaderLayout leftAligned = ChatHeaderConfigHelper.computeHeaderLayout(
                10, 300, 40, 8, 8, 120, 80, ChatHeaderConfigHelper.AVATAR_HIDDEN, true, false);
        assertEquals(18, leftAligned.textRegionLeft);
        assertEquals(284, leftAligned.textRegionWidth); // 300 - 16
        assertEquals(18, leftAligned.titleLeft);
        assertEquals(18, leftAligned.subtitleLeft);

        ChatHeaderConfigHelper.HeaderLayout centered = ChatHeaderConfigHelper.computeHeaderLayout(
                10, 300, 40, 8, 8, 120, 80, ChatHeaderConfigHelper.AVATAR_HIDDEN, false, true);
        assertEquals(18 + (284 - 120) / 2, centered.titleLeft);
        assertEquals(18 + (284 - 80) / 2, centered.subtitleLeft);

        ChatHeaderConfigHelper.HeaderLayout overflow = ChatHeaderConfigHelper.computeHeaderLayout(
                10, 120, 40, 8, 8, 200, 150, ChatHeaderConfigHelper.AVATAR_LEFT, true, true);
        assertEquals(58, overflow.textRegionLeft);
        assertEquals(64, overflow.textRegionWidth);
        assertEquals(58, overflow.titleLeft);
        assertEquals(58, overflow.subtitleLeft);
    }

    @Test
    public void shouldUseForumGlassRadius_onlyTrueForFullWidthLeftAvatarForumWithVisibleAvatar() {
        assertFalse(ChatHeaderConfigHelper.shouldUseForumGlassRadius(
                false, false, true, false, false, ChatHeaderConfigHelper.AVATAR_LEFT, true));
        assertFalse(ChatHeaderConfigHelper.shouldUseForumGlassRadius(
                true, true, true, false, false, ChatHeaderConfigHelper.AVATAR_LEFT, true));
        assertFalse(ChatHeaderConfigHelper.shouldUseForumGlassRadius(
                true, false, true, true, false, ChatHeaderConfigHelper.AVATAR_LEFT, true));
        assertFalse(ChatHeaderConfigHelper.shouldUseForumGlassRadius(
                true, false, true, false, true, ChatHeaderConfigHelper.AVATAR_LEFT, true));
        assertFalse(ChatHeaderConfigHelper.shouldUseForumGlassRadius(
                true, false, true, false, false, ChatHeaderConfigHelper.AVATAR_RIGHT, true));
        assertFalse(ChatHeaderConfigHelper.shouldUseForumGlassRadius(
                true, false, true, false, false, ChatHeaderConfigHelper.AVATAR_HIDDEN, true));
        assertFalse(ChatHeaderConfigHelper.shouldUseForumGlassRadius(
                true, false, true, false, false, ChatHeaderConfigHelper.AVATAR_LEFT, false));
        assertTrue(ChatHeaderConfigHelper.shouldUseForumGlassRadius(
                true, false, true, false, false, ChatHeaderConfigHelper.AVATAR_LEFT, true));
    }

    @Test
    public void shouldShowCommunityBadge_andTopicIcon_respectVisibilityFlags() {
        assertFalse(ChatHeaderConfigHelper.shouldShowCommunityBadge(true, false, false, false, false));
        assertFalse(ChatHeaderConfigHelper.shouldShowCommunityBadge(true, false, false, true, true));
        assertFalse(ChatHeaderConfigHelper.shouldShowCommunityBadge(false, false, false, true, false));
        assertTrue(ChatHeaderConfigHelper.shouldShowCommunityBadge(true, false, false, true, false));

        assertFalse(ChatHeaderConfigHelper.shouldShowTopicIcon(true, true, ChatHeaderConfigHelper.AVATAR_HIDDEN, false, false));
        assertFalse(ChatHeaderConfigHelper.shouldShowTopicIcon(true, true, ChatHeaderConfigHelper.AVATAR_LEFT, true, false));
        assertFalse(ChatHeaderConfigHelper.shouldShowTopicIcon(true, true, ChatHeaderConfigHelper.AVATAR_LEFT, false, true));
        assertTrue(ChatHeaderConfigHelper.shouldShowTopicIcon(true, true, ChatHeaderConfigHelper.AVATAR_LEFT, false, false));
        assertTrue(ChatHeaderConfigHelper.shouldShowTopicIcon(true, true, ChatHeaderConfigHelper.AVATAR_RIGHT, false, false));
    }

    @Test
    public void resolveLegacyCenteredTitleMigration_handlesChatsOnlyAndOutOfRange() {
        ChatHeaderConfigHelper.CenteredTitleMigration migratedChatsOnly =
                ChatHeaderConfigHelper.resolveLegacyCenteredTitleMigration(true, 3, false, false);
        assertFalse(migratedChatsOnly.centerActionBarTitle);
        assertEquals(0, migratedChatsOnly.centerActionBarTitleType);
        assertTrue(migratedChatsOnly.chatHeaderCenterTitle);

        ChatHeaderConfigHelper.CenteredTitleMigration respectsExistingHeaderPref =
                ChatHeaderConfigHelper.resolveLegacyCenteredTitleMigration(true, 3, true, false);
        assertFalse(respectsExistingHeaderPref.centerActionBarTitle);
        assertEquals(0, respectsExistingHeaderPref.centerActionBarTitleType);
        assertFalse(respectsExistingHeaderPref.chatHeaderCenterTitle);

        ChatHeaderConfigHelper.CenteredTitleMigration keepsSettingsOnly =
                ChatHeaderConfigHelper.resolveLegacyCenteredTitleMigration(true, 2, false, false);
        assertTrue(keepsSettingsOnly.centerActionBarTitle);
        assertEquals(2, keepsSettingsOnly.centerActionBarTitleType);
        assertFalse(keepsSettingsOnly.chatHeaderCenterTitle);
    }

    @Test
    public void computeCenteredPillLeft_prefersScreenCenterAndClampsAgainstSideCapsules() {
        // Private chat: containerWidth = 1080, left capsule ends at 174, right capsule (Call + Menu) starts at 790
        // Narrow title pill (width = 360) should sit dead-center on screen: (1080 - 360) / 2 = 360
        assertEquals(360, ChatHeaderConfigHelper.computeCenteredPillLeft(1080, 174, 790, 360, true));

        // Wider pill (width = 520) would ideally start at 280 -> right edge 800 > 790, so it clamps to 790 - 520 = 270
        assertEquals(270, ChatHeaderConfigHelper.computeCenteredPillLeft(1080, 174, 790, 520, true));

        // Pill wider than available space clamps to leftBound
        assertEquals(174, ChatHeaderConfigHelper.computeCenteredPillLeft(1080, 174, 790, 700, true));

        // When preferScreenCenter is false, centers within [leftBound, rightBound] as before
        assertEquals(174 + (790 - 174 - 360) / 2,
                ChatHeaderConfigHelper.computeCenteredPillLeft(1080, 174, 790, 360, false));
    }

    @Test
    public void computeScreenCenteredHeaderLayout_compensatesAsymmetricContainerMargins() {
        // Parent 1260px, leftMargin=156 (52dp), rightMargin=276 (92dp) -> container width=828 at [156..984].
        // Hidden avatar: text region in screen coords is [156+24, 984-24] = [180..960].
        // Screen center=630 has leftSpan=450, rightSpan=330 -> halfSpan=330 -> symmetric [300..960].
        ChatHeaderConfigHelper.HeaderLayout hiddenAvatar = ChatHeaderConfigHelper.computeScreenCenteredHeaderLayout(
                0, 828, 120, 24, 24, 120, 80,
                ChatHeaderConfigHelper.AVATAR_HIDDEN, false, true, 156, 1260);
        assertEquals(630, 156 + hiddenAvatar.titleLeft + 60);
        assertEquals(630, 156 + hiddenAvatar.subtitleLeft + 40);

        // Title wider than symmetric span falls back within full textRegion without clipping.
        ChatHeaderConfigHelper.HeaderLayout wideTitle = ChatHeaderConfigHelper.computeScreenCenteredHeaderLayout(
                0, 828, 120, 24, 24, 700, 80,
                ChatHeaderConfigHelper.AVATAR_HIDDEN, false, true, 156, 1260);
        assertEquals(24 + (780 - 700) / 2, wideTitle.titleLeft);
        assertEquals(630, 156 + wideTitle.subtitleLeft + 40);
    }
}
