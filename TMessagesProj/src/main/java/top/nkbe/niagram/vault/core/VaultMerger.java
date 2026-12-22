package top.nkbe.niagram.vault.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import top.nkbe.niagram.vault.model.VaultPayloadV1;

/**
 * Pure-Java merge, deduplication, search/filter, and formatting helpers for Niagram Vault.
 */
public final class VaultMerger {

    public static final int MIN_PASSWORD_LENGTH = 6;
    public static final int FLOOD_WAIT_AUTO_RETRY_LIMIT_SEC = 30;
    public static final int SYNC_PAGE_INTERVAL_MS = 400;

    private VaultMerger() {
    }

    public enum ContactRecoveryType {
        PHONE,
        USERNAME,
        UNRECOVERABLE
    }

    public static VaultPayloadV1 mergePayloads(VaultPayloadV1 base, VaultPayloadV1 incoming) {
        VaultPayloadV1 result = new VaultPayloadV1();
        result.schemaVersion = VaultPayloadV1.SCHEMA_VERSION;

        result.account = mergeAccount(base != null ? base.account : null, incoming != null ? incoming.account : null);
        result.syncCursor = mergeCursor(base != null ? base.syncCursor : null, incoming != null ? incoming.syncCursor : null);

        // Merge messages by mid
        Map<Integer, VaultPayloadV1.VaultMessage> msgMap = new LinkedHashMap<>();
        if (base != null && base.messages != null) {
            for (VaultPayloadV1.VaultMessage m : base.messages) {
                if (m != null && m.mid != 0) msgMap.put(m.mid, copyMessage(m));
            }
        }
        if (incoming != null && incoming.messages != null) {
            for (VaultPayloadV1.VaultMessage m : incoming.messages) {
                if (m == null || m.mid == 0) continue;
                VaultPayloadV1.VaultMessage existing = msgMap.get(m.mid);
                msgMap.put(m.mid, existing == null ? copyMessage(m) : mergeMessage(existing, m));
            }
        }
        List<VaultPayloadV1.VaultMessage> mergedMsgs = new ArrayList<>(msgMap.values());
        mergedMsgs.sort(Comparator.comparingInt((VaultPayloadV1.VaultMessage m) -> m.date).reversed()
                .thenComparing(Comparator.comparingInt((VaultPayloadV1.VaultMessage m) -> m.mid).reversed()));
        result.messages = mergedMsgs;

        // Merge saved dialogs by dialogId
        Map<Long, VaultPayloadV1.SavedDialogRecord> dialogMap = new LinkedHashMap<>();
        if (base != null && base.savedDialogs != null) {
            for (VaultPayloadV1.SavedDialogRecord d : base.savedDialogs) {
                if (d != null && d.dialogId != 0) dialogMap.put(d.dialogId, copyDialog(d));
            }
        }
        if (incoming != null && incoming.savedDialogs != null) {
            for (VaultPayloadV1.SavedDialogRecord d : incoming.savedDialogs) {
                if (d == null || d.dialogId == 0) continue;
                VaultPayloadV1.SavedDialogRecord existing = dialogMap.get(d.dialogId);
                if (existing == null) {
                    dialogMap.put(d.dialogId, copyDialog(d));
                } else {
                    if (!isEmpty(d.displayName)) existing.displayName = d.displayName;
                    if (!isEmpty(d.username)) existing.username = d.username;
                    existing.pinned = d.pinned;
                    if (d.count > 0) existing.count = d.count;
                }
            }
        }
        result.savedDialogs = new ArrayList<>(dialogMap.values());

        // Merge saved tags by reactionKey
        Map<String, VaultPayloadV1.SavedTagRecord> tagMap = new LinkedHashMap<>();
        if (base != null && base.savedTags != null) {
            for (VaultPayloadV1.SavedTagRecord t : base.savedTags) {
                if (t != null && !isEmpty(t.reactionKey)) tagMap.put(t.reactionKey, copyTag(t));
            }
        }
        if (incoming != null && incoming.savedTags != null) {
            for (VaultPayloadV1.SavedTagRecord t : incoming.savedTags) {
                if (t == null || isEmpty(t.reactionKey)) continue;
                VaultPayloadV1.SavedTagRecord existing = tagMap.get(t.reactionKey);
                if (existing == null) {
                    tagMap.put(t.reactionKey, copyTag(t));
                } else {
                    if (!isEmpty(t.title)) existing.title = t.title;
                    if (t.count > 0) existing.count = t.count;
                }
            }
        }
        result.savedTags = new ArrayList<>(tagMap.values());

        // Merge contacts by userId
        Map<Long, VaultPayloadV1.ContactRecord> contactMap = new LinkedHashMap<>();
        if (base != null && base.contacts != null) {
            for (VaultPayloadV1.ContactRecord c : base.contacts) {
                if (c != null && c.userId != 0) contactMap.put(c.userId, copyContact(c));
            }
        }
        if (incoming != null && incoming.contacts != null) {
            for (VaultPayloadV1.ContactRecord c : incoming.contacts) {
                if (c == null || c.userId == 0) continue;
                VaultPayloadV1.ContactRecord existing = contactMap.get(c.userId);
                contactMap.put(c.userId, existing == null ? copyContact(c) : mergeContact(existing, c));
            }
        }
        List<VaultPayloadV1.ContactRecord> mergedContacts = new ArrayList<>(contactMap.values());
        mergedContacts.sort(VaultMerger::compareContacts);
        result.contacts = mergedContacts;

        result.syncCursor.syncedMessageCount = result.messages.size();
        for (VaultPayloadV1.VaultMessage m : result.messages) {
            if (m.mid > result.syncCursor.lastSyncedMid) {
                result.syncCursor.lastSyncedMid = m.mid;
            }
            if (m.mid > 0 && (result.syncCursor.oldestSyncedMid == 0 || m.mid < result.syncCursor.oldestSyncedMid)) {
                result.syncCursor.oldestSyncedMid = m.mid;
            }
        }
        return result;
    }

