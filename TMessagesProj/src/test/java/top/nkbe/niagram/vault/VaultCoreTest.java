package top.nkbe.niagram.vault;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.MGF1ParameterSpec;
import java.util.Arrays;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;

import top.nkbe.niagram.vault.core.VaultJson;
import top.nkbe.niagram.vault.core.VaultMerger;
import top.nkbe.niagram.vault.crypto.VaultEnvelope;
import top.nkbe.niagram.vault.model.VaultPayloadV1;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class VaultCoreTest {

    @Test
    public void passwordContainer_roundTripAndHeaderInspection() throws Exception {
        VaultPayloadV1 payload = samplePayload();
        byte[] plaintext = VaultJson.encodeUtf8(payload);
        char[] password = "CorrectHorseBatteryStaple!".toCharArray();

        byte[] sealed = VaultEnvelope.encryptWithPassword(
                plaintext,
                123456789L,
                1766390000L,
                VaultEnvelope.FLAG_EXPORT_BUNDLE,
                password,
                VaultEnvelope.MIN_PBKDF2_ITERATIONS
        );

        VaultEnvelope.VaultHeader header = VaultEnvelope.inspectHeader(sealed);
        assertEquals(VaultEnvelope.FORMAT_VERSION_V1, header.formatVersion);
        assertTrue(header.isPasswordMode());
        assertFalse(header.isKeystoreMode());
        assertTrue(header.isGzip());
        assertTrue(header.isExportBundle());
        assertFalse(header.isAutoRescue());
        assertEquals(1766390000L, header.createdAtSec);
        assertEquals(VaultEnvelope.MIN_PBKDF2_ITERATIONS, header.kdfIterations);
        assertArrayEquals(VaultEnvelope.computeAccountHint(header.salt, 123456789L), header.accountHint);

        byte[] opened = VaultEnvelope.decryptWithPassword(sealed, password);
        VaultPayloadV1 decoded = VaultJson.decodeUtf8(opened);
        assertEquals(payload.account.username, decoded.account.username);
        assertEquals(payload.messages.size(), decoded.messages.size());
        assertEquals(payload.messages.get(0).text, decoded.messages.get(0).text);
        assertEquals(payload.contacts.size(), decoded.contacts.size());
        assertEquals(payload.contacts.get(0).localName, decoded.contacts.get(0).localName);
    }

    @Test
    public void passwordContainer_rejectsWrongPasswordAndTampering() throws Exception {
        byte[] plaintext = VaultJson.encodeUtf8(samplePayload());
        byte[] sealed = VaultEnvelope.encryptWithPassword(
                plaintext,
                42L,
                1766390000L,
                VaultEnvelope.FLAG_EXPORT_BUNDLE,
                "secret-pass-1".toCharArray(),
                VaultEnvelope.MIN_PBKDF2_ITERATIONS
        );

        try {
            VaultEnvelope.decryptWithPassword(sealed, "secret-pass-2".toCharArray());
            fail("Expected AUTH_FAILED for wrong password");
        } catch (VaultEnvelope.VaultCryptoException e) {
            assertEquals(VaultEnvelope.ErrorCode.AUTH_FAILED, e.code);
        }

        // Flip 1 bit in flags byte (header AAD)
        byte[] tamperedHeader = Arrays.copyOf(sealed, sealed.length);
        tamperedHeader[7] ^= 0x04;
        try {
            VaultEnvelope.decryptWithPassword(tamperedHeader, "secret-pass-1".toCharArray());
            fail("Expected AUTH_FAILED for tampered header");
        } catch (VaultEnvelope.VaultCryptoException e) {
            assertEquals(VaultEnvelope.ErrorCode.AUTH_FAILED, e.code);
        }

        // Flip 1 bit in ciphertext body
        byte[] tamperedBody = Arrays.copyOf(sealed, sealed.length);
        tamperedBody[tamperedBody.length - 5] ^= 0x01;
        try {
            VaultEnvelope.decryptWithPassword(tamperedBody, "secret-pass-1".toCharArray());
            fail("Expected AUTH_FAILED for tampered body");
        } catch (VaultEnvelope.VaultCryptoException e) {
            assertEquals(VaultEnvelope.ErrorCode.AUTH_FAILED, e.code);
        }
    }

    @Test
    public void keystoreRsaEnvelope_roundTripAndModeRejection() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();
        OAEPParameterSpec oaep = new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

        VaultEnvelope.KeyWrapper wrapper = new VaultEnvelope.KeyWrapper() {
            @Override
            public byte[] wrap(byte[] dek) throws VaultEnvelope.VaultCryptoException {
                try {
                    Cipher c = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
                    c.init(Cipher.ENCRYPT_MODE, kp.getPublic(), oaep);
                    return c.doFinal(dek);
                } catch (Exception e) {
                    throw new VaultEnvelope.VaultCryptoException(VaultEnvelope.ErrorCode.KEY_WRAP_FAILED, "wrap", e);
                }
            }

            @Override
            public byte[] unwrap(byte[] wrappedDek) throws VaultEnvelope.VaultCryptoException {
                try {
                    Cipher c = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
                    c.init(Cipher.DECRYPT_MODE, kp.getPrivate(), oaep);
                    return c.doFinal(wrappedDek);
                } catch (Exception e) {
                    throw new VaultEnvelope.VaultCryptoException(VaultEnvelope.ErrorCode.AUTH_FAILED, "unwrap", e);
                }
            }
        };

        byte[] plaintext = VaultJson.encodeUtf8(samplePayload());
        byte[] sealed = VaultEnvelope.encryptWithKeyWrapper(
                plaintext,
                998877L,
                1766390001L,
                VaultEnvelope.FLAG_AUTO_RESCUE,
                wrapper
        );

        VaultEnvelope.VaultHeader header = VaultEnvelope.inspectHeader(sealed);
        assertTrue(header.isKeystoreMode());
        assertTrue(header.isAutoRescue());
        assertEquals(0, header.kdfIterations);

        byte[] opened = VaultEnvelope.decryptWithKeyWrapper(sealed, wrapper);
        assertArrayEquals(plaintext, opened);

        try {
            VaultEnvelope.decryptWithPassword(sealed, "anything".toCharArray());
            fail("Expected UNSUPPORTED_MODE");
        } catch (VaultEnvelope.VaultCryptoException e) {
            assertEquals(VaultEnvelope.ErrorCode.UNSUPPORTED_MODE, e.code);
        }
    }

    @Test
    public void json_handlesSpecialCharsEmojiAndMalformedInput() {
        VaultPayloadV1 p = samplePayload();
        p.messages.get(0).text = "帳密: \"admin\\123\"\nline2\t🔥\u0007結束";
        String json = VaultJson.encode(p);
        VaultPayloadV1 decoded = VaultJson.decode(json);
        assertEquals(p.messages.get(0).text, decoded.messages.get(0).text);
        assertNotNull(decoded.messages.get(0).media);
        assertEquals("qrcode.png", decoded.messages.get(0).media.fileName);

        try {
            VaultJson.decode("{\"schemaVersion\":99}");
            fail("Expected error for future schema version");
        } catch (IllegalArgumentException expected) {
            // ok
        }

        try {
            VaultJson.decode("{{{{{{{{{{{{{{{{{{{{");
            fail("Expected error for excessive nesting");
        } catch (IllegalArgumentException expected) {
            // ok
        }

        try {
            VaultJson.decode("{} trailing");
            fail("Expected error for trailing data");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }

    @Test
    public void merger_deduplicatesAndFiltersMessagesAndContacts() {
        VaultPayloadV1 base = samplePayload();
        VaultPayloadV1 incoming = new VaultPayloadV1();
        incoming.account.userId = 123456789L;
        incoming.account.capturedAtSec = 1766391000L;
        incoming.syncCursor.historyEndReached = true;

        VaultPayloadV1.VaultMessage edited = new VaultPayloadV1.VaultMessage();
        edited.mid = 10;
        edited.date = 1700000000;
        edited.editDate = 1700000500;
        edited.text = "Updated password entry";
        edited.tags.add("⭐");
        incoming.messages.add(edited);

        VaultPayloadV1.VaultMessage older = new VaultPayloadV1.VaultMessage();
        older.mid = 5;
        older.date = 1690000000;
        older.text = "Old backup note";
        older.savedDialogId = 777L;
        incoming.messages.add(older);

        VaultPayloadV1 merged = VaultMerger.mergePayloads(base, incoming);
        assertEquals(2, merged.messages.size());
        assertEquals(10, merged.messages.get(0).mid);
        assertEquals("Updated password entry", merged.messages.get(0).text);
        assertTrue(merged.messages.get(0).tags.contains("🔐"));
        assertTrue(merged.messages.get(0).tags.contains("⭐"));
        assertEquals(10, merged.syncCursor.lastSyncedMid);
        assertEquals(5, merged.syncCursor.oldestSyncedMid);
        assertTrue(merged.syncCursor.historyEndReached);

        List<VaultPayloadV1.VaultMessage> hit = VaultMerger.filterMessages(merged.messages, "updated entry", null, "🔐");
        assertEquals(1, hit.size());
        assertEquals(10, hit.get(0).mid);

        List<VaultPayloadV1.VaultMessage> dialogHit = VaultMerger.filterMessages(merged.messages, null, 777L, null);
        assertEquals(1, dialogHit.size());
        assertEquals(5, dialogHit.get(0).mid);

        VaultPayloadV1.ContactRecord phoneOnly = new VaultPayloadV1.ContactRecord();
        phoneOnly.phone = "886912345678";
        VaultPayloadV1.ContactRecord userOnly = new VaultPayloadV1.ContactRecord();
        userOnly.username = "alice";
        VaultPayloadV1.ContactRecord none = new VaultPayloadV1.ContactRecord();
        none.firstName = "Mystery";
        assertEquals(VaultMerger.ContactRecoveryType.PHONE, VaultMerger.classifyContactRecovery(phoneOnly));
        assertEquals(VaultMerger.ContactRecoveryType.USERNAME, VaultMerger.classifyContactRecovery(userOnly));
        assertEquals(VaultMerger.ContactRecoveryType.UNRECOVERABLE, VaultMerger.classifyContactRecovery(none));
        assertEquals("+886912345678", VaultMerger.formatPhoneForCopy(phoneOnly.phone));
    }

    @Test
    public void floodWaitParser_andLargePayloadCompression() throws Exception {
        assertEquals(17, VaultMerger.parseFloodWaitSeconds("FLOOD_WAIT_17"));
        assertEquals(45, VaultMerger.parseFloodWaitSeconds("FLOOD_PREMIUM_WAIT_45"));
        assertFalse(VaultMerger.shouldPauseOnFloodWait(17));
        assertTrue(VaultMerger.shouldPauseOnFloodWait(45));

        VaultPayloadV1 big = new VaultPayloadV1();
        for (int i = 1; i <= 10_000; i++) {
            VaultPayloadV1.VaultMessage m = new VaultPayloadV1.VaultMessage();
            m.mid = i;
            m.date = 1700000000 + i;
            m.text = "Entry #" + i + " site=https://example.com/" + i + " user=u" + i + " pass=P@ss" + i;
            big.messages.add(m);
        }
        byte[] raw = VaultJson.encodeUtf8(big);
        byte[] sealed = VaultEnvelope.encryptWithPassword(
                raw,
                1L,
                1766390000L,
                VaultEnvelope.FLAG_EXPORT_BUNDLE,
                "benchmark-pass".toCharArray(),
                VaultEnvelope.MIN_PBKDF2_ITERATIONS
        );
        assertTrue("Expected gzip compression savings", sealed.length < raw.length / 4);
        VaultPayloadV1 back = VaultJson.decodeUtf8(VaultEnvelope.decryptWithPassword(sealed, "benchmark-pass".toCharArray()));
        assertEquals(10_000, back.messages.size());
    }

    @Test
    public void pbkdf2Fallback_matchesJdkSecretKeyFactory() throws Exception {
        char[] password = "P@ssw0rd-測試-🔥".toCharArray();
        byte[] salt = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);
        int iterations = 10_000;
        javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(password, salt, iterations, 256);
        byte[] jdkDerived = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        byte[] fallbackDerived = VaultEnvelope.derivePbkdf2HmacSha256Fallback(password, salt, iterations, 32);
        assertArrayEquals(jdkDerived, fallbackDerived);
    }

    private static VaultPayloadV1 samplePayload() {
        VaultPayloadV1 p = new VaultPayloadV1();
        p.account.userId = 123456789L;
        p.account.firstName = "Test";
        p.account.username = "tester";
        p.account.capturedAtSec = 1766390000L;

        VaultPayloadV1.VaultMessage msg = new VaultPayloadV1.VaultMessage();
        msg.mid = 10;
        msg.date = 1700000000;
        msg.text = "E-site backup code: abcd-1234";
        msg.fwdFromName = "My Notes";
        msg.tags.add("🔐");
        VaultPayloadV1.EntityRecord er = new VaultPayloadV1.EntityRecord();
        er.type = "code";
        er.offset = 20;
        er.length = 9;
        msg.entities.add(er);
        VaultPayloadV1.MediaMeta mm = new VaultPayloadV1.MediaMeta();
        mm.kind = "photo";
        mm.fileName = "qrcode.png";
        mm.sizeBytes = 12345;
        msg.media = mm;
        p.messages.add(msg);

        VaultPayloadV1.ContactRecord c = new VaultPayloadV1.ContactRecord();
        c.userId = 555L;
        c.firstName = "Alice";
        c.localName = "Alice (Friend)";
        c.username = "alice_dev";
        c.phone = "886900000001";
        c.mutual = true;
        c.about = "Hello Telegram";
        p.contacts.add(c);
        return p;
    }
}
