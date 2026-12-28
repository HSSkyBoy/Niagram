package top.nkbe.niagram.settings;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Parcelable;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.NotificationsService;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.SeekBarView;
import org.telegram.ui.Components.UndoView;
import org.telegram.ui.LaunchActivity;

import top.nkbe.niagram.config.CellGroup;
import top.nkbe.niagram.config.NyaConfig;
import top.nkbe.niagram.config.cell.AbstractConfigCell;
import top.nkbe.niagram.config.cell.ConfigCellCustom;
import top.nkbe.niagram.config.cell.ConfigCellDivider;
import top.nkbe.niagram.config.cell.ConfigCellHeader;
import top.nkbe.niagram.config.cell.ConfigCellSelectBox;
import top.nkbe.niagram.config.cell.ConfigCellText;
import top.nkbe.niagram.config.cell.ConfigCellTextCheck;
import top.nkbe.niagram.helpers.MainTabsHelper;

@SuppressLint("RtlHardcoded")
@SuppressWarnings({"unused", "FieldCanBeLocal"})
public class NekoAppearanceSettingsActivity extends BaseNekoXSettingsActivity {

    private ListAdapter listAdapter;

    @Override
    protected RecyclerListView.SelectionAdapter getListAdapter() {
        return listAdapter;
    }

    @Override
    protected CellGroup getCellGroup() {
        return cellGroup;
    }

    @Override
    protected String getSettingsPrefix() {
        return "appearance";
    }

    private Parcelable recyclerViewState = null;

    private boolean wasCentered = false;
    private boolean wasCenteredAtBeginning = false;
    private float centeredMeasure = -1;

    private final CellGroup cellGroup = new CellGroup(this);

