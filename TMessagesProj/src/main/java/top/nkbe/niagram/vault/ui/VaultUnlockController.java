package top.nkbe.niagram.vault.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.LaunchActivity;

import java.util.Arrays;

import top.nkbe.niagram.vault.core.VaultJson;
import top.nkbe.niagram.vault.core.VaultMerger;
import top.nkbe.niagram.vault.crypto.KeystoreEnvelopeProvider;
import top.nkbe.niagram.vault.crypto.VaultEnvelope;
import top.nkbe.niagram.vault.model.VaultPayloadV1;
import top.nkbe.niagram.vault.storage.VaultRepository;

/**
 * Handles biometric/device-credential authentication for local Keystore vaults
 * and password dialogs with brute-force cooldown for exported `.ngvault` files.
 */
public final class VaultUnlockController {

    private static int failedAttempts;
    private static long cooldownUntilElapsedMs;

    private VaultUnlockController() {
    }

    public interface UnlockCallback {
        void onUnlocked(VaultPayloadV1 payload);
    }

    public interface ImportUnlockCallback {
        void onUnlocked(VaultPayloadV1 payload, boolean saveToLibrary, boolean bindBiometric);
    }

    public interface NewPasswordCallback {
        void onPasswordChosen(char[] password);
    }

    public static void unlockEntry(BaseFragment fragment, VaultRepository.VaultEntry entry, UnlockCallback callback) {
        if (fragment == null || entry == null || callback == null) return;
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;

        if (entry.isKeystoreMode()) {
            authenticateDevice(activity, () -> {
                AlertDialog progress = new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER);
                progress.setCancelable(false);
                progress.show();
                Utilities.globalQueue.postRunnable(() -> {
                    VaultPayloadV1 decoded = null;
                    String error = null;
                    try {
                        byte[] raw = VaultRepository.readEntryBytes(entry);
                        byte[] plain = VaultEnvelope.decryptWithKeyWrapper(raw, KeystoreEnvelopeProvider.getInstance());
                        decoded = VaultJson.decodeUtf8(plain);
                    } catch (VaultEnvelope.VaultCryptoException e) {
                        error = mapCryptoError(e);
                    } catch (Throwable t) {
                        FileLog.e("VaultUnlockController keystore unlock failed", t);
                        error = t.getMessage() != null ? t.getMessage() : getString(R.string.VaultUnlockFailed);
                    }
                    final VaultPayloadV1 fDecoded = decoded;
                    final String fError = error;
                    AndroidUtilities.runOnUIThread(() -> {
                        dismissQuietly(progress);
                        if (fDecoded != null) {
                            callback.onUnlocked(fDecoded);
                        } else {
                            showError(activity, fError);
                        }
                    });
                });
            });
        } else if (entry.isPasswordMode()) {
            showPasswordInputDialog(activity, getString(R.string.VaultEnterPassword), getString(R.string.VaultPasswordUnlockInfo), false, false, (password, unused1, unused2) -> {
                decryptPasswordBytes(activity, null, entry, password, (payload, save, rewrap) -> callback.onUnlocked(payload));
            });
        } else {
            showError(activity, getString(R.string.VaultErrorUnsupportedMode));
        }
    }

    public static void unlockImportedBytes(
            Activity activity,
            byte[] rawBytes,
            VaultEnvelope.VaultHeader header,
            String subtitle,
            ImportUnlockCallback callback
    ) {
        if (activity == null || rawBytes == null || header == null || callback == null) return;
        if (header.isKeystoreMode()) {
            showError(activity, getString(R.string.VaultErrorBoundToOtherDevice));
            return;
        }
        if (!header.isPasswordMode()) {
            showError(activity, getString(R.string.VaultErrorUnsupportedMode));
            return;
        }
        boolean canBindBio = KeystoreEnvelopeProvider.isDeviceSecure();
        showPasswordInputDialog(
                activity,
                getString(R.string.VaultImportPasswordTitle),
                subtitle,
                true,
                canBindBio,
                (password, saveToLibrary, bindBiometric) ->
                        decryptPasswordBytes(activity, rawBytes, null, password, (payload, unused1, unused2) ->
                                callback.onUnlocked(payload, saveToLibrary, bindBiometric))
        );
    }

    public static void promptNewExportPassword(Activity activity, NewPasswordCallback callback) {
        if (activity == null || callback == null) return;

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(8), dp(24), dp(4));

        TextView info = new TextView(activity);
        info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        info.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        info.setText(getString(R.string.VaultExportPasswordInfo));
        root.addView(info, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        EditTextBoldCursor pass1 = createPasswordField(activity, getString(R.string.VaultPasswordHint));
        root.addView(pass1, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42, 0, 0, 0, 10));

        EditTextBoldCursor pass2 = createPasswordField(activity, getString(R.string.VaultPasswordConfirmHint));
        root.addView(pass2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42, 0, 0, 0, 4));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(getString(R.string.VaultExportTitle))
                .setView(root)
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.VaultExportAction), null)
                .create();
        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                char[] p1 = pass1.getText() != null ? pass1.getText().toString().toCharArray() : new char[0];
                char[] p2 = pass2.getText() != null ? pass2.getText().toString().toCharArray() : new char[0];
                if (!VaultMerger.isValidPassword(p1)) {
                    Arrays.fill(p1, '\0');
                    Arrays.fill(p2, '\0');
                    showError(activity, getString(R.string.VaultPasswordTooShort));
                    return;
                }
                if (!Arrays.equals(p1, p2)) {
                    Arrays.fill(p1, '\0');
                    Arrays.fill(p2, '\0');
                    showError(activity, getString(R.string.VaultPasswordMismatch));
                    return;
                }
                Arrays.fill(p2, '\0');
                dialog.dismiss();
                callback.onPasswordChosen(p1);
            });
        });
        dialog.show();
    }

    private interface PasswordDialogAction {
        void onSubmit(char[] password, boolean saveToLibrary, boolean bindBiometric);
    }

    private static void showPasswordInputDialog(
            Activity activity,
            String title,
            String message,
            boolean showImportOptions,
            boolean canBindBiometric,
            PasswordDialogAction action
    ) {
        long now = SystemClock.elapsedRealtime();
        if (now < cooldownUntilElapsedMs) {
            long sec = (cooldownUntilElapsedMs - now + 999) / 1000L;
            showError(activity, getString(R.string.VaultPasswordCooldown) + " (" + sec + "s)");
            return;
        }

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(8), dp(24), dp(4));

        if (message != null && !message.isEmpty()) {
            TextView tv = new TextView(activity);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            tv.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            tv.setText(message);
            root.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));
        }

        EditTextBoldCursor field = createPasswordField(activity, getString(R.string.VaultPasswordHint));
        root.addView(field, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42, 0, 0, 0, 8));

        CheckBox saveCheck = null;
        CheckBox bindBioCheck = null;
        if (showImportOptions) {
            saveCheck = new CheckBox(activity);
            saveCheck.setText(getString(R.string.VaultImportSaveOption));
            saveCheck.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            saveCheck.setChecked(false);
            root.addView(saveCheck, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));

            if (canBindBiometric) {
                bindBioCheck = new CheckBox(activity);
                bindBioCheck.setText(getString(R.string.VaultImportBindBiometric));
                bindBioCheck.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
                bindBioCheck.setChecked(false);
                bindBioCheck.setEnabled(false);
                CheckBox finalBindBioCheck = bindBioCheck;
                saveCheck.setOnCheckedChangeListener((b, checked) -> {
                    finalBindBioCheck.setEnabled(checked);
                    if (!checked) finalBindBioCheck.setChecked(false);
                });
                root.addView(bindBioCheck, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 0, 0));
            }
        }

        CheckBox finalSaveCheck = saveCheck;
        CheckBox finalBindCheck = bindBioCheck;
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(root)
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.VaultUnlockAction), null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            char[] pwd = field.getText() != null ? field.getText().toString().toCharArray() : new char[0];
            if (pwd.length == 0) {
                return;
            }
            boolean save = finalSaveCheck != null && finalSaveCheck.isChecked();
            boolean bind = finalBindCheck != null && finalBindCheck.isChecked();
            dialog.dismiss();
            action.onSubmit(pwd, save, bind);
        }));
        dialog.show();
    }

    private static void decryptPasswordBytes(
            Activity activity,
            byte[] directBytes,
            VaultRepository.VaultEntry entry,
            char[] password,
            ImportUnlockCallback callback
    ) {
        AlertDialog progress = new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER);
        progress.setCancelable(false);
        progress.show();
        Utilities.globalQueue.postRunnable(() -> {
            VaultPayloadV1 decoded = null;
            String error = null;
            boolean authFailed = false;
            try {
                byte[] raw = directBytes != null ? directBytes : VaultRepository.readEntryBytes(entry);
                byte[] plain = VaultEnvelope.decryptWithPassword(raw, password);
                decoded = VaultJson.decodeUtf8(plain);
                failedAttempts = 0;
                cooldownUntilElapsedMs = 0L;
            } catch (VaultEnvelope.VaultCryptoException e) {
                authFailed = e.code == VaultEnvelope.ErrorCode.AUTH_FAILED;
                error = mapCryptoError(e);
            } catch (Throwable t) {
                FileLog.e("VaultUnlockController password unlock failed", t);
                error = t.getMessage() != null ? t.getMessage() : getString(R.string.VaultUnlockFailed);
            } finally {
                Arrays.fill(password, '\0');
            }

            if (authFailed) {
                failedAttempts++;
                if (failedAttempts >= 3) {
                    long delayMs = Math.min(15_000L, 2_000L << Math.min(3, failedAttempts - 3));
                    cooldownUntilElapsedMs = SystemClock.elapsedRealtime() + delayMs;
                }
            }

            final VaultPayloadV1 fDecoded = decoded;
            final String fError = error;
            AndroidUtilities.runOnUIThread(() -> {
                dismissQuietly(progress);
                if (fDecoded != null) {
                    callback.onUnlocked(fDecoded, false, false);
                } else {
                    showError(activity, fError);
                }
            });
        });
    }

    private static void authenticateDevice(Activity activity, Runnable onAuthenticated) {
        FragmentActivity fa = null;
        if (activity instanceof FragmentActivity) {
            fa = (FragmentActivity) activity;
        } else if (LaunchActivity.instance != null) {
            fa = LaunchActivity.instance;
        }
        if (fa == null || fa.isFinishing() || fa.isDestroyed()) {
            return;
        }
        if (!KeystoreEnvelopeProvider.isDeviceSecure()) {
            showError(activity, getString(R.string.VaultDeviceLockRequired));
            return;
        }
        final FragmentActivity finalFa = fa;
        AndroidUtilities.runOnUIThread(() -> {
            if (finalFa.isFinishing() || finalFa.isDestroyed()) return;
            try {
                int authenticators = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                        ? BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        : BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

                BiometricPrompt.PromptInfo promptInfo;
                try {
                    promptInfo = new BiometricPrompt.PromptInfo.Builder()
                            .setTitle(getString(R.string.VaultTitle))
                            .setSubtitle(getString(R.string.VaultBiometricSubtitle))
                            .setAllowedAuthenticators(authenticators)
                            .build();
                } catch (Exception e) {
                    promptInfo = new BiometricPrompt.PromptInfo.Builder()
                            .setTitle(getString(R.string.VaultTitle))
                            .setSubtitle(getString(R.string.VaultBiometricSubtitle))
                            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                            .setNegativeButtonText(getString(R.string.Cancel))
                            .build();
                }

                BiometricPrompt prompt = new BiometricPrompt(
                        finalFa,
                        ContextCompat.getMainExecutor(finalFa),
                        new BiometricPrompt.AuthenticationCallback() {
                            @Override
                            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                                onAuthenticated.run();
                            }

                            @Override
                            public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                                FileLog.d("VaultUnlockController auth error: " + errorCode + " / " + errString);
                            }
                        }
                );
                prompt.authenticate(promptInfo);
            } catch (Throwable t) {
                FileLog.e("VaultUnlockController biometric prompt failed", t);
                showError(activity, getString(R.string.VaultUnlockFailed));
            }
        });
    }

    private static EditTextBoldCursor createPasswordField(Context context, String hint) {
        EditTextBoldCursor field = new EditTextBoldCursor(context);
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        field.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        field.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText));
        field.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader));
        field.setCursorSize(dp(20));
        field.setCursorWidth(1.5f);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setHint(hint);
        return field;
    }

    private static String mapCryptoError(VaultEnvelope.VaultCryptoException e) {
        switch (e.code) {
            case INVALID_FORMAT:
            case CORRUPT_HEADER:
                return getString(R.string.VaultErrorInvalidFile);
            case UNSUPPORTED_VERSION:
                return getString(R.string.VaultErrorUnsupportedVersion);
            case UNSUPPORTED_MODE:
                return getString(R.string.VaultErrorUnsupportedMode);
            case AUTH_FAILED:
                return getString(R.string.VaultErrorAuthFailed);
            default:
                return e.getMessage() != null ? e.getMessage() : getString(R.string.VaultUnlockFailed);
        }
    }

    private static void showError(Context context, String message) {
        if (context == null) return;
        new AlertDialog.Builder(context)
                .setTitle(getString(R.string.VaultTitle))
                .setMessage(message != null ? message : getString(R.string.VaultUnlockFailed))
                .setPositiveButton(getString(R.string.OK), null)
                .show();
    }

    private static void dismissQuietly(AlertDialog dialog) {
        try {
            if (dialog != null && dialog.isShowing()) {
                dialog.dismiss();
            }
        } catch (Throwable ignore) {
        }
    }
}
