package top.nkbe.niagram.vault.sync;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import top.nkbe.niagram.vault.config.VaultConfig;
import top.nkbe.niagram.vault.core.VaultMerger;
import top.nkbe.niagram.vault.extract.LocalCacheExtractor;
import top.nkbe.niagram.vault.extract.VaultMessageMapper;
import top.nkbe.niagram.vault.model.VaultPayloadV1;
import top.nkbe.niagram.vault.storage.VaultRepository;

/**
 * Throttled, resumable active backup engine for Saved Messages (text + metadata + tags)
 * and Contacts. Starts automatically with a local SQLite baseline snapshot, then fetches
 * full cloud history at 400ms/page with graceful FLOOD_WAIT pause/retry.
 */
public final class SavedMessagesSyncEngine {

    public enum State {
        IDLE,
        BASELINE,
        SYNCING_META,
        SYNCING_DELTA,
        SYNCING_HISTORY,
        SAVING,
        PAUSED_FLOOD,
        PAUSED_USER,
        DONE,
        ERROR
    }

    public static final class Status {
        public final State state;
        public final int account;
        public final int messageCount;
        public final int contactCount;
        public final int floodWaitSec;
        public final boolean historyEndReached;
        public final String errorMessage;

        Status(State state, int account, int messageCount, int contactCount, int floodWaitSec, boolean historyEndReached, String errorMessage) {
            this.state = state;
            this.account = account;
            this.messageCount = messageCount;
            this.contactCount = contactCount;
            this.floodWaitSec = floodWaitSec;
            this.historyEndReached = historyEndReached;
            this.errorMessage = errorMessage;
        }
    }

    public interface Listener {
        void onStatusChanged(Status status);
    }

    private static final int PAGE_LIMIT = 100;
    private static final int CHECKPOINT_EVERY_PAGES = 10;

    private static final SavedMessagesSyncEngine INSTANCE = new SavedMessagesSyncEngine();

    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private volatile boolean cancelRequested;
    private volatile boolean running;
    private volatile Status currentStatus = new Status(State.IDLE, -1, 0, 0, 0, false, "");

    private int activeAccount;
    private long activeUserId;
    private VaultPayloadV1 workingPayload;
    private boolean canSafelyOverwriteActive;
    private int pagesSinceCheckpoint;
    private int deltaOffsetId;
    private int historyOffsetId;
    private int initialLastSyncedMid;

    private SavedMessagesSyncEngine() {
    }

    public static SavedMessagesSyncEngine getInstance() {
        return INSTANCE;
    }