    // Main Tabs
    private final AbstractConfigCell headerMainTabs = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.MainTabsSettingsHeader)));
    private final AbstractConfigCell mainTabsSwitchesRow = cellGroup.appendCell(new ConfigCellCustom("MainTabsSwitches", ConfigCellCustom.CUSTOM_ITEM_MainTabsSwitches, false));
    private final AbstractConfigCell mainTabsShowTitlesRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getMainTabsShowTitles()));
    private final AbstractConfigCell mainTabsShowSearchRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getMainTabsShowSearch(), getString(R.string.MainTabsShowSearchNotice)));
    private final AbstractConfigCell mainTabsButtonWidthRow = cellGroup.appendCell(new ConfigCellCustom("MainTabsButtonWidth", ConfigCellCustom.CUSTOM_ITEM_MainTabsButtonWidth, false));
    private final AbstractConfigCell mainTabsAlignmentRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getMainTabsAlignment(), new String[]{
            getString(R.string.MainTabsAlignCenter),
            getString(R.string.MainTabsAlignLeft),
            getString(R.string.MainTabsAlignRight)
    }, null));
    private final AbstractConfigCell mainTabsHidePermissionWarningRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getMainTabsHidePermissionWarning()));
    private final AbstractConfigCell mainTabsLongPressChatsRecentRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getMainTabsLongPressChatsRecent()));
    private final AbstractConfigCell mainTabsSettingsOnNegativeOneRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getMainTabsSettingsOnNegativeOne()));
    private final AbstractConfigCell hideBottomNavigationBarRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideBottomNavigationBar()));
    private final AbstractConfigCell dividerMainTabs = cellGroup.appendCell(new ConfigCellDivider());
    private final AbstractConfigCell resetMainTabsRow = cellGroup.appendCell(new ConfigCellCustom("MainTabsResetLayout", ConfigCellCustom.CUSTOM_ITEM_MainTabsReset, true));
    private final AbstractConfigCell dividerResetMainTabs = cellGroup.appendCell(new ConfigCellDivider());

    // Blur / Liquid Glass
    private final AbstractConfigCell headerBlur = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.LiteOptionsBlur2)));
    private final AbstractConfigCell glassSettingsRow = cellGroup.appendCell(new ConfigCellText("GlassSettings", () -> presentFragment(new NekoGlassSettingsActivity())));
    private final AbstractConfigCell disableProfileAvatarBlurRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableProfileAvatarBlur()));
    private final AbstractConfigCell dividerBlur = cellGroup.appendCell(new ConfigCellDivider());

    // Appearance
    private final AbstractConfigCell headerAppearance = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.Appearance)));
    private final AbstractConfigCell typefaceRow = cellGroup.appendCell(new ConfigCellText("FontSettings", () -> presentFragment(new NekoFontSettingsActivity())));
    private final AbstractConfigCell chatHeaderSettingsRow = cellGroup.appendCell(new ConfigCellText("ChatHeaderSettings", () -> presentFragment(new NekoChatHeaderSettingsActivity())));
    private final AbstractConfigCell centerActionBarTitleRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getCenterActionBarTitleType(), new String[]{
            getString(R.string.CenterActionBarTitleOff),
            getString(R.string.CenterActionBarTitleOn),
            getString(R.string.CenterActionBarTitleExcludeViewer)
    }, new int[]{0, 1, 2}, null));
    private final AbstractConfigCell hideDividers = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideDividers()));
    private final AbstractConfigCell alwaysShowDownloadIconRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getAlwaysShowDownloadIcon()));
    private final AbstractConfigCell showStickersInTopLevelRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowStickersRowToplevel()));
    private final AbstractConfigCell hidePremiumSectionRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHidePremiumSection()));
    private final AbstractConfigCell hideHelpSectionRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideHelpSection()));
    private final AbstractConfigCell iconReplacements = cellGroup.appendCell(new ConfigCellSelectBox("IconReplacements", NyaConfig.INSTANCE.getIconReplacements(), new String[]{
            getString(R.string.Default),
            getString(R.string.IconReplacementSolar),
    }, null));
    private final AbstractConfigCell switchStyleRow = cellGroup.appendCell(new ConfigCellSelectBox("SwitchStyle", NyaConfig.INSTANCE.getSwitchStyle(), new String[]{
            getString(R.string.Default),
            getString(R.string.StyleModern),
            getString(R.string.StyleMaterialDesign3)
    }, null));
    private final AbstractConfigCell sliderStyleRow = cellGroup.appendCell(new ConfigCellSelectBox("SliderStyle", NyaConfig.INSTANCE.getSliderStyle(), new String[]{
            getString(R.string.Default),
            getString(R.string.StyleModern),
            getString(R.string.StyleMaterialDesign3)
    }, null));
    private final AbstractConfigCell actionBarDecorationRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.actionBarDecoration, new String[]{
            getString(R.string.DependsOnDate),
            getString(R.string.Snowflakes),
            getString(R.string.Fireworks),
            getString(R.string.DecorationNone),
    }, null));
    private final AbstractConfigCell chatDecorationRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getChatDecoration(), new String[]{
            getString(R.string.DependsOnDate),
            getString(R.string.Snowflakes),
            getString(R.string.DecorationNone),
    }, null));
    private final AbstractConfigCell notificationIconRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getNotificationIcon(), new String[]{
            getString(R.string.NotificationIconTelegram),
            getString(R.string.NotificationIconNiagram),
            getString(R.string.NotificationIconNeko),
            getString(R.string.NotificationIconColorful)
    }, null));
    private final AbstractConfigCell tabletModeRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.tabletMode, new String[]{
            getString(R.string.TabletModeDefault),
            getString(R.string.TabletModeOn),
            getString(R.string.TabletModeOff),
            getString(R.string.TabletModeLandscape)
    }, null));
    private final AbstractConfigCell dividerAppearance = cellGroup.appendCell(new ConfigCellDivider());

    public NekoAppearanceSettingsActivity() {
        if (!NyaConfig.INSTANCE.getCenterActionBarTitle().Bool() || NyaConfig.INSTANCE.getCenterActionBarTitleType().Int() == 3) {
            NyaConfig.INSTANCE.getCenterActionBarTitleType().setConfigInt(0);
            NyaConfig.INSTANCE.getCenterActionBarTitle().setConfigBool(false);
        }
        if (!NyaConfig.getPreferences().contains("MainTabsShowTitles") && NyaConfig.INSTANCE.getMainTabsHideTitles().Bool()) {
            NyaConfig.INSTANCE.getMainTabsShowTitles().setConfigBool(false);
        }
        if (!NyaConfig.getPreferences().contains("MainTabsShowContacts") && NyaConfig.INSTANCE.getMainTabsHideContacts().Bool()) {
            NyaConfig.INSTANCE.getMainTabsShowContacts().setConfigBool(false);
        }
        wasCentered = isCentered();
        wasCenteredAtBeginning = wasCentered;

        checkMainTabsRows();
        addRowsToMap(cellGroup);
    }

    @SuppressLint({"NewApi", "NotifyDataSetChanged", "UseCompatLoadingForDrawables"})
    @Override
    public View createView(Context context) {
        View superView = super.createView(context);

        listAdapter = new ListAdapter(context);

        listView.setAdapter(listAdapter);

        setupDefaultListeners();

        cellGroup.callBackSettingsChanged = (key, newValue) -> {
            if (key.equals(NyaConfig.actionBarDecoration.getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getNotificationIcon().getKey())) {
                NotificationsService.updateNotification(getParentActivity() != null ? getParentActivity() : ApplicationLoader.applicationContext);
                for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                    if (UserConfig.getInstance(a).isClientActivated()) {
                        NotificationsController.getInstance(a).showNotifications();
                    }
                }
            } else if (key.equals(NyaConfig.tabletMode.getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getCenterActionBarTitleType().getKey())) {
                int value = (int) newValue;
                NyaConfig.INSTANCE.getCenterActionBarTitle().setConfigBool(value != 0);
                animateActionBarUpdate(this);
            } else if (key.equals(NyaConfig.INSTANCE.getHideDividers().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getIconReplacements().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getSwitchStyle().getKey()) || key.equals(NyaConfig.INSTANCE.getSliderStyle().getKey())) {
                if (listView.getLayoutManager() != null) {
                    recyclerViewState = listView.getLayoutManager().onSaveInstanceState();
                    parentLayout.rebuildFragments(INavigationLayout.REBUILD_FLAG_REBUILD_LAST);
                    listView.getLayoutManager().onRestoreInstanceState(recyclerViewState);
                }
            } else if (key.equals(NyaConfig.typeface.getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getHidePremiumSection().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getHideHelpSection().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getAlwaysShowDownloadIcon().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getShowStickersRowToplevel().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getMainTabsShowTitles().getKey())) {
                NyaConfig.INSTANCE.getMainTabsHideTitles().setConfigBool(!(boolean) newValue);
                reloadUI(0);
            } else if (key.equals(NyaConfig.INSTANCE.getMainTabsAlignment().getKey())
                    || key.equals(NyaConfig.INSTANCE.getMainTabsShowSearch().getKey())
                    || key.equals(NyaConfig.INSTANCE.getMainTabsSettingsOnNegativeOne().getKey())) {
                reloadUI(0);
            } else if (key.equals(NyaConfig.INSTANCE.getMainTabsHidePermissionWarning().getKey())) {
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.contactsPermissionBadgeCheck);
            } else if (key.equals(NyaConfig.INSTANCE.getHideBottomNavigationBar().getKey())) {
                checkMainTabsRows();
                reloadUI(0);
            }
        };

        return superView;
    }

    @Override
    public int getBaseGuid() {
        return 20000;
    }

    @Override
    public int getDrawable() {
        return R.drawable.msg_palette;
    }

    @Override
    public String getTitle() {
        return getString(R.string.Appearance);
    }

    @Override
    protected void onCustomCellClick(View view, int position, float x, float y) {
        if (cellGroup != null && position >= 0 && position < cellGroup.rows.size()) {
            AbstractConfigCell cell = cellGroup.rows.get(position);
            if (cell == resetMainTabsRow) {
                showResetMainTabsDialog();
            }
        }
    }

    private void showResetMainTabsDialog() {
        Context context = getParentActivity();
        if (context == null) return;
        new AlertDialog.Builder(context, getResourceProvider())
                .setTitle(getString(R.string.MainTabsResetLayout))
                .setMessage(getString(R.string.MainTabsResetLayoutAlert))
                .setPositiveButton(getString(R.string.Reset), (dialog, which) -> {
                    MainTabsHelper.resetToDefaults();
                    getUserConfig().setShowCallsTab(false);
                    checkMainTabsRows();
                    if (listAdapter != null) {
                        listAdapter.notifyDataSetChanged();
                    }
                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.contactsPermissionBadgeCheck);
                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.callTabsVisibleToggled);
                    reloadUI(0);
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .makeRed(AlertDialog.BUTTON_POSITIVE)
                .show();
    }

    // impl ListAdapter
    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        protected View onCreateCustomViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == ConfigCellCustom.CUSTOM_ITEM_MainTabsSwitches) {
                return new MainTabsSwitchGridCell(mContext);
            } else if (viewType == ConfigCellCustom.CUSTOM_ITEM_MainTabsButtonWidth) {
                return new MainTabsWidthSeekBar(mContext);
            } else if (viewType == ConfigCellCustom.CUSTOM_ITEM_MainTabsReset) {
                return new TextSettingsCell(mContext, getResourceProvider());
            }
            return null;
        }

        @Override
        protected void onBindCustomViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder.itemView instanceof MainTabsSwitchGridCell gridCell) {
                gridCell.updateStates();
            } else if (holder.itemView instanceof MainTabsWidthSeekBar widthSeekBar) {
                widthSeekBar.updateValue();
            } else if (cellGroup != null && position >= 0 && position < cellGroup.rows.size() && cellGroup.rows.get(position) == resetMainTabsRow && holder.itemView instanceof TextSettingsCell resetCell) {
                resetCell.setText(getString(R.string.MainTabsResetLayout), false);
                resetCell.setTextColor(getThemedColor(Theme.key_text_RedRegular));
            }
        }
    }

    private class MainTabsSwitchGridCell extends LinearLayout {
        private final TextView[] chipViews = new TextView[6];
        private final TextView headerLabel;

        MainTabsSwitchGridCell(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(dp(21), dp(14), dp(21), dp(12));

            headerLabel = new TextView(context);
            headerLabel.setText(getString(R.string.MainTabsSwitches));
            headerLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            headerLabel.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            addView(headerLabel, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

            final int[] titles = new int[]{
                    R.string.MainTabsChats,
                    R.string.NewsTitle,
                    R.string.MainTabsContacts,
                    R.string.MainTabsCalls,
                    R.string.Settings,
                    R.string.MainTabsProfile
            };

            for (int row = 0; row < 2; row++) {
                LinearLayout rowLayout = new LinearLayout(context);
                rowLayout.setOrientation(HORIZONTAL);
                for (int col = 0; col < 3; col++) {
                    final int idx = row * 3 + col;
                    TextView chip = new TextView(context);
                    chip.setText(getString(titles[idx]));
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
                    chip.setSingleLine(true);
                    chip.setGravity(Gravity.CENTER);
                    chip.setTypeface(AndroidUtilities.bold());
                    ScaleStateListAnimator.apply(chip, 0.04f, 1.5f);
                    chip.setOnClickListener(v -> onChipClicked(idx, chip));
                    chipViews[idx] = chip;
                    rowLayout.addView(chip, LayoutHelper.createLinear(0, 38, 1f, 0, 0, col < 2 ? 10 : 0, 0));
                }
                addView(rowLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, row == 0 ? 10 : 0));
            }
            updateStates();
        }

        private void onChipClicked(int idx, TextView chip) {
            if (idx == 0) {
                AndroidUtilities.shakeView(chip);
                BulletinFactory.of(NekoAppearanceSettingsActivity.this)
                        .createSimpleBulletin(R.raw.info, getString(R.string.MainTabsChatsCannotHide))
                        .show();
                return;
            }
            switch (idx) {
                case 1:
                    NyaConfig.INSTANCE.getMainTabsShowNews().toggleConfigBool();
                    break;
                case 2:
                    MainTabsHelper.setContactsTabShown(!MainTabsHelper.isContactsTabShown());
                    break;
                case 3: {
                    boolean next = !MainTabsHelper.isCallsTabShown();
                    NyaConfig.INSTANCE.getMainTabsShowCalls().setConfigBool(next);
                    getUserConfig().setShowCallsTab(next);
                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.callTabsVisibleToggled);
                    break;
                }
                case 4:
                    NyaConfig.INSTANCE.getMainTabsShowSettings().toggleConfigBool();
                    break;
                case 5:
                    NyaConfig.INSTANCE.getMainTabsShowProfile().toggleConfigBool();
                    break;
            }
            updateStates();
            reloadUI(0);
        }

        void updateStates() {
            final int accent = getThemedColor(Theme.key_featuredStickers_addButton);
            final int blackText = getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
            final int inactiveBg = Theme.multAlpha(blackText, 0.065f);
            final int inactiveText = getThemedColor(Theme.key_windowBackgroundWhiteGrayText2);
            final int lockedBg = ColorUtils.blendARGB(getThemedColor(Theme.key_windowBackgroundWhite), accent, 0.25f);

            headerLabel.setTextColor(blackText);

            final boolean[] active = new boolean[]{
                    true,
                    MainTabsHelper.isNewsTabShown(),
                    MainTabsHelper.isContactsTabShown(),
                    MainTabsHelper.isCallsTabShown(),
                    MainTabsHelper.isSettingsTabShown(),
                    MainTabsHelper.isProfileTabShown()
            };

            for (int i = 0; i < chipViews.length; i++) {
                TextView chip = chipViews[i];
                if (chip == null) continue;
                if (i == 0) {
                    chip.setBackground(Theme.createRoundRectDrawable(dp(19), lockedBg));
                    chip.setTextColor(Color.WHITE);
                    chip.setAlpha(0.92f);
                } else if (active[i]) {
                    chip.setBackground(Theme.createRoundRectDrawable(dp(19), accent));
                    chip.setTextColor(Color.WHITE);
                    chip.setAlpha(1f);
                } else {
                    chip.setBackground(Theme.createRoundRectDrawable(dp(19), inactiveBg));
                    chip.setTextColor(inactiveText);
                    chip.setAlpha(1f);
                }
            }
        }
    }

    private class MainTabsWidthSeekBar extends FrameLayout {
        private final SeekBarView bar;
        private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint valuePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

        MainTabsWidthSeekBar(Context context) {
            super(context);
            setWillNotDraw(false);
            titlePaint.setTextSize(dp(15));
            valuePaint.setTextSize(dp(14));
            valuePaint.setTextAlign(Paint.Align.RIGHT);

            bar = new SeekBarView(context, getResourceProvider());
            bar.setReportChanges(true);
            bar.setDelegate(new SeekBarView.SeekBarViewDelegate() {
                @Override
                public void onSeekBarDrag(boolean stop, float progress) {
                    NyaConfig.INSTANCE.getMainTabsButtonWidth().setConfigInt(Math.round(progress * 100f));
                    invalidate();
                    if (stop) {
                        reloadUI(0);
                    }
                }

                @Override
                public void onSeekBarPressed(boolean pressed) {}
            });
            addView(bar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 38, Gravity.LEFT | Gravity.TOP, 10, 29, 64, 6));
        }

        void updateValue() {
            if (!bar.isDragging()) {
                bar.setProgress(MainTabsHelper.getButtonWidthPercent() / 100f);
            }
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            titlePaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            canvas.drawText(getString(R.string.MainTabsButtonWidth), dp(21), dp(23), titlePaint);
            valuePaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteValueText));
            String value = MainTabsHelper.getButtonWidthPercent() + "%";
            canvas.drawText(value, getMeasuredWidth() - dp(21), dp(53), valuePaint);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(74), MeasureSpec.EXACTLY));
            if (!bar.isDragging()) {
                bar.setProgress(MainTabsHelper.getButtonWidthPercent() / 100f);
            }
        }
    }

    private void checkMainTabsRows() {
        boolean hideBottomNavigationBar = NyaConfig.INSTANCE.getHideBottomNavigationBar().Bool();
        AbstractConfigCell[] visualRows = new AbstractConfigCell[]{
                mainTabsSwitchesRow,
                mainTabsShowTitlesRow,
                mainTabsShowSearchRow,
                mainTabsButtonWidthRow,
                mainTabsAlignmentRow,
                mainTabsHidePermissionWarningRow,
                mainTabsLongPressChatsRecentRow
        };
        if (listAdapter == null) {
            if (hideBottomNavigationBar) {
                for (AbstractConfigCell row : visualRows) {
                    cellGroup.rows.remove(row);
                }
            }
            return;
        }
        boolean changed = false;
        if (!hideBottomNavigationBar) {
            int anchorIndex = cellGroup.rows.indexOf(mainTabsSettingsOnNegativeOneRow);
            if (anchorIndex == -1) {
                anchorIndex = cellGroup.rows.indexOf(hideBottomNavigationBarRow);
            }
            if (anchorIndex != -1) {
                for (AbstractConfigCell row : visualRows) {
                    if (!cellGroup.rows.contains(row)) {
                        cellGroup.rows.add(anchorIndex, row);
                        listAdapter.notifyItemInserted(anchorIndex);
                        anchorIndex++;
                        changed = true;
                    }
                }
            }
        } else {
            for (AbstractConfigCell row : visualRows) {
                int rowIndex = cellGroup.rows.indexOf(row);
                if (rowIndex != -1) {
                    cellGroup.rows.remove(row);
                    listAdapter.notifyItemRemoved(rowIndex);
                    changed = true;
                }
            }
        }
        if (changed) {
            addRowsToMap(cellGroup);
        }
    }

    private boolean isCentered() {
        return NyaConfig.INSTANCE.getCenterActionBarTitle().Bool() && NyaConfig.INSTANCE.getCenterActionBarTitleType().Int() != 3;
    }

    private void animateActionBarUpdate(BaseNekoXSettingsActivity fragment) {
        boolean centered = isCentered();
        ActionBar actionBar = fragment.getActionBar();
        if (wasCentered == centered) {
            return;
        }
        if (actionBar != null) {
            SimpleTextView titleTextView = actionBar.getTitleTextView();
            if (centeredMeasure == -1) {
                centeredMeasure = actionBar.getMeasuredWidth() / 2f - titleTextView.getTextWidth() / 2f - dp((AndroidUtilities.isTablet() ? 80 : 72));
            }
            titleTextView.animate().translationX(centeredMeasure * (centered ? 1 : 0) - (wasCenteredAtBeginning ? Math.abs(centeredMeasure) : 0)).setDuration(150).setListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    super.onAnimationEnd(animation);
                    wasCentered = centered;
                    reloadUI(0);
                    LaunchActivity.makeRipple(centered ? (actionBar.getMeasuredWidth() / 2f) : 0, 0, centered ? 1.3f : 0.1f);
                }
            }).start();
        } else {
            reloadUI(INavigationLayout.REBUILD_FLAG_REBUILD_LAST);
        }
    }

    private void reloadUI(int flags) {
        RecyclerView.LayoutManager layoutManager = listView.getLayoutManager();
        if (layoutManager != null) {
            recyclerViewState = layoutManager.onSaveInstanceState();
            parentLayout.rebuildFragments(flags);
            layoutManager.onRestoreInstanceState(recyclerViewState);
        }
    }
}
