package com.sportygroup.f1betting.controller.outcome;

import com.sportygroup.f1betting.service.outcome.OutcomeUnauthorizedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
public class OutcomeCredentialVerifier {
    private final byte[] expected;

    public OutcomeCredentialVerifier(@Value("${F1_OUTCOME_CREDENTIAL}") String credential) {
        if (credential == null || credential.isBlank()
                || credential.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("Outcome credential must contain at least 32 bytes");
        }
        expected = credential.getBytes(StandardCharsets.UTF_8);
    }

    public void verify(String supplied) {
        if (supplied == null || !MessageDigest.isEqual(
                expected, supplied.getBytes(StandardCharsets.UTF_8))) {
            throw new OutcomeUnauthorizedException();
        }
    }
}
