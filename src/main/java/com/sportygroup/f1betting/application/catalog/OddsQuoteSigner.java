package com.sportygroup.f1betting.application.catalog;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

public final class OddsQuoteSigner {
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private final byte[] key;

    public OddsQuoteSigner(String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("Quote signing secret must contain at least 32 bytes");
        }
        key = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String issue(UUID eventDocumentId, int driverNumber, int odds, Instant expiresAt) {
        String payload = eventDocumentId + "|" + driverNumber + "|" + odds + "|" + expiresAt;
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        return ENCODER.encodeToString(bytes) + "." + ENCODER.encodeToString(sign(bytes));
    }

    public Claims verify(String token) {
        try {
            if (token == null) {
                throw new IllegalArgumentException("Invalid odds quote");
            }
            String[] components = token.split("\\.", -1);
            if (components.length != 2) {
                throw new IllegalArgumentException("Invalid odds quote");
            }
            byte[] payload = DECODER.decode(components[0]);
            byte[] suppliedSignature = DECODER.decode(components[1]);
            if (!MessageDigest.isEqual(sign(payload), suppliedSignature)) {
                throw new IllegalArgumentException("Invalid odds quote signature");
            }
            String[] claims = new String(payload, StandardCharsets.UTF_8).split("\\|", -1);
            if (claims.length != 4) {
                throw new IllegalArgumentException("Invalid odds quote payload");
            }
            var result = new Claims(UUID.fromString(claims[0]), Integer.parseInt(claims[1]),
                    Integer.parseInt(claims[2]), Instant.parse(claims[3]));
            if (result.driverNumber() <= 0 || result.odds() < 2 || result.odds() > 4
                    || !result.expiresAt().toString().equals(claims[3])) {
                throw new IllegalArgumentException("Invalid odds quote claims");
            }
            return result;
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid odds quote", exception);
        }
    }

    private byte[] sign(byte[] payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(payload);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", exception);
        }
    }

    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    public record Claims(UUID eventDocumentId, int driverNumber, int odds, Instant expiresAt) {}
}