    public static List<VaultPayloadV1.VaultMessage> filterMessages(
            List<VaultPayloadV1.VaultMessage> messages,
            String query,
            Long savedDialogIdFilter,
            String tagFilter
    ) {
        List<VaultPayloadV1.VaultMessage> out = new ArrayList<>();
        if (messages == null || messages.isEmpty()) return out;
        String[] tokens = tokenizeQuery(query);
        boolean hasTagFilter = !isEmpty(tagFilter);
        for (VaultPayloadV1.VaultMessage m : messages) {
            if (m == null) continue;
            if (savedDialogIdFilter != null && m.savedDialogId != savedDialogIdFilter) continue;
            if (hasTagFilter && (m.tags == null || !m.tags.contains(tagFilter))) continue;
            if (tokens.length > 0 && !matchesMessage(m, tokens)) continue;
            out.add(m);
        }
        return out;
    }

    public static List<VaultPayloadV1.ContactRecord> filterContacts(
            List<VaultPayloadV1.ContactRecord> contacts,
            String query
    ) {
        List<VaultPayloadV1.ContactRecord> out = new ArrayList<>();
        if (contacts == null || contacts.isEmpty()) return out;
        String[] tokens = tokenizeQuery(query);
        for (VaultPayloadV1.ContactRecord c : contacts) {
            if (c == null) continue;
            if (tokens.length > 0 && !matchesContact(c, tokens)) continue;
            out.add(c);
        }
        out.sort(VaultMerger::compareContacts);
        return out;
    }

    public static ContactRecoveryType classifyContactRecovery(VaultPayloadV1.ContactRecord c) {
        if (c == null) return ContactRecoveryType.UNRECOVERABLE;
        if (!isEmpty(c.phone)) return ContactRecoveryType.PHONE;
        if (!isEmpty(c.username)) return ContactRecoveryType.USERNAME;
        return ContactRecoveryType.UNRECOVERABLE;
    }

