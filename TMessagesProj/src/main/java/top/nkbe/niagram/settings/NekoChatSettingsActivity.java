package top.nkbe.niagram.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeDescription;
import org.telegram.ui.Cells.CheckBoxCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextCheckCell2;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.ActionButtonStyle;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SeekBarView;
import org.telegram.ui.Components.TextStyleSpan;
import org.telegram.ui.Components.TypefaceSpan;
import org.telegram.ui.Components.UndoView;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProviderThemed;
import org.telegram.utils.glass.GlassEngine;
import org.telegram.utils.glass.source.GlassSource;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourceWrapped;
import org.telegram.ui.Components.chat.WallpaperBitmapProvider;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import kotlin.Unit;
import top.nkbe.niagram.config.CellGroup;
import top.nkbe.niagram.config.cell.AbstractConfigCell;
import top.nkbe.niagram.config.cell.ConfigCellCheckBox;
import top.nkbe.niagram.config.cell.ConfigCellCustom;
import top.nkbe.niagram.config.cell.ConfigCellDivider;
import top.nkbe.niagram.config.cell.ConfigCellHeader;
import top.nkbe.niagram.config.cell.ConfigCellSelectBox;
import top.nkbe.niagram.config.cell.ConfigCellTextCheck;
import top.nkbe.niagram.config.cell.ConfigCellTextCheck2;
import top.nkbe.niagram.config.cell.ConfigCellTextCheckIcon;
import top.nkbe.niagram.config.cell.ConfigCellTextInput;
import top.nkbe.niagram.config.cell.InputAnimationStrengthSeekBar;
import top.nkbe.niagram.helpers.ChatsHelper;
import top.nkbe.niagram.helpers.GlassConfigHelper;
import top.nkbe.niagram.helpers.TranscribeHelper;
import top.nkbe.niagram.helpers.remote.EmojiHelper;
import top.nkbe.niagram.ui.PopupBuilder;
import top.nkbe.niagram.ui.cells.EmojiSetCell;
import top.nkbe.niagram.ui.cells.StickerSizePreviewMessagesCell;
import top.nkbe.niagram.config.NyaConfig;
import xyz.nextalone.nagram.helper.DoubleTap;

