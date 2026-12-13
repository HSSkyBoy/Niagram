package top.nkbe.niagram.helpers;

import org.junit.Assert;
import org.junit.Test;

public class PopupSlideSelectHelperTest {

    @Test
    public void testShouldStartImmediateSlide_nonScrollableRequiresVerticalSlop() {
        Assert.assertFalse(PopupSlideSelectHelper.shouldStartImmediateSlide(false, 0f, 5f, 8f));
        Assert.assertFalse(PopupSlideSelectHelper.shouldStartImmediateSlide(false, 20f, 12f, 8f));
        Assert.assertTrue(PopupSlideSelectHelper.shouldStartImmediateSlide(false, 4f, 15f, 8f));
        Assert.assertTrue(PopupSlideSelectHelper.shouldStartImmediateSlide(false, -3f, -12f, 8f));
    }

    @Test
    public void testShouldStartImmediateSlide_scrollableAlwaysDefersToHold() {
        Assert.assertFalse(PopupSlideSelectHelper.shouldStartImmediateSlide(true, 0f, 40f, 8f));
        Assert.assertFalse(PopupSlideSelectHelper.shouldStartImmediateSlide(true, 0f, -40f, 8f));
    }

    @Test
    public void testShouldCancelPendingHold() {
        Assert.assertFalse(PopupSlideSelectHelper.shouldCancelPendingHold(3f, 4f, 8f));
        Assert.assertFalse(PopupSlideSelectHelper.shouldCancelPendingHold(0f, 8f, 8f));
        Assert.assertTrue(PopupSlideSelectHelper.shouldCancelPendingHold(6f, 6f, 8f));
        Assert.assertTrue(PopupSlideSelectHelper.shouldCancelPendingHold(0f, -9f, 8f));
    }
}
