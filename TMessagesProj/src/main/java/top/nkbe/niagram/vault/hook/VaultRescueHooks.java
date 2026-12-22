package top.nkbe.niagram.vault.hook;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.util.concurrent.atomic.AtomicBoolean;

import top.nkbe.niagram.vault.config.VaultConfig;
import top.nkbe.niagram.vault.extract.LocalCacheExtractor;
import top.nkbe.niagram.vault.extract.VaultMessageMapper;
import top.nkbe.niagram.vault.model.VaultPayloadV1;
import top.nkbe.niagram.vault.storage.VaultRepository;

/**
 * Minimal static hooks invoked from Telegram's forced-logout and panic-passcode paths.
 * Strictly NO-OP unless the user explicitly enabled Niagram Vault for the affected account.
 */
public final class VaultRescueHooks {

    private static final AtomicBoolean[] IN_FLIGHT = new AtomicBoolean[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < IN_FLIGHT.length; i++) {
            IN_FLIGHT[i] = new AtomicBoolean(false);
        }
    }

    private VaultRescueHooks() {
    }

    /**
     * MUST be called BEFORE UserConfig.clearConfig() and MessagesController.performLogout(0/2).
     * Runs in &lt; 1ms on the UI thread by queueing extraction onto MessagesStorage's FIFO queue
     * ahead of cleanupInternal(true).
     */
    public static void captureBeforeForcedLogout(final int account, final String triggerReason) {
        try {
            if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) {
                return;
            }
            AccountInstance instance = AccountInstance.getInstance(account);
            UserConfig userConfig = instance.getUserConfig();
            final long selfUserId = userConfig.getClientUserId();
            if (selfUserId == 0 || !VaultConfig.isEnabledForUser(selfUserId)) {
                return;
            }
            if (!IN_FLIGHT[account].compareAndSet(false, true)) {
                return;
            }

            final TLRPC.User selfUser = userConfig.getCurrentUser();
            final VaultPayloadV1.AccountSummary summary =
                    VaultMessageMapper.mapAccount(selfUser, selfUserId, triggerReason, true);
            final MessagesStorage storage = instance.getMessagesStorage();
            storage.getStorageQueue().postRunnable(() -> {
                try {
                    VaultPayloadV1 extracted = LocalCacheExtractor.extractOnStorageThread(storage, summary);
                    if (!extracted.messages.isEmpty() || !extracted.contacts.isEmpty()) {
                        VaultRepository.saveRescueSnapshot(selfUserId, extracted);
                    }
                } catch (Throwable t) {
                    FileLog.e("VaultRescueHooks rescue snapshot failed", t);
                } finally {
                    IN_FLIGHT[account].set(false);
                }
            });
        } catch (Throwable t) {
            FileLog.e("VaultRescueHooks captureBeforeForcedLogout error", t);
        }
    }

    /**
     * Invoked when Niagram's Panic Passcode triggers. Never creates a rescue snapshot.
     * Optionally wipes all local automatic vaults if the user enabled wipe-on-panic.
     */
    public static void onPanicPasscodeTriggered() {
        try {
            if (VaultConfig.isWipeOnPanic()) {
                VaultRepository.wipeAllAutoVaults();
            }
        } catch (Throwable t) {
            FileLog.e("VaultRescueHooks panic wipe failed", t);
        }
    }
}
