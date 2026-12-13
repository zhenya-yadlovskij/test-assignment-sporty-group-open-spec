package com.sportygroup.f1betting.utils.validator;

import java.nio.charset.StandardCharsets;

/** Validation of configured secret material, independent of authorization. */
public final class SecretConfigurationRules {
    /** Prevents construction of this static rules utility. */
    private SecretConfigurationRules() {}

    /** Returns the UTF-8 signing key after enforcing its minimum byte length. */
    public static byte[] quoteSigningKey(String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("Quote signing secret must contain at least 32 bytes");
        }
        return secret.getBytes(StandardCharsets.UTF_8);
    }

    /** Returns the nonblank UTF-8 credential after enforcing its minimum byte length. */
    public static byte[] outcomeCredential(String credential) {
        if (credential == null || credential.isBlank()
                || credential.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("Outcome credential must contain at least 32 bytes");
        }
        return credential.getBytes(StandardCharsets.UTF_8);
    }
}
