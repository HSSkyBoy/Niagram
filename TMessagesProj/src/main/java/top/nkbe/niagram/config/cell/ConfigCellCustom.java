package top.nkbe.niagram.config.cell;

import androidx.recyclerview.widget.RecyclerView;

public class ConfigCellCustom extends AbstractConfigCell implements WithKey {
    public static final int CUSTOM_ITEM_StickerSize = 998;
    public static final int CUSTOM_ITEM_CharBlurAlpha = 997;
    public static final int CUSTOM_ITEM_EmojiSet = 996;
    public static final int CUSTOM_ITEM_Temperature = 995;
    public static final int CUSTOM_ITEM_LiquidGlassAngle = 994;
    public static final int CUSTOM_ITEM_LiquidGlassIntensity = 993;
    public static final int CUSTOM_ITEM_InputAnimationStrength = 992;
    public static final int CUSTOM_ITEM_InputBarPreview = 988;
    public static final int CUSTOM_ITEM_MainTabsSwitches = 987;
    public static final int CUSTOM_ITEM_MainTabsButtonWidth = 986;
    public static final int CUSTOM_ITEM_MainTabsReset = 985;

    public final int type;
    public boolean enabled;
    private final String key;

    public ConfigCellCustom(String key, int type, boolean enabled) {
        this.key = key;
        this.type = type;
        this.enabled = enabled;
    }

    public int getType() {
        return type;
    }

    public String getKey() {
        return this.key;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void onBindViewHolder(RecyclerView.ViewHolder holder) {
        // Not Used
    }
}
