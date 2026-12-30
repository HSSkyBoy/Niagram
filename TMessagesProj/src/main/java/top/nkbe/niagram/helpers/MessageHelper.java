package top.nkbe.niagram.helpers;

import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.messenger.TranslateController.UNKNOWN_LANGUAGE;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.DatePicker;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;

import top.nkbe.niagram.ayu.proprietary.AyuMessageUtils;
import top.nkbe.niagram.ayu.utils.AyuState;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteException;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BaseController;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LanguageDetector;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessageSuggestionParams;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessageChatArguments;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.VideoEditedInfo;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.CheckBoxCell;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.AnimatedFileDrawable;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.Forum.ForumUtilities;
import org.telegram.ui.Components.LayoutHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import top.nkbe.niagram.filters.AyuFilter;
import top.nkbe.niagram.parts.MessageTransKt;
import top.nkbe.niagram.config.NyaConfig;

public class MessageHelper extends BaseController {

    private static final MessageHelper[] Instance = new MessageHelper[UserConfig.MAX_ACCOUNT_COUNT];
    private static final CharsetDecoder utf8Decoder = StandardCharsets.UTF_8.newDecoder();

    public MessageHelper(int num) {
        super(num);
    }

    public static MessageHelper getInstance(int num) {
        MessageHelper localInstance = Instance[num];
        if (localInstance == null) {
            synchronized (MessageHelper.class) {
                localInstance = Instance[num];
                if (localInstance == null) {
                    Instance[num] = localInstance = new MessageHelper(num);
                }
            }
        }
        return localInstance;
    }

    public static String getPathToMessage(MessageObject messageObject) {
        return getPathToMessage(messageObject, UserConfig.selectedAccount);
    }

