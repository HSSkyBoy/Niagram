package top.nkbe.niagram.helpers;

import org.junit.Assert;
import org.junit.Test;

public class GlassConfigHelperTest {

    @Test
    public void testClampAlpha() {
        Assert.assertEquals(0.20f, GlassConfigHelper.clampAlpha(-10), 0.0001f);
        Assert.assertEquals(0.20f, GlassConfigHelper.clampAlpha(0), 0.0001f);
        Assert.assertEquals(0.75f, GlassConfigHelper.clampAlpha(75), 0.0001f);
        Assert.assertEquals(1.0f, GlassConfigHelper.clampAlpha(120), 0.0001f);
    }

    @Test
    public void testMenuBlurDownscale() {
        Assert.assertEquals(0, GlassConfigHelper.menuBlurDownscaleFor(0));
        Assert.assertEquals(2, GlassConfigHelper.menuBlurDownscaleFor(1));
        Assert.assertEquals(15, GlassConfigHelper.menuBlurDownscaleFor(50));
        Assert.assertEquals(30, GlassConfigHelper.menuBlurDownscaleFor(100));
    }

    @Test
    public void testRimScale() {
        Assert.assertEquals(0f, GlassConfigHelper.rimStrengthScaleFor(-5), 0.0001f);
        Assert.assertEquals(1.0f, GlassConfigHelper.rimStrengthScaleFor(100), 0.0001f);
        Assert.assertEquals(2.0f, GlassConfigHelper.rimStrengthScaleFor(250), 0.0001f);

        Assert.assertEquals(0, GlassConfigHelper.scaleRimColor(0x40FFFFFF, 0f));
        Assert.assertEquals(0x40FFFFFF, GlassConfigHelper.scaleRimColor(0x40FFFFFF, 1.0f));
        Assert.assertEquals(0x80FFFFFF, GlassConfigHelper.scaleRimColor(0x40FFFFFF, 2.0f));
        Assert.assertEquals(0xFFFFFFFF, GlassConfigHelper.scaleRimColor(0xB0FFFFFF, 2.0f));

        Assert.assertEquals(0f, GlassConfigHelper.scaleRimWidth(2f, 0f), 0.0001f);
        Assert.assertEquals(2f, GlassConfigHelper.scaleRimWidth(2f, 1.0f), 0.0001f);
        Assert.assertEquals(3f, GlassConfigHelper.scaleRimWidth(2f, 2.0f), 0.0001f);
    }

    @Test
    public void testRefractScales() {
        Assert.assertEquals(0f, GlassConfigHelper.refractIntensityScaleFor(0), 0.0001f);
        Assert.assertEquals(1.0f, GlassConfigHelper.refractIntensityScaleFor(100), 0.0001f);
        Assert.assertEquals(2.0f, GlassConfigHelper.refractIntensityScaleFor(200), 0.0001f);

        Assert.assertEquals(1.0f, GlassConfigHelper.refractThicknessScaleFor(100), 0.0001f);
        Assert.assertEquals(1.4f, GlassConfigHelper.refractThicknessScaleFor(200), 0.0001f);

        Assert.assertEquals(0f, GlassConfigHelper.refractIndexOffsetFor(100), 0.0001f);
        Assert.assertEquals(0.15f, GlassConfigHelper.refractIndexOffsetFor(200), 0.0001f);
    }

    @Test
    public void testShouldBlurChatBehindMenu() {
        Assert.assertTrue(GlassConfigHelper.shouldBlurChatBehindMenu(true, true, true, 15));
        Assert.assertFalse(GlassConfigHelper.shouldBlurChatBehindMenu(false, true, true, 15));
        Assert.assertFalse(GlassConfigHelper.shouldBlurChatBehindMenu(true, false, true, 15));
        Assert.assertFalse(GlassConfigHelper.shouldBlurChatBehindMenu(true, true, false, 15));
        Assert.assertFalse(GlassConfigHelper.shouldBlurChatBehindMenu(true, true, true, 0));
    }
}
