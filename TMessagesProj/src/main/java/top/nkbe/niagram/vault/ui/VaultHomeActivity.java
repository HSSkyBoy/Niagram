package top.nkbe.niagram.vault.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;

import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import top.nkbe.niagram.vault.config.VaultConfig;
import top.nkbe.niagram.vault.crypto.KeystoreEnvelopeProvider;
import top.nkbe.niagram.vault.crypto.VaultEnvelope;
import top.nkbe.niagram.vault.model.VaultPayloadV1;
import top.nkbe.niagram.vault.storage.VaultRepository;
import top.nkbe.niagram.vault.sync.SavedMessagesSyncEngine;

/**
 * Main management screen for Niagram Vault.
 * Works identically both logged out (from LoginActivity) and logged in (from Niagram Settings).
 */
public class VaultHomeActivity extends BaseFragment implements SavedMessagesSyncEngine.Listener {

    private static final int REQ_IMPORT_VAULT = 9101;
    private static final int REQ_EXPORT_VAULT = 9102;

    private LinearLayout contentLayout;
    private TextCheckCell enableCell;
    private TextCell syncActionCell;
    private TextCheckCell panicWipeCell;
    private LinearLayout entriesContainer;
    private byte[] pendingExportBytes;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(getString(R.string.VaultTitle));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        ScrollView scrollView = new ScrollView(context);
        scrollView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        contentLayout = new LinearLayout(context);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(contentLayout, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        buildUi(context);
        fragmentView = scrollView;
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        SavedMessagesSyncEngine.getInstance().addListener(this);
        refreshAll();
    }

    @Override
    public void onPause() {
        super.onPause();
        SavedMessagesSyncEngine.getInstance().removeListener(this);
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        SavedMessagesSyncEngine.getInstance().removeListener(this);
        clearPendingExport();
    }

    @Override
    public void onStatusChanged(SavedMessagesSyncEngine.Status status) {
        AndroidUtilities.runOnUIThread(() -> {
            updateSyncRow(status);
            if (status.state == SavedMessagesSyncEngine.State.DONE
                    || status.state == SavedMessagesSyncEngine.State.PAUSED_USER
                    || status.state == SavedMessagesSyncEngine.State.PAUSED_FLOOD
                    || status.state == SavedMessagesSyncEngine.State.ERROR) {
                refreshEntries();
            }
        });
    }

    private boolean isLoggedIn() {
        return UserConfig.getInstance(currentAccount).isClientActivated();
    }

    private long getCurrentUserId() {
        return UserConfig.getInstance(currentAccount).getClientUserId();
    }

