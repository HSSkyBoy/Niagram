package top.nkbe.niagram.settings;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.TextPaint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.EdgeToEdgeSupportMode;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BlurredRecyclerView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SeekBarView;
import org.telegram.ui.Components.SizeNotifierFrameLayout;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.utils.glass.GlassEngine;
import org.telegram.utils.glass.source.GlassSourceBitmap;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourceWrapped;

import java.util.Locale;

import top.nkbe.niagram.config.ConfigItem;
import top.nkbe.niagram.config.NyaConfig;
import top.nkbe.niagram.helpers.GlassConfigHelper;

public class NekoGlassSettingsActivity extends BaseFragment {

    private static final int VIEW_TYPE_PREVIEW = 0;
    private static final int VIEW_TYPE_HEADER = 1;
    private static final int VIEW_TYPE_CHECK = 2;
    private static final int VIEW_TYPE_SLIDER = 3;
    private static final int VIEW_TYPE_TEXT = 4;
    private static final int VIEW_TYPE_INFO = 5;
    private static final int VIEW_TYPE_DIVIDER = 6;

    private static final int SLIDER_GLASS_OPACITY = 0;
    private static final int SLIDER_MAIN_TABS_OPACITY = 1;
    private static final int SLIDER_MENU_OPACITY = 2;
    private static final int SLIDER_MENU_BLUR = 3;
    private static final int SLIDER_RIM_STRENGTH = 4;
    private static final int SLIDER_REFRACT_STRENGTH = 5;
    private static final int SLIDER_REFRACT_ANGLE = 6;

    private BlurredRecyclerView listView;
    private ListAdapter listAdapter;
    private GlassPreviewCell previewCell;

    private int rowCount;
    private int previewRow = -1;
    private int infoUnsupportedRow = -1;
    private int dividerPreviewRow = -1;

    private int headerMasterRow = -1;
    private int chatBlurRow = -1;
    private int liquidGlassRow = -1;
    private int mainTabsLiquidGlassRow = -1;
    private int strokeOnViewsRow = -1;
    private int menuBlurChatBgRow = -1;
    private int menuSlideSelectRow = -1;
    private int infoApi31Row = -1;
    private int dividerMasterRow = -1;

    private int headerTuningRow = -1;
    private int glassOpacityRow = -1;
    private int mainTabsOpacityRow = -1;
    private int menuOpacityRow = -1;
    private int menuBlurRow = -1;
    private int rimStrengthRow = -1;
    private int refractStrengthRow = -1;
    private int refractAngleRow = -1;
    private int dividerTuningRow = -1;

    private int resetRow = -1;
    private int dividerResetRow = -1;

