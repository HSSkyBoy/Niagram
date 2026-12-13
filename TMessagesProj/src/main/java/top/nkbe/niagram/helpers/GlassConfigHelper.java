package top.nkbe.niagram.helpers;

import org.telegram.messenger.LiteMode;
import org.telegram.utils.glass.GlassEngine;

import top.nkbe.niagram.config.NyaConfig;

/**
 * Centralizes Liquid Glass & frosted menu parameter math, clamping, and resets.
 */
public final class GlassConfigHelper {
    public static final int DEFAULT_GLASS_OPACITY = 75;
    public static final int DEFAULT_MAIN_TABS_OPACITY = 75;
    public static final int DEFAULT_MENU_OPACITY = 78;
    public static final int DEFAULT_MENU_BLUR = 50;
    public static final int DEFAULT_RIM_STRENGTH = 100;
    public static final int DEFAULT_REFRACT_STRENGTH = 100;
    public static final int DEFAULT_REFRACT_ANGLE = 0;
    public static final boolean DEFAULT_MENU_BLUR_CHAT_BG = false;
    public static final boolean DEFAULT_MENU_SLIDE_SELECT = true;

    private GlassConfigHelper() {
    }

    public static float clampAlpha(int percent) {
        return Math.max(0.20f, Math.min(1.0f, percent / 100f));
    }

    public static float getGlassAlpha() {
        return clampAlpha(NyaConfig.INSTANCE.getGlassOpacity().Int());
    }

    public static float getMainTabsAlpha() {
        return clampAlpha(NyaConfig.INSTANCE.getGlassMainTabsOpacity().Int());
    }

    public static float getMenuAlpha() {
        return clampAlpha(NyaConfig.INSTANCE.getGlassMenuOpacity().Int());
    }

    /**
     * Maps menu blur slider (0..100) to {@code AndroidUtilities.makeGlobalBlurBitmap} factor (2..30),
     * matching upstream default 15 at 50% and returning 0 when blur is turned off.
     */
    public static int menuBlurDownscaleFor(int percent) {
        if (percent <= 0) {
            return 0;
        }
        return Math.max(2, Math.min(30, Math.round(percent * 0.30f)));
    }

    public static int getMenuBlurDownscale() {
        return menuBlurDownscaleFor(NyaConfig.INSTANCE.getGlassMenuBlur().Int());
    }

    public static float rimStrengthScaleFor(int percent) {
        return Math.max(0f, Math.min(2.0f, percent / 100f));
    }

    public static float getRimStrengthScale() {
        return rimStrengthScaleFor(NyaConfig.INSTANCE.getGlassRimStrength().Int());
    }

    public static int scaleRimColor(int color, float scale) {
        if (color == 0 || scale <= 0f) {
            return 0;
        }
        int alpha = (color >>> 24) & 0xFF;
        if (alpha == 0) {
            return 0;
        }
        int scaledAlpha = Math.max(0, Math.min(255, Math.round(alpha * scale)));
        return (scaledAlpha << 24) | (color & 0x00FFFFFF);
    }

    public static float scaleRimWidth(float width, float scale) {
        if (width <= 0f || scale <= 0f) {
            return 0f;
        }
        float factor = Math.max(0.25f, Math.min(1.8f, 0.5f + 0.5f * scale));
        return width * factor;
    }

    public static float refractIntensityScaleFor(int percent) {
        return Math.max(0f, Math.min(2.0f, percent / 100f));
    }

    public static float getRefractIntensityScale() {
        return refractIntensityScaleFor(NyaConfig.INSTANCE.getGlassRefractStrength().Int());
    }

    public static float refractThicknessScaleFor(int percent) {
        return 0.6f + 0.4f * refractIntensityScaleFor(percent);
    }

    public static float getRefractThicknessScale() {
        return refractThicknessScaleFor(NyaConfig.INSTANCE.getGlassRefractStrength().Int());
    }

    public static float refractIndexOffsetFor(int percent) {
        return (refractIntensityScaleFor(percent) - 1f) * 0.15f;
    }

    public static float getRefractIndexOffset() {
        return refractIndexOffsetFor(NyaConfig.INSTANCE.getGlassRefractStrength().Int());
    }

    public static float getRefractAngleRadians() {
        return (float) Math.toRadians(NyaConfig.INSTANCE.getGlassRefractAngle().Int());
    }

    public static boolean shouldBlurChatBehindMenu(
            boolean prefEnabled,
            boolean blurSupported,
            boolean blurFlagEnabled,
            int blurDownscale) {
        return prefEnabled && blurSupported && blurFlagEnabled && blurDownscale > 0;
    }

    public static boolean isMenuBlurChatBgEnabled() {
        return shouldBlurChatBehindMenu(
                NyaConfig.INSTANCE.getGlassMenuBlurChatBg().Bool(),
                LiteMode.isBlurSupported(),
                LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR),
                getMenuBlurDownscale());
    }

    public static boolean isMenuSlideSelectEnabled() {
        return NyaConfig.INSTANCE.getGlassMenuSlideSelect().Bool();
    }

    public static void resetDefaults() {
        NyaConfig.INSTANCE.getGlassOpacity().setConfigInt(DEFAULT_GLASS_OPACITY);
        NyaConfig.INSTANCE.getGlassMainTabsOpacity().setConfigInt(DEFAULT_MAIN_TABS_OPACITY);
        NyaConfig.INSTANCE.getGlassMenuOpacity().setConfigInt(DEFAULT_MENU_OPACITY);
        NyaConfig.INSTANCE.getGlassMenuBlur().setConfigInt(DEFAULT_MENU_BLUR);
        NyaConfig.INSTANCE.getGlassRimStrength().setConfigInt(DEFAULT_RIM_STRENGTH);
        NyaConfig.INSTANCE.getGlassRefractStrength().setConfigInt(DEFAULT_REFRACT_STRENGTH);
        NyaConfig.INSTANCE.getGlassRefractAngle().setConfigInt(DEFAULT_REFRACT_ANGLE);
        NyaConfig.INSTANCE.getGlassMenuBlurChatBg().setConfigBool(DEFAULT_MENU_BLUR_CHAT_BG);
        NyaConfig.INSTANCE.getGlassMenuSlideSelect().setConfigBool(DEFAULT_MENU_SLIDE_SELECT);
        NyaConfig.INSTANCE.getStrokeOnViews().setConfigBool(true);
        NyaConfig.INSTANCE.getMainTabsLiquidGlass().setConfigBool(true);
        GlassEngine.notifyGlassParamsChanged();
    }
}