    private void buildUi(Context context) {
        contentLayout.removeAllViews();

        if (isLoggedIn()) {
            HeaderCell backupHeader = new HeaderCell(context);
            backupHeader.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            backupHeader.setText(getString(R.string.VaultBackupSection));
            contentLayout.addView(backupHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            enableCell = new TextCheckCell(context);
            enableCell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            enableCell.setOnClickListener(v -> onToggleEnable());
            contentLayout.addView(enableCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            syncActionCell = new TextCell(context);
            syncActionCell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            syncActionCell.setOnClickListener(v -> onSyncActionClick());
            contentLayout.addView(syncActionCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            panicWipeCell = new TextCheckCell(context);
            panicWipeCell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            panicWipeCell.setOnClickListener(v -> {
                boolean next = !VaultConfig.isWipeOnPanic();
                VaultConfig.setWipeOnPanic(next);
                panicWipeCell.setChecked(next);
            });
            contentLayout.addView(panicWipeCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            TextInfoPrivacyCell infoCell = new TextInfoPrivacyCell(context);
            infoCell.setText(getString(R.string.VaultBackupInfo));
            contentLayout.addView(infoCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        } else {
            TextInfoPrivacyCell offlineBanner = new TextInfoPrivacyCell(context);
            offlineBanner.setText(getString(R.string.VaultOfflineModeInfo));
            contentLayout.addView(offlineBanner, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        // Actions
        HeaderCell actionsHeader = new HeaderCell(context);
        actionsHeader.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        actionsHeader.setText(getString(R.string.VaultActionsSection));
        contentLayout.addView(actionsHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextCell importCell = new TextCell(context);
        importCell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        importCell.setTextAndIcon(getString(R.string.VaultImportAction), R.drawable.import_solar, isLoggedIn());
        importCell.setOnClickListener(v -> launchImportPicker());
        contentLayout.addView(importCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        if (isLoggedIn()) {
            TextCell exportActiveCell = new TextCell(context);
            exportActiveCell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            exportActiveCell.setTextAndIcon(getString(R.string.VaultExportActiveAction), R.drawable.export_solar, false);
            exportActiveCell.setOnClickListener(v -> {
                VaultRepository.VaultEntry active = VaultRepository.findActiveSyncEntry(getCurrentUserId());
                if (active == null) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.VaultNoActiveBackup)).show();
                    return;
                }
                startExportForEntry(active);
            });
            contentLayout.addView(exportActiveCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        contentLayout.addView(new ShadowSectionCell(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        HeaderCell listHeader = new HeaderCell(context);
        listHeader.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        listHeader.setText(getString(R.string.VaultSavedArchivesSection));
        contentLayout.addView(listHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        entriesContainer = new LinearLayout(context);
        entriesContainer.setOrientation(LinearLayout.VERTICAL);
        entriesContainer.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        contentLayout.addView(entriesContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextInfoPrivacyCell securityNote = new TextInfoPrivacyCell(context);
        securityNote.setText(getString(R.string.VaultSecurityFootnote));
        contentLayout.addView(securityNote, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void refreshAll() {
        if (isLoggedIn()) {
            long uid = getCurrentUserId();
            boolean enabled = VaultConfig.isEnabledForUser(uid);
            if (enableCell != null) {
                enableCell.setTextAndValueAndCheck(
                        getString(R.string.VaultEnableTitle),
                        getString(R.string.VaultEnableSubtitle),
                        enabled,
                        true,
                        true
                );
            }
            if (panicWipeCell != null) {
                panicWipeCell.setTextAndValueAndCheck(
                        getString(R.string.VaultWipeOnPanicTitle),
                        getString(R.string.VaultWipeOnPanicSubtitle),
                        VaultConfig.isWipeOnPanic(),
                        true,
                        false
                );
            }
            updateSyncRow(SavedMessagesSyncEngine.getInstance().getStatus());
        }
        refreshEntries();
    }

    private void updateSyncRow(SavedMessagesSyncEngine.Status status) {
        if (syncActionCell == null || !isLoggedIn()) return;
        long uid = getCurrentUserId();
        boolean enabled = VaultConfig.isEnabledForUser(uid);
        syncActionCell.setVisibility(enabled ? View.VISIBLE : View.GONE);
        if (!enabled) return;

        String label;
        String value;
        boolean running = SavedMessagesSyncEngine.getInstance().isRunning();
        if (running) {
            label = getString(R.string.VaultSyncPause);
            switch (status.state) {
                case BASELINE:
                    value = getString(R.string.VaultStatusBaseline);
                    break;
                case SYNCING_META:
                    value = getString(R.string.VaultStatusMeta);
                    break;
                case SYNCING_DELTA:
                case SYNCING_HISTORY:
                    value = LocaleController.formatString(R.string.VaultStatusSyncing, status.messageCount, status.contactCount);
                    if (status.floodWaitSec > 0) {
                        value += " · " + status.floodWaitSec + "s";
                    }
                    break;
                case SAVING:
                    value = getString(R.string.VaultStatusSaving);
                    break;
                default:
                    value = "";
                    break;
            }
        } else if (status.state == SavedMessagesSyncEngine.State.PAUSED_FLOOD) {
            label = getString(R.string.VaultSyncResume);
            value = LocaleController.formatString(R.string.VaultStatusFloodPaused, status.floodWaitSec);
        } else if (status.state == SavedMessagesSyncEngine.State.ERROR) {
            label = getString(R.string.VaultSyncResume);
            value = getString(R.string.VaultStatusError);
        } else {
            label = VaultConfig.isHistoryEndReached(uid)
                    ? getString(R.string.VaultSyncNow)
                    : getString(R.string.VaultSyncResume);
            long last = VaultConfig.getLastSyncAtSec(uid);
            value = last > 0 ? LocaleController.formatDateTime(last, true) : getString(R.string.VaultStatusNeverSynced);
        }
        syncActionCell.setTextAndValueAndIcon(label, value, R.drawable.cloud_sync, true);
    }

    private void refreshEntries() {
        if (entriesContainer == null || getContext() == null) return;
        Context context = getContext();
        entriesContainer.removeAllViews();

        List<VaultRepository.VaultEntry> entries = VaultRepository.listEntries();
        if (entries.isEmpty()) {
            TextView empty = new TextView(context);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            empty.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            empty.setPadding(dp(20), dp(18), dp(20), dp(18));
            empty.setText(getString(R.string.VaultNoArchives));
            entriesContainer.addView(empty, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            return;
        }

        for (int i = 0; i < entries.size(); i++) {
            VaultRepository.VaultEntry entry = entries.get(i);
            boolean hasDivider = i < entries.size() - 1;
            TextCell cell = new TextCell(context);
            String title = buildEntryTitle(entry);
            String subtitle = buildEntrySubtitle(entry);
            int iconRes = VaultRepository.CATEGORY_RESCUE.equals(entry.category)
                    ? R.drawable.msg_info_solar
                    : (VaultRepository.CATEGORY_IMPORTED.equals(entry.category)
                    ? R.drawable.import_solar
                    : R.drawable.msg_secret_solar);
            cell.setTextAndValueAndIcon(title, subtitle, iconRes, hasDivider);
            cell.setOnClickListener(v -> openEntry(entry));
            cell.setOnLongClickListener(v -> {
                showEntryActions(entry);
                return true;
            });
            entriesContainer.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
    }

    private String buildEntryTitle(VaultRepository.VaultEntry e) {
        String prefix;
        if (VaultRepository.CATEGORY_RESCUE.equals(e.category)) {
            prefix = getString(R.string.VaultCategoryRescue);
        } else if (VaultRepository.CATEGORY_IMPORTED.equals(e.category)) {
            prefix = getString(R.string.VaultCategoryImported);
        } else {
            prefix = getString(R.string.VaultCategorySync);
        }
        String date = LocaleController.formatDateTime(e.createdAtSec, true);
        return (e.unread ? "● " : "") + prefix + " · " + date;
    }

    private String buildEntrySubtitle(VaultRepository.VaultEntry e) {
        String mode = e.isKeystoreMode()
                ? getString(R.string.VaultModeBiometric)
                : getString(R.string.VaultModePassword);
        return e.messageCount + " / " + e.contactCount + " · " + AndroidUtilities.formatFileSize(e.fileSizeBytes) + " · " + mode;
    }

    private void onToggleEnable() {
        Activity activity = getParentActivity();
        if (activity == null || !isLoggedIn()) return;
        long uid = getCurrentUserId();
        boolean currentlyEnabled = VaultConfig.isEnabledForUser(uid);
        if (!currentlyEnabled) {
            if (!KeystoreEnvelopeProvider.isDeviceSecure()) {
                new AlertDialog.Builder(activity)
                        .setTitle(getString(R.string.VaultTitle))
                        .setMessage(getString(R.string.VaultDeviceLockRequired))
                        .setPositiveButton(getString(R.string.OK), null)
                        .show();
                return;
            }
            new AlertDialog.Builder(activity)
                    .setTitle(getString(R.string.VaultEnableConfirmTitle))
                    .setMessage(getString(R.string.VaultEnableConfirmMessage))
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .setPositiveButton(getString(R.string.VaultEnableConfirmAction), (d, w) -> {
                        try {
                            KeystoreEnvelopeProvider.getInstance().ensureKeyExists();
                        } catch (VaultEnvelope.VaultCryptoException e) {
                            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, e.getMessage()).show();
                            return;
                        }
                        VaultConfig.setEnabledForUser(uid, true);
                        refreshAll();
                        SavedMessagesSyncEngine.getInstance().startOrResume(currentAccount, null);
                    })
                    .show();
        } else {
            new AlertDialog.Builder(activity)
                    .setTitle(getString(R.string.VaultDisableConfirmTitle))
                    .setMessage(getString(R.string.VaultDisableConfirmMessage))
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .setNeutralButton(getString(R.string.VaultDisableKeepFiles), (d, w) -> {
                        SavedMessagesSyncEngine.getInstance().pause();
                        VaultConfig.setEnabledForUser(uid, false);
                        refreshAll();
                    })
                    .setPositiveButton(getString(R.string.VaultDisableDeleteFiles), (d, w) -> {
                        SavedMessagesSyncEngine.getInstance().pause();
                        VaultRepository.wipeAccount(uid);
                        refreshAll();
                    })
                    .show();
        }
    }

    private void onSyncActionClick() {
        if (!isLoggedIn()) return;
        SavedMessagesSyncEngine engine = SavedMessagesSyncEngine.getInstance();
        if (engine.isRunning()) {
            engine.pause();
            return;
        }
        long uid = getCurrentUserId();
        VaultRepository.VaultEntry active = VaultRepository.findActiveSyncEntry(uid);
        if (active != null && active.isKeystoreMode()) {
            // Unlock once first so background sync merges safely without clobbering prior history.
            VaultUnlockController.unlockEntry(this, active, payload -> engine.startOrResume(currentAccount, payload));
        } else {
            engine.startOrResume(currentAccount, null);
        }
    }

    private void openEntry(VaultRepository.VaultEntry entry) {
        VaultUnlockController.unlockEntry(this, entry, payload -> {
            if (entry.unread) {
                VaultRepository.markAllRescuesRead();
                refreshEntries();
            }
            VaultSessionHolder.setActive(payload, buildEntryTitle(entry), true);
            presentFragment(new VaultViewerActivity());
        });
    }

    private void showEntryActions(VaultRepository.VaultEntry entry) {
        Activity activity = getParentActivity();
        if (activity == null) return;
        CharSequence[] items = new CharSequence[]{
                getString(R.string.VaultUnlockAction),
                getString(R.string.VaultExportAction),
                getString(R.string.Delete)
        };
        new AlertDialog.Builder(activity)
                .setTitle(buildEntryTitle(entry))
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        openEntry(entry);
                    } else if (which == 1) {
                        startExportForEntry(entry);
                    } else if (which == 2) {
                        new AlertDialog.Builder(activity)
                                .setTitle(getString(R.string.Delete))
                                .setMessage(getString(R.string.VaultDeleteEntryConfirm))
                                .setNegativeButton(getString(R.string.Cancel), null)
                                .setPositiveButton(getString(R.string.Delete), (d2, w2) -> {
                                    VaultRepository.deleteEntry(entry);
                                    refreshEntries();
                                })
                                .show();
                    }
                })
                .show();
    }

    private void startExportForEntry(VaultRepository.VaultEntry entry) {
        Activity activity = getParentActivity();
        if (activity == null) return;
        VaultUnlockController.unlockEntry(this, entry, payload ->
                VaultUnlockController.promptNewExportPassword(activity, password -> {
                    AlertDialog progress = new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER);
                    progress.setCancelable(false);
                    progress.show();
                    Utilities.globalQueue.postRunnable(() -> {
                        byte[] sealed = null;
                        String err = null;
                        try {
                            long uid = payload.account != null ? payload.account.userId : 0L;
                            sealed = VaultRepository.sealPasswordExport(payload, uid, password);
                        } catch (Throwable t) {
                            FileLog.e("VaultHomeActivity export seal failed", t);
                            err = t.getMessage();
                        } finally {
                            Arrays.fill(password, '\0');
                        }
                        final byte[] fSealed = sealed;
                        final String fErr = err;
                        AndroidUtilities.runOnUIThread(() -> {
                            try {
                                progress.dismiss();
                            } catch (Throwable ignore) {
                            }
                            if (fSealed == null) {
                                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, TextUtils.isEmpty(fErr) ? getString(R.string.VaultExportFailed) : fErr).show();
                                return;
                            }
                            pendingExportBytes = fSealed;
                            launchExportCreator();
                        });
                    });
                })
        );
    }

    private void launchExportCreator() {
        String dateStamp = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE, "niagram-vault-" + dateStamp + ".ngvault");
        try {
            startActivityForResult(intent, REQ_EXPORT_VAULT);
        } catch (ActivityNotFoundException e) {
            clearPendingExport();
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.VaultExportFailed)).show();
        }
    }

    private void launchImportPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQ_IMPORT_VAULT);
        } catch (ActivityNotFoundException e) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("*/*");
            try {
                startActivityForResult(fallback, REQ_IMPORT_VAULT);
            } catch (ActivityNotFoundException ignored) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.VaultErrorInvalidFile)).show();
            }
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            if (requestCode == REQ_EXPORT_VAULT) {
                clearPendingExport();
            }
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT_VAULT) {
            handleExportUri(uri);
        } else if (requestCode == REQ_IMPORT_VAULT) {
            handleImportUri(uri);
        }
    }

