package top.nkbe.niagram.ayu.proprietary;

import android.text.TextUtils;
import android.util.Pair;
import android.util.SparseArray;

import androidx.collection.LongSparseArray;

import top.nkbe.niagram.ayu.database.entities.DeletedMessageFull;
import top.nkbe.niagram.ayu.database.entities.DeletedMessageReaction;
import top.nkbe.niagram.ayu.messages.AyuMessagesController;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC.MessageReplyHeader;
import org.telegram.tlgen.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public abstract class AyuHistoryHook {

    public static void doHookAsync(int currentAccount, long startId, long endId, long dialogId, int limit, long topicId, int loadType, boolean isChannelComment, long threadMessageId, boolean isTopic) {
        doHookAsync(currentAccount, startId, endId, dialogId, limit, topicId, loadType, isChannelComment, threadMessageId, isTopic, false, false, 0, 0, 0, 0, 0, startId, endId);
    }

    public static void doHookAsync(int currentAccount, long startId, long endId, long dialogId, int limit, long topicId, int loadType, boolean isChannelComment, long threadMessageId, boolean isTopic, boolean resolveSecretRange, boolean checkDialogMinMax, int dialogTopMessage, int minVal, int maxVal, int msgMinId, int msgMaxId, long fallbackStartId, long fallbackEndId) {
        MessagesStorage storage = MessagesStorage.getInstance(currentAccount);
        MessagesController messagesController = MessagesController.getInstance(currentAccount);
        storage.getStorageQueue().postRunnable(() -> {
            long resolvedStartId = startId;
            long resolvedEndId = endId;
            if (resolveSecretRange) {
                Pair<Integer, Integer> secretRes = storage.getMinAndMaxForDialog(dialogId);
                int secretStartId = secretRes.second; // bigger
                int secretEndId = secretRes.first; // smaller

                int msg1 = msgMaxId; // bigger
                int msg2 = msgMinId; // smaller

                if (Math.abs(secretStartId - secretEndId) == 1 || (secretStartId == msg1 && secretEndId == msg2)) { // empty dialog, so load as much as we can
                    resolvedStartId = minVal;
                    resolvedEndId = maxVal;
                } else if (secretStartId == msg1) { // loaded up to top
                    resolvedStartId = minVal;
                    resolvedEndId = msg2;
                } else if (secretEndId == msg2) { // loaded up to bottom
                    resolvedStartId = msg1;
                    resolvedEndId = maxVal;
                } else { // just between some messages
                    resolvedStartId = msg1;
                    resolvedEndId = msg2;
                }
            } else if (checkDialogMinMax) {
                Pair<Integer, Integer> minMaxRes = storage.getMinAndMaxForDialog(dialogId);
                if (minMaxRes.second == resolvedEndId && dialogTopMessage <= minMaxRes.second) { // allows loading messages that are under bottom messages
                    resolvedEndId = maxVal; // startId is the smallest in the current batch
                } else {
                    resolvedStartId = fallbackStartId;
                    resolvedEndId = fallbackEndId;
                }
            }
            if (resolvedStartId > resolvedEndId) {
                long t = resolvedStartId;
                resolvedStartId = resolvedEndId;
                resolvedEndId = t;
            }
            if ((resolveSecretRange || checkDialogMinMax) && resolvedStartId == minVal && resolvedEndId == minVal) {
                return;
            }

            long clientUserId = UserConfig.getInstance(currentAccount).clientUserId;
            AyuMessagesController ayuController = AyuMessagesController.getInstance();
            LongSparseArray<TLRPC.TL_message> messagesById = new LongSparseArray<>();
            Set<Long> groupIds = new HashSet<>();
            Set<Integer> replyIds = new HashSet<>();
            List<DeletedMessageFull> deletedMessages;

            if (isChannelComment) {
                deletedMessages = ayuController.getThreadMessages(clientUserId, dialogId, threadMessageId, resolvedStartId, resolvedEndId, limit);
            } else if (isTopic && topicId != 0) {
                deletedMessages = ayuController.getTopicMessages(clientUserId, dialogId, topicId, resolvedStartId, resolvedEndId, limit);
            } else {
                deletedMessages = ayuController.getMessages(clientUserId, dialogId, resolvedStartId, resolvedEndId, limit);
            }

            if (deletedMessages.isEmpty()) {
                return;
            }

            ArrayList<Long> usersToLoad = new ArrayList<>();
            ArrayList<Long> chatsToLoad = new ArrayList<>();
            for (DeletedMessageFull deletedMessageFull : deletedMessages) {
                if (hasContent(deletedMessageFull)) {
                    TLRPC.TL_message mappedMessage = map(deletedMessageFull, currentAccount);
                    long groupId = mappedMessage.grouped_id;
                    if (groupId != 0) {
                        groupIds.add(groupId);
                    }
                    MessageReplyHeader replyHeader = mappedMessage.reply_to;
                    if (replyHeader != null) {
                        replyIds.add(replyHeader.reply_to_msg_id);
                    }

                    messagesById.put(mappedMessage.id, mappedMessage);
                    MessagesStorage.addUsersAndChatsFromMessage(mappedMessage, usersToLoad, chatsToLoad, null);
                }
            }

            ArrayList<Long> uniqueGroupIds = new ArrayList<>(groupIds);
            for (DeletedMessageFull groupedMessageFull : ayuController.getMessagesGroupedIn(clientUserId, dialogId, uniqueGroupIds)) {
                if (hasContent(groupedMessageFull)) {
                    if (!messagesById.containsKey(groupedMessageFull.message.messageId)) {
                        TLRPC.TL_message mappedMessage = map(groupedMessageFull, currentAccount);
                        MessageReplyHeader replyHeader = mappedMessage.reply_to;
                        if (replyHeader != null) {
                            replyIds.add(replyHeader.reply_to_msg_id);
                        }
                        messagesById.put(mappedMessage.id, mappedMessage);
                        MessagesStorage.addUsersAndChatsFromMessage(mappedMessage, usersToLoad, chatsToLoad, null);
                    }
                }
            }

            ArrayList<Integer> uniqueReplyIds = new ArrayList<>(replyIds);
            for (DeletedMessageFull replyMessageFull : ayuController.getMessagesByIds(clientUserId, dialogId, uniqueReplyIds)) {
                if (hasContent(replyMessageFull)) {
                    if (!messagesById.containsKey(replyMessageFull.message.messageId)) {
                        TLRPC.TL_message mappedMessage = map(replyMessageFull, currentAccount);
                        messagesById.put(mappedMessage.id, mappedMessage);
                        MessagesStorage.addUsersAndChatsFromMessage(mappedMessage, usersToLoad, chatsToLoad, null);
                    }
                }
            }

            ArrayList<TLGen_User> fetchedUsers = new ArrayList<>();
            ArrayList<TLGen_Chat> fetchedChats = new ArrayList<>();
            try {
                if (!usersToLoad.isEmpty()) {
                    ArrayList<Long> missingUserIds = new ArrayList<>();
                    for (Long userId : usersToLoad) {
                        TLGen_User user = messagesController.getUser(userId);
                        if (user != null) {
                            fetchedUsers.add(user);
                        } else {
                            missingUserIds.add(userId);
                        }
                    }
                    if (!missingUserIds.isEmpty()) {
                        storage.getUsersInternal(missingUserIds, fetchedUsers);
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            try {
                if (!chatsToLoad.isEmpty()) {
                    ArrayList<Long> missingChatIds = new ArrayList<>();
                    for (Long chatId : chatsToLoad) {
                        TLGen_Chat chat = messagesController.getChat(chatId);
                        if (chat != null) {
                            fetchedChats.add(chat);
                        } else {
                            missingChatIds.add(chatId);
                        }
                    }
                    if (!missingChatIds.isEmpty()) {
                        storage.getChatsInternal(TextUtils.join(",", missingChatIds), fetchedChats);
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
            }

            LongSparseArray<TLGen_User> usersById = new LongSparseArray<>();
            LongSparseArray<TLGen_Chat> chatsById = new LongSparseArray<>();
            for (TLGen_User user : fetchedUsers) {
                usersById.put(user.id, user);
            }
            for (TLGen_Chat chat : fetchedChats) {
                chatsById.put(chat.id, chat);
            }

            Comparator<MessageObject> messageComparator = AyuHistoryHook::doHook_compareMessages;
            if (loadType == 1) {
                messageComparator = messageComparator.reversed();
            }

            final ArrayList<MessageObject> messageObjects = new ArrayList<>();
            for (int i = 0; i < messagesById.size(); i++) {
                messageObjects.add(createMessageObject(currentAccount, messagesById.get(messagesById.keyAt(i)), usersById, chatsById, messagesController));
            }

            SparseArray<MessageObject> indexById = new SparseArray<>(messageObjects.size());
            for (MessageObject messageObj : messageObjects) {
                indexById.put(messageObj.getId(), messageObj);
            }
            for (int idx = 0; idx < messageObjects.size(); idx++) {
                MessageObject messageObj = messageObjects.get(idx);
                if (messageObj.messageOwner.reply_to != null) {
                    int replyId = messageObj.messageOwner.reply_to.reply_to_msg_id;
                    MessageObject candidate = indexById.get(replyId);
                    if (candidate != null) {
                        messageObj.messageOwner.replyMessage = candidate.messageOwner;
                        messageObj.replyMessageObject = candidate;
                    }
                }
            }

            messageObjects.sort(messageComparator);

            AndroidUtilities.runOnUIThread(() -> {
                // MessagesController.getInstance(currentAccount).updateInterfaceWithMessages(dialogId, messageObjects, 0);
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.didReceiveNewMessages, dialogId, messageObjects, false, 0);
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.replyMessagesDidLoad, dialogId, messageObjects, null);
            });
        });
    }

    public static Pair<Integer, Integer> getMinAndMaxIds(ArrayList<MessageObject> messages) {
        int minId = ConnectionsManager.DEFAULT_DATACENTER_ID;
        int maxId = Integer.MIN_VALUE;
        for (MessageObject messageObj : messages) {
            if (!messageObj.isSending()) {
                int messageId = messageObj.getId();
                if (messageId < minId) {
                    minId = messageId;
                }
                if (messageId > maxId) {
                    maxId = messageId;
                }
            }
        }
        return new Pair<>(minId, maxId);
    }

    private static int doHook_compareMessages(MessageObject a, MessageObject b) {
        int aDate = a.messageOwner.date;
        int bDate = b.messageOwner.date;
        if (aDate != bDate) {
            return Integer.compare(bDate, aDate);
        }
        return Integer.compare(b.getId(), a.getId());
    }

    private static TLRPC.TL_message map(DeletedMessageFull deletedMessageFull, int accountId) {
        TLRPC.Reaction reaction;
        TLRPC.TL_message tlMessage = new TLRPC.TL_message();
        AyuMessageUtils.map(deletedMessageFull.message, tlMessage, accountId);
        List<DeletedMessageReaction> reactionsList = deletedMessageFull.reactions;
        if (reactionsList != null && !reactionsList.isEmpty()) {
            tlMessage.reactions = new TLGen_MessageReactions_messageReactions();
            int orderIndex = 0;
            for (DeletedMessageReaction deletedMessageReaction : deletedMessageFull.reactions) {
                TLRPC.TL_reactionCount reactionCount = new TLRPC.TL_reactionCount();
                reactionCount.count = deletedMessageReaction.count;
                reactionCount.chosen = deletedMessageReaction.selfSelected;
                orderIndex++;
                reactionCount.chosen_order = orderIndex;
                if (deletedMessageReaction.isCustom) {
                    var customEmoji = new TLRPC.TL_reactionCustomEmoji();
                    customEmoji.document_id = deletedMessageReaction.documentId;
                    reaction = customEmoji;
                } else {
                    var emoji = new TLRPC.TL_reactionEmoji();
                    emoji.emoticon = deletedMessageReaction.emoticon;
                    reaction = emoji;
                }
                reactionCount.reaction = reaction;
                tlMessage.reactions.results.add(reactionCount);
            }
        }
        tlMessage.ayuDeleted = true;
        AyuMessageUtils.mapMedia(deletedMessageFull.message, tlMessage, accountId);
        return tlMessage;
    }

    private static MessageObject createMessageObject(int currentAccount, TLRPC.TL_message message, LongSparseArray<TLGen_User> usersById, LongSparseArray<TLGen_Chat> chatsById, MessagesController messagesController) {
        MessageObject messageObj = new MessageObject(currentAccount, message, usersById, chatsById, false, true);
        messageObj.setIsRead();
        messageObj.setContentIsRead();
        return messageObj;
    }

    private static boolean hasContent(DeletedMessageFull messageFull) {
        return messageFull != null && messageFull.message != null && (!TextUtils.isEmpty(messageFull.message.text) || !TextUtils.isEmpty(messageFull.message.mediaPath) || messageFull.message.documentSerialized != null);
    }
}