    public static String formatContactDisplayName(VaultPayloadV1.ContactRecord c) {
        if (c == null) return "";
        if (!isEmpty(c.localName)) return c.localName.trim();
        String full = (safe(c.firstName) + " " + safe(c.lastName)).trim();
        if (!full.isEmpty()) return full;
        if (!isEmpty(c.username)) return "@" + c.username;
        if (!isEmpty(c.phone)) return "+" + c.phone.replaceAll("^\\+", "");
        return "ID " + c.userId;
    }

    public static String formatPhoneForCopy(String phone) {
        if (isEmpty(phone)) return "";
        String cleaned = phone.trim();
        return cleaned.startsWith("+") ? cleaned : "+" + cleaned;
    }

    public static boolean isValidPassword(char[] password) {
        return password != null && password.length >= MIN_PASSWORD_LENGTH;
    }

    public static boolean shouldPauseOnFloodWait(int floodWaitSeconds) {
        return floodWaitSeconds > FLOOD_WAIT_AUTO_RETRY_LIMIT_SEC;
    }

    public static int parseFloodWaitSeconds(String errorText) {
        if (isEmpty(errorText)) return 0;
        int idx = errorText.indexOf("FLOOD_WAIT_");
        if (idx < 0) {
            idx = errorText.indexOf("FLOOD_PREMIUM_WAIT_");
            if (idx < 0) return 0;
            idx += "FLOOD_PREMIUM_WAIT_".length();
        } else {
            idx += "FLOOD_WAIT_".length();
        }
        int end = idx;
        while (end < errorText.length() && Character.isDigit(errorText.charAt(end))) {
            end++;
        }
        if (end == idx) return 0;
        try {
            return Integer.parseInt(errorText.substring(idx, end));
        } catch (NumberFormatException ignore) {
            return 0;
        }
    }

    private static VaultPayloadV1.AccountSummary mergeAccount(VaultPayloadV1.AccountSummary a, VaultPayloadV1.AccountSummary b) {
        VaultPayloadV1.AccountSummary out = new VaultPayloadV1.AccountSummary();
        VaultPayloadV1.AccountSummary primary = (b != null && b.capturedAtSec >= (a != null ? a.capturedAtSec : 0L)) ? b : a;
        VaultPayloadV1.AccountSummary secondary = primary == b ? a : b;
        if (primary == null) return out;
        out.userId = primary.userId != 0 ? primary.userId : (secondary != null ? secondary.userId : 0L);
        out.firstName = pick(primary.firstName, secondary != null ? secondary.firstName : "");
        out.lastName = pick(primary.lastName, secondary != null ? secondary.lastName : "");
        out.username = pick(primary.username, secondary != null ? secondary.username : "");
        out.phone = pick(primary.phone, secondary != null ? secondary.phone : "");
        out.capturedAtSec = primary.capturedAtSec;
        out.triggerReason = pick(primary.triggerReason, secondary != null ? secondary.triggerReason : "");
        out.autoRescue = primary.autoRescue;
        return out;
    }

    private static VaultPayloadV1.SyncCursor mergeCursor(VaultPayloadV1.SyncCursor a, VaultPayloadV1.SyncCursor b) {
        VaultPayloadV1.SyncCursor out = new VaultPayloadV1.SyncCursor();
        if (a != null) {
            out.lastSyncedMid = a.lastSyncedMid;
            out.oldestSyncedMid = a.oldestSyncedMid;
            out.historyEndReached = a.historyEndReached;
            out.totalKnownCount = a.totalKnownCount;
            out.lastSyncAtSec = a.lastSyncAtSec;
        }
        if (b != null) {
            out.lastSyncedMid = Math.max(out.lastSyncedMid, b.lastSyncedMid);
            if (b.oldestSyncedMid > 0 && (out.oldestSyncedMid == 0 || b.oldestSyncedMid < out.oldestSyncedMid)) {
                out.oldestSyncedMid = b.oldestSyncedMid;
            }
            out.historyEndReached = out.historyEndReached || b.historyEndReached;
            out.totalKnownCount = Math.max(out.totalKnownCount, b.totalKnownCount);
            out.lastSyncAtSec = Math.max(out.lastSyncAtSec, b.lastSyncAtSec);
        }
        return out;
    }

