package top.nkbe.niagram.vault.storage;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import top.nkbe.niagram.vault.config.VaultConfig;
import top.nkbe.niagram.vault.core.VaultJson;
import top.nkbe.niagram.vault.crypto.KeystoreEnvelopeProvider;
import top.nkbe.niagram.vault.crypto.VaultEnvelope;
import top.nkbe.niagram.vault.model.VaultPayloadV1;

/**
 * Manages encrypted `.ngvault` files under noBackupFilesDir/niagram_vault/
 * so local vaults are excluded from Android Auto Backup and stay isolated per account.
 */
public final class VaultRepository {

    public static final String CATEGORY_SYNC = "sync";
    public static final String CATEGORY_RESCUE = "rescue";
    public static final String CATEGORY_IMPORTED = "imported";

    private static final String ROOT_DIR_NAME = "niagram_vault";
    private static final String ACCOUNTS_DIR_NAME = "accounts";
    private static final String IMPORTED_DIR_NAME = "imported";
    private static final String INDEX_FILE_NAME = "index.json";
    private static final String ACTIVE_FILE_NAME = "vault.ngvault";

    private static final int MAX_RESCUE_PER_ACCOUNT = 3;
    public static final long MAX_CONTAINER_FILE_BYTES = 64L * 1024 * 1024;

    private static final Object LOCK = new Object();

    private VaultRepository() {
    }

    public static final class VaultEntry {
        public String id = "";
        public String category = CATEGORY_SYNC;
        public String accountHash = "";
        public String relativePath = "";
        public long createdAtSec;
        public int protectionMode = VaultEnvelope.MODE_KEYSTORE_RSA_OAEP;
        public int messageCount;
        public int contactCount;
        public long fileSizeBytes;
        public boolean unread;

        public boolean isKeystoreMode() {
            return protectionMode == VaultEnvelope.MODE_KEYSTORE_RSA_OAEP;
        }

        public boolean isPasswordMode() {
            return protectionMode == VaultEnvelope.MODE_PASSWORD_PBKDF2_SHA256;
        }

        public File resolveFile() {
            return new File(getRootDir(), relativePath);
        }
    }