    public void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) {
            listeners.add(l);
            l.onStatusChanged(currentStatus);
        }
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    public Status getStatus() {
        return currentStatus;
    }

    public boolean isRunning() {
        return running;
    }

    public void pause() {
        cancelRequested = true;
    }

    public void startOrResume(int account, VaultPayloadV1 preloadedExisting) {
        if (running) {
            return;
        }
        AccountInstance instance = AccountInstance.getInstance(account);
        UserConfig uc = instance.getUserConfig();
        long userId = uc.getClientUserId();
        if (userId == 0 || !VaultConfig.isEnabledForUser(userId)) {
            return;
        }

        running = true;
        cancelRequested = false;
        activeAccount = account;
        activeUserId = userId;
        pagesSinceCheckpoint = 0;

        VaultRepository.VaultEntry existingEntry = VaultRepository.findActiveSyncEntry(userId);
        if (preloadedExisting != null) {
            workingPayload = preloadedExisting;
            canSafelyOverwriteActive = true;
        } else if (existingEntry == null) {
            workingPayload = new VaultPayloadV1();
            canSafelyOverwriteActive = true;
        } else {
            VaultPayloadV1 tried = VaultRepository.tryLoadActivePayloadWithKeystore(userId);
            if (tried != null) {
                workingPayload = tried;
                canSafelyOverwriteActive = true;
            } else {
                workingPayload = new VaultPayloadV1();
                canSafelyOverwriteActive = false;
            }
        }

        initialLastSyncedMid = Math.max(VaultConfig.getLastSyncedMid(userId), workingPayload.syncCursor.lastSyncedMid);
        boolean endReached = VaultConfig.isHistoryEndReached(userId) || workingPayload.syncCursor.historyEndReached;
        historyOffsetId = workingPayload.syncCursor.oldestSyncedMid > 0
                ? workingPayload.syncCursor.oldestSyncedMid
                : VaultConfig.getOldestSyncedMid(userId);
        if (endReached) {
            workingPayload.syncCursor.historyEndReached = true;
        }
        deltaOffsetId = 0;

        VaultPayloadV1.AccountSummary summary = VaultMessageMapper.mapAccount(uc.getCurrentUser(), userId, "ACTIVE_SYNC", false);
        emit(State.BASELINE, 0, "");

        MessagesStorage storage = instance.getMessagesStorage();
        storage.getStorageQueue().postRunnable(() -> {
            try {
                VaultPayloadV1 baseline = LocalCacheExtractor.extractOnStorageThread(storage, summary);
                workingPayload = VaultMerger.mergePayloads(workingPayload, baseline);
                if (canSafelyOverwriteActive) {
                    saveCheckpointInternal();
                }
            } catch (Throwable t) {
                FileLog.e("SavedMessagesSyncEngine baseline failed", t);
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (checkCancelled()) return;
                emit(State.SYNCING_META, 0, "");
                fetchSavedDialogs();
            });
        });
    }

    private void fetchSavedDialogs() {
        if (checkCancelled()) return;
        TLRPC.TL_messages_getSavedDialogs req = new TLRPC.TL_messages_getSavedDialogs();
        req.offset_peer = new TLRPC.TL_inputPeerEmpty();
        req.limit = PAGE_LIMIT;
        req.hash = 0;
        ConnectionsManager.getInstance(activeAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (checkCancelled()) return;
            if (err != null) {
                handleError(err, this::fetchSavedDialogs);
                return;
            }
            List<TLRPC.savedDialog> dialogs = null;
            List<TLRPC.User> users = null;
            List<TLRPC.Chat> chats = null;
            if (res instanceof TLRPC.TL_messages_savedDialogs) {
                TLRPC.TL_messages_savedDialogs d = (TLRPC.TL_messages_savedDialogs) res;
                dialogs = d.dialogs;
                users = d.users;
                chats = d.chats;
            } else if (res instanceof TLRPC.TL_messages_savedDialogsSlice) {
                TLRPC.TL_messages_savedDialogsSlice d = (TLRPC.TL_messages_savedDialogsSlice) res;
                dialogs = d.dialogs;
                users = d.users;
                chats = d.chats;
            }
            if (dialogs != null) {
                Map<Long, TLRPC.User> userMap = toUserMap(users);
                Map<Long, TLRPC.Chat> chatMap = toChatMap(chats);
                VaultPayloadV1 patch = new VaultPayloadV1();
                patch.account = workingPayload.account;
                for (TLRPC.savedDialog sd : dialogs) {
                    if (sd instanceof TLRPC.TL_savedDialog) {
                        TLRPC.TL_savedDialog tsd = (TLRPC.TL_savedDialog) sd;
                        long did = org.telegram.messenger.DialogObject.getPeerDialogId(tsd.peer);
                        if (did != 0) {
                            VaultPayloadV1.SavedDialogRecord rec = new VaultPayloadV1.SavedDialogRecord();
                            rec.dialogId = did;
                            rec.pinned = tsd.pinned;
                            rec.displayName = VaultMessageMapper.resolvePeerName(did, userMap, chatMap);
                            rec.username = VaultMessageMapper.resolvePeerUsername(did, userMap, chatMap);
                            patch.savedDialogs.add(rec);
                        }
                    }
                }
                workingPayload = VaultMerger.mergePayloads(workingPayload, patch);
            }
            scheduleNext(this::fetchSavedTags);
        }));
    }

    private void fetchSavedTags() {
        if (checkCancelled()) return;
        TLRPC.TL_messages_getSavedReactionTags req = new TLRPC.TL_messages_getSavedReactionTags();
        req.hash = 0;
        ConnectionsManager.getInstance(activeAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (checkCancelled()) return;
            if (err != null) {
                handleError(err, this::fetchSavedTags);
                return;
            }
            if (res instanceof TLRPC.TL_messages_savedReactionsTags) {
                TLRPC.TL_messages_savedReactionsTags tags = (TLRPC.TL_messages_savedReactionsTags) res;
                VaultPayloadV1 patch = new VaultPayloadV1();
                patch.account = workingPayload.account;
                if (tags.tags != null) {
                    for (TLRPC.TL_savedReactionTag t : tags.tags) {
                        VaultPayloadV1.SavedTagRecord rec = VaultMessageMapper.mapSavedTag(t);
                        if (rec != null) {
                            patch.savedTags.add(rec);
                        }
                    }
                }
                workingPayload = VaultMerger.mergePayloads(workingPayload, patch);
            }
            scheduleNext(this::fetchContacts);
        }));
    }

    private void fetchContacts() {
        if (checkCancelled()) return;
        TLRPC.TL_contacts_getContacts req = new TLRPC.TL_contacts_getContacts();
        req.hash = 0;
        ConnectionsManager.getInstance(activeAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (checkCancelled()) return;
            if (err != null) {
                handleError(err, this::fetchContacts);
                return;
            }
            if (res instanceof TLRPC.TL_contacts_contacts) {
                TLRPC.TL_contacts_contacts cc = (TLRPC.TL_contacts_contacts) res;
                Map<Long, Boolean> mutualMap = new HashMap<>();
                if (cc.contacts != null) {
                    for (TLRPC.TL_contact tc : cc.contacts) {
                        if (tc != null) {
                            mutualMap.put(tc.user_id, tc.mutual);
                        }
                    }
                }
                VaultPayloadV1 patch = new VaultPayloadV1();
                patch.account = workingPayload.account;
                if (cc.users != null) {
                    for (TLRPC.User u : cc.users) {
                        if (u == null) continue;
                        boolean mutual = Boolean.TRUE.equals(mutualMap.get(u.id));
                        VaultPayloadV1.ContactRecord rec = VaultMessageMapper.mapContact(u, mutual, "");
                        if (rec != null) {
                            patch.contacts.add(rec);
                        }
                    }
                }
                workingPayload = VaultMerger.mergePayloads(workingPayload, patch);
            }
            if (initialLastSyncedMid > 0) {
                scheduleNext(this::fetchDeltaPage);
            } else {
                scheduleNext(this::fetchHistoryPage);
            }
        }));
    }

    private void fetchDeltaPage() {
        if (checkCancelled()) return;
        emit(State.SYNCING_DELTA, 0, "");
        TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
        req.peer = new TLRPC.TL_inputPeerSelf();
        req.offset_id = deltaOffsetId;
        req.min_id = initialLastSyncedMid;
        req.limit = PAGE_LIMIT;
        ConnectionsManager.getInstance(activeAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (checkCancelled()) return;
            if (err != null) {
                handleError(err, this::fetchDeltaPage);
                return;
            }
            int received = mergeMessagesResponse(res);
            if (received < PAGE_LIMIT) {
                if (!workingPayload.syncCursor.historyEndReached) {
                    scheduleNext(this::fetchHistoryPage);
                } else {
                    finishAndSave(State.DONE);
                }
            } else {
                int minMid = findMinMid(res);
                if (minMid <= 0 || minMid == deltaOffsetId || minMid <= initialLastSyncedMid) {
                    if (!workingPayload.syncCursor.historyEndReached) {
                        scheduleNext(this::fetchHistoryPage);
                    } else {
                        finishAndSave(State.DONE);
                    }
                } else {
                    deltaOffsetId = minMid;
                    maybeCheckpoint(() -> scheduleNext(this::fetchDeltaPage));
                }
            }
        }));
    }

    private void fetchHistoryPage() {
        if (checkCancelled()) return;
        emit(State.SYNCING_HISTORY, 0, "");
        TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
        req.peer = new TLRPC.TL_inputPeerSelf();
        req.offset_id = historyOffsetId;
        req.limit = PAGE_LIMIT;
        ConnectionsManager.getInstance(activeAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (checkCancelled()) return;
            if (err != null) {
                handleError(err, this::fetchHistoryPage);
                return;
            }
            int received = mergeMessagesResponse(res);
            int totalKnown = extractTotalCount(res);
            if (totalKnown > workingPayload.syncCursor.totalKnownCount) {
                workingPayload.syncCursor.totalKnownCount = totalKnown;
            }
            int minMid = findMinMid(res);
            if (received < PAGE_LIMIT || minMid <= 0 || minMid == historyOffsetId) {
                workingPayload.syncCursor.historyEndReached = true;
                canSafelyOverwriteActive = true;
                finishAndSave(State.DONE);
            } else {
                historyOffsetId = minMid;
                maybeCheckpoint(() -> scheduleNext(this::fetchHistoryPage));
            }
        }));
    }

    private int mergeMessagesResponse(Object res) {
        if (!(res instanceof TLRPC.messages_Messages)) {
            return 0;
        }
        TLRPC.messages_Messages mm = (TLRPC.messages_Messages) res;
        if (mm.messages == null || mm.messages.isEmpty()) {
            return 0;
        }
        Map<Long, TLRPC.User> userMap = toUserMap(mm.users);
        Map<Long, TLRPC.Chat> chatMap = toChatMap(mm.chats);
        VaultPayloadV1 patch = new VaultPayloadV1();
        patch.account = workingPayload.account;
        for (TLRPC.Message msg : mm.messages) {
            VaultPayloadV1.VaultMessage vm = VaultMessageMapper.mapMessage(msg, activeUserId, userMap, chatMap);
            if (vm != null) {
                patch.messages.add(vm);
            }
        }
        workingPayload = VaultMerger.mergePayloads(workingPayload, patch);
        emit(currentStatus.state, 0, "");
        return mm.messages.size();
    }

    private int extractTotalCount(Object res) {
        if (res instanceof TLRPC.TL_messages_messagesSlice) {
            return ((TLRPC.TL_messages_messagesSlice) res).count;
        } else if (res instanceof TLRPC.TL_messages_messages) {
            return ((TLRPC.TL_messages_messages) res).messages.size();
        }
        return 0;
    }

    private int findMinMid(Object res) {
        if (!(res instanceof TLRPC.messages_Messages)) return 0;
        ArrayList<TLRPC.Message> msgs = ((TLRPC.messages_Messages) res).messages;
        if (msgs == null || msgs.isEmpty()) return 0;
        int min = Integer.MAX_VALUE;
        for (TLRPC.Message m : msgs) {
            if (m != null && m.id > 0 && m.id < min) {
                min = m.id;
            }
        }
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    private void maybeCheckpoint(Runnable next) {
        pagesSinceCheckpoint++;
        if (pagesSinceCheckpoint >= CHECKPOINT_EVERY_PAGES && canSafelyOverwriteActive) {
            pagesSinceCheckpoint = 0;
            Utilities.globalQueue.postRunnable(() -> {
                saveCheckpointInternal();
                AndroidUtilities.runOnUIThread(next);
            });
        } else {
            next.run();
        }
    }

    private void finishAndSave(State finalState) {
        emit(State.SAVING, 0, "");
        Utilities.globalQueue.postRunnable(() -> {
            String errMsg = "";
            State outState = finalState;
            try {
                if (canSafelyOverwriteActive) {
                    saveCheckpointInternal();
                } else {
                    // Existing archive couldn't be unlocked in background; save as rescue snapshot instead of clobbering.
                    VaultRepository.saveRescueSnapshot(activeUserId, workingPayload);
                }
            } catch (Throwable t) {
                FileLog.e("SavedMessagesSyncEngine save failed", t);
                outState = State.ERROR;
                errMsg = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
            }
            final State fState = outState;
            final String fErr = errMsg;
            AndroidUtilities.runOnUIThread(() -> {
                running = false;
                emit(fState, 0, fErr);
            });
        });
    }

    private void saveCheckpointInternal() {
        try {
            long nowSec = System.currentTimeMillis() / 1000L;
            workingPayload.syncCursor.lastSyncAtSec = nowSec;
            workingPayload.syncCursor.syncedMessageCount = workingPayload.messages.size();
            VaultRepository.saveActiveSnapshot(activeUserId, workingPayload);
            VaultConfig.updateCursor(
                    activeUserId,
                    workingPayload.syncCursor.lastSyncedMid,
                    workingPayload.syncCursor.oldestSyncedMid,
                    workingPayload.syncCursor.historyEndReached,
                    nowSec
            );
        } catch (Throwable t) {
            FileLog.e("SavedMessagesSyncEngine checkpoint failed", t);
        }
    }

    private void handleError(TLRPC.TL_error err, Runnable retryAction) {
        int waitSec = VaultMerger.parseFloodWaitSeconds(err.text);
        if (waitSec > 0) {
            if (VaultMerger.shouldPauseOnFloodWait(waitSec)) {
                Utilities.globalQueue.postRunnable(() -> {
                    if (canSafelyOverwriteActive) saveCheckpointInternal();
                    AndroidUtilities.runOnUIThread(() -> {
                        running = false;
                        emit(State.PAUSED_FLOOD, waitSec, err.text);
                    });
                });
                return;
            }
            emit(currentStatus.state, waitSec, "");
            AndroidUtilities.runOnUIThread(retryAction, (waitSec + 1L) * 1000L);
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            if (canSafelyOverwriteActive) saveCheckpointInternal();
            AndroidUtilities.runOnUIThread(() -> {
                running = false;
                emit(State.ERROR, 0, err.code + ": " + err.text);
            });
        });
    }

    private boolean checkCancelled() {
        if (!cancelRequested) return false;
        Utilities.globalQueue.postRunnable(() -> {
            if (canSafelyOverwriteActive) saveCheckpointInternal();
            AndroidUtilities.runOnUIThread(() -> {
                running = false;
                emit(State.PAUSED_USER, 0, "");
            });
        });
        return true;
    }

    private void scheduleNext(Runnable next) {
        AndroidUtilities.runOnUIThread(next, VaultMerger.SYNC_PAGE_INTERVAL_MS);
    }

    private void emit(State state, int floodWaitSec, String errorMsg) {
        int msgCount = workingPayload != null && workingPayload.messages != null ? workingPayload.messages.size() : 0;
        int contactCount = workingPayload != null && workingPayload.contacts != null ? workingPayload.contacts.size() : 0;
        boolean endReached = workingPayload != null && workingPayload.syncCursor != null && workingPayload.syncCursor.historyEndReached;
        Status s = new Status(state, activeAccount, msgCount, contactCount, floodWaitSec, endReached, errorMsg == null ? "" : errorMsg);
        currentStatus = s;
        for (Listener l : listeners) {
            l.onStatusChanged(s);
        }
    }

    private static Map<Long, TLRPC.User> toUserMap(List<TLRPC.User> list) {
        Map<Long, TLRPC.User> map = new HashMap<>();
        if (list != null) {
            for (TLRPC.User u : list) {
                if (u != null) map.put(u.id, u);
            }
        }
        return map;
    }

    private static Map<Long, TLRPC.Chat> toChatMap(List<TLRPC.Chat> list) {
        Map<Long, TLRPC.Chat> map = new HashMap<>();
        if (list != null) {
            for (TLRPC.Chat c : list) {
                if (c != null) map.put(c.id, c);
            }
        }
        return map;
    }
}