    @Override
    public ActionBar createActionBar(Context context) {
        ActionBar bar = super.createActionBar(context);
        bar.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        bar.setItemsColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText), false);
        bar.setTitleColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        bar.setCastShadows(false);
        return bar;
    }

    @Override
    public boolean isLightStatusBar() {
        return ColorUtils.calculateLuminance(getThemedColor(Theme.key_windowBackgroundWhite)) > 0.7;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public EdgeToEdgeSupportMode getEdgeToEdgeSupportMode() {
        return EdgeToEdgeSupportMode.VERTICAL;
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        if (listView != null) {
            listView.setPadding(0, 0, 0, bottom);
            listView.setClipToPadding(false);
        }
    }

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        updateRows();
        return true;
    }

    private void updateRows() {
        rowCount = 0;
        previewRow = rowCount++;

        final boolean blurSupported = LiteMode.isBlurSupported();
        final boolean liquidSupported = Build.VERSION.SDK_INT >= 33;

        if (!blurSupported) {
            infoUnsupportedRow = rowCount++;
            dividerPreviewRow = -1;
            headerMasterRow = -1;
            chatBlurRow = -1;
            liquidGlassRow = -1;
            mainTabsLiquidGlassRow = -1;
            strokeOnViewsRow = -1;
            menuBlurChatBgRow = -1;
            menuSlideSelectRow = rowCount++;
            infoApi31Row = -1;
            dividerMasterRow = -1;
            headerTuningRow = -1;
            glassOpacityRow = -1;
            mainTabsOpacityRow = -1;
            menuOpacityRow = -1;
            menuBlurRow = -1;
            rimStrengthRow = -1;
            refractStrengthRow = -1;
            refractAngleRow = -1;
            dividerTuningRow = -1;
            resetRow = -1;
            dividerResetRow = -1;
            return;
        }

        infoUnsupportedRow = -1;
        dividerPreviewRow = rowCount++;

        headerMasterRow = rowCount++;
        chatBlurRow = rowCount++;
        liquidGlassRow = rowCount++;
        mainTabsLiquidGlassRow = liquidSupported ? rowCount++ : -1;
        strokeOnViewsRow = rowCount++;
        menuBlurChatBgRow = rowCount++;
        menuSlideSelectRow = rowCount++;
        infoApi31Row = !liquidSupported ? rowCount++ : -1;
        dividerMasterRow = rowCount++;

        headerTuningRow = rowCount++;
        glassOpacityRow = rowCount++;
        mainTabsOpacityRow = rowCount++;
        menuOpacityRow = rowCount++;
        menuBlurRow = rowCount++;
        rimStrengthRow = rowCount++;
        refractStrengthRow = liquidSupported ? rowCount++ : -1;
        refractAngleRow = liquidSupported ? rowCount++ : -1;
        dividerTuningRow = rowCount++;

        resetRow = rowCount++;
        dividerResetRow = rowCount++;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(getString(R.string.GlassSettings));
        if (AndroidUtilities.isTablet()) {
            actionBar.setOccupyStatusBar(false);
        }
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        SizeNotifierFrameLayout frameLayout = new SizeNotifierFrameLayout(context);
        frameLayout.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        fragmentView = frameLayout;

        listView = new BlurredRecyclerView(context);
        listView.additionalClipBottom = dp(200);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setVerticalScrollBarEnabled(false);
        listView.setSections(dp(16), dp(24), true);
        listView.setItemAnimator(new DefaultItemAnimator());
        listAdapter = new ListAdapter(context);
        listView.setAdapter(listAdapter);
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        actionBar.setAdaptiveBackground(listView);

        listView.setOnItemClickListener((view, position) -> {
            if (position == chatBlurRow) {
                LiteMode.toggleFlag(LiteMode.FLAG_CHAT_BLUR);
                LiteMode.savePreference();
                GlassEngine.notifyGlassParamsChanged();
                if (view instanceof TextCheckCell cell) {
                    cell.setChecked(LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR));
                }
                refreshPreview();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
            } else if (position == liquidGlassRow) {
                if (Build.VERSION.SDK_INT < 33) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.GlassLiquidRequiresAndroid13)).show();
                    return;
                }
                LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS);
                LiteMode.savePreference();
                GlassEngine.notifyGlassParamsChanged();
                if (view instanceof TextCheckCell cell) {
                    cell.setChecked(LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS));
                }
                refreshPreview();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
            } else if (position == mainTabsLiquidGlassRow) {
                boolean next = !NyaConfig.INSTANCE.getMainTabsLiquidGlass().Bool();
                NyaConfig.INSTANCE.getMainTabsLiquidGlass().setConfigBool(next);
                GlassEngine.notifyGlassParamsChanged();
                if (view instanceof TextCheckCell cell) {
                    cell.setChecked(next);
                }
                refreshPreview();
                if (parentLayout != null) {
                    parentLayout.rebuildFragments(0);
                }
            } else if (position == strokeOnViewsRow) {
                boolean next = !NyaConfig.INSTANCE.getStrokeOnViews().Bool();
                NyaConfig.INSTANCE.getStrokeOnViews().setConfigBool(next);
                GlassEngine.notifyGlassParamsChanged();
                if (view instanceof TextCheckCell cell) {
                    cell.setChecked(next);
                }
                refreshPreview();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
            } else if (position == menuBlurChatBgRow) {
                boolean next = !NyaConfig.INSTANCE.getGlassMenuBlurChatBg().Bool();
                NyaConfig.INSTANCE.getGlassMenuBlurChatBg().setConfigBool(next);
                if (view instanceof TextCheckCell cell) {
                    cell.setChecked(next);
                }
                refreshPreview();
            } else if (position == menuSlideSelectRow) {
                boolean next = !NyaConfig.INSTANCE.getGlassMenuSlideSelect().Bool();
                NyaConfig.INSTANCE.getGlassMenuSlideSelect().setConfigBool(next);
                if (view instanceof TextCheckCell cell) {
                    cell.setChecked(next);
                }
            } else if (position == resetRow) {
                new AlertDialog.Builder(context, getResourceProvider())
                    .setTitle(getString(R.string.GlassResetDefaults))
                    .setMessage(getString(R.string.GlassResetConfirm))
                    .setPositiveButton(getString(R.string.Reset), (d, w) -> {
                        GlassConfigHelper.resetDefaults();
                        refreshAllRowsAndPreview();
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                        if (parentLayout != null) {
                            parentLayout.rebuildFragments(0);
                        }
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, getString(R.string.GlassResetDone)).show();
                    })
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .makeRed(AlertDialog.BUTTON_POSITIVE)
                    .show();
            }
        });

        return fragmentView;
    }

    private void refreshPreview() {
        if (previewCell != null) {
            previewCell.refreshGlass();
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private void refreshAllRowsAndPreview() {
        refreshPreview();
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
    }

    @Override
    public int getNavigationBarColor() {
        return getThemedColor(Theme.key_windowBackgroundGray);
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context mContext;

        ListAdapter(Context context) {
            mContext = context;
        }

        @Override
        public int getItemCount() {
            return rowCount;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == previewRow) return VIEW_TYPE_PREVIEW;
            if (position == headerMasterRow || position == headerTuningRow) return VIEW_TYPE_HEADER;
            if (position == chatBlurRow || position == liquidGlassRow || position == mainTabsLiquidGlassRow
                    || position == strokeOnViewsRow || position == menuBlurChatBgRow || position == menuSlideSelectRow) return VIEW_TYPE_CHECK;
            if (position == glassOpacityRow || position == mainTabsOpacityRow || position == menuOpacityRow
                    || position == menuBlurRow || position == rimStrengthRow || position == refractStrengthRow || position == refractAngleRow) {
                return VIEW_TYPE_SLIDER;
            }
            if (position == resetRow) return VIEW_TYPE_TEXT;
            if (position == infoUnsupportedRow || position == infoApi31Row) return VIEW_TYPE_INFO;
            return VIEW_TYPE_DIVIDER;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int type = holder.getItemViewType();
            return type == VIEW_TYPE_CHECK || type == VIEW_TYPE_TEXT;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case VIEW_TYPE_PREVIEW:
                    previewCell = new GlassPreviewCell(mContext);
                    view = previewCell;
                    break;
                case VIEW_TYPE_HEADER:
                    view = new HeaderCell(mContext, getResourceProvider());
                    break;
                case VIEW_TYPE_CHECK:
                    view = new TextCheckCell(mContext, getResourceProvider());
                    break;
                case VIEW_TYPE_SLIDER:
                    view = new GlassSliderCell(mContext);
                    break;
                case VIEW_TYPE_TEXT:
                    view = new TextSettingsCell(mContext, getResourceProvider());
                    break;
                case VIEW_TYPE_INFO:
                    view = new TextInfoPrivacyCell(mContext, getResourceProvider());
                    break;
                case VIEW_TYPE_DIVIDER:
                default:
                    view = new ShadowSectionCell(mContext, getResourceProvider());
                    break;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case VIEW_TYPE_PREVIEW:
                    ((GlassPreviewCell) holder.itemView).refreshGlass();
                    break;
                case VIEW_TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    if (position == headerMasterRow) {
                        cell.setText(getString(R.string.GlassCategoryEffects));
                    } else if (position == headerTuningRow) {
                        cell.setText(getString(R.string.GlassCategoryParameters));
                    }
                    break;
                }
                case VIEW_TYPE_CHECK: {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    if (position == chatBlurRow) {
                        cell.setTextAndCheck(getString(R.string.LiteOptionsBlur2), LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR), true);
                        cell.setEnabled(true, null);
                    } else if (position == liquidGlassRow) {
                        boolean supported = Build.VERSION.SDK_INT >= 33;
                        cell.setTextAndCheck(getString(R.string.LiteOptionsLiquidGlass), supported && LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS), mainTabsLiquidGlassRow != -1 || strokeOnViewsRow != -1);
                        cell.setEnabled(supported, null);
                    } else if (position == mainTabsLiquidGlassRow) {
                        cell.setTextAndCheck(getString(R.string.MainTabsLiquidGlass), NyaConfig.INSTANCE.getMainTabsLiquidGlass().Bool(), strokeOnViewsRow != -1);
                        cell.setEnabled(true, null);
                    } else if (position == strokeOnViewsRow) {
                        cell.setTextAndCheck(getString(R.string.StrokeOnViews), NyaConfig.INSTANCE.getStrokeOnViews().Bool(), true);
                        cell.setEnabled(true, null);
                    } else if (position == menuBlurChatBgRow) {
                        cell.setTextAndValueAndCheck(getString(R.string.GlassMenuBlurChatBg), getString(R.string.GlassMenuBlurChatBgInfo), NyaConfig.INSTANCE.getGlassMenuBlurChatBg().Bool(), true, true);
                        cell.setEnabled(true, null);
                    } else if (position == menuSlideSelectRow) {
                        cell.setTextAndValueAndCheck(getString(R.string.GlassMenuSlideSelect), getString(R.string.GlassMenuSlideSelectInfo), NyaConfig.INSTANCE.getGlassMenuSlideSelect().Bool(), true, false);
                        cell.setEnabled(true, null);
                    }
                    break;
                }
                case VIEW_TYPE_SLIDER: {
                    GlassSliderCell cell = (GlassSliderCell) holder.itemView;
                    if (position == glassOpacityRow) {
                        cell.bind(SLIDER_GLASS_OPACITY, true);
                    } else if (position == mainTabsOpacityRow) {
                        cell.bind(SLIDER_MAIN_TABS_OPACITY, true);
                    } else if (position == menuOpacityRow) {
                        cell.bind(SLIDER_MENU_OPACITY, true);
                    } else if (position == menuBlurRow) {
                        cell.bind(SLIDER_MENU_BLUR, true);
                    } else if (position == rimStrengthRow) {
                        cell.bind(SLIDER_RIM_STRENGTH, refractStrengthRow != -1);
                    } else if (position == refractStrengthRow) {
                        cell.bind(SLIDER_REFRACT_STRENGTH, refractAngleRow != -1);
                    } else if (position == refractAngleRow) {
                        cell.bind(SLIDER_REFRACT_ANGLE, false);
                    }
                    break;
                }
                case VIEW_TYPE_TEXT: {
                    TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                    if (position == resetRow) {
                        cell.setText(getString(R.string.GlassResetDefaults), false);
                        cell.setTextColor(getThemedColor(Theme.key_text_RedRegular));
                    }
                    break;
                }
                case VIEW_TYPE_INFO: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    if (position == infoUnsupportedRow) {
                        cell.setText(getString(R.string.GlassRequiresAndroid12));
                    } else if (position == infoApi31Row) {
                        cell.setText(getString(R.string.GlassLiquidRequiresAndroid13));
                    }
                    break;
                }
                default:
                    break;
            }
        }
    }

    private class GlassSliderCell extends FrameLayout {
        private final SeekBarView seekBar;
        private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint valuePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dividerPaint = new Paint();

        private int sliderType = -1;
        private boolean needDivider;

        GlassSliderCell(Context context) {
            super(context);
            setWillNotDraw(false);
            titlePaint.setTextSize(dp(15));
            valuePaint.setTextSize(dp(14));
            valuePaint.setTextAlign(Paint.Align.RIGHT);

            seekBar = new SeekBarView(context);
            seekBar.setReportChanges(true);
            seekBar.setDelegate(new SeekBarView.SeekBarViewDelegate() {
                @Override
                public void onSeekBarDrag(boolean stop, float progress) {
                    applyProgress(progress);
                    invalidate();
                    refreshPreview();
                    if (stop) {
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                    }
                }

                @Override
                public void onSeekBarPressed(boolean pressed) {
                }
            });
            addView(seekBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 38, Gravity.LEFT | Gravity.TOP, 8, 28, 8, 4));
        }

        void bind(int type, boolean divider) {
            this.sliderType = type;
            this.needDivider = divider;
            if (!seekBar.isDragging()) {
                seekBar.setProgress(readProgress());
            }
            invalidate();
        }

        private ConfigItem getConfigItem() {
            switch (sliderType) {
                case SLIDER_GLASS_OPACITY: return NyaConfig.INSTANCE.getGlassOpacity();
                case SLIDER_MAIN_TABS_OPACITY: return NyaConfig.INSTANCE.getGlassMainTabsOpacity();
                case SLIDER_MENU_OPACITY: return NyaConfig.INSTANCE.getGlassMenuOpacity();
                case SLIDER_MENU_BLUR: return NyaConfig.INSTANCE.getGlassMenuBlur();
                case SLIDER_RIM_STRENGTH: return NyaConfig.INSTANCE.getGlassRimStrength();
                case SLIDER_REFRACT_STRENGTH: return NyaConfig.INSTANCE.getGlassRefractStrength();
                case SLIDER_REFRACT_ANGLE: return NyaConfig.INSTANCE.getGlassRefractAngle();
                default: return null;
            }
        }

        private int getMin() {
            switch (sliderType) {
                case SLIDER_GLASS_OPACITY:
                case SLIDER_MAIN_TABS_OPACITY:
                case SLIDER_MENU_OPACITY:
                    return 20;
                default:
                    return 0;
            }
        }

        private int getMax() {
            switch (sliderType) {
                case SLIDER_GLASS_OPACITY:
                case SLIDER_MAIN_TABS_OPACITY:
                case SLIDER_MENU_OPACITY:
                case SLIDER_MENU_BLUR:
                    return 100;
                case SLIDER_RIM_STRENGTH:
                case SLIDER_REFRACT_STRENGTH:
                    return 200;
                case SLIDER_REFRACT_ANGLE:
                    return 360;
                default:
                    return 100;
            }
        }

        private float readProgress() {
            ConfigItem item = getConfigItem();
            if (item == null) return 0f;
            int min = getMin();
            int max = getMax();
            int clamped = Math.max(min, Math.min(max, item.Int()));
            return (clamped - min) / (float) (max - min);
        }

        private void applyProgress(float progress) {
            ConfigItem item = getConfigItem();
            if (item == null) return;
            int min = getMin();
            int max = getMax();
            int value = Math.round(min + Math.max(0f, Math.min(1f, progress)) * (max - min));
            item.setConfigInt(value);
            GlassEngine.notifyGlassParamsChanged();
        }

        private String getTitleText() {
            switch (sliderType) {
                case SLIDER_GLASS_OPACITY: return getString(R.string.GlassOpacity);
                case SLIDER_MAIN_TABS_OPACITY: return getString(R.string.GlassMainTabsOpacity);
                case SLIDER_MENU_OPACITY: return getString(R.string.GlassMenuOpacity);
                case SLIDER_MENU_BLUR: return getString(R.string.GlassMenuBlur);
                case SLIDER_RIM_STRENGTH: return getString(R.string.GlassRimStrength);
                case SLIDER_REFRACT_STRENGTH: return getString(R.string.GlassRefractStrength);
                case SLIDER_REFRACT_ANGLE: return getString(R.string.GlassRefractAngle);
                default: return "";
            }
        }

        private String getValueText() {
            ConfigItem item = getConfigItem();
            int val = item != null ? item.Int() : 0;
            if (sliderType == SLIDER_REFRACT_ANGLE) {
                return String.format(Locale.US, "%d°", val);
            }
            return String.format(Locale.US, "%d%%", val);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(72), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);
            titlePaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            valuePaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteValueText));
            canvas.drawText(getTitleText(), dp(21), dp(24), titlePaint);
            canvas.drawText(getValueText(), getMeasuredWidth() - dp(21), dp(24), valuePaint);
            if (needDivider) {
                dividerPaint.setColor(getThemedColor(Theme.key_divider));
                canvas.drawLine(dp(21), getMeasuredHeight() - 1, getMeasuredWidth(), getMeasuredHeight() - 1, dividerPaint);
            }
        }
    }

    private class GlassPreviewCell extends FrameLayout {
        private final GlassSourceBitmap glassBitmapSource = new GlassSourceBitmap();
        private final GlassSourceBitmap menuBitmapSource = new GlassSourceBitmap();
        private final GlassSourceWrapped glassWrapped = new GlassSourceWrapped();
        private final GlassSourceWrapped menuWrapped = new GlassSourceWrapped();

        private final BlurredBackgroundDrawableViewFactory glassFactory;
        private final BlurredBackgroundDrawableViewFactory menuFactory;

        private final BlurredBackgroundProvider capsuleProvider;
        private final BlurredBackgroundProvider menuProvider;
        private final BlurredBackgroundProvider tabsProvider;

        private BlurredBackgroundDrawable capsuleDrawable;
        private BlurredBackgroundDrawable menuDrawable;
        private BlurredBackgroundDrawable tabsDrawable;

        private Bitmap sceneBitmap;
        private Bitmap blurredGlassBitmap;
        private Bitmap blurredMenuBitmap;
        private int lastMenuBlurDownscale = -1;
        private int lastMeasuredWidth;
        private int lastMeasuredHeight;
        private Drawable lastWallpaper;
        private boolean lastDark;

        private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint subTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF tmpRect = new RectF();

        GlassPreviewCell(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipChildren(false);

            glassFactory = new BlurredBackgroundDrawableViewFactory(glassWrapped);
            menuFactory = new BlurredBackgroundDrawableViewFactory(menuWrapped);

            capsuleProvider = BlurredBackgroundProviderImpl.topPanel(getResourceProvider());
            menuProvider = BlurredBackgroundProviderImpl.messageMenuBackground(getResourceProvider());
            tabsProvider = BlurredBackgroundProviderImpl.mainTabs(getResourceProvider());

            textPaint.setTypeface(AndroidUtilities.bold());
            textPaint.setTextSize(dp(14));
            subTextPaint.setTextSize(dp(12));

            rebuildDrawables();
        }

        private void rebuildDrawables() {
            final boolean blurOn = LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR);
            final boolean liquidOn = Build.VERSION.SDK_INT >= 33 && LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS);
            final boolean tabsLiquidOn = liquidOn && NyaConfig.INSTANCE.getMainTabsLiquidGlass().Bool();

            glassFactory.setLiquidGlassEffectAllowed(liquidOn);

            glassWrapped.setSource(blurOn ? glassBitmapSource : new GlassSourceColor());
            menuWrapped.setSource(blurOn ? menuBitmapSource : new GlassSourceColor());

            capsuleDrawable = glassFactory.create(this, capsuleProvider);
            capsuleDrawable.setRadius(dp(20));
            if (liquidOn) {
                capsuleDrawable.setLiquidGlassEffectAllowed();
            }

            menuDrawable = menuFactory.create(this, menuProvider);
            menuDrawable.setRadius(dp(14));

            tabsDrawable = glassFactory.create(this, tabsProvider);
            tabsDrawable.setRadius(dp(22));
            if (tabsLiquidOn) {
                tabsDrawable.setLiquidGlassEffectAllowed();
            }
        }

        void refreshGlass() {
            rebuildDrawables();
            if (getMeasuredWidth() > 0 && getMeasuredHeight() > 0) {
                ensureSceneBitmaps(getMeasuredWidth(), getMeasuredHeight(), false);
            }
            if (capsuleDrawable != null) {
                capsuleDrawable.updateColors();
                capsuleDrawable.invalidateSelf();
            }
            if (menuDrawable != null) {
                menuDrawable.updateColors();
                menuDrawable.invalidateSelf();
            }
            if (tabsDrawable != null) {
                tabsDrawable.updateColors();
                tabsDrawable.invalidateSelf();
            }
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(214), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (w > 0 && h > 0) {
                ensureSceneBitmaps(w, h, true);
            }
        }

        private void ensureSceneBitmaps(int w, int h, boolean forceSceneRebuild) {
            Drawable wallpaper = Theme.getCachedWallpaperNonBlocking();
            boolean isDark = getResourceProvider() != null ? getResourceProvider().isDark() : Theme.isCurrentThemeDark();
            boolean needScene = forceSceneRebuild || sceneBitmap == null || sceneBitmap.isRecycled()
                    || lastMeasuredWidth != w || lastMeasuredHeight != h || lastWallpaper != wallpaper || lastDark != isDark;

            if (needScene) {
                lastMeasuredWidth = w;
                lastMeasuredHeight = h;
                lastWallpaper = wallpaper;
                lastDark = isDark;

                int scale = 4;
                int bw = Math.max(1, w / scale);
                int bh = Math.max(1, h / scale);
                if (sceneBitmap != null && !sceneBitmap.isRecycled()) {
                    sceneBitmap.recycle();
                }
                sceneBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(sceneBitmap);
                c.scale(1f / scale, 1f / scale);
                drawSceneBackground(c, w, h, wallpaper, isDark);

                if (blurredGlassBitmap != null && !blurredGlassBitmap.isRecycled()) {
                    blurredGlassBitmap.recycle();
                }
                blurredGlassBitmap = sceneBitmap.copy(Bitmap.Config.ARGB_8888, true);
                Utilities.stackBlurBitmap(blurredGlassBitmap, 6);
                glassBitmapSource.setBitmap(blurredGlassBitmap);
                glassBitmapSource.setParentSize(w, h, 0);
            }

            int menuDownscale = GlassConfigHelper.getMenuBlurDownscale();
            if (needScene || lastMenuBlurDownscale != menuDownscale || blurredMenuBitmap == null || blurredMenuBitmap.isRecycled()) {
                lastMenuBlurDownscale = menuDownscale;
                if (blurredMenuBitmap != null && !blurredMenuBitmap.isRecycled()) {
                    blurredMenuBitmap.recycle();
                }
                int menuScale = menuDownscale <= 0 ? 4 : Math.max(4, Math.min(18, menuDownscale));
                int mw = Math.max(1, w / menuScale);
                int mh = Math.max(1, h / menuScale);
                blurredMenuBitmap = Bitmap.createBitmap(mw, mh, Bitmap.Config.ARGB_8888);
                Canvas mc = new Canvas(blurredMenuBitmap);
                mc.scale((float) mw / sceneBitmap.getWidth(), (float) mh / sceneBitmap.getHeight());
                mc.drawBitmap(sceneBitmap, 0, 0, null);
                int radius = menuDownscale <= 0 ? 0 : Math.max(1, Math.round(menuDownscale * 0.7f));
                if (radius > 0) {
                    Utilities.stackBlurBitmap(blurredMenuBitmap, radius);
                }
                menuBitmapSource.setBitmap(blurredMenuBitmap);
                menuBitmapSource.setParentSize(w, h, 0);
            }
        }

        private void drawSceneBackground(Canvas canvas, int w, int h, Drawable wallpaper, boolean isDark) {
            if (wallpaper != null) {
                wallpaper.setBounds(0, 0, w, h);
                wallpaper.draw(canvas);
            } else {
                Paint bgPaint = new Paint();
                int topColor = isDark ? 0xFF1B2432 : 0xFFE3ECF5;
                int botColor = isDark ? 0xFF281D38 : 0xFFF4EAE1;
                bgPaint.setShader(new LinearGradient(0, 0, w, h, topColor, botColor, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, bgPaint);
            }

            // Sample message bubbles behind the glass layers so blur & refraction changes stand out cleanly
            bubblePaint.setColor(getThemedColor(Theme.key_chat_inBubble));
            tmpRect.set(dp(18), dp(26), w * 0.58f, dp(64));
            canvas.drawRoundRect(tmpRect, dp(16), dp(16), bubblePaint);

            bubblePaint.setColor(getThemedColor(Theme.key_chat_outBubble));
            tmpRect.set(w * 0.36f, dp(74), w - dp(18), dp(116));
            canvas.drawRoundRect(tmpRect, dp(16), dp(16), bubblePaint);

            bubblePaint.setColor(getThemedColor(Theme.key_chat_inBubble));
            tmpRect.set(dp(24), dp(130), w * 0.68f, dp(172));
            canvas.drawRoundRect(tmpRect, dp(16), dp(16), bubblePaint);
        }

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                super.dispatchDraw(canvas);
                return;
            }
            ensureSceneBitmaps(w, h, false);

            Drawable wallpaper = Theme.getCachedWallpaperNonBlocking();
            boolean isDark = getResourceProvider() != null ? getResourceProvider().isDark() : Theme.isCurrentThemeDark();
            drawSceneBackground(canvas, w, h, wallpaper, isDark);
            if (NyaConfig.INSTANCE.getGlassMenuBlurChatBg().Bool()
                    && LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR)
                    && blurredMenuBitmap != null && !blurredMenuBitmap.isRecycled()
                    && GlassConfigHelper.getMenuBlurDownscale() > 0) {
                tmpRect.set(0, 0, w, h);
                canvas.drawBitmap(blurredMenuBitmap, null, tmpRect, null);
                bubblePaint.setColor(0x33000000);
                canvas.drawRect(0, 0, w, h, bubblePaint);
            }

            // 1. Floating top header capsule preview
            int capLeft = dp(18);
            int capTop = dp(14);
            int capRight = capLeft + dp(172);
            int capBottom = capTop + dp(40);
            if (capsuleDrawable != null) {
                capsuleDrawable.setBounds(capLeft, capTop, capRight, capBottom);
                capsuleDrawable.draw(canvas);
            }
            textPaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            canvas.drawText(getString(R.string.NiagramX), capLeft + dp(16), capTop + dp(25), textPaint);

            // 2. Frosted popup menu card preview
            int menuLeft = w - dp(148);
            int menuTop = dp(14);
            int menuRight = w - dp(16);
            int menuBottom = dp(126);
            if (menuDrawable != null) {
                menuDrawable.setBounds(menuLeft, menuTop, menuRight, menuBottom);
                menuDrawable.draw(canvas);
            }
            subTextPaint.setColor(getThemedColor(Theme.key_actionBarDefaultSubmenuItem));
            canvas.drawText(getString(R.string.Search), menuLeft + dp(16), menuTop + dp(30), subTextPaint);
            canvas.drawText(getString(R.string.Copy), menuLeft + dp(16), menuTop + dp(62), subTextPaint);
            canvas.drawText(getString(R.string.Forward), menuLeft + dp(16), menuTop + dp(94), subTextPaint);

            // 3. Bottom navigation bar glass preview
            int tabLeft = dp(24);
            int tabRight = w - dp(24);
            int tabBottom = h - dp(14);
            int tabTop = tabBottom - dp(48);
            if (tabsDrawable != null) {
                tabsDrawable.setBounds(tabLeft, tabTop, tabRight, tabBottom);
                tabsDrawable.draw(canvas);
            }
            subTextPaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            String chatsLabel = getString(R.string.MainTabsChats);
            String settingsLabel = getString(R.string.Settings);
            canvas.drawText(chatsLabel, tabLeft + dp(28), tabTop + dp(29), subTextPaint);
            canvas.drawText(settingsLabel, tabRight - dp(72), tabTop + dp(29), subTextPaint);

            super.dispatchDraw(canvas);
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (sceneBitmap != null && !sceneBitmap.isRecycled()) {
                sceneBitmap.recycle();
                sceneBitmap = null;
            }
            if (blurredGlassBitmap != null && !blurredGlassBitmap.isRecycled()) {
                blurredGlassBitmap.recycle();
                blurredGlassBitmap = null;
            }
            if (blurredMenuBitmap != null && !blurredMenuBitmap.isRecycled()) {
                blurredMenuBitmap.recycle();
                blurredMenuBitmap = null;
            }
        }
    }
}
