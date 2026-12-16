package top.nkbe.niagram.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.os.Environment;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsService;
import org.telegram.messenger.PushListenerController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UnifiedPushService;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UndoView;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import top.nkbe.niagram.utils.DnsFactory;
import top.nkbe.niagram.config.CellGroup;
import top.nkbe.niagram.config.cell.AbstractConfigCell;
import top.nkbe.niagram.config.cell.ConfigCellDivider;
import top.nkbe.niagram.config.cell.ConfigCellHeader;
import top.nkbe.niagram.config.cell.ConfigCellSelectBox;
import top.nkbe.niagram.config.cell.ConfigCellText;
import top.nkbe.niagram.config.cell.ConfigCellTextCheck;
import top.nkbe.niagram.config.cell.ConfigCellTextCheckIcon;
import top.nkbe.niagram.config.cell.ConfigCellTextDetail;
import top.nkbe.niagram.config.cell.ConfigCellTextInput;
import top.nkbe.niagram.config.cell.ConfigCellTextInput2;
import top.nkbe.niagram.helpers.remote.UpdateHelper;
import top.nkbe.niagram.utils.AndroidUtil;
import top.nkbe.niagram.config.NyaConfig;

@SuppressLint("RtlHardcoded")
@SuppressWarnings({"unused", "FieldCanBeLocal"})
public class NekoGeneralSettingsActivity extends BaseNekoXSettingsActivity {

