package top.nkbe.niagram.vault.crypto;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pure-Java binary container codec for `.ngvault` (Format Version 1).
 *
 * Layout (all multi-byte integers big-endian):
 *   Magic (4B)          : "NGVT"
 *   FormatVersion (2B)  : uint16 = 1
 *   ProtectionMode (1B) : 0x01 KEYSTORE_RSA_OAEP | 0x02 PASSWORD_PBKDF2_SHA256
 *   Flags (1B)          : bit0=GZIP, bit1=HAS_MEDIA_INDEX (reserved), bit2=AUTO_RESCUE, bit3=EXPORT_BUNDLE
 *   CreatedAtSec (8B)   : int64 UTC epoch seconds
 *   AccountHint (32B)   : SHA-256(salt || bigEndian(userId))
 *   SaltLen (2B) + Salt : random salt (32B)
 *   KdfIterations (4B)  : uint32 (0 for mode 0x01, 600_000 default for mode 0x02)
 *   WrappedDekLen (2B)  : length of WrappedDek
 *   WrappedDek (var)    : mode 0x01: RSA-OAEP encrypted DEK
 *                         mode 0x02: wrapIv (12B) || AES-GCM(DEK, KEK, AAD=wrapContext)
 *   PayloadIv (12B)     : 96-bit GCM nonce
 *   Ciphertext + Tag    : AES-256-GCM(payload, AAD = entire header bytes above)
 */
public final class VaultEnvelope {

    public static final byte[] MAGIC = new byte[]{'N', 'G', 'V', 'T'};
    public static final int FORMAT_VERSION_V1 = 1;

    public static final byte MODE_KEYSTORE_RSA_OAEP = 0x01;
    public static final byte MODE_PASSWORD_PBKDF2_SHA256 = 0x02;

    public static final byte FLAG_GZIP = 0x01;
    public static final byte FLAG_HAS_MEDIA_INDEX = 0x02; // reserved for Layer 2
    public static final byte FLAG_AUTO_RESCUE = 0x04;
    public static final byte FLAG_EXPORT_BUNDLE = 0x08;

    public static final int SALT_LEN = 32;
    public static final int DEK_LEN = 32;
    public static final int ACCOUNT_HINT_LEN = 32;
    public static final int GCM_IV_LEN = 12;
    public static final int GCM_TAG_BITS = 128;
    public static final int GCM_TAG_LEN = 16;

    public static final int DEFAULT_PBKDF2_ITERATIONS = 600_000;
    public static final int MIN_PBKDF2_ITERATIONS = 10_000;
    public static final int MAX_PBKDF2_ITERATIONS = 5_000_000;

    public static final int MAX_SALT_LEN = 128;
    public static final int MAX_WRAPPED_DEK_LEN = 1024;
    public static final int MAX_DECOMPRESSED_BYTES = 64 * 1024 * 1024;

    private static final SecureRandom RANDOM = new SecureRandom();

    private VaultEnvelope() {
    }

    public enum ErrorCode {
        INVALID_FORMAT,
        UNSUPPORTED_VERSION,
        UNSUPPORTED_MODE,
        CORRUPT_HEADER,
        AUTH_FAILED,
        KEY_WRAP_FAILED,
        DECOMPRESS_LIMIT_EXCEEDED,
        IO_ERROR
    }

    public static final class VaultCryptoException extends Exception {
        public final ErrorCode code;

        public VaultCryptoException(ErrorCode code, String message) {
            super(message);
            this.code = code;
        }

        public VaultCryptoException(ErrorCode code, String message, Throwable cause) {
            super(message, cause);
            this.code = code;
        }
    }

    public interface KeyWrapper {
        byte[] wrap(byte[] dek) throws VaultCryptoException;
        byte[] unwrap(byte[] wrappedDek) throws VaultCryptoException;
    }

    public static final class VaultHeader {
        public final int formatVersion;
        public final byte protectionMode;
        public final byte flags;
        public final long createdAtSec;
        public final byte[] accountHint;
        public final byte[] salt;
        public final int kdfIterations;
        public final byte[] wrappedDek;
        public final byte[] payloadIv;
        public final byte[] rawHeaderBytes;

