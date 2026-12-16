package com.example.expensetracker.core.network.auth;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.function.Supplier;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Pure-Java AndroidKeyStore AES-256-GCM protector for session tokens.
 * Supports seamless migration from unencrypted legacy values without crashing if Keystore is unavailable.
 */
final class AesGcmTokenProtector implements TokenProtector {

    static final String PREFIX = "enc:v1:";
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "expense_tracker_session_key_v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final char[] HEX_DIGITS = "0123456789abcdef".toCharArray();

    private final Supplier<SecretKey> keySupplier;

    static AesGcmTokenProtector createDefault() {
        return new AesGcmTokenProtector(AesGcmTokenProtector::loadOrCreateAndroidKey);
    }

    AesGcmTokenProtector(SecretKey fixedKey) {
        this(() -> fixedKey);
    }

    private AesGcmTokenProtector(Supplier<SecretKey> keySupplier) {
        this.keySupplier = keySupplier;
    }

    static boolean isEncrypted(String stored) {
        return stored != null && stored.startsWith(PREFIX);
    }

    @Override
    public synchronized String encrypt(String plaintext) {
        if (plaintext == null) {
            return null;
        }
        SecretKey key = safeKey();
        if (key == null) {
            return plaintext;
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            if (iv == null || iv.length == 0) {
                return plaintext;
            }
            return PREFIX + toHex(iv) + ":" + toHex(ciphertext);
        } catch (GeneralSecurityException | RuntimeException e) {
            return plaintext;
        }
    }

    @Override
    public synchronized String decrypt(String stored) {
        if (stored == null) {
            return null;
        }
        if (!stored.startsWith(PREFIX)) {
            // Legacy plain-text token before Phase 8.1 upgrade.
            return stored;
        }
        String payload = stored.substring(PREFIX.length());
        int sep = payload.indexOf(':');
        if (sep <= 0 || sep >= payload.length() - 1) {
            return null;
        }
        SecretKey key = safeKey();
        if (key == null) {
            return null;
        }
        try {
            byte[] iv = fromHex(payload.substring(0, sep));
            byte[] ciphertext = fromHex(payload.substring(sep + 1));
            if (iv == null || ciphertext == null || iv.length == 0 || ciphertext.length == 0) {
                return null;
            }
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plain = cipher.doFinal(ciphertext);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | RuntimeException e) {
            return null;
        }
    }

    private SecretKey safeKey() {
        try {
            return keySupplier != null ? keySupplier.get() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static SecretKey loadOrCreateAndroidKey() {
        try {
            KeyStore keyStore = KeyStore.getInstance(ANDROID_KEYSTORE);
            keyStore.load(null);
            if (keyStore.containsAlias(KEY_ALIAS)) {
                KeyStore.Entry entry = keyStore.getEntry(KEY_ALIAS, null);
                if (entry instanceof KeyStore.SecretKeyEntry) {
                    return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
                }
            }
            KeyGenerator keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
            keyGen.init(new KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build());
            return keyGen.generateKey();
        } catch (GeneralSecurityException | java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    private static String toHex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = HEX_DIGITS[v >>> 4];
            out[i * 2 + 1] = HEX_DIGITS[v & 0x0F];
        }
        return new String(out);
    }

    private static byte[] fromHex(String hex) {
        int len = hex.length();
        if (len % 2 != 0) {
            return null;
        }
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            int hi = Character.digit(hex.charAt(i), 16);
            int lo = Character.digit(hex.charAt(i + 1), 16);
            if (hi < 0 || lo < 0) {
                return null;
            }
            out[i / 2] = (byte) ((hi << 4) | lo);
        }
        return out;
    }
}
