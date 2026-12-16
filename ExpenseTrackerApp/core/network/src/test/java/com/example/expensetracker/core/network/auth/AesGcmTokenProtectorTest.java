package com.example.expensetracker.core.network.auth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.content.Context;

import org.junit.Test;

import java.security.NoSuchAlgorithmException;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

public class AesGcmTokenProtectorTest {

    private static SecretKey newAesKey() throws NoSuchAlgorithmException {
        KeyGenerator gen = KeyGenerator.getInstance("AES");
        gen.init(256);
        return gen.generateKey();
    }

    @Test
    public void encryptDecrypt_roundTripUsesDistinctIvAndDetectsTampering() throws Exception {
        SecretKey key = newAesKey();
        AesGcmTokenProtector protector = new AesGcmTokenProtector(key);
        String secretJwt = "eyJhbGciOiJIUzI1NiJ9.payload.signature";

        String enc1 = protector.encrypt(secretJwt);
        String enc2 = protector.encrypt(secretJwt);

        assertNotNull(enc1);
        assertTrue(enc1.startsWith(AesGcmTokenProtector.PREFIX));
        assertFalse(enc1.contains(secretJwt));
        assertNotEquals(enc1, enc2);
        assertEquals(secretJwt, protector.decrypt(enc1));
        assertEquals(secretJwt, protector.decrypt(enc2));

        // Flip last hex character to tamper GCM tag -> must fail closed with null
        char last = enc1.charAt(enc1.length() - 1);
        String tampered = enc1.substring(0, enc1.length() - 1) + (last == '0' ? '1' : '0');
        assertNull(protector.decrypt(tampered));

        // Wrong key -> returns null safely without throwing
        AesGcmTokenProtector otherKey = new AesGcmTokenProtector(newAesKey());
        assertNull(otherKey.decrypt(enc1));

        // Legacy unencrypted strings pass through for seamless migration
        assertEquals("legacy_plain_token", protector.decrypt("legacy_plain_token"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void authRepository_migratesLegacyPlaintextTokensAndClearsCorruptedCiphertext() throws Exception {
        SecretKey key = newAesKey();
        AesGcmTokenProtector protector = new AesGcmTokenProtector(key);
        FakePrefs prefs = new FakePrefs();
        Context context = mock(Context.class);
        when(context.getSharedPreferences(anyString(), anyInt())).thenReturn(prefs);

        SupabaseAuthApi api = mock(SupabaseAuthApi.class);

        long now = 1_000_000_000_000L;
        AuthRepositoryImpl repo = new AuthRepositoryImpl(context, api, () -> now, protector);

        // Seed legacy plain-text tokens directly into SharedPreferences
        prefs.edit()
                .putString("access_token", "legacy_access")
                .putString("refresh_token", "legacy_refresh")
                .putLong("expires_at", now / 1000 + 3600)
                .putString("user_id", "u1")
                .apply();

        assertEquals("legacy_access", repo.getValidAccessToken().getData());
        // After reading, legacy tokens are transparently migrated to AES-GCM ciphertext
        String migratedAccess = prefs.getString("access_token", null);
        String migratedRefresh = prefs.getString("refresh_token", null);
        assertTrue(AesGcmTokenProtector.isEncrypted(migratedAccess));
        assertTrue(AesGcmTokenProtector.isEncrypted(migratedRefresh));
        assertEquals("legacy_access", protector.decrypt(migratedAccess));
        assertEquals("legacy_refresh", protector.decrypt(migratedRefresh));

        // Corrupted ciphertext triggers fail-closed clear of session
        prefs.edit().putString("access_token", AesGcmTokenProtector.PREFIX + "001122:deadbeef").apply();
        assertNull(repo.getValidAccessToken().getData());
        assertNull(prefs.getString("user_id", null));
    }
}