    private static String getPathToMessage(MessageObject messageObject, int accountId) {
        String path = messageObject.messageOwner.attachPath;
        if (!TextUtils.isEmpty(path)) {
            File f = new File(path);
            if (!f.exists()) {
                path = null;
            }
        }
        if (TextUtils.isEmpty(path)) {
            path = FileLoader.getInstance(accountId).getPathToMessage(messageObject.messageOwner).toString();
            File f = new File(path);
            if (!f.exists() || f.getAbsolutePath().endsWith("/cache")) {
                path = null;
            }
            if (TextUtils.isEmpty(path) && (NyaConfig.INSTANCE.getEnableSaveDeletedMessages().Bool() || NyaConfig.INSTANCE.getEnableSaveEditsHistory().Bool())) {
                String fileName = f.getName();
                if (!TextUtils.isEmpty(fileName)) {
                    File found = AyuMessageUtils.findExistingFileByBaseNameFast(fileName);
                    if (found == null || !found.exists()) {
                        fileName = "ttl_" + messageObject.getDialogId() + "_" + messageObject.getId() + "_" + fileName;
                        found = AyuMessageUtils.findExistingFileByBaseNameFast(fileName);
                    }
                    if (found != null && found.exists()) {
                        path = found.getAbsolutePath();
                    }
                }
            }
        }
        if (TextUtils.isEmpty(path) && messageObject.isPhoto()) {
            TLRPC.Photo photo = MessageObject.getMedia(messageObject.messageOwner) != null ? MessageObject.getMedia(messageObject.messageOwner).photo : null;
            if (photo != null) {
                TLRPC.PhotoSize photoSize = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, AndroidUtilities.getPhotoSize(true), false, null, true);
                if (photoSize != null) {
                    File f = FileLoader.getInstance(accountId).getPathToAttach(photoSize, null, true);
                    if (f != null && f.exists()) {
                        path = f.getAbsolutePath();
                    } else {
                        f = FileLoader.getInstance(accountId).getPathToAttach(photoSize, null, false);
                        if (f != null && f.exists()) {
                            path = f.getAbsolutePath();
                        }
                    }
                }
            }
        }
        if (TextUtils.isEmpty(path) && messageObject.getDocument() != null) {
            File f = FileLoader.getInstance(accountId).getPathToAttach(messageObject.getDocument(), true);
            if (f.exists()) {
                path = f.getAbsolutePath();
            } else {
                f = FileLoader.getInstance(accountId).getPathToAttach(messageObject.getDocument(), false);
                if (f.exists()) {
                    path = f.getAbsolutePath();
                }
            }
        }
        return path;
    }

    public void resetMessageContent(long dialog_id, MessageObject messageObject) {
        TLRPC.Message message = messageObject.messageOwner;

        MessageObject obj = new MessageObject(currentAccount, message, true, true);

        ArrayList<MessageObject> arrayList = new ArrayList<>();
        arrayList.add(obj);
        getNotificationCenter().postNotificationName(NotificationCenter.replaceMessagesObjects, dialog_id, arrayList, false, true);
    }

    public void resetMessageContent(long dialog_id, ArrayList<MessageObject> messageObjects) {
        ArrayList<MessageObject> arrayList = new ArrayList<>();
        for (MessageObject messageObject : messageObjects) {
            MessageObject obj = new MessageObject(currentAccount, messageObject.messageOwner, true, true);
            arrayList.add(obj);
        }
        getNotificationCenter().postNotificationName(NotificationCenter.replaceMessagesObjects, dialog_id, arrayList, false);
    }

    public interface FilteredMessageCallback {
        void onLoaded(MessageObject result);
    }

    public void loadLastMessageSkippingFilteredAsync(long dialogId, FilteredMessageCallback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            MessageObject result = getLastMessageSkippingFiltered(dialogId);
            if (callback != null) {
                AndroidUtilities.runOnUIThread(() -> callback.onLoaded(result));
            }
        });
    }

    public MessageObject getLastMessageSkippingFiltered(long dialogId) {
        SQLiteCursor cursor = null;
        NativeByteBuffer data = null;
        try {
            boolean ignoreBlocked = NyaConfig.ignoreBlocked.Bool();
            boolean hideForwardedBlocked = NyaConfig.hideForwardedFromBlocked.Bool();
            boolean checkBlocked = ignoreBlocked || hideForwardedBlocked;
            long currentUserId = UserConfig.getInstance(currentAccount).clientUserId;
            HashMap<Long, HashMap<Long, TLRPC.Message>> replyMessageCache = checkBlocked ? new HashMap<>() : null;
            String query = checkBlocked
                ? String.format(Locale.US, "SELECT data,send_state,mid,date,replydata FROM messages_v2 WHERE uid = %d ORDER BY date DESC LIMIT %d,%d", dialogId, 0, 20)
                : String.format(Locale.US, "SELECT data,send_state,mid,date FROM messages_v2 WHERE uid = %d ORDER BY date DESC LIMIT %d,%d", dialogId, 0, 20);
            cursor = getMessagesStorage().getDatabase().queryFinalized(query);
            while (cursor.next()) {
                data = cursor.byteBufferValue(0);
                if (data == null) {
                    continue;
                }
                TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                if (message == null) {
                    data.reuse();
                    data = null;
                    continue;
                }
                message.send_state = cursor.intValue(1);
                message.id = cursor.intValue(2);
                message.date = cursor.intValue(3);
                message.dialog_id = dialogId;
                message.readAttachPath(data, currentUserId);
                data.reuse();
                data = null;

                if (checkBlocked) {
                    if (hideForwardedBlocked && AyuFilter.isForwardedFromBlocked(currentAccount, message)) {
                        continue;
                    }
                    if (ignoreBlocked) {
                        long fromId = MessageObject.getFromChatId(message);
                        if (isBlockedUser(fromId) || AyuFilter.isBlockedChannel(fromId)) {
                            continue;
                        }
                    }
                    if (message.reply_to != null && message.reply_to.reply_to_msg_id != 0) {
                        if (!cursor.isNull(4)) {
                            NativeByteBuffer replyData = cursor.byteBufferValue(4);
                            if (replyData != null) {
                                message.replyMessage = TLRPC.Message.TLdeserialize(replyData, replyData.readInt32(false), false);
                                if (message.replyMessage != null) {
                                    message.replyMessage.readAttachPath(replyData, currentUserId);
                                }
                                replyData.reuse();
                            }
                        }
                        if (message.replyMessage == null) {
                            long replyDialogId = MessageObject.getReplyToDialogId(message);
                            if (replyDialogId == 0) {
                                replyDialogId = dialogId;
                            }
                            long replyMsgId = message.reply_to.reply_to_msg_id;
                            HashMap<Long, TLRPC.Message> dialogCache = replyMessageCache.computeIfAbsent(replyDialogId, k -> new HashMap<>());
                            if (dialogCache.containsKey(replyMsgId)) {
                                message.replyMessage = dialogCache.get(replyMsgId);
                            } else {
                                message.replyMessage = getMessage(replyDialogId, replyMsgId);
                                dialogCache.put(replyMsgId, message.replyMessage);
                            }
                        }
                        if (message.replyMessage != null) {
                            if (hideForwardedBlocked && AyuFilter.isForwardedFromBlocked(currentAccount, message.replyMessage)) {
                                continue;
                            }
                            if (ignoreBlocked) {
                                long fromId = MessageObject.getFromChatId(message.replyMessage);
                                if (isBlockedUser(fromId) || AyuFilter.isBlockedChannel(fromId)) {
                                    continue;
                                }
                            }
                        }
                    }
                }

                MessageObject obj = new MessageObject(currentAccount, message, false, false);
                if (AyuFilter.isFiltered(obj, null)) {
                    continue;
                }
                if (getMessagesController().getUser(obj.getSenderId()) == null) {
                    TLGen_User user = getMessagesStorage().getUser(obj.getSenderId());
                    if (user != null) {
                        getMessagesController().putUser(user, true);
                    }
                }
                return obj;
            }
        } catch (SQLiteException e) {
            FileLog.e("RegexFilter, SQLiteException when reading last unfiltered message", e);
        } finally {
            if (data != null) {
                data.reuse();
            }
            if (cursor != null) {
                cursor.dispose();
            }
        }
        return null;
    }

    public TLRPC.Message getMessage(long dialogId, long msgId) {
        TLRPC.Message message = null;
        SQLiteCursor cursor = null;
        try {
            cursor = getMessagesStorage().getDatabase().queryFinalized("SELECT data FROM messages_v2 WHERE uid = " + dialogId + " AND mid = " + msgId + " LIMIT 1");
            while (cursor.next()) {
                NativeByteBuffer data = cursor.byteBufferValue(0);
                if (data != null) {
                    message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                    if (message != null) {
                        message.readAttachPath(data, UserConfig.getInstance(currentAccount).clientUserId);
                    }
                    data.reuse();
                }
            }
            cursor.dispose();
            cursor = null;
        } catch (Exception e) {
            FileLog.e(e);
        } finally {
            if (cursor != null) {
                cursor.dispose();
            }
        }
        return message;
    }

    public ArrayList<TLRPC.Message> getMessagesStorageMessages(long dialogId, ArrayList<Integer> messageIds) {
        ArrayList<TLRPC.Message> messages = null;
        SQLiteCursor cursor = null;
        try {
            String ids = TextUtils.join(",", messageIds);
            cursor = getMessagesStorage().getDatabase().queryFinalized(String.format(Locale.US,"SELECT data FROM messages_v2 WHERE uid = %d AND mid IN (%s)", dialogId, ids));
            while (cursor.next()) {
                NativeByteBuffer data = cursor.byteBufferValue(0);
                if (data != null) {
                    TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                    if (message != null) {
                        message.readAttachPath(data, UserConfig.getInstance(currentAccount).clientUserId);
                        if (messages == null) {
                            messages = new ArrayList<>();
                        }
                        messages.add(message);
                    }
                    data.reuse();
                }
            }
            cursor.dispose();
            cursor = null;
        } catch (SQLiteException e) {
            FileLog.e(e);
        } finally {
            if (cursor != null) {
                cursor.dispose();
            }
        }
        return messages;
    }

    private String resolveStickerPath(MessageObject messageObject, TLRPC.Document document) {
        if (messageObject != null) {
            String path = getPathToMessage(messageObject, currentAccount);
            if (!TextUtils.isEmpty(path) && new File(path).exists()) {
                return path;
            }
            if (document == null) {
                document = messageObject.getDocument();
            }
        }
        if (document != null) {
            FileLoader fileLoader = FileLoader.getInstance(currentAccount);
            File cachedFile = fileLoader.getPathToAttach(document, true);
            if (cachedFile != null && cachedFile.exists()) {
                return cachedFile.getAbsolutePath();
            }
            File docFile = fileLoader.getPathToAttach(document, false);
            if (docFile != null && docFile.exists()) {
                return docFile.getAbsolutePath();
            }
            if (!TextUtils.isEmpty(document.localPath)) {
                File localFile = new File(document.localPath);
                if (localFile.exists()) {
                    return localFile.getAbsolutePath();
                }
            }
        }
        return null;
    }

    public void saveStickerToGallery(Context context, MessageObject messageObject, Utilities.Callback<Uri> callback) {
        if (messageObject == null || messageObject.isAnimatedSticker()) {
            return;
        }
        TLRPC.Document document = messageObject.getDocument();
        String path = resolveStickerPath(messageObject, document);
        if (!TextUtils.isEmpty(path)) {
            String mimeType = document != null ? document.mime_type : null;
            saveStickerToGallery(context, path, messageObject.isVideoSticker(), mimeType, callback);
        }
    }

    public void saveStickerToGallery(Context context, TLRPC.Document document, Utilities.Callback<Uri> callback) {
        if (document == null || MessageObject.isAnimatedStickerDocument(document, true)) {
            return;
        }
        String path = resolveStickerPath(null, document);
        if (!TextUtils.isEmpty(path)) {
            saveStickerToGallery(context, path, MessageObject.isVideoSticker(document), document.mime_type, callback);
        }
    }

    private static void saveStickerToGallery(Context context, String path, boolean videoSticker, String mimeType, Utilities.Callback<Uri> callback) {
        if (context == null || TextUtils.isEmpty(path)) {
            return;
        }
        File f = new File(path);
        if (!f.exists()) {
            return;
        }
        if (videoSticker) {
            AndroidUtilities.runOnUIThread(() -> MediaController.saveFile(path, context, 1, null, mimeType, callback));
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                Bitmap image = BitmapFactory.decodeFile(path);
                if (image != null) {
                    File cacheDir = context.getCacheDir();
                    File file = new File(cacheDir != null ? cacheDir : f.getParentFile(), "sticker_" + System.currentTimeMillis() + ".png");
                    try (FileOutputStream stream = new FileOutputStream(file)) {
                        image.compress(Bitmap.CompressFormat.PNG, 100, stream);
                    } finally {
                        image.recycle();
                    }
                    AndroidUtilities.runOnUIThread(() -> MediaController.saveFile(file.getAbsolutePath(), context, 0, null, "image/png", uri -> {
                        Utilities.globalQueue.postRunnable(file::delete);
                        if (callback != null) {
                            callback.run(uri);
                        }
                    }));
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        });
    }

    public void addStickerToClipboard(TLRPC.Document document, Runnable callback) {
        if (document == null || MessageObject.isVideoSticker(document) || MessageObject.isAnimatedStickerDocument(document, true)) {
            return;
        }
        String path = resolveStickerPath(null, document);
        if (TextUtils.isEmpty(path)) {
            return;
        }
        File file = new File(path);
        if (file.exists()) {
            addFileToClipboard(file, callback);
        }
    }

    public MessageObject getMessageForRepeat(MessageObject selectedObject, MessageObject.GroupedMessages selectedObjectGroup) {
        MessageObject messageObject = null;
        if (selectedObjectGroup != null && !selectedObjectGroup.isDocuments) {
            messageObject = getTargetMessageObjectFromGroup(selectedObjectGroup);
        } else if (!TextUtils.isEmpty(selectedObject.messageOwner.message) || selectedObject.isAnyKindOfSticker()) {
            messageObject = selectedObject;
        }
        return messageObject;
    }

    private MessageObject getTargetMessageObjectFromGroup(MessageObject.GroupedMessages selectedObjectGroup) {
        MessageObject messageObject = null;
        for (MessageObject object : selectedObjectGroup.messages) {
            if (!TextUtils.isEmpty(object.messageOwner.message)) {
                if (messageObject != null) {
                    messageObject = null;
                    break;
                } else {
                    messageObject = object;
                }
            }
        }
        return messageObject;
    }

    public void createDeleteHistoryAlert(BaseFragment fragment, TLGen_Chat chat, TLRPC.TL_forumTopic forumTopic, long mergeDialogId, Theme.ResourcesProvider resourcesProvider) {
        createDeleteHistoryAlert(fragment, chat, forumTopic, mergeDialogId, -1, resourcesProvider);
    }

    private void createDeleteHistoryAlert(BaseFragment fragment, TLGen_Chat chat, TLRPC.TL_forumTopic forumTopic, long mergeDialogId, int before, Theme.ResourcesProvider resourcesProvider) {
        if (fragment == null || fragment.getParentActivity() == null || chat == null) {
            return;
        }

        Context context = fragment.getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(context, resourcesProvider);

        CheckBoxCell cell = before == -1 && forumTopic == null && ChatObject.isChannel(chat) && ChatObject.canUserDoAction(chat, ChatObject.ACTION_DELETE_MESSAGES) ? new CheckBoxCell(context, 1, resourcesProvider) : null;

        TextView messageTextView = new TextView(context);
        messageTextView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
        messageTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        messageTextView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP);

        FrameLayout frameLayout = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                if (cell != null) {
                    setMeasuredDimension(getMeasuredWidth(), getMeasuredHeight() + cell.getMeasuredHeight() + AndroidUtilities.dp(7));
                }
            }
        };
        builder.setView(frameLayout);

        AvatarDrawable avatarDrawable = new AvatarDrawable();
        avatarDrawable.setTextSize(AndroidUtilities.dp(12));
        avatarDrawable.setInfo(chat);

        BackupImageView imageView = new BackupImageView(context);
        imageView.setRoundRadius(AndroidUtilities.dp(20));
        if (forumTopic != null) {
            if (forumTopic.id == 1) {
                imageView.setImageDrawable(ForumUtilities.createGeneralTopicDrawable(context, 0.75f, Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider), false));
            } else {
                ForumUtilities.setTopicIcon(imageView, forumTopic, false, true, resourcesProvider);
            }
        } else {
            imageView.setForUserOrChat(chat, avatarDrawable);
        }
        frameLayout.addView(imageView, LayoutHelper.createFrame(40, 40, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP, 22, 5, 22, 0));

        TextView textView = new TextView(context);
        textView.setTextColor(Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, resourcesProvider));
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        textView.setTypeface(AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM));
        textView.setLines(1);
        textView.setMaxLines(1);
        textView.setSingleLine(true);
        textView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        textView.setText(getString(R.string.DeleteAllFromSelf));

        frameLayout.addView(textView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP, (LocaleController.isRTL ? 21 : 76), 11, (LocaleController.isRTL ? 76 : 21), 0));
        frameLayout.addView(messageTextView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP, 24, 57, 24, 9));

        if (cell != null) {
            boolean sendAs = ChatObject.getSendAsPeerId(chat, getMessagesController().getChatFull(chat.id), true) != getUserConfig().getClientUserId();
            cell.setBackground(Theme.getSelectorDrawable(false));
            cell.setText(getString(R.string.DeleteAllFromSelfAdmin), "", !ChatObject.shouldSendAnonymously(chat) && !sendAs, false);
            cell.setPadding(LocaleController.isRTL ? AndroidUtilities.dp(16) : AndroidUtilities.dp(8), 0, LocaleController.isRTL ? AndroidUtilities.dp(8) : AndroidUtilities.dp(16), 0);
            frameLayout.addView(cell, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.BOTTOM | Gravity.LEFT, 0, 0, 0, 0));
            cell.setOnClickListener(v -> {
                CheckBoxCell cell1 = (CheckBoxCell) v;
                cell1.setChecked(!cell1.isChecked(), true);
            });
        }

        if (before > 0) {
            messageTextView.setText(AndroidUtilities.replaceTags(LocaleController.formatString(R.string.DeleteAllFromSelfAlertBefore, LocaleController.formatDateForBan(before))));
        } else {
            messageTextView.setText(AndroidUtilities.replaceTags(getString(R.string.DeleteAllFromSelfAlert)));
        }

        builder.setNeutralButton(getString(R.string.DeleteAllFromSelfBefore), (dialog, which) -> showBeforeDatePickerAlert(fragment, before1 -> createDeleteHistoryAlert(fragment, chat, forumTopic, mergeDialogId, before1, resourcesProvider)));
        builder.setPositiveButton(getString(R.string.DeleteAll), (dialogInterface, i) -> {
            if (cell != null && cell.isChecked()) {
                showDeleteHistoryBulletin(fragment, 0, false, () -> getMessagesController().deleteUserChannelHistory(chat, getUserConfig().getCurrentUser(), null, 0), resourcesProvider);
            } else {
                deleteUserHistoryWithSearch(fragment, -chat.id, forumTopic != null ? forumTopic.id : 0, mergeDialogId, before == -1 ? getConnectionsManager().getCurrentTime() : before, (count, deleteAction) -> showDeleteHistoryBulletin(fragment, count, true, deleteAction, resourcesProvider));
            }
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        AlertDialog alertDialog = builder.create();
        fragment.showDialog(alertDialog);
        TextView button = (TextView) alertDialog.getButton(DialogInterface.BUTTON_POSITIVE);
        if (button != null) {
            button.setTextColor(Theme.getColor(Theme.key_text_RedBold, resourcesProvider));
        }
    }

    private void showBeforeDatePickerAlert(BaseFragment fragment, Utilities.Callback<Integer> callback) {
        Context context = fragment.getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(getString(R.string.DeleteAllFromSelfBefore));
        builder.setItems(new CharSequence[]{
                LocaleController.formatPluralString("Days", 1),
                LocaleController.formatPluralString("Weeks", 1),
                LocaleController.formatPluralString("Months", 1),
                getString(R.string.UserRestrictionsCustom)
        }, (dialog1, which) -> {
            switch (which) {
                case 0:
                    callback.run(getConnectionsManager().getCurrentTime() - 60 * 60 * 24);
                    break;
                case 1:
                    callback.run(getConnectionsManager().getCurrentTime() - 60 * 60 * 24 * 7);
                    break;
                case 2:
                    callback.run(getConnectionsManager().getCurrentTime() - 60 * 60 * 24 * 30);
                    break;
                case 3: {
                    DatePickerDialog dateDialog = getDatePickerDialog(fragment, callback, context);

                    final DatePicker datePicker = dateDialog.getDatePicker();

                    datePicker.setMinDate(1375315200000L);
                    datePicker.setMaxDate(System.currentTimeMillis());

                    dateDialog.setButton(DialogInterface.BUTTON_POSITIVE, getString(R.string.Set), dateDialog);
                    dateDialog.setButton(DialogInterface.BUTTON_NEGATIVE, getString(R.string.Cancel), (dialog2, which2) -> {
                    });
                    dateDialog.setOnShowListener(dialog12 -> {
                        int count = datePicker.getChildCount();
                        for (int b = 0; b < count; b++) {
                            View child = datePicker.getChildAt(b);
                            ViewGroup.LayoutParams layoutParams = child.getLayoutParams();
                            layoutParams.width = LayoutHelper.MATCH_PARENT;
                            child.setLayoutParams(layoutParams);
                        }
                    });
                    fragment.showDialog(dateDialog);
                    break;
                }
            }
            builder.getDismissRunnable().run();
        });
        fragment.showDialog(builder.create());
    }

    @NonNull
    private static DatePickerDialog getDatePickerDialog(BaseFragment fragment, Utilities.Callback<Integer> callback, Context context) {
        Calendar calendar = Calendar.getInstance();
        return new DatePickerDialog(context, (view1, year1, month, dayOfMonth1) -> {
            TimePickerDialog timeDialog = new TimePickerDialog(context, (view11, hourOfDay, minute) -> {
                calendar.set(year1, month, dayOfMonth1, hourOfDay, minute);
                callback.run((int) (calendar.getTimeInMillis() / 1000));
            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true);
            timeDialog.setButton(DialogInterface.BUTTON_POSITIVE, getString(R.string.Set), timeDialog);
            timeDialog.setButton(DialogInterface.BUTTON_NEGATIVE, getString(R.string.Cancel), (dialog3, which3) -> {
            });
            fragment.showDialog(timeDialog);
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH));
    }

    public static void showDeleteHistoryBulletin(BaseFragment fragment, int count, boolean search, Runnable delayedAction, Theme.ResourcesProvider resourcesProvider) {
        if (fragment.getParentActivity() == null) {
            if (delayedAction != null) {
                delayedAction.run();
            }
            return;
        }
        Bulletin.ButtonLayout buttonLayout;
        if (search) {
            final Bulletin.TwoLineLottieLayout layout = new Bulletin.TwoLineLottieLayout(fragment.getParentActivity(), resourcesProvider);
            layout.titleTextView.setText(getString(R.string.DeleteAllFromSelfDone));
            layout.subtitleTextView.setText(LocaleController.formatPluralString("MessagesDeletedHint", count));
            layout.setTimer();
            buttonLayout = layout;
        } else {
            final Bulletin.LottieLayout layout = new Bulletin.LottieLayout(fragment.getParentActivity(), resourcesProvider);
            layout.textView.setText(getString(R.string.DeleteAllFromSelfDone));
            layout.setTimer();
            buttonLayout = layout;
        }
        buttonLayout.setButton(new Bulletin.UndoButton(fragment.getParentActivity(), true, resourcesProvider).setDelayedAction(delayedAction));
        Bulletin.make(fragment, buttonLayout, Bulletin.DURATION_PROLONG).show();
    }

    private void deleteUserHistoryWithSearch(BaseFragment fragment, final long dialogId, int replyMessageId, final long mergeDialogId, int before, SearchMessagesResultCallback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            ArrayList<Integer> messageIds = new ArrayList<>();
            var latch = new CountDownLatch(1);
            var peer = getMessagesController().getInputPeer(dialogId);
            var fromId = MessagesController.getInputPeer(getUserConfig().getCurrentUser());
            doSearchMessages(fragment, latch, messageIds, peer, replyMessageId, fromId, before, Integer.MAX_VALUE, 0);
            try {
                latch.await();
            } catch (Exception e) {
                FileLog.e(e);
            }
            if (!messageIds.isEmpty()) {
                ArrayList<ArrayList<Integer>> lists = new ArrayList<>();
                final int N = messageIds.size();
                for (int i = 0; i < N; i += 100) {
                    lists.add(new ArrayList<>(messageIds.subList(i, Math.min(N, i + 100))));
                }
                Runnable deleteAction = () -> {
                    for (ArrayList<Integer> list : lists) {
                        for (int msgId : list) {
                            AyuState.permitDeleteMessage(dialogId, msgId);
                        }
                        getMessagesController().deleteMessages(list, null, null, dialogId, 0, true, 0);
                    }
                };
                AndroidUtilities.runOnUIThread(callback != null ? () -> callback.run(messageIds.size(), deleteAction) : deleteAction);
            }
            if (mergeDialogId != 0) {
                deleteUserHistoryWithSearch(fragment, mergeDialogId, 0, 0, before, null);
            }
        });
    }

    private interface SearchMessagesResultCallback {
        void run(int count, Runnable deleteAction);
    }

    private void doSearchMessages(BaseFragment fragment, CountDownLatch latch, ArrayList<Integer> messageIds, TLGen_InputPeer peer, int replyMessageId, TLGen_InputPeer fromId, int before, int offsetId, long hash) {
        var req = new TLMethod_messages_search();
        req.peer = peer;
        req.limit = 100;
        req.q = "";
        req.offset_id = offsetId;
        req.filter = new TLGen_MessagesFilter_inputMessagesFilterEmpty();
        long dialogId = DialogObject.getPeerDialogId(peer);
        boolean isMonoForum = getMessagesStorage().isMonoForum(dialogId);
        if (!isMonoForum) {
            req.from_id = fromId;
            req.flags |= 1;
        }
        if (replyMessageId != 0) {
            if (isMonoForum) {
                req.saved_peer_id = getMessagesController().getInputPeer(replyMessageId);
                req.flags |= 4;
            } else {
                req.top_msg_id = replyMessageId;
                req.flags |= 2;
            }
        }
        req.hash = hash;
        getConnectionsManager().sendRequest(req, (response, error) -> {
            if (response instanceof TLGen_messages_Messages res) {
                if (response instanceof TLGen_messages_Messages_messagesNotModified || res.messages.isEmpty()) {
                    latch.countDown();
                    return;
                }
                var newOffsetId = offsetId;
                for (TLRPC.Message message : res.messages) {
                    newOffsetId = Math.min(newOffsetId, message.id);
                    if (!message.out || message.post || message.date >= before) {
                        continue;
                    }
                    messageIds.add(message.id);
                }
                doSearchMessages(fragment, latch, messageIds, peer, replyMessageId, fromId, before, newOffsetId, calcMessagesHash(res.messages));
            } else {
                if (error != null) {
                    AndroidUtilities.runOnUIThread(() -> AlertsCreator.showSimpleAlert(fragment, getString(R.string.ErrorOccurred) + "\n" + error.text));
                }
                latch.countDown();
            }
        }, ConnectionsManager.RequestFlagFailOnServerErrors);
    }

    private long calcMessagesHash(ArrayList<TLRPC.Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return 0;
        }
        long acc = 0;
        for (TLRPC.Message message : messages) {
            acc = MediaDataController.calcHash(acc, message.id);
        }
        return acc;
    }

    public static String getTextOrBase64(byte[] data) {
        try {
            return utf8Decoder.decode(ByteBuffer.wrap(data)).toString();
        } catch (CharacterCodingException e) {
            return Base64.encodeToString(data, Base64.NO_PADDING | Base64.NO_WRAP);
        }
    }

    public void clearMessageFiles(MessageObject messageObject, Runnable done) {
        if (messageObject == null) {
            if (done != null) {
                AndroidUtilities.runOnUIThread(done);
            }
            return;
        }
        ArrayList<MessageObject> list = new ArrayList<>(1);
        list.add(messageObject);
        clearMessageFiles(list, done);
    }

    public void clearMessageFiles(List<MessageObject> messageObjects, Runnable done) {
        if (messageObjects == null || messageObjects.isEmpty()) {
            if (done != null) {
                AndroidUtilities.runOnUIThread(done);
            }
            return;
        }
        ArrayList<MessageObject> targets = new ArrayList<>(messageObjects);
        for (MessageObject obj : targets) {
            cancelDownloadsForMessage(obj);
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                for (MessageObject obj : targets) {
                    if (obj == null) {
                        continue;
                    }
                    ArrayList<File> files = getFilesToMessage(obj);
                    deleteFileList(files);
                    obj.checkMediaExistance();
                    obj.loadedFileSize = 0;
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            if (done != null) {
                AndroidUtilities.runOnUIThread(done);
            }
        });
    }

    public void clearDocumentFiles(TLRPC.Document document, Runnable done) {
        if (document == null) {
            if (done != null) {
                AndroidUtilities.runOnUIThread(done);
            }
            return;
        }
        getFileLoader().cancelLoadFile(document, true);
        Utilities.globalQueue.postRunnable(() -> {
            try {
                ArrayList<File> files = new ArrayList<>();
                collectFilesForDocument(document, files);
                deleteFileList(files);
            } catch (Exception e) {
                FileLog.e(e);
            }
            if (done != null) {
                AndroidUtilities.runOnUIThread(done);
            }
        });
    }

    public boolean hasLocalOrLoadingDocument(TLRPC.Document document) {
        if (document == null) {
            return false;
        }
        String attachName = FileLoader.getAttachFileName(document);
        if (!TextUtils.isEmpty(attachName) && getFileLoader().isLoadingFile(attachName)) {
            return true;
        }
        ArrayList<File> files = new ArrayList<>();
        collectFilesForDocument(document, files);
        for (File file : files) {
            if (file != null && file.exists()) {
                return true;
            }
        }
        return false;
    }

    public ArrayList<File> getFilesToMessage(MessageObject messageObject) {
        ArrayList<File> files = new ArrayList<>();
        if (messageObject == null || messageObject.messageOwner == null) {
            return files;
        }
        if (!TextUtils.isEmpty(messageObject.messageOwner.attachPath)) {
            files.add(new File(messageObject.messageOwner.attachPath));
        }
        File messagePath = getFileLoader().getPathToMessage(messageObject.messageOwner);
        if (messagePath != null) {
            files.add(messagePath);
        }
        TLRPC.Document primaryDoc = messageObject.getDocument();
        if (primaryDoc != null) {
            collectFilesForDocument(primaryDoc, files);
        }
        for (TLRPC.Document doc : MessageFileHelper.collectDocuments(messageObject.messageOwner)) {
            collectFilesForDocument(doc, files);
        }
        File tempDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE);
        for (TLRPC.Photo photo : MessageFileHelper.collectPhotos(messageObject.messageOwner)) {
            if (photo.sizes != null) {
                for (TLRPC.PhotoSize size : photo.sizes) {
                    if (size == null) {
                        continue;
                    }
                    addIfNotNull(files, getFileLoader().getPathToAttach(size, false));
                    addIfNotNull(files, getFileLoader().getPathToAttach(size, true));
                    MessageFileHelper.collectPhotoLocationTempFiles(tempDir, size.location, files);
                }
            }
        }
        return files;
    }

    private void cancelDownloadsForMessage(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return;
        }
        TLRPC.Document primaryDoc = messageObject.getDocument();
        if (primaryDoc != null) {
            getFileLoader().cancelLoadFile(primaryDoc, true);
        }
        for (TLRPC.Document doc : MessageFileHelper.collectDocuments(messageObject.messageOwner)) {
            getFileLoader().cancelLoadFile(doc, true);
        }
        for (TLRPC.Photo photo : MessageFileHelper.collectPhotos(messageObject.messageOwner)) {
            if (photo.sizes != null) {
                for (TLRPC.PhotoSize size : photo.sizes) {
                    if (size != null && size.location != null) {
                        getFileLoader().cancelLoadFile(size.location, null, true);
                    }
                }
            }
        }
    }

    private void collectFilesForDocument(TLRPC.Document document, List<File> out) {
        if (document == null || out == null) {
            return;
        }
        addIfNotNull(out, getFileLoader().getPathToAttach(document, false));
        addIfNotNull(out, getFileLoader().getPathToAttach(document, true));
        MessageFileHelper.collectDocumentTempFiles(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), document, out);
    }

    private static void addIfNotNull(List<File> out, File file) {
        if (file != null) {
            out.add(file);
        }
    }

    private static void deleteFileList(List<File> files) {
        if (files == null) {
            return;
        }
        HashSet<String> visited = new HashSet<>();
        for (File file : files) {
            if (file == null) {
                continue;
            }
            if (!visited.add(file.getAbsolutePath())) {
                continue;
            }
            if (file.exists() && !file.delete()) {
                file.deleteOnExit();
            }
        }
    }

    public static boolean shouldSkipTranslation(String message) {
        if (TextUtils.isEmpty(message)) {
            return true;
        }
        final int len = message.length();
        int wordStart = 0;
        for (int i = 0; i <= len; i++) {
            if (i == len || Character.isWhitespace(message.charAt(i))) {
                if (wordStart < i) {
                    if (!isSkippedWord(message, wordStart, i)) {
                        return false;
                    }
                }
                wordStart = i + 1;
            }
        }
        return true;
    }

    private static boolean isSkippedWord(String message, int start, int end) {
        int wordLen = end - start;
        if (wordLen == 0) return true;
        char firstChar = message.charAt(start);
        return switch (firstChar) {
            case '@', '#', '/' -> true;
            case 'h' -> {
                if (wordLen >= 8) {
                    yield message.startsWith("http://", start) || message.startsWith("https://", start);
                } else if (wordLen == 7) {
                    yield message.startsWith("http://", start);
                }
                yield false;
            }
            case 'f' -> {
                if (wordLen >= 6) {
                    yield message.startsWith("ftp://", start);
                }
                yield false;
            }
            default -> false;
        };
    }

    public void detectLanguageNow(MessageObject messageObject) {
        final long dialogId = messageObject.getDialogId();
        LanguageDetector.detectLanguage(messageObject.messageOwner.message, lng -> AndroidUtilities.runOnUIThread(() -> {
            String detectedLanguage = lng;
            if (detectedLanguage == null) {
                detectedLanguage = UNKNOWN_LANGUAGE;
            }
            messageObject.messageOwner.originalLanguage = detectedLanguage;
            getMessagesStorage().updateMessageCustomParams(dialogId, messageObject.messageOwner);
        }), err -> AndroidUtilities.runOnUIThread(() -> {
            messageObject.messageOwner.originalLanguage = UNKNOWN_LANGUAGE;
            getMessagesStorage().updateMessageCustomParams(dialogId, messageObject.messageOwner);
        }));
    }

    public static String getMessagePlainText(MessageObject messageObject, MessageObject.GroupedMessages messageGroup) {
        if (messageGroup != null) {
            MessageObject captionMessage = messageGroup.findCaptionMessageObject();
            if (captionMessage != null && !TextUtils.isEmpty(captionMessage.caption)) {
                return captionMessage.caption.toString();
            }
        }
        if (messageObject == null) {
            return null;
        }
        if (messageObject.isPoll()) {
            TLGen_Poll poll = ((TLRPC.TL_messageMediaPoll) messageObject.messageOwner.media).poll;
            StringBuilder pollText = new StringBuilder(poll.question.text).append("\n");
            for (TLRPC.PollAnswer answer : poll.answers) {
                pollText.append("\n\uD83D\uDD18 ");
                pollText.append(answer.text.text);
            }
            return pollText.toString();
        } else if (!TextUtils.isEmpty(messageObject.getVoiceTranscription())) {
            return messageObject.messageOwner.voiceTranscription;
        }
        return messageObject.messageOwner.message;
    }

    public static CharSequence getMessagePlainTextFull(MessageObject messageObject, MessageObject.GroupedMessages messageGroup) {
        StringBuilder text = new StringBuilder();
        if (messageGroup != null) {
            for (var groupedMessage : messageGroup.messages) {
                text.append(getMessagePlainText(groupedMessage, null));
            }
        }
        if (messageObject != null && messageObject.messageOwner != null) {
            if (messageObject.isPoll()) {
                TLGen_Poll poll = ((TLRPC.TL_messageMediaPoll) messageObject.messageOwner.media).poll;
                StringBuilder pollText = new StringBuilder(poll.question.text).append("\n");
                for (TLRPC.PollAnswer answer : poll.answers) {
                    pollText.append("\n\uD83D\uDD18 ");
                    pollText.append(answer.text.text);
                }
                text.append(pollText);
            } else if (!TextUtils.isEmpty(messageObject.getVoiceTranscription())) {
                text.append(messageObject.messageOwner.voiceTranscription);
            } else {
                text.append(messageObject.messageOwner.message);
            }
        }
        return text.toString();
    }

    public static boolean messageObjectIsFile(int type, MessageObject messageObject) {
        return messageObjectIsFile(type, messageObject, null);
    }

    public static boolean messageObjectIsFile(int type, MessageObject messageObject, MessageObject.GroupedMessages group) {
        if (messageObject == null) {
            return false;
        }
        boolean hasPrimaryDocument = messageObject.getDocument() != null;
        boolean hasAttachPath = messageObject.messageOwner != null && !TextUtils.isEmpty(messageObject.messageOwner.attachPath);
        boolean hasGroupFile = false;
        if (group != null && group.messages != null) {
            for (MessageObject item : group.messages) {
                if (item != null && item != messageObject && messageObjectIsFile(item.type, item, null)) {
                    hasGroupFile = true;
                    break;
                }
            }
        }
        return MessageFileHelper.hasClearableFile(
            type,
            messageObject.messageOwner,
            hasPrimaryDocument,
            messageObject.loadedFileSize,
            hasAttachPath,
            hasGroupFile
        );
    }

    public boolean shouldKeepLocalMessageOnRestrictedEdit(TLRPC.Message oldMessage, TLRPC.Message newMessage) {
        if (oldMessage == null || newMessage == null) {
            return false;
        }
        return (oldMessage.restriction_reason == null || oldMessage.restriction_reason.isEmpty()) &&
                newMessage.restriction_reason != null && !newMessage.restriction_reason.isEmpty();
    }

    // Merged from xyz.nextalone.nagram.helper.MessageHelper.kt

    private static final SpannableStringBuilder[] spannedStrings = new SpannableStringBuilder[5];
    private static final Pattern ZALGO_CLEANUP = Pattern.compile("(?<=^|[\\s\\p{Z}])\\p{M}+|\\p{M}{3,}|(?:\\uD807[\\uDCA0-\\uDCB6]){2,}");

    public static void addMessageToClipboard(MessageObject selectedObject, Runnable callback) {
        String path = getPathToMessage(selectedObject);
        if (!TextUtils.isEmpty(path)) {
            File file = new File(path);
            if (file.exists()) {
                addFileToClipboard(file, callback);
            }
        }
    }

    public static void addMessageToClipboardAsSticker(MessageObject selectedObject, Runnable callback) {
        String path = getPathToMessage(selectedObject);
        try {
            if (!TextUtils.isEmpty(path)) {
                Bitmap image = BitmapFactory.decodeFile(path);
                if (image != null) {
                    File file2 = path.endsWith(".jpg") ? new File(path.replace(".jpg", ".webp")) : new File(path + ".webp");
                    try (FileOutputStream stream = new FileOutputStream(file2)) {
                        if (Build.VERSION.SDK_INT >= 30) {
                            image.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, stream);
                        } else {
                            image.compress(Bitmap.CompressFormat.WEBP, 100, stream);
                        }
                    } finally {
                        image.recycle();
                    }
                    addFileToClipboard(file2, callback);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static void addFileToClipboard(File file, Runnable callback) {
        try {
            Context context = ApplicationLoader.applicationContext;
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            Uri uri = FileProvider.getUriForFile(context, ApplicationLoader.getApplicationId() + ".provider", file);
            ClipData clip = ClipData.newUri(context.getContentResolver(), "label", uri);
            clipboard.setPrimaryClip(clip);
            if (callback != null) callback.run();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static String showForwardDate(MessageObject obj, String orig) {
        long date = obj.messageOwner != null && obj.messageOwner.fwd_from != null ? obj.messageOwner.fwd_from.date : 0;
        String day = LocaleController.formatDate(date);
        String time = LocaleController.getInstance().getFormatterDay().format(new Date(date * 1000L));
        boolean enabled = NyaConfig.INSTANCE.getDateOfForwardedMsg().Bool();
        if (!enabled || date == 0) {
            return orig;
        } else {
            if (day.equals(time)) {
                return orig + " · " + day;
            } else {
                return orig + " · " + day + ' ' + time;
            }
        }
    }

    public static String zalgoFilter(String text) {
        CharSequence res = zalgoFilter((CharSequence) text);
        return res == null ? "" : res.toString();
    }

    public static CharSequence zalgoFilter(CharSequence text) {
        if (TextUtils.isEmpty(text)) return "";
        if (!NyaConfig.INSTANCE.getZalgoFilter().Bool()) return text;
        if (text.length() < 4 || text.length() > 2048) return text;
        Matcher matcher = ZALGO_CLEANUP.matcher(text);
        if (!matcher.find()) return text;

        if (!(text instanceof Spannable)) {
            return ZALGO_CLEANUP.matcher(text).replaceAll("");
        }

        SpannableStringBuilder ssb = new SpannableStringBuilder(text);
        matcher = ZALGO_CLEANUP.matcher(ssb);
        List<int[]> ranges = new ArrayList<>();

        while (matcher.find()) {
            ranges.add(new int[]{matcher.start(), matcher.end()});
        }

        for (int i = ranges.size() - 1; i >= 0; i--) {
            int[] range = ranges.get(i);
            ssb.delete(range[0], range[1]);
        }

        return ssb;
    }

    public static boolean containsMarkdown(CharSequence text) {
        CharSequence newText = AndroidUtilities.getTrimmedString(text);
        var message = new CharSequence[]{AndroidUtilities.getTrimmedString(newText)};
        var entities = MediaDataController.getInstance(UserConfig.selectedAccount).getEntities(message, true);
        return entities != null && !entities.isEmpty();
    }

    public static boolean canSendAsDice(String text, ChatActivity parentFragment, long dialog_id) {
        boolean canSendGames = true;
        if (DialogObject.isChatDialog(dialog_id)) {
            TLGen_Chat chat = parentFragment.getMessagesController().getChat(-dialog_id);
            canSendGames = ChatObject.canSendStickers(chat);
        }
        // noinspection UnnecessaryUnicodeEscape
        return canSendGames && parentFragment.getMessagesController().diceEmojies.contains(text.replace("\ufe0f", ""));
    }

    private static String formatTime(int timestamp) {
        return LocaleController.formatString(R.string.formatDateAtTime,
                LocaleController.getInstance().getFormatterYear().format(new Date(timestamp * 1000L)),
                LocaleController.getInstance().getFormatterDay().format(new Date(timestamp * 1000L)));
    }

    public static CharSequence getTimeHintText(MessageObject messageObject) {
        SpannableStringBuilder text = new SpannableStringBuilder();
        if (spannedStrings[3] == null) {
            spannedStrings[3] = new SpannableStringBuilder("\u200B");
            spannedStrings[3].setSpan(new ColoredImageSpan(Theme.chat_timeHintSentDrawable), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        text.append(spannedStrings[3]);
        text.append(' ');
        text.append(formatTime(messageObject.messageOwner.date));
        if (messageObject.messageOwner.edit_date != 0) {
            text.append("\n");
            if (spannedStrings[1] == null) {
                spannedStrings[1] = new SpannableStringBuilder("\u200B");
                spannedStrings[1].setSpan(new ColoredImageSpan(Theme.chat_editDrawable), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            text.append(spannedStrings[1]);
            text.append(' ');
            text.append(formatTime(messageObject.messageOwner.edit_date));
        }
        if (messageObject.messageOwner.fwd_from != null && messageObject.messageOwner.fwd_from.date != 0) {
            text.append("\n");
            if (spannedStrings[4] == null) {
                spannedStrings[4] = new SpannableStringBuilder("\u200B");
                ColoredImageSpan span = new ColoredImageSpan(Theme.chat_timeHintForwardDrawable);
                span.setSize(AndroidUtilities.dp(12f));
                spannedStrings[4].setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            text.append(spannedStrings[4]);
            text.append(' ');
            text.append(formatTime(messageObject.messageOwner.fwd_from.date));
        }
        return text;
    }

    public boolean isBlockedUser(long senderId) {
        if (!NyaConfig.ignoreBlocked.Bool()) {
            return false;
        }
        return getMessagesController().blockePeers.indexOfKey(senderId) >= 0 || AyuFilter.isCustomFilteredPeer(senderId);
    }

    public boolean isBlockedOrFiltered(TLRPC.Message message) {
        if (message == null) {
            return false;
        }
        return isBlockedOrFiltered(new MessageObject(currentAccount, message, false, false));
    }

    public boolean isBlockedOrFiltered(MessageObject message) {
        if (message == null) {
            return false;
        }
        long fromId = message.getFromChatId();
        boolean blocked = isBlockedUser(fromId) || AyuFilter.isBlockedChannel(fromId)
                || AyuFilter.isForwardedFromBlocked(currentAccount, message)
                || (message.replyMessageObject != null && AyuFilter.isForwardedFromBlocked(currentAccount, message.replyMessageObject));
        return blocked || AyuFilter.isFiltered(message, null);
    }

    public static void copyVideoFrameToClipboard(File videoFile, long positionMs, View bulletinContainer, Theme.ResourcesProvider resourcesProvider, Runnable fallbackAction) {
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bitmap = null;
            if (videoFile != null && videoFile.exists()) {
                bitmap = createVideoFrameBitmap(videoFile, positionMs);
            }
            if (bitmap == null) {
                if (fallbackAction != null) {
                    AndroidUtilities.runOnUIThread(fallbackAction);
                }
                return;
            }
            saveFrameBitmapToClipboard(bitmap, bulletinContainer, resourcesProvider);
        });
    }

    public static Bitmap createVideoFrameBitmap(File videoFile, long positionMs) {
        Bitmap bitmap = null;
        AnimatedFileDrawable fileDrawable = null;
        try {
            fileDrawable = new AnimatedFileDrawable(videoFile, true, 0, 0, null, null, null, 0, 0, true, null);
            bitmap = fileDrawable.getFrameAtTime(positionMs, true);
        } catch (Exception e) {
            FileLog.e(e);
        } finally {
            if (fileDrawable != null) {
                fileDrawable.recycle();
            }
        }
        if (bitmap == null) {
            bitmap = SendMessagesHelper.createVideoThumbnailAtTime(videoFile.getAbsolutePath(), positionMs * 1000);
        }
        return bitmap;
    }

    public static void saveFrameBitmapToClipboard(Bitmap bitmap, View bulletinContainer, Theme.ResourcesProvider resourcesProvider) {
        if (bitmap == null) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            File tempFile = null;
            boolean saved = false;
            try {
                File cacheDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE);
                tempFile = new File(cacheDir, "frame_" + System.currentTimeMillis() + ".png");
                try (FileOutputStream fos = new FileOutputStream(tempFile)) {
                    saved = bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
                }
            } catch (Exception e) {
                FileLog.e(e);
            } finally {
                try {
                    bitmap.recycle();
                } catch (Exception ignore) {
                }
            }
            if (!saved) {
                if (tempFile != null) {
                    try {
                        if (!tempFile.delete()) {
                            tempFile.deleteOnExit();
                        }
                    } catch (Exception ignore) {
                    }
                }
                return;
            }
            final File finalTempFile = tempFile;
            AndroidUtilities.runOnUIThread(() -> {
                Runnable callback = null;
                if (bulletinContainer instanceof FrameLayout container) {
                    callback = () -> BulletinFactory.of(container, resourcesProvider).createCopyBulletin(getString(R.string.PhotoCopied)).show();
                }
                addFileToClipboard(finalTempFile, callback);
            });
        });
    }

    public static ArrayList<TLRPC.MessageEntity> reparseMessageEntities(ArrayList<TLRPC.MessageEntity> translatedEntities) {
        if (translatedEntities == null) {
            return null;
        }
        if (!NyaConfig.INSTANCE.getTranslatorKeepMarkdown().Bool()) {
            ArrayList<TLRPC.MessageEntity> entities = new ArrayList<>();
            for (TLRPC.MessageEntity entity : translatedEntities) {
                boolean isMarkdownEntity = entity instanceof TLRPC.TL_messageEntitySpoiler;
                isMarkdownEntity |= entity instanceof TLRPC.TL_messageEntityBold;
                isMarkdownEntity |= entity instanceof TLRPC.TL_messageEntityItalic;
                isMarkdownEntity |= entity instanceof TLRPC.TL_messageEntityCode;
                isMarkdownEntity |= entity instanceof TLRPC.TL_messageEntityStrike;
                isMarkdownEntity |= entity instanceof TLRPC.TL_messageEntityUnderline;
                if (!isMarkdownEntity) {
                    entities.add(entity);
                }
            }
            return entities;
        }
        return translatedEntities;
    }

    public static ArrayList<TLRPC.MessageEntity> getEntitiesForText(MessageObject messageObject, CharSequence text, boolean summarized) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return null;
        }
        if (messageObject.hasPanguApplied() && (text == messageObject.messageText || text == messageObject.caption || TextUtils.equals(text, messageObject.getPanguSpacedText()))) {
            return messageObject.getPanguSpacedEntities();
        }
        final TLRPC.Message messageOwner = messageObject.messageOwner;
        if (summarized) {
            if (messageObject.translated && messageOwner.translatedSummaryText != null) {
                return mergeAppendTranslatedEntities(
                    messageOwner.summaryText != null ? messageOwner.summaryText.entities : null,
                    messageOwner.translatedSummaryText,
                    text
                );
            } else if (messageOwner.summaryText != null) {
                return messageOwner.summaryText.entities;
            }
            return null;
        }
        if (messageObject.translated) {
            if (messageOwner.voiceTranscriptionOpen) {
                return messageOwner.translatedVoiceTranscription != null ? messageOwner.translatedVoiceTranscription.entities : null;
            } else {
                return messageOwner.translatedText != null ? mergeAppendTranslatedEntities(messageOwner.entities, messageOwner.translatedText, text) : null;
            }
        }
        if (messageOwner.translated && messageOwner.translatedText != null) {
            return mergeAppendTranslatedEntities(messageOwner.entities, messageOwner.translatedText, text);
        }
        return messageOwner.entities;
    }

    public static ArrayList<TLRPC.MessageEntity> mergeAppendTranslatedEntities(ArrayList<TLRPC.MessageEntity> baseEntities, TLRPC.TL_textWithEntities translatedText, CharSequence fullText) {
        if (fullText == null || translatedText == null || TextUtils.isEmpty(translatedText.text) || translatedText.entities == null) {
            return baseEntities;
        }
        final int fullLen = fullText.length();
        final int translatedLen = translatedText.text.length();
        if (translatedLen == 0 || fullLen < translatedLen) {
            return baseEntities;
        }
        final int translatedOffset = fullLen - translatedLen;
        final ArrayList<TLRPC.MessageEntity> translatedEntities = reparseMessageEntities(translatedText.entities);
        if (translatedEntities == null) {
            return baseEntities;
        }
        if (translatedOffset == 0) {
            return translatedEntities;
        }
        if (!TextUtils.regionMatches(fullText, translatedOffset, translatedText.text, 0, translatedLen)) {
            return baseEntities;
        }
        final ArrayList<TLRPC.MessageEntity> merged = new ArrayList<>();
        if (baseEntities != null) {
            merged.addAll(baseEntities);
        }
        for (int i = 0, size = translatedEntities.size(); i < size; i++) {
            final TLRPC.MessageEntity entity = translatedEntities.get(i);
            if (entity == null) {
                continue;
            }
            final TLRPC.MessageEntity copied = copyMessageEntity(entity);
            if (copied == null) {
                continue;
            }
            copied.offset += translatedOffset;
            if (copied.length <= 0 || copied.offset < 0 || copied.offset >= fullLen) {
                continue;
            }
            if (copied.offset + copied.length > fullLen) {
                copied.length = fullLen - copied.offset;
            }
            merged.add(copied);
        }
        return merged;
    }

    public static TLRPC.MessageEntity copyMessageEntity(TLRPC.MessageEntity entity) {
        if (entity == null) {
            return null;
        }
        NativeByteBuffer data = null;
        try {
            data = new NativeByteBuffer(entity.getObjectSize());
            entity.serializeToStream(data);
            data.rewind();
            final int constructor = data.readInt32(true);
            final TLRPC.MessageEntity result = TLRPC.MessageEntity.TLdeserialize(data, constructor, true);
            if (result instanceof TLRPC.TL_messageEntityCustomEmoji && entity instanceof TLRPC.TL_messageEntityCustomEmoji) {
                ((TLRPC.TL_messageEntityCustomEmoji) result).document = ((TLRPC.TL_messageEntityCustomEmoji) entity).document;
            }
            return result;
        } catch (Exception e) {
            FileLog.e(e);
        } finally {
            if (data != null) {
                data.reuse();
            }
        }
        return null;
    }

    public static boolean shouldKeepOriginalForManualTranslation(int translatorMode) {
        return translatorMode == MessageTransKt.TRANSLATE_MODE_WITH_ORIGINAL_MANUAL_ONLY
            || translatorMode == MessageTransKt.TRANSLATE_MODE_WITH_ORIGINAL_ALL;
    }

    public static boolean shouldKeepOriginalForDisplay(int translatorMode, boolean manualTranslated, boolean autoTranslated) {
        if (translatorMode == MessageTransKt.TRANSLATE_MODE_WITH_ORIGINAL_ALL) {
            return manualTranslated || autoTranslated;
        }
        return translatorMode == MessageTransKt.TRANSLATE_MODE_WITH_ORIGINAL_MANUAL_ONLY && manualTranslated;
    }

    public static String buildTranslatedDisplayText(CharSequence originalText, TLRPC.TL_textWithEntities translatedText, boolean keepOriginal) {
        return buildTranslatedDisplayText(originalText, translatedText != null ? translatedText.text : null, keepOriginal);
    }

    public static String buildTranslatedDisplayText(CharSequence originalText, String translatedText, boolean keepOriginal) {
        if (TextUtils.isEmpty(translatedText)) {
            return originalText == null ? "" : originalText.toString();
        }
        if (!keepOriginal || TextUtils.isEmpty(originalText)) {
            return translatedText;
        }
        return originalText + MessageTransKt.TRANSLATION_SEPARATOR + translatedText;
    }

    private CharSequence extractMessageCaption(MessageObject messageObject, MessageObject.GroupedMessages messageGroup) {
        if (messageObject == null) return null;
        if (messageObject.hasPanguApplied() && messageObject.messageOwner != null && !TextUtils.isEmpty(messageObject.messageOwner.message)) {
            return messageObject.messageOwner.message;
        }
        if (messageObject.caption != null) {
            return messageObject.caption;
        }
        if (messageObject.messageOwner != null && !TextUtils.isEmpty(messageObject.messageOwner.message)) {
            return messageObject.messageOwner.message;
        }
        if (messageObject.messageText != null) {
            return messageObject.messageText;
        }
        return ChatActivity.getMessageCaption(messageObject, messageGroup, null);
    }

    public boolean sendMessageAsCopy(MessageObject messageObject, MessageObject.GroupedMessages messageGroup, long targetDialogId, MessageObject replyTo, MessageObject replyToTopMsg, ChatActivity.ReplyQuote quote, boolean notify, int scheduleDate, int mode, String quickReplyShortcut, int quickReplyShortcutId, long payStars, long monoForumPeerId, MessageSuggestionParams suggestionParams) {
        return sendMessageAsCopy(messageObject, messageGroup, targetDialogId, replyTo, replyToTopMsg, quote, notify, scheduleDate, mode, quickReplyShortcut, quickReplyShortcutId, payStars, monoForumPeerId, suggestionParams, true);
    }

    private boolean sendMessageAsCopy(MessageObject messageObject, MessageObject.GroupedMessages messageGroup, long targetDialogId, MessageObject replyTo, MessageObject replyToTopMsg, ChatActivity.ReplyQuote quote, boolean notify, int scheduleDate, int mode, String quickReplyShortcut, int quickReplyShortcutId, long payStars, long monoForumPeerId, MessageSuggestionParams suggestionParams, boolean tryReference) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return false;
        }
        SendMessageChatArguments sendMessageChatArguments = createSendMessageChatArguments(quickReplyShortcut, quickReplyShortcutId);
        CharSequence caption = extractMessageCaption(messageObject, messageGroup);
        if (caption == null && (messageObject.type == 0 || messageObject.isAnimatedEmoji())) {
            caption = ChatActivity.getMessageContent(messageObject, 0, false);
        }
        ArrayList<TLRPC.MessageEntity> entities = messageObject.messageOwner != null ? messageObject.messageOwner.entities : null;
        if ((messageObject.isSticker() || messageObject.isAnimatedSticker()) && messageObject.getDocument() != null) {
            SendMessagesHelper.getInstance(currentAccount).sendSticker(messageObject.getDocument(), null, targetDialogId, null, null, replyTo, replyToTopMsg, null, quote, null, notify, scheduleDate, 0, false, null, sendMessageChatArguments, payStars, monoForumPeerId, suggestionParams);
            return true;
        }
        if (tryReference && canTryReferenceSend(targetDialogId, quote, quickReplyShortcut, quickReplyShortcutId, payStars, suggestionParams) && CopyReferenceSender.canSendByReference(messageObject)) {
            ArrayList<MessageObject> single = new ArrayList<>();
            single.add(messageObject);
            Runnable fallback = () -> downloadThen(single, () -> {
                if (!sendMessageAsCopy(messageObject, messageGroup, targetDialogId, replyTo, replyToTopMsg, quote, notify, scheduleDate, mode, quickReplyShortcut, quickReplyShortcutId, payStars, monoForumPeerId, suggestionParams, false)) {
                    toastOnUi(R.string.PleaseDownload);
                }
            });
            if (CopyReferenceSender.sendByReference(currentAccount, single, targetDialogId, replyTo != null ? replyTo : replyToTopMsg, notify, scheduleDate, monoForumPeerId, fallback)) {
                return true;
            }
        }
        String path = getPathToMessage(messageObject, currentAccount);
        if (TextUtils.isEmpty(path) && tryReference && needsDownloadForCopy(messageObject)) {
            ArrayList<MessageObject> single = new ArrayList<>();
            single.add(messageObject);
            downloadThen(single, () -> {
                if (!sendMessageAsCopy(messageObject, messageGroup, targetDialogId, replyTo, replyToTopMsg, quote, notify, scheduleDate, mode, quickReplyShortcut, quickReplyShortcutId, payStars, monoForumPeerId, suggestionParams, false)) {
                    toastOnUi(R.string.PleaseDownload);
                }
            });
            return true;
        }
        if (!TextUtils.isEmpty(path)) {
            if (messageObject.isRoundVideo()) {
                VideoEditedInfo info = messageObject.videoEditedInfo != null ? messageObject.videoEditedInfo : new VideoEditedInfo();
                info.roundVideo = true;
                SendMessagesHelper.prepareSendingVideo(getAccountInstance(), path, info, null, null, targetDialogId, replyTo, replyToTopMsg, null, quote, entities, messageObject.messageOwner.ttl, null, notify, scheduleDate, 0, false, messageObject.hasMediaSpoilers(), caption, sendMessageChatArguments, 0, payStars, monoForumPeerId, suggestionParams, messageObject.messageOwner.invert_media);
                return true;
            } else if (messageObject.isPhoto() || messageObject.isVideo()) {
                ArrayList<SendMessagesHelper.SendingMediaInfo> media = new ArrayList<>();
                media.add(createSendingMediaInfo(messageObject, path, caption, entities));
                SendMessagesHelper.prepareSendingMedia(getAccountInstance(), media, targetDialogId, replyTo, replyToTopMsg, null, quote, false, false, null, notify, scheduleDate, 0, mode, false, null, sendMessageChatArguments, 0, messageObject.messageOwner.invert_media, payStars, monoForumPeerId, suggestionParams);
                return true;
            } else if (messageObject.getDocument() != null) {
                ArrayList<String> paths = new ArrayList<>();
                paths.add(path);
                String mime = messageObject.getDocument().mime_type;
                SendMessagesHelper.prepareSendingDocuments(getAccountInstance(), paths, paths, null, caption != null ? caption.toString() : null, entities, mime, targetDialogId, replyTo, replyToTopMsg, null, quote, null, notify, scheduleDate, 0, null, sendMessageChatArguments, 0, messageObject.messageOwner.invert_media, payStars, monoForumPeerId, suggestionParams);
                return true;
            }
        }
        if (caption != null && (messageObject.type == 0 || messageObject.isAnimatedEmoji()) && !TextUtils.isEmpty(caption)) {
            SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(caption.toString(), targetDialogId, replyTo, replyToTopMsg, null, false, entities, null, null, notify, scheduleDate, 0, null, false);
            params.sendMessageChatArguments = sendMessageChatArguments;
            params.payStars = payStars;
            params.monoForumPeer = monoForumPeerId;
            params.suggestionParams = suggestionParams;
            if (messageObject.messageOwner != null && messageObject.messageOwner.media instanceof TLRPC.TL_messageMediaWebPage) {
                params.webPage = messageObject.messageOwner.media.webpage;
            }
            SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
            return true;
        }
        return false;
    }


    public boolean sendMessagesAsCopy(ArrayList<MessageObject> messages, long targetDialogId, MessageObject replyTo, MessageObject replyToTopMsg, ChatActivity.ReplyQuote quote, boolean notify, int scheduleDate, int mode, String quickReplyShortcut, int quickReplyShortcutId, long payStars, long monoForumPeerId, MessageSuggestionParams suggestionParams) {
        return sendMessagesAsCopy(messages, targetDialogId, replyTo, replyToTopMsg, quote, notify, scheduleDate, mode, quickReplyShortcut, quickReplyShortcutId, payStars, monoForumPeerId, suggestionParams, true);
    }

    private boolean sendMessagesAsCopy(ArrayList<MessageObject> messages, long targetDialogId, MessageObject replyTo, MessageObject replyToTopMsg, ChatActivity.ReplyQuote quote, boolean notify, int scheduleDate, int mode, String quickReplyShortcut, int quickReplyShortcutId, long payStars, long monoForumPeerId, MessageSuggestionParams suggestionParams, boolean tryReference) {
        if (messages == null || messages.isEmpty()) {
            return false;
        }
        if (!canSendMessagesAsCopy(messages)) {
            return false;
        }
        boolean sentAny = false;
        if (tryReference && canTryReferenceSend(targetDialogId, quote, quickReplyShortcut, quickReplyShortcutId, payStars, suggestionParams)) {
            ArrayList<MessageObject> remaining = new ArrayList<>(messages);
            sendReferenceCapableMessages(remaining, targetDialogId, replyTo != null ? replyTo : replyToTopMsg, notify, scheduleDate, monoForumPeerId, refused -> downloadThen(refused, () -> {
                if (!sendMessagesAsCopy(refused, targetDialogId, replyTo, replyToTopMsg, quote, notify, scheduleDate, mode, quickReplyShortcut, quickReplyShortcutId, payStars, monoForumPeerId, suggestionParams, false)) {
                    toastOnUi(R.string.PleaseDownload);
                }
            }));
            sentAny = remaining.size() < messages.size();
            if (remaining.isEmpty()) {
                return true;
            }
            messages = remaining;
        }
        ArrayList<MessageObject> missingFiles = new ArrayList<>();
        for (int i = 0; i < messages.size(); i++) {
            MessageObject messageObject = messages.get(i);
            boolean needsFile = messageObject != null && messageObject.messageOwner != null && !messageObject.isSticker() && !messageObject.isAnimatedSticker() && !messageObject.isAnimatedEmoji() &&
                    (messageObject.isPhoto() || messageObject.isVideo() || messageObject.isRoundVideo() || messageObject.getDocument() != null);
            if (needsFile && TextUtils.isEmpty(getPathToMessage(messageObject, currentAccount))) {
                missingFiles.add(messageObject);
            }
        }
        if (!missingFiles.isEmpty()) {
            if (!tryReference) {
                return sentAny;
            }
            final ArrayList<MessageObject> pending = new ArrayList<>(messages);
            downloadThen(missingFiles, () -> {
                if (!sendMessagesAsCopy(pending, targetDialogId, replyTo, replyToTopMsg, quote, notify, scheduleDate, mode, quickReplyShortcut, quickReplyShortcutId, payStars, monoForumPeerId, suggestionParams, false)) {
                    toastOnUi(R.string.PleaseDownload);
                }
            });
            return true;
        }
        long currentGroupId = 0;
        boolean currentInvertMedia = false;
        ArrayList<SendMessagesHelper.SendingMediaInfo> media = null;

        for (int i = 0; i < messages.size(); i++) {
            MessageObject messageObject = messages.get(i);
            boolean batchMedia = messageObject != null && messageObject.messageOwner != null && !messageObject.isRoundVideo() && (messageObject.isPhoto() || messageObject.isVideo());
            if (batchMedia) {
                String path = getPathToMessage(messageObject, currentAccount);
                long groupId = messageObject.getGroupIdForUse();
                boolean invertMedia = messageObject.messageOwner.invert_media;
                if (media != null && (groupId == 0 || groupId != currentGroupId || invertMedia != currentInvertMedia)) {
                    flushSendingMedia(media, targetDialogId, replyTo, replyToTopMsg, quote, notify, scheduleDate, mode, quickReplyShortcut, quickReplyShortcutId, currentInvertMedia, payStars, monoForumPeerId, suggestionParams);
                    sentAny = true;
                    media = null;
                }
                if (media == null) {
                    media = new ArrayList<>();
                    currentGroupId = groupId;
                    currentInvertMedia = invertMedia;
                }
                CharSequence caption = extractMessageCaption(messageObject, null);
                ArrayList<TLRPC.MessageEntity> entities = messageObject.messageOwner != null ? messageObject.messageOwner.entities : null;
                media.add(createSendingMediaInfo(messageObject, path, caption, entities));
            } else {
                if (media != null) {
                    flushSendingMedia(media, targetDialogId, replyTo, replyToTopMsg, quote, notify, scheduleDate, mode, quickReplyShortcut, quickReplyShortcutId, currentInvertMedia, payStars, monoForumPeerId, suggestionParams);
                    sentAny = true;
                    media = null;
                    currentGroupId = 0;
                }
                if (sendMessageAsCopy(messageObject, null, targetDialogId, replyTo, replyToTopMsg, quote, notify, scheduleDate, mode, quickReplyShortcut, quickReplyShortcutId, payStars, monoForumPeerId, suggestionParams, false)) {
                    sentAny = true;
                }
            }
        }
        if (media != null) {
            flushSendingMedia(media, targetDialogId, replyTo, replyToTopMsg, quote, notify, scheduleDate, mode, quickReplyShortcut, quickReplyShortcutId, currentInvertMedia, payStars, monoForumPeerId, suggestionParams);
            sentAny = true;
        }
        return sentAny;
    }

    private static boolean canTryReferenceSend(long targetDialogId, ChatActivity.ReplyQuote quote, String quickReplyShortcut, int quickReplyShortcutId, long payStars, MessageSuggestionParams suggestionParams) {
        return quote == null && TextUtils.isEmpty(quickReplyShortcut) && quickReplyShortcutId == 0 && payStars == 0
                && suggestionParams == null && !DialogObject.isEncryptedDialog(targetDialogId);
    }

    private void sendReferenceCapableMessages(ArrayList<MessageObject> messages, long targetDialogId, MessageObject replyTopMsg, boolean notify, int scheduleDate, long monoForumPeerId, Utilities.Callback<ArrayList<MessageObject>> onRefused) {
        int index = 0;
        while (index < messages.size()) {
            MessageObject messageObject = messages.get(index);
            long groupId = messageObject.getGroupIdForUse();
            int groupEnd = index + 1;
            while (groupId != 0 && groupEnd < messages.size() && messages.get(groupEnd).getGroupIdForUse() == groupId) {
                groupEnd++;
            }
            ArrayList<MessageObject> batch = new ArrayList<>(messages.subList(index, groupEnd));
            boolean capable = groupId != 0 ? CopyReferenceSender.canSendGroupByReference(batch) : CopyReferenceSender.canSendByReference(messageObject);
            if (capable && CopyReferenceSender.sendByReference(currentAccount, batch, targetDialogId, replyTopMsg, notify, scheduleDate, monoForumPeerId, () -> onRefused.run(batch))) {
                messages.subList(index, groupEnd).clear();
                continue;
            }
            index = groupEnd;
        }
    }

    private void downloadThen(ArrayList<MessageObject> messages, Runnable onReady) {
        HashSet<String> pendingFiles = new HashSet<>();
        ArrayList<MessageObject> toDownload = new ArrayList<>();
        for (int i = 0; i < messages.size(); i++) {
            MessageObject msg = messages.get(i);
            if (!needsDownloadForCopy(msg)) {
                continue;
            }
            String fileName = getAttachFileNameForMessage(msg);
            if (TextUtils.isEmpty(fileName)) {
                continue;
            }
            pendingFiles.add(fileName);
            toDownload.add(msg);
        }
        if (pendingFiles.isEmpty()) {
            AndroidUtilities.runOnUIThread(onReady);
            return;
        }
        toastOnUi(R.string.Downloading);
        final NotificationCenter.NotificationCenterDelegate[] observer = new NotificationCenter.NotificationCenterDelegate[1];
        observer[0] = (id, account, args) -> {
            if (account != currentAccount || (id != NotificationCenter.fileLoaded && id != NotificationCenter.fileLoadFailed)) {
                return;
            }
            String fileName = (String) args[0];
            if (fileName != null && pendingFiles.remove(fileName) && pendingFiles.isEmpty()) {
                NotificationCenter.getInstance(currentAccount).removeObserver(observer[0], NotificationCenter.fileLoaded);
                NotificationCenter.getInstance(currentAccount).removeObserver(observer[0], NotificationCenter.fileLoadFailed);
                onReady.run();
            }
        };
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getInstance(currentAccount).addObserver(observer[0], NotificationCenter.fileLoaded);
            NotificationCenter.getInstance(currentAccount).addObserver(observer[0], NotificationCenter.fileLoadFailed);
            for (int i = 0; i < toDownload.size(); i++) {
                startDownloadForMessage(toDownload.get(i));
            }
        });
    }

    private static void toastOnUi(int stringRes) {
        AndroidUtilities.runOnUIThread(() -> android.widget.Toast.makeText(ApplicationLoader.applicationContext, LocaleController.getString(stringRes), android.widget.Toast.LENGTH_LONG).show());
    }

    public boolean canSendMessageAsCopy(MessageObject messageObject, MessageObject.GroupedMessages messageGroup) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return false;
        }
        if (messageGroup != null && !messageGroup.isDocuments) {
            for (int i = 0; i < messageGroup.messages.size(); i++) {
                if (!canSendSingleMessageAsCopy(messageGroup.messages.get(i))) {
                    return false;
                }
            }
            return true;
        }
        return canSendSingleMessageAsCopy(messageObject);
    }

    public boolean canSendMessagesAsCopy(ArrayList<MessageObject> messages) {
        if (messages == null || messages.isEmpty()) {
            return false;
        }
        for (int i = 0; i < messages.size(); i++) {
            if (!canSendSingleMessageAsCopy(messages.get(i))) {
                return false;
            }
        }
        return true;
    }

    private boolean canSendSingleMessageAsCopy(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return false;
        }
        if (messageObject.isPoll() || messageObject.isTodo() || messageObject.isLocation() || messageObject.isLiveLocation() || messageObject.isGame() || messageObject.isInvoice() || messageObject.isStoryMedia()) {
            return false;
        }
        if (messageObject.type == MessageObject.TYPE_CONTACT || messageObject.type == MessageObject.TYPE_GEO) {
            return false;
        }
        return messageObject.type == MessageObject.TYPE_TEXT || messageObject.isAnimatedEmoji() || messageObject.isSticker() || messageObject.isAnimatedSticker() || messageObject.isPhoto() || messageObject.isVideo() || messageObject.getDocument() != null || ChatActivity.getMessageCaption(messageObject, null, null) != null;
    }

    public boolean shouldRepeatMessagesAsCopy(ArrayList<MessageObject> messages, TLGen_Chat currentChat) {
        if (getMessagesController().isChatNoForwards(currentChat)) {
            return true;
        }
        if (messages == null) {
            return false;
        }
        for (int i = 0; i < messages.size(); i++) {
            MessageObject message = messages.get(i);
            if (message != null && ((message.messageOwner != null && message.messageOwner.noforwards) || message.isAyuDeleted())) {
                return true;
            }
        }
        return false;
    }

    private SendMessagesHelper.SendingMediaInfo createSendingMediaInfo(MessageObject messageObject, String path, CharSequence caption, ArrayList<TLRPC.MessageEntity> entities) {
        SendMessagesHelper.SendingMediaInfo info = new SendMessagesHelper.SendingMediaInfo();
        info.path = path;
        info.isVideo = messageObject.isVideo();
        info.caption = caption != null ? caption.toString() : null;
        info.entities = entities;
        info.ttl = messageObject.messageOwner.ttl;
        info.hasMediaSpoilers = messageObject.hasMediaSpoilers();
        return info;
    }

    private void flushSendingMedia(ArrayList<SendMessagesHelper.SendingMediaInfo> media, long targetDialogId, MessageObject replyTo, MessageObject replyToTopMsg, ChatActivity.ReplyQuote quote, boolean notify, int scheduleDate, int mode, String quickReplyShortcut, int quickReplyShortcutId, boolean invertMedia, long payStars, long monoForumPeerId, MessageSuggestionParams suggestionParams) {
        if (media == null || media.isEmpty()) {
            return;
        }
        SendMessagesHelper.prepareSendingMedia(getAccountInstance(), media, targetDialogId, replyTo, replyToTopMsg, null, quote, false, media.size() > 1, null, notify, scheduleDate, 0, mode, false, null, createSendMessageChatArguments(quickReplyShortcut, quickReplyShortcutId), 0, invertMedia, payStars, monoForumPeerId, suggestionParams);
    }

    private static SendMessageChatArguments createSendMessageChatArguments(String quickReplyShortcut, int quickReplyShortcutId) {
        SendMessageChatArguments.Builder builder = new SendMessageChatArguments.Builder();
        builder.setQuickReplyShortcut(quickReplyShortcut, quickReplyShortcutId);
        return builder.build();
    }

    public static boolean needsDownloadForCopy(MessageObject msg) {
        if (msg == null || msg.messageOwner == null) {
            return false;
        }
        if (msg.isSticker() || msg.isAnimatedSticker() || msg.isAnimatedEmoji()) {
            return false;
        }
        if (!msg.isPhoto() && !msg.isVideo() && !msg.isRoundVideo() && msg.getDocument() == null) {
            return false;
        }
        String path = getPathToMessage(msg, msg != null ? msg.currentAccount : UserConfig.selectedAccount);
        if (!TextUtils.isEmpty(path)) {
            File f = new File(path);
            if (f.exists() && f.length() > 0) {
                return false;
            }
        }
        return true;
    }

    public static String getAttachFileNameForMessage(MessageObject msg) {
        if (msg == null || msg.messageOwner == null) {
            return null;
        }
        if (msg.isPhoto()) {
            TLRPC.Photo photo = MessageObject.getMedia(msg.messageOwner) != null ? MessageObject.getMedia(msg.messageOwner).photo : null;
            if (photo != null) {
                TLRPC.PhotoSize photoSize = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, AndroidUtilities.getPhotoSize(true), false, null, true);
                if (photoSize != null) {
                    return FileLoader.getAttachFileName(photoSize);
                }
            }
        } else if (msg.getDocument() != null) {
            return FileLoader.getAttachFileName(msg.getDocument());
        }
        return null;
    }

    public void startDownloadForMessage(MessageObject msg) {
        if (msg == null || msg.messageOwner == null) {
            return;
        }
        if (msg.isPhoto()) {
            TLRPC.Photo photo = MessageObject.getMedia(msg.messageOwner) != null ? MessageObject.getMedia(msg.messageOwner).photo : null;
            if (photo != null) {
                TLRPC.PhotoSize photoSize = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, AndroidUtilities.getPhotoSize(true), false, null, true);
                if (photoSize != null) {
                    getFileLoader().loadFile(ImageLocation.getForPhoto(photoSize, photo), msg, "jpg", FileLoader.PRIORITY_HIGH, 0);
                }
            }
        } else if (msg.getDocument() != null) {
            getFileLoader().loadFile(msg.getDocument(), msg, FileLoader.PRIORITY_HIGH, 0);
        }
    }

    public void cancelDownloadForMessage(MessageObject msg) {
        if (msg == null || msg.messageOwner == null) {
            return;
        }
        if (msg.isPhoto()) {
            TLRPC.Photo photo = MessageObject.getMedia(msg.messageOwner) != null ? MessageObject.getMedia(msg.messageOwner).photo : null;
            if (photo != null) {
                TLRPC.PhotoSize photoSize = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, AndroidUtilities.getPhotoSize(true), false, null, true);
                if (photoSize != null) {
                    getFileLoader().cancelLoadFile(photoSize);
                }
            }
        } else if (msg.getDocument() != null) {
            getFileLoader().cancelLoadFile(msg.getDocument());
        }
    }

    public void sendCopiedMessagesToDids(ArrayList<MessageObject> messages, ArrayList<MessagesStorage.TopicKey> dids, CharSequence comment, boolean notify, int scheduleDate) {
        if (messages == null || messages.isEmpty() || dids == null || dids.isEmpty()) {
            return;
        }
        for (int a = 0; a < dids.size(); a++) {
            MessagesStorage.TopicKey key = dids.get(a);
            long did = key.dialogId;
            long topicId = key.topicId;
            if (!TextUtils.isEmpty(comment)) {
                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(comment.toString(), did, null, null, null, true, null, null, null, notify, scheduleDate, 0, null, false);
                if (topicId != 0) {
                    params.monoForumPeer = topicId;
                }
                SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
            }
            sendMessagesAsCopy(messages, did, null, null, null, notify, scheduleDate, 0, null, 0, 0, topicId, null);
        }
    }

    public void forceForwardMessages(
            BaseFragment parentFragment,
            ArrayList<MessageObject> messages,
            ArrayList<MessagesStorage.TopicKey> dids,
            CharSequence comment,
            boolean notify,
            int scheduleDate,
            Theme.ResourcesProvider resourcesProvider,
            Utilities.Callback<Boolean> onDone
    ) {
        if (messages == null || messages.isEmpty() || dids == null || dids.isEmpty()) {
            if (onDone != null) onDone.run(false);
            return;
        }

        HashSet<Long> referenceCapableGroupIds = CopyReferenceSender.resolveFullyReferenceCapableGroupIds(messages);
        ArrayList<MessageObject> missingFiles = new ArrayList<>();
        for (int i = 0; i < messages.size(); i++) {
            MessageObject msg = messages.get(i);
            if (needsDownloadForCopy(msg) && !CopyReferenceSender.canRouteByReference(msg, referenceCapableGroupIds)) {
                missingFiles.add(msg);
            }
        }

        if (missingFiles.isEmpty()) {
            sendCopiedMessagesToDids(messages, dids, comment, notify, scheduleDate);
            if (onDone != null) onDone.run(true);
            return;
        }

        HashSet<String> pendingFiles = new HashSet<>();
        for (int i = 0; i < missingFiles.size(); i++) {
            MessageObject msg = missingFiles.get(i);
            String fileName = getAttachFileNameForMessage(msg);
            if (!TextUtils.isEmpty(fileName)) {
                pendingFiles.add(fileName);
            }
            startDownloadForMessage(msg);
        }

        if (pendingFiles.isEmpty()) {
            sendCopiedMessagesToDids(messages, dids, comment, notify, scheduleDate);
            if (onDone != null) onDone.run(true);
            return;
        }

        Context context = parentFragment != null ? parentFragment.getParentActivity() : null;
        if (context == null) {
            context = ApplicationLoader.applicationContext;
        }
        AlertDialog progressDialog = parentFragment != null ? new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER, resourcesProvider) : null;
        if (progressDialog != null) {
            progressDialog.setMessage(LocaleController.getString(R.string.Downloading));
            progressDialog.setCanceledOnTouchOutside(false);
            progressDialog.setCanCancel(true);
            parentFragment.showDialog(progressDialog);
        }

        final boolean[] isCancelled = new boolean[]{false};
        final NotificationCenter.NotificationCenterDelegate[] observer = new NotificationCenter.NotificationCenterDelegate[1];
        observer[0] = (id, account, args) -> {
            if (account != currentAccount) return;
            if (id == NotificationCenter.fileLoaded || id == NotificationCenter.fileLoadFailed) {
                String fileName = (String) args[0];
                if (fileName != null && pendingFiles.remove(fileName)) {
                    if (pendingFiles.isEmpty()) {
                        NotificationCenter.getInstance(currentAccount).removeObserver(observer[0], NotificationCenter.fileLoaded);
                        NotificationCenter.getInstance(currentAccount).removeObserver(observer[0], NotificationCenter.fileLoadFailed);
                        try {
                            if (progressDialog != null) {
                                progressDialog.dismiss();
                            }
                        } catch (Exception ignore) {}
                        if (!isCancelled[0]) {
                            sendCopiedMessagesToDids(messages, dids, comment, notify, scheduleDate);
                            if (onDone != null) onDone.run(true);
                        }
                    }
                }
            }
        };

        if (progressDialog != null) {
            progressDialog.setOnCancelListener(dialog -> {
                isCancelled[0] = true;
                NotificationCenter.getInstance(currentAccount).removeObserver(observer[0], NotificationCenter.fileLoaded);
                NotificationCenter.getInstance(currentAccount).removeObserver(observer[0], NotificationCenter.fileLoadFailed);
                for (MessageObject msg : missingFiles) {
                    cancelDownloadForMessage(msg);
                }
                if (onDone != null) onDone.run(false);
            });
        }

        NotificationCenter.getInstance(currentAccount).addObserver(observer[0], NotificationCenter.fileLoaded);
        NotificationCenter.getInstance(currentAccount).addObserver(observer[0], NotificationCenter.fileLoadFailed);
    }
}