    private static VaultPayloadV1.VaultMessage mergeMessage(VaultPayloadV1.VaultMessage a, VaultPayloadV1.VaultMessage b) {
        VaultPayloadV1.VaultMessage newer = b.editDate >= a.editDate ? b : a;
        VaultPayloadV1.VaultMessage older = newer == b ? a : b;
        VaultPayloadV1.VaultMessage out = copyMessage(newer);
        if (out.date == 0) out.date = older.date;
        if (out.savedDialogId == 0) out.savedDialogId = older.savedDialogId;
        if (isEmpty(out.text)) {
            out.text = older.text;
            out.entities = copyEntities(older.entities);
        }
        if (out.replyToMid == 0) out.replyToMid = older.replyToMid;
        if (isEmpty(out.fwdFromName)) out.fwdFromName = older.fwdFromName;
        if (out.fwdFromId == 0) out.fwdFromId = older.fwdFromId;
        if (out.fwdDate == 0) out.fwdDate = older.fwdDate;
        if (out.media == null) out.media = copyMedia(older.media);
        LinkedHashSet<String> tagSet = new LinkedHashSet<>();
        if (newer.tags != null) tagSet.addAll(newer.tags);
        if (older.tags != null) tagSet.addAll(older.tags);
        out.tags = new ArrayList<>(tagSet);
        out.pinned = newer.pinned || older.pinned;
        return out;
    }

    private static VaultPayloadV1.ContactRecord mergeContact(VaultPayloadV1.ContactRecord a, VaultPayloadV1.ContactRecord b) {
        VaultPayloadV1.ContactRecord out = new VaultPayloadV1.ContactRecord();
        out.userId = b.userId != 0 ? b.userId : a.userId;
        out.firstName = pick(b.firstName, a.firstName);
        out.lastName = pick(b.lastName, a.lastName);
        out.localName = pick(b.localName, a.localName);
        out.username = pick(b.username, a.username);
        out.phone = pick(b.phone, a.phone);
        out.mutual = b.mutual || a.mutual;
        out.deleted = b.deleted;
        out.bot = b.bot || a.bot;
        out.about = pick(b.about, a.about);
        return out;
    }

    private static int compareContacts(VaultPayloadV1.ContactRecord a, VaultPayloadV1.ContactRecord b) {
        if (a.deleted != b.deleted) return a.deleted ? 1 : -1;
        return formatContactDisplayName(a).toLowerCase(Locale.ROOT)
                .compareTo(formatContactDisplayName(b).toLowerCase(Locale.ROOT));
    }

    private static boolean matchesMessage(VaultPayloadV1.VaultMessage m, String[] tokens) {
        StringBuilder haystack = new StringBuilder();
        if (m.text != null) haystack.append(m.text).append('\n');
        if (m.fwdFromName != null) haystack.append(m.fwdFromName).append('\n');
        if (m.media != null) {
            if (m.media.fileName != null) haystack.append(m.media.fileName).append('\n');
            if (m.media.title != null) haystack.append(m.media.title).append('\n');
            if (m.media.url != null) haystack.append(m.media.url).append('\n');
        }
        String lower = haystack.toString().toLowerCase(Locale.ROOT);
        for (String t : tokens) {
            if (!lower.contains(t)) return false;
        }
        return true;
    }

    private static boolean matchesContact(VaultPayloadV1.ContactRecord c, String[] tokens) {
        String haystack = (safe(c.firstName) + " " + safe(c.lastName) + " " + safe(c.localName)
                + " @" + safe(c.username) + " " + safe(c.phone) + " " + safe(c.about)
                + " " + c.userId).toLowerCase(Locale.ROOT);
        for (String t : tokens) {
            if (!haystack.contains(t)) return false;
        }
        return true;
    }

