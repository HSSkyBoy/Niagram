package top.nkbe.niagram.helpers;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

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
}
