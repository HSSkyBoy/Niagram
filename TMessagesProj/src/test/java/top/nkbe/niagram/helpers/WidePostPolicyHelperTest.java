package top.nkbe.niagram.helpers;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WidePostPolicyHelperTest {

    @Test
    public void eligibleOnlyForIncomingBroadcastChannelPostsWhenEnabledAndNotCompact() {
        assertTrue(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, false, false, false, true, false, false, false, false, 0
        ));

        // Disabled or compact mode or outgoing user message
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                false, false, false, false, false, false, false, false, false, true, false, false, false, false, 0
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, true, false, false, false, false, false, false, false, true, false, false, false, false, 0
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, true, false, false, false, false, false, false, true, false, false, false, false, 0
        ));

        // Not a broadcast channel post (PM / group / monoforum)
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, false, false, false, false, false, false, false, false, 0
        ));

        // Excluded contexts: sponsored, previews, saved, replies chat
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, true, false, false, false, false, false, true, false, false, false, false, 0
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, true, false, false, false, false, true, false, false, false, false, 0
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, true, false, false, false, true, false, false, false, false, 0
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, true, false, false, true, false, false, false, false, 0
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, false, true, false, true, false, false, false, false, 0
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, false, false, true, true, false, false, false, false, 0
        ));

        // Excluded bubbleless / special message types: stickers, dice, service, story, call, recommendations
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, false, false, false, true, true, false, false, false, 0
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, false, false, false, true, false, true, false, false, 0
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, false, false, false, true, false, false, true, false, 0
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, false, false, false, true, false, false, false, true, 0
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, false, false, false, true, false, false, false, false,
                WidePostPolicyHelper.MESSAGE_TYPE_STORY
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, false, false, false, true, false, false, false, false,
                WidePostPolicyHelper.MESSAGE_TYPE_JOINED_CHANNEL
        ));
        assertFalse(WidePostPolicyHelper.isWidePostEligible(
                true, false, false, false, false, false, false, false, false, true, false, false, false, false,
                WidePostPolicyHelper.MESSAGE_TYPE_PHONE_CALL
        ));
    }

    @Test
    public void targetBackgroundWidthAlignsRightEdgeWithAndWithoutSideButton() {
        final float density = 3.0f;
        final int phoneWidth = 1080; // 360dp

        // Without side button: 9dp = 27px right margin -> 1053px
        int noSideBtnBg = WidePostPolicyHelper.computeTargetBackgroundWidth(phoneWidth, 0, false, false, density);
        assertEquals(1053, noSideBtnBg);

        // With side share button: 49dp = 147px right margin -> 933px
        int withSideBtnBg = WidePostPolicyHelper.computeTargetBackgroundWidth(phoneWidth, 0, true, false, density);
        assertEquals(933, withSideBtnBg);

        // With left avatar / side menu reserve (48dp = 144px): right edge remains 1053px
        int withLeftReserveBg = WidePostPolicyHelper.computeTargetBackgroundWidth(phoneWidth, 144, false, false, density);
        assertEquals(909, withLeftReserveBg);
        assertEquals(1053, 144 + withLeftReserveBg);

        // mediaBackground drawable starts at +9dp (=27px), so backgroundWidth is 27px smaller to end at 1053px
        int mediaBg = WidePostPolicyHelper.computeTargetBackgroundWidth(phoneWidth, 0, false, true, density);
        assertEquals(1026, mediaBg);
        assertEquals(1053, 27 + mediaBg);
    }

    @Test
    public void computeMaxTextWidthMatchesTargetBubbleInPortraitAndLandscape() {
        final float density = 3.0f;
        final int extraTextX = 6; // 2dp when bubbleRadius >= 15

        // Portrait 1080px without side button
        int portraitMaxText = WidePostPolicyHelper.computeMaxTextWidth(1080, 0, false, extraTextX, density);
        int portraitTargetBg = WidePostPolicyHelper.computeTargetBackgroundWidth(1080, 0, false, false, density);
        assertEquals(portraitTargetBg, portraitMaxText + WidePostPolicyHelper.dp(31, density) + extraTextX * 2);

        // Landscape 2400px with side button: expands across landscape pane without portrait cap
        int landscapeMaxText = WidePostPolicyHelper.computeMaxTextWidth(2400, 0, true, 0, density);
        int landscapeTargetBg = WidePostPolicyHelper.computeTargetBackgroundWidth(2400, 0, true, false, density);
        assertEquals(landscapeTargetBg, landscapeMaxText + WidePostPolicyHelper.dp(31, density));
        assertTrue(landscapeMaxText > portraitMaxText);
    }

    @Test
    public void computeMediaAndAlbumSpansRespectMarginsAndBounds() {
        final float density = 3.0f;

        // Single media inner width keeps 17dp inset (4dp inner border + 13dp left offset)
        int mediaWidth = WidePostPolicyHelper.computeMaxMediaWidth(1080, 0, false, density);
        assertEquals(1053 - 51, mediaWidth);

        // Album span fills almost all 1000 units when share button is hidden
        int spanNoShare = WidePostPolicyHelper.computeAlbumMaxSpan(1080, false, false, density);
        assertEquals(975, spanNoShare);

        // Album span leaves space for right share button when visible
        int spanWithShare = WidePostPolicyHelper.computeAlbumMaxSpan(1080, true, false, density);
        assertEquals(864, spanWithShare);

        // Avatar offset shrinks span while staying clamped within [MIN_ALBUM_SPAN, MAX_ALBUM_SPAN]
        int spanWithAvatar = WidePostPolicyHelper.computeAlbumMaxSpan(1080, true, true, density);
        assertEquals(864 - WidePostPolicyHelper.ALBUM_AVATAR_UNITS, spanWithAvatar);

        int clampedLow = WidePostPolicyHelper.computeAlbumMaxSpan(200, true, true, density);
        assertEquals(WidePostPolicyHelper.MIN_ALBUM_SPAN, clampedLow);
    }
}