    private static String[] tokenizeQuery(String query) {
        if (isEmpty(query)) return new String[0];
        String trimmed = query.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) return new String[0];
        return trimmed.split("\\s+");
    }

    private static VaultPayloadV1.VaultMessage copyMessage(VaultPayloadV1.VaultMessage m) {
        VaultPayloadV1.VaultMessage c = new VaultPayloadV1.VaultMessage();
        c.mid = m.mid;
        c.date = m.date;
        c.editDate = m.editDate;
        c.savedDialogId = m.savedDialogId;
        c.text = safe(m.text);
        c.entities = copyEntities(m.entities);
        c.replyToMid = m.replyToMid;
        c.fwdFromName = safe(m.fwdFromName);
        c.fwdFromId = m.fwdFromId;
        c.fwdDate = m.fwdDate;
        c.tags = m.tags != null ? new ArrayList<>(m.tags) : new ArrayList<>();
        c.media = copyMedia(m.media);
        c.pinned = m.pinned;
        return c;
    }

    private static List<VaultPayloadV1.EntityRecord> copyEntities(List<VaultPayloadV1.EntityRecord> list) {
        List<VaultPayloadV1.EntityRecord> out = new ArrayList<>();
        if (list == null) return out;
        for (VaultPayloadV1.EntityRecord e : list) {
            if (e == null) continue;
            VaultPayloadV1.EntityRecord ce = new VaultPayloadV1.EntityRecord();
            ce.type = safe(e.type);
            ce.offset = e.offset;
            ce.length = e.length;
            ce.url = safe(e.url);
            ce.language = safe(e.language);
            out.add(ce);
        }
        return out;
    }

    private static VaultPayloadV1.MediaMeta copyMedia(VaultPayloadV1.MediaMeta m) {
        if (m == null) return null;
        VaultPayloadV1.MediaMeta cm = new VaultPayloadV1.MediaMeta();
        cm.kind = safe(m.kind);
        cm.fileName = safe(m.fileName);
        cm.mimeType = safe(m.mimeType);
        cm.sizeBytes = m.sizeBytes;
        cm.title = safe(m.title);
        cm.url = safe(m.url);
        cm.mediaId = safe(m.mediaId);
        cm.storedLocally = m.storedLocally;
        return cm;
    }

    private static VaultPayloadV1.SavedDialogRecord copyDialog(VaultPayloadV1.SavedDialogRecord d) {
        VaultPayloadV1.SavedDialogRecord cd = new VaultPayloadV1.SavedDialogRecord();
        cd.dialogId = d.dialogId;
        cd.displayName = safe(d.displayName);
        cd.username = safe(d.username);
        cd.pinned = d.pinned;
        cd.count = d.count;
        return cd;
    }

    private static VaultPayloadV1.SavedTagRecord copyTag(VaultPayloadV1.SavedTagRecord t) {
        VaultPayloadV1.SavedTagRecord ct = new VaultPayloadV1.SavedTagRecord();
        ct.reactionKey = safe(t.reactionKey);
        ct.title = safe(t.title);
        ct.count = t.count;
        return ct;
    }

    private static VaultPayloadV1.ContactRecord copyContact(VaultPayloadV1.ContactRecord c) {
        VaultPayloadV1.ContactRecord cc = new VaultPayloadV1.ContactRecord();
        cc.userId = c.userId;
        cc.firstName = safe(c.firstName);
        cc.lastName = safe(c.lastName);
        cc.localName = safe(c.localName);
        cc.username = safe(c.username);
        cc.phone = safe(c.phone);
        cc.mutual = c.mutual;
        cc.deleted = c.deleted;
        cc.bot = c.bot;
        cc.about = safe(c.about);
        return cc;
    }

    private static String pick(String preferred, String fallback) {
        return !isEmpty(preferred) ? preferred : safe(fallback);
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }
}