        VaultHeader(
                int formatVersion,
                byte protectionMode,
                byte flags,
                long createdAtSec,
                byte[] accountHint,
                byte[] salt,
                int kdfIterations,
                byte[] wrappedDek,
                byte[] payloadIv,
                byte[] rawHeaderBytes
        ) {
            this.formatVersion = formatVersion;
            this.protectionMode = protectionMode;
            this.flags = flags;
            this.createdAtSec = createdAtSec;
            this.accountHint = accountHint;
            this.salt = salt;
            this.kdfIterations = kdfIterations;
            this.wrappedDek = wrappedDek;
            this.payloadIv = payloadIv;
            this.rawHeaderBytes = rawHeaderBytes;
        }

        public boolean isGzip() {
            return (flags & FLAG_GZIP) != 0;
        }

        public boolean isAutoRescue() {
            return (flags & FLAG_AUTO_RESCUE) != 0;
        }

        public boolean isExportBundle() {
            return (flags & FLAG_EXPORT_BUNDLE) != 0;
        }

        public boolean isKeystoreMode() {
            return protectionMode == MODE_KEYSTORE_RSA_OAEP;
        }

        public boolean isPasswordMode() {
            return protectionMode == MODE_PASSWORD_PBKDF2_SHA256;
        }
    }

