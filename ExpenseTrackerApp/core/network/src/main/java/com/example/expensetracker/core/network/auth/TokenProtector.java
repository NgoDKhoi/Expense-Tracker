package com.example.expensetracker.core.network.auth;

/**
 * Protects persisted auth tokens at rest in SharedPreferences.
 */
interface TokenProtector {

    TokenProtector NO_OP = new TokenProtector() {
        @Override
        public String encrypt(String plaintext) {
            return plaintext;
        }

        @Override
        public String decrypt(String stored) {
            return stored;
        }
    };

    String encrypt(String plaintext);

    String decrypt(String stored);
}