    private void handleExportUri(Uri uri) {
        byte[] bytes = pendingExportBytes;
        pendingExportBytes = null;
        if (bytes == null) return;
        Utilities.globalQueue.postRunnable(() -> {
            boolean ok = false;
            try (OutputStream os = ApplicationLoader.applicationContext.getContentResolver().openOutputStream(uri)) {
                if (os != null) {
                    VaultRepository.writeExportToStream(bytes, os);
                    ok = true;
                }
            } catch (Throwable t) {
                FileLog.e("VaultHomeActivity export write failed", t);
            } finally {
                Arrays.fill(bytes, (byte) 0);
            }
            final boolean fOk = ok;
            AndroidUtilities.runOnUIThread(() -> {
                if (fOk) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.import_check, getString(R.string.VaultExportSuccess)).show();
                } else {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.VaultExportFailed)).show();
                }
            });
        });
    }

    private void handleImportUri(Uri uri) {
        Activity activity = getParentActivity();
        if (activity == null) return;
        AlertDialog progress = new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER);
        progress.setCancelable(false);
        progress.show();
        Utilities.globalQueue.postRunnable(() -> {
            byte[] raw = null;
            VaultEnvelope.VaultHeader header = null;
            String err = null;
            try (InputStream is = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri)) {
                if (is == null) {
                    throw new java.io.IOException("Cannot open selected file");
                }
                raw = VaultRepository.readBoundedStream(is);
                header = VaultEnvelope.inspectHeader(raw);
            } catch (VaultEnvelope.VaultCryptoException e) {
                err = e.code == VaultEnvelope.ErrorCode.UNSUPPORTED_VERSION
                        ? getString(R.string.VaultErrorUnsupportedVersion)
                        : getString(R.string.VaultErrorInvalidFile);
            } catch (Throwable t) {
                FileLog.e("VaultHomeActivity import read failed", t);
                err = getString(R.string.VaultErrorInvalidFile);
            }
            final byte[] fRaw = raw;
            final VaultEnvelope.VaultHeader fHeader = header;
            final String fErr = err;
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    progress.dismiss();
                } catch (Throwable ignore) {
                }
                if (fHeader == null || fRaw == null) {
                    new AlertDialog.Builder(activity)
                            .setTitle(getString(R.string.VaultTitle))
                            .setMessage(fErr != null ? fErr : getString(R.string.VaultErrorInvalidFile))
                            .setPositiveButton(getString(R.string.OK), null)
                            .show();
                    return;
                }
                String summary = LocaleController.formatDateTime(fHeader.createdAtSec, true)
                        + " · " + AndroidUtilities.formatFileSize(fRaw.length)
                        + "\n" + getString(R.string.VaultImportIsolationNote);
                VaultUnlockController.unlockImportedBytes(activity, fRaw, fHeader, summary, (payload, saveToLibrary, bindBiometric) -> {
                    if (saveToLibrary) {
                        Utilities.globalQueue.postRunnable(() -> {
                            try {
                                VaultRepository.saveImportedArchive(fRaw, fHeader, payload, bindBiometric);
                            } catch (Throwable t) {
                                FileLog.e("VaultHomeActivity saveImportedArchive failed", t);
                            }
                            AndroidUtilities.runOnUIThread(this::refreshEntries);
                        });
                    }
                    VaultSessionHolder.setActive(payload, getString(R.string.VaultCategoryImported) + " · " + LocaleController.formatDateTime(fHeader.createdAtSec, true), true);
                    presentFragment(new VaultViewerActivity());
                });
            });
        });
    }

    private void clearPendingExport() {
        if (pendingExportBytes != null) {
            Arrays.fill(pendingExportBytes, (byte) 0);
            pendingExportBytes = null;
        }
    }
}