@SuppressLint("RtlHardcoded")
@SuppressWarnings({"unused", "FieldCanBeLocal"})
public class NekoChatSettingsActivity extends BaseNekoXSettingsActivity implements NotificationCenter.NotificationCenterDelegate, EmojiHelper.EmojiPacksLoadedListener {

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
        return "chat";
    }

    private final CellGroup cellGroup = new CellGroup(this);

    // Input Bar
    private final AbstractConfigCell headerInputBar = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.InputBar)));
    private final AbstractConfigCell inputBarPreviewRow = cellGroup.appendCell(new ConfigCellCustom("InputBarPreview", ConfigCellCustom.CUSTOM_ITEM_InputBarPreview, false));
    private final AbstractConfigCell iosButtonPlacementRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getIosButtonPlacement()));
    private final AbstractConfigCell iosInputAppearanceRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getIosInputAppearance()));
    private final AbstractConfigCell compactInputSizeRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getCompactInputSize()));
    private final AbstractConfigCell chatActivityNavbarTransparentRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getChatActivityNavbarTransparent()));
    private final AbstractConfigCell actionButtonStyleRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getActionButtonStyle(), new String[]{
            getString(R.string.ActionButtonStyleAccent),
            getString(R.string.ActionButtonStyleNeutral),
            getString(R.string.ActionButtonStyleWhite)
    }, new int[]{
            ActionButtonStyle.ACCENT,
            ActionButtonStyle.NEUTRAL,
            ActionButtonStyle.WHITE
    }, null));
    private final AbstractConfigCell inputTextAnimationsRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getInputTextAnimations()));
    private final AbstractConfigCell inputAnimationStrengthRow = cellGroup.appendCell(new ConfigCellCustom("InputAnimationStrength", ConfigCellCustom.CUSTOM_ITEM_InputAnimationStrength, true));
    private final AbstractConfigCell dividerInputBar = cellGroup.appendCell(new ConfigCellDivider());

    // Sticker Size
    private final AbstractConfigCell headerStickerSize = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.StickerSize)));
    private final AbstractConfigCell stickerSizeRow = cellGroup.appendCell(new ConfigCellCustom("StickerSize", ConfigCellCustom.CUSTOM_ITEM_StickerSize, false));
    private final AbstractConfigCell showTimeHintRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTimeHint()));
    private final AbstractConfigCell hideTimeForStickerRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.hideTimeForSticker));
    private final AbstractConfigCell disableReplyBackgroundRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getMessageColoredBackground()));
    private final AbstractConfigCell dividerStickerSize = cellGroup.appendCell(new ConfigCellDivider());

    // Chats
    private final AbstractConfigCell headerChats = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.Chat)));
    private final AbstractConfigCell hideChatHeaderVerifiedBadgeRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideChatHeaderVerifiedBadge()));
    private final AbstractConfigCell hideChatHeaderConnectionStateRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideChatHeaderConnectionState()));
    private final AbstractConfigCell hideChatSearchIconRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideChatSearchIcon()));
    private final AbstractConfigCell hideBotSubtitleRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideBotSubtitle(), getString(R.string.HideBotSubtitleNotice)));
    private final AbstractConfigCell hideBotInfoRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideBotInfo(), getString(R.string.HideBotInfoNotice)));
    private final AbstractConfigCell hideBotInfoMediaRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideBotInfoMedia(), getString(R.string.HideBotInfoMediaNotice)));
    private final AbstractConfigCell hideFloatingDateRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideFloatingDate()));
    private final AbstractConfigCell hideMessageTimeRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideMessageTime()));
    private final AbstractConfigCell hideMessageViewsRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideMessageViews()));
    private final AbstractConfigCell hideMessageForwardsRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideMessageForwards()));
    private final AbstractConfigCell hideMessageStatusToggleRow = cellGroup.appendCell(new ConfigCellTextCheck2("HideMessageStatusGroup", getString(R.string.HideMessageStatusGroup), new ArrayList<>() {{
        add(new ConfigCellCheckBox(NyaConfig.INSTANCE.getHideMessageSentCheck()));
        add(new ConfigCellCheckBox(NyaConfig.INSTANCE.getHideMessageSendStatus()));
    }}, null));
    ArrayList<ConfigCellCheckBox> hideMessageStatusRows = ((ConfigCellTextCheck2) hideMessageStatusToggleRow).getCheckBox();
    private final AbstractConfigCell emojiSetsRow = cellGroup.appendCell(new ConfigCellCustom("EmojiSets", ConfigCellCustom.CUSTOM_ITEM_EmojiSet, true));
    private final AbstractConfigCell premiumElementsToggleRow = cellGroup.appendCell(new ConfigCellTextCheck2("PremiumElements", getString(R.string.PremiumElements), new ArrayList<>() {{
        add(new ConfigCellCheckBox(NyaConfig.INSTANCE.getPremiumItemEmojiStatus()));
        add(new ConfigCellCheckBox(NyaConfig.INSTANCE.getPremiumItemEmojiInReplies()));
        add(new ConfigCellCheckBox(NyaConfig.INSTANCE.getPremiumItemCustomColorInReplies()));
        add(new ConfigCellCheckBox(NyaConfig.INSTANCE.getPremiumItemCustomWallpaper()));
        add(new ConfigCellCheckBox(NyaConfig.INSTANCE.getPremiumItemVideoAvatar()));
        add(new ConfigCellCheckBox(NyaConfig.INSTANCE.getPremiumItemStarInReactions()));
        add(new ConfigCellCheckBox(NyaConfig.INSTANCE.getPremiumItemStickerEffects()));
        add(new ConfigCellCheckBox(NyaConfig.INSTANCE.getPremiumItemBoosts()));
    }}, null));
    ArrayList<ConfigCellCheckBox> premiumElementsRows = ((ConfigCellTextCheck2) premiumElementsToggleRow).getCheckBox();
    private final AbstractConfigCell unreadBadgeOnBackButton = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.unreadBadgeOnBackButton));
    private final AbstractConfigCell sendCommentAfterForwardRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.sendCommentAfterForward));
    private final AbstractConfigCell showForwardTextEditRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowForwardTextEdit()));
    private final AbstractConfigCell useChatAttachMediaMenuRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.useChatAttachMediaMenu, getString(R.string.UseChatAttachEnterMenuNotice)));
    private final AbstractConfigCell embedFixerRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getEmbedFixerEnabled(), getString(R.string.EmbedFixerNotice)));
    private final AbstractConfigCell embedFixerXRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getEmbedFixerX(), "x.com / twitter.com → fxtwitter.com"));
    private final AbstractConfigCell embedFixerInstagramRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getEmbedFixerInstagram(), "instagram.com → oginstagram.com"));
    private final AbstractConfigCell embedFixerPixivRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getEmbedFixerPixiv(), "pixiv.net → phixiv.net"));
    private final AbstractConfigCell embedFixerRedditRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getEmbedFixerReddit(), getString(R.string.EmbedFixerRedditNotice)));
    private final AbstractConfigCell cleanTrackingParamsRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getCleanTrackingParams(), getString(R.string.CleanTrackingParamsNotice)));
    private final AbstractConfigCell disableLinkPreviewByDefaultRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.disableLinkPreviewByDefault));
    private final AbstractConfigCell deleteChatForBothSidesRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDeleteChatForBothSides()));
    private final AbstractConfigCell showMessageIDRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowMessageID()));
    private final AbstractConfigCell hideReadReceiptsLocallyRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideReadReceiptsLocally(), getString(R.string.HideReadReceiptsLocallyNotice)));
    private final AbstractConfigCell useIosSoundsRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.useIosSounds, getString(R.string.UseIosSoundsNotice)));
    private final AbstractConfigCell showSeconds = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.showSeconds));
    private final AbstractConfigCell showEditedIconRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowEditedIcon()));
    private final AbstractConfigCell customEditedMessageRow = cellGroup.appendCell(new ConfigCellTextInput(null, NyaConfig.INSTANCE.getCustomEditedMessage(), "", null));
    private final AbstractConfigCell dateOfForwardMsgRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDateOfForwardedMsg()));
    private final AbstractConfigCell showVoteCountBeforeVoteRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowVoteCountBeforeVote()));
    private final AbstractConfigCell showFullAboutRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowFullAbout()));
    private final AbstractConfigCell showGroupMemberJoinDateRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowGroupMemberJoinDate(), getString(R.string.ShowGroupMemberJoinDateNotice)));
    private final AbstractConfigCell autoReactionDetectRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getAutoReactionDetect(), getString(R.string.AutoReactionDetectNotice)));
    private final AbstractConfigCell disableTrendingRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.disableTrending));
    private final AbstractConfigCell hideFeaturedStickersAndEmojiRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.hideFeaturedStickersAndEmoji, getString(R.string.HideFeaturedStickersAndEmojiNotice)));
    private final AbstractConfigCell disableGlobalSearchRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.disableGlobalSearch));
    private final AbstractConfigCell disableZalgoSymbolsRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getZalgoFilter(), getString(R.string.ZalgoFilterNotice)));
    private final AbstractConfigCell showOnlineStatusRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowOnlineStatus(), getString(R.string.ShowOnlineStatusNotice)));
    private final AbstractConfigCell leftButtonActionRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getLeftBottomButton(), new String[]{
            getString(R.string.Reply),
            getString(R.string.AddToSavedMessages),
            getString(R.string.DirectShare),
            getString(R.string.SelectBetween),
            getString(R.string.NoCaptionForward),
            getString(R.string.NoQuoteForward),
    }, new int[]{
            ChatsHelper.LEFT_BUTTON_REPLY,
            ChatsHelper.LEFT_BUTTON_SAVE_MESSAGE,
            ChatsHelper.LEFT_BUTTON_DIRECT_SHARE,
            ChatsHelper.LEFT_BUTTON_SELECT_BETWEEN,
            ChatsHelper.LEFT_BUTTON_NOCAPTION,
            ChatsHelper.LEFT_BUTTON_NOQUOTE,
    }, null));
    private final AbstractConfigCell markdownParserRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getMarkdownParser(), new String[]{
            getString(R.string.Official),
            "Nekogram",
    }, null));
    private final AbstractConfigCell dividerChats = cellGroup.appendCell(new ConfigCellDivider());

    // Double Tap
    private final AbstractConfigCell headerDoubleTap = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.DoubleTapAction)));
    private final AbstractConfigCell doubleTapActionRow = cellGroup.appendCell(new ConfigCellCustom("DoubleTapIncoming", CellGroup.ITEM_TYPE_TEXT_SETTINGS_CELL, true));
    private final AbstractConfigCell doubleTapActionOutRow = cellGroup.appendCell(new ConfigCellCustom("DoubleTapOutgoing", CellGroup.ITEM_TYPE_TEXT_SETTINGS_CELL, true));
    private final AbstractConfigCell dividerDoubleTap = cellGroup.appendCell(new ConfigCellDivider());

    // Camera
    private final AbstractConfigCell headerCamera = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.CameraSettings)));
    private final AbstractConfigCell disableInstantCameraRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.disableInstantCamera));
    private final AbstractConfigCell cameraInVideoMessages = cellGroup.appendCell(new ConfigCellSelectBox("CameraInVideoMessages", NyaConfig.INSTANCE.getCameraInVideoMessages(), new String[]{
            getString(R.string.CameraInVideoMessagesFront),
            getString(R.string.CameraInVideoMessagesRear),
            getString(R.string.CameraInVideoMessagesAsk)
    }, null));
    private final AbstractConfigCell dividerCamera = cellGroup.appendCell(new ConfigCellDivider());

    // Media
    private final AbstractConfigCell headerMedia = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.MediaSettings)));
    private final AbstractConfigCell defaultHlsVideoQualityRow = cellGroup.appendCell(new ConfigCellSelectBox("DefaultHlsVideoQuality", NyaConfig.INSTANCE.getDefaultHlsVideoQuality(), new String[]{
            getString(R.string.DefaultHlsVideoQualityAuto),
            getString(R.string.DefaultHlsVideoQualityOriginal),
            getString(R.string.DefaultHlsVideoQualityHigh),
            getString(R.string.DefaultHlsVideoQualityMedium),
            getString(R.string.DefaultHlsVideoQualityLow),
    }, null));
    private final AbstractConfigCell preferH264VideoRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getPreferH264Video()));
    private final AbstractConfigCell showSmallGifRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowSmallGIF()));
    private final AbstractConfigCell alwaysSendVideosInHDRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getAlwaysSendVideosInHD()));
    private final AbstractConfigCell takeGIFasVideoRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.takeGIFasVideo));
    private final AbstractConfigCell autoPauseVideoRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.autoPauseVideo, getString(R.string.AutoPauseVideoAbout)));
    private final AbstractConfigCell disablePreviewVideoSoundShortcutRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisablePreviewVideoSoundShortcut(), getString(R.string.DisablePreviewVideoSoundShortcutNotice)));
    private final AbstractConfigCell dontAutoPlayNextVoiceRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDontAutoPlayNextVoice()));
    private final AbstractConfigCell showSpoilersDirectlyRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.showSpoilersDirectly));
    private final AbstractConfigCell scrollToSeenPhotoOnCloseRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getScrollToSeenPhotoOnClose()));
    private final AbstractConfigCell dividerMedia = cellGroup.appendCell(new ConfigCellDivider());

    // Stickers
    private final AbstractConfigCell headerSticker = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.StickerSettings)));
    private final AbstractConfigCell dontSendGreetingStickerRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.dontSendGreetingSticker));
    private final AbstractConfigCell hideGroupStickerRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.hideGroupSticker));
    private final AbstractConfigCell maxRecentStickerCountRow = cellGroup.appendCell(new ConfigCellCustom("maxRecentStickerCount", CellGroup.ITEM_TYPE_TEXT_SETTINGS_CELL, true));
    private final AbstractConfigCell dividerSticker = cellGroup.appendCell(new ConfigCellDivider());

    // Transcribe
    private final AbstractConfigCell headerTranscribe = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.PremiumPreviewVoiceToText)));
    private final AbstractConfigCell transcribeProviderRow = cellGroup.appendCell(new ConfigCellSelectBox("TranscribeProviderShort", NyaConfig.INSTANCE.getTranscribeProvider(), new String[]{
            getString(R.string.TranscribeProviderAuto),
            getString(R.string.TelegramPremium),
            getString(R.string.TranscribeProviderWorkersAI),
            getString(R.string.TranscribeProviderGemini),
            getString(R.string.TranscribeProviderOpenAI),
    }, null));
    private final AbstractConfigCell transcribeProviderCfCredentialsRow = cellGroup.appendCell(new ConfigCellCustom("CloudflareCredentials", CellGroup.ITEM_TYPE_TEXT_SETTINGS_CELL, true));
    private final AbstractConfigCell transcribeProviderGeminiApiKeyRow = cellGroup.appendCell(new ConfigCellCustom("LlmProviderGeminiKey", CellGroup.ITEM_TYPE_TEXT_SETTINGS_CELL, true));
    private final AbstractConfigCell transcribeProviderOpenAiRow = cellGroup.appendCell(new ConfigCellCustom("TranscribeProviderOpenAI", CellGroup.ITEM_TYPE_TEXT_SETTINGS_CELL, true));
    private final AbstractConfigCell dividerTranscribe = cellGroup.appendCell(new ConfigCellDivider());

    // MenuAndButtons
    private final AbstractConfigCell headerMenuAndButtons = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.MenuAndButtons)));
    private final AbstractConfigCell chatMenuRow = cellGroup.appendCell(new ConfigCellTextCheckIcon(null, "ChatMenu", null, R.drawable.menu_chats, false, () ->
            showDialog(showConfigMenuWithIconAlert(this, R.string.ChatMenu, new ArrayList<>() {{
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShortcutsAdministrators(), getString(R.string.ChannelAdministrators), R.drawable.msg_admins));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShortcutsRecentActions(), getString(R.string.EventLog), R.drawable.msg_log));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShortcutsStatistics(), getString(R.string.Statistics), R.drawable.msg_stats));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShortcutsPermissions(), getString(R.string.ChannelPermissions), R.drawable.msg_permissions));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShortcutsMembers(), getString(R.string.GroupMembers), R.drawable.msg_groups, true));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatMenuItemBoostGroup(), getString(R.string.BoostingBoostGroupMenu), R.drawable.boost_channel_solar));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatMenuItemLinkedChat(), getString(R.string.LinkedGroupChat), R.drawable.msg_discussion));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatMenuItemToBeginning(), getString(R.string.ToTheBeginning), R.drawable.ic_upward));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatMenuItemGoToMessage(), getString(R.string.ToTheMessage), R.drawable.msg_go_up));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatMenuItemMyRecentMessages(), getString(R.string.MyRecentMessages), R.drawable.menu_recent));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatMenuItemHideTitle(), getString(R.string.HideTitle), R.drawable.hide_title));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatMenuItemViewDeleted(), getString(R.string.ViewDeleted), R.drawable.msg_view_file));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatMenuItemClearDeleted(), getString(R.string.ClearDeleted), R.drawable.msg_clear));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatMenuItemDeleteOwnMessages(), getString(R.string.DeleteAllFromSelf), R.drawable.msg_delete));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatMenuItemLockChat(), getString(R.string.LockChat), R.drawable.baseline_lock_24));
            }}))
    ));
    private final AbstractConfigCell collapseChatMenuNiagramRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getCollapseChatMenuNiagram(), getString(R.string.CollapseChatMenuNiagramDetail)));
    private final AbstractConfigCell messageMenuRow = cellGroup.appendCell(new ConfigCellTextCheckIcon(null, "MessageMenu", null, R.drawable.msg_list, false, () ->
            showDialog(showConfigMenuWithIconAlert(this, R.string.MessageMenu, new ArrayList<>() {{
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowReactions(), R.drawable.msg_reactions2));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowReplyInPrivate(), R.drawable.menu_reply));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowCopyLink(), R.drawable.msg_link));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowCopyFrame(), getString(R.string.CopyVideoFrame), R.drawable.msg_copy_photo));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowCopyPhoto(), R.drawable.msg_copy_photo));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowCopyAsSticker(), R.drawable.msg_copy_photo));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowAddToStickers(), R.drawable.msg_sticker));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowAddToFavorites(), R.drawable.msg_fave));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowNoQuoteForward(), R.drawable.msg_forward_noquote));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowSetReminder(), R.drawable.msg_calendar2));
                add(new ConfigCellTextCheckIcon(NyaConfig.showAddToSavedMessages, getString(R.string.AddToSavedMessages), R.drawable.msg_saved));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowAddToBookmark(), getString(R.string.AddBookmark), R.drawable.msg_fave));
                add(new ConfigCellTextCheckIcon(NyaConfig.showRepeat, getString(R.string.Repeat), R.drawable.msg_repeat));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowRepeatAsCopy(), R.drawable.msg_repeat));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowForceForward(), getString(R.string.ForceForward), R.drawable.msg_forward));
                add(new ConfigCellTextCheckIcon(NyaConfig.showDeleteDownloadedFile, getString(R.string.DeleteDownloadedFile), R.drawable.msg_clear));
                add(new ConfigCellTextCheckIcon(NyaConfig.showViewHistory, getString(R.string.ViewHistory), R.drawable.menu_recent));
                add(new ConfigCellTextCheckIcon(NyaConfig.showTranslate, getString(R.string.Translate), R.drawable.msg_translate));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getShowTranslateMessageLLM(), R.drawable.magic_stick_solar));
                add(new ConfigCellTextCheckIcon(NyaConfig.showShareMessages, getString(R.string.ShareMessages), R.drawable.msg_shareout));
                add(new ConfigCellTextCheckIcon(NyaConfig.showMessageHide, getString(R.string.Hide), R.drawable.msg_disable));
                add(new ConfigCellTextCheckIcon(NyaConfig.showReport, getString(R.string.ReportChat), R.drawable.msg_report));
                add(new ConfigCellTextCheckIcon(NyaConfig.showAdminActions, getString(R.string.EditAdminRights), R.drawable.profile_admin));
                add(new ConfigCellTextCheckIcon(NyaConfig.showChangePermissions, getString(R.string.ChangePermissions), R.drawable.msg_permissions));
                add(new ConfigCellTextCheckIcon(NyaConfig.showMessageDetails, getString(R.string.MessageDetails), R.drawable.msg_info));
            }}))
    ));
    private final AbstractConfigCell mediaViewerMenuRow = cellGroup.appendCell(new ConfigCellTextCheckIcon(null, "MediaViewerMenu", null, R.drawable.msg_photos, false, () ->
            showDialog(showConfigMenuWithIconAlert(this, R.string.MediaViewerMenu, new ArrayList<>() {{
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getMediaViewerMenuItemForward(), getString(R.string.Forward), R.drawable.msg_forward));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getMediaViewerMenuItemNoQuoteForward(), getString(R.string.NoQuoteForward), R.drawable.msg_forward_noquote));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getMediaViewerMenuItemCopyFrame(), getString(R.string.CopyVideoFrame), R.drawable.msg_copy_photo));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getMediaViewerMenuItemCopyPhoto(), getString(R.string.CopyPhoto), R.drawable.msg_copy_photo));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getMediaViewerMenuItemSetProfilePhoto(), getString(R.string.SetProfilePhoto), R.drawable.msg_openprofile));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getMediaViewerMenuItemScanQRCode(), getString(R.string.ScanQRCode), R.drawable.msg_qrcode));
            }}))
    ));
    private final AbstractConfigCell actionBarButtonRow = cellGroup.appendCell(new ConfigCellTextCheckIcon(null, "ActionBarButtons", null, R.drawable.msg_media, false, () ->
            showDialog(showConfigMenuWithIconAlert(this, R.string.ActionBarButtons, new ArrayList<>() {{
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getActionBarButtonReply(), R.drawable.menu_reply));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getActionBarButtonEdit(), R.drawable.msg_edit));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getActionBarButtonSelectBetween(), R.drawable.ic_select_between));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getActionBarButtonCopy(), R.drawable.msg_copy));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getActionBarButtonForward(), R.drawable.msg_forward_noquote));
            }}))
    ));
    private final AbstractConfigCell defaultDeleteMenuRow = cellGroup.appendCell(new ConfigCellTextCheckIcon(null, "DefaultDeleteMenu", null, R.drawable.msg_admins, false, () -> {
        if (getParentActivity() == null) return;
        showDialog(showConfigMenuAlert(getParentActivity(), NyaConfig.INSTANCE.getDefaultDeleteMenu().getKey(), new ArrayList<>() {{
            add(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDefaultDeleteMenuBanUsers()));
            add(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDefaultDeleteMenReportSpam()));
            add(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDefaultDeleteMenuDeleteAll()));
            add(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDefaultDeleteMenuDoActionsInCommonGroups()));
        }}));
    }));

    @SuppressLint("NotifyDataSetChanged")
    private final AbstractConfigCell textStyleRow = cellGroup.appendCell(new ConfigCellTextCheckIcon(null, "TextStyle", null, R.drawable.msg_photo_text_framed3, false, () -> {
        if (getParentActivity() == null) return;
        Context ctx = getParentActivity();
        record Item(String key, CharSequence title, ConfigCellTextCheck bind) {
        }
        ArrayList<Item> items = new ArrayList<>();
        SpannableStringBuilder sb;
        items.add(new Item("translate", getString(R.string.TranslateMessage), new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextTranslate(), null, getString(R.string.TranslateMessage))));
        sb = new SpannableStringBuilder(getString(R.string.Bold));
        sb.setSpan(new TypefaceSpan(AndroidUtilities.bold()), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        items.add(new Item("bold", sb, new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextBold(), null, sb)));
        sb = new SpannableStringBuilder(getString(R.string.Italic));
        sb.setSpan(new TypefaceSpan(AndroidUtilities.getTypeface("fonts/ritalic.ttf")), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        items.add(new Item("italic", sb, new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextItalic(), null, sb)));
        sb = new SpannableStringBuilder(getString(R.string.Mono));
        sb.setSpan(new TypefaceSpan(Typeface.MONOSPACE), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        items.add(new Item("mono", sb, new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextMono(), null, sb)));
        sb = new SpannableStringBuilder(getString(R.string.MonoCode));
        sb.setSpan(new TypefaceSpan(Typeface.MONOSPACE), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        items.add(new Item("code", sb, new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextMonoCode(), null, sb)));
        sb = new SpannableStringBuilder(getString(R.string.Strike));
        TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun();
        run.flags |= TextStyleSpan.FLAG_STYLE_STRIKE;
        sb.setSpan(new TextStyleSpan(run), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        items.add(new Item("strike", sb, new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextStrikethrough(), null, sb)));
        sb = new SpannableStringBuilder(getString(R.string.Underline));
        run = new TextStyleSpan.TextStyleRun();
        run.flags |= TextStyleSpan.FLAG_STYLE_UNDERLINE;
        sb.setSpan(new TextStyleSpan(run), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        items.add(new Item("underline", sb, new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextUnderline(), null, sb)));
        items.add(new Item("quote", getString(R.string.Quote), new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextQuote(), null, getString(R.string.Quote))));
        items.add(new Item("spoiler", getString(R.string.Spoiler), new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextSpoiler(), null, getString(R.string.Spoiler))));
        items.add(new Item("link", getString(R.string.CreateLink), new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextCreateLink(), null, getString(R.string.CreateLink))));
        items.add(new Item("mention", getString(R.string.CreateMention), new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextCreateMention(), null, getString(R.string.CreateMention))));
        items.add(new Item("date", getString(R.string.FormattedDate), new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextCreateDate(), null, getString(R.string.FormattedDate))));
        items.add(new Item("regular", getString(R.string.Regular), new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowTextRegular(), null, getString(R.string.Regular))));

        // recover saved order
        String orderStr = NyaConfig.INSTANCE.getTextStyleOrder().String();
        ArrayList<Item> ordered = new ArrayList<>();
        if (!TextUtils.isEmpty(orderStr)) {
            String[] keys = orderStr.split(",");
            for (String k : keys) {
                for (Item it : items) {
                    if (it.key.equals(k) && !ordered.contains(it)) ordered.add(it);
                }
            }
            for (Item it : items) {
                if (!ordered.contains(it)) ordered.add(it);
            }
        } else {
            ordered.addAll(items);
        }

        RecyclerView rv = new RecyclerView(ctx);
        rv.setLayoutManager(new LinearLayoutManager(ctx, LinearLayoutManager.VERTICAL, false));
        class VH extends RecyclerView.ViewHolder {
            final TextCheckCell cell;

            VH(TextCheckCell c) {
                super(c);
                cell = c;
            }
        }

        class Adapter extends RecyclerView.Adapter<VH> {
            final ArrayList<Item> data;

            Adapter(ArrayList<Item> d) {
                data = d;
            }

            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                TextCheckCell c = new TextCheckCell(ctx);
                c.setBackground(Theme.getSelectorDrawable(false));
                return new VH(c);
            }

            @Override
            public void onBindViewHolder(VH holder, int position) {
                Item it = data.get(position);
                holder.cell.setTextAndCheck(it.title, it.bind.getBindConfig().Bool(), false);
                holder.cell.setOnClickListener(v -> {
                    int pos = holder.getAdapterPosition();
                    if (pos < 0 || pos >= data.size()) {
                        return;
                    }
                    Item ii = data.get(pos);
                    ii.bind.getBindConfig().toggleConfigBool();
                    holder.cell.setChecked(ii.bind.getBindConfig().Bool());
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                });
            }

            @Override
            public int getItemCount() {
                return data.size();
            }
        }
        Adapter adapter = new Adapter(ordered);
        rv.setAdapter(adapter);

        ItemTouchHelper helper = new ItemTouchHelper(new ItemTouchHelper.Callback() {
            @Override
            public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
            }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
                int from = viewHolder.getAdapterPosition();
                int to = target.getAdapterPosition();
                Item it = ordered.remove(from);
                ordered.add(to, it);
                adapter.notifyItemMoved(from, to);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }
        });
        helper.attachToRecyclerView(rv);

        AlertDialog.Builder builder = new AlertDialog.Builder(ctx);
        builder.setTitle(getString(R.string.TextStyle));
        builder.setView(rv);
        builder.setPositiveButton(getString(R.string.OK), (d, which) -> {
            // save order
            StringBuilder sbOrder = new StringBuilder();
            for (int i = 0; i < ordered.size(); i++) {
                if (i > 0) sbOrder.append(",");
                sbOrder.append(ordered.get(i).key);
            }
            NyaConfig.INSTANCE.getTextStyleOrder().setConfigString(sbOrder.toString());
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        builder.setNeutralButton(getString(R.string.Reset), (d, which) -> {
            String def = "translate,bold,italic,mono,code,strike,underline,quote,spoiler,link,mention,date,regular";
            NyaConfig.INSTANCE.getTextStyleOrder().setConfigString(def);
            ordered.clear();
            String[] keys = def.split(",");
            for (String k : keys) {
                for (Item it : items) {
                    if (it.key.equals(k) && !ordered.contains(it)) ordered.add(it);
                }
            }
            for (Item it : items) {
                if (!ordered.contains(it)) ordered.add(it);
            }
            adapter.notifyDataSetChanged();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
        });
        builder.create().show();
    }));
    private final AbstractConfigCell chatAttachMenuRow = cellGroup.appendCell(new ConfigCellTextCheckIcon(null, "ChatAttachMenu", null, R.drawable.msg_sendfile, false, () ->
            showDialog(showConfigMenuWithIconAlert(this, R.string.ChatAttachMenu, new ArrayList<>() {{
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatAttachShowDocument(), getString(R.string.ChatDocument), R.drawable.msg_sendfile));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatAttachShowMoney(), getString(R.string.WalletAttachMoney), R.drawable.msg_gift_premium));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatAttachShowLocation(), getString(R.string.ChatLocation), R.drawable.msg_location));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatAttachShowRich(), getString(R.string.AttachArticle), R.drawable.msg_edit));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatAttachShowPoll(), getString(R.string.Poll), R.drawable.msg_pollstop));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatAttachShowContact(), getString(R.string.AttachContact), R.drawable.msg_contacts));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatAttachShowMusic(), getString(R.string.AttachMusic), R.drawable.msg_filled_data_music));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatAttachShowTodo(), getString(R.string.Todo), R.drawable.msg_list));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatAttachShowQuickReplies(), getString(R.string.AttachQuickReplies), R.drawable.menu_reply));
                add(new ConfigCellTextCheckIcon(NyaConfig.INSTANCE.getChatAttachShowBots(), getString(R.string.AttachBots), R.drawable.msg_bots));
            }}))
    ));
    private final AbstractConfigCell dividerMenuAndButtons = cellGroup.appendCell(new ConfigCellDivider());

    // Interactions
    private final AbstractConfigCell headerInteractions = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.InteractionSettings)));
    private final AbstractConfigCell disableAiEditorRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableAiEditor()));
    private final AbstractConfigCell disableRichEditorRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableRichEditor()));
    private final AbstractConfigCell disableAttachCameraRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableAttachCamera()));
    private final AbstractConfigCell hideAttachPermissionBadgeRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideAttachPermissionBadge()));
    private final AbstractConfigCell defaultHidePinnedMessageRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDefaultHidePinnedMessage()));
    private final AbstractConfigCell groupedMessageMenuRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getGroupedMessageMenu(), getString(R.string.GroupedMessageMenuNotice)));
    private final AbstractConfigCell hideKeyboardOnChatScrollRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.hideKeyboardOnChatScroll));
    private final AbstractConfigCell disableVibrationRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.disableVibration));
    private final AbstractConfigCell disableMarkdownRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableMarkdown()));
    private final AbstractConfigCell disableProximityEventsRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.disableProximityEvents));
    private final AbstractConfigCell rememberAllBackMessagesRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.rememberAllBackMessages));
    private final AbstractConfigCell typeMessageHintUseGroupNameRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getTypeMessageHintUseGroupName()));
    private final AbstractConfigCell showSendAsUnderMessageHintRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowSendAsUnderMessageHint()));
    private final AbstractConfigCell showQuickReplyInBotCommandsRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getShowQuickReplyInBotCommands()));
    private final AbstractConfigCell hideBotButtonInInputFieldRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideBotButtonInInputField()));
    private final AbstractConfigCell hideReactionsRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideReactions()));
    private final AbstractConfigCell dividerInteractions = cellGroup.appendCell(new ConfigCellDivider());

    // Channels
    private final AbstractConfigCell headerChannels = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.ChannelsTab)));
    private final AbstractConfigCell hideGroupSubscribersRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideGroupSubscribers()));
    private final AbstractConfigCell hideSendAsChannelRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.hideSendAsChannel));
    private final AbstractConfigCell hideShareButtonInChannelRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getHideShareButtonInChannel()));
    private final AbstractConfigCell wideChannelPostsRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getWideChannelPosts()));
    private final AbstractConfigCell disableChannelMuteButtonRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableChannelMuteButton()));
    private final AbstractConfigCell disableSwipeToNextRow = cellGroup.appendCell(new ConfigCellTextCheck2("DisableSwipeToNext", getString(R.string.DisableSwipeToNext), new ArrayList<>() {{
        add(new ConfigCellCheckBox(NyaConfig.disableSwipeToNext, null, getString(R.string.ChannelsTab), 0, true));
        add(new ConfigCellCheckBox(NyaConfig.disableSwipeToNextTopic, null, getString(R.string.Topics), 0, true));
    }}, null));
    private final ArrayList<ConfigCellCheckBox> disableSwipeToNextRows = ((ConfigCellTextCheck2) disableSwipeToNextRow).getCheckBox();
    private final AbstractConfigCell dividerChannels = cellGroup.appendCell(new ConfigCellDivider());

    // Confirmations
    private final AbstractConfigCell headerConfirmation = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.ConfirmSettings)));
    private final AbstractConfigCell skipOpenLinkConfirmRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.skipOpenLinkConfirm));
    private final AbstractConfigCell askBeforeCallRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.askBeforeCall));
    private final AbstractConfigCell repeatConfirmRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.repeatConfirm));
    private final AbstractConfigCell disableClickCommandToSendRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getDisableClickCommandToSend()));
    private final AbstractConfigCell confirmAVRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.confirmAVMessage));
    private final AbstractConfigCell confirmAllLinksRow = cellGroup.appendCell(new ConfigCellTextCheck(NyaConfig.INSTANCE.getConfirmAllLinks(), getString(R.string.ConfirmAllLinksDescription)));
    private final AbstractConfigCell dividerConfirmation = cellGroup.appendCell(new ConfigCellDivider());

    // Search tag
    private final AbstractConfigCell headerSearchTag = cellGroup.appendCell(new ConfigCellHeader(getString(R.string.SavedTagSearchHint)));
    private final String[] searchPagesString = new String[]{
            getString(R.string.SearchThisChat),
            getString(R.string.SearchMyMessages),
            getString(R.string.SearchPublicPosts),
    };
    private final AbstractConfigCell searchHashtagDefaultPageChannelRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getSearchHashtagDefaultPageChannel(), searchPagesString, null));
    private final AbstractConfigCell searchHashtagDefaultPageChatRow = cellGroup.appendCell(new ConfigCellSelectBox(null, NyaConfig.INSTANCE.getSearchHashtagDefaultPageChat(), searchPagesString, null));
    private final AbstractConfigCell dividerSearchTag  = cellGroup.appendCell(new ConfigCellDivider());

    private ListAdapter listAdapter;
    private ActionBarMenuItem menuItem;
    private StickerSizeCell stickerSizeCell;
    private InputBarPreviewCell inputBarPreviewCell;

    public NekoChatSettingsActivity() {
        if (NyaConfig.INSTANCE.getShowEditedIcon().Bool()) {
            cellGroup.rows.remove(customEditedMessageRow);
        }
        if (NyaConfig.INSTANCE.getTranscribeProvider().Int() != TranscribeHelper.TRANSCRIBE_OPENAI) {
            cellGroup.rows.remove(transcribeProviderOpenAiRow);
        }
        if (!BuildVars.LOGS_ENABLED) {
            cellGroup.rows.remove(markdownParserRow);
        }
        checkSkipOpenLinkConfirmRows();
        checkConfirmAVRows();
        checkEmbedFixerRows();
        if (!NyaConfig.INSTANCE.getIosInputAppearance().Bool()) {
            cellGroup.rows.remove(compactInputSizeRow);
        }
        addRowsToMap(cellGroup);
    }

    @Override
    public boolean onFragmentCreate() {
        EmojiHelper.getInstance().loadEmojisInfo(this);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.emojiLoaded);
        return super.onFragmentCreate();
    }

    @SuppressLint("NewApi")
    @Override
    public View createView(Context context) {
        View superView = super.createView(context);

        ActionBarMenu menu = actionBar.createMenu();
        menuItem = menu.addItem(0, R.drawable.ic_ab_other);
        menuItem.setContentDescription(getString(R.string.AccDescrMoreOptions));
        menuItem.addSubItem(1, R.drawable.msg_reset, getString(R.string.ResetStickerSize));
        menuItem.setVisibility(NyaConfig.stickerSize.Float() != 14.0f ? View.VISIBLE : View.GONE);

        listAdapter = new ListAdapter(context);

        listView.setAdapter(listAdapter);

        setupDefaultListeners();

        // Cells: Set OnSettingChanged Callbacks
        cellGroup.callBackSettingsChanged = (key, newValue) -> {
            if (key.equals(NyaConfig.INSTANCE.getIosButtonPlacement().getKey())
                    || key.equals(NyaConfig.INSTANCE.getIosInputAppearance().getKey())
                    || key.equals(NyaConfig.INSTANCE.getCompactInputSize().getKey())
                    || key.equals(NyaConfig.INSTANCE.getActionButtonStyle().getKey())) {
                if (inputBarPreviewCell != null) {
                    inputBarPreviewCell.updateInputBarState();
                }
            }
            if (key.equals(NyaConfig.disableProximityEvents.getKey())) {
                MediaController.getInstance().recreateProximityWakeLock();
            } else if (key.equals(NyaConfig.INSTANCE.getDisableAiEditor().getKey())
                    || key.equals(NyaConfig.INSTANCE.getDisableRichEditor().getKey())
                    || key.equals(NyaConfig.INSTANCE.getHideMessageViews().getKey())
                    || key.equals(NyaConfig.INSTANCE.getHideMessageForwards().getKey())
                    || key.equals(NyaConfig.INSTANCE.getHideChatSearchIcon().getKey())
                    || key.equals(NyaConfig.INSTANCE.getHideShareButtonInChannel().getKey())
                    || key.equals(NyaConfig.INSTANCE.getWideChannelPosts().getKey())) {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
            } else if (key.equals(NyaConfig.showSeconds.getKey())) {
                tooltip.showWithAction(0, UndoView.ACTION_NEED_RESTART, null, null);
            } else if (key.equals(NyaConfig.INSTANCE.getConfirmAllLinks().getKey())) {
                checkSkipOpenLinkConfirmRows();
            } else if (key.equals(NyaConfig.useChatAttachMediaMenu.getKey())) {
                checkConfirmAVRows();
            } else if (key.equals(NyaConfig.INSTANCE.getEmbedFixerEnabled().getKey())) {
                checkEmbedFixerRows();
            } else if (key.equals(NyaConfig.INSTANCE.getShowEditedIcon().getKey())) {
                if ((boolean) newValue) {
                    if (cellGroup.rows.contains(customEditedMessageRow)) {
                        final int index = cellGroup.rows.indexOf(customEditedMessageRow);
                        cellGroup.rows.remove(customEditedMessageRow);
                        listAdapter.notifyItemRemoved(index);
                    }
                } else {
                    if (!cellGroup.rows.contains(customEditedMessageRow)) {
                        final int index = cellGroup.rows.indexOf(showEditedIconRow) + 1;
                        cellGroup.rows.add(index, customEditedMessageRow);
                        listAdapter.notifyItemInserted(index);
                    }
                }
            } else if (key.equals(NyaConfig.INSTANCE.getIosInputAppearance().getKey())) {
                boolean iosOn = NyaConfig.INSTANCE.getIosInputAppearance().Bool();
                if (iosOn) {
                    if (!cellGroup.rows.contains(compactInputSizeRow)) {
                        cellGroup.rows.add(cellGroup.rows.indexOf(actionButtonStyleRow), compactInputSizeRow);
                    }
                } else {
                    cellGroup.rows.remove(compactInputSizeRow);
                }
                listAdapter.notifyDataSetChanged();
            } else if (key.equals(NyaConfig.INSTANCE.getMessageColoredBackground().getKey())) {
                stickerSizeCell.invalidate();
            } else if (key.equals(NyaConfig.hideTimeForSticker.getKey())) {
                stickerSizeCell.invalidate();
            } else if (key.equals("PremiumElements" + "_check")) {
                stickerSizeCell.invalidate();
            } else if (key.equals(NyaConfig.INSTANCE.getPremiumItemEmojiInReplies().getKey())) {
                stickerSizeCell.invalidate();
            } else if (key.equals(NyaConfig.INSTANCE.getPremiumItemCustomColorInReplies().getKey())) {
                stickerSizeCell.invalidate();
            } else if (key.equals(NyaConfig.INSTANCE.getTranscribeProvider().getKey())) {
                if ((int) newValue == TranscribeHelper.TRANSCRIBE_OPENAI) {
                    if (!cellGroup.rows.contains(transcribeProviderOpenAiRow)) {
                        final int index = cellGroup.rows.indexOf(transcribeProviderGeminiApiKeyRow) + 1;
                        cellGroup.rows.add(index, transcribeProviderOpenAiRow);
                        listAdapter.notifyItemInserted(index);
                    }
                } else {
                    if (cellGroup.rows.contains(transcribeProviderOpenAiRow)) {
                        final int index = cellGroup.rows.indexOf(transcribeProviderOpenAiRow);
                        cellGroup.rows.remove(transcribeProviderOpenAiRow);
                        listAdapter.notifyItemRemoved(index);
                    }
                }
            } else if (key.equals("PremiumElements") || key.equals("DisableSwipeToNext")) {
                addRowsToMap(cellGroup);
            }
        };

        return superView;
    }

    @Override
    protected void onActionBarItemClick(int id) {
        if (id == 1) {
            NyaConfig.stickerSize.setConfigFloat(14.0f);
            menuItem.setVisibility(View.GONE);
            stickerSizeCell.invalidate();
        }
    }

    @Override
    protected void onCustomCellClick(View view, int position, float x, float y) {
        if (position == cellGroup.rows.indexOf(maxRecentStickerCountRow)) {
            final int[] counts = {20, 30, 40, 50, 80, 100, 120, 150, 180, 200};
            List<String> types = Arrays.stream(counts)
                    .filter(i -> i <= getMessagesController().maxRecentStickersCount)
                    .mapToObj(String::valueOf)
                    .collect(Collectors.toList());
            PopupBuilder builder = new PopupBuilder(view);
            builder.setItems(types, (i, str) -> {
                NyaConfig.maxRecentStickerCount.setConfigInt(Integer.parseInt(str.toString()));
                listAdapter.notifyItemChanged(position);
                return Unit.INSTANCE;
            });
            builder.show();
        } else if (position == cellGroup.rows.indexOf(doubleTapActionRow) || position == cellGroup.rows.indexOf(doubleTapActionOutRow)) {
            ArrayList<String> arrayList = new ArrayList<>();
            ArrayList<Integer> types = new ArrayList<>();
            arrayList.add(getString(R.string.Disable));
            types.add(DoubleTap.DOUBLE_TAP_ACTION_NONE);
            arrayList.add(getString(R.string.SendReactions));
            types.add(DoubleTap.DOUBLE_TAP_ACTION_SEND_REACTIONS);
            arrayList.add(getString(R.string.ShowReactions));
            types.add(DoubleTap.DOUBLE_TAP_ACTION_SHOW_REACTIONS);
            arrayList.add(getString(R.string.TranslateMessage));
            types.add(DoubleTap.DOUBLE_TAP_ACTION_TRANSLATE);
            arrayList.add(getString(R.string.TranslateMessageLLM));
            types.add(DoubleTap.DOUBLE_TAP_ACTION_TRANSLATE_LLM);
            arrayList.add(getString(R.string.Reply));
            types.add(DoubleTap.DOUBLE_TAP_ACTION_REPLY);
            arrayList.add(getString(R.string.AddToSavedMessages));
            types.add(DoubleTap.DOUBLE_TAP_ACTION_SAVE);
            arrayList.add(getString(R.string.Repeat));
            types.add(DoubleTap.DOUBLE_TAP_ACTION_REPEAT);
            arrayList.add(getString(R.string.RepeatAsCopy));
            types.add(DoubleTap.DOUBLE_TAP_ACTION_REPEAT_AS_COPY);
            if (position == cellGroup.rows.indexOf(doubleTapActionOutRow)) {
                arrayList.add(getString(R.string.Edit));
                types.add(DoubleTap.DOUBLE_TAP_ACTION_EDIT);
            }
            arrayList.add(getString(R.string.Delete));
            types.add(DoubleTap.DOUBLE_TAP_ACTION_DELETE);
            PopupBuilder builder = new PopupBuilder(view);
            builder.setItems(arrayList, (i, str) -> {
                if (position == cellGroup.rows.indexOf(doubleTapActionRow)) {
                    NyaConfig.INSTANCE.getDoubleTapAction().setConfigInt(types.get(i));
                } else {
                    NyaConfig.INSTANCE.getDoubleTapActionOut().setConfigInt(types.get(i));
                }
                listAdapter.notifyItemChanged(position);
                return Unit.INSTANCE;
            });
            builder.show();
        } else if (position == cellGroup.rows.indexOf(emojiSetsRow)) {
            presentFragment(new NekoEmojiSettingsActivity());
        } else if (position == cellGroup.rows.indexOf(transcribeProviderCfCredentialsRow)) {
            TranscribeHelper.showCfCredentialsDialog(this);
        } else if (position == cellGroup.rows.indexOf(transcribeProviderGeminiApiKeyRow)) {
            TranscribeHelper.showGeminiApiKeyDialog(this);
        } else if (position == cellGroup.rows.indexOf(transcribeProviderOpenAiRow)) {
            TranscribeHelper.showOpenAiCredentialsDialog(this);
        }
    }

    @Override
    protected void onCheckBoxCellClick(View view, int position) {
        AbstractConfigCell a = cellGroup.rows.get(position);
        ((ConfigCellCheckBox) a).onClick((CheckBoxCell) view);
        int toggleRowIndex = cellGroup.rows.indexOf(premiumElementsToggleRow);
        if (position > toggleRowIndex && position <= toggleRowIndex + premiumElementsRows.size()) {
            listAdapter.notifyItemRangeChanged(toggleRowIndex, premiumElementsRows.size());
        }
        toggleRowIndex = cellGroup.rows.indexOf(disableSwipeToNextRow);
        if (position > toggleRowIndex && position <= toggleRowIndex + disableSwipeToNextRows.size()) {
            listAdapter.notifyItemChanged(toggleRowIndex);
        }
        toggleRowIndex = cellGroup.rows.indexOf(hideMessageStatusToggleRow);
        if (position > toggleRowIndex && position <= toggleRowIndex + hideMessageStatusRows.size()) {
            listAdapter.notifyItemChanged(toggleRowIndex);
        }
    }

    @Override
    public int getDrawable() {
        return R.drawable.menu_chats;
    }

    @Override
    public String getTitle() {
        return getString(R.string.Chat);
    }

    @Override
    public ArrayList<ThemeDescription> getThemeDescriptions() {
        ArrayList<ThemeDescription> themeDescriptions = super.getThemeDescriptions();

        themeDescriptions.add(new ThemeDescription(listView, 0, new Class[]{TextCheckCell2.class}, new String[]{"textView"}, null, null, null, Theme.key_windowBackgroundWhiteBlackText));
        themeDescriptions.add(new ThemeDescription(listView, 0, new Class[]{TextCheckCell2.class}, new String[]{"valueTextView"}, null, null, null, Theme.key_windowBackgroundWhiteGrayText2));
        themeDescriptions.add(new ThemeDescription(listView, 0, new Class[]{TextCheckCell2.class}, new String[]{"checkBox"}, null, null, null, Theme.key_switch2Track));
        themeDescriptions.add(new ThemeDescription(listView, 0, new Class[]{TextCheckCell2.class}, new String[]{"checkBox"}, null, null, null, Theme.key_switch2TrackChecked));

        return themeDescriptions;
    }

    public static boolean[] getDeleteMenuChecks() {
        return new boolean[]{
                NyaConfig.INSTANCE.getDefaultDeleteMenuBanUsers().Bool(),
                NyaConfig.INSTANCE.getDefaultDeleteMenReportSpam().Bool(),
                NyaConfig.INSTANCE.getDefaultDeleteMenuDeleteAll().Bool(),
                NyaConfig.INSTANCE.getDefaultDeleteMenuDoActionsInCommonGroups().Bool(),
        };
    }

    @Override
    public void emojiPacksLoaded(String error) {
        if (listAdapter != null) {
            listAdapter.notifyItemChanged(cellGroup.rows.indexOf(emojiSetsRow));
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.emojiLoaded && listAdapter != null) {
            listAdapter.notifyItemChanged(cellGroup.rows.indexOf(emojiSetsRow));
        }
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.emojiLoaded);
        super.onFragmentDestroy();
    }

    private class StickerSizeCell extends FrameLayout {

        private final StickerSizePreviewMessagesCell messagesCell;
        private final SeekBarView sizeBar;
        private final int startStickerSize = 2;
        private final int endStickerSize = 20;

        private final TextPaint textPaint;

        public StickerSizeCell(Context context) {
            super(context);

            setWillNotDraw(false);

            textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            textPaint.setTextSize(AndroidUtilities.dp(16));

            sizeBar = new SeekBarView(context);
            sizeBar.setReportChanges(true);
            sizeBar.setSeparatorsCount(endStickerSize - startStickerSize + 1);
            sizeBar.setDelegate((stop, progress) -> {
                NyaConfig.stickerSize.setConfigFloat(startStickerSize + (endStickerSize - startStickerSize) * progress);
                StickerSizeCell.this.invalidate();
                menuItem.setVisibility(View.VISIBLE);
            });
            addView(sizeBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 38, Gravity.LEFT | Gravity.TOP, 9, 5, 43, 11));

            messagesCell = new StickerSizePreviewMessagesCell(context, NekoChatSettingsActivity.this);
            addView(messagesCell, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 0, 53, 0, 0));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteValueText));
            canvas.drawText("" + Math.round(NyaConfig.stickerSize.Float()), getMeasuredWidth() - AndroidUtilities.dp(39), AndroidUtilities.dp(28), textPaint);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            sizeBar.setProgress((NyaConfig.stickerSize.Float() - startStickerSize) / (float) (endStickerSize - startStickerSize));
        }

        @Override
        public void invalidate() {
            super.invalidate();
            messagesCell.invalidate();
            sizeBar.invalidate();
        }
    }

    private class InputBarPreviewCell extends FrameLayout implements NotificationCenter.NotificationCenterDelegate {

        private static final int BUBBLE_RADIUS_DP = 22;
        private static final int BAR_HEIGHT_DP = 44;
        private static final int GAP_NORMAL_DP = 8;
        private static final int GAP_COMPACT_DP = 2;
        private static final int CELL_VERTICAL_PADDING_DP = 12;

        private final Theme.ResourcesProvider resourcesProvider;
        private final WallpaperBitmapProvider wallpaperBitmapProvider = new WallpaperBitmapProvider();

        private BlurredBackgroundDrawableViewFactory glassFactory;
        private BlurredBackgroundColorProviderThemed colorProvider;
        private BlurredBackgroundColorProviderThemed whiteColorProvider;
        private BlurredBackgroundColorProviderThemed accentColorProvider;
        private final Paint sendCirclePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private BlurredBackgroundDrawable oneBlockDrawable;
        private BlurredBackgroundDrawable capsuleDrawable;
        private BlurredBackgroundDrawable leftBubbleDrawable;
        private BlurredBackgroundDrawable rightBubbleDrawable;

        private final ImageView attachIconView;
        private final ImageView emojiIconView;
        private final ImageView sendIconView;

        private boolean isPlacementEnabled;
        private boolean isAppearanceEnabled;
        private boolean isCompactEnabled;
        private int gapPx;

        private Drawable lastWallpaper;
        private boolean lastIsBlurEnabled;
        private boolean lastIsLiquidGlassEnabled;
        private int lastGlassSettingsGen = -1;
        private Drawable lastDrawnWallpaper;

        public InputBarPreviewCell(Context context, Theme.ResourcesProvider provider) {
            super(context);
            resourcesProvider = provider;
            setWillNotDraw(false);
            setClipChildren(false);

            int iconColor = Theme.getColor(Theme.key_glass_defaultIcon, provider);
            int sendColor = Theme.getColor(Theme.key_chat_messagePanelSend, provider);

            attachIconView = createIconView(context, R.drawable.msg_input_attach2, iconColor);
            emojiIconView = createIconView(context, R.drawable.smiles_tab_smiles, iconColor);
            sendIconView = createIconView(context, R.drawable.send_plane_24, sendColor);

            buildGlassFactory();
            updateInputBarState();
        }

        private ImageView createIconView(Context context, int resId, int color) {
            ImageView view = new ImageView(context);
            view.setImageResource(resId);
            view.setScaleType(ImageView.ScaleType.CENTER);
            view.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            addView(view);
            return view;
        }

        private void buildGlassFactory() {
            Drawable wallpaper = Theme.getCachedWallpaperNonBlocking();
            boolean isBlurEnabled = SharedConfig.chatBlurEnabled() && LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR);
            boolean isLiquidGlassEnabled = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS);
            int glassGen = GlassEngine.getGlassSettingsGenerationId();
            if (glassFactory != null && wallpaper == lastWallpaper && isBlurEnabled == lastIsBlurEnabled && isLiquidGlassEnabled == lastIsLiquidGlassEnabled && glassGen == lastGlassSettingsGen) {
                return;
            }
            lastWallpaper = wallpaper;
            lastIsBlurEnabled = isBlurEnabled;
            lastIsLiquidGlassEnabled = isLiquidGlassEnabled;
            lastGlassSettingsGen = glassGen;

            GlassSource source;
            if (isBlurEnabled && wallpaper != null) {
                source = wallpaperBitmapProvider.updateSourceFromBackgroundViewDrawable(wallpaper);
            } else {
                source = new GlassSourceColor();
            }
            GlassSourceWrapped wrappedSource = new GlassSourceWrapped();
            wrappedSource.setSource(source);
            glassFactory = new BlurredBackgroundDrawableViewFactory(wrappedSource);
            colorProvider = new BlurredBackgroundColorProviderThemed(resourcesProvider, Theme.key_chat_messagePanelBackground);
            glassFactory.setLiquidGlassEffectAllowed(isLiquidGlassEnabled);
            oneBlockDrawable = createBubble(colorProvider);
            capsuleDrawable = createBubble(colorProvider);
            leftBubbleDrawable = createBubble(colorProvider);
            rightBubbleDrawable = createBubble(colorProvider);
            final boolean previewBlurEnabled = isBlurEnabled;
            whiteColorProvider = new BlurredBackgroundColorProviderThemed(resourcesProvider, Theme.key_windowBackgroundWhite) {
                @Override
                public int getBackgroundColor() {
                    if (!previewBlurEnabled) return 0xFFFFFFFF;
                    return ColorUtils.setAlphaComponent(0xFFFFFFFF, Math.round(255f * GlassConfigHelper.getGlassAlpha()));
                }
            };
            accentColorProvider = new BlurredBackgroundColorProviderThemed(resourcesProvider, Theme.key_chat_messagePanelSend);
            if (!isBlurEnabled) {
                colorProvider.setAlpha(1.0f);
            } else {
                colorProvider.setAlpha(GlassConfigHelper.getGlassAlpha());
            }
        }

        private BlurredBackgroundDrawable createBubble(BlurredBackgroundColorProviderThemed provider) {
            BlurredBackgroundDrawable drawable = glassFactory.create(this, provider);
            drawable.setRadius(AndroidUtilities.dp(BUBBLE_RADIUS_DP));
            return drawable;
        }

        public void updateInputBarState() {
            isPlacementEnabled = NyaConfig.INSTANCE.getIosButtonPlacement().Bool();
            isAppearanceEnabled = NyaConfig.INSTANCE.getIosInputAppearance().Bool();
            isCompactEnabled = NyaConfig.INSTANCE.getCompactInputSize().Bool() && isAppearanceEnabled;
            int gapDp = isCompactEnabled ? GAP_COMPACT_DP : GAP_NORMAL_DP;
            gapPx = AndroidUtilities.dp(gapDp);

            int edgeInsetDp = isAppearanceEnabled ? gapDp : CELL_VERTICAL_PADDING_DP;
            int rightIconMarginDp = isAppearanceEnabled ? (BAR_HEIGHT_DP + edgeInsetDp + gapDp) : (BAR_HEIGHT_DP + edgeInsetDp);
            ImageView leftIcon = isPlacementEnabled ? attachIconView : emojiIconView;
            ImageView rightIcon = isPlacementEnabled ? emojiIconView : attachIconView;
            leftIcon.setLayoutParams(LayoutHelper.createFrame(BAR_HEIGHT_DP, BAR_HEIGHT_DP, Gravity.CENTER_VERTICAL | Gravity.LEFT, edgeInsetDp, 0, 0, 0));
            rightIcon.setLayoutParams(LayoutHelper.createFrame(BAR_HEIGHT_DP, BAR_HEIGHT_DP, Gravity.CENTER_VERTICAL | Gravity.RIGHT, 0, 0, rightIconMarginDp, 0));
            sendIconView.setLayoutParams(LayoutHelper.createFrame(BAR_HEIGHT_DP, BAR_HEIGHT_DP, Gravity.CENTER_VERTICAL | Gravity.RIGHT, 0, 0, edgeInsetDp, 0));

            if (rightBubbleDrawable != null) {
                rightBubbleDrawable.setColorProvider(ActionButtonStyle.resolveBubbleColorProvider(whiteColorProvider, colorProvider, accentColorProvider));
                rightBubbleDrawable.updateColors();
            }
            if (oneBlockDrawable != null) oneBlockDrawable.updateColors();
            if (capsuleDrawable != null) capsuleDrawable.updateColors();
            if (leftBubbleDrawable != null) leftBubbleDrawable.updateColors();
            sendIconView.setColorFilter(new PorterDuffColorFilter(
                    ActionButtonStyle.resolveIconColor(resourcesProvider),
                    PorterDuff.Mode.SRC_IN));

            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int height = AndroidUtilities.dp(BAR_HEIGHT_DP + CELL_VERTICAL_PADDING_DP * 2);
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            Drawable wallpaper = Theme.getCachedWallpaperNonBlocking();
            if (wallpaper != null) {
                if (wallpaper != lastDrawnWallpaper) {
                    lastDrawnWallpaper = wallpaper;
                    invalidate();
                }
                wallpaper.setBounds(0, 0, getWidth(), getHeight());
                wallpaper.draw(canvas);
            }
            int padding = AndroidUtilities.dp(CELL_VERTICAL_PADDING_DP);
            int fieldTop = attachIconView.getTop();
            int fieldBottom = attachIconView.getBottom();
            if (isAppearanceEnabled) {
                ImageView leftIcon = isPlacementEnabled ? attachIconView : emojiIconView;
                int pillLeft = leftIcon.getRight() + gapPx;
                int pillRight = sendIconView.getLeft() - gapPx;
                capsuleDrawable.setBounds(pillLeft, fieldTop, pillRight, fieldBottom);
                capsuleDrawable.draw(canvas);
                leftBubbleDrawable.setBounds(leftIcon.getLeft(), leftIcon.getTop(), leftIcon.getRight(), leftIcon.getBottom());
                leftBubbleDrawable.draw(canvas);
                rightBubbleDrawable.setBounds(sendIconView.getLeft(), sendIconView.getTop(), sendIconView.getRight(), sendIconView.getBottom());
                rightBubbleDrawable.draw(canvas);
            } else {
                oneBlockDrawable.setBounds(padding, fieldTop, getWidth() - padding, fieldBottom);
                oneBlockDrawable.draw(canvas);
                sendCirclePaint.setColor(ActionButtonStyle.resolveBackgroundColor(resourcesProvider));
                float sendCx = (sendIconView.getLeft() + sendIconView.getRight()) / 2f;
                float sendCy = (sendIconView.getTop() + sendIconView.getBottom()) / 2f;
                canvas.drawCircle(sendCx, sendCy, (sendIconView.getRight() - sendIconView.getLeft()) / 2f - AndroidUtilities.dp(3), sendCirclePaint);
            }
            super.dispatchDraw(canvas);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.didSetNewWallpapper);
            buildGlassFactory();
            updateInputBarState();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.didSetNewWallpapper);
        }

        @Override
        public void didReceivedNotification(int id, int account, Object... args) {
            if (id == NotificationCenter.didSetNewWallpapper) {
                buildGlassFactory();
                invalidate();
            }
        }
    }

    //impl ListAdapter
    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        protected void onBindCustomViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder.itemView instanceof TextSettingsCell textCell) {
                if (position == cellGroup.rows.indexOf(maxRecentStickerCountRow)) {
                    textCell.setTextAndValue(getString(R.string.maxRecentStickerCount), String.valueOf(NyaConfig.maxRecentStickerCount.Int()), true);
                } else if (position == cellGroup.rows.indexOf(doubleTapActionRow)) {
                    textCell.setTextAndValue(getString(R.string.DoubleTapIncoming), DoubleTap.doubleTapActionMap.get(NyaConfig.INSTANCE.getDoubleTapAction().Int()), true);
                } else if (position == cellGroup.rows.indexOf(doubleTapActionOutRow)) {
                    textCell.setTextAndValue(getString(R.string.DoubleTapOutgoing), DoubleTap.doubleTapActionMap.get(NyaConfig.INSTANCE.getDoubleTapActionOut().Int()), true);
                } else if (position == cellGroup.rows.indexOf(transcribeProviderCfCredentialsRow)) {
                    textCell.setTextAndValue(getString(R.string.CloudflareCredentials), "", true);
                } else if (position == cellGroup.rows.indexOf(transcribeProviderGeminiApiKeyRow)) {
                    textCell.setTextAndValue(getString(R.string.LlmProviderGeminiKey), "", true);
                } else if (position == cellGroup.rows.indexOf(transcribeProviderOpenAiRow)) {
                    textCell.setTextAndValue(getString(R.string.TranscribeProviderOpenAI), "", true);
                }
            } else if (holder.itemView instanceof EmojiSetCell v1) {
                v1.setData(EmojiHelper.getInstance().getCurrentEmojiPackInfo(), false, true);
            }
        }

        @Override
        protected View onCreateCustomViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = null;
            switch (viewType) {
                case ConfigCellCustom.CUSTOM_ITEM_StickerSize:
                    view = stickerSizeCell = new StickerSizeCell(mContext);
                    break;
                case ConfigCellCustom.CUSTOM_ITEM_InputBarPreview:
                    view = inputBarPreviewCell = new InputBarPreviewCell(mContext, getResourceProvider());
                    break;
                case ConfigCellCustom.CUSTOM_ITEM_EmojiSet:
                    view = new EmojiSetCell(mContext, false);
                    break;
                case ConfigCellCustom.CUSTOM_ITEM_InputAnimationStrength:
                    view = new InputAnimationStrengthSeekBar(mContext);
                    break;
                case CellGroup.ITEM_TYPE_CHECK2:
                    view = new TextCheckCell2(mContext);
                    break;
                case CellGroup.ITEM_TYPE_CHECK_BOX:
                    CheckBoxCell checkBoxCell = new CheckBoxCell(mContext, CheckBoxCell.TYPE_CHECK_BOX_ROUND, 21, getResourceProvider());
                    checkBoxCell.getCheckBoxRound().setDrawBackgroundAsArc(14);
                    checkBoxCell.getCheckBoxRound().setColor(Theme.key_switch2TrackChecked, Theme.key_radioBackground, Theme.key_checkboxCheck);
                    checkBoxCell.setEnabled(true);
                    view = checkBoxCell;
                    break;
            }
            return view;
        }
    }

    private void checkSkipOpenLinkConfirmRows() {
        boolean confirmAllLinks = NyaConfig.INSTANCE.getConfirmAllLinks().Bool();
        if (listAdapter == null) {
            if (confirmAllLinks) {
                cellGroup.rows.remove(skipOpenLinkConfirmRow);
            }
            return;
        }
        if (!confirmAllLinks) {
            final int index = cellGroup.rows.indexOf(headerConfirmation);
            if (!cellGroup.rows.contains(skipOpenLinkConfirmRow)) {
                cellGroup.rows.add(index + 1, skipOpenLinkConfirmRow);
                listAdapter.notifyItemInserted(index + 1);
            }
        } else {
            int rowIndex = cellGroup.rows.indexOf(skipOpenLinkConfirmRow);
            if (rowIndex != -1) {
                cellGroup.rows.remove(skipOpenLinkConfirmRow);
                listAdapter.notifyItemRemoved(rowIndex);
            }
        }
        addRowsToMap(cellGroup);
    }

    private void checkConfirmAVRows() {
        boolean useChatAttachMediaMenu = NyaConfig.useChatAttachMediaMenu.Bool();
        if (listAdapter == null) {
            if (useChatAttachMediaMenu) {
                cellGroup.rows.remove(confirmAVRow);
            }
            return;
        }
        if (!useChatAttachMediaMenu) {
            final int index = cellGroup.rows.indexOf(disableClickCommandToSendRow);
            if (!cellGroup.rows.contains(confirmAVRow)) {
                cellGroup.rows.add(index + 1, confirmAVRow);
                listAdapter.notifyItemInserted(index + 1);
            }
        } else {
            int rowIndex = cellGroup.rows.indexOf(confirmAVRow);
            if (rowIndex != -1) {
                cellGroup.rows.remove(confirmAVRow);
                listAdapter.notifyItemRemoved(rowIndex);
            }
        }
        addRowsToMap(cellGroup);
    }

    private void checkEmbedFixerRows() {
        boolean enabled = NyaConfig.INSTANCE.getEmbedFixerEnabled().Bool();
        AbstractConfigCell[] childRows = new AbstractConfigCell[]{
                embedFixerXRow,
                embedFixerInstagramRow,
                embedFixerPixivRow,
                embedFixerRedditRow
        };
        if (listAdapter == null) {
            if (!enabled) {
                for (AbstractConfigCell row : childRows) {
                    cellGroup.rows.remove(row);
                }
            }
            return;
        }
        if (enabled) {
            int insertIndex = cellGroup.rows.indexOf(embedFixerRow);
            if (insertIndex != -1) {
                for (int i = 0; i < childRows.length; i++) {
                    AbstractConfigCell row = childRows[i];
                    if (!cellGroup.rows.contains(row)) {
                        cellGroup.rows.add(insertIndex + 1 + i, row);
                        listAdapter.notifyItemInserted(insertIndex + 1 + i);
                    }
                }
            }
        } else {
            for (AbstractConfigCell row : childRows) {
                int rowIndex = cellGroup.rows.indexOf(row);
                if (rowIndex != -1) {
                    cellGroup.rows.remove(row);
                    listAdapter.notifyItemRemoved(rowIndex);
                }
            }
        }
        addRowsToMap(cellGroup);
    }
}
