package top.nkbe.niagram.settings;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Environment;
import android.os.Parcelable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextPaint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.NotificationsService;
import org.telegram.messenger.PushListenerController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UnifiedPushService;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SeekBarView;
import org.telegram.ui.Components.UndoView;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import top.nkbe.niagram.utils.DnsFactory;
import top.nkbe.niagram.config.CellGroup;
import top.nkbe.niagram.config.cell.AbstractConfigCell;
import top.nkbe.niagram.config.cell.ConfigCellCustom;
import top.nkbe.niagram.config.cell.ConfigCellDivider;
import top.nkbe.niagram.config.cell.ConfigCellHeader;
import top.nkbe.niagram.config.cell.ConfigCellSelectBox;
import top.nkbe.niagram.config.cell.ConfigCellText;
import top.nkbe.niagram.config.cell.ConfigCellTextCheck;
import top.nkbe.niagram.config.cell.ConfigCellTextCheckIcon;
import top.nkbe.niagram.config.cell.ConfigCellTextDetail;
import top.nkbe.niagram.config.cell.ConfigCellTextInput;
import top.nkbe.niagram.config.cell.ConfigCellTextInput2;
import top.nkbe.niagram.utils.AndroidUtil;
import top.nkbe.niagram.config.NyaConfig;

@SuppressLint("RtlHardcoded")
@SuppressWarnings({"unused", "FieldCanBeLocal"})
public class NekoGeneralSettingsActivity extends BaseNekoXSettingsActivity {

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
        return "general";
    }

    private ValueAnimator statusBarColorAnimator;
    private Parcelable recyclerViewState = null;

    private boolean wasCentered = false;
    private boolean wasCenteredAtBeginning = false;
    private float centeredMeasure = -1;

    private final CellGroup cellGroup = new CellGroup(this);

    // General
    private final AbstractConfigCell headerGeneral = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.General)));
    private final AbstractConfigCell customTitleRow = cellGroup.appendCell(new ConfigCellTextInput(null, NyaConfig.INSTANCE.getCustomTitle(),
        getString(R.string.CustomTitleHint), null,
        (input) -> input.isEmpty() ? (String) NyaConfig.INSTANCE.getCustomTitle().defaultValue : input));
    private final AbstractConfigCell enableQuickScheduleRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getEnableQuickSchedule(), getString(R.string.EnableQuickScheduleNotice)));
    private final AbstractConfigCell defaultScheduledTimeRow = cellGroup.appendCell(new ConfigCellTextInput(getString(R.string.DefaultScheduleDelay), NyaConfig.INSTANCE.getDefaultScheduledTime(),
        getString(R.string.DefaultScheduleDelay) + " (s)", null,
        (input) -> {
            try {
                int val = Integer.parseInt(input);
                return val > 0 ? input : "10";
            } catch (Exception e) {
                return "10";
            }
        }));
    private final AbstractConfigCell folderNameAsTitleRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getFolderNameAsTitle()));
    private final AbstractConfigCell customTitleUserNameRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getCustomTitleUserName()));
    private final AbstractConfigCell verifySelfRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.verifySelf, getString(R.string.VerifySelfDetail), getString(R.string.VerifySelf)));
    private final AbstractConfigCell disableNumberRoundingRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.disableNumberRounding, "4.8K -> 4777"));
    private final AbstractConfigCell preferCommonGroupsTabRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getPreferCommonGroupsTab(), getString(R.string.PreferCommonGroupsTabNotice)));
    private final AbstractConfigCell usePersianCalendarRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.usePersianCalendar, getString(R.string.UsePersianCalendarInfo)));
    private final AbstractConfigCell displayPersianCalendarByLatinRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.displayPersianCalendarByLatin));
    private final AbstractConfigCell showIdAndDcRow = cellGroup.appendCell(new ConfigCellSelectBox("ShowIdAndDc", NyaConfig.INSTANCE.getIdDcType(), new String[]{
            getString(R.string.Disable),
            "Telegram API",
            "Bot API"
    }, null));
    private final AbstractConfigCell nameOrderRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.nameOrder, new String[]{
            getString(R.string.LastFirst),
            getString(R.string.FirstLast)
    }, null));
    private final AbstractConfigCell disableGooeyAvatarAnimationRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableGooeyAvatarAnimation()));
    private final AbstractConfigCell showSquareAvatarRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowSquareAvatar()));
    private final AbstractConfigCell clownAvatarForBlockedUsersRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getClownAvatarForBlockedUsers(), getString(R.string.ClownAvatarForBlockedUsersDetail)));
    private final AbstractConfigCell dividerGeneral = cellGroup.appendCell(new ConfigCellDivider());

    // Storage
    private final AbstractConfigCell headerStorage = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.StorageSettings)));
    private final AbstractConfigCell saveToChatSubfolderRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getSaveToChatSubfolder()));
    private final AbstractConfigCell customSavePathRow = cellGroup.appendCell(new ConfigCellTextDetail(
            NyaConfig.customSavePath,
            getString(R.string.customSavePath),
            getString(R.string.customSavePathHint),
            this::sanitizeCustomSavePath,
            this::shouldShowCustomSavePathInputError,
            this::formatCustomSavePathDetail));

    private final AbstractConfigCell dividerStorage = cellGroup.appendCell(new ConfigCellDivider());

    // Connections
    private final AbstractConfigCell headerConnection = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.Connection)));
    private final AbstractConfigCell useIPv6Row = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.useIPv6));
    private final AbstractConfigCell dnsTypeRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.dnsType, new String[]{
            getString(R.string.MapPreviewProviderTelegram),
            getString(R.string.DnsTypeCloudflare),
            getString(R.string.DnsTypeGoogle),
            getString(R.string.DnsTypeTencent),
            getString(R.string.DnsTypeAliDNS),
            getString(R.string.DnsTypeSystem),
            getString(R.string.CustomDoH),
    }, null));
    private final AbstractConfigCell customDoHRow = cellGroup.appendCell(new ConfigCellTextInput2(null, NyaConfig.customDoH, getString(R.string.CustomDoHHint), null));
    private final AbstractConfigCell webProxyModeRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.webProxyMode, new String[]{
            getString(R.string.WebProxyModeFollow),
            getString(R.string.WebProxyModeDirect),
            getString(R.string.WebProxyModeCustom),
    }, null));
    private final AbstractConfigCell webProxyTypeRow = cellGroup.appendCell(new ConfigCellSelectBox(getString(R.string.WebProxyType), NyaConfig.webProxyType, new String[]{
            getString(R.string.WebProxyTypeHttp),
            getString(R.string.WebProxyTypeSocks5),
    }, null));
    private final AbstractConfigCell webProxyHostRow = cellGroup.appendCell(new ConfigCellTextInput2(getString(R.string.WebProxyHost), NyaConfig.webProxyHost, "127.0.0.1", null));
    private final AbstractConfigCell webProxyPortRow = cellGroup.appendCell(new ConfigCellTextInput2(getString(R.string.WebProxyPort), NyaConfig.webProxyPort, "7890", null));
    private final AbstractConfigCell webProxyUserRow = cellGroup.appendCell(new ConfigCellTextInput2(getString(R.string.WebProxyUsername), NyaConfig.webProxyUsername, "", null));
    private final AbstractConfigCell webProxyPassRow = cellGroup.appendCell(new ConfigCellTextInput2(getString(R.string.WebProxyPassword), NyaConfig.webProxyPassword, "", null));
    private final AbstractConfigCell webProxyTestRow = cellGroup.appendCell(new ConfigCellText("WebProxyTest", this::testWebProxy));
    private final AbstractConfigCell dividerConnection = cellGroup.appendCell(new ConfigCellDivider());



    // Folder
    private final AbstractConfigCell headerFolder = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.Folder)));
    private final AbstractConfigCell hideAllTabRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.hideAllTab, getString(R.string.HideAllTabAbout)));
    private final AbstractConfigCell doNotUnarchiveBySwipeRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDoNotUnarchiveBySwipe()));
    private final AbstractConfigCell openArchiveOnPullRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.openArchiveOnPull));
    private final AbstractConfigCell hideArchiveRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideArchive()));
    private final AbstractConfigCell ignoreUnreadCountRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getIgnoreUnreadCount(), new String[]{
            getString(R.string.Disable),
            getString(R.string.FilterMuted),
            getString(R.string.FilterAllChatsShort)
    }, null));
    private final AbstractConfigCell tabsTitleTypeRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.tabsTitleType, new String[]{
            getString(R.string.TabTitleTypeText),
            getString(R.string.TabTitleTypeIcon),
            getString(R.string.TabTitleTypeMix)
    }, null));
    private final AbstractConfigCell folderTabsStrokeRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getFolderTabsStroke()));
    private final AbstractConfigCell hideFolderTabsShadowRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideFolderTabsShadow()));
    private final AbstractConfigCell dividerFolder = cellGroup.appendCell(new ConfigCellDivider());

    // Dialogs
    private final AbstractConfigCell headerDialogs = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.DialogsSettings)));
    private final AbstractConfigCell sortByUnreadRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getSortByUnread()));
    private final AbstractConfigCell hideDialogsSearchFieldRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideDialogsSearchField()));
    private final AbstractConfigCell moveDialogsSearchToMenuRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getMoveDialogsSearchToMenu()));
    private final AbstractConfigCell disableDialogsFloatingButtonRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableDialogsFloatingButton()));
    private final AbstractConfigCell disableBotOpenButtonRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableBotOpenButton()));
    private final AbstractConfigCell mediaPreviewRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.mediaPreview));
    private final AbstractConfigCell hideMenuNightModeRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideMenuNightMode()));
    private final AbstractConfigCell hideMenuProxyRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideMenuProxy()));
    private final AbstractConfigCell dialogsMenuRow = cellGroup.appendCell(new ConfigCellTextCheckIcon(null, "DialogsMenu", null, R.drawable.msg_list, false, () ->
            showDialog(showConfigMenuWithIconAlert(this, R.string.DialogsMenu, new ArrayList<>() {{
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuMyProfile(), getString(R.string.MyProfile), R.drawable.left_status_profile));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuNewGroup(), getString(R.string.NewGroup), R.drawable.outline_groups_24));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuNewChannel(), getString(R.string.NewChannel), R.drawable.outline_channel_24));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuContacts(), getString(R.string.Contacts), R.drawable.msg_contacts));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuRecentChats(), getString(R.string.RecentChats), R.drawable.menu_recent));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuArchive(), getString(R.string.ArchivedChats), R.drawable.msg_archive));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuSavedMessages(), getString(R.string.SavedMessages), R.drawable.outline_saved_24));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuBookmarks(), getString(R.string.BookmarksManager), R.drawable.msg_fave));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuSettings(), getString(R.string.Settings), R.drawable.msg_settings_old));
            }}))
    ));
    private final AbstractConfigCell hideAvatarTtlBadgeRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideAvatarTtlBadge()));
    private final AbstractConfigCell dividerDialogs = cellGroup.appendCell(new ConfigCellDivider());

    // Appearance
    private final AbstractConfigCell headerAppearance = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.Appearance)));
    private final AbstractConfigCell typefaceRow = cellGroup.appendCell(new ConfigCellText("FontSettings", () -> presentFragment(new NekoFontSettingsActivity())));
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
    private final AbstractConfigCell centerActionBarTitleRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getCenterActionBarTitleType(), new String[]{
            getString(R.string.CenterActionBarTitleOff),
            getString(R.string.CenterActionBarTitleOn),
            getString(R.string.SettingsOnly),
            getString(R.string.ChatsOnly)
    }, null));
    private final AbstractConfigCell dividerAppearance = cellGroup.appendCell(new ConfigCellDivider());

    // Blur
    private final AbstractConfigCell headerBlur = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.LiteOptionsBlur2)));
    private final AbstractConfigCell strokeOnViews = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getStrokeOnViews()));
    private final AbstractConfigCell disableProfileAvatarBlurRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableProfileAvatarBlur()));
    private final AbstractConfigCell liquidGlassAngleRow = cellGroup.appendCell(new ConfigCellCustom("LiquidGlassAngle", ConfigCellCustom.CUSTOM_ITEM_LiquidGlassAngle, true));
    private final AbstractConfigCell liquidGlassIntensityRow = cellGroup.appendCell(new ConfigCellCustom("LiquidGlassIntensity", ConfigCellCustom.CUSTOM_ITEM_LiquidGlassIntensity, true));
    private final AbstractConfigCell dividerBlur = cellGroup.appendCell(new ConfigCellDivider());

    // Main Tabs
    private final AbstractConfigCell headerMainTabs = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.MainTabsSettingsHeader)));
    private final AbstractConfigCell hideTitlesRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getMainTabsHideTitles()));
    private final AbstractConfigCell hideContactsRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getMainTabsHideContacts()));
    private final AbstractConfigCell mainTabsLiquidGlassRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getMainTabsLiquidGlass()));
    private final AbstractConfigCell hideBottomNavigationBarRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideBottomNavigationBar()));
    private final AbstractConfigCell dividerMainTabs = cellGroup.appendCell(new ConfigCellDivider());

    // Privacy
    private final AbstractConfigCell headerPrivacy = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.PrivacyTitle)));
    private final AbstractConfigCell hidePhoneRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.hidePhone));
    private final AbstractConfigCell hideStarsRatingRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideStarsRating()));
    private final AbstractConfigCell hideGiftButtonRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideGiftButtons()));
    private final AbstractConfigCell disableSystemAccountRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.disableSystemAccount));
    private final AbstractConfigCell disableCrashlyticsCollectionRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableCrashlyticsCollection()));
    private final AbstractConfigCell dividerPrivacy = cellGroup.appendCell(new ConfigCellDivider());

    // Notifications
    private final AbstractConfigCell headerNotifications = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.Notifications)));
    private final AbstractConfigCell pushServiceTypeRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getPushServiceType(), new String[]{
            getString(R.string.PushServiceTypeInApp),
            getString(R.string.PushServiceTypeFCM),
            getString(R.string.PushServiceTypeUnified),
            getString(R.string.PushServiceTypeMicroG),
    }, null));
    private final AbstractConfigCell pushServiceTypeUnifiedGatewayRow = cellGroup.appendCell(new ConfigCellTextInput(null, NyaConfig.INSTANCE.getPushServiceTypeUnifiedGateway(), UnifiedPushService.UP_GATEWAY_DEFAULT, null, (input) -> input.isEmpty() ? (String) NyaConfig.INSTANCE.getPushServiceTypeUnifiedGateway().defaultValue : input));
    private final AbstractConfigCell pushServiceTypeInAppDialogRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getPushServiceTypeInAppDialog()));
    private final AbstractConfigCell disableNotificationBubblesRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.disableNotificationBubbles));
    private final AbstractConfigCell dividerNotifications = cellGroup.appendCell(new ConfigCellDivider());

    // AutoDownload
    private final AbstractConfigCell headerAutoDownload = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.AutoDownload)));
    private final AbstractConfigCell win32Row = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.disableAutoDownloadingWin32Executable));
    private final AbstractConfigCell archiveRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.disableAutoDownloadingArchive));
    private final AbstractConfigCell noPreloadTrackIfRepeatOneRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.noPreloadTrackIfRepeatOne));
    private final AbstractConfigCell dividerAutoDownload = cellGroup.appendCell(new ConfigCellDivider());

    public NekoGeneralSettingsActivity() {
        if (!NyaConfig.INSTANCE.getCenterActionBarTitle().Bool()) {
            NyaConfig.INSTANCE.getCenterActionBarTitleType().setConfigInt(0);
        }
        if (!shouldShowPersian()) {
            cellGroup.rows.remove(usePersianCalendarRow);
            cellGroup.rows.remove(displayPersianCalendarByLatinRow);
        }
        wasCentered = isCentered();
        wasCenteredAtBeginning = wasCentered;

        checkCustomDoHRows();
        checkWebProxyRows();
        checkCustomTitleRows();
        checkPushServiceTypeRows();
        checkOpenArchiveOnPullRows();
        checkMainTabsRows();
        checkQuickScheduleRows();
        addRowsToMap(cellGroup);
    }

    private void testWebProxy() {
        Context context = getParentActivity();
        if (context == null) return;
        top.nkbe.niagram.utils.WebProxyManager.onProxyConfigChanged();

        org.telegram.ui.ActionBar.AlertDialog progressDialog = new org.telegram.ui.ActionBar.AlertDialog(context, org.telegram.ui.ActionBar.AlertDialog.ALERT_TYPE_SPINNER);
        progressDialog.setMessage(getString(R.string.WebProxyTesting));
        progressDialog.setCanceledOnTouchOutside(false);
        showDialog(progressDialog);

        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            long start = System.currentTimeMillis();
            String ip = null;
            String loc = null;
            String errorMsg = null;
            try {
                okhttp3.OkHttpClient client = top.nkbe.niagram.utils.HttpClient.INSTANCE.getInstance().newBuilder()
                        .callTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
                        .build();
                okhttp3.Request req = new okhttp3.Request.Builder()
                        .url("https://www.cloudflare.com/cdn-cgi/trace")
                        .get()
                        .build();
                try (okhttp3.Response resp = client.newCall(req).execute()) {
                    String body = resp.body() != null ? resp.body().string() : "";
                    if (!resp.isSuccessful()) {
                        errorMsg = "HTTP " + resp.code();
                    } else {
                        for (String line : body.split("\n")) {
                            if (line.startsWith("ip=")) {
                                ip = line.substring(3).trim();
                            } else if (line.startsWith("loc=")) {
                                loc = line.substring(4).trim();
                            }
                        }
                    }
                }
            } catch (Exception e) {
                errorMsg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            }

            final long elapsed = System.currentTimeMillis() - start;
            final String finalIp = ip;
            final String finalLoc = loc;
            final String finalError = errorMsg;

            AndroidUtilities.runOnUIThread(() -> {
                try {
                    if (progressDialog.isShowing()) {
                        progressDialog.dismiss();
                    }
                } catch (Exception ignored) {
                }
                if (getParentActivity() == null) return;
                if (finalError != null) {
                    org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(R.raw.error, org.telegram.messenger.LocaleController.formatString(R.string.WebProxyTestFailed, finalError)).show();
                } else {
                    StringBuilder msg = new StringBuilder(org.telegram.messenger.LocaleController.formatString(R.string.WebProxyTestSuccess, (int) elapsed));
                    if (finalIp != null && !finalIp.isEmpty()) {
                        msg.append("\nIP: ").append(finalIp);
                        if (finalLoc != null && !finalLoc.isEmpty()) {
                            msg.append(" (").append(finalLoc).append(")");
                        }
                    }
                    org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, msg.toString()).show();
                }
            });
        });
    }

    @SuppressLint({"NewApi", "NotifyDataSetChanged", "UseCompatLoadingForDrawables"})
    @Override
    public View createView(Context context) {
        View superView = super.createView(context);

        listAdapter = new ListAdapter(context);

        listView.setAdapter(listAdapter);

        setupDefaultListeners();

        // Cells: Set OnSettingChanged Callbacks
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
            } else if (key.equals(NyaConfig.INSTANCE.getClownAvatarForBlockedUsers().getKey())) {
                getNotificationCenter().postNotificationName(NotificationCenter.blockedUsersDidLoad);
                getNotificationCenter().postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_AVATAR);
            } else if (key.equals(NyaConfig.disableSystemAccount.getKey())) {
                if ((boolean) newValue) {
                    getContactsController().deleteUnknownAppAccounts();
                } else {
                    for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                        ContactsController.getInstance(a).checkAppAccount();
                    }
                }
            } else if (key.equals(NyaConfig.INSTANCE.getPushServiceType().getKey())) {
                PushListenerController.reconcilePushRegistration();
                if ((int) newValue == 0) {
                    AndroidUtil.setPushService(false);
                } else {
                    AndroidUtil.disablePushService();
                    NyaConfig.INSTANCE.getPushServiceTypeInAppDialog().setConfigBool(false);
                }
                checkPushServiceTypeRows();
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getPushServiceTypeInAppDialog().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getPushServiceTypeUnifiedGateway().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getDisableCrashlyticsCollection().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getCustomTitleUserName().getKey())) {
                checkCustomTitleRows();
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getSortByUnread().getKey())) {
                getMessagesController().sortDialogs(null);
                getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload, true);
            } else if (key.equals(NyaConfig.INSTANCE.getIgnoreUnreadCount().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.hideAllTab.getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getCenterActionBarTitleType().getKey())) {
                int value = (int) newValue;
                NyaConfig.INSTANCE.getCenterActionBarTitle().setConfigBool(value != 0);
                animateActionBarUpdate(this);
            } else if (key.equals(NyaConfig.INSTANCE.getHideArchive().getKey())) {
                checkOpenArchiveOnPullRows();
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getDisableBotOpenButton().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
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
            } else if (key.equals(NyaConfig.usePersianCalendar.getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.dnsType.getKey())) {
                checkCustomDoHRows();
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.webProxyMode.getKey())) {
                checkWebProxyRows();
                top.nkbe.niagram.utils.WebProxyManager.onProxyConfigChanged();
            } else if (key.equals(NyaConfig.webProxyType.getKey())
                    || key.equals(NyaConfig.webProxyHost.getKey())
                    || key.equals(NyaConfig.webProxyPort.getKey())
                    || key.equals(NyaConfig.webProxyUsername.getKey())
                    || key.equals(NyaConfig.webProxyPassword.getKey())) {
                top.nkbe.niagram.utils.WebProxyManager.onProxyConfigChanged();
            } else if (key.equals(NyaConfig.typeface.getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getDisableDialogsFloatingButton().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getHidePremiumSection().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getHideHelpSection().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getAlwaysShowDownloadIcon().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getShowStickersRowToplevel().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getSaveToChatSubfolder().getKey())) {
                listAdapter.notifyItemChanged(cellGroup.rows.indexOf(customSavePathRow));
            } else if (key.equals(NyaConfig.INSTANCE.getMainTabsHideTitles().getKey())) {
                parentLayout.rebuildFragments(0);
            } else if (key.equals(NyaConfig.INSTANCE.getMainTabsHideContacts().getKey())) {
                parentLayout.rebuildFragments(0);
            } else if (key.equals(NyaConfig.INSTANCE.getMainTabsLiquidGlass().getKey())) {
                parentLayout.rebuildFragments(0);
            } else if (key.equals(NyaConfig.INSTANCE.getHideBottomNavigationBar().getKey())) {
                checkMainTabsRows();
                parentLayout.rebuildFragments(0);
            } else if (key.equals(NyaConfig.INSTANCE.getHideDialogsSearchField().getKey())
                    || key.equals(NyaConfig.INSTANCE.getHideFolderTabsShadow().getKey())
                    || key.equals(NyaConfig.INSTANCE.getMoveDialogsSearchToMenu().getKey())) {
                parentLayout.rebuildFragments(0);
            } else if (key.equals(NyaConfig.INSTANCE.getEnableQuickSchedule().getKey())) {
                checkQuickScheduleRows();
            } else if (key.equals(NyaConfig.verifySelf.getKey())) {
                parentLayout.rebuildFragments(0);
            }
        };

        return superView;
    }

    private void showUnifiedPushStatistics() {
        if (getParentActivity() == null) {
            return;
        }

        String txt;
        long num = UnifiedPushService.getNumOfReceivedNotifications();
        if (num == 0) {
            txt = getString(R.string.UnifiedPushNeverReceivedNotifications);
        } else {
            txt = LocaleController.formatString(
                    R.string.UnifiedPushLastReceivedNotification,
                    (SystemClock.elapsedRealtime() - UnifiedPushService.getLastReceivedNotification()) / 1000,
                    num
            );
        }
        txt += "\n\n" + LocaleController.formatString(R.string.UnifiedPushCurrentEndpoint, SharedConfig.pushString);

        showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle(getString(R.string.PushServiceTypeUnified))
                .setMessage(txt)
                .setPositiveButton(getString(R.string.OK), null)
                .create());
    }

    @Override
    protected boolean onItemLongClick(View view, int position, float x, float y) {
        AbstractConfigCell a = cellGroup.rows.get(position);
        if (a == pushServiceTypeUnifiedGatewayRow) {
            ItemOptions options = makeLongClickOptions(view);
            options.add(R.drawable.msg_stats, getString(R.string.Statistics), this::showUnifiedPushStatistics);
            options.add(R.drawable.msg_retry, "p2p.belloworld.it (Default)", () -> {
                NyaConfig.INSTANCE.getPushServiceTypeUnifiedGateway().setConfigString(UnifiedPushService.UP_GATEWAY_DEFAULT);
                listAdapter.notifyItemChanged(cellGroup.rows.indexOf(pushServiceTypeUnifiedGatewayRow));
            });
            options.add(R.drawable.msg_retry, "up.vern.cc", () -> {
                NyaConfig.INSTANCE.getPushServiceTypeUnifiedGateway().setConfigString(UnifiedPushService.UP_GATEWAY_VERN);
                listAdapter.notifyItemChanged(cellGroup.rows.indexOf(pushServiceTypeUnifiedGatewayRow));
            });
            options.add(R.drawable.msg_retry, "up.graupel.net", () -> {
                NyaConfig.INSTANCE.getPushServiceTypeUnifiedGateway().setConfigString(UnifiedPushService.UP_GATEWAY_GRAUPEL);
                listAdapter.notifyItemChanged(cellGroup.rows.indexOf(pushServiceTypeUnifiedGatewayRow));
            });
            options.add(R.drawable.msg_retry, "up.00100111.de", () -> {
                NyaConfig.INSTANCE.getPushServiceTypeUnifiedGateway().setConfigString(UnifiedPushService.UP_GATEWAY_00100111);
                listAdapter.notifyItemChanged(cellGroup.rows.indexOf(pushServiceTypeUnifiedGatewayRow));
            });
            options.add(R.drawable.msg_retry, "gateway.unifiedpush.org", () -> {
                NyaConfig.INSTANCE.getPushServiceTypeUnifiedGateway().setConfigString(UnifiedPushService.UP_GATEWAY_OFFICIAL);
                listAdapter.notifyItemChanged(cellGroup.rows.indexOf(pushServiceTypeUnifiedGatewayRow));
            });
            addDefaultLongClickOptions(options, "general", position);
            showLongClickOptions(view, options);
            return true;
        } else if (a == customDoHRow) {
            showPresetDoHDialog();
            return true;
        }
        return false;
    }

    @Override
    public int getBaseGuid() {
        return 12000;
    }

    @Override
    public int getDrawable() {
        return R.drawable.msg_theme;
    }

    @Override
    public String getTitle() {
        return getString(R.string.General);
    }

    // impl ListAdapter
    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        protected View onCreateCustomViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == ConfigCellCustom.CUSTOM_ITEM_LiquidGlassAngle) {
                return new LiquidGlassSeekBar(mContext, true);
            } else if (viewType == ConfigCellCustom.CUSTOM_ITEM_LiquidGlassIntensity) {
                return new LiquidGlassSeekBar(mContext, false);
            }
            return null;
        }
    }

    private static class LiquidGlassSeekBar extends FrameLayout {
        private final SeekBarView bar;
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final boolean angle;

        LiquidGlassSeekBar(Context context, boolean angle) {
            super(context);
            this.angle = angle;
            setWillNotDraw(false);
            textPaint.setTextSize(AndroidUtilities.dp(14));
            bar = new SeekBarView(context);
            bar.setReportChanges(true);
            bar.setDelegate(new SeekBarView.SeekBarViewDelegate() {
                @Override
                public void onSeekBarDrag(boolean stop, float progress) {
                    if (angle) {
                        NyaConfig.INSTANCE.getLiquidGlassAngle().setConfigInt(Math.round(progress * 360f));
                    } else {
                        NyaConfig.INSTANCE.getLiquidGlassIntensity().setConfigInt(Math.round(progress * 150f));
                    }
                    invalidate();
                }

                @Override
                public void onSeekBarPressed(boolean pressed) {}
            });
            addView(bar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 38, Gravity.LEFT | Gravity.TOP, 12, 23, 52, 5));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            canvas.drawText(LocaleController.getString(angle ? R.string.LiquidGlassAngle : R.string.LiquidGlassIntensity), AndroidUtilities.dp(21), AndroidUtilities.dp(20), textPaint);
            textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteValueText));
            String value = angle ? NyaConfig.INSTANCE.getLiquidGlassAngle().Int() + "°" : NyaConfig.INSTANCE.getLiquidGlassIntensity().Int() + "%";
            canvas.drawText(value, getMeasuredWidth() - AndroidUtilities.dp(47), AndroidUtilities.dp(47), textPaint);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(66), MeasureSpec.EXACTLY));
            float value = angle ? NyaConfig.INSTANCE.getLiquidGlassAngle().Int() / 360f : NyaConfig.INSTANCE.getLiquidGlassIntensity().Int() / 150f;
            bar.setProgress(value);
        }
    }

    private void showPresetDoHDialog() {
        Context context = getParentActivity();
        if (context == null) return;

        List<DnsFactory.DohServer> servers = DnsFactory.PRESET_DOH_SERVERS;
        CharSequence[] items = new CharSequence[servers.size()];
        for (int i = 0; i < servers.size(); i++) {
            DnsFactory.DohServer s = servers.get(i);
            items[i] = s.getTitle() + "\n" + s.getUrl();
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(getString(R.string.PresetDoHServers));
        builder.setItems(items, (dialog, which) -> {
            if (which >= 0 && which < servers.size()) {
                String selectedUrl = servers.get(which).getUrl();
                String current = NyaConfig.customDoH.String().trim();
                String newV;
                if (current.isEmpty()) {
                    newV = selectedUrl;
                } else if (current.contains(selectedUrl)) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.done, selectedUrl).show();
                    return;
                } else {
                    newV = current + ", " + selectedUrl;
                }
                NyaConfig.customDoH.setConfigString(newV);
                if (listAdapter != null) {
                    listAdapter.notifyItemChanged(cellGroup.rows.indexOf(customDoHRow));
                }
                BulletinFactory.of(this).createSimpleBulletin(R.raw.done, selectedUrl).show();
            }
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void checkCustomDoHRows() {
        boolean useDoH = NyaConfig.dnsType.Int() == NyaConfig.DNS_TYPE_CUSTOM_DOH;
        if (listAdapter == null) {
            if (!useDoH) {
                cellGroup.rows.remove(customDoHRow);
            }
            return;
        }
        if (useDoH) {
            final int index = cellGroup.rows.indexOf(dnsTypeRow);
            if (!cellGroup.rows.contains(customDoHRow)) {
                cellGroup.rows.add(index + 1, customDoHRow);
                listAdapter.notifyItemInserted(index + 1);
            }
        } else {
            int customDoHRowIndex = cellGroup.rows.indexOf(customDoHRow);
            if (customDoHRowIndex != -1) {
                cellGroup.rows.remove(customDoHRow);
                listAdapter.notifyItemRemoved(customDoHRowIndex);
            }
        }
    }

    private void checkWebProxyRows() {
        boolean isCustom = NyaConfig.webProxyMode.Int() == NyaConfig.WEB_PROXY_MODE_CUSTOM;
        AbstractConfigCell[] customRows = new AbstractConfigCell[]{
                webProxyTypeRow,
                webProxyHostRow,
                webProxyPortRow,
                webProxyUserRow,
                webProxyPassRow
        };
        if (listAdapter == null) {
            if (!isCustom) {
                for (AbstractConfigCell row : customRows) {
                    cellGroup.rows.remove(row);
                }
            }
            return;
        }
        if (isCustom) {
            int insertIndex = cellGroup.rows.indexOf(webProxyModeRow);
            if (insertIndex != -1) {
                for (int i = 0; i < customRows.length; i++) {
                    AbstractConfigCell row = customRows[i];
                    if (!cellGroup.rows.contains(row)) {
                        cellGroup.rows.add(insertIndex + 1 + i, row);
                        listAdapter.notifyItemInserted(insertIndex + 1 + i);
                    }
                }
            }
        } else {
            for (AbstractConfigCell row : customRows) {
                int rowIndex = cellGroup.rows.indexOf(row);
                if (rowIndex != -1) {
                    cellGroup.rows.remove(row);
                    listAdapter.notifyItemRemoved(rowIndex);
                }
            }
        }
        addRowsToMap(cellGroup);
    }


    private void checkCustomTitleRows() {
        boolean useUserName = NyaConfig.INSTANCE.getCustomTitleUserName().Bool();
        if (listAdapter == null) {
            if (useUserName) {
                cellGroup.rows.remove(customTitleRow);
            }
            return;
        }
        if (!useUserName) {
            final int index = cellGroup.rows.indexOf(headerGeneral);
            if (!cellGroup.rows.contains(customTitleRow)) {
                cellGroup.rows.add(index + 1, customTitleRow);
                listAdapter.notifyItemInserted(index + 1);
            }
        } else {
            int rowIndex = cellGroup.rows.indexOf(customTitleRow);
            if (rowIndex != -1) {
                cellGroup.rows.remove(customTitleRow);
                listAdapter.notifyItemRemoved(rowIndex);
            }
        }
        addRowsToMap(cellGroup);
    }

    private void checkPushServiceTypeRows() {
        boolean useInApp = NyaConfig.INSTANCE.getPushServiceType().Int() == 0;
        boolean useUnified = NyaConfig.INSTANCE.getPushServiceType().Int() == 2;
        if (listAdapter == null) {
            if (!useInApp) {
                cellGroup.rows.remove(pushServiceTypeInAppDialogRow);
            }
            if (!useUnified) {
                cellGroup.rows.remove(pushServiceTypeUnifiedGatewayRow);
            }
            return;
        }
        if (useInApp) {
            final int index = cellGroup.rows.indexOf(pushServiceTypeRow);
            if (!cellGroup.rows.contains(pushServiceTypeInAppDialogRow)) {
                cellGroup.rows.add(index + 1, pushServiceTypeInAppDialogRow);
                listAdapter.notifyItemInserted(index + 1);
            }
        } else {
            int rowIndex = cellGroup.rows.indexOf(pushServiceTypeInAppDialogRow);
            if (rowIndex != -1) {
                cellGroup.rows.remove(pushServiceTypeInAppDialogRow);
                listAdapter.notifyItemRemoved(rowIndex);
            }
        }
        if (useUnified) {
            final int index = cellGroup.rows.indexOf(pushServiceTypeRow);
            if (!cellGroup.rows.contains(pushServiceTypeUnifiedGatewayRow)) {
                cellGroup.rows.add(index + 1, pushServiceTypeUnifiedGatewayRow);
                listAdapter.notifyItemInserted(index + 1);
            }
        } else {
            int rowIndex = cellGroup.rows.indexOf(pushServiceTypeUnifiedGatewayRow);
            if (rowIndex != -1) {
                cellGroup.rows.remove(pushServiceTypeUnifiedGatewayRow);
                listAdapter.notifyItemRemoved(rowIndex);
            }
        }
        addRowsToMap(cellGroup);
    }

    private void checkOpenArchiveOnPullRows() {
        boolean hideArchive = NyaConfig.INSTANCE.getHideArchive().Bool();
        if (listAdapter == null) {
            if (hideArchive) {
                cellGroup.rows.remove(openArchiveOnPullRow);
            }
            return;
        }
        if (!hideArchive) {
            final int index = cellGroup.rows.indexOf(hideArchiveRow);
            if (!cellGroup.rows.contains(openArchiveOnPullRow)) {
                cellGroup.rows.add(index, openArchiveOnPullRow);
                listAdapter.notifyItemInserted(index);
            }
        } else {
            int rowIndex = cellGroup.rows.indexOf(openArchiveOnPullRow);
            if (rowIndex != -1) {
                cellGroup.rows.remove(openArchiveOnPullRow);
                listAdapter.notifyItemRemoved(rowIndex);
            }
        }
        addRowsToMap(cellGroup);
    }

    private void checkMainTabsRows() {
        boolean hideBottomNavigationBar = NyaConfig.INSTANCE.getHideBottomNavigationBar().Bool();
        if (listAdapter == null) {
            if (hideBottomNavigationBar) {
                cellGroup.rows.remove(hideTitlesRow);
                cellGroup.rows.remove(hideContactsRow);
            }
            return;
        }
        boolean changed = false;
        if (!hideBottomNavigationBar) {
            if (!cellGroup.rows.contains(hideContactsRow)) {
                int index = cellGroup.rows.indexOf(hideBottomNavigationBarRow);
                cellGroup.rows.add(index, hideContactsRow);
                listAdapter.notifyItemInserted(index);
                changed = true;
            }
            if (!cellGroup.rows.contains(mainTabsLiquidGlassRow)) {
                int index = cellGroup.rows.indexOf(hideContactsRow);
                cellGroup.rows.add(index, mainTabsLiquidGlassRow);
                listAdapter.notifyItemInserted(index);
                changed = true;
            }
            if (!cellGroup.rows.contains(hideTitlesRow)) {
                int index = cellGroup.rows.indexOf(mainTabsLiquidGlassRow);
                cellGroup.rows.add(index, hideTitlesRow);
                listAdapter.notifyItemInserted(index);
                changed = true;
            }
        } else {
            int rowIndex = cellGroup.rows.indexOf(mainTabsLiquidGlassRow);
            if (rowIndex != -1) {
                cellGroup.rows.remove(mainTabsLiquidGlassRow);
                listAdapter.notifyItemRemoved(rowIndex);
                changed = true;
            }
            rowIndex = cellGroup.rows.indexOf(hideContactsRow);
            if (rowIndex != -1) {
                cellGroup.rows.remove(hideContactsRow);
                listAdapter.notifyItemRemoved(rowIndex);
                changed = true;
            }
            rowIndex = cellGroup.rows.indexOf(hideTitlesRow);
            if (rowIndex != -1) {
                cellGroup.rows.remove(hideTitlesRow);
                listAdapter.notifyItemRemoved(rowIndex);
                changed = true;
            }
        }
        if (changed) {
            addRowsToMap(cellGroup);
        }
    }

    private void checkQuickScheduleRows() {
        boolean enable = NyaConfig.INSTANCE.getEnableQuickSchedule().Bool();
        if (listAdapter == null) {
            if (!enable) {
                cellGroup.rows.remove(defaultScheduledTimeRow);
            }
            return;
        }
        if (enable) {
            final int index = cellGroup.rows.indexOf(enableQuickScheduleRow);
            if (index != -1 && !cellGroup.rows.contains(defaultScheduledTimeRow)) {
                cellGroup.rows.add(index + 1, defaultScheduledTimeRow);
                listAdapter.notifyItemInserted(index + 1);
            }
        } else {
            int rowIndex = cellGroup.rows.indexOf(defaultScheduledTimeRow);
            if (rowIndex != -1) {
                cellGroup.rows.remove(defaultScheduledTimeRow);
                listAdapter.notifyItemRemoved(rowIndex);
            }
        }
        addRowsToMap(cellGroup);
    }

    private boolean shouldShowPersian() {
        Locale locale = LocaleController.getInstance().getCurrentLocale();
        return locale != null && locale.getLanguage().equals("fa");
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

    private String formatCustomSavePathDetail(String rawValue) {
        String folderName = rawValue == null ? "" : rawValue.trim();
        if (NyaConfig.INSTANCE.getSaveToChatSubfolder().Bool()) {
            folderName = TextUtils.isEmpty(folderName) ? "<chat_name>" : folderName + File.separator + "<chat_name>";
        }
        return buildCustomSaveAbsolutePath(Environment.DIRECTORY_DOWNLOADS, folderName);
    }

    private String buildCustomSaveAbsolutePath(String directory, String folderName) {
        File root = Environment.getExternalStoragePublicDirectory(directory);
        if (TextUtils.isEmpty(folderName)) {
            return root.getAbsolutePath();
        }
        return new File(root, folderName).getAbsolutePath();
    }

    private boolean shouldShowCustomSavePathInputError(String input, String output) {
        if (TextUtils.isEmpty(input)) {
            return false;
        }
        String normalized = input.trim();
        if (normalized.isEmpty()) {
            return false;
        }
        return !normalized.equals(output);
    }

    private String sanitizeCustomSavePath(String input) {
        if (TextUtils.isEmpty(input)) {
            return "";
        }
        String normalized = input.trim();
        if (normalized.isEmpty()) {
            return "";
        }
        if (normalized.matches("^(?!\\.{1,2}$)[A-Za-z0-9._ -]{1,255}$")) {
            return normalized;
        }
        return (String) NyaConfig.customSavePath.defaultValue;
    }
}
