package top.nkbe.niagram.vault.extract;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesStorage;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import top.nkbe.niagram.vault.model.VaultPayloadV1;

/**
 * Extracts cached Saved Messages, saved dialogs, saved reaction tags, and contacts
 * directly from MessagesStorage's SQLite database.
 *
 * MUST be invoked on MessagesStorage's storageQueue thread so passive logout rescue
 * runs strictly before cleanupInternal(true) deletes cache4.db.
 */
public final class LocalCacheExtractor {

    private LocalCacheExtractor() {
    }

    public static VaultPayloadV1 extractOnStorageThread(
            MessagesStorage storage,
            VaultPayloadV1.AccountSummary accountSummary
    ) {
        VaultPayloadV1 payload = new VaultPayloadV1();
        payload.account = accountSummary != null ? accountSummary : new VaultPayloadV1.AccountSummary();
        long selfUserId = payload.account.userId;
        if (storage == null || selfUserId == 0) {
            return payload;
        }
        SQLiteDatabase db = storage.getDatabase();
        if (db == null) {
            return payload;
        }

        Map<Integer, TLRPC.Message> rawMessages = new LinkedHashMap<>();
        Set<Long> userIdsToLoad = new HashSet<>();
        Set<Long> chatIdsToLoad = new HashSet<>();
        Map<Long, Boolean> contactMutual = new LinkedHashMap<>();
        ListHolder savedDialogRows = new ListHolder();

        // 1. Saved Messages from messages_v2
        collectMessages(db, "SELECT mid, data FROM messages_v2 WHERE uid = ?", selfUserId, rawMessages, userIdsToLoad, chatIdsToLoad);
        // 2. Saved Messages cached in "View as Chats" (messages_topics)
        collectMessages(db, "SELECT mid, data FROM messages_topics WHERE uid = ?", selfUserId, rawMessages, userIdsToLoad, chatIdsToLoad);

        // 3. Saved dialogs (forumChatId = 0 excludes group forum topics)
        SQLiteCursor cursor = null;
        try {
            cursor = db.queryFinalized("SELECT did, pinned, count FROM saved_dialogs WHERE forumChatId = 0");
            while (cursor.next()) {
                long did = cursor.longValue(0);
                boolean pinned = cursor.intValue(1) != 999;
                int count = cursor.intValue(2);
                if (did != 0) {
                    savedDialogRows.add(did, pinned, count);
                    if (did > 0) {
                        userIdsToLoad.add(did);
                    } else {
                        chatIdsToLoad.add(-did);
                    }
                }
            }
        } catch (Exception e) {
            FileLog.e("LocalCacheExtractor saved_dialogs failed", e);
        } finally {
            disposeQuietly(cursor);
        }

        // 4. Saved reaction tags
        cursor = null;
        try {
            cursor = db.queryFinalized("SELECT data FROM saved_reaction_tags WHERE topic_id = 0");
            if (cursor.next()) {
                NativeByteBuffer buffer = cursor.byteBufferValue(0);
                if (buffer != null) {
                    try {
                        TLRPC.messages_SavedReactionTags tags = TLRPC.messages_SavedReactionTags.TLdeserialize(
                                buffer, buffer.readInt32(false), false
                        );
                        if (tags instanceof TLRPC.TL_messages_savedReactionsTags && tags.tags != null) {
                            for (TLRPC.TL_savedReactionTag t : tags.tags) {
                                VaultPayloadV1.SavedTagRecord rec = VaultMessageMapper.mapSavedTag(t);
                                if (rec != null) {
                                    payload.savedTags.add(rec);
                                }
                            }
                        }
                    } finally {
                        buffer.reuse();
                    }
                }
            }
        } catch (Exception e) {
            FileLog.e("LocalCacheExtractor saved_reaction_tags failed", e);
        } finally {
            disposeQuietly(cursor);
        }

        // 5. Contacts (uid + mutual flag)
        cursor = null;
        try {
            cursor = db.queryFinalized("SELECT uid, mutual FROM contacts");
            while (cursor.next()) {
                long uid = cursor.longValue(0);
                boolean mutual = cursor.intValue(1) != 0;
                if (uid != 0 && uid != selfUserId) {
                    contactMutual.put(uid, mutual);
                    userIdsToLoad.add(uid);
                }
            }
        } catch (Exception e) {
            FileLog.e("LocalCacheExtractor contacts failed", e);
        } finally {
            disposeQuietly(cursor);
        }

        // 6. Load referenced users, chats, and user bios (users_data)
        Map<Long, TLRPC.User> usersMap = loadUsers(storage, userIdsToLoad);
        Map<Long, TLRPC.Chat> chatsMap = loadChats(storage, chatIdsToLoad);
        Map<Long, String> aboutMap = loadUsersAbout(db, contactMutual.keySet());

        // 7. Map messages
        for (TLRPC.Message msg : rawMessages.values()) {
            VaultPayloadV1.VaultMessage vm = VaultMessageMapper.mapMessage(msg, selfUserId, usersMap, chatsMap);
            if (vm != null) {
                payload.messages.add(vm);
                if (vm.mid > payload.syncCursor.lastSyncedMid) {
                    payload.syncCursor.lastSyncedMid = vm.mid;
                }
                if (vm.mid > 0 && (payload.syncCursor.oldestSyncedMid == 0 || vm.mid < payload.syncCursor.oldestSyncedMid)) {
                    payload.syncCursor.oldestSyncedMid = vm.mid;
                }
            }
        }
        payload.syncCursor.syncedMessageCount = payload.messages.size();
        payload.syncCursor.lastSyncAtSec = System.currentTimeMillis() / 1000L;

        // 8. Map saved dialogs
        for (int i = 0; i < savedDialogRows.dids.size(); i++) {
            long did = savedDialogRows.dids.get(i);
            VaultPayloadV1.SavedDialogRecord d = new VaultPayloadV1.SavedDialogRecord();
            d.dialogId = did;
            d.pinned = savedDialogRows.pinned.get(i);
            d.count = savedDialogRows.counts.get(i);
            d.displayName = VaultMessageMapper.resolvePeerName(did, usersMap, chatsMap);
            d.username = VaultMessageMapper.resolvePeerUsername(did, usersMap, chatsMap);
            payload.savedDialogs.add(d);
        }

        // 9. Map contacts
        for (Map.Entry<Long, Boolean> entry : contactMutual.entrySet()) {
            TLRPC.User u = usersMap.get(entry.getKey());
            if (u == null) continue;
            VaultPayloadV1.ContactRecord c = VaultMessageMapper.mapContact(u, entry.getValue(), aboutMap.get(entry.getKey()));
            if (c != null) {
                payload.contacts.add(c);
            }
        }

        return payload;
    }