    public static byte[] computeAccountHint(byte[] salt, long userId) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt);
            ByteBuffer bb = ByteBuffer.allocate(8);
            bb.putLong(userId);
            md.update(bb.array());
            return md.digest();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static byte[] encryptWithKeyWrapper(
            byte[] plaintextUtf8,
            long userId,
            long createdAtSec,
            byte extraFlags,
            KeyWrapper keyWrapper
    ) throws VaultCryptoException {
        if (plaintextUtf8 == null) {
            throw new VaultCryptoException(ErrorCode.INVALID_FORMAT, "Plaintext is null");
        }
        if (keyWrapper == null) {
            throw new VaultCryptoException(ErrorCode.KEY_WRAP_FAILED, "KeyWrapper is null");
        }
        byte[] salt = new byte[SALT_LEN];
        byte[] dek = new byte[DEK_LEN];
        byte[] payloadIv = new byte[GCM_IV_LEN];
        RANDOM.nextBytes(salt);
        RANDOM.nextBytes(dek);
        RANDOM.nextBytes(payloadIv);
        try {
            byte[] wrappedDek = keyWrapper.wrap(dek);
            if (wrappedDek == null || wrappedDek.length == 0 || wrappedDek.length > MAX_WRAPPED_DEK_LEN) {
                throw new VaultCryptoException(ErrorCode.KEY_WRAP_FAILED, "Wrapped DEK length invalid");
            }
            byte flags = (byte) (extraFlags | FLAG_GZIP);
            return sealContainer(
                    MODE_KEYSTORE_RSA_OAEP,
                    flags,
                    createdAtSec,
                    computeAccountHint(salt, userId),
                    salt,
                    0,
                    wrappedDek,
                    payloadIv,
                    dek,
                    plaintextUtf8
            );
        } finally {
            Arrays.fill(dek, (byte) 0);
        }
    }

    public static byte[] encryptWithPassword(
            byte[] plaintextUtf8,
            long userId,
            long createdAtSec,
            byte extraFlags,
            char[] password
    ) throws VaultCryptoException {
        return encryptWithPassword(plaintextUtf8, userId, createdAtSec, extraFlags, password, DEFAULT_PBKDF2_ITERATIONS);
    }

    public static byte[] encryptWithPassword(
            byte[] plaintextUtf8,
            long userId,
            long createdAtSec,
            byte extraFlags,
            char[] password,
            int iterations
    ) throws VaultCryptoException {
        if (plaintextUtf8 == null) {
            throw new VaultCryptoException(ErrorCode.INVALID_FORMAT, "Plaintext is null");
        }
        if (password == null || password.length == 0) {
            throw new VaultCryptoException(ErrorCode.AUTH_FAILED, "Password is empty");
        }
        if (iterations < MIN_PBKDF2_ITERATIONS || iterations > MAX_PBKDF2_ITERATIONS) {
            throw new VaultCryptoException(ErrorCode.INVALID_FORMAT, "PBKDF2 iterations out of bounds");
        }
        byte[] salt = new byte[SALT_LEN];
        byte[] dek = new byte[DEK_LEN];
        byte[] wrapIv = new byte[GCM_IV_LEN];
        byte[] payloadIv = new byte[GCM_IV_LEN];
        RANDOM.nextBytes(salt);
        RANDOM.nextBytes(dek);
        RANDOM.nextBytes(wrapIv);
        RANDOM.nextBytes(payloadIv);
        byte[] kek = null;
        try {
            kek = deriveKek(password, salt, iterations);
            byte[] wrapAad = buildPasswordWrapAad(FORMAT_VERSION_V1, MODE_PASSWORD_PBKDF2_SHA256, salt, iterations);
            byte[] wrappedBody = aesGcmEncrypt(kek, wrapIv, dek, wrapAad);
            byte[] wrappedDek = new byte[wrapIv.length + wrappedBody.length];
            System.arraycopy(wrapIv, 0, wrappedDek, 0, wrapIv.length);
            System.arraycopy(wrappedBody, 0, wrappedDek, wrapIv.length, wrappedBody.length);

            byte flags = (byte) (extraFlags | FLAG_GZIP);
            return sealContainer(
                    MODE_PASSWORD_PBKDF2_SHA256,
                    flags,
                    createdAtSec,
                    computeAccountHint(salt, userId),
                    salt,
                    iterations,
                    wrappedDek,
                    payloadIv,
                    dek,
                    plaintextUtf8
            );
        } finally {
            Arrays.fill(dek, (byte) 0);
            if (kek != null) {
                Arrays.fill(kek, (byte) 0);
            }
        }
    }

    public static VaultHeader inspectHeader(byte[] containerBytes) throws VaultCryptoException {
        if (containerBytes == null || containerBytes.length < 4 + 2 + 1 + 1 + 8 + ACCOUNT_HINT_LEN + 2 + 4 + 2 + GCM_IV_LEN + GCM_TAG_LEN) {
            throw new VaultCryptoException(ErrorCode.INVALID_FORMAT, "Container is too short");
        }
        try {
            ByteArrayInputStream bais = new ByteArrayInputStream(containerBytes);
            DataInputStream dis = new DataInputStream(bais);

            byte[] magic = new byte[4];
            dis.readFully(magic);
            if (!Arrays.equals(magic, MAGIC)) {
                throw new VaultCryptoException(ErrorCode.INVALID_FORMAT, "Invalid container magic");
            }
            int version = dis.readUnsignedShort();
            if (version != FORMAT_VERSION_V1) {
                throw new VaultCryptoException(ErrorCode.UNSUPPORTED_VERSION, "Unsupported format version: " + version);
            }
            byte mode = dis.readByte();
            if (mode != MODE_KEYSTORE_RSA_OAEP && mode != MODE_PASSWORD_PBKDF2_SHA256) {
                throw new VaultCryptoException(ErrorCode.UNSUPPORTED_MODE, "Unsupported protection mode: " + mode);
            }
            byte flags = dis.readByte();
            long createdAtSec = dis.readLong();

            byte[] accountHint = new byte[ACCOUNT_HINT_LEN];
            dis.readFully(accountHint);

            int saltLen = dis.readUnsignedShort();
            if (saltLen <= 0 || saltLen > MAX_SALT_LEN) {
                throw new VaultCryptoException(ErrorCode.CORRUPT_HEADER, "Invalid salt length: " + saltLen);
            }
            if (bais.available() < saltLen + 4 + 2) {
                throw new VaultCryptoException(ErrorCode.CORRUPT_HEADER, "Truncated header before salt");
            }
            byte[] salt = new byte[saltLen];
            dis.readFully(salt);

            int kdfIterations = dis.readInt();
            if (mode == MODE_PASSWORD_PBKDF2_SHA256) {
                if (kdfIterations < MIN_PBKDF2_ITERATIONS || kdfIterations > MAX_PBKDF2_ITERATIONS) {
                    throw new VaultCryptoException(ErrorCode.CORRUPT_HEADER, "Invalid KDF iterations: " + kdfIterations);
                }
            } else if (kdfIterations != 0) {
                throw new VaultCryptoException(ErrorCode.CORRUPT_HEADER, "Unexpected KDF iterations for keystore mode");
            }

            int wrappedDekLen = dis.readUnsignedShort();
            if (wrappedDekLen <= 0 || wrappedDekLen > MAX_WRAPPED_DEK_LEN) {
                throw new VaultCryptoException(ErrorCode.CORRUPT_HEADER, "Invalid wrapped DEK length: " + wrappedDekLen);
            }
            if (bais.available() < wrappedDekLen + GCM_IV_LEN + GCM_TAG_LEN) {
                throw new VaultCryptoException(ErrorCode.CORRUPT_HEADER, "Truncated container body");
            }
            byte[] wrappedDek = new byte[wrappedDekLen];
            dis.readFully(wrappedDek);

            byte[] payloadIv = new byte[GCM_IV_LEN];
            dis.readFully(payloadIv);

            int headerLen = containerBytes.length - bais.available();
            byte[] rawHeader = Arrays.copyOfRange(containerBytes, 0, headerLen);

            return new VaultHeader(
                    version,
                    mode,
                    flags,
                    createdAtSec,
                    accountHint,
                    salt,
                    kdfIterations,
                    wrappedDek,
                    payloadIv,
                    rawHeader
            );
        } catch (VaultCryptoException e) {
            throw e;
        } catch (IOException e) {
            throw new VaultCryptoException(ErrorCode.CORRUPT_HEADER, "Failed to read header", e);
        }
    }

    public static byte[] decryptWithKeyWrapper(byte[] containerBytes, KeyWrapper keyWrapper) throws VaultCryptoException {
        VaultHeader header = inspectHeader(containerBytes);
        if (!header.isKeystoreMode()) {
            throw new VaultCryptoException(ErrorCode.UNSUPPORTED_MODE, "Container is not keystore-protected");
        }
        if (keyWrapper == null) {
            throw new VaultCryptoException(ErrorCode.KEY_WRAP_FAILED, "KeyWrapper is null");
        }
        byte[] dek = null;
        try {
            dek = keyWrapper.unwrap(header.wrappedDek);
            if (dek == null || dek.length != DEK_LEN) {
                throw new VaultCryptoException(ErrorCode.KEY_WRAP_FAILED, "Unwrapped DEK has invalid length");
            }
            return openPayload(containerBytes, header, dek);
        } finally {
            if (dek != null) {
                Arrays.fill(dek, (byte) 0);
            }
        }
    }

    public static byte[] decryptWithPassword(byte[] containerBytes, char[] password) throws VaultCryptoException {
        VaultHeader header = inspectHeader(containerBytes);
        if (!header.isPasswordMode()) {
            throw new VaultCryptoException(ErrorCode.UNSUPPORTED_MODE, "Container is not password-protected");
        }
        if (password == null || password.length == 0) {
            throw new VaultCryptoException(ErrorCode.AUTH_FAILED, "Password is empty");
        }
        if (header.wrappedDek.length != GCM_IV_LEN + DEK_LEN + GCM_TAG_LEN) {
            throw new VaultCryptoException(ErrorCode.CORRUPT_HEADER, "Invalid password-wrapped DEK size");
        }
        byte[] kek = null;
        byte[] dek = null;
        try {
            kek = deriveKek(password, header.salt, header.kdfIterations);
            byte[] wrapIv = Arrays.copyOfRange(header.wrappedDek, 0, GCM_IV_LEN);
            byte[] wrappedCipher = Arrays.copyOfRange(header.wrappedDek, GCM_IV_LEN, header.wrappedDek.length);
            byte[] wrapAad = buildPasswordWrapAad(header.formatVersion, header.protectionMode, header.salt, header.kdfIterations);
            dek = aesGcmDecrypt(kek, wrapIv, wrappedCipher, wrapAad);
            if (dek.length != DEK_LEN) {
                throw new VaultCryptoException(ErrorCode.AUTH_FAILED, "Invalid unwrapped DEK length");
            }
            return openPayload(containerBytes, header, dek);
        } finally {
            if (dek != null) {
                Arrays.fill(dek, (byte) 0);
            }
            if (kek != null) {
                Arrays.fill(kek, (byte) 0);
            }
        }
    }

    private static byte[] sealContainer(
            byte mode,
            byte flags,
            long createdAtSec,
            byte[] accountHint,
            byte[] salt,
            int kdfIterations,
            byte[] wrappedDek,
            byte[] payloadIv,
            byte[] dek,
            byte[] plaintextUtf8
    ) throws VaultCryptoException {
        try {
            byte[] payloadToEncrypt = (flags & FLAG_GZIP) != 0 ? gzip(plaintextUtf8) : plaintextUtf8;
            byte[] headerBytes = serializeHeader(
                    FORMAT_VERSION_V1,
                    mode,
                    flags,
                    createdAtSec,
                    accountHint,
                    salt,
                    kdfIterations,
                    wrappedDek,
                    payloadIv
            );
            byte[] ciphertext = aesGcmEncrypt(dek, payloadIv, payloadToEncrypt, headerBytes);
            ByteArrayOutputStream out = new ByteArrayOutputStream(headerBytes.length + ciphertext.length);
            out.write(headerBytes);
            out.write(ciphertext);
            return out.toByteArray();
        } catch (IOException e) {
            throw new VaultCryptoException(ErrorCode.IO_ERROR, "Failed to serialize vault container", e);
        }
    }

    private static byte[] openPayload(byte[] containerBytes, VaultHeader header, byte[] dek) throws VaultCryptoException {
        byte[] ciphertext = Arrays.copyOfRange(containerBytes, header.rawHeaderBytes.length, containerBytes.length);
        byte[] decrypted = aesGcmDecrypt(dek, header.payloadIv, ciphertext, header.rawHeaderBytes);
        if (header.isGzip()) {
            return gunzipBounded(decrypted, MAX_DECOMPRESSED_BYTES);
        }
        if (decrypted.length > MAX_DECOMPRESSED_BYTES) {
            throw new VaultCryptoException(ErrorCode.DECOMPRESS_LIMIT_EXCEEDED, "Payload exceeds size limit");
        }
        return decrypted;
    }

    private static byte[] serializeHeader(
            int version,
            byte mode,
            byte flags,
            long createdAtSec,
            byte[] accountHint,
            byte[] salt,
            int kdfIterations,
            byte[] wrappedDek,
            byte[] payloadIv
    ) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        dos.write(MAGIC);
        dos.writeShort(version);
        dos.writeByte(mode);
        dos.writeByte(flags);
        dos.writeLong(createdAtSec);
        dos.write(accountHint);
        dos.writeShort(salt.length);
        dos.write(salt);
        dos.writeInt(kdfIterations);
        dos.writeShort(wrappedDek.length);
        dos.write(wrappedDek);
        dos.write(payloadIv);
        dos.flush();
        return baos.toByteArray();
    }

    private static byte[] buildPasswordWrapAad(int version, byte mode, byte[] salt, int iterations) {
        ByteBuffer buf = ByteBuffer.allocate(4 + 2 + 1 + 4 + salt.length);
        buf.put(MAGIC);
        buf.putShort((short) version);
        buf.put(mode);
        buf.putInt(iterations);
        buf.put(salt);
        return buf.array();
    }

    private static byte[] deriveKek(char[] password, byte[] salt, int iterations) throws VaultCryptoException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, DEK_LEN * 8);
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return skf.generateSecret(spec).getEncoded();
        } catch (java.security.NoSuchAlgorithmException unavailable) {
            return derivePbkdf2HmacSha256Fallback(password, salt, iterations, DEK_LEN);
        } catch (GeneralSecurityException e) {
            throw new VaultCryptoException(ErrorCode.KEY_WRAP_FAILED, "PBKDF2 key derivation failed", e);
        } finally {
            spec.clearPassword();
        }
    }

    /**
     * RFC 2898 PBKDF2-HMAC-SHA256 fallback using HmacSHA256 (available since API 1),
     * for Android API 24-25 devices lacking SecretKeyFactory("PBKDF2WithHmacSHA256").
     */
    public static byte[] derivePbkdf2HmacSha256Fallback(char[] password, byte[] salt, int iterations, int dkLen)
            throws VaultCryptoException {
        byte[] pwBytes = new String(password).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pwBytes, "HmacSHA256"));
            int hLen = mac.getMacLength();
            int blocks = (dkLen + hLen - 1) / hLen;
            byte[] out = new byte[blocks * hLen];
            byte[] blockIndex = new byte[4];
            for (int i = 1; i <= blocks; i++) {
                blockIndex[0] = (byte) (i >>> 24);
                blockIndex[1] = (byte) (i >>> 16);
                blockIndex[2] = (byte) (i >>> 8);
                blockIndex[3] = (byte) i;
                mac.reset();
                mac.update(salt);
                mac.update(blockIndex);
                byte[] u = mac.doFinal();
                byte[] t = Arrays.copyOf(u, u.length);
                for (int c = 1; c < iterations; c++) {
                    mac.reset();
                    u = mac.doFinal(u);
                    for (int j = 0; j < t.length; j++) {
                        t[j] ^= u[j];
                    }
                }
                System.arraycopy(t, 0, out, (i - 1) * hLen, hLen);
                Arrays.fill(u, (byte) 0);
                Arrays.fill(t, (byte) 0);
            }
            return Arrays.copyOf(out, dkLen);
        } catch (GeneralSecurityException e) {
            throw new VaultCryptoException(ErrorCode.KEY_WRAP_FAILED, "PBKDF2 fallback failed", e);
        } finally {
            Arrays.fill(pwBytes, (byte) 0);
        }
    }

    private static byte[] aesGcmEncrypt(byte[] key, byte[] iv, byte[] plaintext, byte[] aad) throws VaultCryptoException {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            return cipher.doFinal(plaintext);
        } catch (GeneralSecurityException e) {
            throw new VaultCryptoException(ErrorCode.KEY_WRAP_FAILED, "AES-GCM encryption failed", e);
        }
    }

    private static byte[] aesGcmDecrypt(byte[] key, byte[] iv, byte[] ciphertext, byte[] aad) throws VaultCryptoException {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            return cipher.doFinal(ciphertext);
        } catch (AEADBadTagException e) {
            throw new VaultCryptoException(ErrorCode.AUTH_FAILED, "Authentication failed (wrong password or tampered file)", e);
        } catch (GeneralSecurityException e) {
            throw new VaultCryptoException(ErrorCode.AUTH_FAILED, "AES-GCM decryption failed", e);
        }
    }

    private static byte[] gzip(byte[] raw) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.max(64, raw.length / 3));
        try (GZIPOutputStream gzos = new GZIPOutputStream(baos)) {
            gzos.write(raw);
        }
        return baos.toByteArray();
    }

    private static byte[] gunzipBounded(byte[] compressed, int maxBytes) throws VaultCryptoException {
        try (GZIPInputStream gzis = new GZIPInputStream(new ByteArrayInputStream(compressed));
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int total = 0;
            int read;
            while ((read = gzis.read(buf)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new VaultCryptoException(ErrorCode.DECOMPRESS_LIMIT_EXCEEDED, "Decompressed payload exceeds safety limit");
                }
                baos.write(buf, 0, read);
            }
            return baos.toByteArray();
        } catch (VaultCryptoException e) {
            throw e;
        } catch (IOException e) {
            throw new VaultCryptoException(ErrorCode.INVALID_FORMAT, "Failed to decompress vault payload", e);
        }
    }
}
