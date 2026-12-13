package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.service.catalog.OddsQuoteSigner;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.function.Function;

/** Authenticates and validates signed odds quote tokens. */
public final class QuoteTokenVerifier {
    /** Prevents construction of this static verification utility. */
    private QuoteTokenVerifier() {}

    /** Authenticates a token, parses its claims and rejects invalid claim values. */
    public static OddsQuoteSigner.Claims verify(
            String token, Function<byte[], byte[]> sign, QuoteClaimRules claimRules) {
        try {
            if (token == null) {
                throw new IllegalArgumentException("Invalid odds quote");
            }
            String[] components = token.split("\\.", -1);
            if (components.length != 2) {
                throw new IllegalArgumentException("Invalid odds quote");
            }
            byte[] payload = Base64.getUrlDecoder().decode(components[0]);
            byte[] suppliedSignature = Base64.getUrlDecoder().decode(components[1]);
            if (!MessageDigest.isEqual(sign.apply(payload), suppliedSignature)) {
                throw new IllegalArgumentException("Invalid odds quote signature");
            }
            String[] claims = new String(payload, StandardCharsets.UTF_8).split("\\|", -1);
            if (claims.length != 4) {
                throw new IllegalArgumentException("Invalid odds quote payload");
            }
            var result = new OddsQuoteSigner.Claims(UUID.fromString(claims[0]), Integer.parseInt(claims[1]),
                    Integer.parseInt(claims[2]), Instant.parse(claims[3]));
            if (!claimRules.valid(result, claims[3])) {
                throw new IllegalArgumentException("Invalid odds quote claims");
            }
            return result;
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid odds quote", exception);
        }
    }
}
