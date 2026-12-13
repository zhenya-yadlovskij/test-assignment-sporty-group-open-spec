package com.sportygroup.f1betting.controller.outcome;

import com.sportygroup.f1betting.exceptions.outcome.OutcomeUnauthorizedException;
import com.sportygroup.f1betting.utils.validator.SecretConfigurationRules;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Verifies the configured trusted credential for outcome updates. */
@Component
public class OutcomeCredentialVerifier {
    /** Validated UTF-8 bytes of the configured credential. */
    private final byte[] expected;

    /** Validates and stores the configured outcome credential. */
    public OutcomeCredentialVerifier(@Value("${F1_OUTCOME_CREDENTIAL}") String credential) {
        expected = SecretConfigurationRules.outcomeCredential(credential);
    }

    /** Rejects a missing or mismatched credential using a constant-time byte comparison. */
    public void verify(String supplied) {
        if (supplied == null || !MessageDigest.isEqual(
                expected, supplied.getBytes(StandardCharsets.UTF_8))) {
            throw new OutcomeUnauthorizedException();
        }
    }
}
