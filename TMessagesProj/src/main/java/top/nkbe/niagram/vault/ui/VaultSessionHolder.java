package top.nkbe.niagram.vault.ui;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.PersistableBundle;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;

import top.nkbe.niagram.vault.model.VaultPayloadV1;

/**
 * Holds unlocked vault payload strictly in memory (never placed into Android Bundles/Intents),
 * and provides sensitive clipboard copy with auto-clear after 45 seconds.
 */
public final class VaultSessionHolder {

    private static final long CLIPBOARD_CLEAR_DELAY_MS = 45_000L;

    private static volatile VaultPayloadV1 activePayload;
    private static volatile String activeTitle = "";
    private static volatile boolean activeReadOnly;
    private static volatile String lastCopiedSensitive = "";
    private static Runnable pendingClearRunnable;

    private VaultSessionHolder() {
    }

    public static void setActive(VaultPayloadV1 payload, String title, boolean readOnly) {
        activePayload = payload;
        activeTitle = title == null ? "" : title;
        activeReadOnly = readOnly;
    }

    public static VaultPayloadV1 getPayload() {
        return activePayload;
    }

    public static String getTitle() {
        return activeTitle;
    }

    public static boolean isReadOnly() {
        return activeReadOnly;
    }

    public static void clear() {
        activePayload = null;
        activeTitle = "";
        activeReadOnly = false;
    }

    public static boolean copySensitiveText(Context context, String label, String text) {
        if (context == null || TextUtils.isEmpty(text)) {
            return false;
        }
        try {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return false;
            ClipData clip = ClipData.newPlainText(label != null ? label : "Niagram Vault", text);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PersistableBundle extras = new PersistableBundle();
                extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
                clip.getDescription().setExtras(extras);
            }
            cm.setPrimaryClip(clip);
            lastCopiedSensitive = text;
            if (pendingClearRunnable != null) {
                AndroidUtilities.cancelRunOnUIThread(pendingClearRunnable);
            }
            pendingClearRunnable = () -> {
                try {
                    ClipboardManager mgr = (ClipboardManager) ApplicationLoader.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (mgr != null && mgr.hasPrimaryClip()) {
                        ClipData current = mgr.getPrimaryClip();
                        if (current != null && current.getItemCount() > 0) {
                            CharSequence itemText = current.getItemAt(0).getText();
                            if (itemText != null && itemText.toString().equals(lastCopiedSensitive)) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                    mgr.clearPrimaryClip();
                                } else {
                                    mgr.setPrimaryClip(ClipData.newPlainText("", ""));
                                }
                            }
                        }
                    }
                } catch (Throwable ignore) {
                } finally {
                    lastCopiedSensitive = "";
                }
            };
            AndroidUtilities.runOnUIThread(pendingClearRunnable, CLIPBOARD_CLEAR_DELAY_MS);
            return true;
        } catch (Throwable ignore) {
            return false;
        }
    }
}
