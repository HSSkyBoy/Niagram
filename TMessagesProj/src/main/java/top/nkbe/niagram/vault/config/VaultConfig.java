package top.nkbe.niagram.vault.config;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Dedicated SharedPreferences store for Niagram Vault configuration and per-account cursors.
 * Kept separate from UserConfig so forced logout / clearConfig() never wipes vault settings.
 * All features default to OFF until explicitly enabled by the user.
 */
public final class VaultConfig {

    private static final String PREF_NAME = "niagram_vault_meta";
    private static final String KEY_DEVICE_SALT_HEX = "device_salt_hex";
    private static final String KEY_ENABLED_PREFIX = "enabled_";
    private static final String KEY_WIPE_ON_PANIC = "wipe_on_panic";
    private static final String KEY_HAS_UNREAD_RESCUE = "has_unread_rescue";
    private static final String KEY_LAST_SYNCED_MID_PREFIX = "last_mid_";
    private static final String KEY_OLDEST_SYNCED_MID_PREFIX = "oldest_mid_";
    private static final String KEY_HISTORY_END_PREFIX = "history_end_";
    private static final String KEY_LAST_SYNC_AT_PREFIX = "last_sync_at_";
    private static final String KEY_ENABLED_ACCOUNTS = "enabled_accounts";

    private VaultConfig() {
    }

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized byte[] getOrCreateDeviceSalt() {
        SharedPreferences prefs = getPrefs();
        String hex = prefs.getString(KEY_DEVICE_SALT_HEX, null);
        if (hex != null && hex.length() == 64) {
            return fromHex(hex);
        }
        byte[] salt = new byte[32];
        new SecureRandom().nextBytes(salt);
        prefs.edit().putString(KEY_DEVICE_SALT_HEX, toHex(salt)).apply();
        return salt;
    }

    public static String computeAccountHash(long userId) {
        try {
            byte[] salt = getOrCreateDeviceSalt();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt);
            ByteBuffer bb = ByteBuffer.allocate(8);
            bb.putLong(userId);
            md.update(bb.array());
            byte[] digest = md.digest();
            return toHex(Arrays.copyOf(digest, 16));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static boolean isEnabledForUser(long userId) {
        if (userId == 0) return false;
        return getPrefs().getBoolean(KEY_ENABLED_PREFIX + userId, false);
    }

    public static void setEnabledForUser(long userId, boolean enabled) {
        if (userId == 0) return;
        SharedPreferences prefs = getPrefs();
        Set<String> set = new HashSet<>(prefs.getStringSet(KEY_ENABLED_ACCOUNTS, new HashSet<>()));
        if (enabled) {
            set.add(String.valueOf(userId));
        } else {
            set.remove(String.valueOf(userId));
        }
        prefs.edit()
                .putBoolean(KEY_ENABLED_PREFIX + userId, enabled)
                .putStringSet(KEY_ENABLED_ACCOUNTS, set)
                .apply();
    }

    public static boolean isAnyAccountEnabled() {
        Set<String> set = getPrefs().getStringSet(KEY_ENABLED_ACCOUNTS, null);
        return set != null && !set.isEmpty();
    }

    public static boolean isWipeOnPanic() {
        return getPrefs().getBoolean(KEY_WIPE_ON_PANIC, false);
    }

    public static void setWipeOnPanic(boolean wipe) {
        getPrefs().edit().putBoolean(KEY_WIPE_ON_PANIC, wipe).apply();
    }

    public static boolean hasUnreadRescue() {
        return getPrefs().getBoolean(KEY_HAS_UNREAD_RESCUE, false);
    }

    public static void setHasUnreadRescue(boolean unread) {
        getPrefs().edit().putBoolean(KEY_HAS_UNREAD_RESCUE, unread).apply();
    }

    public static int getLastSyncedMid(long userId) {
        return getPrefs().getInt(KEY_LAST_SYNCED_MID_PREFIX + userId, 0);
    }

    public static int getOldestSyncedMid(long userId) {
        return getPrefs().getInt(KEY_OLDEST_SYNCED_MID_PREFIX + userId, 0);
    }

    public static boolean isHistoryEndReached(long userId) {
        return getPrefs().getBoolean(KEY_HISTORY_END_PREFIX + userId, false);
    }

    public static long getLastSyncAtSec(long userId) {
        return getPrefs().getLong(KEY_LAST_SYNC_AT_PREFIX + userId, 0L);
    }

    public static void updateCursor(long userId, int lastSyncedMid, int oldestSyncedMid, boolean historyEndReached, long lastSyncAtSec) {
        if (userId == 0) return;
        getPrefs().edit()
                .putInt(KEY_LAST_SYNCED_MID_PREFIX + userId, lastSyncedMid)
                .putInt(KEY_OLDEST_SYNCED_MID_PREFIX + userId, oldestSyncedMid)
                .putBoolean(KEY_HISTORY_END_PREFIX + userId, historyEndReached)
                .putLong(KEY_LAST_SYNC_AT_PREFIX + userId, lastSyncAtSec)
                .apply();
    }

    public static void clearUserState(long userId) {
        if (userId == 0) return;
        SharedPreferences prefs = getPrefs();
        Set<String> set = new HashSet<>(prefs.getStringSet(KEY_ENABLED_ACCOUNTS, new HashSet<>()));
        set.remove(String.valueOf(userId));
        prefs.edit()
                .remove(KEY_ENABLED_PREFIX + userId)
                .remove(KEY_LAST_SYNCED_MID_PREFIX + userId)
                .remove(KEY_OLDEST_SYNCED_MID_PREFIX + userId)
                .remove(KEY_HISTORY_END_PREFIX + userId)
                .remove(KEY_LAST_SYNC_AT_PREFIX + userId)
                .putStringSet(KEY_ENABLED_ACCOUNTS, set)
                .apply();
    }

    public static void clearAllAutoState() {
        SharedPreferences prefs = getPrefs();
        boolean wipeOnPanic = prefs.getBoolean(KEY_WIPE_ON_PANIC, false);
        prefs.edit().clear().putBoolean(KEY_WIPE_ON_PANIC, wipeOnPanic).apply();
    }

    private static String toHex(byte[] data) {
        char[] hex = "0123456789abcdef".toCharArray();
        char[] out = new char[data.length * 2];
        for (int i = 0; i < data.length; i++) {
            int v = data[i] & 0xFF;
            out[i * 2] = hex[v >>> 4];
            out[i * 2 + 1] = hex[v & 0x0F];
        }
        return new String(out);
    }

    private static byte[] fromHex(String s) {
        int len = s.length();
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            out[i / 2] = (byte) ((Character.digit(s.charAt(i), 16) << 4)
                    + Character.digit(s.charAt(i + 1), 16));
        }
        return out;
    }
}
