package com.sportygroup.f1betting.service.catalog;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.Validator;
import com.sportygroup.f1betting.utils.validator.QuoteClaimRules;
import com.sportygroup.f1betting.utils.validator.SecretConfigurationRules;
import com.sportygroup.f1betting.utils.validator.QuoteTokenVerifier;

/** Issues and verifies HMAC-signed market quotes. */
public final class OddsQuoteSigner {
    /** URL-safe encoding for quote payloads and signatures. */
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    /** Validated signing key bytes. */
    private final byte[] key;
    /** Validation rules applied to decoded quote claims. */
    private final QuoteClaimRules claimRules;

    /** Creates a signer with standalone claim validation. */
    public OddsQuoteSigner(String secret) {
        this.key = SecretConfigurationRules.quoteSigningKey(secret);
        this.claimRules = QuoteClaimRules.standalone();
    }

    /** Creates a signer using the supplied Jakarta validator for claim validation. */
    public OddsQuoteSigner(String secret, Validator validator) {
        this.key = SecretConfigurationRules.quoteSigningKey(secret);
        this.claimRules = new QuoteClaimRules(validator);
    }

    /** Signs the event, driver, odds and expiry into a portable quote token. */
    public String issue(UUID eventDocumentId, int driverNumber, int odds, Instant expiresAt) {
        String payload = eventDocumentId + "|" + driverNumber + "|" + odds + "|" + expiresAt;
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        return ENCODER.encodeToString(bytes) + "." + ENCODER.encodeToString(sign(bytes));
    }

    /** Verifies the token signature and validates its decoded claims. */
    public Claims verify(String token) {
        return QuoteTokenVerifier.verify(token, this::sign, claimRules);
    }

    /** Computes the HMAC-SHA256 signature of a quote payload. */
    private byte[] sign(byte[] payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(payload);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", exception);
        }
    }

    /**
     * Event selection, offered odds and expiry authenticated by a quote.
     * @param eventDocumentId public event identifier
     * @param driverNumber selected driver number
     * @param odds offered integer odds
     * @param expiresAt time at which the quote expires
     */
    public record Claims(UUID eventDocumentId, @Positive int driverNumber, @Min(2) @Max(4) int odds, Instant expiresAt) {}
}
