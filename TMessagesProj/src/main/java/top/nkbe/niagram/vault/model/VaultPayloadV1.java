package top.nkbe.niagram.vault.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Versioned, TL-layer-independent schema for Niagram Vault (v1).
 * Kept free of Android and Telegram dependencies so it remains readable across upstream upgrades
 * and can be unit-tested on a plain JVM.
 */
public final class VaultPayloadV1 {
    public static final int SCHEMA_VERSION = 1;

    public int schemaVersion = SCHEMA_VERSION;
    public AccountSummary account = new AccountSummary();
    public SyncCursor syncCursor = new SyncCursor();
    public List<VaultMessage> messages = new ArrayList<>();
    public List<SavedDialogRecord> savedDialogs = new ArrayList<>();
    public List<SavedTagRecord> savedTags = new ArrayList<>();
    public List<ContactRecord> contacts = new ArrayList<>();

    public static final class AccountSummary {
        public long userId;
        public String firstName = "";
        public String lastName = "";
        public String username = "";
        public String phone = "";
        public long capturedAtSec;
        public String triggerReason = "";
        public boolean autoRescue;
    }

    public static final class SyncCursor {
        public int lastSyncedMid;
        public int oldestSyncedMid;
        public boolean historyEndReached;
        public int syncedMessageCount;
        public int totalKnownCount;
        public long lastSyncAtSec;
    }

    public static final class VaultMessage {
        public int mid;
        public int date;
        public int editDate;
        public long savedDialogId;
        public String text = "";
        public List<EntityRecord> entities = new ArrayList<>();
        public int replyToMid;
        public String fwdFromName = "";
        public long fwdFromId;
        public int fwdDate;
        public List<String> tags = new ArrayList<>();
        public MediaMeta media;
        public boolean pinned;
    }

    public static final class EntityRecord {
        public String type = "";
        public int offset;
        public int length;
        public String url = "";
        public String language = "";
    }

    public static final class MediaMeta {
        public String kind = "";
        public String fileName = "";
        public String mimeType = "";
        public long sizeBytes;
        public String title = "";
        public String url = "";
        // Reserved for Layer 2 chunked image backup.
        public String mediaId = "";
        public boolean storedLocally;
    }

    public static final class SavedDialogRecord {
        public long dialogId;
        public String displayName = "";
        public String username = "";
        public boolean pinned;
        public int count;
    }

    public static final class SavedTagRecord {
        public String reactionKey = "";
        public String title = "";
        public int count;
    }

    public static final class ContactRecord {
        public long userId;
        public String firstName = "";
        public String lastName = "";
        public String localName = "";
        public String username = "";
        public String phone = "";
        public boolean mutual;
        public boolean deleted;
        public boolean bot;
        public String about = "";
    }
}