    private static File getRootDir() {
        Context ctx = ApplicationLoader.applicationContext;
        File dir = new File(ctx.getNoBackupFilesDir(), ROOT_DIR_NAME);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private static File getIndexFile() {
        return new File(getRootDir(), INDEX_FILE_NAME);
    }

    private static File getAccountDir(String accountHash) {
        File dir = new File(new File(getRootDir(), ACCOUNTS_DIR_NAME), accountHash);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private static File getImportedDir() {
        File dir = new File(getRootDir(), IMPORTED_DIR_NAME);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static List<VaultEntry> listEntries() {
        synchronized (LOCK) {
            List<VaultEntry> entries = loadIndexLocked();
            List<VaultEntry> alive = new ArrayList<>();
            boolean dirty = false;
            for (VaultEntry e : entries) {
                if (e.resolveFile().isFile()) {
                    alive.add(e);
                } else {
                    dirty = true;
                }
            }
            if (dirty) {
                saveIndexLocked(alive);
            }
            alive.sort(Comparator.comparingLong((VaultEntry e) -> e.createdAtSec).reversed());
            return alive;
        }
    }

    public static VaultEntry findActiveSyncEntry(long userId) {
        String hash = VaultConfig.computeAccountHash(userId);
        for (VaultEntry e : listEntries()) {
            if (CATEGORY_SYNC.equals(e.category) && hash.equals(e.accountHash)) {
                return e;
            }
        }
        return null;
    }

    public static VaultEntry saveActiveSnapshot(long userId, VaultPayloadV1 payload)
            throws VaultEnvelope.VaultCryptoException, IOException {
        String accountHash = VaultConfig.computeAccountHash(userId);
        long nowSec = System.currentTimeMillis() / 1000L;
        if (payload.account != null && payload.account.capturedAtSec == 0L) {
            payload.account.capturedAtSec = nowSec;
        }
        byte[] plaintext = VaultJson.encodeUtf8(payload);
        byte[] sealed = VaultEnvelope.encryptWithKeyWrapper(
                plaintext,
                userId,
                nowSec,
                (byte) 0,
                KeystoreEnvelopeProvider.getInstance()
        );
        String relPath = ACCOUNTS_DIR_NAME + "/" + accountHash + "/" + ACTIVE_FILE_NAME;
        File target = new File(getRootDir(), relPath);
        synchronized (LOCK) {
            getAccountDir(accountHash);
            writeBytesAtomically(target, sealed);

            List<VaultEntry> entries = loadIndexLocked();
            entries.removeIf(e -> CATEGORY_SYNC.equals(e.category) && accountHash.equals(e.accountHash));
            VaultEntry entry = new VaultEntry();
            entry.id = "sync_" + accountHash;
            entry.category = CATEGORY_SYNC;
            entry.accountHash = accountHash;
            entry.relativePath = relPath;
            entry.createdAtSec = nowSec;
            entry.protectionMode = VaultEnvelope.MODE_KEYSTORE_RSA_OAEP;
            entry.messageCount = payload.messages != null ? payload.messages.size() : 0;
            entry.contactCount = payload.contacts != null ? payload.contacts.size() : 0;
            entry.fileSizeBytes = sealed.length;
            entry.unread = false;
            entries.add(entry);
            saveIndexLocked(entries);
            return entry;
        }
    }

    public static VaultEntry saveRescueSnapshot(long userId, VaultPayloadV1 payload)
            throws VaultEnvelope.VaultCryptoException, IOException {
        String accountHash = VaultConfig.computeAccountHash(userId);
        long nowSec = System.currentTimeMillis() / 1000L;
        if (payload.account != null) {
            payload.account.capturedAtSec = nowSec;
            payload.account.autoRescue = true;
        }
        byte[] plaintext = VaultJson.encodeUtf8(payload);
        byte[] sealed = VaultEnvelope.encryptWithKeyWrapper(
                plaintext,
                userId,
                nowSec,
                VaultEnvelope.FLAG_AUTO_RESCUE,
                KeystoreEnvelopeProvider.getInstance()
        );
        String fileName = "rescue_" + nowSec + "_" + (System.nanoTime() & 0xFFFF) + ".ngvault";
        String relPath = ACCOUNTS_DIR_NAME + "/" + accountHash + "/" + fileName;
        File target = new File(getRootDir(), relPath);
        synchronized (LOCK) {
            getAccountDir(accountHash);
            writeBytesAtomically(target, sealed);

            List<VaultEntry> entries = loadIndexLocked();
            VaultEntry entry = new VaultEntry();
            entry.id = "rescue_" + UUID.randomUUID().toString().replace("-", "");
            entry.category = CATEGORY_RESCUE;
            entry.accountHash = accountHash;
            entry.relativePath = relPath;
            entry.createdAtSec = nowSec;
            entry.protectionMode = VaultEnvelope.MODE_KEYSTORE_RSA_OAEP;
            entry.messageCount = payload.messages != null ? payload.messages.size() : 0;
            entry.contactCount = payload.contacts != null ? payload.contacts.size() : 0;
            entry.fileSizeBytes = sealed.length;
            entry.unread = true;
            entries.add(entry);

            // Retain only the newest MAX_RESCUE_PER_ACCOUNT rescue snapshots for this account.
            List<VaultEntry> accountRescues = new ArrayList<>();
            for (VaultEntry e : entries) {
                if (CATEGORY_RESCUE.equals(e.category) && accountHash.equals(e.accountHash)) {
                    accountRescues.add(e);
                }
            }
            if (accountRescues.size() > MAX_RESCUE_PER_ACCOUNT) {
                accountRescues.sort(Comparator.comparingLong((VaultEntry e) -> e.createdAtSec).reversed());
                for (int i = MAX_RESCUE_PER_ACCOUNT; i < accountRescues.size(); i++) {
                    VaultEntry old = accountRescues.get(i);
                    deleteQuietly(old.resolveFile());
                    entries.remove(old);
                }
            }
            saveIndexLocked(entries);
            VaultConfig.setHasUnreadRescue(true);
            return entry;
        }
    }

    public static void markAllRescuesRead() {
        synchronized (LOCK) {
            List<VaultEntry> entries = loadIndexLocked();
            boolean changed = false;
            for (VaultEntry e : entries) {
                if (e.unread) {
                    e.unread = false;
                    changed = true;
                }
            }
            if (changed) {
                saveIndexLocked(entries);
            }
            VaultConfig.setHasUnreadRescue(false);
        }
    }

    public static byte[] sealPasswordExport(VaultPayloadV1 payload, long userId, char[] password)
            throws VaultEnvelope.VaultCryptoException {
        long nowSec = System.currentTimeMillis() / 1000L;
        byte[] plaintext = VaultJson.encodeUtf8(payload);
        return VaultEnvelope.encryptWithPassword(
                plaintext,
                userId,
                nowSec,
                VaultEnvelope.FLAG_EXPORT_BUNDLE,
                password
        );
    }

    public static void writeExportToStream(byte[] sealedBytes, OutputStream os) throws IOException {
        os.write(sealedBytes);
        os.flush();
    }

    public static byte[] readBoundedStream(InputStream is) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        long total = 0;
        int read;
        while ((read = is.read(buf)) != -1) {
            total += read;
            if (total > MAX_CONTAINER_FILE_BYTES) {
                throw new IOException("Vault file exceeds 64 MB limit");
            }
            baos.write(buf, 0, read);
        }
        return baos.toByteArray();
    }

    public static byte[] readEntryBytes(VaultEntry entry) throws IOException {
        File file = entry.resolveFile();
        if (!file.isFile()) {
            throw new IOException("Vault file missing");
        }
        if (file.length() > MAX_CONTAINER_FILE_BYTES) {
            throw new IOException("Vault file exceeds 64 MB limit");
        }
        try (FileInputStream fis = new FileInputStream(file)) {
            return readBoundedStream(fis);
        }
    }

    public static VaultEntry saveImportedArchive(byte[] containerBytes, VaultEnvelope.VaultHeader header, VaultPayloadV1 unlockedPreview, boolean rewrapWithKeystore)
            throws VaultEnvelope.VaultCryptoException, IOException {
        byte[] bytesToStore = containerBytes;
        int mode = header.protectionMode;
        if (rewrapWithKeystore && KeystoreEnvelopeProvider.isDeviceSecure()) {
            byte[] plaintext = VaultJson.encodeUtf8(unlockedPreview);
            bytesToStore = VaultEnvelope.encryptWithKeyWrapper(
                    plaintext,
                    unlockedPreview.account != null ? unlockedPreview.account.userId : 0L,
                    header.createdAtSec,
                    (byte) 0,
                    KeystoreEnvelopeProvider.getInstance()
            );
            mode = VaultEnvelope.MODE_KEYSTORE_RSA_OAEP;
        }
        String fileName = "import_" + UUID.randomUUID().toString().replace("-", "") + ".ngvault";
        String relPath = IMPORTED_DIR_NAME + "/" + fileName;
        File target = new File(getRootDir(), relPath);
        synchronized (LOCK) {
            getImportedDir();
            writeBytesAtomically(target, bytesToStore);
            List<VaultEntry> entries = loadIndexLocked();
            VaultEntry entry = new VaultEntry();
            entry.id = "import_" + UUID.randomUUID().toString().replace("-", "");
            entry.category = CATEGORY_IMPORTED;
            entry.accountHash = "";
            entry.relativePath = relPath;
            entry.createdAtSec = header.createdAtSec;
            entry.protectionMode = mode;
            entry.messageCount = unlockedPreview.messages != null ? unlockedPreview.messages.size() : 0;
            entry.contactCount = unlockedPreview.contacts != null ? unlockedPreview.contacts.size() : 0;
            entry.fileSizeBytes = bytesToStore.length;
            entry.unread = false;
            entries.add(entry);
            saveIndexLocked(entries);
            return entry;
        }
    }

    public static void deleteEntry(VaultEntry target) {
        if (target == null) return;
        synchronized (LOCK) {
            deleteQuietly(target.resolveFile());
            List<VaultEntry> entries = loadIndexLocked();
            entries.removeIf(e -> target.id.equals(e.id));
            saveIndexLocked(entries);
            recalcUnreadFlagLocked(entries);
        }
    }

    public static void wipeAccount(long userId) {
        String hash = VaultConfig.computeAccountHash(userId);
        synchronized (LOCK) {
            deleteRecursive(new File(new File(getRootDir(), ACCOUNTS_DIR_NAME), hash));
            List<VaultEntry> entries = loadIndexLocked();
            entries.removeIf(e -> hash.equals(e.accountHash));
            saveIndexLocked(entries);
            recalcUnreadFlagLocked(entries);
        }
        VaultConfig.clearUserState(userId);
    }

    public static void wipeAllAutoVaults() {
        synchronized (LOCK) {
            deleteRecursive(new File(getRootDir(), ACCOUNTS_DIR_NAME));
            List<VaultEntry> entries = loadIndexLocked();
            entries.removeIf(e -> !CATEGORY_IMPORTED.equals(e.category));
            saveIndexLocked(entries);
            recalcUnreadFlagLocked(entries);
        }
        KeystoreEnvelopeProvider.getInstance().deleteKey();
        VaultConfig.clearAllAutoState();
    }

    public static VaultPayloadV1 tryLoadActivePayloadWithKeystore(long userId) {
        VaultEntry entry = findActiveSyncEntry(userId);
        if (entry == null || !entry.isKeystoreMode()) {
            return null;
        }
        try {
            byte[] raw = readEntryBytes(entry);
            byte[] plain = VaultEnvelope.decryptWithKeyWrapper(raw, KeystoreEnvelopeProvider.getInstance());
            return VaultJson.decodeUtf8(plain);
        } catch (Exception ignore) {
            // Private key likely locked while in background; caller can still save rescue snapshot standalone.
            return null;
        }
    }

    private static void recalcUnreadFlagLocked(List<VaultEntry> entries) {
        boolean anyUnread = false;
        for (VaultEntry e : entries) {
            if (e.unread) {
                anyUnread = true;
                break;
            }
        }
        VaultConfig.setHasUnreadRescue(anyUnread);
    }

    private static List<VaultEntry> loadIndexLocked() {
        File index = getIndexFile();
        if (!index.isFile()) {
            return new ArrayList<>();
        }
        try (FileInputStream fis = new FileInputStream(index)) {
            byte[] bytes = readBoundedStream(fis);
            JSONArray arr = new JSONArray(new String(bytes, StandardCharsets.UTF_8));
            List<VaultEntry> list = new ArrayList<>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                VaultEntry e = new VaultEntry();
                e.id = o.optString("id", "");
                e.category = o.optString("category", CATEGORY_SYNC);
                e.accountHash = o.optString("accountHash", "");
                e.relativePath = o.optString("relativePath", "");
                e.createdAtSec = o.optLong("createdAtSec", 0L);
                e.protectionMode = o.optInt("protectionMode", VaultEnvelope.MODE_KEYSTORE_RSA_OAEP);
                e.messageCount = o.optInt("messageCount", 0);
                e.contactCount = o.optInt("contactCount", 0);
                e.fileSizeBytes = o.optLong("fileSizeBytes", 0L);
                e.unread = o.optBoolean("unread", false);
                if (!e.id.isEmpty() && !e.relativePath.isEmpty()) {
                    list.add(e);
                }
            }
            return list;
        } catch (Exception e) {
            FileLog.e("VaultRepository loadIndex failed", e);
            return new ArrayList<>();
        }
    }

    private static void saveIndexLocked(List<VaultEntry> entries) {
        try {
            JSONArray arr = new JSONArray();
            for (VaultEntry e : entries) {
                JSONObject o = new JSONObject();
                o.put("id", e.id);
                o.put("category", e.category);
                o.put("accountHash", e.accountHash);
                o.put("relativePath", e.relativePath);
                o.put("createdAtSec", e.createdAtSec);
                o.put("protectionMode", e.protectionMode);
                o.put("messageCount", e.messageCount);
                o.put("contactCount", e.contactCount);
                o.put("fileSizeBytes", e.fileSizeBytes);
                o.put("unread", e.unread);
                arr.put(o);
            }
            byte[] bytes = arr.toString().getBytes(StandardCharsets.UTF_8);
            writeBytesAtomically(getIndexFile(), bytes);
        } catch (Exception e) {
            FileLog.e("VaultRepository saveIndex failed", e);
        }
    }

    private static void writeBytesAtomically(File target, byte[] data) throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        File tmp = new File(parent, target.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp, false)) {
            fos.write(data);
            fos.flush();
            fos.getFD().sync();
        } catch (IOException e) {
            deleteQuietly(tmp);
            throw e;
        }
        if (!tmp.renameTo(target)) {
            if (target.exists() && !target.delete()) {
                deleteQuietly(tmp);
                throw new IOException("Failed to replace existing file: " + target.getName());
            }
            if (!tmp.renameTo(target)) {
                deleteQuietly(tmp);
                throw new IOException("Failed to rename temp vault file");
            }
        }
    }

    private static void deleteQuietly(File f) {
        if (f != null && f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) {
                    deleteRecursive(c);
                }
            }
        }
        deleteQuietly(f);
    }

    public static List<VaultEntry> emptyList() {
        return Collections.emptyList();
    }
}