    private static void collectMessages(
            SQLiteDatabase db,
            String sql,
            long selfUserId,
            Map<Integer, TLRPC.Message> out,
            Set<Long> userIds,
            Set<Long> chatIds
    ) {
        SQLiteCursor cursor = null;
        try {
            cursor = db.queryFinalized(sql, selfUserId);
            while (cursor.next()) {
                int mid = cursor.intValue(0);
                if (mid <= 0 || out.containsKey(mid)) {
                    continue;
                }
                NativeByteBuffer buffer = cursor.byteBufferValue(1);
                if (buffer == null) continue;
                try {
                    TLRPC.Message message = TLRPC.Message.TLdeserialize(buffer, buffer.readInt32(false), false);
                    if (message != null) {
                        out.put(mid, message);
                        collectPeerRefs(message, userIds, chatIds);
                    }
                } catch (Exception ignore) {
                } finally {
                    buffer.reuse();
                }
            }
        } catch (Exception e) {
            FileLog.e("LocalCacheExtractor collectMessages failed: " + sql, e);
        } finally {
            disposeQuietly(cursor);
        }
    }

    private static void collectPeerRefs(TLRPC.Message msg, Set<Long> userIds, Set<Long> chatIds) {
        addPeerRef(msg.saved_peer_id, userIds, chatIds);
        if (msg.fwd_from != null) {
            addPeerRef(msg.fwd_from.from_id, userIds, chatIds);
            addPeerRef(msg.fwd_from.saved_from_peer, userIds, chatIds);
        }
    }

    private static void addPeerRef(TLRPC.Peer peer, Set<Long> userIds, Set<Long> chatIds) {
        if (peer == null) return;
        if (peer.user_id != 0) userIds.add(peer.user_id);
        if (peer.chat_id != 0) chatIds.add(peer.chat_id);
        if (peer.channel_id != 0) chatIds.add(peer.channel_id);
    }

    private static Map<Long, TLRPC.User> loadUsers(MessagesStorage storage, Set<Long> userIds) {
        Map<Long, TLRPC.User> map = new HashMap<>();
        if (userIds.isEmpty()) return map;
        try {
            ArrayList<TLRPC.User> users = new ArrayList<>();
            storage.getUsersInternal(new ArrayList<>(userIds), users);
            for (TLRPC.User u : users) {
                if (u != null) map.put(u.id, u);
            }
        } catch (Exception e) {
            FileLog.e("LocalCacheExtractor loadUsers failed", e);
        }
        return map;
    }

    private static Map<Long, TLRPC.Chat> loadChats(MessagesStorage storage, Set<Long> chatIds) {
        Map<Long, TLRPC.Chat> map = new HashMap<>();
        if (chatIds.isEmpty()) return map;
        try {
            StringBuilder sb = new StringBuilder();
            for (Long id : chatIds) {
                if (sb.length() > 0) sb.append(',');
                sb.append(id);
            }
            ArrayList<TLRPC.Chat> chats = new ArrayList<>();
            storage.getChatsInternal(sb.toString(), chats);
            for (TLRPC.Chat c : chats) {
                if (c != null) map.put(c.id, c);
            }
        } catch (Exception e) {
            FileLog.e("LocalCacheExtractor loadChats failed", e);
        }
        return map;
    }

    private static Map<Long, String> loadUsersAbout(SQLiteDatabase db, Set<Long> userIds) {
        Map<Long, String> map = new HashMap<>();
        if (userIds.isEmpty()) return map;
        SQLiteCursor cursor = null;
        try {
            StringBuilder sb = new StringBuilder("SELECT uid, about FROM users_data WHERE uid IN (");
            int idx = 0;
            for (Long uid : userIds) {
                if (idx++ > 0) sb.append(',');
                sb.append(uid);
            }
            sb.append(')');
            cursor = db.queryFinalized(sb.toString());
            while (cursor.next()) {
                long uid = cursor.longValue(0);
                String about = cursor.stringValue(1);
                if (about != null && !about.isEmpty()) {
                    map.put(uid, about);
                }
            }
        } catch (Exception e) {
            FileLog.e("LocalCacheExtractor loadUsersAbout failed", e);
        } finally {
            disposeQuietly(cursor);
        }
        return map;
    }

    private static void disposeQuietly(SQLiteCursor cursor) {
        if (cursor != null) {
            try {
                cursor.dispose();
            } catch (Exception ignore) {
            }
        }
    }

    private static final class ListHolder {
        final ArrayList<Long> dids = new ArrayList<>();
        final ArrayList<Boolean> pinned = new ArrayList<>();
        final ArrayList<Integer> counts = new ArrayList<>();

        void add(long did, boolean isPinned, int count) {
            dids.add(did);
            pinned.add(isPinned);
            counts.add(count);
        }
    }
}