    private BaseListAdapter listAdapter;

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
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuNews(), getString(R.string.NewsTitle), R.drawable.tabs_news_24));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuRecentChats(), getString(R.string.RecentChats), R.drawable.menu_recent));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuArchive(), getString(R.string.ArchivedChats), R.drawable.msg_archive));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuSavedMessages(), getString(R.string.SavedMessages), R.drawable.outline_saved_24));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuBookmarks(), getString(R.string.BookmarksManager), R.drawable.msg_fave));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowMenuSettings(), getString(R.string.Settings), R.drawable.msg_settings_old));
            }}))
    ));
    private final AbstractConfigCell hideAvatarTtlBadgeRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideAvatarTtlBadge()));
    private final AbstractConfigCell hideAvatarArrowBadgeRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideAvatarArrowBadge(), getString(R.string.HideAvatarArrowBadgeInfo)));
    private final AbstractConfigCell dividerDialogs = cellGroup.appendCell(new ConfigCellDivider());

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

    // Updates
    private final AbstractConfigCell headerUpdates = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.AppUpdates)));
    private final AbstractConfigCell checkUpdateOnLaunchRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getCheckUpdateOnLaunch(), getString(R.string.CheckUpdateOnLaunchNotice)));
    private final AbstractConfigCell autoUpdateChannelRow = cellGroup.appendCell(new ConfigCellSelectBox(
            "AutoCheckUpdateSwitch",
            NyaConfig.INSTANCE.getAutoUpdateChannel(),
            new String[]{
                    getString(R.string.AutoCheckUpdateRelease),
                    getString(R.string.AutoCheckUpdateBeta)
            },
            new int[]{
                    UpdateHelper.UPDATE_CHANNEL_RELEASE,
                    UpdateHelper.UPDATE_CHANNEL_BETA
            },
            null
    ));
    private final AbstractConfigCell checkUpdateNowRow = cellGroup.appendCell(new ConfigCellText("CheckUpdate", this::checkAppUpdateNow));
    private final AbstractConfigCell dividerUpdates = cellGroup.appendCell(new ConfigCellDivider());

    public NekoGeneralSettingsActivity() {
        int currentUpdateChannel = NyaConfig.INSTANCE.getAutoUpdateChannel().Int();
        if (currentUpdateChannel != UpdateHelper.UPDATE_CHANNEL_RELEASE && currentUpdateChannel != UpdateHelper.UPDATE_CHANNEL_BETA) {
            NyaConfig.INSTANCE.getAutoUpdateChannel().setConfigInt(UpdateHelper.UPDATE_CHANNEL_RELEASE);
        }
        if (!shouldShowPersian()) {
            cellGroup.rows.remove(usePersianCalendarRow);
            cellGroup.rows.remove(displayPersianCalendarByLatinRow);
        }

        checkCustomDoHRows();
        checkWebProxyRows();
        checkCustomTitleRows();
        checkPushServiceTypeRows();
        checkOpenArchiveOnPullRows();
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

        listAdapter = new BaseListAdapter(context);

        listView.setAdapter(listAdapter);

        setupDefaultListeners();

        // Cells: Set OnSettingChanged Callbacks
        cellGroup.callBackSettingsChanged = (key, newValue) -> {
            if (key.equals(NyaConfig.INSTANCE.getClownAvatarForBlockedUsers().getKey())) {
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
                ApplicationLoader.startPushService();
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getPushServiceTypeInAppDialog().getKey())) {
                ApplicationLoader.startPushService();
                NotificationsService.updateNotification(getParentActivity() != null ? getParentActivity() : ApplicationLoader.applicationContext);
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
            } else if (key.equals(NyaConfig.INSTANCE.getHideArchive().getKey())) {
                checkOpenArchiveOnPullRows();
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getDisableBotOpenButton().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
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
            } else if (key.equals(NyaConfig.INSTANCE.getDisableDialogsFloatingButton().getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getSaveToChatSubfolder().getKey())) {
                listAdapter.notifyItemChanged(cellGroup.rows.indexOf(customSavePathRow));
            } else if (key.equals(NyaConfig.INSTANCE.getHideDialogsSearchField().getKey())
                    || key.equals(NyaConfig.INSTANCE.getHideFolderTabsShadow().getKey())
                    || key.equals(NyaConfig.INSTANCE.getMoveDialogsSearchToMenu().getKey())) {
                parentLayout.rebuildFragments(0);
            } else if (key.equals(NyaConfig.INSTANCE.getEnableQuickSchedule().getKey())) {
                checkQuickScheduleRows();
            } else if (key.equals(NyaConfig.verifySelf.getKey())) {
                parentLayout.rebuildFragments(0);
            } else if (key.equals(NyaConfig.INSTANCE.getCheckUpdateOnLaunch().getKey())) {
                boolean enabled = (boolean) newValue;
                if (enabled && NyaConfig.INSTANCE.getAutoUpdateChannel().Int() == UpdateHelper.UPDATE_OFF) {
                    NyaConfig.INSTANCE.getAutoUpdateChannel().setConfigInt(UpdateHelper.UPDATE_CHANNEL_RELEASE);
                    if (listAdapter != null) {
                        int idx = cellGroup.rows.indexOf(autoUpdateChannelRow);
                        if (idx >= 0) {
                            listAdapter.notifyItemChanged(idx);
                        }
                    }
                } else if (!enabled) {
                    UpdateHelper.cleanAppUpdate();
                }
            } else if (key.equals(NyaConfig.INSTANCE.getAutoUpdateChannel().getKey())) {
                UpdateHelper.cleanAppUpdate();
            }
        };

        return superView;
    }

    private void checkAppUpdateNow() {
        Activity activity = getParentActivity();
        if (activity == null) {
            return;
        }
        if (activity instanceof LaunchActivity) {
            AlertDialog progressDialog = new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER);
            progressDialog.setCanCancel(true);
            Browser.Progress progress = new Browser.Progress(
                    () -> {
                        try {
                            if (!activity.isFinishing() && !activity.isDestroyed() && !progressDialog.isShowing()) {
                                progressDialog.show();
                            }
                        } catch (Exception ignored) {
                        }
                    },
                    () -> {
                        try {
                            if (progressDialog.isShowing()) {
                                progressDialog.dismiss();
                            }
                        } catch (Exception ignored) {
                        }
                    }
            );
            ((LaunchActivity) activity).checkAppUpdate(true, progress);
        } else {
            Browser.openUrl(activity, "tg://update");
        }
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
