package top.nkbe.niagram.vault.crypto;

import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;
import android.security.keystore.UserNotAuthenticatedException;

import org.telegram.messenger.AndroidUtilities;

import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.spec.MGF1ParameterSpec;

import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;

/**
 * Android Keystore RSA-2048 OAEP envelope wrapper.
 *
 * Uses asymmetric envelope encryption so automatic rescue snapshots can be sealed
 * in the background while the screen is locked (only the public key is needed),
 * while unsealing requires device authentication (private key is gated by OS auth).
 */
public final class KeystoreEnvelopeProvider implements VaultEnvelope.KeyWrapper {

    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "niagram_vault_auto_rsa_v1";
    private static final String RSA_TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";
    // AndroidKeyStore interoperates most reliably with SHA-256 digest + SHA-1 MGF1.
    private static final OAEPParameterSpec OAEP_SPEC =
            new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT);
    private static final int AUTH_VALIDITY_SECONDS = 30;

    private static final KeystoreEnvelopeProvider INSTANCE = new KeystoreEnvelopeProvider();

    private KeystoreEnvelopeProvider() {
    }

    public static KeystoreEnvelopeProvider getInstance() {
        return INSTANCE;
    }

    public static boolean isDeviceSecure() {
        return AndroidUtilities.isKeyguardSecure();
    }

    public synchronized boolean hasKey() {
        try {
            KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
            ks.load(null);
            return ks.containsAlias(KEY_ALIAS);
        } catch (Exception e) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    public synchronized void ensureKeyExists() throws VaultEnvelope.VaultCryptoException {
        if (hasKey()) {
            return;
        }
        if (!isDeviceSecure()) {
            throw new VaultEnvelope.VaultCryptoException(
                    VaultEnvelope.ErrorCode.KEY_WRAP_FAILED,
                    "Device lock screen is required for local Keystore vault encryption"
            );
        }
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, ANDROID_KEYSTORE);
            KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
            )
                    .setKeySize(2048)
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                    .setUserAuthenticationRequired(true);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setUserAuthenticationParameters(
                        AUTH_VALIDITY_SECONDS,
                        KeyProperties.AUTH_BIOMETRIC_STRONG | KeyProperties.AUTH_DEVICE_CREDENTIAL
                );
            } else {
                builder.setUserAuthenticationValidityDurationSeconds(AUTH_VALIDITY_SECONDS);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                builder.setInvalidatedByBiometricEnrollment(false);
            }
            kpg.initialize(builder.build());
            kpg.generateKeyPair();
        } catch (Exception e) {
            throw new VaultEnvelope.VaultCryptoException(
                    VaultEnvelope.ErrorCode.KEY_WRAP_FAILED,
                    "Failed to generate Android Keystore RSA key",
                    e
            );
        }
    }

    public synchronized void deleteKey() {
        try {
            KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
            ks.load(null);
            if (ks.containsAlias(KEY_ALIAS)) {
                ks.deleteEntry(KEY_ALIAS);
            }
        } catch (Exception ignore) {
        }
    }

    @Override
    public byte[] wrap(byte[] dek) throws VaultEnvelope.VaultCryptoException {
        ensureKeyExists();
        try {
            KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
            ks.load(null);
            Certificate cert = ks.getCertificate(KEY_ALIAS);
            if (cert == null) {
                throw new VaultEnvelope.VaultCryptoException(
                        VaultEnvelope.ErrorCode.KEY_WRAP_FAILED,
                        "Keystore certificate missing"
                );
            }
            PublicKey pub = cert.getPublicKey();
            Cipher cipher = Cipher.getInstance(RSA_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, pub, OAEP_SPEC);
            return cipher.doFinal(dek);
        } catch (VaultEnvelope.VaultCryptoException e) {
            throw e;
        } catch (Exception e) {
            throw new VaultEnvelope.VaultCryptoException(
                    VaultEnvelope.ErrorCode.KEY_WRAP_FAILED,
                    "Failed to wrap DEK with Keystore public key",
                    e
            );
        }
    }

    @Override
    public byte[] unwrap(byte[] wrappedDek) throws VaultEnvelope.VaultCryptoException {
        try {
            KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
            ks.load(null);
            KeyStore.Entry entry = ks.getEntry(KEY_ALIAS, null);
            if (!(entry instanceof KeyStore.PrivateKeyEntry)) {
                throw new VaultEnvelope.VaultCryptoException(
                        VaultEnvelope.ErrorCode.KEY_WRAP_FAILED,
                        "Keystore private key missing"
                );
            }
            PrivateKey priv = ((KeyStore.PrivateKeyEntry) entry).getPrivateKey();
            Cipher cipher = Cipher.getInstance(RSA_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, priv, OAEP_SPEC);
            return cipher.doFinal(wrappedDek);
        } catch (UserNotAuthenticatedException e) {
            throw new VaultEnvelope.VaultCryptoException(
                    VaultEnvelope.ErrorCode.AUTH_FAILED,
                    "Device authentication required to unlock local vault",
                    e
            );
        } catch (KeyPermanentlyInvalidatedException e) {
            throw new VaultEnvelope.VaultCryptoException(
                    VaultEnvelope.ErrorCode.KEY_WRAP_FAILED,
                    "Local Keystore key was permanently invalidated",
                    e
            );
        } catch (VaultEnvelope.VaultCryptoException e) {
            throw e;
        } catch (Exception e) {
            throw new VaultEnvelope.VaultCryptoException(
                    VaultEnvelope.ErrorCode.AUTH_FAILED,
                    "Failed to unwrap DEK with Keystore private key",
                    e
            );
        }
    }
}
